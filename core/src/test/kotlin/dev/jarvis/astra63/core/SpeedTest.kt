package dev.jarvis.astra63.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeedTest {
    private val smooth = Frames(60.0, 4.0, 20.0, 0.0)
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

    @Test fun anEvenHalfPaceIsFineForHimButNotForAPage() {
        val half = smooth.copy(perSecond = 30.0)
        assertFalse(stretch("Home", ball = half).jerks)
        assertTrue(stretch("Scrolling", page = half).jerks)
    }

    @Test fun saysWhatIsWrongAndWhy() {
        assertEquals("Everything ran smoothly.", verdict(listOf(stretch("Home")), Hindrances()))
        val slow = smooth.copy(perSecond = 20.0, work = 41.0)
        assertEquals(
            "Home and Thinking jerked: the processor needs 41 ms to draw me. Menu jerked: the graphics chip seems to have too much to do. The battery saver is on and slows the phone down.",
            verdict(listOf(stretch("Home", slow, onProcessor = true), stretch("Thinking", slow, onProcessor = true), stretch("Menu", slow, chip = 0.97)), Hindrances(saving = true)),
        )
        assertEquals("Everything ran smoothly. I began to answer 2.1 s after a question.", verdict(listOf(stretch("Home")), Hindrances(), 2.1))
        assertTrue(verdict(emptyList(), Hindrances(developer = true)).endsWith("Install the one from GitHub."))
    }

    @Test fun tellsWhatAPictureCosts() {
        assertEquals("ball 3.2 ms, page 5.0 ms", stretch("Menu", page = smooth.copy(work = 5.0)).details)
        assertEquals("ball 3.2 ms, page 5.0 ms, 2.5 on the chip", stretch("Menu", page = smooth.copy(work = 5.0)).copy(pageChip = 2.5).details)
        assertEquals("ball 4.0 ms on the processor, 12 words/s", stretch("Thinking", onProcessor = true).copy(words = 11.6).details)
        assertEquals("First word after 1.2 s, ball 3.2 ms", stretch("Thinking").copy(found = "first word after 1.2 s").details)
    }
}
