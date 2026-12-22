package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.Actions
import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.MemoryStore
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.Voice
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeoutOrNull

/** How long each stage may take before Jarvis gives up on it and still replies. */
data class Limits(
    val commandMs: Long = 10_000,
    val lookUpMs: Long = 10_000,
    val recallMs: Long = 1_500,
    val loadMs: Long = 240_000,
    /** A model that was just switched on must first read the conversation, which is slow without the GPU. */
    val firstWordMs: Long = 120_000,
    val betweenWordsMs: Long = 20_000,
    val replyMs: Long = 300_000,
    val slowMs: Long = 2_000,
    val speechGraceMs: Long = 20_000,
    val speechPerCharacterMs: Long = 150,
)

sealed interface Progress {
    /** Nothing to show after about two seconds, so the screen should say that Jarvis is working. */
    data object Slow : Progress
    data class Partial(val text: String) : Progress

    /** The voice has reached this many characters of the reply. Can come before or after [Finished], on any thread. */
    data class Spoken(val characters: Int) : Progress

    /** The one outcome. Speech may continue after it. */
    data class Finished(val outcome: Outcome) : Progress

    /** The voice failed. The text is on screen and a tone has played. */
    data object VoiceFailed : Progress
}

private class Slot<T>(val value: T)

private val aboutMemory = Regex(
    """^\W*(please\s+)?(remember|forget|don.?t (save|remember)|what do you (know|remember) about me)\b""",
    RegexOption.IGNORE_CASE,
)

/**
 * Turns each accepted request into exactly one [Outcome], whatever fails.
 *
 * Parts run in a scope of their own. A part that ignores cancellation is abandoned rather than
 * allowed to hold up the reply.
 */
class Assistant(
    private val brain: Brain,
    private val voice: Voice? = null,
    private val memory: MemoryStore? = null,
    private val actions: Actions? = null,
    private val knowledge: Knowledge? = null,
    private val today: () -> String,
    private val limits: Limits = Limits(),
    // A stuck native call holds its thread, so use a pool with threads to spare.
    dispatcher: CoroutineDispatcher = Dispatchers.IO,
) : AutoCloseable {
    private val background = CoroutineScope(SupervisorJob() + dispatcher)

    @Volatile private var current: List<Job> = emptyList()

    /** Stops thinking and speaking. A request without an outcome ends as cancelled. */
    fun stop() = current.forEach { it.cancel() }

    override fun close() = background.cancel()

    /** Lets the model read the conversation before the next request arrives. */
    suspend fun prepare(history: List<Exchange>) = brain.prepare(systemText(today(), profile()), recent(history))

    suspend fun answer(
        id: Long,
        request: String,
        history: List<Exchange>,
        speak: Boolean,
        onProgress: (Progress) -> Unit,
    ): Outcome = supervisorScope {
        val words = Channel<String>(Channel.UNLIMITED)
        val visible = StringBuilder()
        fun show(piece: String) {
            visible.append(piece)
            words.trySend(piece)
            onProgress(Progress.Partial(visible.toString()))
        }
        val slow = launch {
            delay(limits.slowMs)
            if (visible.isEmpty()) onProgress(Progress.Slow)
        }
        val speech = if (speak && voice != null) async { voice.speaks(words.receiveAsFlow()) { onProgress(Progress.Spoken(it)) } } else null
        val work = async { decide(id, request, history, ::show) }
        current = listOfNotNull(work, speech)

        val outcome = try {
            work.await()
        } catch (_: CancellationException) {
            currentCoroutineContext().ensureActive()
            Outcome.Cancelled(visible.endingWith("Stopped."))
        } catch (failure: Exception) {
            failure.toOutcome(visible)
        }
        slow.cancel()
        // The model's words are already queued. Queue whatever the outcome adds to them.
        if (outcome !is Outcome.Cancelled) words.trySend(outcome.text.removePrefix(visible.trimEnd()))
        words.close()
        onProgress(Progress.Finished(outcome))

        if (speech != null) {
            val limit = limits.speechGraceMs + limits.speechPerCharacterMs * outcome.text.length
            val spoken = try {
                withTimeoutOrNull(limit) { speech.await() } ?: false
            } catch (_: CancellationException) {
                currentCoroutineContext().ensureActive()
                true // The owner stopped it, which is not a failure.
            }
            speech.cancel()
            if (!spoken) {
                try {
                    withTimeoutOrNull(limits.recallMs) { voice?.tone() }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The text is on screen, so a silent phone still shows the reply.
                }
                onProgress(Progress.VoiceFailed)
            }
        }
        current = emptyList()
        outcome
    }

    private suspend fun Voice.speaks(words: Flow<String>, onSpoken: (Int) -> Unit): Boolean = try {
        speak(words, onSpoken)
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        false
    }

    private suspend fun decide(
        id: Long,
        request: String,
        history: List<Exchange>,
        show: (String) -> Unit,
    ): Outcome {
        memory?.let { store ->
            try {
                within(limits.commandMs) { store.command(request) }?.let { return it }
            } catch (failure: PartFailure) {
                if (aboutMemory.containsMatchIn(request)) throw failure
            } catch (failure: TimeoutException) {
                if (aboutMemory.containsMatchIn(request)) throw failure
            }
        }
        actions?.let { phone -> within(limits.commandMs) { phone.handle(request) }?.let { return it } }

        val (profile, memories, passages) = coroutineScope {
            val profile = async { profile() }
            val memories = async { recall(request) }
            val passages = async { knowledge?.let { within(limits.lookUpMs) { it.lookUp(request) } }.orEmpty() }
            Triple(profile.await(), memories.await(), passages.await())
        }
        val prompt = Prompt(id, systemText(today(), profile), recent(history), messageText(request, memories, passages))
        within(limits.loadMs) { brain.awaitReady() }
        try {
            return think(prompt, passages, show)
        } finally {
            // What the owner said is worth learning even when the reply fails.
            memory?.let { store -> background.launch { ignoringFailure { store.learn(request) } } }
        }
    }

    private suspend fun think(prompt: Prompt, passages: List<Passage>, show: (String) -> Unit): Outcome {
        val pieces = Channel<String>(Channel.UNLIMITED)
        val writing = background.launch {
            try {
                brain.reply(prompt).collect { pieces.send(it) }
                pieces.close()
            } catch (failure: Exception) {
                pieces.close(failure)
            }
        }
        val reply = StringBuilder()
        try {
            val finished = withTimeoutOrNull(limits.replyMs) {
                while (true) {
                    val patience = if (reply.isEmpty()) limits.firstWordMs else limits.betweenWordsMs
                    val piece = withTimeoutOrNull(patience) { pieces.receiveCatching() } ?: throw TimeoutException()
                    piece.exceptionOrNull()?.let { throw it.asPartFailure() }
                    val text = piece.getOrNull() ?: break
                    // Leading blank space would show as an empty reply.
                    val visible = if (reply.isEmpty()) text.trimStart() else text
                    if (visible.isEmpty()) continue
                    reply.append(visible)
                    show(visible)
                }
                true
            }
            if (finished == null) throw TimeoutException()
        } finally {
            writing.cancel()
        }
        if (reply.isBlank()) throw PartFailure("I couldn’t come up with an answer. Try asking again.")
        return Outcome.Answered(reply.toString(), passages.map { it.source })
    }

    private suspend fun profile(): String =
        memory?.let { ignoringFailure { within(limits.recallMs) { it.profile() } } }.orEmpty()

    private suspend fun recall(request: String): List<Memory> =
        memory?.let { ignoringFailure { within(limits.recallMs) { it.recall(request) } } }.orEmpty()

    private suspend fun <T> ignoringFailure(block: suspend () -> T): T? = try {
        block()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    private suspend fun <T> within(limitMs: Long, block: suspend () -> T): T {
        val part = background.async { block() }
        try {
            return (withTimeoutOrNull(limitMs) { Slot(part.await()) } ?: throw TimeoutException()).value
        } catch (cancelled: CancellationException) {
            // A part that cancels itself has failed. Only the owner or the app can cancel the request.
            currentCoroutineContext().ensureActive()
            throw cancelled.asPartFailure()
        } finally {
            part.cancel()
        }
    }
}

private fun Throwable.asPartFailure() =
    this as? PartFailure ?: PartFailure("Something went wrong, so I couldn’t finish that.", this)

private fun CharSequence.endingWith(note: String) = if (isBlank()) note else "${trimEnd()}\n\n$note"

private fun Exception.toOutcome(visible: CharSequence): Outcome = when (this) {
    is TimeoutException -> Outcome.TimedOut(
        visible.endingWith(if (visible.isBlank()) "That took too long, so I stopped. Try again." else "I ran out of time there.")
    )
    else -> Outcome.Failed(visible.endingWith(asPartFailure().message.orEmpty()))
}
