package dev.jarvis.astra63.speaking

import android.os.Process
import android.util.Log
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.VOICE_CORES
import dev.jarvis.astra63.core.language.Tongue
import dev.jarvis.astra63.core.speaking.Manner
import dev.jarvis.astra63.core.speaking.OPENINGS
import dev.jarvis.astra63.core.speaking.Opening
import dev.jarvis.astra63.core.speaking.Regional
import dev.jarvis.astra63.core.speaking.SaidBefore
import dev.jarvis.astra63.core.speaking.SpeechEngine
import dev.jarvis.astra63.core.speaking.Utterance
import dev.jarvis.astra63.core.speaking.VoiceFiles
import dev.jarvis.astra63.core.speaking.inHall
import dev.jarvis.astra63.core.speaking.mixed
import dev.jarvis.astra63.core.speaking.pitched
import dev.jarvis.astra63.core.speaking.rested
import dev.jarvis.astra63.core.speaking.spliced
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The voice works on this phone but can't keep up with speech. */
internal class TooSlow(val pace: Float) : Exception("Speech is made at $pace times real time")

/**
 * One of the downloaded voices. It runs on the processor, because the language model and the screen share the graphics
 * chip. The model does everything on one thread of its own, so that nothing has to wait when a reply is stopped, and it
 * is never freed in the middle of its work.
 *
 * @param before What it found out the last time, so that it starts sooner.
 */
internal class OwnTalker private constructor(
    private val files: VoiceFiles, manner: Manner, speed: Float, steps: Int, private val own: () -> Map<String, String>,
    private val before: SaidBefore?,
) : Talker {
    /** Somebody who speaks: how, how fast, and in which language just now. */
    private class Somebody(val manner: Manner, val speed: Float, val tongue: Tongue = Tongue())

    @Volatile private var now = Somebody(manner, speed)
    override val name get() = "${now.manner.speaker.name}, in $steps steps"

    /** More steps sound smoother and take longer. */
    @Volatile var steps = steps
        private set

    /** How many seconds of speech it makes in one second, without the silence around each piece. */
    override var pace = 0f
        private set

    // The model's own threads take over the priority and the cores of the one that loads it. A late sentence is heard at
    // once, so the voice goes before everything else.
    private val thread = Executors.newSingleThreadExecutor {
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
            Processor.takeForVoice()
            it.run()
        }, "voice")
    }
    private val worker = CoroutineScope(SupervisorJob() + thread.asCoroutineDispatcher())
    private var model: OfflineTts? = null

    /** How many samples a second have. The model can't be asked from another thread, because it may be gone by then. */
    @Volatile private var rate = 0

    /** Words from other languages that were said before, so that a name that comes again costs nothing. */
    private val words = object : LinkedHashMap<String, ShortArray>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, ShortArray>) = size > MOST_WORDS
    }

    /** What can be said at once, by the words and by who says them. */
    private val openings = ConcurrentHashMap<String, ShortArray>()

    override fun opening(words: String): Opening? {
        val sound = openings[openingKey(words, now)] ?: return null
        return Opening(words, Utterance.Sound(sound, rate))
    }

    private fun openingKey(words: String, who: Somebody) = "opening $words ${who.manner} ${who.speed}"

    /** Smoothness only changes between replies, because it can be heard. */
    override fun begin() {
        now.tongue.begin()
        if (pace > 0) before?.pace = paceAt(BEST_STEPS)
        if (pace > 0) use(if (paceAt(BEST_STEPS) >= COMFORTABLE) BEST_STEPS else QUICK_STEPS)
    }

    /** About how fast it would be with so many [steps]. The rest of the work takes about as long as one more. */
    private fun paceAt(steps: Int) = pace * (this.steps + 1) / (steps + 1)

    private fun use(steps: Int) {
        pace = paceAt(steps)
        this.steps = steps
    }

    override fun use(manner: Manner, speed: Float): Boolean {
        if (manner.speaker.id == null || thread.isShutdown) return false
        if (manner != now.manner || speed != now.speed) {
            val next = Somebody(manner, speed, now.tongue)
            now = next
            worker.launch { practise(next) }
        }
        return true
    }

    override fun make(text: String): Flow<Utterance> = flow { emit(onThread { say(text, now) }) }

    /** Somebody else with a voice from the same files, who can speak in between. */
    fun beside(manner: Manner, speed: Float): SpeechEngine {
        val other = Somebody(manner, speed)
        return object : SpeechEngine {
            override fun make(text: String): Flow<Utterance> = flow { emit(onThread { say(text, other) }) }
        }
    }

    /** Waits for [work], but not for the end of it when this is cancelled. */
    private suspend fun <T> onThread(work: () -> T): T {
        val result = CompletableDeferred<T>()
        val job = worker.launch {
            try {
                result.complete(work())
            } catch (error: Throwable) {
                result.completeExceptionally(PartFailure(STOPPED, error))
            }
        }
        // Once it is closed, nothing runs any more.
        job.invokeOnCompletion { result.completeExceptionally(PartFailure(STOPPED)) }
        try {
            return result.await()
        } finally {
            job.cancel()
        }
    }

    private fun say(text: String, who: Somebody): Utterance.Sound {
        val language = who.tongue.of(text)
        return Utterance.Sound(asHeard(if (language == null) english(text, who) else read(text, language.code, who), who.manner), rate)
    }

    private fun asHeard(sound: ShortArray, manner: Manner): ShortArray {
        val low = pitched(sound, manner.pitch)
        return if (manner.hall) inHall(low, rate) else low
    }

    /**
     * English only ever sounds English, and a word from another language only as it does there. The voice can't do both in
     * one go, so it says them one by one.
     */
    private fun english(text: String, who: Somebody): ShortArray {
        val mixed = mixed(text, own())
        val sentence = read(mixed.text, ENGLISH, who, measured = true)
        val others = mixed.parts.map { it.letters to kept(it, who) }
        return spliced(sentence, rate, mixed.text, others) ?: sentence
    }

    private fun kept(part: Regional, who: Somebody) = words.getOrPut(key(part, who)) { word(part.native, part.code, who) }

    private fun key(part: Regional, who: Somebody) = "${part.code} ${part.native} ${who.manner} ${who.speed}"

    /** Says the characters' own names ahead of time where they come from another language, or the first "I'm Brahma" would take longer. */
    private fun practise(who: Somebody) {
        try {
            for (part in mixed(NAMES, own()).parts) {
                val key = key(part, who)
                words.getOrPut(key) { before?.sound(key) ?: word(part.native, part.code, who).also { before?.keep(key, it) } }
            }
        } catch (error: Exception) {
            // Then it is said when it is needed, and what is wrong shows there.
            Log.w("JarvisVoice", "No names ahead of time", error)
        }
        practise(who, OPENINGS)
    }

    /** The same for what he may say while he thinks. A reply that comes in between only waits for one of them. */
    private fun practise(who: Somebody, openings: List<String>) {
        val words = openings.firstOrNull() ?: return
        if (before == null || who !== now) return
        worker.launch {
            try {
                val key = openingKey(words, who)
                this@OwnTalker.openings.getOrPut(key) { before.sound(key) ?: asHeard(read(words, ENGLISH, who, OPENING_PACE), who.manner).also { before.keep(key, it) } }
                practise(who, openings.drop(1))
            } catch (error: Exception) {
                Log.w("JarvisVoice", "Nothing to say while he thinks", error)
            }
        }
    }

    /** A word alone is said too fast to be made out, and a short one even more so. */
    private fun word(native: String, code: String, who: Somebody): ShortArray {
        val word = read(native, code, who, WORD_PACE)
        return if (word.size < rate * SHORT_WORD) read(native, code, who, SHORT_WORD_PACE) else word
    }

    /** Reads [text] in one language. When it is [measured], it shows how fast this phone is while everything else goes on. */
    private fun read(text: String, code: String, who: Somebody, pace: Float = 1f, measured: Boolean = false): ShortArray {
        val manner = who.manner
        // Lowering the pitch stretches the sound, so it is made that much faster first.
        val how = GenerationConfig(speed = who.speed * pace * manner.pace / manner.pitch, sid = checkNotNull(manner.speaker.id), numSteps = steps, extra = mapOf("lang" to code, "seed" to SEED))
        val started = System.nanoTime()
        Processor.voiceWorks = true
        val sound = try {
            checkNotNull(model).generateWithConfig(text, how)
        } finally {
            Processor.voiceWorks = false
        }
        val samples = rested(ShortArray(sound.samples.size) { (sound.samples[it].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort() }, sound.sampleRate, LONGEST_REST_MS)
        if (measured) learn(samples.size / sound.sampleRate.toFloat() / manner.pitch, (System.nanoTime() - started) / 1e9f)
        return samples
    }

    /** It took [work] seconds to make so many [seconds] of speech. */
    private fun learn(seconds: Float, work: Float) {
        // A word or two always takes long for its length.
        if (seconds < 1.5f) return
        val now = seconds / work
        pace = if (pace == 0f) now else pace + (now - pace) * 0.4f
        if (steps == BEST_STEPS && pace < LATE) use(QUICK_STEPS)
    }

    private fun load() {
        model = OfflineTts(
            config = OfflineTtsConfig(
                model = OfflineTtsModelConfig(
                    supertonic = OfflineTtsSupertonicModelConfig(
                        durationPredictor = files.durationPredictor.path, textEncoder = files.textEncoder.path,
                        vectorEstimator = files.vectorEstimator.path, vocoder = files.vocoder.path, ttsJson = files.settings.path,
                        unicodeIndexer = files.characters.path, voiceStyle = files.voices.path,
                    ),
                    numThreads = VOICE_CORES,
                ),
            ),
        ).also { rate = it.sampleRate() }
        pace = before?.pace ?: 0f
        if (pace == 0f) {
            warmUp()
            say("This is about as long as most of the pieces are that a reply is cut into.", now)
        }
        begin()
    }

    /** The first sentence is always slow. */
    private fun warmUp() {
        say("Hello.", now)
    }

    /** What makes the first reply sound sooner but needn't be waited for. */
    private fun rehearse(warm: Boolean) = worker.launch {
        try {
            if (!warm) warmUp()
        } catch (error: Exception) {
            Log.w("JarvisVoice", "No first word ahead of time", error)
        }
        practise(now)
    }

    override fun close() {
        if (thread.isShutdown) return
        thread.execute { model?.release() }
        thread.shutdown()
    }

    companion object {
        const val BEST_STEPS = 8
        private const val QUICK_STEPS = 5

        /** Every piece starts from the same noise. With a new one each time, the accent changed from piece to piece. */
        private const val SEED = "7"

        /** Below this, a voice that is quick enough alone could fall behind while a model writes. */
        private const val COMFORTABLE = 2f

        /** Too close to falling behind to wait for the end of the reply. */
        private const val LATE = 1.3f

        /** Slower than this, more would be silence than speech. */
        private const val SLOWEST = 0.7f

        private const val ENGLISH = "en"
        private const val NAMES = "Iris, Plato, Brahma"

        /** How much slower a word is said that stands alone, also one shorter than so many seconds, and how many are kept. */
        private const val WORD_PACE = 0.8f
        private const val SHORT_WORD = 0.45f
        private const val SHORT_WORD_PACE = 0.7f
        private const val OPENING_PACE = 0.92f
        private const val MOST_WORDS = 150

        /** The longest rest at a comma. The voices sometimes wait twice as long. */
        private const val LONGEST_REST_MS = 240
        private const val START_LIMIT_MS = 60_000L
        private const val PATIENT_LIMIT_MS = 300_000L
        private const val STOPPED = "Jarvis’s voice stopped working. The reply is on your screen."

        /**
         * Loads the voice, which takes a few seconds, so do it before the first reply.
         *
         * @param patient Nobody hears it while it works, so it may be slower than speech.
         */
        suspend fun start(
            files: VoiceFiles, manner: Manner, speed: Float, steps: Int, own: () -> Map<String, String>, before: SaidBefore? = null, patient: Boolean = false,
        ): OwnTalker {
            val knows = (before?.pace ?: 0f) > 0
            val talker = OwnTalker(files, manner, speed, steps, own, before)
            try {
                withTimeoutOrNull(if (patient) PATIENT_LIMIT_MS else START_LIMIT_MS) { talker.onThread(talker::load); true } ?: throw PartFailure(STOPPED)
                Log.i("JarvisVoice", "${talker.name}: ${talker.pace} times real time")
                if (talker.pace < SLOWEST && !patient) {
                    before?.pace = 0f
                    throw TooSlow(talker.pace)
                }
                talker.rehearse(warm = !knows)
                return talker
            } catch (error: Throwable) {
                talker.close()
                throw error
            }
        }
    }
}
