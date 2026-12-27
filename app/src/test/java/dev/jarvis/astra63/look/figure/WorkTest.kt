package dev.jarvis.astra63.look.figure

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkTest {
    private val work = Work()

    /** So many pictures at the finest would take [whole] ms each, and are late when that is too long for a sixtieth of a second. */
    private fun draw(frames: Int, whole: Double) = repeat(frames) {
        val cost = whole * work.fine * work.fine
        work.judge(if (cost > 16) 17.0 else 0.0, cost)
    }

    @Test fun `a quick phone draws every point`() {
        draw(3_000, 8.0)
        assertEquals(1f, work.fine)
    }

    @Test fun `a busy phone gets a coarser picture within a second and a finer one later`() {
        draw(60, 20.0)
        assertTrue("${work.fine}", work.fine < 0.8f)
        draw(1_200, 6.0)
        assertEquals(1f, work.fine)
    }

    @Test fun `he doesn't go back and forth when it is only just too much`() {
        draw(120, 13.0)
        val fine = work.fine
        assertEquals(0.85f, fine)
        repeat(3_000) {
            draw(1, 13.0)
            assertEquals(fine, work.fine)
        }
    }

    @Test fun `something else that makes him late helps nobody for long`() {
        repeat(600) { work.judge(17.0, 5.0) }
        assertTrue(work.coarsest)
        draw(1_200, 5.0)
        assertEquals(1f, work.fine)
    }
}
