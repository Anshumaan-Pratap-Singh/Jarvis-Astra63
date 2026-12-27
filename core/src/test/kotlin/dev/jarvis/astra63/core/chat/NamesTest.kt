package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.memory.aboutOwner
import dev.jarvis.astra63.core.memory.namesOwner
import dev.jarvis.astra63.core.memory.toldToOwner
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue

class NamesTest {
    @Test fun eachKnowsItsBody() {
        for ((name, body) in listOf("Iris" to "a pink 3D ball of dots", "Plato" to "a blue 3D ball of dots", "Brahma" to "an orange 3D ball of dots")) {
            assertTrue(name, body in bodyNote("What do you look like?", name)!!)
            assertFalse("a small model would describe itself in every reply", "3D" in systemText("Monday", "", name))
        }
        assertTrue("the face of Albert Einstein, after a statue. You are still Iris" in bodyNote("What do you look like?", "Iris", "einstein")!!)
        assertNull("without a character there is nothing to see", bodyNote("What do you look like?", "Jarvis"))
        assertNull(bodyNote("How far away is the Moon?", "Plato"))
        assertTrue("*smile*" in bodyNote("Smile and tell me a joke", "Plato")!!)
    }

    @Test fun eachGoesByItsOwnName() = assertEquals("You are Plato. ", systemText("Monday", "", "Plato").take(15))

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
        for (said in listOf(
            "what's your name", "Hey, what is your name?", "What should I call you?", "whats your name", "what is ur name?", "Your name?", "Can you tell me your name?", "What's your name again?", "What do they call you?", "Do you know your name?",
            "Tell me your name please", "Plato, what's your name?", "What was your name?", "Do you have a name?", "I asked for your name", "What are you called?", "may I know your name", "Say your name.", "No, what is your name", "what is your real name",
        )) assertEquals(said, "I’m Plato.", whoAnswers(said, "Plato"))
        for (said in listOf("Who are you?", "Hi who are you then", "Who am I talking to?", "who r u", "Introduce yourself", "Who's this?")) assertEquals(said, "I’m Plato, and I live on this phone.", whoAnswers(said, "Plato"))
        assertEquals("No, I’m Brahma.", whoAnswers("Are you Iris?", "Brahma"))
        assertEquals("Yes, I’m Brahma.", whoAnswers("You're Brahma, right?", "Brahma"))
        for (said in listOf(
            "Who was Plato?", "Who are you calling?", "What is your name for this shape?", "Are you ready?", "Who are the Beatles?", "What is my name?", "Do you know my name?", "Who am I?", "What's your name and who made you?", "Your name is on the list",
            "What do you call a group of crows?", "Who is this song by?",
        )) assertEquals(said, null, whoAnswers(said, "Plato"))
    }

    @Test fun oneNeverGoesOnAsAnother() {
        val before = listOf(
            Exchange(1, "Who are you?", "I'm Iris, your assistant. I am Iris."), Exchange(2, "Who taught Aristotle?", "Plato did. I’m glad to help."), Exchange(3, "What is your name?", "My name is Rowan Hale."),
            Exchange(4, "Who are you?", "I’m Plato, your private assistant. I live on this phone."), Exchange(5, "Good morning", "I'm Plato, your private assistant."),
        )
        assertEquals(listOf("I'm Plato, your assistant. I am Plato.", "Plato did. I’m glad to help.", "My name is Plato.", "I’m Plato.", "I’m here."), before.saidBy("Plato", listOf("Rowan", "Hale")).map { it.reply })
        assertEquals("Iris’s sister", "I am Iris’s sister", listOf(Exchange(1, "", "I am Iris’s sister")).saidBy("Plato").single().reply)
    }

    @Test fun theOwnersNameIsNeverYours() {
        assertEquals("The owner's name is Rowan Hale.", aboutOwner(toldToOwner("My name is Rowan Hale")))
        assertEquals("Everyone calls the owner Ro.", aboutOwner(toldToOwner("Everyone calls me Ro")))
        assertFalse(namesOwner(toldToOwner("My cat's name is Biscuit")))
        assertTrue("What I told you before, in my own words" in messageText("Who is Rowan?", listOf(Memory("1", "My name is Rowan", 0, 0)), emptyList()))
    }
}
