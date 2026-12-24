package dev.jarvis.astra63.hearing

import android.content.Context
import android.util.Log
import dev.jarvis.astra63.core.Ears
import dev.jarvis.astra63.core.HearingEvent
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.hearing.HearingFiles
import dev.jarvis.astra63.core.hearing.MicrophoneWatch
import dev.jarvis.astra63.core.hearing.SecondHearing
import dev.jarvis.astra63.core.hearing.SecondHearingFiles
import dev.jarvis.astra63.core.hearing.TurnListener
import dev.jarvis.astra63.core.hearing.WINDOW_SAMPLES
import dev.jarvis.astra63.core.hearing.WorldHearingFiles
import dev.jarvis.astra63.core.language.languageOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Speech input through sherpa-onnx. The models load once, on [load] or the first [listen], and stay in
 * memory until [close]. Events arrive in order on a background thread.
 */
internal class SherpaEars(
    context: Context, private val files: HearingFiles, private val secondFiles: SecondHearingFiles? = null,
    private val worldFiles: WorldHearingFiles? = null,
) : Ears, AutoCloseable {
    private val context = context.applicationContext
    private val mutex = Mutex()
    private var engine: SherpaEngine? = null

    /** Knows many languages, and takes more of the processor. Listens whenever Jarvis is quiet. */
    private var world: SherpaEngine? = null
    private var worldFailed = false

    /** Loads in the background, because it takes seconds and Jarvis can listen without it. */
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var second: SherpaSecondHearing? = null
    private var secondStarted = false

    /** What the second hearing took for the last sentence, in milliseconds, or null without one. */
    val secondMs get() = second?.lastMs?.takeIf { it > 0 }

    @Volatile
    private var closed = false

    /** Loads the models without opening the microphone, so the first turn starts at once. */
    suspend fun load() = withEngine(worldly = true) { }

    override suspend fun listen(silenceMs: Int, onEvent: (HearingEvent) -> Unit) = withEngine(worldly = true) { engine ->
        try {
            hear(engine, silenceMs, Microphone.open(context), onEvent)
        } catch (failure: PartFailure) {
            // A phone may give only silence one way and not the other, so try once with its effects before giving up.
            if (failure.message != MicrophoneWatch.NOTHING) throw failure
            hear(engine, silenceMs, Microphone.open(context, effects = false), onEvent)
        }
    }

    /** The same for [sound] that has begun already, which ends with this. */
    internal suspend fun listen(silenceMs: Int, sound: Sound, onEvent: (HearingEvent) -> Unit) = try {
        withEngine(worldly = true) { engine -> hear(engine, silenceMs, sound, onEvent) }
    } finally {
        withContext(NonCancellable) { sound.end() }
    }

    /**
     * Listens while Jarvis speaks. Most of what it hears then is Jarvis, which isn't worth hearing a second time, so it
     * only does that while [careful] says so.
     */
    suspend fun overhear(silenceMs: Int, careful: () -> Boolean, onEvent: (HearingEvent) -> Unit) = withEngine(worldly = false) { engine ->
        hear(engine, silenceMs, Microphone.open(context, duringSpeech = true), onEvent) { if (careful()) hearInAnyLanguage(it) else "" }
    }

    private suspend fun hear(
        engine: SherpaEngine, silenceMs: Int, sound: Sound, onEvent: (HearingEvent) -> Unit, again: SecondHearing = SecondHearing(::hearAgain),
    ) {
        try {
            val listener = TurnListener(engine, engine, silenceMs, if (secondFiles == null && worldFiles == null) null else again, engine === world, onEvent)
            val samples = ShortArray(WINDOW_SAMPLES)
            while (true) {
                sound.read(samples)
                listener.accept(FloatArray(WINDOW_SAMPLES) { samples[it] / 32_768f })
            }
        } finally {
            withContext(NonCancellable) { sound.end() }
        }
    }

    /** Safe from any thread. Frees the models at once, or as soon as the current [listen] has ended. */
    override fun close() {
        closed = true
        releaseIfIdle()
    }

    private suspend fun withEngine(worldly: Boolean, block: suspend (SherpaEngine) -> Unit) = withContext(Dispatchers.IO) {
        mutex.lock()
        try {
            if (closed) throw PartFailure(FAILED)
            val ready = (if (worldly) world() else null) ?: engine ?: SherpaEngine(files).also { engine = it }
            loadSecond()
            block(ready)
        } catch (error: CancellationException) {
            throw error
        } catch (error: PartFailure) {
            throw error
        } catch (error: Exception) {
            throw broken(error)
        } catch (error: LinkageError) {
            throw broken(error)
        } catch (error: OutOfMemoryError) {
            throw broken(error)
        } finally {
            mutex.unlock()
            if (closed) releaseIfIdle()
        }
    }

    /** Null without the download, or when it doesn't fit. English still works then. */
    private fun world(): SherpaEngine? {
        if (worldFiles == null || worldFailed) return null
        world?.let { return it }
        return trying { SherpaEngine(files, worldFiles) }.also {
            world = it
            worldFailed = it == null
        }
    }

    /** What was said while Jarvis spoke, which only the ears for English heard so far. */
    private fun hearInAnyLanguage(samples: FloatArray): String {
        val world = world() ?: return hearAgain(samples)
        world.start()
        world.accept(samples)
        val words = world.finish()
        return if (languageOf(words) != null) words else hearAgain(samples).ifBlank { words }
    }

    private fun loadSecond() {
        if (secondFiles == null || secondStarted) return
        secondStarted = true
        background.launch {
            val made = trying { SherpaSecondHearing(secondFiles) } ?: return@launch
            synchronized(background) { if (closed) made.close() else second = made }
        }
    }

    /** Nothing, if the second hearing fails. Jarvis then keeps the words that it heard the first time. */
    private fun hearAgain(samples: FloatArray): String = trying { second?.hear(samples) }.orEmpty()

    private fun <T> trying(work: () -> T): T? = try {
        work()
    } catch (error: Exception) {
        giveUp(error)
    } catch (error: LinkageError) {
        giveUp(error)
    } catch (error: OutOfMemoryError) {
        giveUp(error)
    }

    private fun giveUp(error: Throwable): Nothing? {
        Log.w("JarvisEars", "The second hearing stopped", error)
        closeSecond()
        return null
    }

    /** Drops the models after an unexpected error, so the next turn starts from a clean load. */
    private fun broken(error: Throwable): PartFailure {
        release()
        return PartFailure(FAILED, error)
    }

    private fun releaseIfIdle() {
        if (!mutex.tryLock()) return
        try {
            release()
        } finally {
            mutex.unlock()
        }
    }

    private fun release() {
        engine?.close()
        engine = null
        world?.close()
        world = null
        if (closed) closeSecond()
    }

    private fun closeSecond() = synchronized(background) {
        second?.close()
        second = null
    }

    private companion object {
        const val FAILED = "Speech recognition stopped working. Try again, or type instead."
    }
}
