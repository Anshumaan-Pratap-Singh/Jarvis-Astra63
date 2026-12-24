package dev.jarvis.astra63.core.speaking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PacingTest {
    @Test fun `nothing is known at first`() {
        assertEquals(0, Pacing(pace = 0f).workFor(100))
        assertEquals(Int.MAX_VALUE, Pacing(pace = 0f).lettersIn(10))
    }

    @Test fun `a longer piece takes longer, and what fits can be made in time`() {
        val pacing = Pacing(pace = 0f).apply { note(letters = 45, ms = 1_200) }
        assertTrue("with a reserve", pacing.workFor(45) in 1_201..1_500)
        assertTrue(pacing.workFor(90) in 2_000..2_700)
        for (ms in listOf(600L, 1_500L, 5_000L)) assertTrue(pacing.workFor(pacing.lettersIn(ms)) in ms - 40..ms)
    }

    @Test fun `a piece that was there already doesn't make the voice look fast`() {
        val pacing = Pacing(pace = 4f)
        val before = pacing.workFor(60)
        pacing.note(letters = 40, ms = 2)
        assertEquals(before, pacing.workFor(60))
        pacing.note(letters = 40, ms = 3_000)
        assertTrue("the phone is busy", pacing.workFor(60) > 2 * before)
    }
}
