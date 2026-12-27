package dev.jarvis.astra63.core.speaking

import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Test

class RehearsalTest {
    private val made = CopyOnWriteArrayList<String>()
    private val engine = object : SpeechEngine {
        override fun make(text: String): Flow<Utterance> = flow {
            made += text
            emit(Utterance.Sound(ShortArray(text.length), 16_000))
        }
    }
    private val rehearsal = Rehearsal(engine, CoroutineScope(SupervisorJob() + Dispatchers.Default))
    private fun soon(work: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(5_000, work) }

    @Test fun `the first sentences are there at once and the rest is made`() = soon {
        val first = "The sea is salty because rivers bring the salt."
        val second = "They wash it out of the rocks that they run over."
        rehearsal.learn(flowOf(first, " ", second, " ", "The sun takes the water away again, and the salt stays."))
        assertEquals(listOf(first, second), made)
        assertEquals(first.length, (rehearsal.make(first).toList().single() as Utterance.Sound).samples.size)
        assertEquals(2, made.size)
        rehearsal.make("Something else.").toList()
        assertEquals("Something else.", made.last())
    }

    @Test fun `it doesn't wait for the end of the reply`() = soon {
        val learning = launch {
            rehearsal.learn(flow {
                emit("The sea is salty because rivers bring the salt. They")
                awaitCancellation()
            })
        }
        while (made.isEmpty()) delay(5)
        assertEquals("The sea is salty because rivers bring the salt.", made.single())
        learning.cancel()
    }

    @Test fun `nothing to say is fine`() = soon {
        rehearsal.learn(flowOf(" "))
        assertEquals(emptyList<String>(), made)
    }
}
