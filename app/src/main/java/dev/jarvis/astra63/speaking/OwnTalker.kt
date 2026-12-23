package dev.jarvis.astra63.speaking

import android.os.Process
import android.util.Log
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.language.Tongue
import dev.jarvis.astra63.core.speaking.Manner
import dev.jarvis.astra63.core.speaking.Utterance
import dev.jarvis.astra63.core.speaking.VoiceFiles
import dev.jarvis.astra63.core.speaking.inHall
import dev.jarvis.astra63.core.speaking.pitched
import dev.jarvis.astra63.core.speaking.pronounced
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
 */
internal class OwnTalker private constructor(
    private val files: VoiceFiles, @Volatile private var manner: Manner, @Volatile private var speed: Float, steps: Int, private val own: () -> Map<String, String>,
) : Talker {
    override val name get() = "${manner.speaker.name}, in $steps steps"

    /** More steps sound smoother and take longer. */
    @Volatile var steps = steps
        private set

    /** How many seconds of speech it makes in one second. */
    var pace = 0f
        private set

    // The model's own threads take over the priority of the one that loads it. A late sentence is heard at once, so the
    // voice goes before the drawing of the character.
    private val thread = Executors.newSingleThreadExecutor {
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_DISPLAY)
            it.run()
        }, "voice")
    }
    private val worker = CoroutineScope(SupervisorJob() + thread.asCoroutineDispatcher())
    private var model: OfflineTts? = null
    private val tongue = Tongue()

    /** Smoothness only changes between replies, because it can be heard. */
    override fun begin() {
        tongue.begin()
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
        this.manner = manner
        this.speed = speed
        return true
    }

    override fun make(text: String): Flow<Utterance> = flow { emit(onThread { timed(text) }) }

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

    private fun say(text: String): Utterance.Sound {
        val manner = manner
        val language = tongue.of(text)
        // Lowering the pitch stretches the sound, so it is made that much faster first.
        val how = GenerationConfig(speed = speed * manner.pace / manner.pitch, sid = checkNotNull(manner.speaker.id), numSteps = steps, extra = mapOf("lang" to (language?.code ?: "en"), "seed" to SEED))
        val sound = checkNotNull(model).generateWithConfig(if (language == null) pronounced(text, scripts = true, own = own()).text else text, how)
        val samples = ShortArray(sound.samples.size) { (sound.samples[it].coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort() }
        val low = pitched(samples, manner.pitch)
        return Utterance.Sound(if (manner.hall) inHall(low, sound.sampleRate) else low, sound.sampleRate)
    }

    /** Says it and learns from that how fast this phone is while everything else goes on. */
    private fun timed(text: String): Utterance.Sound {
        val started = System.nanoTime()
        val sound = say(text)
        val seconds = sound.samples.size / sound.samplesPerSecond.toFloat()
        // A word or two always takes long for its length.
        if (seconds > 1.5f) {
            val now = seconds / ((System.nanoTime() - started) / 1e9f)
            pace = if (pace == 0f) now else pace + (now - pace) * 0.4f
            if (steps == BEST_STEPS && pace < LATE) use(QUICK_STEPS)
        }
        return sound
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
                    numThreads = THREADS,
                ),
            ),
        )
        // The first sentence is always slow.
        say("Hello.")
        timed("This is about as long as most of the pieces are that a reply is cut into.")
        begin()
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

        /** Leaves a fast core each for the screen and the language model. */
        private const val THREADS = 3
        private const val START_LIMIT_MS = 60_000L
        private const val STOPPED = "Jarvis’s voice stopped working. The reply is on your screen."

        /** Loads the voice, which takes a few seconds, so do it before the first reply. */
        suspend fun start(files: VoiceFiles, manner: Manner, speed: Float, steps: Int, own: () -> Map<String, String>): OwnTalker {
            val talker = OwnTalker(files, manner, speed, steps, own)
            try {
                withTimeoutOrNull(START_LIMIT_MS) { talker.onThread(talker::load); true } ?: throw PartFailure(STOPPED)
                Log.i("JarvisVoice", "${talker.name}: ${talker.pace} times real time")
                if (talker.pace < SLOWEST) throw TooSlow(talker.pace)
                return talker
            } catch (error: Throwable) {
                talker.close()
                throw error
            }
        }
    }
}
