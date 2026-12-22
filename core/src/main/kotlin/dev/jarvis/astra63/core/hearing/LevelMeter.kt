package dev.jarvis.astra63.core.hearing

import kotlin.math.log10
import kotlin.math.sqrt

/** Turns raw loudness into a steady 0 to 1 value: quick to rise, slow to fall. */
class LevelMeter {
    private var level = 0f

    fun accept(samples: FloatArray): Float {
        if (samples.isEmpty()) return level
        var sum = 0.0
        for (sample in samples) sum += sample * sample
        val decibels = 20 * log10(sqrt(sum / samples.size).coerceAtLeast(1e-6))
        val target = ((decibels - QUIET_DB) / (LOUD_DB - QUIET_DB)).coerceIn(0.0, 1.0).toFloat()
        level += (target - level) * if (target > level) RISE else FALL
        return level
    }

    private companion object {
        // Android's VOICE_RECOGNITION source is quiet: close speech arrives near -30 dB, a still room near -65 dB.
        const val QUIET_DB = -65.0
        const val LOUD_DB = -20.0
        const val RISE = 0.6f
        const val FALL = 0.15f
    }
}
