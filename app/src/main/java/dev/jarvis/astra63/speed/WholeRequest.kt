package dev.jarvis.astra63.speed

import android.os.SystemClock
import dev.jarvis.astra63.Parts
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.ChatViewModel
import dev.jarvis.astra63.core.HearingEvent
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Step
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.films.Said
import dev.jarvis.astra63.core.hearing.SAMPLE_RATE
import dev.jarvis.astra63.hearing.Sound
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min
import kotlin.random.Random
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Takes Jarvis through a whole request as if the owner had asked him something: he loads, hears it, and says his answer
 * aloud. Each step uses the same parts as a real one, and says how long it took. Nothing of it gets into the chat or the
 * memories, and the microphone stays closed: he asks himself, with his own voice.
 *
 * Every step throws a [PartFailure] when it can't be done.
 */
internal class WholeRequest(private val parts: Parts) {
    private var heard = QUESTION
    private var asked: Asked? = null
    private var hearing = emptyList<Step>()
    private var answering = emptyList<Step>()

    /** From the last word of the question to the first one of the answer. Null when there was none. A phone without hearing begins with the thinking. */
    val steps get() = (hearing + answering).takeIf { answering.isNotEmpty() }

    /** How loud the question is just now, from 0 to 1. */
    val loudness get() = asked?.loudness ?: 0f

    /** Lets go of everything that he thinks, speaks and hears with, and loads it again. */
    suspend fun load(): String {
        parts.assistant.stop()
        parts.brain.unload()
        parts.closeEars()
        parts.voice.close()
        val began = now()
        parts.loadBrain()
        val thinks = now()
        parts.voice.prepare()
        val speaks = now()
        val ears = parts.ears()?.also { it.load() }
        val hears = now()
        // As in the chat, where he has read his orders long before anybody asks him something.
        parts.brain.practise(MANNERS, BEFORE)
        val knows = now()
        return listOfNotNull(
            if (parts.brain.state.value is BrainState.Ready) "language model ${said(thinks - began)} s" else "no language model here",
            "voice ${said(speaks - thinks)} s", if (ears == null) "no hearing here" else "hearing ${said(hears - speaks)} s", "reading my orders ${said(knows - hears)} s",
        ).joinToString(", ")
    }

    /** Makes the question that [hear] is about. */
    suspend fun prepare() {
        asked = parts.voice.record(QUESTION)?.let(::Asked)
    }

    suspend fun hear(): String = coroutineScope {
        val ears = parts.ears() ?: throw PartFailure("no hearing here")
        val sound = asked ?: throw PartFailure("no voice here to ask with")
        val words = CompletableDeferred<HearingEvent.Heard>()
        val listening = launch {
            ears.listen(parts.settings.getInt(ChatViewModel.SILENCE, ChatViewModel.DEFAULT_SILENCE_MS), sound) { if (it is HearingEvent.Heard) words.complete(it) }
        }
        try {
            val turn = withTimeoutOrNull(HEARS_MS) { words.await() } ?: throw PartFailure("heard nothing")
            heard = turn.text
            val took = now() - sound.overMs
            val sure = min(turn.quietMs.toLong(), took)
            hearing = listOf(step("being sure you had finished", sure), step("working out your words", took - sure))
            "${if (bare(heard) == bare(QUESTION)) "every word right" else "heard “$heard”"}, ${said(took)} s after the last one"
        } finally {
            asked = null
            listening.cancelAndJoin()
        }
    }

    /** Answers what [hear] understood. [begins] is called with the first sound. */
    suspend fun answer(begins: () -> Unit): String = coroutineScope {
        val words: Flow<String> =
            if (parts.brain.state.value is BrainState.Ready) parts.brain.reply(Prompt(System.nanoTime(), MANNERS, BEFORE, heard, aside = true)) else flowOf(ANSWER)
        val earlier = parts.voice.lastReport
        val began = now()
        var firstWord = 0L
        var firstSound = 0L
        val listening = launch {
            parts.voice.level.first { it > 0f }
            firstSound = now() - began
            begins()
        }
        try {
            withTimeoutOrNull(SPEAKS_MS) { parts.voice.speak(words.onEach { if (firstWord == 0L) firstWord = now() - began }) }
        } finally {
            listening.cancelAndJoin()
        }
        val report = parts.voice.lastReport.takeIf { it !== earlier } ?: throw PartFailure("the answer didn’t end in time")
        val before = report.before
        answering = listOf(
            step("thinking until my first word", firstWord), step("writing enough to say", before.gathered), step("turning it into speech", before.made),
            step("waiting so that no pause follows", before.held), step("reaching the loudspeaker", (firstSound - firstWord - before.gathered - before.made - before.held).coerceAtLeast(0)),
        )
        "speech made ${String.format(Locale.UK, "%.1f", report.pace)} times as fast as spoken, " +
            if (report.gaps == 0) "no pauses" else "pauses: ${said(report.voiceGapMs)} s for the voice, ${said(report.textGapMs)} s for the words"
    }

    private companion object {
        const val QUESTION = "What is the capital of Italy?"
        const val MANNERS = "You are a friendly assistant who is being spoken with. Answer in two or three short sentences."
        const val ANSWER = "The capital of Italy is Rome. It lies on the river Tiber, and people have lived there for almost three thousand years."
        const val HEARS_MS = 20_000L
        const val SPEAKS_MS = 40_000L

        /** What was said before the question. */
        val BEFORE = listOf(Exchange(0, "Hello.", "Hello! It’s good to hear from you."))

        fun now() = SystemClock.elapsedRealtime()
        fun step(what: String, ms: Long) = Step(what, ms / 1000.0)
        fun said(ms: Long) = String.format(Locale.UK, "%.1f", ms / 1000.0)
        fun bare(words: String) = words.lowercase().filter { it.isLetter() || it == ' ' }.trim()
    }
}

/** The question as a microphone would hear it: no sooner than it is said, after a moment of quiet and with quiet after it. */
internal class Asked(said: Said, private val now: () -> Long = SystemClock::elapsedRealtime) : Sound {
    private val samples = said.at(SAMPLE_RATE)
    private val last = samples.indexOfLast { abs(it.toInt()) > AUDIBLE } + 1
    private val hiss = Random(1)
    private var read = -BEFORE
    private var began = 0L

    @Volatile var loudness = 0f
        private set

    /** When its last word was over, by the clock of [now]. */
    val overMs get() = began + (BEFORE + last) * 1000L / SAMPLE_RATE

    override suspend fun read(samples: ShortArray) {
        if (began == 0L) began = now()
        delay(began + (BEFORE + read + samples.size) * 1000L / SAMPLE_RATE - now())
        var most = 0
        for (i in samples.indices) {
            val sound = this.samples.getOrElse(read + i) { 0 }.toInt()
            most = maxOf(most, abs(sound))
            // No room is as silent as nothing at all.
            samples[i] = (sound + hiss.nextInt(-HISS, HISS + 1)).coerceIn(-32_768, 32_767).toShort()
        }
        read += samples.size
        loudness = min(1f, most / 20_000f)
    }

    override suspend fun end() = Unit

    private companion object {
        const val BEFORE = SAMPLE_RATE / 2
        const val AUDIBLE = 300
        const val HISS = 6
    }
}

/** The same sound with [rate] samples a second. Each is the middle of those that it stands for. */
internal fun Said.at(rate: Int): ShortArray {
    val step = samplesPerSecond / rate.toDouble()
    return ShortArray((samples.size / step).toInt()) { i ->
        val from = (i * step).toInt()
        val to = ((i + 1) * step).toInt().coerceIn(from + 1, maxOf(from + 1, samples.size))
        var sum = 0
        for (at in from until to) sum += samples[at]
        (sum / (to - from)).toShort()
    }
}
