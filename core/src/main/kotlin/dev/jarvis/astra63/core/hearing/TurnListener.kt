package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.HearingEvent
import dev.jarvis.astra63.core.language.languageOf

/** Scores each window of [WINDOW_SAMPLES] from 0 (no speech) to 1 (speech). */
interface SpeechDetector {
    fun probability(window: FloatArray): Float
    fun reset()
}

/** Turns one spoken turn into words as the audio arrives. */
interface Recogniser {
    /** Forgets the previous turn. */
    fun start()

    /** Returns the words so far. */
    fun accept(samples: FloatArray): String

    /** Uses up the audio still waiting and returns the final words. */
    fun finish(): String
}

/** Hears a whole turn again once it is over. Slower than a [Recogniser], and makes fewer mistakes. */
fun interface SecondHearing {
    fun hear(samples: FloatArray): String
}

/**
 * Turns microphone windows into [HearingEvent]s. Keeps a short pre-roll in memory so the first word
 * is not clipped, and gives the recogniser nothing at all while nobody is speaking.
 *
 * With a [second] hearing, the words that appear while the owner speaks are the quick ones, and [HearingEvent.Heard] has
 * the careful ones.
 *
 * A turn that was only noise ends with an empty [HearingEvent.Partial] instead of a [HearingEvent.Heard].
 */
class TurnListener(
    private val detector: SpeechDetector,
    private val recogniser: Recogniser,
    silenceMs: Int,
    private val second: SecondHearing? = null,
    /** Whether [recogniser] knows more languages than English. */
    private val anyLanguage: Boolean = false,
    private val onEvent: (HearingEvent) -> Unit,
) {
    private val turns = TurnDetector(silenceMs)
    private val meter = LevelMeter()
    private val preRoll = ArrayDeque<FloatArray>()
    private val turn = ArrayList<FloatArray>()
    private var speaking = false
    private var latest = ""
    private var shown = ""

    init {
        detector.reset()
    }

    /** Takes ownership of [window], which must hold exactly [WINDOW_SAMPLES]. */
    fun accept(window: FloatArray) {
        require(window.size == WINDOW_SAMPLES)
        onEvent(HearingEvent.Level(meter.accept(window)))
        val change = turns.accept(detector.probability(window), patient = speaking && soundsUnfinished(shown))
        if (!speaking) {
            preRoll.addLast(window)
            if (preRoll.size > PRE_ROLL_WINDOWS) preRoll.removeFirst()
        }
        when (change) {
            TurnChange.Started -> {
                speaking = true
                latest = ""
                shown = ""
                onEvent(HearingEvent.SpeechStarted)
                recogniser.start()
                val opening = FloatArray(preRoll.size * WINDOW_SAMPLES)
                preRoll.forEachIndexed { index, part -> part.copyInto(opening, index * WINDOW_SAMPLES) }
                preRoll.clear()
                turn.clear()
                keep(opening)
                show(recogniser.accept(opening))
            }
            TurnChange.None -> if (speaking) {
                keep(window)
                show(recogniser.accept(window))
            }
            TurnChange.Ended -> {
                speaking = false
                keep(window)
                recogniser.accept(window)
                val text = checked(Transcript.tidy(recogniser.finish(), anyLanguage))
                onEvent(if (Transcript.isMeaningful(text)) HearingEvent.Heard(text) else HearingEvent.Partial(""))
            }
        }
    }

    private fun keep(samples: FloatArray) {
        if (second != null) turn += samples
    }

    /** The careful words for this turn, or the [quick] ones when there are none or many seem to be missing. */
    private fun checked(quick: String): String {
        // The careful hearing may only know English.
        if (second == null || !Transcript.isMeaningful(quick) || languageOf(quick) != null) return quick.also { turn.clear() }
        val samples = FloatArray(turn.sumOf { it.size })
        var at = 0
        for (part in turn) {
            part.copyInto(samples, at)
            at += part.size
        }
        turn.clear()
        val careful = Transcript.tidy(second.hear(samples), anyLanguage = true)
        return if (languageOf(careful) != null || words(careful) * 5 >= words(quick) * 3) careful else quick
    }

    private fun words(text: String) = text.split(' ').count { word -> word.any(Char::isLetterOrDigit) }

    private fun show(raw: String) {
        if (raw == latest) return
        latest = raw
        val text = Transcript.tidy(raw, anyLanguage)
        if (text.isEmpty() || text == shown) return
        shown = text
        onEvent(HearingEvent.Partial(text))
    }

    private companion object {
        /** About 420 ms, which includes the 100 ms that the turn detector needs to notice speech. */
        const val PRE_ROLL_WINDOWS = 13
    }
}
