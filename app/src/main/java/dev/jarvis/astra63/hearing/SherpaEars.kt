package dev.jarvis.astra63.hearing

import android.content.Context
import dev.jarvis.astra63.core.Ears
import dev.jarvis.astra63.core.HearingEvent
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.hearing.HearingFiles
import dev.jarvis.astra63.core.hearing.TurnListener
import dev.jarvis.astra63.core.hearing.WINDOW_SAMPLES
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/**
 * Speech input through sherpa-onnx. The models load once, on [load] or the first [listen], and stay in
 * memory until [close]. Events arrive in order on a background thread.
 */
class SherpaEars(context: Context, private val files: HearingFiles) : Ears, AutoCloseable {
    private val context = context.applicationContext
    private val mutex = Mutex()
    private var engine: SherpaEngine? = null

    @Volatile
    private var closed = false

    /** Loads the models without opening the microphone, so the first turn starts at once. */
    suspend fun load() = withEngine { }

    override suspend fun listen(silenceMs: Int, onEvent: (HearingEvent) -> Unit) = withEngine { engine ->
        Microphone.open(context).use { microphone ->
            val listener = TurnListener(engine, engine, silenceMs, onEvent)
            val samples = ShortArray(WINDOW_SAMPLES)
            while (true) {
                microphone.read(samples)
                listener.accept(FloatArray(WINDOW_SAMPLES) { samples[it] / 32_768f })
            }
        }
    }

    /** Safe from any thread. Frees the models at once, or as soon as the current [listen] has ended. */
    override fun close() {
        closed = true
        releaseIfIdle()
    }

    private suspend fun withEngine(block: suspend (SherpaEngine) -> Unit) = withContext(Dispatchers.IO) {
        mutex.lock()
        try {
            if (closed) throw PartFailure(FAILED)
            block(engine ?: SherpaEngine(files).also { engine = it })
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
    }

    private companion object {
        const val FAILED = "Speech recognition stopped working. Try again, or type instead."
    }
}
