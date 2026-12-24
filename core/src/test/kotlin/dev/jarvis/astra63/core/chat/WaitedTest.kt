package dev.jarvis.astra63.core.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaitedTest {
    private var now = 5_000L

    @Test fun `adds up what the owner waited for`() {
        val waited = Waited(quietMs = 512, hearingMs = 90, begun = true) { now }
        now += 40
        waited.written()
        assertNull(waited.describe())
        now += 60
        waited.said()
        now += 900
        waited.written()
        waited.said()
        assertEquals(702L, waited.totalMs)
        assertEquals(
            "From your last word to my first took 0.70 s: 0.51 s to be sure that you had finished, 0.09 s to hear it again, 0.04 s until I knew my first words and 0.06 s to say them. I had begun while you paused.",
            waited.describe(),
        )
    }

    @Test fun `a command is said before it is written`() {
        val waited = Waited(700, 0, false) { now }
        now += 30
        waited.said()
        now += 10
        waited.written()
        assertEquals("From your last word to my first took 0.73 s: 0.70 s to be sure that you had finished, 0.00 s to hear it again, 0.03 s until I knew my first words and 0.00 s to say them.", waited.describe())
    }
}
