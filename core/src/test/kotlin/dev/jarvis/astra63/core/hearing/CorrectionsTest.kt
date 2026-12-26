package dev.jarvis.astra63.core.hearing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CorrectionsTest {
    private var kept = ""
    private val corrections = Corrections { kept = it }
    private val asked = "What's the quickest way to Houston from here?"

    private fun put(said: String, before: String? = asked) = corrections.corrected(said, before)

    @Test fun `answers what was really asked, and hears it right from then on`() {
        for (said in listOf(
            "No, I said Euston.", "I said Euston, not Houston.", "Euston, not Houston.", "I didn't say Houston, I said Euston.", "Not Houston, Euston.", "I meant Euston.",
            "You misheard me, I said Euston", "No. It's Euston, not Houston.", "it's spelled E-U-S-T-O-N", "I said E U S T O N.", "I said what's the quickest way to Euston from here?",
        )) {
            val fresh = Corrections()
            val answer = checkNotNull(fresh.corrected(said, asked)) { said }
            assertEquals(said, "What's the quickest way to Euston from here?", answer.request)
            assertEquals(said, "Got it, Euston.", answer.said)
            assertEquals(said, "Is Euston far?", fresh.fix("Is Houston far?"))
        }
    }

    @Test fun `keeps what it learned`() {
        put("No, I said Euston.")
        assertEquals("houston|Euston", kept)
        assertEquals("HOUSTON to Euston's shops", "HOUSTON to Euston's shops", Corrections().fix("HOUSTON to Euston's shops"))
        assertEquals("Euston's shops", Corrections(kept).fix("Houston's shops"))
    }

    @Test fun `asks for the letters when it hears the same again`() {
        val hint = checkNotNull(put("No, I said Houston."))
        assertNull(hint.request)
        assertTrue(hint.said, hint.said.startsWith("I hear “Houston” again. Spell it"))
        val answer = checkNotNull(put("E U S T O N", before = "No, I said Houston."))
        assertEquals("What's the quickest way to Euston from here?", answer.request)
        assertEquals("Is Euston far?", corrections.fix("Is Houston far?"))
    }

    @Test fun `puts right a word of what was put right before`() {
        put("No, I said Huston.")
        assertEquals("What's the quickest way to Euston from here?", put("I said Euston", before = "No, I said Huston.")?.request)
    }

    @Test fun `another wish isn't a word that was heard wrong`() {
        assertEquals("Book a table in Paris.", put("I meant Paris, not London.", "Book a table in London.")?.request)
        assertEquals("Wake me on Tuesday.", put("I said Tuesday, not Thursday.", "Wake me on Thursday.")?.request)
        assertEquals("Set a timer for fifty minutes", put("No, I said fifty", "Set a timer for fifteen minutes")?.request)
        assertEquals("", kept)
        assertEquals("Wake me on Thursday in London.", corrections.fix("Wake me on Thursday in London."))
    }

    @Test fun `an ordinary word is only put right beside the same words`() {
        assertEquals("Got it, blowing.", put("I said blowing", "Is loving a raspberry rude?")?.said)
        assertEquals("Is blowing a raspberry rude?", corrections.fix("Is loving a raspberry rude?"))
        assertEquals("Loving somebody is good.", corrections.fix("Loving somebody is good."))
    }

    @Test fun `leaves two names alone that the owner both uses`() {
        assertEquals("Call Joan.", put("I said Joan", "Call John.")?.request)
        assertEquals("Call Joan.", corrections.fix("Call John."))
        assertEquals("Call John.", put("I said John", "Call Joan.")?.request)
        assertEquals("Call John and Joan.", corrections.fix("Call John and Joan."))
        assertEquals("", put("I said Joan", "Call John.")?.said)
    }

    @Test fun `asks the same again without a word about it`() {
        val answer = checkNotNull(put("I said what's the quickest way to Houston from here"))
        assertEquals(asked, answer.request)
        assertEquals("", answer.said)
        assertEquals("Do not disturb", put("I said do not disturb", "Do lot disturb")?.request)
        assertEquals("Show me the cat", put("I said show me the cat", "Play toss the cap")?.request)
    }

    @Test fun `everything else is no correction`() {
        for (said in listOf(
            "I said that I was tired.", "I said hello to him.", "It's raining, not snowing.", "What's the time?", "I'm not sure.", "Why not?", "I mean it.", "No, thanks.", "That's not right.",
            "It's not that.", "Tell me a joke, not a poem.", "I meant to ask you something.", "Plan A B C", "Not now, later.", "To be or not to be", "I said no.", "I said go", "Forget the word.", "He said Euston.",
        )) assertNull(said, put(said))
        assertNull(put("I said Euston", before = null))
        assertEquals("", kept)
    }

    @Test fun `forgets a word when asked`() {
        put("No, I said Euston.")
        assertEquals("I’ve forgotten that.", put("Forget the word Euston.")?.said)
        assertEquals("Houston", corrections.fix("Houston"))
        assertNull(put("Forget the word Euston."))
    }
}
