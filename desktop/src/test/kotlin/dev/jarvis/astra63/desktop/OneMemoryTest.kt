package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.core.link.ComputerNote
import dev.jarvis.astra63.core.link.PairedComputer
import dev.jarvis.astra63.core.link.Pc
import dev.jarvis.astra63.core.link.PhoneSide
import dev.jarvis.astra63.core.sharing.Sharing
import dev.jarvis.astra63.core.sharing.SharingStore
import dev.jarvis.astra63.droid.content.Context
import dev.jarvis.astra63.link.Device
import dev.jarvis.astra63.link.newDeviceKey
import dev.jarvis.astra63.memory.openMemory
import dev.jarvis.astra63.memory.openNotes
import java.io.File
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.nio.file.Files
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assume.assumeTrue
import org.junit.Test

/** The PC app gets its key from the phone's side over a real connection, and both share one memory through the real server. Needs `npm ci` in shared-memory. */
class OneMemoryTest {
    @Test fun `the PC and the phone come to one memory`() = runBlocking {
        val place = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared-memory") }.first { it.isDirectory }
        assumeTrue("Run npm ci in shared-memory first", File(place, "node_modules").isDirectory)
        useOwnLibraries()
        val folder = Files.createTempDirectory("jarvis").toFile()
        val server = ProcessBuilder("node", "test/serve.js", "$folder/server.db").directory(place).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        val port = server.inputStream.bufferedReader().readLine().toInt()
        fun open(url: URL) = URI("$url".replace("https://example.com", "http://127.0.0.1:$port")).toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection

        val context = Context(File(folder, "phone"))
        val memory = openMemory(context) {}
        val notes = openNotes(context, { memory.search("", 1_000) }, memory::places)
        var state: String? = null
        val sharing = Sharing(notes, object : SharingStore {
            override fun read() = state
            override fun write(new: String) { state = new }
        }, memory, open = ::open)
        var kept: PairedComputer? = null
        val phone = Device(newDeviceKey(), alone = true)
        val side = PhoneSide("My phone", phone, object : ComputerNote {
            override fun read() = kept
            override fun write(computer: PairedComputer?) { kept = computer }
        })
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val pc = File(folder, "pc")
        val jarvis = Jarvis(pc, scope, ::open)
        val phones = Phones(jarvis, scope, alone = true, port = 0)
        suspend fun seen() = jarvis.showMemories().let { delay(300); jarvis.state.value.let { now -> now.memories.orEmpty().map { it.text } + now.notes.map { it.text } } }
        try {
            withTimeout(90_000) {
                jarvis.send("Remember that I like jazz")
                jarvis.state.first { it.entries.isNotEmpty() && !it.busy }
                memory.command("Remember that I like tea")
                notes.add("Buy milk")
                sharing.start("https://example.com")
                phones.invite()
                side.pair(phones.state.first { it.code != null }.code!!)
                scope.launch { side.keep() }
                side.state.first { (it as? Pc.Here)?.memory == "" }
                assertFalse(jarvis.oneMemory.state.value.on)
                sharing.letPcIn(side::giveMemory)
                side.look()
                side.state.first { (it as? Pc.Here)?.memory == sharing.pcKeyId }
                while (seen().size < 3 || notes.map().notes.size < 3) sharing.sync()
                assertEquals(setOf("I like jazz", "I like tea", "Buy milk"), seen().toSet())
                assertEquals(setOf("I like jazz", "I like tea", "Buy milk"), notes.map().notes.map { it.text }.toSet())

                // The window lets the owner delete, and the phone hears of it.
                jarvis.delete(jarvis.state.value.notes.single())
                while (notes.map().notes.any { !it.fact }) { delay(500); sharing.sync() }

                phones.remove(phones.state.value.phones.single())
                jarvis.oneMemory.state.first { !it.on }
                assertEquals("What is here stays", 2, seen().size)
            }
        } finally {
            scope.cancel()
            phone.close()
            server.destroy()
            memory.close()
            notes.close()
            folder.deleteRecursively()
        }
        Unit
    }
}
