package dev.jarvis.astra63.core.chat

import org.junit.Assert.assertEquals
import org.junit.Test

class IntroductionsTest {
    private val owner = listOf("Rowan", "Ashdown", "Hale", "Ro")

    private fun said(reply: String, request: String = "What is the capital of France?", name: String = "Plato", pieces: Int = 3): String {
        val out = StringBuilder()
        Introductions(name, owner, request, out::append).run { reply.chunked(pieces).forEach(::add); finish() }
        return out.toString().trim()
    }

    @Test fun `nobody hears who he is unless they ask`() {
        for ((reply, heard) in listOf(
            "I'm Plato, your private assistant. The capital is Paris." to "The capital is Paris.",
            "I’m Plato! Your private assistant. The capital is Paris." to "The capital is Paris.",
            "I'm Plato! You're private assistant.\n\nThe capital is Paris." to "The capital is Paris.",
            "Hello! I'm Plato, your private assistant. How can I help you today?" to "Hello! How can I help you today?",
            "Hello, I am Plato, your own private assistant. How can I help?" to "Hello. How can I help?",
            "The capital is Paris. I'm Plato, your private assistant, always here to help." to "The capital is Paris.",
            "I'm Plato, your private assistant, and I think it is Paris." to "I think it is Paris.",
            "I'm Plato and the answer is Paris. It lies on the Seine." to "The answer is Paris. It lies on the Seine.",
            "My name is Plato. The capital is Paris." to "The capital is Paris.",
            "As your private assistant, I can tell you that it is Paris." to "As your private assistant, I can tell you that it is Paris.",
        )) for (pieces in listOf(1, 3, 500)) assertEquals("$reply in $pieces", heard, said(reply, pieces = pieces))
    }

    @Test fun `everything else is handed on as it was`() {
        for (reply in listOf(
            "I'm glad you asked. It is Paris.", "I am not sure, but I think it is Paris.", "It's a lovely city. This is where the Seine flows.", "Hi! It is Paris, and I'm fairly sure.", "Paris. In 1998, France won the cup there, e.g. against Brazil.",
            "Your private notes say that you were there in May.", "Plato was a pupil of Socrates. I'm a great admirer of his.", "Hello there! What a nice day.", "Well, it depends. Plato's Academy was in Athens.", "3.14 is close to pi.", "I'm",
        )) for (pieces in listOf(1, 4, 500)) assertEquals("$reply in $pieces", reply, said(reply, pieces = pieces))
    }

    @Test fun `never goes by another name`() {
        for (reply in listOf("My name is Rowan Ashdown Hale.", "I'm Rowan.", "My name is Iris.", "I am Jarvis.", "My name is Gemma.", "My name is Rowen Ashdown Hale.")) {
            val heard = said(reply, "Which name do your friends use for you, what is your name?")
            assertEquals(reply, reply.substringBefore(if ("name" in reply) " is" else reply.split(' ')[if (reply.startsWith("I'm")) 1 else 2]).trim() + (if ("name" in reply) " is" else "") + " Plato.", heard)
        }
        assertEquals("the owner's name is the owner's", "Your name is Rowan Ashdown Hale.", said("My name is Rowan Ashdown Hale.", "What's my name?"))
        assertEquals("You’re Rowan.", said("I'm Rowan.", "Who am I?"))
        assertEquals("others keep theirs", "I'm told that Rowan is well. This is Rowan's book.", said("I'm told that Rowan is well. This is Rowan's book."))
    }

    @Test fun `words for someone else stay theirs`() {
        val letter = "Hello, I'm Rowan. I am writing about the flat."
        assertEquals(letter, withoutIntroductions(letter, "Write a short email to the landlord", "Plato", owner))
        assertEquals("I'm Plato, your private assistant.", withoutIntroductions("I'm Plato, your private assistant.", "Tell me about yourself", "Plato", owner))
    }

    @Test fun `finds what the owner is called`() {
        assertEquals(listOf("Rowan", "Hale"), ownerNames(systemText("Monday", "The owner's name is Rowan Hale.\nAs you would say it to the owner:\nYour cat is called Biscuit.", "Plato")))
        assertEquals(emptyList<String>(), ownerNames(systemText("Monday", "", "Plato")))
    }
}
