package dev.jarvis.astra63.films

import dev.jarvis.astra63.core.films.Caption
import dev.jarvis.astra63.core.speaking.SpeechEngine
import dev.jarvis.astra63.core.speaking.Utterance
import dev.jarvis.astra63.core.speaking.recite
import dev.jarvis.astra63.look.HisLook
import dev.jarvis.astra63.look.Persona
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What is drawn needs the phone's own library, so the emulator looks at that. */
class PortraitsTest {
    /** Says each piece in a second. */
    private val engine = object : SpeechEngine {
        override fun make(text: String): Flow<Utterance> = flowOf(Utterance.Sound(ShortArray(RATE) { 5_000 }, RATE))
    }

    private fun part(who: Persona, words: String) = Part(who, HisLook(), words, runBlocking { recite(engine, words) })

    @Test fun oneSpeaksAfterTheOther() {
        val captions = ArrayList<Pair<String, ClosedFloatingPointRange<Float>>>()
        val film = Portraits({ error("Nothing is drawn yet") }, listOf(part(Persona.Plato, "Tea is better."), part(Persona.Brahma, "Coffee made the world.")), threads = 1) { words, from, to ->
            captions += words to from..to
            Caption(from, to, 0, 0, 0, 0, IntArray(0))
        }
        val (first, second) = film.said
        assertTrue(first.first > 0.3f)
        assertTrue("There is a rest between them", second.first > first.first + first.second.seconds + 0.3f)
        assertTrue("The film goes on until the last word", film.seconds > second.first + second.second.seconds + 0.5f)
        assertEquals(listOf("Tea is better.", "Coffee made the world."), captions.map { it.first })
        assertEquals(second.first, captions[1].second.start, 0.01f)
        assertEquals(second.first + second.second.seconds, captions[1].second.endInclusive, 0.01f)
        film.close()
    }

    private companion object {
        const val RATE = 16_000
    }
}
