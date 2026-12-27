package dev.jarvis.astra63.measure

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.MessageCallback
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.chat.Assistant
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Limits
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.chat.RepeatGuard
import dev.jarvis.astra63.core.visual.PICTURE_TEMPERATURE
import dev.jarvis.astra63.core.visual.PICTURE_TOKENS
import dev.jarvis.astra63.core.visual.PICTURE_TOP_K
import dev.jarvis.astra63.core.visual.PICTURE_TOP_P
import dev.jarvis.astra63.core.visual.PictureEnd
import dev.jarvis.astra63.core.visual.pictureReader
import dev.jarvis.astra63.core.visual.tokens as estimated
import java.io.File
import java.util.Locale
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.runBlocking

// The same as the app: see LiteRtBrain.
private const val CONTEXT_TOKENS = 2_048
private const val REPLY_TOKENS = 512
private const val ASIDE_TOKENS = 240
private const val BRIEF_TOKENS = 2

/** One reply of the model, and what it cost. */
internal class Turn(val prompt: Prompt) {
    val reply = StringBuilder()
    var pieces = 0
    var tokens = 0
    var ms = 0L
    val estimate = prompt.estimated()
}

/** Writes replies the way the app does, on this computer's processor. */
internal class ComputerBrain(private val engine: Engine) : Brain {
    val turns = ArrayList<Turn>()
    override suspend fun awaitReady() = Unit
    override suspend fun prepare(system: String, history: List<Exchange>) = Unit

    override fun reply(prompt: Prompt): Flow<String> = flow {
        val turn = Turn(prompt).also { turns += it }
        val began = System.nanoTime()
        val config = ConversationConfig(
            systemInstruction = Contents.of(prompt.system),
            initialMessages = prompt.history.flatMap { listOf(Message.user(it.request), Message.model(it.reply)) },
            samplerConfig = if (prompt.aside) SamplerConfig(1, 1.0, 0.0) else if (prompt.drawing) SamplerConfig(PICTURE_TOP_K, PICTURE_TOP_P, PICTURE_TEMPERATURE) else null,
            thinkingConfig = ThinkingConfig(enableThinking = false),
        )
        engine.createConversation(config).use { talk ->
            val guard = RepeatGuard()
            val picture = PictureEnd()
            val parts = Channel<String>(Channel.UNLIMITED)
            val finished = CountDownLatch(1)
            fun end(error: Throwable?) {
                finished.countDown()
                parts.close(error)
            }
            talk.sendMessageStream(Contents.of(prompt.message), object : MessageCallback {
                override fun onMessage(message: Message) {
                    parts.trySend(message.toString())
                }
                override fun onDone() = end(null)
                override fun onError(throwable: Throwable) = end(throwable)
            }, maxOutputToken = if (prompt.brief) BRIEF_TOKENS else if (prompt.aside) ASIDE_TOKENS else if (prompt.drawing) PICTURE_TOKENS else REPLY_TOKENS)
            try {
                parts.consumeAsFlow().takeWhile { part ->
                    turn.pieces++
                    val text = guard.filter(part).let { if (prompt.drawing) picture.filter(it) else it }
                    turn.reply.append(text)
                    if (text.isNotEmpty()) emit(text)
                    !guard.finished && !picture.finished
                }.collect { }
            } finally {
                // Closing the conversation while the runtime still writes would bring everything down.
                if (finished.count > 0) talk.cancelProcess()
                finished.await()
                turn.tokens = talk.getTokenCount()
                turn.ms = (System.nanoTime() - began) / 1_000_000
            }
        }
    }
}

private class Result(val request: Request, val outcome: Outcome, val turns: List<Turn>) {
    private val answered = outcome as? Outcome.Answered
    val drew = answered?.picture != null && answered.picture != request.showing
    val problems = turns.lastOrNull { it.prompt.drawing }?.let { turn -> pictureReader(request.showing).apply { add(turn.reply.toString()); finish() }.problems }.orEmpty()
    val how = when {
        !drew -> "not drawn"
        turns.isEmpty() -> "without the model"
        turns.size == 1 -> "first try"
        else -> "second try"
    }

    fun written() = buildString {
        appendLine("## ${request.text}")
        if (request.showing != null) appendLine("(changes: ${request.first})")
        appendLine("$how, ${problems.size} skipped, ${turns.sumOf { it.pieces }} tokens written, ${turns.sumOf { it.ms } / 100 / 10.0} s")
        for (turn in turns) {
            appendLine("prompt ${turn.tokens - turn.pieces} tokens, estimated ${turn.estimate}, examples: ${turn.prompt.history.joinToString { it.request }}")
            appendLine("```").appendLine(turn.reply.trim()).appendLine("```")
        }
        for (problem in problems) appendLine("- $problem")
        appendLine("Shown: ${outcome.text}")
        // The whole picture, because a change is written as a few lines.
        if (drew) appendLine("```").appendLine(answered?.picture).appendLine("```")
        appendLine()
    }
}

/**
 * Usage: MODEL_ID held-out|fresh|practice|remember|sort|filing|unknown|talk|debate|imagine|film FOLDER_FOR_MODELS FOLDER_FOR_RESULTS [MOST_MINUTES]
 * or: voices FOLDER
 */
fun main(args: Array<String>) = runBlocking {
    if (args[0] == "voices") return@runBlocking fetchVoices(File(args[1]))
    val (id, set, models, results) = args
    val most = (args.getOrNull(4)?.toLong() ?: 100) * 60_000_000_000
    val began = System.nanoTime()
    val model = JarvisModels.single { it.id == id }
    val file = ModelDownload(File(models), model.file).fetch { }
    val out = File(results).apply { mkdirs() }
    val report = File(out, "$id-$set.md")
    val log = File(out, "$id-$set.log").printWriter()
    fun seconds() = (System.nanoTime() - began) / 1_000_000_000
    println("Downloaded and checked ${model.name} in ${seconds()} s")

    Engine.setNativeMinLogSeverity(LogSeverity.FATAL)
    val requests = when (set) { "practice" -> practice; "fresh" -> fresh; else -> heldOut }
    val done = ArrayList<Result>()
    Engine(EngineConfig(modelPath = file.path, backend = Backend.CPU(), cacheDir = ":nocache", maxNumTokens = CONTEXT_TOKENS)).use { engine ->
        engine.initialize()
        println("Loaded after ${seconds()} s")
        val brain = ComputerBrain(engine)
        val summary = when (set) {
            "remember" -> remembering(brain, model.name)
            "filing" -> filing(brain, model.name)
            "sort" -> sorting(brain, model.name)
            "unknown" -> unknown(brain, model.name)
            "talk" -> talking(brain, model.name)
            "film" -> filming(brain, model.name) { System.nanoTime() - began > most }
            "imagine" -> imagining(brain, model.name) { System.nanoTime() - began > most }
            "debate" -> debating(brain, model.name) { System.nanoTime() - began > most }
            else -> null
        }
        if (summary != null) {
            File(out, "$id-$set-summary.md").writeText(summary)
            log.close()
            println(summary)
            return@runBlocking
        }
        val limits = Limits(firstWordMs = 600_000, betweenWordsMs = 120_000, replyMs = 1_200_000)
        Assistant(brain, today = { "Tuesday 22 December 2026" }, limits = limits).use { assistant ->
            for (request in requests) {
                if (System.nanoTime() - began > most) break
                brain.turns.clear()
                val history = if (request.showing == null) emptyList() else listOf(Exchange(1, request.first, "Here it is."))
                val outcome = assistant.answer(2, request.text, history, speak = false, showing = request.showing) { }
                val result = Result(request, outcome, brain.turns.toList())
                done += result
                report.appendText(result.written())
                log.println("${seconds()} s: ${request.text}: ${result.how}")
                log.flush()
            }
        }
    }
    val turns = done.flatMap { it.turns }.filter { it.prompt.drawing }
    val summary = buildString {
        appendLine("# ${model.name}, $set")
        appendLine("${done.size} of ${requests.size} requests in ${seconds()} s on ${Runtime.getRuntime().availableProcessors()} processors")
        for ((how, all) in done.groupBy { it.how }.toSortedMap()) appendLine("- $how: ${all.size}")
        appendLine("- skipped lines: ${done.sumOf { it.problems.size }} in ${done.count { it.problems.isNotEmpty() }} pictures")
        if (turns.isNotEmpty()) {
            appendLine("- prompt tokens: ${turns.minOf { it.tokens - it.pieces }} to ${turns.maxOf { it.tokens - it.pieces }}, at most ${"%.2f".format(Locale.UK, turns.maxOf { (it.tokens - it.pieces).toDouble() / it.estimate })} times the estimate")
            appendLine("- tokens written for a picture: ${turns.map { it.pieces }.sorted().let { "${it[it.size / 2]} usually, ${it.last()} at most" }}")
        }
        appendLine()
        appendLine("| Request | Result | Skipped | Tokens written | Seconds here |").appendLine("| --- | --- | --- | --- | --- |")
        for (result in done) appendLine("| ${result.request.text} | ${result.how} | ${result.problems.size} | ${result.turns.sumOf { it.pieces }} | ${result.turns.sumOf { it.ms } / 1000} |")
    }
    File(out, "$id-$set-summary.md").writeText(summary)
    log.close()
    println(summary)
}
