package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.HearingEvent
import dev.jarvis.astra63.core.language.languageOf
import java.util.concurrent.Callable
import java.util.concurrent.ExecutorService
import java.util.concurrent.Future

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
 * the careful ones. That takes a moment. With somewhere [aside] to do it, it begins as soon as the owner pauses, and is
 * usually done when the pause turns out to be the end.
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
    private val aside: ExecutorService? = null,
    private val onEvent: (HearingEvent) -> Unit,
) {
    private val turns = TurnDetector(silenceMs)
    private val meter = LevelMeter()
    private val preRoll = ArrayDeque<FloatArray>()
    private val turn = ArrayList<FloatArray>()
    private var speaking = false
    private var latest = ""
    private var shown = ""

    /** The careful words for the turn so far, or null when the owner has gone on speaking. */
    private var early: Future<String>? = null

    init {
        detector.reset()
    }

    /** Takes ownership of [window], which must hold exactly [WINDOW_SAMPLES]. */
    fun accept(window: FloatArray) {
        require(window.size == WINDOW_SAMPLES)
        onEvent(HearingEvent.Level(meter.accept(window)))
        val change = turns.accept(detector.probability(window), patient = speaking && soundsUnfinished(shown), complete = speaking && asksAll())
        if (!speaking) {
            preRoll.addLast(window)
            if (preRoll.size > PRE_ROLL_WINDOWS) preRoll.removeFirst()
        }
        when (change) {
            TurnChange.Started -> {
                speaking = true
                latest = ""
                shown = ""
                early = null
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
                hearEarly()
            }
            TurnChange.Ended -> {
                speaking = false
                keep(window)
                val text = heardEarly() ?: recogniser.run {
                    accept(window)
                    checked(Transcript.tidy(finish(), anyLanguage))
                }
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
        if (second == null || !worthAgain(quick)) return quick.also { turn.clear() }
        val samples = wholeTurn()
        turn.clear()
        val careful = Transcript.tidy(second.hear(samples), anyLanguage = true)
        return if (hasEnough(careful, quick)) careful else quick
    }

    private fun worthAgain(quick: String) = Transcript.isMeaningful(quick) && languageOf(quick) == null
    private fun hasEnough(careful: String, quick: String) = languageOf(careful) != null || words(careful) * 5 >= words(quick) * 3

    private fun wholeTurn(): FloatArray {
        val samples = FloatArray(turn.sumOf { it.size })
        var at = 0
        for (part in turn) {
            part.copyInto(samples, at)
            at += part.size
        }
        return samples
    }

    /** Hears the turn again while nobody knows yet whether it is over. */
    private fun hearEarly() {
        if (turns.quietMs == 0) early = null
        if (early != null || aside == null || second == null || turns.quietMs < PAUSE_MS || !worthAgain(shown)) return
        val samples = wholeTurn()
        early = aside.submit(Callable { Transcript.tidy(second.hear(samples), anyLanguage = true) })
    }

    /** What was heard again in the pause that ended this turn, or null when that is of no use. The quick words then needn't be finished. */
    private fun heardEarly(): String? {
        val careful = early?.get() ?: return null
        early = null
        return careful.takeIf { Transcript.isMeaningful(it) && hasEnough(it, shown) }?.also { turn.clear() }
    }

    /** Whether the careful words are a whole question. Only they have marks that can be relied on. */
    private fun asksAll(): Boolean {
        val careful = early?.takeIf { it.isDone }?.get() ?: return false
        return careful.endsWith('?') && words(careful) >= FEWEST_ASKED && hasEnough(careful, shown) && !soundsUnfinished(careful.trimEnd('?'))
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

        /** Longer than the rests between words. */
        const val PAUSE_MS = 250
        const val FEWEST_ASKED = 4
    }
}
