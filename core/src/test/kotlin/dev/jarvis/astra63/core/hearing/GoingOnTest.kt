package dev.jarvis.astra63.core.hearing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoingOnTest {
    @Test fun `kind words and noise don't change the request`() {
        for (heard in listOf("", "Um", "Please.", "Thank you!", "Okay, thanks Plato.")) assertFalse(heard, goesOn(heard))
        for (heard in listOf("In London.", "And remind me at six", "Tomorrow", "Please do it now for me")) assertTrue(heard, goesOn(heard))
    }

    @Test fun `both halves become one request`() {
        assertEquals("What is the weather like in London?", goneOn("What is the weather like?", "In London."))
        assertEquals("What is the weather like tomorrow in Leeds?", goneOn("What is the weather like?", "Tomorrow in Leeds?"))
        assertEquals("Tell me about Rome and Athens.", goneOn("Tell me about Rome.", "And Athens."))
        assertEquals("Call Priya", goneOn("Call", "Priya"))
        assertEquals("I think I am late.", goneOn("I think", "I am late."))
        assertEquals("What is virtue?", goneOn("", "What is virtue?"))
    }
}
