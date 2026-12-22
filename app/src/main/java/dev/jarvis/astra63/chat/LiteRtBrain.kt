package dev.jarvis.astra63.chat

import android.content.Context
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LiteRtLmJniException
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.ThinkingConfig
import dev.jarvis.astra63.benchmark.Attempt
import dev.jarvis.astra63.benchmark.BenchmarkFailure
import dev.jarvis.astra63.benchmark.BenchmarkStage
import dev.jarvis.astra63.benchmark.CONTEXT_TOKENS
import dev.jarvis.astra63.benchmark.attempts
import dev.jarvis.astra63.benchmark.runtimeCache
import dev.jarvis.astra63.benchmark.speculation
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.chat.estimateTokens
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val REPLY_TOKENS = 512

internal sealed interface BrainState {
    data object Unloaded : BrainState
    data class Loading(val model: LocalModel) : BrainState
    data class Ready(val model: LocalModel, val backend: String) : BrainState
    data class Failed(val model: LocalModel, val message: String) : BrainState
}

/**
 * With thinking off, LFM3 can answer, write a stray closing tag and then answer again.
 * This keeps the first answer and drops the repeat.
 */
internal class RepeatGuard {
    private val tail = StringBuilder()
    private var answered = false
    var finished = false
        private set

    /** Returns what may be shown now. A piece that could be the start of the tag is held back. */
    fun filter(piece: String): String {
        if (finished) return ""
        tail.append(piece)
        val at = tail.indexOf(TAG)
        val show = if (at >= 0) {
            val before = tail.substring(0, at)
            finished = answered || before.isNotBlank()
            val after = if (finished) "" else tail.substring(at + TAG.length)
            tail.clear()
            before + after
        } else {
            val held = (minOf(TAG.length - 1, tail.length) downTo 1).firstOrNull { TAG.startsWith(tail.takeLast(it)) } ?: 0
            tail.substring(0, tail.length - held).also { tail.delete(0, it.length) }
        }
        if (show.isNotBlank()) answered = true
        return show
    }

    private companion object {
        const val TAG = "</think>"
    }
}

/** Keeps one language model loaded, and swaps it for another on request. */
internal class LiteRtBrain(context: Context) : Brain {
    /** A live conversation. [lastId] is the newest exchange the model has read. */
    private class Talk(val conversation: Conversation, val system: String, var lastId: Long?)

    private val cache = context.cacheDir
    private val lock = Mutex()
    private var engine: Engine? = null
    private var talk: Talk? = null
    private var drafting = false

    private val current = MutableStateFlow<BrainState>(BrainState.Unloaded)
    val state = current.asStateFlow()

    /** Replaces the loaded model. Loading cannot be interrupted, so a cancelled load closes itself afterwards. */
    suspend fun load(model: LocalModel, file: File) = withContext(Dispatchers.IO) {
        // Shown at once, because an earlier load may still hold the lock.
        if ((current.value as? BrainState.Ready)?.model != model) current.value = BrainState.Loading(model)
        lock.withLock {
            if (engine != null && (current.value as? BrainState.Ready)?.model == model) return@withLock
            release()
            var failure: BenchmarkFailure? = null
            for (attempt in attempts(model.drafts && model.draftsInChat)) {
                currentCoroutineContext().ensureActive()
                try {
                    val started = start(model, file, attempt)
                    engine = started
                    drafting = attempt.drafting
                    currentCoroutineContext().ensureActive()
                    current.value = BrainState.Ready(model, attempt.backend)
                    return@withLock
                } catch (cancelled: CancellationException) {
                    release()
                    throw cancelled
                } catch (error: Exception) {
                    release()
                    failure = BenchmarkFailure.from(BenchmarkStage.LOAD, error, error is LiteRtLmJniException)
                } catch (_: LinkageError) {
                    break
                }
            }
            val reason = failure?.reason?.description ?: "This phone couldn’t start the on-device runtime."
            current.value = BrainState.Failed(model, "${model.name} couldn’t load. $reason")
        }
    }

    suspend fun unload() = withContext(Dispatchers.IO) {
        lock.withLock {
            release()
            current.value = BrainState.Unloaded
        }
    }

    private fun start(model: LocalModel, file: File, attempt: Attempt): Engine {
        val folder = File(runtimeCache(cache, model), attempt.backend)
        val engine = Engine(
            EngineConfig(
                modelPath = file.absolutePath,
                backend = if (attempt.backend == "GPU") Backend.GPU() else Backend.CPU(),
                cacheDir = if (folder.isDirectory || folder.mkdirs()) folder.absolutePath else ":nocache",
                maxNumTokens = CONTEXT_TOKENS,
                speculativeDecodingConfig = speculation(attempt.drafting),
            )
        )
        engine.initialize()
        return engine
    }

    private fun release() {
        endTalk()
        val old = engine
        engine = null
        try {
            old?.close()
        } catch (_: Exception) {
            // The native engine has already gone.
        }
    }

    private fun endTalk() {
        val old = talk
        talk = null
        try {
            old?.conversation?.close()
        } catch (_: Exception) {
            // Closing twice is harmless.
        }
    }

    override suspend fun awaitReady() {
        when (val now = state.first { it !is BrainState.Loading }) {
            is BrainState.Failed -> throw PartFailure(now.message)
            BrainState.Unloaded -> throw PartFailure("Choose and download a model first.")
            else -> Unit
        }
    }

    override suspend fun prepare(system: String, history: List<Exchange>) = withContext(Dispatchers.IO) {
        lock.withLock {
            val ready = engine ?: return@withLock
            if (talk?.follows(system, history) == true) return@withLock
            try {
                open(ready, system, history, readAhead = true)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                endTalk() // The reply opens its own conversation and reports any real fault.
            }
        }
    }

    private fun Talk.follows(system: String, history: List<Exchange>) =
        this.system == system && lastId == history.lastOrNull()?.id

    private fun open(engine: Engine, system: String, history: List<Exchange>, readAhead: Boolean): Talk {
        endTalk()
        val conversation = engine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(system),
                initialMessages = history.flatMap { listOf(Message.user(it.request), Message.model(it.reply)) },
                prefillPrefaceOnInit = readAhead,
                thinkingConfig = ThinkingConfig(enableThinking = false),
                speculativeDecodingConfig = speculation(drafting),
            )
        )
        return Talk(conversation, system, history.lastOrNull()?.id).also { talk = it }
    }

    override fun reply(prompt: Prompt): Flow<String> = flow {
        lock.withLock {
            val ready = engine ?: throw PartFailure("The model isn’t loaded. Choose one and try again.")
            try {
                val needed = estimateTokens(prompt.message) + REPLY_TOKENS
                val usable = talk?.takeIf {
                    it.follows(prompt.system, prompt.history) && it.conversation.getTokenCount() + needed <= CONTEXT_TOKENS
                }
                val open = usable ?: open(ready, prompt.system, prompt.history, readAhead = false)
                val guard = RepeatGuard()
                open.conversation.sendMessageStream(prompt.message, maxOutputToken = REPLY_TOKENS)
                    .takeWhile { part ->
                        val text = guard.filter(part.toString())
                        if (text.isNotEmpty()) emit(text)
                        !guard.finished
                    }.collect()
                if (guard.finished) {
                    // The rest is a repeat, so stop writing it. The conversation can't continue after that.
                    open.conversation.cancelProcess()
                    endTalk()
                } else {
                    open.lastId = prompt.id
                }
            } catch (failure: Throwable) {
                // Half a reply leaves the model out of step with the history, so start afresh next time.
                try {
                    talk?.conversation?.cancelProcess()
                } catch (_: Exception) {
                    // Nothing was running.
                }
                endTalk()
                if (failure is CancellationException || failure is PartFailure || failure !is Exception) throw failure
                val reason = BenchmarkFailure.from(BenchmarkStage.GENERATION, failure, failure is LiteRtLmJniException)
                throw PartFailure("The model stopped. ${reason.reason.description}")
            }
        }
    }.flowOn(Dispatchers.IO)
}
