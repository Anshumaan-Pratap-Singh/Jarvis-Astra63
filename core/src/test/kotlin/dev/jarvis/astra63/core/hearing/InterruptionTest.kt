package dev.jarvis.astra63.core.hearing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InterruptionTest {
    private val reply = "Volcanoes form where hot rock rises from deep inside the Earth. The pressure grows until the ground can’t hold it, and you must never stop near one."
    private val judge = Interruption { reply }

    @Test fun hisOwnVoiceDoesNotStopHim() {
        for (echo in listOf("Volcanoes form where", "hot rock rises from deep inside", "the pressure grows until the ground can't", "Volcano forms where hot rock", "rises from beep inside the earth", "never stop near one", "and", "")) {
            assertFalse(echo, judge.cuts(echo))
        }
    }

    @Test fun theOwnerDoes() {
        for (words in listOf("wait", "Hang on a second", "no tell me about earthquakes instead", "what's the weather tomorrow", "be quiet", "रुको")) assertTrue(words, judge.cuts(words))
    }

    @Test fun answersWhatWasAskedWithoutTheEcho() {
        assertEquals("What about earthquakes?", judge.request("hot rock rises from what about earthquakes?"))
        assertEquals("What's the weather tomorrow?", judge.request("What's the weather tomorrow?"))
        for (words in listOf("Stop.", "okay stop talking please", "Plato, be quiet", "Wait")) assertNull(words, judge.request(words))
    }

    @Test fun knowsTheEndOfItsOwnReplyWhenItHearsIt() {
        for (echo in listOf("the pressure grows until the ground can't hold it", "And you must never stop near one", "hot rock rises from beep inside the earth")) assertTrue(echo, echoes(echo, reply))
        for (own in listOf("never stop", "How deep inside the Earth is the hot rock?", "Why does the pressure grow?", "Tell me more about the hot rock", "")) assertFalse(own, echoes(own, reply))
        assertTrue(echoes("I changed those dots into purple ones", "Done. I’ve changed those dots into purple ones, and I will keep my functionality.", asMyself = true))
        assertFalse(echoes("My dog is afraid of thunder", "Your dog is afraid of thunder, so stay close to him.", asMyself = true))
    }
}
