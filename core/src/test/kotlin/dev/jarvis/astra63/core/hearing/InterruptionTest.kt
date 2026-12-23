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
}
