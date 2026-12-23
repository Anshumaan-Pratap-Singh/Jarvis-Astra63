package dev.jarvis.astra63.core.speaking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SayingsTest {
    private var kept = ""
    private val sayings = Sayings(keep = { kept = it })
    private fun say(text: String) = pronounced(text, scripts = true, own = sayings.all()).text

    @Test fun `a spelling teaches a sound and is kept`() {
        assertTrue(sayings.command("Say Priya like pree-yuh", null)!!.startsWith("Thank you"))
        assertEquals("Hello pree-yuh!", say("Hello Priya!"))
        assertEquals("priya|pree-yuh", kept)
        assertEquals(mapOf("priya" to "pree-yuh"), Sayings(kept).all())
        sayings.command("Forget how to say Priya.", null)
        assertEquals("Hello Priya!", say("Hello Priya!"))
    }

    @Test fun `the ear chooses when the letters don't`() {
        val offer = sayings.command("You're saying Brahma wrong.", null)!!
        assertTrue(offer, "One: ब्रह्मा." in offer && "Two: Brumhaa." in offer)
        assertTrue(sayings.command("The second one", offer)!!.startsWith("Thank you"))
        assertEquals("I am Brumhaa.", say("I am Brahma."))
        // The recogniser wrote the usual spelling, which says nothing about the sound.
        assertTrue(sayings.command("No, it's pronounced Brahma", "I am Brahma, how can I help?")!!.startsWith("Which one"))
        assertNull(sayings.command("What is two and two?", null))
        assertNull("the offer is over", sayings.command("Two", null))
    }

    @Test fun `it is the word of the last reply that sounds alike`() {
        sayings.command("It's pronounced unshoeman", "Good morning, Anshumaan. It is sunny.")
        assertEquals("Hi unshoeman", say("Hi Anshumaan"))
    }

    @Test fun `unknown names get ways of their own`() {
        val offer = sayings.command("You don't pronounce Rohan properly", null)!!
        assertTrue(offer, "Roh-hahn" in offer && "Roh-huhn" in offer)
        assertTrue(sayings.command("none of them", offer)!!.contains("Roh-hahn"))
    }

    @Test fun `other requests are left alone`() {
        for (text in listOf(
            "Say hello like a pirate", "It's said that Rome was built on seven hills", "How is Nguyen pronounced?", "How do you pronounce quinoa?", "You're wrong", "two", "What is love?",
            "Say that again", "Forget about it", "Remember how I take my tea", "The answer is said to be 42",
        )) assertNull(text, sayings.command(text, "Hello."))
    }
}
