package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.LiteRtBrain
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Prompt
import java.io.File
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking

/**
 * Tries out a language model without any window: `Jarvis check <id> <file> [Processor|Chip]`. For the build, and for finding out
 * why a model doesn't start on some PC. Returns 0 when it answered.
 */
internal fun check(arguments: List<String>): Int = runBlocking {
    val model = JarvisModels.find { it.id == arguments.getOrNull(0) } ?: return@runBlocking 2.also { println("Models: ${JarvisModels.joinToString { it.id }}") }
    val file = File(arguments.getOrNull(1) ?: return@runBlocking 2)
    println("Shader compiler: ${if (loadShaderCompiler()) "loaded" else "not here"}")
    val brain = LiteRtBrain(File(System.getProperty("java.io.tmpdir"), "jarvis-check"), Jarvis::contextOf)
    brain.load(model, file, WorksOn.named(arguments.getOrNull(2)))
    println(brain.state.value)
    if (brain.state.value !is BrainState.Ready) return@runBlocking 1
    val answer = try {
        brain.reply(Prompt(1, "You are a helpful assistant. Answer in one short sentence.", emptyList(), "What is the capital of France?")).toList().joinToString("")
    } catch (failure: PartFailure) {
        println(failure.message)
        return@runBlocking 1
    }
    println(answer)
    println(brain.lastReply)
    brain.unload()
    if ("Paris" in answer) 0 else 1
}
