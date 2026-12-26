package dev.jarvis.astra63.core.hearing

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

class CarefulHearingTest {
    private val turn = FloatArray(16_000) { (0.5 * sin(2 * PI * 200 * it / SAMPLE_RATE)).toFloat() }
    private val other = FloatArray(16_000) { (0.3 * sin(2 * PI * 930 * it / SAMPLE_RATE)).toFloat() }
    private val both = FloatArray(16_000) { turn[it] + other[it] }

    private class Model(private val answer: Hearing) : HearingModel {
        var heard: FloatArray? = null
        override fun hear(samples: FloatArray): Hearing {
            heard = samples
            return answer
        }
    }

    private class Filter(private val kept: FloatArray) : VoiceFilter {
        override fun begin() = Unit
        override fun follow(samples: FloatArray) = Unit
        override fun kept() = kept
    }

    private class Speech(private val probability: Float) : SpeechDetector {
        override fun probability(window: FloatArray) = probability
        override fun reset() = Unit
    }

    @Test
    fun theSurerOneIsRight() {
        val doubtful = Model(Hearing("Low pits lazily", -0.4f))
        assertEquals("Lapis lazuli", CarefulHearing(doubtful, Model(Hearing("Lapis lazuli", -0.05f))).hear(turn))
        assertEquals("Low pits lazily", CarefulHearing(doubtful, Model(Hearing("Lapis", -0.6f))).hear(turn))
        assertEquals("Low pits lazily", CarefulHearing(doubtful, Model(Hearing("", 0f))).hear(turn))
        assertEquals("Low pits lazily", CarefulHearing(doubtful).hear(turn))
    }

    @Test
    fun anEasyTurnNeedsNoSecondLook() {
        val checker = Model(Hearing("something else", 0f))
        assertEquals("Hello", CarefulHearing(Model(Hearing("Hello", -0.02f)), checker, Filter(turn), Speech(0f)).hear(turn))
        assertEquals(null, checker.heard)
        // Noise was taken out, so it wasn't easy.
        assertEquals("something else", CarefulHearing(Model(Hearing("Hello", -0.02f)), checker, Filter(turn), Speech(0f)).hear(both))
    }

    @Test
    fun withSomebodyElseSpeakingOnlyTheOwnerIsHeard() {
        val (first, checker) = Model(Hearing("a", -1f)) to Model(Hearing("b", -0.5f))
        // The filter makes what it keeps a little louder, which must not count as somebody else.
        val kept = FloatArray(turn.size) { turn[it] * 1.1f }
        assertEquals("b", CarefulHearing(first, checker, Filter(kept), Speech(0.9f)).hear(both))
        assertArrayEquals(kept, first.heard, 0f)
        assertArrayEquals(kept, checker.heard, 0f)
    }

    @Test
    fun noiseIsLeftInBecauseTheFilterCostsWords() {
        val first = Model(Hearing("a", 0f))
        CarefulHearing(first, null, Filter(turn), Speech(0.2f)).hear(both)
        assertSame(both, first.heard)
    }

    @Test
    fun anOwnerWhomTheFilterDoesNotRecogniseIsHeardWithoutIt() {
        val first = Model(Hearing("a", 0f))
        CarefulHearing(first, null, Filter(FloatArray(turn.size) { turn[it] * 0.1f }), Speech(1f)).hear(both)
        assertSame(both, first.heard)
    }
}
