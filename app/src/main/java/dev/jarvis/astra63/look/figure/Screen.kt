package dev.jarvis.astra63.look.figure

import android.graphics.PixelFormat
import android.opengl.EGL14.*
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30.GL_NO_ERROR
import android.opengl.GLES30.GL_RENDERER
import android.opengl.GLES30.GL_RGBA
import android.opengl.GLES30.GL_UNSIGNED_BYTE
import android.opengl.GLES30.glFinish
import android.opengl.GLES30.glGetError
import android.opengl.GLES30.glGetString
import android.opengl.GLES30.glReadPixels
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.util.Log
import android.view.Surface
import android.view.SurfaceControl
import android.view.SurfaceView
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** A part of the screen, and what draws on it. Belongs to one thread. */
internal interface Screen : AutoCloseable {
    val gl: Gl

    /** Something can be drawn on now. */
    val open: Boolean

    /** Draws on [on], and on the layer [over] it if there is one. */
    fun open(on: Surface, over: Over?)

    /** Shows what was drawn. False when everything is forgotten, and has to be made again. */
    fun show(): Boolean

    /** How many ms of drawing the last [show] did itself, without waiting for the screen. */
    val worked get() = 0.0

    /** The pictures that are drawn before their time, where that is possible. */
    val ahead: Early? get() = null

    /** Lets go of the place on the screen, and keeps everything that was made. */
    fun leave()

    companion object {
        /** Besides the voice there is one fast core left, and then the small ones. */
        private const val THREADS = 4

        /** Something went wrong with both together, so from now on only the processor draws. */
        @Volatile var plain = false

        /** The graphics chip draws, and the processor does while that is too busy. See [Turns]. */
        fun make(over: Over?, ahead: Int = 0, broken: () -> Unit = {}): Screen {
            val hand = try {
                System.loadLibrary("face")
                HandScreen(HandGl(THREADS))
            } catch (_: LinkageError) {
                return ChipScreen()
            }
            if (plain || over == null) return hand
            return try {
                BothScreen(hand, ChipScreen(ahead, broken))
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
internal class Over private constructor(below: SurfaceView, val wide: Int, val high: Int) : AutoCloseable {
    val control = SurfaceControl.Builder().setName("Character").setParent(below.surfaceControl).setBufferSize(wide, high).setFormat(PixelFormat.RGBX_8888).setOpaque(true).build()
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
    override val gl = BothGl(hand.gl, chip.gl, chip::later)
    val processor get() = hand.gl

    /** There is no real chip, as on an emulator. */
    val soft get() = chip.open && chip.soft
    private val turns = Turns()
    private var over: Over? = null
    private var since = 0
    private var seen = false
    private var empty = false

    override val ahead get() = if (gl.onChip) early else null

    /** The same, whoever draws just now. */
    val early get() = chip.ahead
    override val open get() = hand.open

    override fun open(on: Surface, over: Over?) {
        leave()
        // The chip can only make what he needs while it has a place to draw on.
        check(over != null && over.surface.isValid) { "No layer for the chip" }
        this.over = over
        hand.open(on, null)
        chip.open(over.surface, over)
        // Nothing is on it yet, so it hides nothing, and the first frame is seen as soon as it is there.
        over.show(true)
        since = 0
        seen = false
    }

    /** Before a frame at [ms]. True when the other one draws from now on. See [Turns.choose]. */
    fun choose(ms: Double, free: Boolean, always: Boolean, shared: Boolean) = turns.choose(ms, free && chip.open && gl.ready(), always, shared).also {
        if (!it) return@also
        if (!turns.onChip && turns.why.isNotEmpty()) Log.i("Face", "The processor draws him: ${turns.why}")
        gl.onChip = turns.onChip
        chip.ahead?.begin()
        since = 0
        seen = false
    }

    /** The chip has lost him because it was slow, and not because the owner or somebody else wants it. */
    fun slow(now: Double) = turns.lost(now)

    /** Why the chip lost him last, or nothing. */
    val why get() = turns.why

    /** The chip may draw each picture only when it is due, because drawing them before their time didn't work out. True if that is news. */
    fun plainly() = (chip.ahead != null && chip.plainly()).also { if (it) turns.again() }

    fun took(ms: Double, now: Double, late: Boolean) {
        if (empty) turns.sawNothing(now) else turns.took(ms, now, late)
        empty = false
    }

    override fun show(): Boolean {
        // Before anybody sees it. Some chips draw nothing and don't say so, and the owner would look at a black screen.
        if (gl.onChip && since == LOOK) {
            empty = chip.blank()
            if (empty) Log.w("Face", "The chip draws nothing")
        }
        val fine = if (gl.onChip) chip.show() else hand.show()
        // What was on the other layer is old, so it is only shown, or uncovered, when the new frames have arrived there.
        since++
        if (!seen && (ahead?.shown ?: since) >= ARRIVED) {
            over?.show(gl.onChip)
            seen = true
        }
        return fine
    }

    override val worked get() = if (gl.onChip) 0.0 else hand.worked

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
        /** After so many frames the first ones of the other one are on the screen, and before that one of them is looked at. */
        const val ARRIVED = 3
        const val LOOK = 1
    }
}

/** Puts on the screen what the processor has drawn. */
internal class HandScreen(override val gl: HandGl) : Screen {
    private var window = 0L
    override val open get() = window != 0L
    override var worked = 0.0
        private set

    override fun open(on: Surface, over: Over?) {
        leave()
        window = Hand.window(on)
        check(open) { "No window" }
        evenly(on)
    }

    override fun show(): Boolean {
        // The place on the screen went away a moment before the app was told. A new one will come.
        val took = Hand.show(gl.self, window)
        worked = took.coerceAtLeast(0f).toDouble()
        if (took < 0) leave()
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
internal class ChipScreen(private val most: Int = 0, private val broken: () -> Unit = {}) : Screen {
    override val gl = AndroidGl()
    private val display: EGLDisplay = eglGetDisplay(EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val context: EGLContext
    private var surface: EGLSurface = EGL_NO_SURFACE
    private val workshop: Workshop?
    override var ahead: Early? = null
        private set

    override val open get() = surface != EGL_NO_SURFACE

    init {
        val version = IntArray(2)
        check(eglInitialize(display, version, 0, version, 1)) { "No display" }
        val found = arrayOfNulls<EGLConfig>(64)
        val many = IntArray(1)
        val wish = intArrayOf(
            EGL_RENDERABLE_TYPE, ES3, EGL_SURFACE_TYPE, EGL_WINDOW_BIT or EGL_PBUFFER_BIT, EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_DEPTH_SIZE, 24, EGL_NONE,
        )
        check(eglChooseConfig(display, wish, 0, found, 0, found.size, many, 0) && many[0] > 0) { "No picture format" }
        // The deepest colours come first in the list, and nobody would see them here.
        val red = IntArray(1)
        config = checkNotNull(found.take(many[0]).firstOrNull { eglGetConfigAttrib(display, it, EGL_RED_SIZE, red, 0) && red[0] == 8 } ?: found[0])
        // He needs a millisecond or two, and must not wait until the language model has finished a long step on the same chip.
        val first = if ("EGL_IMG_context_priority" in eglQueryString(display, EGL_EXTENSIONS).orEmpty()) intArrayOf(PRIORITY, PRIORITY_HIGH) else IntArray(0)
        context = eglCreateContext(display, config, EGL_NO_CONTEXT, intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 3) + first + EGL_NONE, 0)
        check(context != EGL_NO_CONTEXT) { "No context: ${eglGetError()}" }
        workshop = Workshop.beside(display, config, context)
    }

    /** Makes something for the chip without holding up the thread that draws, if the phone can do that. */
    fun later(work: () -> Unit) = workshop?.make(work) ?: work()

    override fun open(on: Surface, over: Over?) {
        leave()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && over != null && most > 0 && works) {
            val format = IntArray(1)
            eglGetConfigAttrib(display, config, EGL_NATIVE_VISUAL_ID, format, 0)
            ahead = Ahead(over.control, over.wide, over.high, if (alpha) PixelFormat.RGBA_8888 else format[0], most) { error ->
                // Some chips hand over pictures with alpha, whatever they were asked for. The layer is opaque either way.
                if (error is UnsupportedOperationException && !alpha) alpha = true else works = false
                broken()
            }
        }
        surface = eglCreateWindowSurface(display, config, ahead?.surface ?: on, intArrayOf(EGL_NONE), 0)
        check(open && eglMakeCurrent(display, surface, surface, context)) { "No surface: ${eglGetError()}" }
        evenly(on)
    }

    override fun show(): Boolean {
        if (eglSwapBuffers(display, surface)) {
            ahead?.show()
            return true
        }
        val error = eglGetError()
        // The place on the screen went away a moment before the app was told. A new one will come.
        if (error == EGL_BAD_SURFACE || error == EGL_BAD_NATIVE_WINDOW) leave()
        return error != EGL_CONTEXT_LOST && error != EGL_BAD_CONTEXT
    }

    /** From now on it draws each picture when it is due. */
    fun plainly(): Boolean = works.also { works = false }

    /** Known once there was something to draw on. */
    val soft by lazy { glGetString(GL_RENDERER).orEmpty().let { "SwiftShader" in it || "llvmpipe" in it } }

    /** Whether what was just drawn has the same colour everywhere, so that there is nothing to see. */
    fun blank(): Boolean {
        val size = IntArray(2)
        if (!eglQuerySurface(display, surface, EGL_WIDTH, size, 0) || !eglQuerySurface(display, surface, EGL_HEIGHT, size, 1)) return false
        val row = ByteBuffer.allocateDirect(size[0] * 4).order(ByteOrder.nativeOrder())
        val colours = HashSet<Int>()
        for (part in 1..ROWS) {
            glReadPixels(0, size[1] * part / (ROWS + 1), size[0], 1, GL_RGBA, GL_UNSIGNED_BYTE, row)
            if (glGetError() != GL_NO_ERROR) return false
            for (x in 0..<size[0]) colours += row.getInt(x * 4)
            if (colours.size > 1) return false
        }
        return true
    }

    override fun leave() {
        if (!open) return
        eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
        eglDestroySurface(display, surface)
        surface = EGL_NO_SURFACE
        ahead?.close()
        ahead = null
    }

    override fun close() {
        leave()
        workshop?.close()
        eglDestroyContext(display, context)
        eglReleaseThread()
    }

    /**
     * A thread that shares what it makes with the thread that draws. Reading all shaders takes the chip's driver so long
     * that he would stand still meanwhile, right when the app opens or another character comes.
     */
    private class Workshop(private val display: EGLDisplay, private val context: EGLContext, private val surface: EGLSurface) : AutoCloseable {
        private val thread = HandlerThread("Face workshop", LESS_FAVOURED).apply { start() }
        private val hand = Handler(thread.looper)

        init {
            hand.post { eglMakeCurrent(display, surface, surface, context) }
        }

        fun make(work: () -> Unit) {
            hand.post {
                work()
                // The other thread may only use it when it is finished.
                glFinish()
            }
        }

        override fun close() {
            hand.removeCallbacksAndMessages(null)
            hand.post {
                eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT)
                eglDestroySurface(display, surface)
                eglDestroyContext(display, context)
                eglReleaseThread()
            }
            thread.quitSafely()
        }

        companion object {
            private const val LESS_FAVOURED = 5

            /** Null when the phone can't, which only means that he waits for the shaders. */
            fun beside(display: EGLDisplay, config: EGLConfig, context: EGLContext): Workshop? {
                val mine = eglCreateContext(display, config, context, intArrayOf(EGL_CONTEXT_CLIENT_VERSION, 3, EGL_NONE), 0)
                if (mine == EGL_NO_CONTEXT) return null
                val nothing = eglCreatePbufferSurface(display, config, intArrayOf(EGL_WIDTH, 1, EGL_HEIGHT, 1, EGL_NONE), 0)
                if (nothing != EGL_NO_SURFACE) return Workshop(display, mine, nothing)
                eglDestroyContext(display, mine)
                return null
            }
        }
    }

    private companion object {
        /** This phone has shown pictures that were drawn before their time without a fault so far. */
        @Volatile var works = true

        /** Whether this chip draws with alpha although its format has none. */
        @Volatile var alpha = false
        const val ES3 = 0x40
        const val PRIORITY = 0x3100
        const val PRIORITY_HIGH = 0x3101

        /** He or the lines around him cross each of them. */
        const val ROWS = 3
    }
}
