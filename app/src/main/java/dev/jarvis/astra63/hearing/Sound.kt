package dev.jarvis.astra63.hearing

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.hearing.WINDOW_SAMPLES
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the ears get their sound from. */
internal interface Sound {
    /** Fills [samples], and throws a [PartFailure] when nothing more comes. */
    suspend fun read(samples: ShortArray)

    /** Returns once the microphone is free again. May be called twice. */
    suspend fun end()
}

/**
 * What was said from the beginning of a call on. The owner goes on talking while the ears still load, so all of it waits for
 * them here. Takes over [microphone].
 */
internal class CalledSound(private val microphone: Sound, begun: List<ShortArray>) : Sound {
    private val waiting = Channel<ShortArray>(Channel.UNLIMITED).apply { begun.forEach(::trySend) }

    private val pump = CoroutineScope(Dispatchers.IO).launch {
        try {
            while (true) waiting.send(ShortArray(WINDOW_SAMPLES).also { microphone.read(it) })
        } catch (failure: PartFailure) {
            waiting.close(failure)
        } finally {
            withContext(NonCancellable) { microphone.end() }
        }
    }

    override suspend fun read(samples: ShortArray) {
        require(samples.size == WINDOW_SAMPLES)
        waiting.receive().copyInto(samples)
    }

    override suspend fun end() = pump.cancelAndJoin()
}
