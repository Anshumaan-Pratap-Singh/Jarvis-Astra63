package dev.jarvis.astra63.core.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepeatGuardTest {
    private fun run(guard: RepeatGuard, vararg pieces: String) = pieces.joinToString("") { guard.filter(it) }

    @Test fun keepsOnlyTheFirstAnswer() {
        val whole = RepeatGuard()
        assertEquals("Paris.", run(whole, "Paris.", "</think>", "Paris."))
        assertTrue(whole.finished)
        assertEquals("Paris.", run(RepeatGuard(), "Par", "is.</th", "ink>Pa", "ris."))
    }

    @Test fun aTagBeforeTheAnswerIsOnlyRemoved() {
        val guard = RepeatGuard()
        assertEquals("\nParis.", run(guard, "</think>", "\nParis."))
        assertFalse(guard.finished)
    }

    @Test fun ordinaryAngleBracketsSurvive() {
        assertEquals("a < b and </b> end", run(RepeatGuard(), "a <", " b and <", "/b> end"))
    }
}
