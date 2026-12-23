package dev.jarvis.astra63.core.speaking

import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PronouncedTest {
    @Test fun `names are said as at home`() {
        assertEquals("I’m ब्रह्मा.", pronounced("I’m Brahma.", scripts = true).text)
        assertEquals("I’m Brumhaa.", pronounced("I’m Brahma.", scripts = false).text)
        assertEquals("ब्रह्मा’s lotus", pronounced("Brahma’s lotus", scripts = true).text)
        assertEquals("the ऋग्वेदा and Gur-tuh", pronounced("the Rig Veda and Goethe", scripts = true).text)
    }

    @Test fun `accents on letters change nothing`() {
        assertEquals("ब्रह्मा and Shi-vah like Dvor-zhahk", pronounced("Brahmā and Śiva like Dvořák", scripts = true).text)
    }

    @Test fun `other words stay`() {
        for (text in listOf("Plato asked Socrates.", "Brahmaputra", "The Iranian flag", "", "I met Iris in Athens.")) for (scripts in listOf(true, false)) assertEquals(text, pronounced(text, scripts).text)
    }

    @Test fun `every place leads back to the original`() {
        val text = "Is Brahma older than Vishnu, or not?"
        val said = pronounced(text, scripts = false)
        for (word in listOf("Is", "older", "than", ", or", "not?")) assertEquals(word, text.indexOf(word), said.placeOf(said.text.indexOf(word)))
        assertEquals(text.indexOf("Brahma"), said.placeOf(said.text.indexOf("haa")))
        assertEquals(text.indexOf("Vishnu"), said.placeOf(said.text.indexOf("noo")))
    }

    @Test fun `a hall adds a quiet echo that ends`() {
        val rate = 8_000
        val clap = ShortArray(400) { if (it < 40) 20_000 else 0 }
        val heard = inHall(clap, rate)
        assertEquals(400 + rate / 2, heard.size)
        assertTrue(heard.drop(400).any { abs(it.toInt()) > 20 } && heard.drop(400).all { abs(it.toInt()) < 4_000 })
        assertTrue(heard.takeLast(20).all { abs(it.toInt()) < 60 })
        assertArrayEquals(ShortArray(0), inHall(ShortArray(0), rate))
    }
}
