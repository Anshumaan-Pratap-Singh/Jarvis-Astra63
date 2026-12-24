package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.actions.editDistance
import dev.jarvis.astra63.core.hearing.Sound
import dev.jarvis.astra63.core.speaking.Opening
import java.util.Locale

/**
 * How long the owner waited from the last word of a request to the first word of the answer, and what for. In numbers only,
 * for the speed report.
 *
 * @property quietMs The silence after which it was certain that the owner had finished.
 * @property hearingMs What the second hearing needed after that.
 * @property begun The answer was begun during that silence, or while the owner still wrote.
 * @property typed The request was written, so nothing had to be heard.
 */
class Waited private constructor(private val quietMs: Int, private val hearingMs: Int, private val begun: Boolean, private val typed: Boolean, private val now: () -> Long) {
    constructor(quietMs: Int, hearingMs: Int, begun: Boolean, now: () -> Long = ::clock) : this(quietMs, hearingMs, begun, typed = false, now)


    private val heard = now()
    private var writtenMs = 0L
    private var enoughMs = 0L
    private var saidMs = 0L
    private var openedMs = 0L
    private var opening: Opening? = null

    /** The first words are on the screen. Only the first call counts. */
    @Synchronized fun written() {
        if (writtenMs == 0L) writtenMs = (now() - heard).coerceAtLeast(1)
    }

    /** There are enough words to say something, and the voice begins with them. Only the first call counts. */
    @Synchronized fun enough() {
        if (enoughMs == 0L) enoughMs = (now() - heard).coerceAtLeast(1)
    }

    /** The first sound comes out of the loudspeaker. */
    @Synchronized fun said() {
        if (saidMs == 0L) saidMs = (now() - heard).coerceAtLeast(1)
    }

    /** The [opening] comes out of the loudspeaker, before the answer. */
    @Synchronized fun opened(opening: Opening) {
        this.opening = opening
        openedMs = (now() - heard).coerceAtLeast(1)
    }

    /**
     * What the owner said of [words], which the microphone began to hear at [began] by the clock of [now]. The opening
     * comes out of the loudspeaker and may be heard as well, not always right, and before all of it was said.
     */
    @Synchronized fun withoutOpening(words: String, began: Long): String {
        val opening = opening ?: return words
        val lasts = opening.sound.samples.size * 1000L / opening.sound.samplesPerSecond
        if (began - heard !in openedMs..openedMs + lasts + ECHO_MS) return words
        val all = words.trim().split(SPACES)
        val whole = opening.words.split(' ')
        val sound = rough(whole)
        if (all.size <= whole.size && rough(all).let { alike(it, sound.take(it.length)) }) return ""
        val said = (whole.size + 1 downTo whole.size - 1).filter { it in 1..all.size }.minByOrNull { editDistance(rough(all.take(it)), sound) } ?: return words
        return if (alike(rough(all.take(said)), sound)) all.drop(said).joinToString(" ") else words
    }

    /** The consonants, after an "a" for a vowel that comes before all of them. */
    private fun rough(words: List<String>): String {
        val letters = words.joinToString("").filter(Char::isLetter).lowercase().replace("ght", "t")
        return (if (letters.firstOrNull()?.let { it in "aeiou" } == true) "a" else "") + Sound.of(letters).rough
    }

    private fun alike(one: String, other: String) = editDistance(one, other) * 4 < maxOf(one.length, other.length)

    /** Whether Jarvis has begun to answer. */
    val spoke @Synchronized get() = saidMs > 0

    /** All of it, or null while nothing was said. */
    val totalMs: Long? @Synchronized get() = (quietMs + hearingMs + saidMs).takeIf { saidMs > 0 }

    @Synchronized fun describe(): String? {
        val total = totalMs ?: return null
        // What isn't written before it is said has come from the phone itself, and needed no model.
        val written = writtenMs.coerceAtMost(saidMs)
        val enough = enoughMs.coerceIn(written, saidMs)
        return (if (typed) "From your tap on Send to my first word took ${seconds(total)} s: " else "From your last word to my first took ${seconds(total)} s: " +
            "${seconds(quietMs.toLong())} s to be sure that you had finished, ${seconds(hearingMs.toLong())} s to hear it again, ") +
            "${seconds(written)} s until I knew my first words, ${seconds(enough - written)} s until there were enough of them and ${seconds(saidMs - enough)} s to say them." +
            (if (begun) " I had begun while you ${if (typed) "wrote" else "paused"}." else "") +
            if (openedMs > 0) " The word before that came after ${seconds(quietMs + hearingMs + openedMs)} s." else ""
    }

    private fun seconds(ms: Long) = String.format(Locale.UK, "%.2f", ms / 1000f)

    companion object {
        /** For a request that the owner has just sent in writing. */
        fun written(begun: Boolean, now: () -> Long = ::clock) = Waited(0, 0, begun, typed = true, now)

        private val SPACES = Regex("\\s+")

        /** So much later the microphone may still notice it, also over Bluetooth. */
        private const val ECHO_MS = 700

        /** Milliseconds by the clock that this goes by. */
        fun clock() = System.nanoTime() / 1_000_000
    }
}
