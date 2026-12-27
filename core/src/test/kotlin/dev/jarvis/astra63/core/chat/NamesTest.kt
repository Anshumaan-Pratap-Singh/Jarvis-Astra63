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
    @Test fun knowsItsBody() {
        assertTrue("ball of dots" in bodyNote("What do you look like?", "Saraswati")!!)
        assertFalse("a small model would describe itself in every reply", "ball of dots" in systemText("Monday", "", "Saraswati"))
        assertTrue("the face of Albert Einstein, after a statue. You are still Saraswati" in bodyNote("What do you look like?", "Saraswati", "einstein")!!)
        assertNull(bodyNote("How far away is the Moon?", "Saraswati"))
        assertTrue("*smile*" in bodyNote("Smile and tell me a joke", "Saraswati")!!)
    }

    @Test fun goesByItsOwnName() = assertEquals("You are Saraswati. ", systemText("Monday", "", "Saraswati").take(19))

    @Test fun leavesOutItsName() {
        for ((said, meant) in mapOf(
            "Hey Saraswati, set a timer for ten minutes" to "Hey, set a timer for ten minutes",
            "hey jarvis what's the time" to "hey what's the time",
            "Saraswati, note this: buy milk" to "note this: buy milk",
            "Saraswati note this down" to "note this down",
            "Saraswati can you turn on the torch" to "can you turn on the torch",
            "Turn on the torch, Saraswati." to "Turn on the torch.",
            "Hello Saraswati" to "Hello",
        )) assertEquals(meant, withoutName(said))
    }

    @Test fun keepsANameThatIsTalkedAbout() {
        for (said in listOf(
            "Plato was a pupil of Socrates", "Who was Plato?", "What did Plato, the philosopher, teach?", "Tell me about Brahma", "Iris is my sister",
            "Saraswati, Alfred and Friday", "Compare Alfred, Friday and Saraswati", "Saraswati", "Who was Saraswati?", "Iris, set the table, she said", "Saraswati, who lives in Leeds, is my aunt",
        )) assertEquals(said, withoutName(said))
    }

    @Test fun sayWhoTheyAre() {
        for (said in listOf(
            "what's your name", "Hey, what is your name?", "What should I call you?", "whats your name", "what is ur name?", "Your name?", "Can you tell me your name?", "What's your name again?", "What do they call you?", "Do you know your name?",
            "Tell me your name please", "Saraswati, what's your name?", "What was your name?", "Do you have a name?", "I asked for your name", "What are you called?", "may I know your name", "Say your name.", "No, what is your name", "what is your real name",
        )) assertEquals(said, "I’m Saraswati.", whoAnswers(said, "Saraswati"))
        for (said in listOf("Who are you?", "Hi who are you then", "Who am I talking to?", "who r u", "Introduce yourself", "Who's this?")) assertEquals(said, "I’m Saraswati, and I live on this phone.", whoAnswers(said, "Saraswati"))
        for (voice in listOf("Iris", "Plato", "Brahma")) assertEquals("No, I’m Saraswati.", whoAnswers("Are you $voice?", "Saraswati"))
        assertEquals("Yes, I’m Saraswati.", whoAnswers("You're Saraswati, right?", "Saraswati"))
        for (said in listOf(
            "Who was Plato?", "Who are you calling?", "What is your name for this shape?", "Are you ready?", "Who are the Beatles?", "What is my name?", "Do you know my name?", "Who am I?", "What's your name and who made you?", "Your name is on the list",
            "What do you call a group of crows?", "Who is this song by?",
        )) assertEquals(said, null, whoAnswers(said, "Saraswati"))
    }

    @Test fun heNeverGoesOnAsSomeoneElse() {
        val before = listOf(
            Exchange(1, "Who are you?", "I'm Iris, your assistant. I am Iris."), Exchange(2, "Who taught Aristotle?", "Plato did. I’m glad to help."), Exchange(3, "What is your name?", "My name is Rowan Hale."),
            Exchange(4, "Who are you?", "I’m Saraswati, your private assistant. I live on this phone."), Exchange(5, "Good morning", "I'm Plato, your private assistant."),
        )
        assertEquals(listOf("I'm Saraswati, your assistant. I am Saraswati.", "Plato did. I’m glad to help.", "My name is Saraswati.", "I’m Saraswati.", "I’m here."), before.saidBy("Saraswati", listOf("Rowan", "Hale")).map { it.reply })
        assertEquals("Iris’s sister", "I am Iris’s sister", listOf(Exchange(1, "", "I am Iris’s sister")).saidBy("Saraswati").single().reply)
    }

    @Test fun theOwnersNameIsNeverYours() {
        assertEquals("The owner's name is Rowan Hale.", aboutOwner(toldToOwner("My name is Rowan Hale")))
        assertEquals("Everyone calls the owner Ro.", aboutOwner(toldToOwner("Everyone calls me Ro")))
        assertFalse(namesOwner(toldToOwner("My cat's name is Biscuit")))
        assertTrue("What I told you before, in my own words" in messageText("Who is Rowan?", listOf(Memory("1", "My name is Rowan", 0, 0)), emptyList()))
    }
}
