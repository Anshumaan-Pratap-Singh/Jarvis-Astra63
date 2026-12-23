package dev.jarvis.astra63.core.chat

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

class NamesTest {
    @Test fun eachKnowsItsBody() {
        for ((name, body) in listOf("Iris" to "a living 3D eye", "Plato" to "a 3D stone head", "Brahma" to "a 3D face made of dots")) assertTrue(name, body in systemText("Monday", "", name))
        assertFalse("without a character there is nothing to see", "3D" in systemText("Monday", ""))
    }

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

    @Test fun sayWhoTheyAre() {
        for (said in listOf("Who are you?", "what's your name", "Hey, what is your name?", "Hi who are you then", "What should I call you?", "Who am I talking to?")) {
            assertEquals(said, "I’m Plato, your private assistant. I live on this phone.", whoAnswers(said, "Plato"))
        }
        assertEquals("No, I’m Brahma, your private assistant. I live on this phone.", whoAnswers("Are you Iris?", "Brahma"))
        assertEquals("Yes, I’m Brahma, your private assistant. I live on this phone.", whoAnswers("You're Brahma, right?", "Brahma"))
        for (said in listOf("Who was Plato?", "Who are you calling?", "What is your name for this shape?", "Are you ready?", "Who are the Beatles?")) assertEquals(said, null, whoAnswers(said, "Plato"))
    }

    @Test fun oneNeverGoesOnAsAnother() {
        val before = listOf(Exchange(1, "Who are you?", "I'm Iris, your assistant. I am Iris."), Exchange(2, "Who taught Aristotle?", "Plato did. I’m glad to help."))
        assertEquals(listOf("I'm Plato, your assistant. I am Plato.", "Plato did. I’m glad to help."), before.saidBy("Plato").map { it.reply })
        assertEquals("Iris’s sister", "I am Iris’s sister", listOf(Exchange(1, "", "I am Iris’s sister")).saidBy("Plato").single().reply)
    }
}
