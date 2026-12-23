package dev.jarvis.astra63.look.figure

import android.opengl.EGL14.*
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.view.Surface

/** Connects the graphics chip to a part of the screen. Belongs to one thread. Throws [IllegalStateException] when the phone can't. */
internal class Screen : AutoCloseable {
    private val display: EGLDisplay = eglGetDisplay(EGL_DEFAULT_DISPLAY)
    private val config: EGLConfig
    private val context: EGLContext
    private var surface: EGLSurface = EGL_NO_SURFACE

    /** Something can be drawn on now. */
    val open get() = surface != EGL_NO_SURFACE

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

    fun open(on: Surface) {
        leave()
        surface = eglCreateWindowSurface(display, config, on, intArrayOf(EGL_NONE), 0)
        check(open && eglMakeCurrent(display, surface, surface, context)) { "No surface: ${eglGetError()}" }
    }

    /** Shows what was drawn. False when the chip has forgotten everything, and it all has to be made again. */
    fun show(): Boolean {
        if (eglSwapBuffers(display, surface)) return true
        val error = eglGetError()
        // The place on the screen went away a moment before the app was told. A new one will come.
        if (error == EGL_BAD_SURFACE || error == EGL_BAD_NATIVE_WINDOW) leave()
        return error != EGL_CONTEXT_LOST && error != EGL_BAD_CONTEXT
    }

    /** Lets go of the place on the screen, and keeps everything that was made. */
    fun leave() {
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
