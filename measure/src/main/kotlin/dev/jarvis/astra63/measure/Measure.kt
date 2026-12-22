package dev.jarvis.astra63.measure

import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.LogSeverity
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.ThinkingConfig
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.ModelDownload
import java.io.File
import kotlinx.coroutines.runBlocking

/** Usage: MODEL_ID FOLDER_FOR_MODELS FOLDER_FOR_RESULTS */
fun main(args: Array<String>) = runBlocking {
    val (id, models, results) = args
    val model = JarvisModels.single { it.id == id }
    val out = File(results).apply { mkdirs() }
    val began = System.nanoTime()
    val file = ModelDownload(File(models), model.file).fetch { }
    println("Downloaded and checked ${model.name} in ${(System.nanoTime() - began) / 1_000_000_000} s")
    Engine.setNativeMinLogSeverity(LogSeverity.ERROR)
    val report = StringBuilder()
    Engine(EngineConfig(modelPath = file.path, backend = Backend.CPU(), cacheDir = ":nocache", maxNumTokens = 2048)).use { engine ->
        engine.initialize()
        println("Loaded after ${(System.nanoTime() - began) / 1_000_000_000} s")
        for (request in listOf("What is the capital of France?", "Write four lines of code that draw a house from rectangles and a triangle.")) {
            val start = System.nanoTime()
            engine.createConversation(
                ConversationConfig(
                    systemInstruction = Contents.of("You are Jarvis. Reply in British English."),
                    samplerConfig = SamplerConfig(topK = 20, topP = 0.9, temperature = 0.2),
                    prefillPrefaceOnInit = true,
                    thinkingConfig = ThinkingConfig(enableThinking = false),
                )
            ).use { talk ->
                val before = talk.getTokenCount()
                var pieces = 0
                val reply = StringBuilder()
                talk.sendMessageStream(request, maxOutputToken = 200).collect { reply.append(it); pieces++ }
                report.append("## $request\n$before then ${talk.getTokenCount()} tokens, $pieces pieces, ${(System.nanoTime() - start) / 1_000_000} ms\n$reply\n\n")
            }
        }
    }
    File(out, "$id.md").writeText(report.toString())
    println(report)
}
