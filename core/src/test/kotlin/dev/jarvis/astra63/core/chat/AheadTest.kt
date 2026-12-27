package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.Source
import dev.jarvis.astra63.core.Voice
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AheadTest {
    private class Model(override val tries: Boolean = true) : Brain {
        val asked = CopyOnWriteArrayList<Prompt>()
        val stopped = CompletableDeferred<Unit>()
        val began = CompletableDeferred<Unit>()

        /** Opens when the model may write the rest. */
        val rest = CompletableDeferred<Unit>()
        override suspend fun awaitReady() = Unit
        override suspend fun prepare(system: String, history: List<Exchange>) = Unit
        override fun reply(prompt: Prompt): Flow<String> = flow {
            asked += prompt
            var done = false
            try {
                emit("The sea is salty. ")
                began.complete(Unit)
                if (prompt.tentative) rest.await()
                emit("Rivers bring the salt.")
                done = true
            } finally {
                if (!done) stopped.complete(Unit)
            }
        }
    }

    private class Speaker : Voice {
        val tried = CompletableDeferred<String>()
        val said = StringBuffer()
        override suspend fun speak(text: Flow<String>, onSpoken: (Int) -> Unit, who: String?) = text.collect { said.append(it) }
        override suspend fun rehearse(text: Flow<String>) = text.collect { tried.complete(it) }
        override suspend fun tone() = Unit
    }

    private val model = Model()
    private val question = "why is the sea salty"
    private fun assistant(brain: Brain = model, voice: Voice? = null, knowledge: Knowledge? = null) = Assistant(brain, voice, knowledge = knowledge, today = { "Tuesday" })
    private fun <T> soon(work: suspend () -> T): T = runBlocking { withTimeout(5_000) { work() } }

    @Test fun `what was begun in the pause is the answer`() = soon {
        val voice = Speaker()
        val jarvis = assistant(voice = voice)
        jarvis.expect(7, "Saraswati $question", emptyList(), speak = true)
        assertEquals("The sea is salty.", voice.tried.await().trim())
        assertEquals("", voice.said.toString())
        assertEquals(7L, jarvis.expected("Saraswati, why is the sea salty?"))
        model.rest.complete(Unit)
        assertEquals(Outcome.Answered("The sea is salty. Rivers bring the salt."), jarvis.answer(7, "Saraswati, why is the sea salty?", emptyList(), true) {})
        assertEquals("The sea is salty. Rivers bring the salt.", voice.said.toString())
        assertTrue(model.asked.single().tentative)
        assertNull(jarvis.expected(question))
    }

    @Test fun `it can still be writing when the owner has finished`() = soon {
        val jarvis = assistant()
        jarvis.expect(7, question, emptyList(), speak = false)
        model.began.await()
        val shown = CopyOnWriteArrayList<String>()
        val outcome = jarvis.answer(7, question, emptyList(), false) { if (it is Progress.Partial) shown += it.text; model.rest.complete(Unit) }
        assertEquals("The sea is salty. Rivers bring the salt.", outcome.text)
        assertEquals("The sea is salty.", shown.first().trim())
    }

    @Test fun `it is thrown away when the owner goes on`() = soon {
        val jarvis = assistant()
        jarvis.expect(7, question, emptyList(), speak = false)
        model.began.await()
        jarvis.expectNothing()
        model.stopped.await()
        assertNull(jarvis.expected(question))
    }

    @Test fun `other words get an answer of their own`() = soon {
        val jarvis = assistant()
        jarvis.expect(7, question, emptyList(), speak = false)
        model.began.await()
        jarvis.answer(8, "Why is the sea so blue?", emptyList(), false) {}
        model.stopped.await()
        assertEquals(listOf(true, false), model.asked.map { it.tentative })
        assertTrue("blue" in model.asked.last().message)
    }

    @Test fun `stopping the answer stops what was begun`() = soon {
        val jarvis = assistant()
        jarvis.expect(7, question, emptyList(), speak = false)
        model.began.await()
        jarvis.answer(7, question, emptyList(), false) { if (it is Progress.Partial) jarvis.stop() }
        model.stopped.await()
    }

    @Test fun `nobody on the internet hears half a sentence`() = soon {
        val asked = CopyOnWriteArrayList<String>()
        val web = object : Knowledge {
            override suspend fun lookUp(request: String) = listOf(Passage("Salty.", Source("Sea", "web"))).also { asked += request }
        }
        val jarvis = assistant(knowledge = web)
        jarvis.expect(7, question, emptyList(), speak = false)
        assertEquals("The sea is salty. Rivers bring the salt.", jarvis.answer(7, "Why is the sea salty?", emptyList(), false) {}.text)
        assertEquals(listOf("Why is the sea salty?"), asked)
        assertFalse(model.asked.single().tentative)
    }

    @Test fun `a model that can't throw a reply away isn't asked before it is time`() = soon {
        val careful = Model(tries = false)
        val jarvis = assistant(careful)
        jarvis.expect(7, question, emptyList(), speak = false)
        delay(100)
        assertTrue(careful.asked.isEmpty())
        jarvis.answer(7, question, emptyList(), false) {}
        assertFalse(careful.asked.single().tentative)
    }

    @Test fun `what needs no model is only tried by the voice`() = soon {
        val sum = listOf(Exchange(1, "do 5 plus 4", "5 + 4 = 9."))
        for ((request, answer) in listOf("Saraswati, do 12 times 12" to "12 × 12 = 144.", "times that by 2" to "9 × 2 = 18.", "what's your name" to null)) {
            val voice = Speaker()
            val jarvis = assistant(Model(tries = false), voice)
            jarvis.expect(7, request, sum, speak = true)
            val tried = voice.tried.await()
            if (answer != null) assertEquals(answer, tried)
            assertEquals("", voice.said.toString())
            assertEquals(tried, jarvis.answer(7, request, sum, true) {}.text)
            assertEquals(tried, voice.said.toString())
        }
        assertTrue(model.asked.isEmpty())
    }

    @Test fun `only talk is begun`() {
        for (talk in listOf("why is the sea salty", "tell me a joke about cats", "what should I cook tonight", "I had a long day at work", "how do vaccines work"))
            assertTrue(talk, isTalk(talk, emptyList()))
        for (other in listOf(
            "set a timer for ten minutes", "remember that I like tea", "what's twelve times nine", "draw a triangle", "show me the brain in 3D", "blink three times",
            "what's on my calendar tomorrow", "make a video of Plato saying hello", "paint a lighthouse at night", "let Plato and Brahma argue about tea", "stop",
            "how many days until Easter", "what time is it in Tokyo", "how long until 6 pm",
        )) assertFalse(other, isTalk(other, emptyList()))
    }

    @Test fun `a model that would have to read everything again isn't asked too early`() {
        for (freely in listOf(true, false)) assertEquals(250L, restBefore("What is the capital of France?", freely))
        assertEquals(600L, restBefore("What is the capital", freely = true))
        assertEquals(900L, restBefore("What is the capital", freely = false))
        assertEquals(900L, restBefore("What is the ", freely = true))
        assertNull(restBefore("What is the ", freely = false))
    }

    @Test fun `marks and capitals don't count`() {
        assertTrue(sameWords("what's the time in paris", "What's the time, in Paris?"))
        assertFalse(sameWords("what's the time in paris", "What's the time in Perth?"))
        assertTrue(sameWords("नमस्ते दुनिया", "नमस्ते, दुनिया।"))
    }
}
