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
}
