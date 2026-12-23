package dev.jarvis.astra63.core.chat

import org.junit.Test
import org.junit.Assert.assertEquals

class NamesTest {
    @Test fun eachGoesByItsOwnName() = assertEquals("You are Plato, ", systemText("Monday", "", "Plato").take(15))

    @Test fun leavesOutTheNameOfWhoeverIsAsked() {
        for ((said, meant) in mapOf(
            "Hey Plato, set a timer for ten minutes" to "Hey, set a timer for ten minutes",
            "hey iris what's the time" to "hey what's the time",
            "Iris, note this: buy milk" to "note this: buy milk",
            "Brahma note this down" to "note this down",
            "Plato can you turn on the torch" to "can you turn on the torch",
            "Turn on the torch, Brahma." to "Turn on the torch.",
            "Hello Iris" to "Hello",
        )) assertEquals(meant, withoutName(said))
    }

    @Test fun keepsANameThatIsTalkedAbout() {
        for (said in listOf(
            "Plato was a pupil of Socrates", "Who was Plato?", "What did Plato, the philosopher, teach?", "Tell me about Brahma", "Iris is my sister",
            "Plato, Aristotle and Socrates", "Compare Socrates, Aristotle and Plato", "Plato", "Iris, who lives in Leeds, is my aunt",
        )) assertEquals(said, withoutName(said))
    }
}
