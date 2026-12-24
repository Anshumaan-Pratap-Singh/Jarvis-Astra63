package dev.jarvis.astra63.core.speaking

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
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
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Has [engine] make the first words of a reply that may never be wanted. A [Narrator] that gets the reply after all asks
 * this instead of the engine, and has them at once.
 *
 * @param scope Where the sound is made. It is finished there even when nobody waits for it any more, because a [Narrator] may already do.
 */
class Rehearsal(private val engine: SpeechEngine, private val scope: CoroutineScope) : SpeechEngine {
    override val pace get() = engine.pace

    private val made = ConcurrentHashMap<String, Deferred<List<Utterance>>>()
    private val pieces = CopyOnWriteArrayList<Piece>()
    override val ready: List<Piece> get() = pieces
    override val begins get() = pieces.firstOrNull()?.let { made[it.asSaid()]?.isCompleted } == true

    /** Follows [text] while it is written, and returns when enough of it can be said. */
    suspend fun learn(text: Flow<String>) = coroutineScope {
        val news = Channel<String>(Channel.UNLIMITED)
        val reading = launch {
            text.collect { news.send(it) }
            news.close()
        }
        val cutter = PieceCutter(joins = true)
        var began = 0L
        var ended = false
        while (pieces.size < ENOUGH) {
            while (true) cutter.add(news.tryReceive().getOrNull() ?: break)
            val first = pieces.isEmpty()
            val cut = cutter.best(if (first) OPENING_LETTERS else Int.MAX_VALUE)
            if (began == 0L && cut != null) began = System.nanoTime()
            val age = (System.nanoTime() - began) / 1_000_000
            val piece = when {
                cut != null && (cut.rests || first && age >= cut.patienceMs) -> cutter.take(cut)
                ended -> cutter.finish() ?: break
                else -> null
            }
            if (piece == null) {
                val more = if (first && cut != null) withTimeoutOrNull(cut.patienceMs - age) { news.receiveCatching() } else news.receiveCatching()
                more?.getOrNull()?.let(cutter::add)
                ended = more?.isClosed == true
            } else if (piece.text.isNotEmpty()) {
                scope.async { engine.make(piece.asSaid()).toList() }.also { made[piece.asSaid()] = it; pieces += piece }.join()
            }
        }
        reading.cancel()
    }

    override fun make(text: String): Flow<Utterance> = flow {
        val ready = made.remove(text)
        if (ready == null) emitAll(engine.make(text)) else ready.await().forEach { emit(it) }
    }

    private companion object {
        /** After these the voice is ahead of the reply anyway. */
        const val ENOUGH = 2
    }
}

/** A comma tells the voice that the sentence goes on, so it doesn't drop its pitch. */
internal fun Piece.asSaid() = if (text.last().isLetterOrDigit()) "$text," else text
