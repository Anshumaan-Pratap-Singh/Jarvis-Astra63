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
import dev.jarvis.astra63.core.Sparing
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

/** What the owner says, with what was found about it, is rarely longer. */
private const val MESSAGE_TOKENS = 500

/** A few short lines about the owner. */
private const val ASIDE_TOKENS = 240

/** "Yes" and "No" are one piece each. A second one only took time: without it, three models gave the same 36 verdicts. */
private const val BRIEF_TOKENS = 1

/** What a photo takes of the model's context. */
private const val PHOTO_TOKENS = 300

/** Says whether a chip brings back a conversation after another one. Another runtime has to show it again, so its version is in the name. */
private const val KEEPS = "keeps-the-chat-0.21.0-2"

/** After [CAT] when copies of a conversation leave it as it was. */
private const val APART = ", and copies are apart"
private const val CAT = "Biscuit"
private const val DOG = "Rex"

/** For how many kinds of work beside the chat the model keeps what it read. Each takes as much memory as the chat. */
private const val MOST_LEARNT = 3

/** The photo comes first, so that the model has seen it when it reads the question. */
private fun Prompt.contents() = Contents.of(listOfNotNull(photo?.let { Content.ImageBytes(it) }, Content.Text(message)))

private val LocalModel.onlyNonsense get() = "$name writes nonsense on this graphics chip, and it can’t work on the processor. Please use another model."

internal sealed interface BrainState {
    data object Unloaded : BrainState
    data class Loading(val model: LocalModel) : BrainState
    data class Ready(val model: LocalModel, val backend: String) : BrainState
    data class Failed(val model: LocalModel, val message: String) : BrainState
}

/** Always the likeliest words. */
private val SURE = SamplerConfig(1, 1.0, 0.0)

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

    val written get() = pieces
    val rate get() = (pieces - 1) * 1e9 / (last - first).coerceAtLeast(1)

    /** @param read How many pieces of words the model had to read first. */
    fun describe(read: Int) = if (pieces < 8) null
    else String.format(Locale.UK, "first word after %.1f s, for which it read %d pieces of words, then %.1f of them a second", (first - began) / 1e9, read.coerceAtLeast(0), rate)
}

/**
 * Keeps one language model loaded, and swaps it for another on request.
 *
 * @param cache Where the runtime may keep compiled files.
 * @param context How many tokens a model may have before it at once.
 * @param longest How many tokens a reply in words may have.
 * @param sparing Finds out how much the character slows it down. Null where nobody draws beside it.
 * @param nonsense Told when a model writes nonsense on the graphics chip, which then goes on on the processor. Null to never look.
 */
internal class LiteRtBrain(
    private val cache: File, private val context: (LocalModel) -> Int = { CONTEXT_TOKENS }, private val longest: Int = REPLY_TOKENS,
    val sparing: Sparing? = null, private val nonsense: ((LocalModel) -> Unit)? = null,
) : Brain {
    /** A live conversation. [lastId] is the newest exchange the model has read. */
    private class Talk(val conversation: Conversation, val system: String, var lastId: Long?) {
        private val openedAt = lastId

        /** Nothing was said since it was opened, so opening it again would leave no more room. */
        val fresh get() = lastId == openedAt

        /** Opens once the runtime has written its last word. Null until it has been asked for one. */
        @Volatile var finished: CountDownLatch? = null

        /** What the model writes. Whoever stops listening must still call [end]. */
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

    /** The chat, which stays open so that the model needn't read all of it again for the next reply. */
    private var talk: Talk? = null

    /** What the model does beside the chat, such as drawing or reading a memory. */
    private var aside: Talk? = null

    /** A copy of the chat, in which the model writes a reply that perhaps nobody will want. */
    private var trial: Talk? = null

    /**
     * The orders and examples for work that comes again and again, such as judging a memory. They are many times longer than
     * the question itself, so each question goes to a copy of the conversation in which the model has read them. The latest is last.
     */
    private class Learnt(val system: String, val examples: List<Exchange>, val drawing: Boolean, val conversation: Conversation)
    private val learnt = ArrayList<Learnt>()

    /** Whether the chat may stay open beside something else, and the file that says so for the next time. */
    private var keeps = false

    /** Whether the chat is as it was after something was said in a copy of it. LFM3 remembers a little of it in the chat too. */
    private var apart = false
    private var proof: File? = null
    private var drafting = false

    /** The owner wanted the processor when the model was loaded. The chip may still have refused it otherwise. */
    @Volatile private var onProcessor = false
    fun fits(place: WorksOn) = onProcessor == (place == WorksOn.Processor)

    /** How fast the last reply came, for the speed report in settings. */
    @Volatile var lastReply: String? = null
        private set

    /** How long the model took to load, for the speed report in settings. */
    @Volatile var lastLoad: String? = null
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
            val began = System.nanoTime()
            onProcessor = place == WorksOn.Processor
            var failure: BenchmarkFailure? = null
            var wrong = false
            val attempts = attempts(model.drafts && model.draftsInChat, chip = !onProcessor || model.chipOnly).filter { it.backend == "GPU" || !model.chipOnly }
            Chip.busy { for (attempt in attempts) {
                currentCoroutineContext().ensureActive()
                try {
                    // The runtime prepares the model the first time, and only opens what it prepared from then on.
                    val first = File(runtimeCache(cache, model), attempt.backend).list().isNullOrEmpty()
                    take(model, file, attempt)
                    lastLoad = String.format(Locale.UK, "%s was ready after %.1f s%s", model.name, (System.nanoTime() - began) / 1e9, if (first) ", for the first time." else ".")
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
        proof = File(runtimeCache(cache, model), "${attempt.backend}/$KEEPS")
        val proven = proof?.takeIf { it.isFile }?.readText().orEmpty()
        keeps = proven.startsWith(CAT)
        apart = proven == CAT + APART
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
            openAside(engine ?: return false, "Answer in one short sentence.")
                .write(Contents.of("What is the capital of France?"), PROOF_TOKENS)
                .takeWhile { said.append(guard.filter(it)); !guard.found }.collect()
        } finally {
            endAside()
        }
        return !guard.found && said.any(Char::isLetter)
    }

    /**
     * Finds out once for each model whether the runtime brings back a conversation as it was after another one. From then on
     * the chat stays open while the model does something else, and isn't read again for the next reply. The runtime promises
     * that, but a chip that mixed two conversations up would only show it in wrong answers. So this is for a quiet moment.
     *
     * True when the model has to read the chat again.
     */
    suspend fun learnToKeep(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            val ready = engine
            val file = proof
            if (ready == null || file == null || file.exists()) return@withLock false
            endTalk()
            try {
                working {
                    val cat = open(ready, "Answer in a few words.", emptyList(), readAhead = false, sure = true)
                    cat.said("My cat is called $CAT, and she is seven years old.")
                    keeps = true
                    // Longer than the first, so that nothing of that is left unless it was kept.
                    val examples = listOf(Exchange(-1, "I have a dog. He is called $DOG, he is three years old, and he ran along the river all morning.", "What a lovely dog $DOG is!"))
                    fun dog() = openAside(ready, "You are talking with somebody who has a dog. Answer in a few words.", examples)
                    val once = dog().said("What is my dog called?")
                    val twice = dog().said("Please say the name of my dog.")
                    endAside()
                    keeps = CAT in cat.said("What is my cat called?") && DOG in once && DOG in twice && DOG in dog().said("What is my dog called?")
                    apart = keeps && copiesAreApart(ready)
                }
                Log.i("Brain", if (keeps) "The chat can stay open" + if (apart) APART else "" else "The chat can’t stay open")
                file.writeText(if (keeps) CAT + if (apart) APART else "" else "no")
            } catch (stopped: CancellationException) {
                keeps = false
                throw stopped
            } catch (failure: Exception) {
                Log.w("Brain", "The chat can’t stay open", failure)
                keeps = false
                file.writeText("no")
            } finally {
                forgetLearnt()
                endTalk()
            }
            true
        }
    }

    /** With always the likeliest words, only something left over from the copy can change an answer. */
    private suspend fun copiesAreApart(engine: Engine): Boolean {
        fun chat() = open(engine, "Answer in one short sentence.", listOf(Exchange(-1, "My cat is called $CAT.", "What a lovely name!")), readAhead = true, sure = true)
        val question = "Why is the sky blue at noon, but red in the evening?"
        val alone = chat().said(question)
        val chat = chat()
        trial = Talk(chat.conversation.clone(), chat.system, null)
        trial?.said("Tell me about the river where $DOG ran.")
        endTrial()
        return chat.said(question) == alone
    }

    private suspend fun Talk.said(words: String) = buildString { write(Contents.of(words), PROOF_TOKENS).collect { append(it) } }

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
        forgetLearnt()
        endTalk()
        val old = engine
        engine = null
        openEyes = null
        retreat = null
        sees = false
        keeps = false
        apart = false
        proof = null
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
        forgetLearnt()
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
        val old = talk
        talk = null
        end(old)
    }

    private fun endAside() {
        val old = aside
        aside = null
        end(old)
    }

    private fun endTrial() {
        val old = trial
        trial = null
        end(old)
    }

    /** Nobody wants the tentative reply, so the chat goes on as if it had never begun. */
    private fun drop(engine: Engine, prompt: Prompt) {
        endTrial()
        if (apart) return
        // Something of the reply is left in the chat. Mostly the owner is still speaking, so there is time to read it again.
        try {
            open(engine, prompt.system, prompt.history, readAhead = true)
        } catch (_: Exception) {
            endTalk() // The next reply opens its own conversation and reports any real fault.
        }
    }

    private fun end(old: Talk?) {
        val finished = (old ?: return).finished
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

    /** How many tokens the loaded model can have before it. */
    private val room get() = (current.value as? BrainState.Ready)?.model?.let(context) ?: CONTEXT_TOKENS

    /** Returns once no model is loading. */
    suspend fun settled() {
        state.first { it !is BrainState.Loading }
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
            // Without room for one more exchange it would have to read the chat again when the owner is waiting.
            if (talk?.let { it.follows(system, history) && (it.fresh || it.conversation.getTokenCount() + longest + MESSAGE_TOKENS <= room) } == true) return@withLock
            try {
                working { open(ready, system, history, readAhead = true) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                endTalk() // The reply opens its own conversation and reports any real fault.
            }
        }
    }

    override suspend fun practise(system: String, examples: List<Exchange>) = withContext(Dispatchers.IO) {
        lock.withLock {
            val ready = engine?.takeIf { keeps } ?: return@withLock
            try {
                working { learn(ready, system, examples, drawing = false, SURE) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                Log.w("Brain", "Nothing could be read ahead", failure)
            }
        }
    }

    private fun Talk.follows(system: String, history: List<Exchange>) =
        this.system == system && lastId == history.lastOrNull()?.id

    /** Begins the chat, in place of the one before. */
    private fun open(engine: Engine, system: String, history: List<Exchange>, readAhead: Boolean, sure: Boolean = false): Talk {
        endAside()
        endTalk()
        // Replies in words use the model's own settings.
        return converse(engine, system, history, readAhead, if (sure) SURE else null).also { talk = it }
    }

    /**
     * Begins something beside the chat. One that goes [on] works in a copy of what was read ahead where copies are independent.
     * Elsewhere it takes that itself, and it has to be read again afterwards.
     */
    private fun openAside(engine: Engine, system: String, history: List<Exchange> = emptyList(), drawing: Boolean = false, on: Boolean = false): Talk {
        endAside()
        if (!keeps) endTalk()
        if (on && keeps && apart && history.isNotEmpty()) return Talk(learn(engine, system, history, drawing = false, SURE).conversation.clone(), system, history.last().id).also { aside = it }
        if (on) {
            val known = learnt.find { !it.drawing && it.system == system && it.examples == history }
            if (known != null) learnt -= known
            return (known?.let { Talk(it.conversation, system, history.lastOrNull()?.id) } ?: converse(engine, system, history, readAhead = false, SURE)).also { aside = it }
        }
        val sampler = if (drawing) SamplerConfig(PICTURE_TOP_K, PICTURE_TOP_P, PICTURE_TEMPERATURE) else SURE
        val talk = if (!keeps || history.isEmpty()) converse(engine, system, history, readAhead = false, sampler)
        else Talk(learn(engine, system, history, drawing, sampler).conversation.clone(), system, null)
        return talk.also { aside = it }
    }

    private fun learn(engine: Engine, system: String, examples: List<Exchange>, drawing: Boolean, sampler: SamplerConfig): Learnt {
        val known = learnt.find { it.drawing == drawing && it.system == system && it.examples == examples }
        if (known != null) learnt -= known
        else while (learnt.size >= MOST_LEARNT) end(learnt.removeAt(0).conversation)
        return (known ?: Learnt(system, examples, drawing, converse(engine, system, examples, readAhead = true, sampler).conversation)).also { learnt += it }
    }

    private fun forgetLearnt() {
        endAside()
        endTrial()
        learnt.forEach { end(it.conversation) }
        learnt.clear()
    }

    private fun end(old: Conversation) = try {
        old.close()
    } catch (_: Exception) {
        // The engine has already gone.
    }

    private fun converse(engine: Engine, system: String, history: List<Exchange>, readAhead: Boolean, sampler: SamplerConfig?): Talk {
        val conversation = engine.createConversation(
            ConversationConfig(
                systemInstruction = Contents.of(system),
                initialMessages = history.flatMap { listOf(Message.user(it.request), Message.model(it.reply)) },
                samplerConfig = sampler,
                prefillPrefaceOnInit = readAhead,
                thinkingConfig = ThinkingConfig(enableThinking = false),
                speculativeDecodingConfig = speculation(drafting),
            )
        )
        return Talk(conversation, system, history.lastOrNull()?.id)
    }

    /** While a model works on the graphics chip nothing else should. One that the processor runs doesn't mind. */
    private inline fun <T> working(work: () -> T): T = if ((current.value as? BrainState.Ready)?.backend == "GPU") Chip.busy(work) else work()

    /** Only a copy of the chat can be thrown away. */
    override val tries get() = keeps && current.value is BrainState.Ready
    override val triesFreely get() = tries && apart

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
            val beside = prompt.drawing || prompt.aside
            if (prompt.tentative && !keeps) throw PartFailure("The model can’t begin before it is asked.")
            var shown = false
            try {
                val most = if (prompt.brief) BRIEF_TOKENS else if (prompt.aside) ASIDE_TOKENS else if (prompt.drawing) PICTURE_TOKENS else longest
                val needed = estimateTokens(prompt.message) + most + if (prompt.photo != null) PHOTO_TOKENS else 0
                val open = if (beside) {
                    aside?.takeIf { prompt.brief && it.follows(prompt.system, prompt.history) && it.conversation.getTokenCount() + needed <= room }
                        ?: openAside(ready, prompt.system, prompt.history, prompt.drawing, prompt.brief)
                } else {
                    endAside()
                    val chat = talk?.takeIf { it.follows(prompt.system, prompt.history) && it.conversation.getTokenCount() + needed <= room }
                        ?: open(ready, prompt.system, prompt.history, readAhead = prompt.tentative)
                    if (prompt.tentative) Talk(chat.conversation.clone(), chat.system, chat.lastId).also { trial = it } else chat
                }
                val guard = RepeatGuard()
                val picture = if (prompt.drawing) PictureEnd() else null
                // One word says too little about whether it makes sense.
                val sense = if (retreat != null && !prompt.brief) NonsenseGuard() else null
                // What takes turns must be a whole reply in words, or the two couldn't be compared.
                val spares = sparing?.takeIf { !beside && (current.value as? BrainState.Ready)?.backend == "GPU" }
                (current.value as? BrainState.Ready)?.let { spares?.begin(it.model.id) }
                val known = open.conversation.getTokenCount()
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
                        endAside()
                        endTalk()
                        if (!shown) return false
                        retreat?.invoke()
                        throw PartFailure("The rest came out as nonsense, so I’ve moved to the processor. Please ask me again.")
                    }
                }
                spares?.wrote(clock.written, clock.rate)
                // One that was stopped may still be at work, and must not be asked now.
                val read = if (guard.finished) 0 else open.conversation.getTokenCount() - known - clock.written
                if (!beside) clock.describe(read)?.let { lastReply = "$it on the ${if ((current.value as? BrainState.Ready)?.backend == "GPU") "graphics chip" else "processor"}." }
                if (beside && (!prompt.brief || guard.finished)) {
                    // Nothing can follow it, because it was asked for with examples instead of the chat.
                    endAside()
                } else if (guard.finished) {
                    // The rest is a repeat, so stop writing it. The conversation can't continue after that.
                    endTrial()
                    endTalk()
                } else {
                    if (prompt.tentative) {
                        trial = null
                        endTalk()
                        talk = open
                    }
                    open.lastId = prompt.id
                }
            } catch (failure: Throwable) {
                // Half a reply leaves the model out of step with the history, so start afresh next time.
                val expected = failure is CancellationException || failure is PartFailure || failure !is Exception
                if (beside) endAside()
                if (prompt.tentative) drop(ready, prompt)
                if (!beside && !prompt.tentative || !expected) endTalk()
                if (expected) throw failure
                if (keeps && !shown) {
                    // It may only be too much for this phone to keep the chat open beside something else.
                    Log.w("Brain", "Tries again without the chat beside it", failure)
                    keeps = false
                    forgetLearnt()
                    endTalk()
                    return answer(prompt)
                }
                val reason = BenchmarkFailure.from(BenchmarkStage.GENERATION, failure, failure is LiteRtLmJniException)
                throw PartFailure("The model stopped. ${reason.reason.description}")
            }
        }
        return true
    }
}
