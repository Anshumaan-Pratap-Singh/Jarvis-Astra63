package dev.jarvis.astra63.chat

import android.util.Log
import androidx.compose.material3.Text
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Content
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LiteRtLmJniException
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import dev.jarvis.astra63.Chip
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.benchmark.Attempt
import dev.jarvis.astra63.benchmark.BenchmarkFailure
import dev.jarvis.astra63.benchmark.BenchmarkStage
import dev.jarvis.astra63.benchmark.CONTEXT_TOKENS
import dev.jarvis.astra63.benchmark.attempts
import dev.jarvis.astra63.benchmark.runtimeCache
import dev.jarvis.astra63.benchmark.speculation
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.NonsenseGuard
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.chat.RepeatGuard
import dev.jarvis.astra63.core.chat.estimateTokens
import dev.jarvis.astra63.core.visual.PICTURE_TEMPERATURE
import dev.jarvis.astra63.core.visual.PICTURE_TOKENS
import dev.jarvis.astra63.core.visual.PICTURE_TOP_K
import dev.jarvis.astra63.core.visual.PICTURE_TOP_P
import dev.jarvis.astra63.core.visual.PictureEnd
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val REPLY_TOKENS = 640

/** The runtime stops within a word or two, unless it is still reading a long prompt. */
private const val STOP_SECONDS = 20L

/** Enough to tell words from nonsense. */
private const val PROOF_TOKENS = 12

/** A few short lines about the owner. */
private const val ASIDE_TOKENS = 240

/** Room for one word and what a model may write before it. */
private const val BRIEF_TOKENS = 2

/** What a photo takes of the model's context. */
private const val PHOTO_TOKENS = 300

/** The photo comes first, so that the model has seen it when it reads the question. */
private fun Prompt.contents() = Contents.of(listOfNotNull(photo?.let { Content.ImageBytes(it) }, Content.Text(message)))

private val LocalModel.onlyNonsense get() = "$name writes nonsense on this graphics chip, and it can’t work on the processor. Please use another model."

internal sealed interface BrainState {
    data object Unloaded : BrainState
    data class Loading(val model: LocalModel) : BrainState
    data class Ready(val model: LocalModel, val backend: String) : BrainState
    data class Failed(val model: LocalModel, val message: String) : BrainState
}

/** How soon a reply begins, and how fast it goes on. A model writes about one piece of a word at a time. */
private class Clock {
    private val began = System.nanoTime()
    private var first = 0L
    private var last = 0L
    private var pieces = 0

    fun tick() {
        last = System.nanoTime()
        if (pieces++ == 0) first = last
    }

    fun describe() = if (pieces < 8) null else String.format(Locale.UK, "first word after %.1f s, then %.0f pieces of words a second", (first - began) / 1e9, (pieces - 1) * 1e9 / (last - first).coerceAtLeast(1))
}

/**
 * Keeps one language model loaded, and swaps it for another on request.
 *
 * @param cache Where the runtime may keep compiled files.
 * @param context How many tokens a model may have before it at once.
 * @param longest How many tokens a reply in words may have.
 * @param nonsense Told when a model writes nonsense on the graphics chip, which then goes on on the processor. Null to never look.
 */
internal class LiteRtBrain(
    private val cache: File, private val context: (LocalModel) -> Int = { CONTEXT_TOKENS }, private val longest: Int = REPLY_TOKENS,
    private val nonsense: ((LocalModel) -> Unit)? = null,
) : Brain {
    /** A live conversation. [lastId] is the newest exchange the model has read. */
    private class Talk(val conversation: Conversation, val system: String, var lastId: Long?) {
        /** Opens once the runtime has written its last word. Null until it has been asked for one. */
        @Volatile var finished: CountDownLatch? = null

        /** What the model writes. Whoever stops listening must still call [endTalk]. */
        fun write(contents: Contents, most: Int): Flow<String> {
            val parts = Channel<String>(Channel.UNLIMITED)
            val latch = CountDownLatch(1).also { finished = it }
            fun end(error: Throwable?) {
                latch.countDown()
                parts.close(error)
            }
            try {
                conversation.sendMessageStream(contents, object : MessageCallback {
                    override fun onMessage(message: Message) {
                        parts.trySend(message.toString())
                    }
                    override fun onDone() = end(null)
                    override fun onError(throwable: Throwable) = end(throwable)
                }, maxOutputToken = most)
            } catch (error: Throwable) {
                end(error)
                throw error
            }
            return parts.consumeAsFlow()
        }
    }

    private val lock = Mutex()
    private var engine: Engine? = null
    private var talk: Talk? = null
    private var drafting = false

    /** The owner wanted the processor when the model was loaded. The chip may still have refused it otherwise. */
    @Volatile private var onProcessor = false
    fun fits(place: WorksOn) = onProcessor == (place == WorksOn.Processor)

    /** How fast the last reply came, for the speed report in settings. */
    @Volatile var lastReply: String? = null
        private set

    /** Starts the engine again so that it can look at photos, which takes more memory. Null unless it can't look yet. */
    private var openEyes: (() -> Engine)? = null

    /** Starts the model again on the processor. */
    private var retreat: (() -> Unit)? = null

    private val current = MutableStateFlow<BrainState>(BrainState.Unloaded)
    val state = current.asStateFlow()

    /** Replaces the loaded model. Loading cannot be interrupted, so a cancelled load closes itself afterwards. */
    suspend fun load(model: LocalModel, file: File, place: WorksOn) = withContext(Dispatchers.IO) {
        // Shown at once, because an earlier load may still hold the lock.
        if ((current.value as? BrainState.Ready)?.model != model || !fits(place)) current.value = BrainState.Loading(model)
        lock.withLock {
            if (engine != null && fits(place) && (current.value as? BrainState.Ready)?.model == model) return@withLock
            release()
            onProcessor = place == WorksOn.Processor
            var failure: BenchmarkFailure? = null
            var wrong = false
            val attempts = attempts(model.drafts && model.draftsInChat, chip = !onProcessor || model.chipOnly).filter { it.backend == "GPU" || !model.chipOnly }
            Chip.busy { for (attempt in attempts) {
                currentCoroutineContext().ensureActive()
                try {
                    take(model, file, attempt)
                    currentCoroutineContext().ensureActive()
                    if (nonsense != null && attempt.backend == "GPU" && !makesSense()) {
                        Log.w("Brain", "${model.name} writes nonsense on the graphics chip")
                        nonsense.invoke(model)
                        release()
                        wrong = true
                        continue
                    }
                    currentCoroutineContext().ensureActive()
                    current.value = BrainState.Ready(model, attempt.backend)
                    return@withLock
                } catch (cancelled: CancellationException) {
                    release()
                    throw cancelled
                } catch (error: Exception) {
                    release()
                    failure = BenchmarkFailure.from(BenchmarkStage.LOAD, error, error is LiteRtLmJniException)
                } catch (missing: LinkageError) {
                    Log.w("Brain", "The runtime is missing something", missing)
                    break
                }
            } }
            if (wrong && model.chipOnly) {
                current.value = BrainState.Failed(model, model.onlyNonsense)
                return@withLock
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

    private fun take(model: LocalModel, file: File, attempt: Attempt) {
        engine = start(model, file, attempt)
        drafting = attempt.drafting
        openEyes = if (model.sees) ({ start(model, file, attempt, eyes = true) }) else null
        retreat = if (nonsense == null || attempt.backend != "GPU") null else ({
            Log.w("Brain", "${model.name} writes nonsense on the graphics chip")
            nonsense.invoke(model)
            release()
            if (model.chipOnly) {
                current.value = BrainState.Failed(model, model.onlyNonsense)
                throw PartFailure(model.onlyNonsense)
            }
            current.value = BrainState.Loading(model)
            try {
                val processor = Attempt("CPU", drafting = false)
                take(model, file, processor)
                current.value = BrainState.Ready(model, processor.backend)
            } catch (failure: Exception) {
                release()
                current.value = BrainState.Failed(model, "${model.name} couldn’t load again. Tap Try again.")
                throw failure
            }
        })
    }

    /** Asks the engine something easy. */
    private suspend fun makesSense(): Boolean {
        val guard = NonsenseGuard()
        val said = StringBuilder()
        try {
            open(engine ?: return false, "Answer in one short sentence.", emptyList(), readAhead = false, aside = true)
                .write(Contents.of("What is the capital of France?"), PROOF_TOKENS)
                .takeWhile { said.append(guard.filter(it)); !guard.found }.collect()
        } finally {
            endTalk()
        }
        return !guard.found && said.any(Char::isLetter)
    }

    private fun start(model: LocalModel, file: File, attempt: Attempt, eyes: Boolean = false): Engine {
        val folder = File(runtimeCache(cache, model), attempt.backend)
        val engine = Engine(
            EngineConfig(
                modelPath = file.absolutePath,
                backend = if (attempt.backend == "GPU") Backend.GPU() else Backend.CPU(threadCount = Processor.threads),
                visionBackend = if (!eyes) null else if (attempt.backend == "GPU") Backend.GPU() else Backend.CPU(),
                cacheDir = if (folder.isDirectory || folder.mkdirs()) folder.absolutePath else ":nocache",
                maxNumTokens = context(model),
                speculativeDecodingConfig = speculation(attempt.drafting),
            )
        )
        try {
            engine.initialize()
        } catch (failure: Exception) {
            if (eyes) closeQuietly(engine)
            throw failure
        }
        return engine
    }

    private fun release() {
        endTalk()
        val old = engine
        engine = null
        openEyes = null
        retreat = null
        sees = false
        closeQuietly(old)
    }

    private fun closeQuietly(old: Engine?) {
        try {
            old?.close()
        } catch (_: Exception) {
            // The native engine has already gone.
        }
    }

    private var sees = false

    /** Makes sure that the model can look at a photo. It loads again the first time, because most chats have no photos. */
    private fun look() {
        if (sees) return
        val model = (current.value as? BrainState.Ready)?.model
        val start = openEyes ?: throw PartFailure("${model?.name ?: "This model"} can’t look at photos. Tap its name below and choose ${JarvisModels.filter { it.sees }.joinToString(" or ") { it.name }}.")
        endTalk()
        // Two engines don't fit in memory at once.
        closeQuietly(engine)
        engine = null
        try {
            engine = start()
            sees = true
        } catch (failure: Exception) {
            val name = model?.name ?: "The model"
            if (model != null) current.value = BrainState.Failed(model, "$name couldn’t load again. Tap Try again.")
            throw PartFailure("$name couldn’t look at the photo. This phone may not have enough free memory.", failure)
        }
    }

    private fun endTalk() {
        val old = talk ?: return
        talk = null
        val finished = old.finished
        try {
            // The runtime writes on a thread of its own. Closing the conversation under it would bring the whole app down.
            if (finished != null && finished.count > 0) {
                old.conversation.cancelProcess()
                if (!finished.await(STOP_SECONDS, TimeUnit.SECONDS)) return
            }
            old.conversation.close()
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
                working { open(ready, system, history, readAhead = true) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                endTalk() // The reply opens its own conversation and reports any real fault.
            }
        }
    }

    private fun Talk.follows(system: String, history: List<Exchange>) =
        this.system == system && lastId == history.lastOrNull()?.id

    private fun open(engine: Engine, system: String, history: List<Exchange>, readAhead: Boolean, drawing: Boolean = false, aside: Boolean = false): Talk {
        endTalk()
        val conversation = engine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(system),
                initialMessages = history.flatMap { listOf(Message.user(it.request), Message.model(it.reply)) },
                // Replies in words use the model's own settings.
                samplerConfig = if (aside) SamplerConfig(1, 1.0, 0.0) else if (drawing) SamplerConfig(PICTURE_TOP_K, PICTURE_TOP_P, PICTURE_TEMPERATURE) else null,
                prefillPrefaceOnInit = readAhead,
                thinkingConfig = ThinkingConfig(enableThinking = false),
                speculativeDecodingConfig = speculation(drafting),
            )
        )
        return Talk(conversation, system, history.lastOrNull()?.id).also { talk = it }
    }

    /** While a model works on the graphics chip nothing else should. One that the processor runs doesn't mind. */
    private inline fun <T> working(work: () -> T): T = if ((current.value as? BrainState.Ready)?.backend == "GPU") Chip.busy(work) else work()

    override fun reply(prompt: Prompt): Flow<String> = flow {
        lock.withLock {
            if (answer(prompt)) return@withLock
            try {
                retreat?.invoke()
            } catch (failure: PartFailure) {
                throw failure
            } catch (failure: Exception) {
                throw PartFailure("The model wrote nonsense on the graphics chip, and couldn’t start on the processor.", failure)
            }
            answer(prompt)
        }
    }.flowOn(Dispatchers.IO)

    /** False when nothing but nonsense came, so that it is worth asking again elsewhere. */
    private suspend fun FlowCollector<String>.answer(prompt: Prompt): Boolean {
        working {
            if (prompt.photo != null && engine != null) look()
            val ready = engine ?: throw PartFailure("The model isn’t loaded. Choose one and try again.")
            val room = (current.value as? BrainState.Ready)?.model?.let(context) ?: CONTEXT_TOKENS
            try {
                val most = if (prompt.brief) BRIEF_TOKENS else if (prompt.aside) ASIDE_TOKENS else if (prompt.drawing) PICTURE_TOKENS else longest
                val needed = estimateTokens(prompt.message) + most + if (prompt.photo != null) PHOTO_TOKENS else 0
                val usable = talk?.takeIf {
                    !prompt.drawing && (!prompt.aside || prompt.brief) && it.follows(prompt.system, prompt.history) && it.conversation.getTokenCount() + needed <= room
                }
                val open = usable ?: open(ready, prompt.system, prompt.history, readAhead = false, prompt.drawing, prompt.aside)
                val guard = RepeatGuard()
                val picture = if (prompt.drawing) PictureEnd() else null
                // One word says too little about whether it makes sense.
                val sense = if (retreat != null && !prompt.brief) NonsenseGuard() else null
                var shown = false
                val clock = Clock()
                open.write(prompt.contents(), most)
                    .takeWhile { part ->
                        clock.tick()
                        // One word can't repeat itself, and cutting it short would end the conversation that the next question goes on with.
                        val text = if (prompt.brief) part else guard.filter(sense?.filter(part) ?: part).let { picture?.filter(it) ?: it }
                        if (text.isNotEmpty()) emit(text)
                        shown = shown || text.isNotBlank()
                        !guard.finished && picture?.finished != true && sense?.found != true
                    }.collect()
                if (sense != null) {
                    if (!sense.found) sense.rest().let { guard.filter(it) }.let { picture?.filter(it) ?: it }.let { if (it.isNotEmpty()) { emit(it); shown = true } }
                    if (sense.found || !shown) {
                        endTalk()
                        if (!shown) return false
                        retreat?.invoke()
                        throw PartFailure("The rest came out as nonsense, so I’ve moved to the processor. Please ask me again.")
                    }
                }
                clock.describe()?.let { lastReply = "$it on the ${if ((current.value as? BrainState.Ready)?.backend == "GPU") "graphics chip" else "processor"}." }
                if (guard.finished || picture != null || prompt.aside && !prompt.brief) {
                    // The rest is a repeat, so stop writing it. The conversation can't continue after that, and
                    // nothing can follow a picture, because it was asked for with examples instead of the chat.
                    endTalk()
                } else {
                    open.lastId = prompt.id
                }
            } catch (failure: Throwable) {
                // Half a reply leaves the model out of step with the history, so start afresh next time.
                endTalk()
                if (failure is CancellationException || failure is PartFailure || failure !is Exception) throw failure
                val reason = BenchmarkFailure.from(BenchmarkStage.GENERATION, failure, failure is LiteRtLmJniException)
                throw PartFailure("The model stopped. ${reason.reason.description}")
            }
        }
        return true
    }
}
