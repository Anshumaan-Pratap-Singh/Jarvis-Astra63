package dev.jarvis.astra63.core.speaking

import dev.jarvis.astra63.core.PartFailure
import java.util.Collections
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RATE = 8_000

/** Plays in real time, like a loudspeaker, and notes how long it had nothing to play. */
private class FakeSpeaker : Loudspeaker {
    private var startedAt = 0L
    private var queued = 0L
    private var silentNs = 0L
    val sound = ArrayList<Short>()
    @Volatile var closed = false
    var startedPlaying = 0L
    val gapsMs get() = silentNs / 1_000_000

    @Synchronized override fun play(samples: ShortArray) {
        val now = System.nanoTime()
        if (startedAt == 0L) {
            startedAt = now
            startedPlaying = now
        }
        val runsOutAt = startedAt + queued * 1_000_000_000 / RATE
        if (now > runsOutAt) {
            silentNs += now - runsOutAt
            startedAt += now - runsOutAt
        }
        queued += samples.size
        samples.forEach { sound += it }
    }

    @Synchronized override fun heard() =
        if (startedAt == 0L) 0 else minOf(queued, (System.nanoTime() - startedAt) * RATE / 1_000_000_000)

    override fun close() { closed = true }
}

/** Says each letter for a fixed time, between two long silences, as phone voices do. */
private class FakeEngine(
    private val letterMs: Int = 6, private val startMs: Long = 30, private val timed: Boolean = true,
    private val before: suspend (String) -> Unit = {},
) : SpeechEngine {
    val said: MutableList<String> = Collections.synchronizedList(mutableListOf())
    override fun make(text: String): Flow<Utterance> = flow {
        before(text)
        delay(startMs)
        said += text
        val edge = ShortArray(RATE / 5)
        emit(Utterance.Sound(edge, RATE))
        val letter = RATE * letterMs / 1000
        text.forEachIndexed { index, _ ->
            if (timed && (index == 0 || text[index - 1] == ' ')) emit(Utterance.Word(index, edge.size + index * letter))
            emit(Utterance.Sound(ShortArray(letter) { 8_000 }, RATE))
        }
        emit(Utterance.Sound(edge, RATE))
    }
}

/** Makes a whole piece before it hands anything over, as the downloaded voices do: [startMs], and then [workMs] for each letter. */
private class SlowEngine(private val startMs: Long, private val workMs: Long, private val letterMs: Int) : SpeechEngine {
    override fun make(text: String): Flow<Utterance> = flow {
        delay(startMs + workMs * text.length)
        val edge = ShortArray(RATE / 2)
        emit(Utterance.Sound(edge + ShortArray(text.length * RATE * letterMs / 1000) { 8_000 } + edge, RATE))
    }
}

class NarratorTest {
    private val speaker = FakeSpeaker()
    private fun narrator(engine: SpeechEngine, patienceMs: Long = 10_000, marginMs: Long = 150) = Narrator(engine, { rate ->
        assertEquals(RATE, rate)
        speaker
    }, patienceMs, marginMs)

    private fun words(text: String, everyMs: Long) = flow {
        for (word in text.split(" ")) {
            emit("$word ")
            delay(everyMs)
        }
    }

    private val reply = "Tea comes from the leaves of one plant, which grows best on cool hills. " +
        "Green tea is steamed soon after picking, while black tea is left to darken in the air first. " +
        "Both of them keep for about a year if they stay dry."

    @Test fun startsLongBeforeTheReplyIsWrittenAndNeverRunsDry() = runBlocking {
        // Four times real speed: speech at 160 words a minute, and a model that writes three times faster than that.
        val engine = FakeEngine(letterMs = 16)
        val began = System.nanoTime()
        var written = 0L
        narrator(engine, marginMs = 40).speak(flow {
            words(reply, everyMs = 28).collect { emit(it) }
            written = System.nanoTime()
        })
        val startMs = (speaker.startedPlaying - began) / 1_000_000
        assertTrue("started after $startMs ms", startMs < 350)
        assertTrue("the reply took ${(written - began) / 1_000_000} ms to write", speaker.startedPlaying < written - 500_000_000)
        println("Voice: first sound after $startMs ms, ${speaker.gapsMs} ms of gaps, ${engine.said}")
        assertTrue("${speaker.gapsMs} ms of gaps in ${engine.said}", speaker.gapsMs < 60)
        assertEquals(reply, engine.said.joinToString(" ").replace(Regex(",(?= (?!which|while))"), ""))
        assertTrue("later pieces are whole sentences: ${engine.said}", engine.said.last().endsWith("stay dry.") && engine.said.size <= 5)
    }

    @Test fun theFirstSoundWaitsWhenAPauseWouldFollowIt() = runBlocking {
        // A short first sentence: 160 ms of sound, and then 480 ms of work for the next one.
        val text = "Yes, it is. " + reply
        val report = narrator(SlowEngine(startMs = 120, workMs = 4, letterMs = 14), marginMs = 40).speak(flowOf(text))
        assertEquals("no pause in ${speaker.gapsMs} ms", 0, report.gaps)
        assertTrue("${speaker.gapsMs} ms of gaps", speaker.gapsMs < 30)
        assertTrue("only sound that is heard counts for the pace, not ${report.pace}", report.pace in 1.5f..3.2f)
    }

    @Test fun theFirstSoundDoesntWaitUntilTheNextPieceIsMade() = runBlocking {
        // 420 ms of sound, and then about 1.1 s of work for a long sentence.
        val made = ArrayList<Long>()
        val slow = SlowEngine(startMs = 120, workMs = 10, letterMs = 14)
        val engine = object : SpeechEngine {
            override fun make(text: String): Flow<Utterance> = flow { slow.make(text).collect { emit(it) }; made += System.nanoTime() }
        }
        val report = narrator(engine, marginMs = 40).speak(flowOf("It is the city of Rome, yes. Green tea is steamed soon after it was picked while black tea is left to darken in the air first."))
        assertTrue("${speaker.gapsMs} ms of gaps", speaker.gapsMs < 60)
        val ahead = (made[1] - speaker.startedPlaying) / 1_000_000
        assertTrue("begins only $ahead ms before the next piece is made", ahead > 100)
        assertTrue("${report.before.held} ms", report.before.held > 0 && report.before.made > 300)
    }

    private val opening = Opening("Let's see.", Utterance.Sound(ShortArray(RATE / 10) + ShortArray(RATE / 2) { 9_000 } + ShortArray(RATE / 10), RATE))

    @Test fun aWordIsHeardAtOnceWhileTheReplyIsStillBeingMade() = runBlocking {
        val sounds = ArrayList<Pair<String?, Long>>()
        val spoken = ArrayList<Int>()
        val began = System.nanoTime()
        val engine = SlowEngine(startMs = 300, workMs = 4, letterMs = 14)
        val enough = ArrayList<Long>()
        val report = Narrator(engine, { speaker }, marginMs = 40, onSound = { sounds += it?.words to (System.nanoTime() - began) / 1_000_000 }, onEnough = { enough += (System.nanoTime() - began) / 1_000_000 })
            .speak(flow { delay(900); emit(reply) }, spoken::add, opening)
        assertEquals(listOf(opening.words, null), sounds.map { it.first })
        assertTrue("the first word came after ${sounds[0].second} ms", sounds[0].second < 250)
        assertTrue("the reply came after ${sounds[1].second} ms", sounds[1].second > 1_200)
        assertTrue("the voice began with the reply after $enough ms", enough.single() in 900 until sounds[1].second)
        assertEquals("the wait after the opening is no gap in the reply", 0, report.gaps)
        assertTrue("the opening isn't part of the text: $spoken", spoken == spoken.sorted() && spoken.last() == reply.length)
        assertEquals("both of them are heard", 9_000, speaker.sound.max().toInt())
        assertTrue(speaker.sound.count { it.toInt() == 8_000 } > RATE * 14 / 1000 * 150)
        assertTrue(speaker.closed)
    }

    @Test fun nothingIsSaidFirstWhenTheReplyIsAboutToBegin() = runBlocking {
        val sounds = ArrayList<String?>()
        val ready = object : SpeechEngine by FakeEngine() {
            override val ready = listOf(PieceCutter().run { add("It is ten past four."); checkNotNull(finish()) })
        }
        Narrator(ready, { speaker }, onSound = { sounds += it?.words }).speak(flowOf("It is ten past four."), opening = opening)
        assertEquals(listOf<String?>(null), sounds)
    }

    @Test fun anOpeningAloneIsNoReply() {
        assertThrows(PartFailure::class.java) { runBlocking { narrator(FakeEngine()).speak(flowOf(" "), opening = opening) } }
    }

    @Test fun aSingleSentenceStartsAsSoonAsItIsMade() = runBlocking {
        val began = System.nanoTime()
        narrator(SlowEngine(startMs = 50, workMs = 2, letterMs = 5)).speak(flowOf("It is ten past four."))
        assertTrue(speaker.startedPlaying - began < 300_000_000)
    }

    @Test fun theSilenceAroundEachPieceIsRemoved() = runBlocking {
        narrator(FakeEngine()).speak(flowOf("One two three. Four five six."))
        var longest = 0
        var run = 0
        for (sample in speaker.sound) {
            run = if (sample.toInt() == 0) run + 1 else 0
            longest = maxOf(longest, run)
        }
        val pauseMs = longest * 1000 / RATE
        assertTrue("$pauseMs ms between sentences, not 400", pauseMs in 200..320)
        assertTrue("starts at once", speaker.sound.indexOfFirst { it.toInt() != 0 } <= 240)
    }

    @Test fun wordsLightUpAsTheyAreSpoken() = runBlocking {
        for (timed in listOf(true, false)) {
            val seen = ArrayList<Int>()
            val text = "One **two** three four five."
            Narrator(FakeEngine(letterMs = 25, timed = timed), { FakeSpeaker() }).speak(flowOf(text), onSpoken = { seen += it })
            assertEquals("never goes back", seen.sorted(), seen)
            assertEquals("ends with everything lit", text.length, seen.last())
            assertEquals("each word has its turn", setOf(3, 11, 17, 22, 28), seen.toSet() - 0)
        }
    }

    @Test fun theLevelFollowsWhatIsHeard() = runBlocking {
        val levels = ArrayList<Float>()
        narrator(FakeEngine(letterMs = 25)).speak(flowOf("Hello there."), onLevel = { levels += it })
        assertTrue(levels.any { it > 0.8f })
        assertEquals(0f, levels.last(), 0f)
    }

    @Test fun cancellingStopsTheSoundAtOnce() = runBlocking {
        val job = launch { narrator(FakeEngine()).speak(words(reply, 10)) }
        while (speaker.heard() == 0L) delay(5)
        val asked = System.nanoTime()
        job.cancelAndJoin()
        assertTrue((System.nanoTime() - asked) / 1_000_000 < 300)
        assertTrue(speaker.closed)
    }

    @Test fun aBrokenOrSilentVoiceIsAFailure() {
        fun fails(engine: SpeechEngine, text: Flow<String> = flowOf("Hello there.")) = assertThrows(PartFailure::class.java) {
            runBlocking { narrator(engine, patienceMs = 200).speak(text) }
        }
        fails(FakeEngine { throw PartFailure("Broken.") })
        fails(FakeEngine { throw IllegalStateException("private words") }).also { assertFalse("private" in it.message.orEmpty()) }
        fails(FakeEngine { awaitCancellation() })
        fails(object : SpeechEngine { override fun make(text: String) = emptyFlow<Utterance>() })
        fails(FakeEngine(), flowOf("👍"))
    }

    @Test fun aReplyThatNobodyWroteIsNoFailure() = runBlocking {
        assertEquals(0, narrator(FakeEngine()).speak(emptyFlow()).pieces)
        assertTrue(speaker.sound.isEmpty())
        // In a debate this is all that is said before the first of them has his turn.
        assertEquals(0, narrator(FakeEngine()).speak(emptyFlow(), opening = opening).pieces)
        assertEquals("all of it is heard", speaker.sound.size.toLong(), speaker.heard())
        assertTrue(speaker.sound.isNotEmpty() && speaker.closed)
    }

    @Test fun anErrorInTheReplyItselfIsPassedOn() {
        assertThrows(IllegalStateException::class.java) {
            runBlocking { narrator(FakeEngine()).speak(flow { emit("Hello there my friend "); throw IllegalStateException() }) }
        }
        assertTrue(speaker.closed || speaker.sound.isEmpty())
    }
}
