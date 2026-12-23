package dev.jarvis.astra63.core.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NonsenseGuardTest {
    private fun run(guard: NonsenseGuard, vararg pieces: String) = pieces.joinToString("") { guard.filter(it) } + guard.rest()

    @Test fun nothingOfTheFillerIsShown() {
        for (pieces in listOf(arrayOf("[multimodal]", "<unused41>", "<unused5>"), arrayOf("<unu", "sed4", "1>", "<tool|>"), arrayOf("<mask>", "Paris"))) {
            val guard = NonsenseGuard()
            assertEquals("", run(guard, *pieces))
            assertTrue(guard.found)
        }
    }

    @Test fun whatCameBeforeItIsShown() {
        val guard = NonsenseGuard()
        assertEquals("Paris ", run(guard, "Paris ", "<unused", "3>", "is"))
        assertTrue(guard.found)
    }

    @Test fun ordinaryTextSurvives() {
        for (pieces in listOf(arrayOf("a <", " b and [", "1] end"), arrayOf("List<", "un", "signed>"), arrayOf("ends with <"), arrayOf("<b>", "bold</b> [m", "ore]"))) {
            val guard = NonsenseGuard()
            assertEquals(pieces.joinToString(""), run(guard, *pieces))
            assertFalse(guard.found)
        }
    }
}
