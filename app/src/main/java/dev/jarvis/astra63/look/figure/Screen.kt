package dev.jarvis.astra63.look.figure

import android.graphics.PixelFormat
import android.opengl.EGL14.*
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.os.Build
import android.view.Surface
import android.view.SurfaceControl
import android.view.SurfaceView

/** A part of the screen, and what draws on it. Belongs to one thread. */
internal interface Screen : AutoCloseable {
    val gl: Gl

    /** Something can be drawn on now. */
    val open: Boolean

    /** Draws on [on], and on the layer [over] it if there is one. */
    fun open(on: Surface, over: Over?)

    /** Shows what was drawn. False when everything is forgotten, and has to be made again. */
    fun show(): Boolean

    /** Lets go of the place on the screen, and keeps everything that was made. */
    fun leave()

    companion object {
        /** Besides the voice there is one fast core left, and then the small ones. */
        private const val THREADS = 4

        /** Something went wrong with both together, so from now on only the processor draws. */
        @Volatile var plain = false

        /** The processor draws while the language model has the graphics chip, and the chip does while it is free. */
        fun make(over: Over?): Screen {
            val hand = try {
                System.loadLibrary("face")
                HandScreen(HandGl(THREADS))
            } catch (_: LinkageError) {
                return ChipScreen()
            }
            if (plain || over == null) return hand
            return try {
                BothScreen(hand, ChipScreen())
            } catch (_: IllegalStateException) {
                hand
            }
        }
    }
}

/**
 * A layer of the screen right above that of [below], as large as that. A layer that the processor has drawn on can't
 * be drawn on by the chip any more, so each of them needs one of its own.
 */
internal class Over private constructor(below: SurfaceView, wide: Int, high: Int) : AutoCloseable {
    private val control = SurfaceControl.Builder().setName("Character").setParent(below.surfaceControl).setBufferSize(wide, high).setFormat(PixelFormat.RGBX_8888).setOpaque(true).build()
    val surface = Surface(control)

    init {
        SurfaceControl.Transaction().use { it.setLayer(control, 1).setVisibility(control, false).apply() }
    }

    fun show(shows: Boolean) = SurfaceControl.Transaction().use { it.setVisibility(control, shows).apply() }

    override fun close() {
        SurfaceControl.Transaction().use { it.reparent(control, null).apply() }
        surface.release()
        control.release()
    }

    companion object {
        /** Null when the phone can't, which only means that the processor draws everything. */
        fun on(below: SurfaceView, wide: Int, high: Int): Over? = try {
            Over(below, wide, high)
        } catch (_: RuntimeException) {
            null
        }
    }
}

/** Lets the chip and the processor take turns. Nobody sees which of them drew a frame. */
internal class BothScreen(private val hand: HandScreen, private val chip: ChipScreen) : Screen {
    override val gl = BothGl(hand.gl, chip.gl)
    val processor get() = hand.gl
    private val turns = Turns()
    private var over: Over? = null
    private var since = 0
    override val open get() = hand.open

    override fun open(on: Surface, over: Over?) {
        leave()
        // The chip can only make what he needs while it has a place to draw on.
        check(over != null && over.surface.isValid) { "No layer for the chip" }
        this.over = over
        hand.open(on, null)
        chip.open(over.surface, null)
        // Nothing is on it yet, so it hides nothing, and the first frame is seen as soon as it is there.
        over.show(true)
        since = 0
    }

    /** Before a frame at [ms]. True when the other one draws from now on. */
    fun choose(ms: Double, free: Boolean) = turns.choose(ms, free && chip.open).also {
        if (!it) return@also
        gl.onChip = turns.onChip
        since = 0
    }

    fun took(ms: Double, now: Double) = turns.took(ms, now)

    override fun show(): Boolean {
        val fine = if (gl.onChip) chip.show() else hand.show()
        // What was on the other layer is old, so it is only shown, or uncovered, when the new frames have arrived there.
        if (++since == ARRIVED) over?.show(gl.onChip)
        return fine
    }

    override fun leave() {
        hand.leave()
        chip.leave()
        // His last picture would stay in front of whatever comes next.
        over?.show(false)
        over = null
    }

    override fun close() {
        leave()
        hand.close()
        chip.close()
    }

    private companion object {
        const val ARRIVED = 3
    }
}

/** Puts on the screen what the processor has drawn. */
internal class HandScreen(override val gl: HandGl) : Screen {
    private var window = 0L
    override val open get() = window != 0L

    override fun open(on: Surface, over: Over?) {
        leave()
        window = Hand.window(on)
        check(open) { "No window" }
        evenly(on)
    }

    override fun show(): Boolean {
        // The place on the screen went away a moment before the app was told. A new one will come.
        if (!Hand.show(gl.self, window)) leave()
        return true
    }

    override fun leave() {
        if (open) Hand.leave(window)
        window = 0
    }

    override fun close() {
        leave()
        gl.close()
    }
}

/** An even pace: twice as long for each picture on a screen of 120 Hz, but never one and a half times. */
private fun evenly(on: Surface) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) try {
        on.setFrameRate(60f, Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE)
    } catch (_: RuntimeException) {
        // Only a wish.
    }
}

/** Connects the graphics chip to a part of the screen. Throws [IllegalStateException] when the phone can't. */
internal class ChipScreen : Screen {
    override val gl = AndroidGl()
    private val display: EGLDisplay = eglGetDisplay(EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val context: EGLContext
    private var surface: EGLSurface = EGL_NO_SURFACE

    override val open get() = surface != EGL_NO_SURFACE

    init {
        val version = IntArray(2)
        check(eglInitialize(display, version, 0, version, 1)) { "No display" }
        val found = arrayOfNulls<EGLConfig>(64)
        val many = IntArray(1)
        val wish = intArrayOf(
            EGL_RENDERABLE_TYPE, ES3, EGL_SURFACE_TYPE, EGL_WINDOW_BIT, EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_DEPTH_SIZE, 24, EGL_NONE,
        )
        check(eglChooseConfig(display, wish, 0, found, 0, found.size, many, 0) && many[0] > 0) { "No picture format" }
        // The deepest colours come first in the list, and nobody would see them here.
        val red = IntArray(1)
        config = checkNotNull(found.take(many[0]).firstOrNull { eglGetConfigAttrib(display, it, EGL_RED_SIZE, red, 0) && red[0] == 8 } ?: found[0])
        // He needs a millisecond or two, and must not wait until the language model has finished a long step on the same chip.
        val first = if ("EGL_IMG_context_priority" in eglQueryString(display, EGL_EXTENSIONS).orEmpty()) intArrayOf(PRIORITY, PRIORITY_HIGH) else IntArray(0)
        context = eglCreateContext(display, config, EGL_NO_CONTEXT, intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 3) + first + EGL_NONE, 0)
        check(context != EGL_NO_CONTEXT) { "No context: ${eglGetError()}" }
    }

    override fun open(on: Surface, over: Over?) {
        leave()
        surface = eglCreateWindowSurface(display, config, on, intArrayOf(EGL_NONE), 0)
        check(open && eglMakeCurrent(display, surface, surface, context)) { "No surface: ${eglGetError()}" }
        evenly(on)
    }

    override fun show(): Boolean {
        if (eglSwapBuffers(display, surface)) return true
        val error = eglGetError()
        // The place on the screen went away a moment before the app was told. A new one will come.
        if (error == EGL_BAD_SURFACE || error == EGL_BAD_NATIVE_WINDOW) leave()
        return error != EGL_CONTEXT_LOST && error != EGL_BAD_CONTEXT
    }

    override fun leave() {
        if (!open) return
        eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
        eglDestroySurface(display, surface)
        surface = EGL_NO_SURFACE
    }

    override fun close() {
        leave()
        eglDestroyContext(display, context)
        eglReleaseThread()
    }

    private companion object {
        const val ES3 = 0x40
        const val PRIORITY = 0x3100
        const val PRIORITY_HIGH = 0x3101
    }
}
