package dev.jarvis.astra63.core.speaking

import dev.jarvis.astra63.core.PartFailure
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

class SpeechTest {
    private class FakeEngine(val accepts: (String) -> Boolean = { true }) : SpeechEngine {
        val played: MutableList<Pair<String, String>> = Collections.synchronizedList(mutableListOf())
        @Volatile var stops = 0
        val texts get() = played.map { it.second }
        override fun play(id: String, text: String): Boolean {
            if (!accepts(text)) return false
            played += id to text
            return true
        }
        override fun stop() { stops++ }
    }

    private suspend fun until(condition: () -> Boolean) = withTimeout(5_000) { while (!condition()) delay(2) }

    private fun failureOf(engine: FakeEngine, sentences: Flow<String>, patienceMs: Long = 10_000, during: suspend (Speech) -> Unit = {}): PartFailure {
        val speech = Speech(engine, patienceMs)
        return assertThrows(PartFailure::class.java) {
            runBlocking {
                launch(Dispatchers.Default) { during(speech) }
                speech.speak(sentences)
            }
        }
    }

    @Test fun queuesEverySentenceInOrderAndWaitsForTheLastToEnd() = runBlocking {
        val engine = FakeEngine()
        val speech = Speech(engine)
        val job = launch(Dispatchers.Default) { speech.speak(flowOf("One.", "**Two.**", "👍", "Three.")) }
        until { engine.played.size == 3 }
        assertEquals(listOf("One.", "Two.", "Three."), engine.texts)
        engine.played.take(2).forEach { speech.finished(it.first) }
        delay(50)
        assertTrue("still playing the last sentence", job.isActive)
        speech.finished(engine.played.last().first)
        withTimeout(5_000) { job.join() }
        assertFalse(job.isCancelled)
        assertEquals("a finished reply is not cut off", 0, engine.stops)
    }

    @Test fun startsBeforeTheRestOfTheReplyArrives() = runBlocking {
        val engine = FakeEngine()
        val job = launch(Dispatchers.Default) { Speech(engine).speak(flow { emit("One."); awaitCancellation() }) }
        until { engine.played.size == 1 }
        job.cancelAndJoin()
    }

    @Test fun cancellingStopsTheSoundAtOnce() = runBlocking {
        val engine = FakeEngine()
        val job = launch(Dispatchers.Default) { Speech(engine).speak(flowOf("One.", "Two.")) }
        until { engine.played.size == 2 }
        withTimeout(1_000) { job.cancelAndJoin() }
        assertEquals(1, engine.stops)
    }

    @Test fun aFailedSentenceEndsTheReply() {
        val engine = FakeEngine()
        failureOf(engine, flow { emit("One."); awaitCancellation() }) { speech ->
            until { engine.played.size == 1 }
            speech.failed(engine.played.single().first)
        }
        assertEquals(1, engine.stops)
    }

    @Test fun lateReportsFromAnEarlierReplyAreIgnored() = runBlocking {
        val engine = FakeEngine()
        val speech = Speech(engine)
        val job = launch(Dispatchers.Default) { speech.speak(flowOf("One.")) }
        until { engine.played.size == 1 }
        speech.failed("jarvis-earlier")
        speech.finished("jarvis-earlier")
        speech.finished(engine.played.single().first)
        speech.failed(engine.played.single().first)
        withTimeout(5_000) { job.join() }
        assertFalse(job.isCancelled)
    }

    @Test fun aRefusedSentenceIsAFailure() {
        val engine = FakeEngine { it != "Two." }
        failureOf(engine, flowOf("One.", "Two.", "Three."))
        assertEquals(listOf("One."), engine.texts)
        assertEquals(1, engine.stops)
    }

    @Test fun anEngineThatNeverAnswersIsAFailure() {
        val engine = FakeEngine()
        failureOf(engine, flowOf("Hi."), patienceMs = 20)
        assertEquals(1, engine.stops)
    }

    @Test fun waitingForTheLanguageModelIsNotAStall() = runBlocking {
        val engine = FakeEngine()
        val speech = Speech(engine, patienceMs = 20)
        val job = launch(Dispatchers.Default) { speech.speak(flow { delay(1_500); emit("Hi.") }) }
        until { engine.played.size == 1 }
        speech.finished(engine.played.single().first)
        withTimeout(5_000) { job.join() }
        assertFalse(job.isCancelled)
    }

    @Test fun losingTheSpeakerEndsTheReplyBetweenSentences() {
        val engine = FakeEngine()
        val failure = failureOf(engine, flow { awaitCancellation() }) { it.interrupt("Another app needs the sound.") }
        assertEquals("Another app needs the sound.", failure.message)
        assertEquals(1, engine.stops)
    }

    @Test fun nothingToSayIsAFailureSoThatTheToneCanPlay() {
        failureOf(FakeEngine(), emptyFlow())
        failureOf(FakeEngine(), flowOf("👍", "---"))
    }

    @Test fun aFailingReplyStopsTheSoundAndKeepsItsOwnError() {
        val engine = FakeEngine()
        assertThrows(IllegalStateException::class.java) {
            runBlocking { Speech(engine).speak(flow { emit("One."); throw IllegalStateException("model") }) }
        }
        assertEquals(1, engine.stops)
    }

    @Test fun reportsBeforePlayReturnsAreNotLost() = runBlocking {
        lateinit var speech: Speech
        val engine = object : SpeechEngine {
            override fun play(id: String, text: String): Boolean { speech.finished(id); return true }
            override fun stop() = Unit
        }
        speech = Speech(engine)
        val job = launch(start = CoroutineStart.UNDISPATCHED) { speech.speak(flowOf("One.", "Two.")) }
        withTimeout(5_000) { job.join() }
        assertFalse(job.isCancelled)
    }
}
