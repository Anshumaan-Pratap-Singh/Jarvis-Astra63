package dev.jarvis.astra63.core.chat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SaidAgainTest {
    @Test fun saysTheSameAgain() {
        for (request in listOf("Say that again", "Can you repeat that?", "Repeat that, please.", "Sorry, what did you say?", "What did you just say?", "I didn't catch that.", "Pardon?", "Could you please say that again?", "Can you say that one more time?", "Come again?"))
            assertEquals(request, "Paris is the capital.", saidAgain(request, "Paris is the capital."))
    }

    @Test fun leavesTheRestAlone() {
        for (request in listOf("Say that", "Say hello again", "What did you say about Paris?", "Do that again", "Repeat after me", "Repeat the alarm every day", "Blink again", "What did you say your name was?"))
            assertNull(request, saidAgain(request, "Paris is the capital."))
        assertNull(saidAgain("Say that again", null))
    }
}
