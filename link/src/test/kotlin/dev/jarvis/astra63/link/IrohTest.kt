package dev.jarvis.astra63.link

import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.link.ComputerNote
import dev.jarvis.astra63.core.link.ComputerSide
import dev.jarvis.astra63.core.link.PairedComputer
import dev.jarvis.astra63.core.link.PairedPhone
import dev.jarvis.astra63.core.link.PairingDesk
import dev.jarvis.astra63.core.link.Pc
import dev.jarvis.astra63.core.link.PhoneBook
import dev.jarvis.astra63.core.link.PhoneSide
import dev.jarvis.astra63.core.link.Thinker
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** The real thing, between two devices in one process and without any server. */
class IrohTest {
    private class Talker(val say: suspend (Prompt, suspend (String) -> Unit) -> Unit) : Brain {
        val asked = CopyOnWriteArrayList<Prompt>()
        override suspend fun awaitReady() = Unit
        override suspend fun prepare(system: String, history: List<Exchange>) = Unit
        override fun reply(prompt: Prompt) = flow { asked += prompt; say(prompt) { emit(it) } }
    }

    @Test fun `pairs, answers with a photo, stops, finds the PC again and does without it`() = runBlocking {
        val scope = CoroutineScope(Dispatchers.Default)
        val stopped = CompletableDeferred<Unit>()
        val pc = Talker { prompt, say ->
            if (prompt.message == "Wait") try { say("One "); awaitCancellation() } finally { stopped.complete(Unit) }
            for (word in listOf("From ", "the ", "PC")) { say(word); delay(20) }
        }
        val own = Talker { _, say -> say("From the phone") }
        val phones = CopyOnWriteArrayList<PairedPhone>()
        val book = object : PhoneBook {
            override fun all() = phones.toList()
            override fun add(phone: PairedPhone) { phones += phone }
        }
        val desk = PairingDesk()
        val pcKey = newDeviceKey()
        val phoneKey = newDeviceKey()
        val first = Device(pcKey, port = 47_811, alone = true)
        val side = ComputerSide("Study PC", pc, { Thinker("Gemma", true, true) }, book, desk, place = { null })
        val serving = scope.launch { first.serve(side) }
        val phone = Device(phoneKey, alone = true)
        var kept: PairedComputer? = null
        val link = PhoneSide("My phone", phone, object : ComputerNote {
            override fun read() = kept
            override fun write(computer: PairedComputer?) { kept = computer }
        })
        val brain = link.brain(own)
        fun question(text: String, photo: ByteArray? = null) = Prompt(1, "You are Iris.", listOf(Exchange(0, "Hi", "नमस्ते")), text, photo = photo)
        try {
            withTimeout(50_000) {
                link.pair("${desk.open(first.place())}")
                assertEquals(Device.idOf(phoneKey), phones.single().id)
                scope.launch { link.keep() }
                link.state.first { it is Pc.Here && it.model != null }

                val picture = ByteArray(3_000_000) { (it * 31).toByte() }
                assertEquals("From the PC", brain.reply(question("What is that?", picture)).toList().joinToString(""))
                assertArrayEquals(picture, pc.asked.single().photo)

                assertEquals(listOf("One "), brain.reply(question("Wait")).take(1).toList())
                stopped.await()

                // The PC is switched off, and on again.
                serving.cancelAndJoin()
                first.close()
                assertEquals("From the phone", brain.reply(question("Hello")).toList().joinToString(""))
                link.state.first { it is Pc.Away }
                val second = Device(pcKey, port = 47_811, alone = true)
                scope.launch { second.serve(side) }
                link.state.first { it is Pc.Here && it.model != null }
                assertEquals("From the PC", brain.reply(question("Hello")).toList().joinToString(""))
                second.close()
            }
        } finally {
            scope.cancel()
            phone.close()
        }
    }
}
