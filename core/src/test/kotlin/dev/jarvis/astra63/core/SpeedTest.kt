package dev.jarvis.astra63.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTest {
    private val smooth = Frames(60.0, 4.0, 20.0, 0.0)
    private val steps = listOf(Step("being sure", 0.5), Step("waiting", 0.0), Step("thinking", 1.6))
    private fun stretch(name: String, ball: Frames? = smooth, page: Frames? = null, chip: Double? = 0.3, onProcessor: Boolean = false) = Stretch(name, ball, onProcessor, 3.2, page, 0.6, chip)

    @Test fun countsPicturesAndTheirWork() {
        val seen = Frames.of(List(29) { 16.0 } + 36.0, List(30) { it.toDouble() }, List(30) { it < 3 })!!
        assertEquals(60.0, seen.perSecond, 0.1)
        assertEquals(15.0, seen.work, 0.0)
        assertEquals(36.0, seen.worst, 0.0)
        assertEquals(0.1, seen.late, 0.0)
    }

    @Test fun aFewPicturesSayNothing() = assertNull(Frames.of(List(5) { 16.0 }, List(5) { 1.0 }, List(5) { false }))

    @Test fun aPauseIsNoDelay() {
        val gaps = List(20) { 16.0 } + 200.0 + 80.0
        val seen = Frames.moving(gaps, List(21) { 9.0 } + 70.0, List(21) { false } + true)!!
        assertEquals(21 * 1000 / 400.0, seen.perSecond, 0.01)
        assertEquals(70.0, seen.worst, 0.0)
        assertEquals(1 / 21.0, seen.late, 0.001)
    }

    @Test fun nothingMayFallBelowSixty() {
        assertFalse(stretch("Home", page = smooth.copy(perSecond = 59.1)).jerks)
        val less = smooth.copy(perSecond = 52.0)
        assertTrue(stretch("Home", ball = less).jerks)
        assertTrue(stretch("Scrolling", page = less).jerks)
    }

    @Test fun aMomentOfStandingStillIsntHiddenByTheRest() {
        assertEquals(30 * 1000 / (29 * 16.0 + 300), lowest(List(200) { 16.0 } + 300.0 + List(200) { 16.0 })!!, 0.01)
        assertNull(lowest(List(10) { 16.0 }))
    }

    @Test fun namesWhatHeldItUpMost() {
        val found = delays(listOf("the screen" to 20.0, "the chip" to 40.0, "the chip" to 90.0, "the screen" to 21.0, "the screen" to 22.0))
        assertEquals(listOf(Delay("the chip", 90.0, 2), Delay("the screen", 22.0, 3)), found)
        val slow = stretch("Thinking", smooth.copy(perSecond = 41.0)).copy(delays = found)
        assertEquals("ball 3.2 ms, slow because the chip, 2 times, for up to 90 ms", slow.details)
        assertEquals("ball 3.2 ms, at 72% sharpness, lowest 44/s, late: the chip, 2 times, for up to 90 ms", stretch("Menu").copy(delays = found, fine = 0.72, lowest = 44.0).details)
    }

    @Test fun saysWhatIsWrongAndWhy() {
        assertEquals("Everything kept to 60 pictures a second.", verdict(listOf(stretch("Home")), Hindrances()))
        val slow = smooth.copy(perSecond = 20.0, work = 41.0)
        assertEquals(
            "Home, Thinking and Menu fell below 60 pictures a second. The battery saver is on and slows the phone down.",
            verdict(listOf(stretch("Home", slow, onProcessor = true), stretch("Thinking", slow, onProcessor = true), stretch("Menu", slow, chip = 0.97)), Hindrances(saving = true)),
        )
        assertEquals(
            "Everything kept to 60 pictures a second. I began to answer 2.1 s after a question. Most of that went into thinking.",
            verdict(listOf(stretch("Home")), Hindrances(), steps),
        )
        assertEquals("From question to answer: 0.5 s being sure, 1.6 s thinking.", steps.said())
        assertEquals("ball 41.0 ms on the processor, slow because the processor needs 41 ms to draw me", stretch("Home", slow, onProcessor = true).details)
        assertTrue(verdict(emptyList(), Hindrances(developer = true)).endsWith("Install the one from GitHub."))
    }

    @Test fun tellsWhatAPictureCosts() {
        assertEquals("ball 3.2 ms, page 5.0 ms", stretch("Menu", page = smooth.copy(work = 5.0)).details)
        assertEquals("ball 3.2 ms, page 5.0 ms, 2.5 on the chip", stretch("Menu", page = smooth.copy(work = 5.0)).copy(pageChip = 2.5).details)
        assertEquals("ball 4.0 ms on the processor, 12 words/s", stretch("Thinking", onProcessor = true).copy(words = 11.6).details)
        assertEquals("ball 4.0 ms on the processor, 20% of the time on the chip", stretch("Thinking", onProcessor = true).copy(shared = 0.2).details)
        assertEquals("ball 4.0 ms on the processor", stretch("Thinking", onProcessor = true).copy(shared = 0.0).details)
        assertEquals("First word after 1.2 s, ball 3.2 ms", stretch("Thinking").copy(found = "first word after 1.2 s").details)
    }
}
