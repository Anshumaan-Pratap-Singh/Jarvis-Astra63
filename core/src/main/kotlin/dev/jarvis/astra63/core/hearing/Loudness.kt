package dev.jarvis.astra63.core.hearing

import kotlin.math.abs
import kotlin.math.tanh

/**
 * Brings quiet speech up to the loudness that recognisers learned from. Android's microphone for recognition is quiet by
 * design: speech from arm's length can peak at a fiftieth of full scale, and words are then lost.
 *
 * The amount follows the loudest speech so far and changes slowly, so that it never pumps. It carries over from one turn
 * to the next, because the owner is usually as far away as before.
 */
class Loudness {
    private var peak = START_PEAK
    private var gain = TARGET / START_PEAK

    /** Call for each new turn. */
    fun start() {
        peak = maxOf(QUIETEST, peak * 0.7f)
    }

    fun raise(samples: FloatArray): FloatArray {
        val loudest = samples.maxOfOrNull { abs(it) } ?: return samples
        peak = maxOf(QUIETEST, peak * 0.995f)
        if (loudest > peak) peak = loudest
        val goal = gainFor(peak)
        val from = gain
        // Down at once when speech is louder than expected, and up gently.
        gain = if (goal < gain) goal else gain + (goal - gain) * 0.25f
        return FloatArray(samples.size) { i -> soft(samples[i] * (from + (gain - from) * i / samples.size)) }
    }

    companion object {
        private const val TARGET = 0.5f
        private const val START_PEAK = 0.06f

        /** Anything quieter is taken for the room, which must not be blown up into speech. */
        private const val QUIETEST = 0.02f

        private fun gainFor(peak: Float) = (TARGET / peak.coerceAtLeast(QUIETEST)).coerceIn(1f, 25f)

        /** Leaves ordinary sound alone and rounds off what would otherwise be cut. */
        private fun soft(value: Float) = if (abs(value) <= 0.8f) value else (if (value > 0) 1 else -1) * (0.8f + 0.2f * tanh((abs(value) - 0.8f) / 0.2f))

        /** What brings [samples] up as a whole. A single click must not decide, so it goes by the loudest thousandth. */
        fun gain(samples: FloatArray): Float {
            if (samples.isEmpty()) return 1f
            val sorted = FloatArray(samples.size) { abs(samples[it]) }.also { it.sort() }
            return gainFor(sorted[(sorted.size - 1 - sorted.size / 1_000).coerceAtLeast(0)])
        }

        /** The same for a whole turn that is over. */
        fun even(samples: FloatArray): FloatArray {
            val gain = gain(samples)
            return if (gain == 1f) samples else FloatArray(samples.size) { soft(samples[it] * gain) }
        }
    }
}
