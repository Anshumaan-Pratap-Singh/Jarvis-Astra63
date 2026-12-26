package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.HearingEvent
import java.util.concurrent.AbstractExecutorService
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnListenerTest {
    /** The first sample of each window doubles as its speech probability. */
    private class FakeDetector : SpeechDetector {
        var resets = 0
        override fun probability(window: FloatArray) = window[0]
        override fun reset() {
            resets++
        }
    }

    private class FakeRecogniser(private val partials: List<String>, private val finals: List<String>) : Recogniser {
        val turns = mutableListOf<MutableList<Float>>()
        private var calls = 0

        override fun start() {
            turns += mutableListOf<Float>()
            calls = 0
        }

        override fun accept(samples: FloatArray): String {
            turns.last() += samples.toList()
            return partials.getOrElse(calls++) { partials.lastOrNull().orEmpty() }
        }

        override fun finish() = finals[turns.lastIndex]
    }

    private val events = mutableListOf<HearingEvent>()
    private val detector = FakeDetector()
    private var clock = 0

    /** Each window carries its own number, so tests can see exactly which audio arrived. */
    private fun window(probability: Float) = FloatArray(WINDOW_SAMPLES) { if (it == 0) probability else clock.toFloat() }.also { clock++ }

    private fun TurnListener.hear(probability: Float, windows: Int) = repeat(windows) { accept(window(probability)) }

    private fun listener(recogniser: Recogniser, second: SecondHearing? = null) = TurnListener(detector, recogniser, 700, second) { events += it }

    private fun words() = events.filter { it !is HearingEvent.Level }

    private fun windowsHeard(turn: List<Float>) = turn.chunked(WINDOW_SAMPLES).map { it[1].toInt() }

    @Test
    fun reportsOneTurnInOrder() {
        val recogniser = FakeRecogniser(listOf("", "set", "set", "set a timer"), listOf("Set a timer."))
        listener(recogniser).apply {
            hear(0f, 30)
            hear(1f, 20)
            hear(0f, 30)
        }
        assertEquals(
            listOf(
                HearingEvent.SpeechStarted,
                HearingEvent.Partial("Set"),
                HearingEvent.Partial("Set a timer"),
                HearingEvent.Likely("Set a timer"),
                HearingEvent.Heard("Set a timer."),
            ),
            words(),
        )
        assertEquals(80, events.count { it is HearingEvent.Level })
        assertEquals(1, detector.resets)
    }

    @Test
    fun preRollKeepsTheFirstWordAndNothingEarlier() {
        val recogniser = FakeRecogniser(emptyList(), listOf("Stop"))
        listener(recogniser).apply {
            hear(0f, 30)
            hear(1f, 20)
            hear(0f, 40)
        }
        // Speech began at window 30 and was noticed at 32. The silence that ended the turn is included once.
        assertEquals((11..71).toList(), windowsHeard(recogniser.turns.single()))
    }

    @Test
    fun speechFromTheFirstWindowIsKept() {
        val recogniser = FakeRecogniser(emptyList(), listOf("Stop"))
        listener(recogniser).apply {
            hear(1f, 10)
            hear(0f, 22)
        }
        assertEquals((0..31).toList(), windowsHeard(recogniser.turns.single()))
    }

    @Test
    fun noiseClearsTheScreenAndIsNeverHeard() {
        val recogniser = FakeRecogniser(listOf("um"), listOf("Um."))
        listener(recogniser).apply {
            hear(1f, 5)
            hear(0f, 30)
        }
        assertEquals(listOf(HearingEvent.SpeechStarted, HearingEvent.Partial("Um"), HearingEvent.Partial("")), words())
    }

    @Test
    fun aWordThatTheQuickHearingMissedIsHeardAgain() {
        val sure = object : SecondHearing {
            override fun hear(samples: FloatArray) = "Made up."
            override fun hearIfSure(samples: FloatArray) = "Yes."
        }
        listener(FakeRecogniser(emptyList(), listOf("", "")), sure).apply {
            hear(1f, 9)
            hear(0f, 30)
            // Too short for a word.
            hear(1f, 4)
            hear(0f, 30)
        }
        assertEquals(listOf(HearingEvent.SpeechStarted, HearingEvent.Heard("Yes."), HearingEvent.SpeechStarted, HearingEvent.Partial("")), words())
    }

    @Test
    fun quietRoomsNeverReachTheRecogniser() {
        val recogniser = FakeRecogniser(emptyList(), emptyList())
        listener(recogniser).hear(0.1f, 500)
        assertTrue(recogniser.turns.isEmpty())
        assertTrue(words().isEmpty())
    }

    @Test
    fun turnsDoNotShareAudio() {
        val recogniser = FakeRecogniser(emptyList(), listOf("First one", "Second one"))
        listener(recogniser).apply {
            repeat(2) {
                hear(1f, 10)
                hear(0f, 25)
            }
        }
        assertEquals(listOf(HearingEvent.Heard("First one"), HearingEvent.Heard("Second one")), words().filterIsInstance<HearingEvent.Heard>())
        val (first, second) = recogniser.turns.map(::windowsHeard)
        assertTrue(first.last() < second.first())
    }

    @Test
    fun hearsTheWholeTurnAgainAndKeepsTheBetterWords() {
        val recogniser = FakeRecogniser(listOf("plot arc sign"), listOf("plot the arc sign of eggs please", "plot the arc sign of eggs please", "um"))
        val again = mutableListOf<List<Int>>()
        val better = ArrayDeque(listOf("Plot the arc sine of x, please.", "Plot."))
        listener(recogniser) { samples -> again += windowsHeard(samples.toList()); better.removeFirst() }.apply {
            repeat(3) {
                hear(0f, 30)
                hear(1f, 20)
                hear(0f, 30)
            }
        }
        // The second time most of the words are missing, and the third time nothing was said, so nobody listens again.
        assertEquals(listOf("Plot the arcsine of x, please.", "Plot the arcsine of x please"), events.filterIsInstance<HearingEvent.Heard>().map { it.text })
        assertEquals(recogniser.turns.take(2).map(::windowsHeard), again)
    }

    @Test
    fun theHearingForEnglishLeavesHindiAlone() {
        var asked = 0
        val recogniser = FakeRecogniser(listOf("मौसम"), listOf("आज मौसम कैसा है?", "How is the weather?"))
        val listener = TurnListener(detector, recogniser, 700, { asked++; "How is the feather?" }, anyLanguage = true) { events += it }
        repeat(2) {
            listener.hear(0f, 30)
            listener.hear(1f, 20)
            listener.hear(0f, 30)
        }
        assertEquals(listOf("आज मौसम कैसा है?", "How is the feather?"), events.filterIsInstance<HearingEvent.Heard>().map { it.text })
        assertEquals(1, asked)
    }

    @Test
    fun writesNamesLikeTheOwnerFromTheFirstWord() {
        val recogniser = FakeRecogniser(listOf("text Kavia"), listOf("Text Kavia."))
        val known = KnownNames(listOf("Kavya"))
        val listener = TurnListener(detector, recogniser, 700, { "Text Cavya." }, aside = AtOnce(), names = { known.fix(it) }) { events += it }
        listener.hear(0f, 30)
        listener.hear(1f, 20)
        listener.hear(0f, 30)
        assertEquals(listOf("Text Kavya", "Text Kavya."), events.filterIsInstance<HearingEvent.Partial>().map { it.text })
        assertEquals(listOf("Text Kavya."), events.filterIsInstance<HearingEvent.Heard>().map { it.text })
    }

    /** Does everything at once, so that a test knows when it is done. */
    private class AtOnce : AbstractExecutorService() {
        override fun execute(work: Runnable) = work.run()
        override fun shutdown() = Unit
        override fun shutdownNow(): List<Runnable> = emptyList()
        override fun isShutdown() = false
        override fun isTerminated() = false
        override fun awaitTermination(timeout: Long, unit: TimeUnit) = true
    }

    private fun early(recogniser: Recogniser, second: SecondHearing) = TurnListener(detector, recogniser, 700, second, aside = AtOnce()) { events += it }

    /** So many quiet windows pass before the turn is over. */
    private fun TurnListener.quietUntilHeard(): Int {
        var windows = 0
        while (events.none { it is HearingEvent.Heard }) {
            hear(0f, 1)
            check(++windows < 100)
        }
        return windows
    }

    @Test
    fun hearsAgainWhileTheOwnerPauses() {
        val recogniser = FakeRecogniser(listOf("tell me about rome"), listOf("the quick words are never finished"))
        val again = mutableListOf<List<Int>>()
        early(recogniser) { samples -> again += windowsHeard(samples.toList()); "Tell me about Rome." }.apply {
            hear(1f, 20)
            assertEquals(22, quietUntilHeard())
        }
        // Eight quiet windows are a quarter of a second.
        assertEquals(listOf((0..27).toList()), again)
        assertEquals(HearingEvent.Heard("Tell me about Rome."), events.last())
    }

    @Test
    fun aPauseTellsWhatWasProbablySaid() {
        val recogniser = FakeRecogniser(listOf("tell me about rome"), emptyList())
        val careful = ArrayDeque(listOf("Tell me about Rome.", "Tell me about Rome and its emperors."))
        early(recogniser) { careful.removeFirst() }.apply {
            hear(1f, 20)
            hear(0f, 7)
            assertTrue(events.none { it is HearingEvent.Likely })
            hear(0f, 3)
            assertEquals(HearingEvent.Likely("Tell me about Rome."), events.last { it !is HearingEvent.Level })
            hear(1f, 2)
            assertEquals(HearingEvent.GoesOn, events.last { it !is HearingEvent.Level })
            hear(1f, 20)
            assertEquals(1, events.count { it == HearingEvent.GoesOn })
            quietUntilHeard()
        }
        assertEquals(HearingEvent.Heard("Tell me about Rome and its emperors."), events.last())
    }

    @Test
    fun whatWasHeardInAPauseIsForgottenWhenTheOwnerGoesOn() {
        val recogniser = FakeRecogniser(listOf("tell me about rome"), listOf("tell me about rome and its emperors"))
        var asked = 0
        early(recogniser) { if (++asked == 1) "Tell me about Rome." else "Tell me about Rome and its emperors." }.apply {
            hear(1f, 20)
            hear(0f, 12)
            hear(1f, 20)
            quietUntilHeard()
        }
        assertEquals(2, asked)
        assertEquals(HearingEvent.Heard("Tell me about Rome and its emperors."), events.last())
    }

    @Test
    fun aWholeQuestionNeedsNoLongPause() {
        val recogniser = FakeRecogniser(listOf("what is the capital of france"), listOf("what is the capital of france"))
        early(recogniser) { "What is the capital of France?" }.apply {
            hear(1f, 20)
            assertEquals(10, quietUntilHeard())
        }
    }

    @Test
    fun aQuestionThatBreaksOffDoes() {
        val recogniser = FakeRecogniser(listOf("what is the capital"), listOf("what is the capital of the"))
        early(recogniser) { "What is the capital of the?" }.apply {
            hear(1f, 20)
            assertEquals(22, quietUntilHeard())
        }
    }

    @Test
    fun theQuickWordsStayWhenTheOthersMissTooMuch() {
        val recogniser = FakeRecogniser(listOf("plot the arc sign of eggs"), listOf("plot the arc sign of eggs please"))
        val again = ArrayDeque(listOf("Plot.", "Plot."))
        early(recogniser) { again.removeFirst() }.apply {
            hear(1f, 20)
            quietUntilHeard()
        }
        assertEquals(HearingEvent.Heard("Plot the arcsine of x please"), events.last())
    }

    @Test
    fun thePauseShowsTheCarefulWordsAndTheQuickOnesGoOnFromThere() {
        val recogniser = object : Recogniser {
            private var windows = 0
            override fun start() = Unit
            override fun accept(samples: FloatArray): String {
                windows += samples.size / WINDOW_SAMPLES
                return if (windows < 30) "what is the time in tokyo" else "what is the time in tokyo and in wrong"
            }
            override fun finish() = "what is the time in tokyo and in wrong"
        }
        val careful = ArrayDeque(listOf("What’s the time in Kyoto?", "What’s the time in Kyoto and in Rome?"))
        early(recogniser) { careful.removeFirst() }.apply {
            hear(1f, 15)
            hear(0f, 9)
            hear(1f, 20)
            quietUntilHeard()
        }
        assertEquals(
            listOf("What is the time in tokyo", "What’s the time in Kyoto?", "What’s the time in Kyoto and in wrong", "What’s the time in Kyoto and in Rome?"),
            events.filterIsInstance<HearingEvent.Partial>().map { it.text },
        )
    }

    /** Leaves out what somebody else said, and was told [answer] about the turn. */
    private class Owner(private val answer: String) : SecondHearing {
        val calls = mutableListOf<String>()
        val followed = mutableListOf<Float>()
        override val knowsTheOwner = true
        override fun begin() { calls += "begin" }
        override fun follow(samples: FloatArray) { followed += samples.toList() }
        override fun hear(samples: FloatArray): String {
            calls += "hear ${samples.toList() == followed}"
            return answer
        }
    }

    @Test
    fun leavesOutWhatSomebodyElseSaid() {
        val second = Owner("Stop.")
        early(FakeRecogniser(listOf("and now the weather for tomorrow stop"), listOf("and now the weather for tomorrow stop")), second).apply {
            hear(1f, 20)
            quietUntilHeard()
        }
        assertEquals(HearingEvent.Heard("Stop."), events.last())
        assertEquals(listOf("begin", "hear true"), second.calls)
    }

    @Test
    fun aTelevisionAloneIsNotAQuestion() {
        early(FakeRecogniser(listOf("and now the weather"), listOf("and now the weather")), Owner("")).apply {
            hear(1f, 20)
            hear(0f, 30)
        }
        assertEquals(HearingEvent.Partial(""), events.last { it !is HearingEvent.Level })
        assertTrue(events.none { it is HearingEvent.Heard })
    }
}
