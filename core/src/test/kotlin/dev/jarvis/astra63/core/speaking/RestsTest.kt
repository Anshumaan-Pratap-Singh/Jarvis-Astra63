package dev.jarvis.astra63.core.speaking

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RATE = 24_000

class RestsTest {
    private fun loud(ms: Int, by: Short = 9_000) = ShortArray(RATE * ms / 1000) { by }
    private fun quiet(ms: Int) = ShortArray(RATE * ms / 1000) { 40 }

    @Test fun silenceAroundTheWordsGoesAndLongRestsGetShorter() {
        val rested = rested(quiet(500) + loud(300) + quiet(440) + loud(200) + quiet(600), RATE, 240)
        assertEquals(300 + 240 + 200 + 20f, rested.size * 1000f / RATE, 1f)
        val run = rested.dropWhile { it.toInt() == 40 }.dropWhile { it.toInt() != 40 }.takeWhile { it.toInt() == 40 }
        assertEquals(240f, run.size * 1000f / RATE, 1f)
    }

    @Test fun shortRestsStay() {
        val said = loud(100) + quiet(200) + loud(50, 200) + quiet(230) + loud(100)
        assertArrayEquals(said, rested(said, RATE, 240))
    }

    @Test fun aLoneClickAtEitherEndGoes() {
        val said = loud(300) + quiet(200) + loud(200)
        assertArrayEquals(rested(quiet(100) + said + quiet(100), RATE, 240), rested(quiet(50) + loud(1) + quiet(330) + said + quiet(330) + loud(2) + quiet(50), RATE, 240))
        val short = loud(15) + quiet(100) + said
        assertArrayEquals("a T just before the rest of its word stays", short, rested(short, RATE, 240))
    }

    @Test fun silenceAloneIsNothing() {
        assertEquals(0, rested(quiet(700), RATE, 240).size)
        assertTrue(rested(ShortArray(0), RATE, 240).isEmpty())
    }
}
