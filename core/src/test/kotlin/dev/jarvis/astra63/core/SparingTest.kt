package dev.jarvis.astra63.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SparingTest {
    private val saved = HashMap<String, String>()
    private var pictures = 0
    private var eases = false
    private fun sparing() = Sparing(saved::get, { name, text -> saved[name] = text }, { pictures }, { eases = it })

    /** One answer of a hundred pieces, for which he moved at whatever pace he was told. Returns that pace. */
    private fun Sparing.answer(atFull: Double, atHalf: Double, pieces: Int = 100, seen: Boolean = true): Boolean {
        begin("a model")
        val rate = if (eases) atHalf else atFull
        if (seen) pictures += (pieces / rate * if (eases) 30 else 60).toInt()
        wrote(pieces, rate)
        return eases
    }

    @Test fun movesLessOnlyWhereThatMakesHimThinkFaster() {
        val sparing = sparing()
        assertEquals("They take turns", listOf(false, true, false, true, false, true, false, true), List(8) { sparing.answer(10.0, 12.0) })
        assertTrue(sparing.answer(10.0, 12.0))
        assertEquals("While I move at the full pace I write 10.0 pieces of words a second, and 12.0 at half of it: so I move half as often while I think.", sparing.describe())
        assertTrue("It is remembered", sparing().answer(10.0, 12.0))
    }

    @Test fun keepsMovingSmoothlyWhenItMakesNoDifference() {
        val sparing = sparing()
        repeat(8) { sparing.answer(10.0, 10.5) }
        repeat(3) { assertFalse(sparing.answer(10.0, 10.5)) }
    }

    @Test fun learnsNothingFromShortAnswersOrWhenNobodySeesHim() {
        val sparing = sparing()
        repeat(9) { sparing.answer(10.0, 12.0, pieces = 20) }
        repeat(9) { sparing.answer(10.0, 12.0, seen = false) }
        assertTrue(saved.isEmpty())
        assertNull(sparing.describe())
    }

    @Test fun aComparisonThatTheOwnerAskedForCountsAtOnce() {
        val sparing = sparing()
        sparing.force(true)
        assertTrue(eases)
        sparing.begin("a model")
        assertTrue("Nothing else changes it meanwhile", eases)
        sparing.settle("a model", true)
        sparing.force(null)
        assertFalse(eases)
        assertTrue(sparing.answer(10.0, 12.0))
        sparing.begin("another model")
        assertFalse(eases)
    }
}
