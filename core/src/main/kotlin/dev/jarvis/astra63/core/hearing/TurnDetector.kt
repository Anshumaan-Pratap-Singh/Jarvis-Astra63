package dev.jarvis.astra63.core.hearing

/** Speech input is 16 kHz mono throughout. */
const val SAMPLE_RATE = 16_000

/** The Silero detector scores speech in windows of 512 samples, or 32 ms. */
const val WINDOW_SAMPLES = 512
private const val WINDOW_MS = WINDOW_SAMPLES * 1_000 / SAMPLE_RATE

enum class TurnChange { None, Started, Ended }

/**
 * Finds where a spoken turn starts and ends from one speech probability per window.
 *
 * A turn starts after about 100 ms of speech, so clicks and taps do not open one. It ends after
 * [silenceMs] without speech, or at [maxTurnMs] so that a television cannot hold it open. [silenceMs] is
 * held between 0.5 and 5 seconds: any less cuts people off and clips the recogniser's last word.
 */
class TurnDetector(silenceMs: Int, maxTurnMs: Int = 30_000) {
    private val quietLimit = windows(silenceMs.coerceIn(500, 5_000))
    private val patientLimit = maxOf(quietLimit, windows(PATIENT_MS))
    private val turnLimit = windows(maxTurnMs)
    private var speaking = false
    private var onset = 0
    private var quiet = 0
    private var length = 0

    /** @param patient The words so far sound unfinished, so wait longer for the rest of them. */
    fun accept(probability: Float, patient: Boolean = false): TurnChange {
        if (!speaking) {
            onset = if (probability >= START) onset + 1 else (onset - 1).coerceAtLeast(0)
            if (onset < ONSET_WINDOWS) return TurnChange.None
            speaking = true
            quiet = 0
            length = onset
            return TurnChange.Started
        }
        length++
        quiet = if (probability >= CONTINUE) 0 else quiet + 1
        if (quiet < (if (patient) patientLimit else quietLimit) && length < turnLimit) return TurnChange.None
        speaking = false
        onset = 0
        return TurnChange.Ended
    }

    private fun windows(ms: Int) = (ms + WINDOW_MS - 1) / WINDOW_MS

    companion object {
        // Silero's own defaults: speech starts at 0.5 and only counts as over below 0.35.
        private const val START = 0.5f
        private const val CONTINUE = 0.35f
        private const val ONSET_WINDOWS = 3

        /** About as long as people pause for a word. */
        private const val PATIENT_MS = 1_900
    }
}
