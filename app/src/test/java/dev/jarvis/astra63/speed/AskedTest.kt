package dev.jarvis.astra63.speed

import dev.jarvis.astra63.core.films.Said
import kotlin.math.abs
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The question that the speed test asks him. */
class AskedTest {
    @Test fun `another number of samples a second keeps its length and height`() {
        val sound = Said(ShortArray(44_100) { if (it < 22_050) 9_000 else 0 }, 44_100).at(16_000)
        assertEquals(16_000, sound.size)
        assertEquals(9_000, sound[4_000].toInt())
        assertEquals(0, sound[12_000].toInt())
        assertEquals("also with more than before", 32_000, Said(ShortArray(22_050) { 5 }, 11_025).at(16_000).size)
    }

    @Test fun `it is heard no sooner than it is said`() = runTest {
        // Half a second of sound, and as much silence.
        val asked = Asked(Said(ShortArray(16_000) { if (it < 8_000) 9_000 else 0 }, 16_000)) { currentTime + 1 }
        val samples = ShortArray(1_600)
        val loud = List(20) {
            asked.read(samples)
            samples.maxOf { abs(it.toInt()) } > 1_000
        }
        assertEquals("quiet, then the question, then quiet", List(5) { false } + List(5) { true } + List(10) { false }, loud)
        assertEquals(2_000L, currentTime)
        assertEquals("its last word", 1_001L, asked.overMs)
        assertTrue(asked.loudness < 0.01f)
    }
}
