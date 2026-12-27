package dev.jarvis.astra63.look.figure

import android.opengl.GLES30.*

/**
 * Asks the graphics chip how long each picture of the character took it, while the speed test runs. The answers come a few
 * pictures later. The rest of the time it costs nothing.
 */
internal object ChipClock {
    private const val TIME_ELAPSED = 0x88BF
    private const val WAITING = 6
    @Volatile private var on = false
    private val works = ArrayList<Double>()

    // Only the thread that draws touches these.
    private val names = IntArray(WAITING)
    private val asked = BooleanArray(WAITING)
    private var next = 0
    private var open = false
    private var owner = 0L

    /** Null when nobody knows yet whether the chip can tell. */
    private var can: Boolean? = null

    fun start() {
        synchronized(works) { works.clear() }
        on = true
    }

    /** How many ms the picture in the middle took. Null when the chip didn't draw, or can't tell. */
    fun stop(): Double? {
        on = false
        return synchronized(works) { works.sorted().getOrNull(works.size / 2) }
    }

    /** Before a picture. [context] is where the chip keeps what it was asked. */
    fun begin(context: Long) {
        if (!on) return
        if (context != owner) {
            owner = context
            asked.fill(false)
            can = "GL_EXT_disjoint_timer_query" in glGetString(GL_EXTENSIONS).orEmpty()
            if (can == true) glGenQueries(WAITING, names, 0)
        }
        if (can != true) return
        val answer = IntArray(1)
        if (asked[next]) {
            glGetQueryObjectuiv(names[next], GL_QUERY_RESULT_AVAILABLE, answer, 0)
            if (answer[0] == 0) return
            glGetQueryObjectuiv(names[next], GL_QUERY_RESULT, answer, 0)
            val ms = (answer[0].toLong() and 0xFFFFFFFFL) / 1e6
            // The clock jumps when the chip changes its speed.
            if (ms > 0 && ms < 1_000) synchronized(works) { works += ms }
            asked[next] = false
        }
        glBeginQuery(TIME_ELAPSED, names[next])
        open = glGetError() == GL_NO_ERROR
        if (!open) can = false
    }

    fun end() {
        if (!open) return
        glEndQuery(TIME_ELAPSED)
        open = false
        asked[next] = true
        next = (next + 1) % WAITING
    }
}
