package dev.jarvis.astra63.core.speaking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OpeningTest {
    private fun kind(request: String) = when (openingFor(request, before = null)) {
        null -> null
        "Let's see." -> "asked"
        "Right," -> "to do"
        "I see." -> "told"
        else -> "?"
    }

    @Test fun `fits what the owner said`() {
        val expected = mapOf(
            "What is stochastic calculus?" to "asked",
            "Hey Plato, why is the sky blue" to "asked",
            "Tell me about the Roman Empire." to "asked",
            "Who was Ada Lovelace?" to "asked",
            "Five plus four" to "asked",
            "Can you set a timer for ten minutes" to "to do",
            "Iris, please draw a picture of a fox" to "to do",
            "Remind me to call Sam at six" to "to do",
            "I had a really long day today" to "told",
            "My sister is coming to visit on Friday" to "told",
        )
        assertEquals(expected, expected.keys.associateWith(::kind))
    }

    @Test fun `says nothing first where an answer comes at once or it would sound wrong`() {
        for (request in listOf(
            "Hello", "Good morning, Iris.", "Thank you very much", "Stop talking now please", "What is your name?", "What's your name again",
            "Brahma, who are you really?", "How are you doing today?", "Say something nice to me", "Blink ten times for me", "Yes, please do that",
            "My dog died this morning", "I feel so lonely these days",
            "¿Cuál es la capital de España y cuántas personas viven allí?", "भारत की राजधानी क्या है", "",
        )) assertNull(request, openingFor(request, before = null))
    }

    @Test fun `is never the same twice in a row`() {
        for (request in listOf("What is stochastic calculus?", "Draw me a red fox", "I had a really long day today")) {
            var before: String? = null
            repeat(6) {
                val next = openingFor(request, before)
                assertNotNull(next)
                assert(next != before && next in OPENINGS)
                before = next
            }
        }
    }
}
