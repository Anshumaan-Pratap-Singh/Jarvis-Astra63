package dev.jarvis.astra63.core.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NameTest {
    @Test fun goesByItsOwnName() {
        assertTrue(systemText("Monday", "", "Plato").startsWith("You are Plato, "))
    }

    @Test fun answersToItsOwnNameOnly() {
        assertEquals("draw a cat", unaddressed("Hey Iris, draw a cat", "Iris"))
        assertEquals("what time is it?", unaddressed("what time is it, Brahma?", "Brahma"))
        assertEquals("set a timer", unaddressed("Plato, set a timer", "Plato"))
        // Someone or something else with that name.
        for (said in listOf("Plato was a philosopher", "Who is Plato?", "Draw an iris", "Hey Iris", "Tell me about Brahma’s heads")) for (name in listOf("Iris", "Plato", "Brahma")) assertEquals(said, unaddressed(said, name))
    }
}
