package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.LiteRtBrain
import dev.jarvis.astra63.core.ComputerModels
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Prompt
import java.io.File
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking

/**
 * Tries out a language model without any window: `Jarvis check <id> <file> [Processor|Chip] [photo]`. For the build, and for finding out
 * why a model doesn't start on some PC. With a photo it is asked what is in that instead. Returns 0 when it answered.
 */
internal fun check(arguments: List<String>): Int = runBlocking {
    val model = ComputerModels.find { it.id == arguments.getOrNull(0) } ?: return@runBlocking 2.also { println("Models: ${ComputerModels.joinToString { it.id }}") }
    val file = File(arguments.getOrNull(1) ?: return@runBlocking 2)
    useOwnLibraries()
    println("Shader compiler: ${if (loadShaderCompiler()) "loaded" else "not here"}")
    val brain = LiteRtBrain(File(System.getProperty("java.io.tmpdir"), "jarvis-check"), Jarvis::contextOf) { println("Nonsense on the graphics card") }
    brain.load(model, file, Jarvis.placeFor(model, WorksOn.named(arguments.getOrNull(2))))
    println(brain.state.value)
    if (brain.state.value !is BrainState.Ready) return@runBlocking 1
    val photo = arguments.getOrNull(3)?.let { File(it).readBytes() }
    val question = if (photo == null) "What is the capital of France?" else "What is in this photo?"
    val answer = try {
        brain.reply(Prompt(1, "You are a helpful assistant. Answer in one short sentence.", emptyList(), question, photo = photo)).toList().joinToString("")
    } catch (failure: PartFailure) {
        println(failure.message)
        return@runBlocking 1
    }
    println(answer)
    println(brain.lastReply)
    brain.unload()
    if (if (photo == null) "Paris" in answer else answer.isNotBlank()) 0 else 1
}
