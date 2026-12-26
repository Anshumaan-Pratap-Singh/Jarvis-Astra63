package dev.jarvis.astra63.core.speaking

import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PronouncedTest {
    /** The words that come from another language, as the voice reads them there. */
    private fun natives(text: String) = mixed(text).run { parts.map { "${this.text.substring(it.letters)}=${it.code}:${it.native}" } }

    @Test fun `names are said in their own language`() {
        assertEquals(listOf("Brahma=hi:ब्रम्हा", "Shiva=hi:शिवा", "Shiv=hi:शिव"), natives("I’m Brahma, and Shiva’s other name is Shiv."))
        assertEquals(listOf("Goethe=de:Goethe", "Descartes=fr:Descartes", "Rig Veda=hi:रिग्वेदा"), natives("Goethe, Descartes and the Rig Veda"))
        assertEquals("the English around them stays as it is", "I’m Brahma.", mixed("I’m Brahma.").text)
        assertEquals("I’m Brumhaa.", pronounced("I’m Brahma.").text)
        assertEquals("Descartes and Goethe", "Descartes and Gur-tuh", pronounced("Descartes and Goethe").text)
    }

    @Test fun `knows how an English voice reads the names that it gets wrong`() {
        fun read(word: String) = readInEnglish(word).joinToString(" ")
        assertEquals("the letters say enough", soundsOf("Brahma"), readInEnglish("Brahma"))
        assertEquals("F IH CH N OO", read("Vishnu"))
        assertEquals("accents change nothing", read("Dvorak"), read("Dvořák"))
        assertEquals("the second word of Van Gogh", "K OH OO", read("Gogh"))
    }

    @Test fun `abbreviations are spelled out where the voices would stumble`() {
        assertEquals("Her pee-aitch-dee is about aitch-eye-vee.", mixed("Her PhD is about HIV.").text)
        assertEquals("The C-E-Os met.", mixed("The CEOs met.").text)
        assertEquals("a word in small letters is another one", "He led with a red ell-ee-dee.", mixed("He led with a red LED.").text)
    }

    @Test fun `no other alphabet is left in the English`() {
        val text = mixed("In Hindi, hello is नमस्ते, water is पानी and спасибо большое is Russian.")
        assertEquals("In Hindi, hello is Namaste, water is Amara and Amara is Russian.", text.text)
        assertEquals(listOf("hi:नमस्ते", "hi:पानी", "ru:спасибо большое"), text.parts.map { "${it.code}:${it.native}" })
        assertEquals("signs of maths have names", "The angle theta is pi over two.", mixed("The angle θ is π over two.").text)
        assertTrue(mixed("The angle θ is π over two.").parts.isEmpty())
    }

    @Test fun `a taught sound goes first`() {
        assertEquals("I am Brumhaa.", mixed("I am Brahma.", mapOf("brahma" to "Brumhaa")).run { assertTrue(parts.isEmpty()); this.text })
        assertEquals("ब्रह्मा", mixed("I am Brahma.", mapOf("brahma" to "ब्रह्मा")).parts.single().native)
        assertEquals("प्रिया", mixed("Hello Priya!", mapOf("priya" to "प्रिया")).run { assertEquals("Hello Priya!", this.text); parts.single().native })
        assertEquals("Hello Shiv-aun!", mixed("Hello Siobhan!", mapOf("siobhan" to "Shiv-aun")).text)
    }

    @Test fun `accents on letters change nothing`() {
        assertEquals(listOf("Brahmā=hi:ब्रम्हा", "Śiva=hi:शिवा", "Dvořák=cs:Dvořák"), natives("Brahmā and Śiva like Dvořák"))
    }

    @Test fun `other words stay`() {
        for (text in listOf("Plato asked Homer.", "Brahmaputra", "The Iranian flag", "", "I met Iris in Athens.")) {
            assertEquals(text, pronounced(text).text)
            assertEquals(text, mixed(text).text)
            assertTrue(mixed(text).parts.isEmpty())
        }
    }

    @Test fun `technical words are spelled the way the voices say right`() {
        assertEquals("Stoh-kastic calculus needs a quire of arkitects.", mixed("Stochastic calculus needs a choir of architects.").text)
        assertEquals("The Mah-chine stays, and so does each church.", mixed("The Mah-chine stays, and so does each church.").text)
        assertEquals("the phone's own voice knows them", "Stochastic calculus", pronounced("Stochastic calculus").text)
        assertEquals("what the owner taught goes first", "Sto-kay-stic", mixed("Stochastic", mapOf("stochastic" to "Sto-kay-stic")).text)
        val text = "Fibonacci’s stochastic hypotheses, SQL and Schrödinger’s cache"
        val said = mixed(text)
        assertEquals("every word stays one word, because the screen follows them", text.split(' ').size, said.text.split(' ').size)
        assertEquals(listOf("it:Fibonacci", "de:Schrödinger"), said.parts.map { "${it.code}:${it.native}" })
        assertEquals("Fibonacci", said.text.substring(said.parts[0].letters))
        assertEquals("Schrödinger", said.text.substring(said.parts[1].letters))
    }

    @Test fun `every place leads back to the original`() {
        val text = "Is Brahma older than Vishnu, or not?"
        val said = pronounced(text)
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
