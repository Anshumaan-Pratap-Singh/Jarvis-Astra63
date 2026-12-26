package dev.jarvis.astra63.core.speaking

import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecitalTest {
    /** Hums for 70 ms a letter. */
    private object Hum : SpeechEngine {
        override fun make(text: String): Flow<Utterance> = flow {
            emit(Utterance.Sound(ShortArray(text.length * 1_120) { (9_000 * sin(it * 2 * PI * 150 / 16_000)).toInt().toShort() }, 16_000))
        }
    }

    @Test fun everythingIsSaidAtOnceAndNothingIsForgotten() = runBlocking {
        val began = System.nanoTime()
        val text = "Good evening, my friends. Tonight I tell you about an extraordinary city. It was called Atlantis, and nobody has ever found it."
        val said = recite(Hum, text)
        assertTrue("${(System.nanoTime() - began) / 1e9}", System.nanoTime() - began < 3_000_000_000L)
        assertEquals(text.length * 0.07f, said.seconds, 2f)
        assertEquals(16_000, said.samplesPerSecond)
        // The mouth of the first sentence is still known at the end.
        assertNotNull(said.mouth(0.5f))
        val moves = (0..(said.seconds * 10).toInt()).mapNotNull { said.mouth(it / 10f) }
        assertTrue(moves.maxOf { it[0] } > 0.2f)
        assertTrue(moves.maxOf { it[6] } > 0.5f)
        assertEquals(8, moves.first().size)
        assertTrue(said.loudness(1f) > 0.5f)
        assertEquals(0f, said.loudness(-1f))
        assertEquals(0f, said.loudness(said.seconds + 1))
        assertNull(said.mouth(said.seconds + 1))
    }

    @Test fun nobodyWaitsSoSentencesStayWhole() = runBlocking {
        val asked = ArrayList<String>()
        val slow = object : SpeechEngine {
            override fun make(text: String): Flow<Utterance> = flow {
                asked += text
                delay(100)
                emit(Utterance.Sound(ShortArray(4_000) { 9_000 }, 16_000))
            }
        }
        val first = "The library of Alexandria was one of the largest and most important libraries of the ancient world and stood in Egypt."
        val second = "Nobody knows for certain how it was lost, although many people have told stories about a great fire in the harbour."
        recite(slow, "$first $second")
        assertEquals(listOf(first, second), asked)
    }
}
