package dev.jarvis.astra63.core.speaking

import dev.jarvis.astra63.core.PartFailure
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** What a speech engine makes from some text. */
sealed interface Utterance {
    /** 16-bit sound on one channel. */
    class Sound(val samples: ShortArray, val samplesPerSecond: Int) : Utterance

    /** The word that begins [at] characters into the text starts at [sample]. Optional. */
    class Word(val at: Int, val sample: Int) : Utterance
}

interface SpeechEngine {
    /** Makes the sound of [text], handing it over while the rest is still being made. Cancelling stops the work. */
    fun make(text: String): Flow<Utterance>
}

interface Loudspeaker : AutoCloseable {
    /** Queues sound to play straight after what is already queued. Returns at once. */
    fun play(samples: ShortArray)

    /** How many samples have been heard. */
    fun heard(): Long

    /** The sample that comes out of the loudspeaker right now, which can be later than what the system has taken. */
    fun sounding(): Long = heard()

    /** Stops the sound at once. */
    override fun close()
}

/**
 * How speaking a reply went, in numbers only.
 *
 * @property pace Seconds of speech made in one second of work.
 * @property voiceGapMs Silence while the voice was still making the next words.
 * @property textGapMs Silence while the reply had not got any further.
 */
class SpeechReport(val pieces: Int, val pace: Float, val gaps: Int, val voiceGapMs: Long, val textGapMs: Long)

/**
 * Reads a reply aloud while it is still being written.
 *
 * While the first piece plays, the next one arrives and is made. An engine that takes long for that would leave a
 * pause between the two, so the first sound waits until the second can follow it. Pieces are whole sentences, and one is
 * cut short only when the sound is about to run out. The silence that an engine adds around each piece is removed, so
 * that the pieces join up.
 */
class Narrator(
    private val engine: SpeechEngine,
    private val speaker: (samplesPerSecond: Int) -> Loudspeaker,
    /** How long an engine or loudspeaker may do nothing before it counts as stalled. */
    private val patienceMs: Long = 10_000,
    /** Never let less sound than this remain before asking for more. */
    private val leastMarginMs: Long = 500,
    /** Follows every sound, for a face that speaks along. */
    private val mouth: Mouth? = null,
) {
    /**
     * Returns when the last word has been heard. Cancelling stops the sound at once.
     * Throws [PartFailure] when the voice stops working, or when there was nothing to say.
     *
     * @param onSpoken How many characters of the reply have been spoken, counting the current word.
     * @param onLevel Loudness from 0 to 1 while Jarvis speaks, then a final 0.
     */
    suspend fun speak(text: Flow<String>, onSpoken: (Int) -> Unit = {}, onLevel: (Float) -> Unit = {}): SpeechReport =
        // One thread at a time, so that the parts below can share a reply without locks.
        withContext(Dispatchers.Default.limitedParallelism(1)) { Reply(onSpoken, onLevel).speak(text) }

    private inner class Reply(private val onSpoken: (Int) -> Unit, private val onLevel: (Float) -> Unit) {
        private val cutter = PieceCutter(joins = true)
        private var ended = false
        private val news = Channel<Unit>(Channel.CONFLATED)

        /** Null while the first sound waits in [held]. */
        private var output: Loudspeaker? = null
        private val held = ArrayList<ShortArray>()
        private var holdsSince = 0L
        private var rate = 1
        private var queued = 0L
        private val loudness = ArrayList<Float>()
        private val marks = ArrayList<Mark>()
        private var passed = 0
        private var spoken = 0

        private var pieces = 0
        private var workMs = 0L
        private var letters = 0
        private var soundMs = 0L
        private var gaps = 0
        private var voiceGapMs = 0L
        private var textGapMs = 0L
        private var silent = false
        private var making = false
        private var allMade = false
        private var firstText = 0L
        private var arrived = 0

        /** Ask for the next piece when this much sound is left. It allows for how long the engine takes to begin. */
        private var marginMs = 2 * leastMarginMs

        suspend fun speak(text: Flow<String>): SpeechReport = try {
            coroutineScope {
                launch {
                    text.collect {
                        if (firstText == 0L) firstText = System.nanoTime()
                        arrived += it.length
                        cutter.add(it)
                        news.trySend(Unit)
                    }
                    ended = true
                    news.trySend(Unit)
                }
                val follower = launch {
                    while (true) {
                        follow()
                        delay(FOLLOW_MS)
                    }
                }
                while (true) say((if (held.isEmpty()) next() else second()) ?: break)
                if (queued == 0L) throw PartFailure("There was nothing to say aloud.")
                start()
                allMade = true
                finishPlaying()
                follower.cancel()
            }
            SpeechReport(pieces, soundMs.toFloat() / workMs.coerceAtLeast(1), gaps, voiceGapMs, textGapMs)
        } finally {
            output?.close()
            mouth?.rest()
            onLevel(0f)
        }

        private suspend fun next(): Piece? {
            var waited = 0L
            while (true) {
                val left = leftMs()
                if (left >= marginMs) waited = 0 else if (waited == 0L) waited = System.nanoTime()
                // Silence between two sentences sounds natural, and in the middle of one it doesn't. So wait a little for
                // the end of the sentence, and longer once something has been said.
                val patience = (if (pieces == 0) FIRST_WAIT else LATER_WAIT) * leastMarginMs / 10 - (if (waited == 0L) 0 else since(waited))
                cutter.next(hurry = waited != 0L && patience <= 0)?.let { return it }
                if (ended) return cutter.finish()
                if (left < marginMs) { if (patience > 0) withTimeoutOrNull(patience + 1) { news.receive() } else news.receive() } else withTimeoutOrNull(left - marginMs + 1) { news.receive() }
            }
        }

        /** The next piece while the first sound still waits, which begins as soon as nothing will hold up what follows it. */
        private suspend fun second(): Piece? {
            if (holdsSince == 0L) holdsSince = System.nanoTime()
            while (true) {
                val left = leftMs()
                val held = since(holdsSince)
                val piece = cutter.next(hurry = false) ?: if (ended) cutter.finish() else null
                if (piece != null || ended) {
                    if (piece == null || workFor(piece.text.length) <= left || held >= LONGEST_HOLD_MS) start()
                    return piece
                }
                // How long it takes until an ordinary sentence has arrived and is made.
                val missing = (SENTENCE - cutter.waiting).coerceAtLeast(0)
                val wait = missing * since(firstText) / arrived.coerceAtLeast(1) + workFor(SENTENCE) - left
                if (wait <= 0 || held >= LONGEST_HOLD_MS) {
                    start()
                    return next()
                }
                withTimeoutOrNull(min(wait, LONGEST_HOLD_MS - held)) { news.receive() }
            }
        }

        private fun start() {
            if (held.isEmpty()) return
            output = speaker(rate).also { speaker -> held.forEach(speaker::play) }
            held.clear()
        }

        /** About how long it takes to make so many [letters]. A few take nearly as long as many. */
        private fun workFor(letters: Int) = workMs * (letters + EXTRA_LETTERS) / this.letters.coerceAtLeast(1) * 5 / 4

        private fun since(then: Long) = (System.nanoTime() - then) / 1_000_000

        private suspend fun say(piece: Piece) = coroutineScope {
            // A comma tells the voice that the sentence goes on, so it doesn't drop its pitch.
            val text = if (piece.text.last().isLetterOrDigit()) "${piece.text}," else piece.text
            val words = Words(piece)
            val trim = Trimmer()
            val start = queued
            val asked = System.nanoTime()
            var samples = 0
            var timed = false
            val whole = ArrayList<ShortArray>()
            var parts = 0
            mouth?.begin(start, piece.raw)
            making = true
            val made = engine.make(text).catch { throw it as? PartFailure ?: PartFailure(VOICE_STOPPED) }.produceIn(this)
            try {
                while (true) {
                    val part = withTimeoutOrNull(patienceMs) { made.receiveCatching() } ?: throw PartFailure(VOICE_STOPPED)
                    part.exceptionOrNull()?.let { throw it }
                    when (val utterance = part.getOrNull() ?: break) {
                        is Utterance.Sound -> {
                            if (samples == 0) marginMs = (since(asked) * 2 + 300).coerceIn(leastMarginMs, 2_500)
                            samples += utterance.samples.size
                            val ready = trim.add(utterance.samples)
                            whole += ready
                            queue(ready, utterance.samplesPerSecond)
                            // An engine that hands over a piece bit by bit is much faster than speech.
                            if (++parts > 1) start()
                        }
                        is Utterance.Word -> {
                            timed = true
                            marks += Mark(start, trim, utterance.sample, words.endAt(utterance.at))
                        }
                    }
                }
            } finally {
                made.cancel()
                making = false
            }
            pieces++
            workMs += since(asked)
            letters += text.length + EXTRA_LETTERS
            // Without the silence around it, which nobody waits for.
            soundMs += (queued - start) * 1000L / rate
            if (samples == 0) throw PartFailure(VOICE_STOPPED)
            val long = (queued - start).toInt()
            queue(ShortArray(rate * piece.pauseMs / 1000), rate)
            // The sound plays already. Listening through it takes far less time than saying it.
            val spelled = piece.text.split(SPACES).filter { it.isNotEmpty() }
            val sounds = if (timed && mouth == null) emptyList() else withContext(Dispatchers.Default) { align(spelled, joined(whole, long), rate) }
            mouth?.add(start, spelled, sounds, past = output?.sounding() ?: 0)
            if (!timed) words.place(sounds, long).forEach { (at, end) -> marks += Mark(start, trim, trim.removed + at, end) }
        }

        private suspend fun queue(samples: ShortArray, samplesPerSecond: Int) {
            if (samples.isEmpty()) return
            if (queued > 0 && samplesPerSecond != rate) throw PartFailure(VOICE_STOPPED)
            rate = samplesPerSecond
            output?.play(samples) ?: held.add(samples)
            val step = (rate * LEVEL_STEP_MS / 1000).coerceAtLeast(1)
            for (from in samples.indices step step) {
                val to = min(from + step, samples.size)
                var energy = 0.0
                for (i in from until to) energy += (samples[i] / 32768.0).let { it * it }
                // Each entry covers one step of the reply, so a short piece shares its step with the next.
                val place = ((queued + from) / step).toInt()
                while (loudness.size <= place) loudness += 0f
                loudness[place] = maxOf(loudness[place], min(1.0, LOUDNESS * sqrt(energy / (to - from))).toFloat())
            }
            queued += samples.size
        }

        private fun leftMs() = (queued - (output?.heard() ?: 0)) * 1000 / rate

        private fun follow() {
            val output = output ?: return
            val heard = if (leftMs() > 0) output.sounding() else output.heard()
            mouth?.heard(heard, rate)
            while (passed < marks.size && marks[passed].place() <= heard) spoken = maxOf(spoken, marks[passed++].end)
            val quiet = !allMade && leftMs() <= 0
            if (quiet) {
                if (!silent) gaps++
                if (making) voiceGapMs += FOLLOW_MS else textGapMs += FOLLOW_MS
            }
            silent = quiet
            onSpoken(spoken)
            onLevel(loudness.getOrElse((heard / (rate * LEVEL_STEP_MS / 1000).coerceAtLeast(1)).toInt()) { 0f })
        }

        private suspend fun finishPlaying() {
            var last = -1L
            var stillMs = 0L
            while (leftMs() > 0) {
                val left = leftMs()
                stillMs = if (left == last) stillMs + FOLLOW_MS else 0
                last = left
                // Some phones never report the last few milliseconds.
                if (stillMs > 500 && left < 300) break
                if (stillMs > patienceMs) throw PartFailure(VOICE_STOPPED)
                delay(FOLLOW_MS)
            }
            follow()
        }
    }

    private fun joined(parts: List<ShortArray>, size: Int): ShortArray {
        val all = ShortArray(size)
        var at = 0
        for (part in parts) { part.copyInto(all, at); at += part.size }
        return all
    }

    /** Where a spoken word ends in the reply, and when it starts in the sound. */
    private class Mark(private val start: Long, private val trim: Trimmer, private val sample: Int, val end: Int) {
        fun place() = start + (sample - trim.removed).coerceAtLeast(0)
    }

    private companion object {
        const val FOLLOW_MS = 40L
        const val LEVEL_STEP_MS = 50

        /** How long to wait for the end of a sentence, in tenths of the least margin. */
        const val FIRST_WAIT = 12
        const val LATER_WAIT = 30

        /** The first sound never waits longer than this for the second. */
        const val LONGEST_HOLD_MS = 3_000L

        /** How many letters an ordinary sentence has, and how many more would take as long as it takes to begin a piece. */
        const val SENTENCE = 90
        const val EXTRA_LETTERS = 60

        /** Ordinary speech averages about a quarter of full scale at most, so this fills the 0 to 1 range. */
        const val LOUDNESS = 4
        val SPACES = Regex("\\s+")
        const val VOICE_STOPPED = "Jarvis’s voice stopped working. The reply is on your screen."
    }
}

/** Matches the words an engine says with the words on screen, which can differ where Markdown or a link was. */
private class Words(piece: Piece) {
    private val said = WORD.findAll(piece.text).toList()
    private val shown = WORD.findAll(piece.raw).map { piece.from + it.range.last + 1 }.toList()

    private fun shownEnd(index: Int): Int = when {
        shown.isEmpty() -> 0
        shown.size == said.size -> shown[index]
        else -> shown[(index * shown.size / said.size).coerceAtMost(shown.lastIndex)]
    }

    fun endAt(character: Int): Int =
        shownEnd(said.indexOfLast { it.range.first <= character }.coerceAtLeast(0))

    /** When each word starts, in samples: as heard in [sounds], or by a guess when nothing was made out. */
    fun place(sounds: List<Said>, samples: Int): List<Pair<Int, Int>> {
        if (sounds.isEmpty()) return spread(samples)
        val starts = IntArray(said.size) { -1 }
        for (sound in sounds) if (starts[sound.word] < 0) starts[sound.word] = sound.from
        for (i in starts.indices) if (starts[i] < 0) starts[i] = if (i == 0) 0 else starts[i - 1]
        return said.indices.map { starts[it] to shownEnd(it) }
    }

    /** Longer words take longer. */
    private fun spread(samples: Int): List<Pair<Int, Int>> {
        val total = said.sumOf { it.value.length + 2 }.coerceAtLeast(1)
        var before = 0
        return said.mapIndexed { index, word ->
            val start = (samples.toLong() * before / total).toInt()
            before += word.value.length + 2
            start to shownEnd(index)
        }
    }

    private companion object {
        val WORD = Regex("\\S+")
    }
}

/** Removes the silence before and after a piece of speech, but keeps the pauses inside it. */
private class Trimmer {
    private var begun = false
    private var quiet = ShortArray(0)

    /** How many samples were dropped from the start. */
    var removed = 0
        private set

    /** The part of the sound so far that is certainly not trailing silence. */
    fun add(samples: ShortArray): ShortArray {
        val last = samples.indexOfLast { abs(it.toInt()) > SILENCE }
        if (last < 0) {
            if (begun) quiet += samples else removed += samples.size
            return ShortArray(0)
        }
        var from = 0
        if (!begun) {
            from = (samples.indexOfFirst { abs(it.toInt()) > SILENCE } - EDGE).coerceAtLeast(0)
            removed += from
            begun = true
        }
        val to = min(last + 1 + EDGE, samples.size)
        val ready = quiet + samples.copyOfRange(from, to)
        quiet = samples.copyOfRange(to, samples.size)
        return ready
    }
}
