package dev.jarvis.astra63.core.speaking

import dev.jarvis.astra63.core.PartFailure
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** What [Speech] needs from an engine that plays sentences in the order it is given them. */
interface SpeechEngine {
    /** Adds [text] to the engine's own queue, so that there is no gap between sentences. False when refused. */
    fun play(id: String, text: String): Boolean

    /** Stops the sound at once and forgets the queue. */
    fun stop()
}

/**
 * One spoken reply. The engine reports back from any thread through [finished] and [failed].
 *
 * @param patienceMs How long a sentence may take beyond its reading time before the engine counts as stalled.
 */
class Speech(private val engine: SpeechEngine, private val patienceMs: Long = 10_000) {
    private class Sentence(val text: String) {
        val finished = CompletableDeferred<Unit>()
    }

    private val playing = ConcurrentHashMap<String, Sentence>()
    private val failure = CompletableDeferred<PartFailure>()

    /**
     * Returns when the last sentence has been heard. Stops the engine if it is cancelled or anything fails.
     * Throws [PartFailure] when a sentence fails or stalls, or when there was nothing to say.
     */
    suspend fun speak(sentences: Flow<String>) {
        val queued = Channel<Sentence>(Channel.UNLIMITED)
        var completed = false
        try {
            coroutineScope {
                val watch = launch { throw failure.await() }
                launch {
                    sentences.collect { original ->
                        val sentence = Sentence(speakable(original).ifEmpty { return@collect })
                        val id = "jarvis-${nextId.incrementAndGet()}"
                        playing[id] = sentence
                        if (!engine.play(id, sentence.text)) throw PartFailure(VOICE_STOPPED)
                        queued.send(sentence)
                    }
                    queued.close()
                }
                var heard = false
                for (sentence in queued) {
                    withTimeoutOrNull(patienceMs + SLOWEST_LETTER_MS * sentence.text.length) { sentence.finished.await() }
                        ?: throw PartFailure(VOICE_STOPPED)
                    heard = true
                }
                if (!heard) throw PartFailure("There was nothing to say aloud.")
                watch.cancel()
            }
            completed = true
        } finally {
            if (!completed) engine.stop()
        }
    }

    /** The sentence [id] has been heard in full. */
    fun finished(id: String) {
        playing.remove(id)?.finished?.complete(Unit)
    }

    /** The engine could not say the sentence [id]. Ignored when it belongs to an earlier reply. */
    fun failed(id: String) {
        if (playing.containsKey(id)) interrupt(VOICE_STOPPED)
    }

    /** Ends the whole reply with [message]. */
    fun interrupt(message: String) {
        failure.complete(PartFailure(message))
    }

    private companion object {
        val nextId = AtomicLong()
        const val VOICE_STOPPED = "Jarvis’s voice stopped working. The reply is on your screen."

        /** Twice as long as slow speech takes. */
        const val SLOWEST_LETTER_MS = 200L
    }
}
