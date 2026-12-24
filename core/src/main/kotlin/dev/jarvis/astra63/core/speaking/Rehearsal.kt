package dev.jarvis.astra63.core.speaking

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch

/**
 * Has [engine] make the first words of a reply that may never be wanted. A [Narrator] that gets the reply after all asks
 * this instead of the engine, and has them at once.
 *
 * @param scope Where the sound is made. It is finished there even when nobody waits for it any more, because a [Narrator] may already do.
 */
class Rehearsal(private val engine: SpeechEngine, private val scope: CoroutineScope) : SpeechEngine {
    private val made = ConcurrentHashMap<String, Deferred<List<Utterance>>>()
    private val tried = HashSet<String>()

    /** Follows [text] while it is written, and returns when enough of it can be said. */
    suspend fun learn(text: Flow<String>) = coroutineScope {
        val all = StringBuffer()
        val ended = AtomicBoolean()
        val news = Channel<Unit>(Channel.CONFLATED)
        val reading = launch {
            text.collect {
                all.append(it)
                news.trySend(Unit)
            }
            ended.set(true)
            news.trySend(Unit)
        }
        while (true) {
            val whole = ended.get()
            // With every word another piece may come first, because a short sentence is said with the next one.
            val next = pieces(all.toString(), whole).firstOrNull { it !in tried }
            if (whole && next == null || tried.size >= ENOUGH) break
            if (next != null) scope.async { engine.make(next).toList() }.also { made[next] = it; tried += next }.join()
            else news.receive()
        }
        reading.cancel()
    }

    private fun pieces(text: String, ended: Boolean): List<String> {
        val cutter = PieceCutter(joins = true).also { it.add(text) }
        return generateSequence { cutter.next(hurry = false) ?: if (ended) cutter.finish() else null }.take(FIRST).map { it.asSaid() }.toList()
    }

    override fun make(text: String): Flow<Utterance> = flow {
        val ready = made.remove(text)
        if (ready == null) emitAll(engine.make(text)) else ready.await().forEach { emit(it) }
    }

    private companion object {
        /** After these the voice is ahead of the reply anyway. */
        const val FIRST = 2
        const val ENOUGH = 3
    }
}

/** A comma tells the voice that the sentence goes on, so it doesn't drop its pitch. */
internal fun Piece.asSaid() = if (text.last().isLetterOrDigit()) "$text," else text
