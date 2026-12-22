package dev.jarvis.astra63.core.hearing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LevelMeterTest {
    private fun tone(amplitude: Float) = FloatArray(WINDOW_SAMPLES) { if (it % 2 == 0) amplitude else -amplitude }

    @Test
    fun staysInRange() {
        val meter = LevelMeter()
        for (amplitude in listOf(0f, 1e-9f, 0.001f, 1f, 50f, 0f)) {
            repeat(30) { assertTrue(meter.accept(tone(amplitude)) in 0f..1f) }
        }
    }

    @Test
    fun silenceIsZeroAndLoudSpeechIsNearOne() {
        val meter = LevelMeter()
        assertEquals(0f, meter.accept(tone(0f)))
        repeat(10) { meter.accept(tone(0.3f)) }
        assertTrue(meter.accept(tone(0.3f)) > 0.95f)
    }

    @Test
    fun risesFasterThanItFalls() {
        val meter = LevelMeter()
        val rise = meter.accept(tone(0.3f))
        repeat(20) { meter.accept(tone(0.3f)) }
        val fall = 1f - meter.accept(tone(0f))
        assertTrue(rise > 3 * fall)
    }

    @Test
    fun anEmptyReadKeepsTheLevel() {
        val meter = LevelMeter()
        val level = meter.accept(tone(0.1f))
        assertEquals(level, meter.accept(FloatArray(0)))
    }
}
