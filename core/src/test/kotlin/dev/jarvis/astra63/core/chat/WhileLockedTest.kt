package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.Actions
import dev.jarvis.astra63.core.Outcome
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WhileLockedTest {
    private val now = ZonedDateTime.parse("2026-12-23T19:00:00Z[Europe/London]")

    @Test
    fun whatIsTheOwnersAloneWaits() {
        for (request in listOf(
            "What do you know about me?", "Remember that my locker code is 4412", "Forget everything", "Note this: call the bank",
            "What’s on my calendar tomorrow?", "Any new emails?", "Read the latest email", "What are my reminders?", "What’s my sister’s name?",
            "Find my notes about the flat", "When is my dentist appointment?",
        )) assertTrue(request, isPrivate(request, now))
    }

    @Test
    fun everythingElseIsAnswered() {
        for (request in listOf(
            "What’s the capital of France?", "Set a timer for five minutes", "Remind me to call Sam at six", "What time is it?", "Turn on the torch",
            "Tell me about the big bang", "How far is the moon?", "Stop the alarm", "Play some music", "What is 12 times 9?", "What’s the weather tomorrow?",
        )) assertFalse(request, isPrivate(request, now))
    }

    @Test
    fun aPrivateRequestNeverReachesThePhone() = runBlocking {
        val asked = mutableListOf<String>()
        val locked = WhileLocked(object : Actions {
            override suspend fun handle(ownerText: String): Outcome? = null.also { asked += ownerText }
        }, { now })
        assertTrue(locked.handle("Any new emails?") is Outcome.Failed)
        assertEquals(null, locked.handle("Turn on the torch"))
        assertEquals(listOf("Turn on the torch"), asked)
    }
}
