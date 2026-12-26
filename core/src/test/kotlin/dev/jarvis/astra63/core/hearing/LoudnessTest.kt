package dev.jarvis.astra63.core.hearing

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoudnessTest {
    private fun speech(peak: Float, samples: Int = WINDOW_SAMPLES) = FloatArray(samples) { peak * sin(2 * PI * 200 * it / SAMPLE_RATE).toFloat() }
    private fun FloatArray.peak() = maxOf { abs(it) }

    @Test fun `quiet speech becomes as loud as the recogniser expects`() {
        val loudness = Loudness()
        loudness.start()
        var last = 0f
        repeat(30) { last = loudness.raise(speech(0.03f)).peak() }
        assertTrue("$last", last in 0.2f..0.6f)
        assertEquals(0.5f, Loudness.even(speech(0.03f, 16_000)).peak(), 0.02f)
    }

    @Test fun `loud speech stays as it is and nothing is cut off`() {
        val loud = speech(0.7f)
        assertEquals(0.7f, Loudness.even(loud).peak(), 0.001f)
        val loudness = Loudness()
        repeat(10) { loudness.raise(speech(0.03f)) }
        assertTrue(loudness.raise(speech(0.9f)).peak() <= 1f)
        assertEquals(0.7f, loudness.raise(loud).peak(), 0.02f)
    }

    @Test fun `a silent room is not blown up, and a click does not decide`() {
        assertTrue(Loudness.even(speech(0.001f, 16_000)).peak() < 0.05f)
        val clicked = speech(0.03f, 16_000).also { it[500] = 0.9f }
        assertTrue(Loudness.even(clicked).drop(1_000).maxOf { abs(it) } > 0.4f)
    }

    @Test fun `a pause for a word is told from the end of a sentence`() {
        for (text in listOf("Remind me to", "Plot x squared plus", "Draw a picture of the", "I was thinking about the", "What is the difference between", "Tell me about Euler and")) assertTrue(text, soundsUnfinished(text))
        for (text in listOf("What is the capital of France", "Set a timer for ten minutes.", "Turn the torch on", "What are you looking for?", "Where do you come from", "Draw that", "What is that", "Stop", "")) assertFalse(text, soundsUnfinished(text))
    }

    @Test fun `an unfinished sentence gets more time`() {
        fun quietWindows(patient: Boolean): Int {
            val turns = TurnDetector(700)
            repeat(5) { turns.accept(1f) }
            return generateSequence(1) { it + 1 }.first { turns.accept(0f, patient) == TurnChange.Ended }
        }
        assertEquals(22, quietWindows(false))
        assertEquals(60, quietWindows(true))
    }
}
