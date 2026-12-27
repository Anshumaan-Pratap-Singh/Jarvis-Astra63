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
    /** Seconds of speech that it makes in a second when nothing else runs, or 0 when that isn't known. */
    val pace: Float get() = 0f

    /** The first pieces of the next reply, when it made them already or is just making them. */
    val ready: List<Piece> get() = emptyList()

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

/** Ordinary speech averages about a quarter of full scale at most, so this fills the 0 to 1 range. */
internal const val LOUDNESS = 4

/** The first piece has about so many letters at most, because nothing is heard until it is made. */
internal const val OPENING_LETTERS = 60

/**
 * How speaking a reply went, in numbers only.
 *
 * @property pace Seconds of speech made in one second of work.
 * @property voiceGapMs Silence while the voice was still making the next words.
 * @property textGapMs Silence while the reply had not got any further.
 * @property before What it did until the reply was heard.
 */
class SpeechReport(val pieces: Int, val pace: Float, val gaps: Int, val voiceGapMs: Long, val textGapMs: Long, val before: Before = Before(0, 0, 0)) {
    /** In ms: [gathered] enough of the reply to say something, [made] the first piece, and [held] it back so that no pause would follow it. */
    class Before(val gathered: Long, val made: Long, val held: Long)
}

/**
 * Reads a reply aloud while it is still being written.
 *
 * While one piece plays, the next one arrives and is made. A piece is a whole sentence when there is time for it. An
 * engine that takes long for that gets as much of the sentence as it can make until the sound runs out, up to a comma or
 * another good place, so that there is neither a pause nor a long wait at the start. The first piece is short for the same
 * reason. The silence that an engine adds around each piece is removed, so that the pieces join up.
 */
class Narrator(
    private val engine: SpeechEngine,
    private val speaker: (samplesPerSecond: Int) -> Loudspeaker,
    /** How long an engine or loudspeaker may do nothing before it counts as stalled. */
    private val patienceMs: Long = 10_000,
    /** A piece should be ready so long before it is needed. A pause after a sentence may be as much longer than usual. */
    private val marginMs: Long = 150,
    /** Follows every sound, for a face that speaks along. */
    private val mouth: Mouth? = null,
    /** The first sound goes to the loudspeaker: that of an [Opening], and later that of the reply itself, with null. */
    private val onSound: (Opening?) -> Unit = {},
    /** There is enough of the reply to say something, and the engine begins with it. */
    private val onEnough: () -> Unit = {},
    /** Somebody listens, so each piece is only as long as there is time for. */
    private val hurries: Boolean = true,
) {
    /**
     * Returns when the last word has been heard. Cancelling stops the sound at once.
     * Throws [PartFailure] when the voice stops working, or when nothing in the text can be said.
     *
     * @param onSpoken How many characters of the reply have been spoken, counting the current word.
     * @param opening Is heard before the reply, unless that is about to begin.
     * @param onLevel Loudness from 0 to 1 while Jarvis speaks, then a final 0.
     */
    suspend fun speak(text: Flow<String>, onSpoken: (Int) -> Unit = {}, opening: Opening? = null, onLevel: (Float) -> Unit = {}): SpeechReport =
        // One thread at a time, so that the parts below can share a reply without locks.
        withContext(Dispatchers.Default.limitedParallelism(1)) { Reply(onSpoken, onLevel).speak(text, opening) }

    private inner class Reply(private val onSpoken: (Int) -> Unit, private val onLevel: (Float) -> Unit) {
        private val cutter = PieceCutter(joins = true)
        private var ended = false
        private val news = Channel<Unit>(Channel.CONFLATED)

        private var output: Loudspeaker? = null

        /** Whether the reply itself has begun. Until then its first sound waits in [held]. */
        private var begun = false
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
        private val pacing = Pacing(engine.pace)
        private var soundMs = 0L
        private var gaps = 0
        private var voiceGapMs = 0L
        private var textGapMs = 0L
        private var silent = false
        private var making = false
        private var allMade = false
        private var firstText = 0L
        private var enoughAt = 0L
        private var madeAt = 0L
        private var begunAt = 0L

        suspend fun speak(text: Flow<String>, opening: Opening?): SpeechReport = try {
            coroutineScope {
                launch {
                    text.collect {
                        if (firstText == 0L) firstText = System.nanoTime()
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
                // It would only hold up a reply that is about to begin.
                if (opening != null && engine.ready.isEmpty()) open(opening)
                while (true) say((if (held.isEmpty()) next() else second()) ?: break)
                // Before a debate nobody has written anything, and that is no fault.
                if (pieces == 0 && firstText > 0) throw PartFailure("There was nothing to say aloud.")
                start()
                allMade = true
                finishPlaying()
                follower.cancel()
            }
            SpeechReport(pieces, soundMs.toFloat() / workMs.coerceAtLeast(1), gaps, voiceGapMs, textGapMs, SpeechReport.Before(between(firstText, enoughAt), between(enoughAt, madeAt), between(madeAt, begunAt)))
        } finally {
            output?.close()
            mouth?.rest()
            onLevel(0f)
        }

        private suspend fun next(): Piece? {
            while (true) {
                val left = leftMs()
                val prepared = engine.ready.getOrNull(pieces)
                if (prepared != null && cutter.take(prepared)) return prepared
                if (prepared != null && !ended && cutter.awaits(prepared)) { news.receive(); continue }
                val room = if (!hurries) Int.MAX_VALUE else if (pieces == 0) OPENING_LETTERS else pacing.lettersIn(left + marginMs)
                val cut = cutter.best(room)
                if (ended && (cut == null || cut.at != Break.Sentence && cutter.waiting <= room)) return cutter.finish()
                // How long it does no harm to wait for the end of the sentence, or for a better place to stop.
                val spare = when {
                    cut == null -> Long.MAX_VALUE
                    cut.rests || ended -> 0
                    pieces == 0 -> cut.patienceMs - since(firstText)
                    else -> left - pacing.workFor(cut.letters) - marginMs
                }
                if (spare > 0) news.wait(spare) else cutter.take(checkNotNull(cut)).let { if (it.text.isNotEmpty()) return it }
            }
        }

        /** The next piece while the first sound still waits, which begins as soon as nothing will hold up what follows it. */
        private suspend fun second(): Piece? {
            if (holdsSince == 0L) holdsSince = System.nanoTime()
            while (true) {
                val patience = LONGEST_HOLD_MS - since(holdsSince)
                val left = leftMs()
                val cut = cutter.best(pacing.lettersIn(left + marginMs))
                if (patience <= 0 || engine.ready.size > pieces || ended && cut == null || cut != null && pacing.workFor(cut.letters) <= left + marginMs) {
                    start()
                    return next()
                }
                if (cut?.rests == true) return next()
                news.wait(patience)
            }
        }

        private suspend fun Channel<Unit>.wait(ms: Long) {
            withTimeoutOrNull(ms) { receive() }
        }

        private fun start() {
            if (begun || held.isEmpty()) return
            val speaker = output ?: speaker(rate).also { output = it }
            held.forEach(speaker::play)
            held.clear()
            begun = true
            begunAt = System.nanoTime()
            onSound(null)
        }

        /** Lets the first sound begin while the piece after it is still being made, as soon as that will be ready in time. */
        private suspend fun startInTime(letters: Int) {
            val wait = pacing.workFor(letters) + marginMs - leftMs()
            delay(min(wait, LONGEST_HOLD_MS - since(holdsSince)).coerceAtLeast(0))
            start()
        }

        /** Says a word or two before anything of the reply is there. */
        private suspend fun open(opening: Opening) {
            val perSecond = opening.sound.samplesPerSecond
            val sound = Trimmer().add(opening.sound.samples)
            output = speaker(perSecond)
            begun = true
            queue(sound, perSecond)
            queue(ShortArray(perSecond * OPENING_REST_MS / 1000), perSecond)
            begun = false
            onSound(opening)
            if (mouth == null) return
            val words = opening.words.split(' ')
            mouth.begin(0, opening.words)
            mouth.add(0, words, withContext(Dispatchers.Default) { align(words, sound, perSecond) }, past = 0)
        }

        private fun since(then: Long) = (System.nanoTime() - then) / 1_000_000
        private fun between(from: Long, to: Long) = ((to - from) / 1_000_000).coerceAtLeast(0)

        private suspend fun say(piece: Piece) = coroutineScope {
            val text = piece.asSaid()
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
            if (pieces == 0) {
                enoughAt = asked
                onEnough()
            }
            val begins = if (held.isEmpty()) null else launch { startInTime(text.length) }
            val made = engine.make(text).catch { throw it as? PartFailure ?: PartFailure(VOICE_STOPPED) }.produceIn(this)
            try {
                while (true) {
                    val part = withTimeoutOrNull(patienceMs) { made.receiveCatching() } ?: throw PartFailure(VOICE_STOPPED)
                    part.exceptionOrNull()?.let { throw it }
                    when (val utterance = part.getOrNull() ?: break) {
                        is Utterance.Sound -> {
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
                begins?.cancel()
                made.cancel()
                making = false
            }
            if (pieces++ == 0) madeAt = System.nanoTime()
            workMs += since(asked)
            pacing.note(text.length, since(asked))
            // Without the silence around it, which nobody waits for.
            soundMs += (queued - start) * 1000L / rate
            if (samples == 0) throw PartFailure(VOICE_STOPPED)
            val long = (queued - start).toInt()
            queue(ShortArray(rate * piece.pauseMs / 1000), rate)
            // The sound plays already. Listening through it takes far less time than saying it.
            val spelled = piece.text.split(SPACES).filter { it.isNotEmpty() }
            val sounds = if (timed && mouth == null) emptyList() else withContext(Dispatchers.Default) {
                val read = figuresRead(piece.text).split(SPACES).filter { it.isNotEmpty() }
                align(if (read.size == spelled.size) read else spelled, joined(whole, long), rate)
            }
            mouth?.add(start, spelled, sounds, past = output?.sounding() ?: 0)
            if (!timed) words.place(sounds, long).forEach { (at, end) -> marks += Mark(start, trim, trim.removed + at, end) }
        }

        private suspend fun queue(samples: ShortArray, samplesPerSecond: Int) {
            if (samples.isEmpty()) return
            if (queued > 0 && samplesPerSecond != rate) throw PartFailure(VOICE_STOPPED)
            rate = samplesPerSecond
            if (begun) checkNotNull(output).play(samples) else held += samples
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
            val quiet = begun && !allMade && leftMs() <= 0
            if (quiet) {
                if (!silent) gaps++
                if (making) voiceGapMs += FOLLOW_MS else textGapMs += FOLLOW_MS
            }
            silent = quiet
            if (begun) onSpoken(spoken)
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

        /** The first sound never waits longer than this for the second. */
        const val LONGEST_HOLD_MS = 3_000L
        const val OPENING_REST_MS = 120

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
