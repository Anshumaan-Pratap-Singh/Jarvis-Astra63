package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.core.ComputerModels
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.link.ComputerNote
import dev.jarvis.astra63.core.link.PairedComputer
import dev.jarvis.astra63.core.link.Pc
import dev.jarvis.astra63.core.link.PhoneSide
import dev.jarvis.astra63.link.Device
import dev.jarvis.astra63.link.newDeviceKey
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The phone's side asks the PC app, which has a real language model. It only runs where JARVIS_MODEL names the file of one. */
class WholeWayTest {
    @Test fun `the phone asks the model on the PC`() = runBlocking {
        val file = File(System.getenv("JARVIS_MODEL") ?: "")
        assumeTrue("No model here", file.isFile)
        useOwnLibraries()
        val model = ComputerModels.first { it.file.name == file.name }
        val folder = Files.createTempDirectory("jarvis").toFile()
        file.copyTo(File(folder, "models/${model.file.sha256}-${file.name}"))
        // Nothing here to try out the graphics card with.
        File(folder, "settings.json").writeText("""{"model_on ${model.id}":"Processor"}""")
        val scope = CoroutineScope(Dispatchers.Default)
        val jarvis = Jarvis(folder, scope)
        val phones = Phones(jarvis, scope, alone = true, port = 0)
        var kept: PairedComputer? = null
        val phone = Device(newDeviceKey(), alone = true)
        val side = PhoneSide("My phone", phone, object : ComputerNote {
            override fun read() = kept
            override fun write(computer: PairedComputer?) { kept = computer }
        })
        val brain = side.brain(object : Brain {
            override suspend fun awaitReady() = Unit
            override suspend fun prepare(system: String, history: List<Exchange>) = Unit
            override fun reply(prompt: Prompt) = flowOf("From the phone")
        })
        try {
            withTimeout(90_000) {
                phones.invite()
                side.pair(phones.state.first { it.code != null }.code!!)
                assertEquals("My phone", phones.state.value.phones.single().name)
                scope.launch { side.keep() }
                jarvis.brain.state.first { it is BrainState.Ready || it is BrainState.Failed }.let { assertTrue("$it", it is BrainState.Ready && it.backend == "CPU") }
                val here = side.state.first { it is Pc.Here && it.model != null }
                println(here)
                val began = System.nanoTime()
                val answer = brain.reply(Prompt(1, "You are a helpful assistant. Answer in one short sentence.", emptyList(), "What is the capital of France?")).toList()
                println("${answer.joinToString("")} (${answer.size} pieces, ${(System.nanoTime() - began) / 1_000_000} ms)")
                assertTrue(answer.joinToString(""), "Paris" in answer.joinToString(""))
                assertEquals("${model.name} on ${phones.name}", side.answered)
            }
        } finally {
            jarvis.brain.unload()
            scope.cancel()
            phone.close()
            folder.deleteRecursively()
        }
    }
}
