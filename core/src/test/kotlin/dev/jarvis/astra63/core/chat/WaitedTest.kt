package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.speaking.OPENINGS
import dev.jarvis.astra63.core.speaking.Opening
import dev.jarvis.astra63.core.speaking.Utterance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WaitedTest {
    private var now = 5_000L

    @Test fun `adds up what the owner waited for`() {
        val waited = Waited(quietMs = 512, hearingMs = 90, begun = true) { now }
        now += 40
        waited.written()
        assertNull(waited.describe())
        now += 20
        waited.enough()
        now += 40
        waited.said()
        now += 900
        waited.written()
        waited.enough()
        waited.said()
        assertEquals(702L, waited.totalMs)
        assertEquals(
            "From your last word to my first took 0.70 s: 0.51 s to be sure that you had finished, 0.09 s to hear it again, 0.04 s until I knew my first words, 0.02 s until there were enough of them and 0.04 s to say them. I had begun while you paused.",
            waited.describe(),
        )
    }

    @Test fun `a command is said before it is written`() {
        val waited = Waited(700, 0, false) { now }
        now += 30
        waited.said()
        now += 10
        waited.written()
        assertEquals("From your last word to my first took 0.73 s: 0.70 s to be sure that you had finished, 0.00 s to hear it again, 0.03 s until I knew my first words, 0.00 s until there were enough of them and 0.00 s to say them.", waited.describe())
    }

    @Test fun `a word before the answer is a number of its own`() {
        val waited = Waited(500, 100, false) { now }
        val opening = Opening("Let's see.", Utterance.Sound(ShortArray(600), 1_000))
        val asked = now
        now += 20
        waited.opened(opening)
        now += 980
        waited.written()
        now += 400
        waited.said()
        assertEquals("the answer is what counts", 2_000L, waited.totalMs)
        assertEquals(
            "From your last word to my first took 2.00 s: 0.50 s to be sure that you had finished, 0.10 s to hear it again, 1.00 s until I knew my first words, 0.00 s until there were enough of them and 0.40 s to say them. The word before that came after 0.62 s.",
            waited.describe(),
        )
    }

    @Test fun `nothing had to be heard of a request in writing`() {
        val waited = Waited.written(begun = true) { now }
        now += 700
        waited.written()
        now += 500
        waited.enough()
        now += 300
        waited.said()
        assertEquals(1_500L, waited.totalMs)
        assertEquals(
            "From your tap on Send to my first word took 1.50 s: 0.70 s until I knew my first words, 0.50 s until there were enough of them and 0.30 s to say them. I had begun while you wrote.",
            waited.describe(),
        )
    }

    @Test fun `what comes out of the loudspeaker isn't the owner's`() {
        fun left(opening: String, heard: String, after: Long = 200): String {
            val waited = Waited(500, 100, false) { now }
            val asked = now
            now += 20
            waited.opened(Opening(opening, Utterance.Sound(ShortArray(600), 1_000)))
            return waited.withoutOpening(heard, began = asked + after)
        }
        for ((opening, heard) in listOf(
            "Let's see." to "let", "Let's see." to "Let's see.", "Let's see." to "let us see", "Let me think." to "Let", "Let me think." to "let me", "Let me think." to "Let me think.",
            "Well," to "Will", "Right," to "Right.", "All right." to "Alright.", "I see." to "Icy.",
        )) assertEquals(heard, "", left(opening, heard))
        assertEquals("in Paris", left("Let's see.", "Let's see in Paris"))
        assertEquals("tomorrow at nine", left("All right.", "alright tomorrow at nine"))
        for (words in listOf("in Paris", "tomorrow", "and what about the other one", "or the day after", "in English please")) for (opening in OPENINGS) assertEquals(words, left(opening, words))
        assertEquals("long after it", "Let's see.", left("Let's see.", "Let's see.", after = 1_500))
        assertEquals("before it", "Let's see.", left("Let's see.", "Let's see.", after = 10))
        assertEquals("nothing was said before the answer", "Let's see.", Waited(500, 100, false) { now }.withoutOpening("Let's see.", now + 200))
    }
}
