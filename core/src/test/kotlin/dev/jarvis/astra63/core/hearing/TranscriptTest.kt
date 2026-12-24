package dev.jarvis.astra63.core.hearing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptTest {
    private fun assertTidy(expected: String, raw: String) = assertEquals(expected, Transcript.tidy(raw))

    @Test
    fun fixesSpacingAndCasing() {
        assertTidy("Set a timer, please.", "  set a   timer , please . ")
        assertTidy("Set a timer", "SET A TIMER")
        assertTidy("Can I go? I'm late, and I've lost it.", "can i go? i'm late, and i've lost it.")
        assertTidy("What's the BBC?", "what's the BBC?")
        assertTidy("OK", "OK")
        assertTidy("Who was Franois Mitterrand?", "Who was Fran<unk>ois Mitterrand?")
        assertTidy("Stop.", ", . Stop..")
        assertTidy("", "   ")
        assertTidy("", ". , ?")
    }

    @Test
    fun dropsForeignScriptFromTheBilingualModel() {
        assertTidy("Turn it on.", "嗯，turn it on。")
        assertEquals("", Transcript.tidy("嗯。"))
        assertFalse(Transcript.isMeaningful(Transcript.tidy("你好。")))
    }

    @Test
    fun keepsAccentedNames() = assertTidy("Play Beyoncé", "play Beyoncé")

    @Test
    fun collapsesRepeatedFragments() {
        assertTidy("Set a timer.", "Set a timer set a timer.")
        assertTidy("Set a timer for ten minutes.", "Set a timer. Set a timer. Set a timer for ten minutes.")
        assertTidy("The weather", "the the the the weather")
        assertTidy("Turn it off", "turn it turn it off")
    }

    @Test
    fun keepsRepeatsThatPeopleMean() {
        assertTidy("No, no", "no, no")
        assertTidy("He said that that was fine", "he said that that was fine")
        assertTidy("One two one two", "one two one two")
        assertTidy("Call 0 7 0 7 0 7", "call 0 7 0 7 0 7")
        assertTidy("Seven seven seven", "seven seven seven")
    }

    @Test
    fun rejectsNoiseAndStrayFragments() {
        for (text in listOf("", "Um.", "Uh, erm", "Hmm", "The", "And the", "S", "I", "Oh.", "?")) {
            assertFalse(text, Transcript.isMeaningful(text))
        }
    }

    @Test
    fun acceptsShortAnswers() {
        for (text in listOf("Yes.", "No", "Stop", "OK", "5", "Um, yes", "Seven", "Turn it on")) {
            assertTrue(text, Transcript.isMeaningful(text))
        }
    }

    @Test
    fun hearsMathsWhereTheWordsCanOnlyMeanMaths() {
        for ((raw, expected) in listOf(
            "Could you plot arc sign of X?" to "Could you plot arcsine of X?",
            "Could you plot arcs in of x?" to "Could you plot arcsine of x?",
            "Could you plot arcsen of x" to "Could you plot arcsine of x",
            "Draw the graph of Arcton X again." to "Draw the graph of arctan X again.",
            "Draw the graph of Arctinex again." to "Draw the graph of arctan x again.",
            "Plot sign of axe and cosian of x" to "Plot sine of x and cosine of x",
            "What is a cochy sequence?" to "What is a Cauchy sequence?",
            "What is a coti sequence?" to "What is a Cauchy sequence?",
            "Explain the poison distribution" to "Explain the Poisson distribution",
            "What's base theorem?" to "What's Bayes’ theorem?",
            "Give me the tailor series of e to the x" to "Give me the Taylor series of e to the x",
            "Use hospital's rule" to "Use L’Hôpital's rule",
        )) assertTidy(expected, raw)
        for (plain in listOf(
            "That is a good sign of progress", "Read the sign on the door", "Set a timer for ten minutes", "Is the poison dangerous?", "Find a tailor in Coventry",
            "Where is the nearest hospital?", "Who lives in the Arctic?", "Tell me about Noah's ark in ten words", "What is the base rate?", "He has a cushy job",
        )) assertTidy(plain, plain)
    }

    @Test
    fun keepsOtherLanguages() {
        for (text in listOf("मुझे कल सुबह सात बजे जगा देना।", "今日の天気はどうですか?", "¿Qué hora es?")) assertEquals(text, Transcript.tidy(text, anyLanguage = true))
        assertEquals("नहीं नहीं, रुको", Transcript.tidy("नहीं नहीं, रुको", anyLanguage = true))
        for (text in listOf("हाँ", "रुको", "да", "네")) assertTrue(text, Transcript.isMeaningful(text))
    }
}
