package dev.jarvis.astra63.look.figure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AheadLineTest {
    private val line = AheadLine<Int>(14)
    private val dropped = ArrayList<Int>()

    @Test fun `they come one by one, and only when they are ready`() {
        repeat(3) { line.add(it) }
        assertEquals(0, line.next { it < 2 })
        assertEquals(1, line.next { it < 2 })
        assertNull("the chip still works on it", line.next { it < 2 })
        assertEquals(2, line.next())
        assertNull(line.next())
    }

    @Test fun `under a finger he soon catches up, but doesn't jump`() {
        repeat(14) { line.add(it) }
        val seen = ArrayList<Int>()
        while (line.size > 2) seen += line.next(quick = true, few = 2, dropped::add)!!
        assertEquals(listOf(2, 5, 8, 10, 12).take(seen.size), seen)
        assertEquals("nothing gets lost", (0..<14).toList(), (seen + dropped + generateSequence { line.next() }).sorted())
        assertEquals("three at once at most", 3, seen.zipWithNext { a, b -> b - a }.max())
    }

    @Test fun `nothing is left out for one that isn't ready`() {
        repeat(10) { line.add(it) }
        assertEquals(0, line.next(quick = true, few = 2, dropped::add) { it == 0 })
        assertEquals(emptyList<Int>(), dropped)
    }
}
