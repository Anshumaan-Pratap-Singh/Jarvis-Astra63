package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.HearingEvent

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

/**
 * Turns microphone windows into [HearingEvent]s. Keeps a short pre-roll in memory so the first word
 * is not clipped, and gives the recogniser nothing at all while nobody is speaking.
 *
 * A turn that was only noise ends with an empty [HearingEvent.Partial] instead of a [HearingEvent.Heard].
 */
class TurnListener(
    private val detector: SpeechDetector,
    private val recogniser: Recogniser,
    silenceMs: Int,
    private val onEvent: (HearingEvent) -> Unit,
) {
    private val turns = TurnDetector(silenceMs)
    private val meter = LevelMeter()
    private val preRoll = ArrayDeque<FloatArray>()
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
        val change = turns.accept(detector.probability(window))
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
                show(recogniser.accept(opening))
            }
            TurnChange.None -> if (speaking) show(recogniser.accept(window))
            TurnChange.Ended -> {
                speaking = false
                recogniser.accept(window)
                val text = Transcript.tidy(recogniser.finish())
                onEvent(if (Transcript.isMeaningful(text)) HearingEvent.Heard(text) else HearingEvent.Partial(""))
            }
        }
    }

    private fun show(raw: String) {
        if (raw == latest) return
        latest = raw
        val text = Transcript.tidy(raw)
        if (text.isEmpty() || text == shown) return
        shown = text
        onEvent(HearingEvent.Partial(text))
    }

    private companion object {
        /** About 420 ms, which includes the 100 ms that the turn detector needs to notice speech. */
        const val PRE_ROLL_WINDOWS = 13
    }
}
