package dev.jarvis.astra63.core.chat

import java.util.Locale

/**
 * How long the owner waited from the last word of a request to the first word of the answer, and what for. In numbers only,
 * for the speed report.
 *
 * @property quietMs The silence after which it was certain that the owner had finished.
 * @property hearingMs What the second hearing needed after that.
 * @property begun The answer was begun during that silence.
 */
class Waited(private val quietMs: Int, private val hearingMs: Int, private val begun: Boolean, private val now: () -> Long = { System.nanoTime() / 1_000_000 }) {
    private val heard = now()
    private var writtenMs = 0L
    private var saidMs = 0L

    /** The first words are on the screen. Only the first call counts. */
    @Synchronized fun written() {
        if (writtenMs == 0L) writtenMs = (now() - heard).coerceAtLeast(1)
    }

    /** The first sound comes out of the loudspeaker. */
    @Synchronized fun said() {
        if (saidMs == 0L) saidMs = (now() - heard).coerceAtLeast(1)
    }

    /** Whether Jarvis has begun to speak. */
    val spoke @Synchronized get() = saidMs > 0

    /** All of it, or null while nothing was said. */
    val totalMs: Long? @Synchronized get() = (quietMs + hearingMs + saidMs).takeIf { saidMs > 0 }

    @Synchronized fun describe(): String? {
        val total = totalMs ?: return null
        // What isn't written before it is said has come from the phone itself, and needed no model.
        val written = writtenMs.coerceAtMost(saidMs)
        return "From your last word to my first took ${seconds(total)} s: ${seconds(quietMs.toLong())} s to be sure that you had finished, " +
            "${seconds(hearingMs.toLong())} s to hear it again, ${seconds(written)} s until I knew my first words and ${seconds(saidMs - written)} s to say them." +
            if (begun) " I had begun while you paused." else ""
    }

    private fun seconds(ms: Long) = String.format(Locale.UK, "%.2f", ms / 1000f)
}
