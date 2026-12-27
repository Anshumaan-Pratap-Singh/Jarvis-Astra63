package dev.jarvis.astra63.core.link

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.images.DECENT
import dev.jarvis.astra63.core.images.Painter
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ClosedReceiveChannelException
import kotlinx.coroutines.channels.ClosedSendChannelException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkTest {
    private val scope = CoroutineScope(Dispatchers.Default)
    @After fun stop() = scope.cancel()

    private class Pipe {
        val bytes = Channel<Byte>(Channel.UNLIMITED)
        suspend fun read(many: Int): ByteArray? {
            val got = ByteArray(many)
            for (i in 0 until many) got[i] = try { bytes.receive() } catch (_: ClosedReceiveChannelException) { if (i == 0) return null else throw LinkBroken("short") }
            return got
        }
    }

    private class End(val out: Pipe, val into: Pipe) : Line {
        override suspend fun send(bytes: ByteArray) = try { for (byte in bytes) out.bytes.send(byte) } catch (_: ClosedSendChannelException) { throw LinkBroken("gone") }
        override suspend fun receive(many: Int) = into.read(many)
        override suspend fun finish() { out.bytes.close() }
        override suspend fun drop() { out.bytes.close(LinkBroken("dropped")); into.bytes.close(LinkBroken("dropped")) }
    }

    /** Both sides in one process, with a plug that can be pulled. */
    private inner class Net(val computer: ComputerSide, val id: String = "phone-key") : Reach {
        @Volatile var plugged = true
        val lines = CopyOnWriteArrayList<End>()
        override suspend fun reach(place: String): Way {
            if (!plugged || place != "home") throw LinkBroken("nobody")
            return object : Way {
                override suspend fun line(): Line {
                    if (!plugged) throw LinkBroken("gone")
                    val a = Pipe(); val b = Pipe()
                    lines += End(a, b)
                    scope.launch { computer.serve(id, End(b, a)) }
                    return End(a, b)
                }
                override suspend fun ended() = awaitCancellation()
                override suspend fun close() = Unit
            }
        }
        suspend fun pull() { plugged = false; lines.forEach { it.drop() } }
    }

    private class Talker(val name: String, val asked: MutableList<Prompt> = CopyOnWriteArrayList(), val say: suspend (suspend (String) -> Unit) -> Unit = { it("$name says "); it("hello") }) : Brain {
        override suspend fun awaitReady() = Unit
        override suspend fun prepare(system: String, history: List<Exchange>) = Unit
        override fun reply(prompt: Prompt): Flow<String> = flow { asked += prompt; say { emit(it) } }
    }

    private class Book : PhoneBook {
        val phones = CopyOnWriteArrayList<PairedPhone>()
        override fun all() = phones.toList()
        override fun add(phone: PairedPhone) { phones.removeIf { it.id == phone.id }; phones += phone }
    }

    private class Slip(var computer: PairedComputer? = null) : ComputerNote {
        override fun read() = computer
        override fun write(computer: PairedComputer?) { this.computer = computer }
    }

    private val desk = PairingDesk()
    private val book = Book()
    private fun computer(brain: Brain, thinker: Thinker = Thinker("Gemma", true, true)) = ComputerSide("Study PC", brain, { thinker }, book, desk)

    private fun phone(net: Net, slip: Slip = Slip()) = PhoneSide("My phone", net, slip)

    private suspend fun paired(net: Net): PhoneSide = phone(net).also {
        it.pair("${desk.open("home")}")
        scope.launch { it.keep() }
        withTimeout(5_000) { it.state.first { pc -> pc is Pc.Here && pc.model != null } }
    }

    private fun question(photo: ByteArray? = null, aside: Boolean = false, drawing: Boolean = false) =
        Prompt(7, "You are Iris.", listOf(Exchange(1, "Hi", "Hello “there” नमस्ते")), "What is that?", drawing, photo, aside)

    @Test fun `the computer answers, with all that the phone knew`() = runBlocking {
        val pc = Talker("PC"); val own = Talker("Phone")
        val brain = paired(Net(computer(pc))).brain(own)
        val picture = ByteArray(200_000) { it.toByte() }
        assertEquals("PC says hello", brain.reply(question(picture)).toList().joinToString(""))
        val got = pc.asked.single()
        assertEquals(listOf(Exchange(1, "Hi", "Hello “there” नमस्ते")), got.history)
        assertEquals("What is that?", got.message)
        assertArrayEquals(picture, got.photo)
        assertTrue(own.asked.isEmpty())
    }

    @Test fun `the computer takes the key to the memory from one phone only`() = runBlocking {
        val given = CopyOnWriteArrayList<String>()
        val memory = object : MemoryDesk {
            override fun keyId(phone: String) = if (given.isEmpty()) "" else "kept".takeIf { given[0] == phone }
            override suspend fun join(phone: String, address: String, key: String) { given += listOf(phone, address, key) }
        }
        val side = ComputerSide("Study PC", Talker("PC"), { Thinker("Gemma", true, true) }, book, desk, memory = memory)
        val first = paired(Net(side))
        assertEquals("", (first.state.value as Pc.Here).memory)
        first.giveMemory("https://example.com", "secret")
        assertEquals(listOf("https://example.com", "secret"), given.drop(1))
        first.look()
        withTimeout(5_000) { first.state.first { (it as? Pc.Here)?.memory == "kept" } }
        val other = paired(Net(side, "another"))
        assertEquals("Two memories are never mixed", null, (other.state.value as Pc.Here).memory)
        assertThrows(PartFailure::class.java) { runBlocking { other.giveMemory("https://example.com", "mine") } }
        val older = paired(Net(computer(Talker("PC"))))
        assertEquals("An older PC says nothing about it", null, (older.state.value as Pc.Here).memory)
        assertEquals(3, given.size)
    }

    private class Paints(var can: Boolean = true, val make: suspend (suspend (ByteArray) -> Unit) -> Unit) : Easel {
        val asked = CopyOnWriteArrayList<Pair<String, Long>>()
        override fun ready() = can
        override suspend fun paint(description: String, seed: Long, show: suspend (ByteArray) -> Unit) { asked += description to seed; make(show) }
    }

    /** The phone's own painter, and what it was asked for. */
    private class Own(val can: Boolean = true) : Painter {
        val asked = CopyOnWriteArrayList<String>()
        override fun unable() = if (can) null else "I need a download first."
        override suspend fun paint(name: String, description: String, seed: Long, show: () -> Unit) { asked += description; show() }
    }

    private fun studio(easel: Easel) = ComputerSide("Study PC", Talker("PC"), { Thinker("Gemma", true, true) }, book, desk, easel = easel)

    @Test fun `the computer paints for the phone`() = runBlocking {
        val large = ByteArray(700_000) { (it * 7).toByte() }
        val easel = Paints { show -> show(byteArrayOf(1)); show(large) }
        val own = Own(can = false)
        val arrived = CopyOnWriteArrayList<ByteArray>(); val kept = CopyOnWriteArrayList<String>()
        val painter = paired(Net(studio(easel))).painter(own, { name, image -> assertEquals("5-9", name); arrived += image }, { kept += it })
        assertNull("The phone needs no download for it", painter.unable())
        var shown = 0
        painter.paint("5-9", "a fox in the snow", Long.MAX_VALUE) { shown++ }
        assertEquals(listOf("a fox in the snow" to Long.MAX_VALUE), easel.asked)
        assertEquals(2, shown)
        assertArrayEquals(large, arrived.last())
        assertEquals(listOf("5-9"), kept)
        assertTrue(own.asked.isEmpty())
    }

    @Test fun `the phone paints by itself when the computer can't, or fails`() = runBlocking {
        for (easel in listOf(Paints(can = false) { error("Never asked") }, Paints { throw PartFailure("The card is full.") }, Paints { })) {
            val own = Own()
            paired(Net(studio(easel))).painter(own, { _, _ -> }, { error("Nothing to keep") }).paint("5-9", "a fox", 3) { }
            assertEquals(listOf("a fox"), own.asked)
        }
        val alone = paired(Net(studio(Paints { throw PartFailure("The card is full.") }))).painter(Own(can = false), { _, _ -> }, { })
        assertEquals("The card is full.", assertThrows(PartFailure::class.java) { runBlocking { alone.paint("5-9", "a fox", 3) { } } }.message)
        val older = paired(Net(computer(Talker("PC")))).painter(Own(can = false), { _, _ -> }, { })
        assertEquals("An older PC can't", "I need a download first.", older.unable())
    }

    @Test fun `the computer looks at the wish itself`() = runBlocking {
        val easel = Paints { it(byteArrayOf(1)) }
        val painter = paired(Net(studio(easel))).painter(Own(can = false), { _, _ -> }, { })
        assertEquals(DECENT, assertThrows(PartFailure::class.java) { runBlocking { painter.paint("5-9", "a naked woman", 3) { } } }.message)
        assertTrue(easel.asked.isEmpty())
    }

    @Test fun `stopping an image on the phone stops the computer, and keeps what there is`() = runBlocking {
        val stopped = CompletableDeferred<Unit>(); val here = CompletableDeferred<Unit>()
        val easel = Paints { show -> show(byteArrayOf(1)); try { awaitCancellation() } finally { stopped.complete(Unit) } }
        val kept = CopyOnWriteArrayList<String>()
        val painter = paired(Net(studio(easel))).painter(Own(), { _, _ -> }, { kept += it })
        val job = launch(Dispatchers.Default) { painter.paint("5-9", "a fox", 3) { here.complete(Unit) } }
        withTimeout(5_000) { here.await() }
        job.cancel()
        withTimeout(10_000) { stopped.await(); job.join() }
        assertEquals(listOf("5-9"), kept)
    }

    @Test fun `without the computer the phone answers by itself`() = runBlocking {
        val net = Net(computer(Talker("PC"))).apply { plugged = false }
        val phone = phone(net, Slip(PairedComputer("home", "Study PC")))
        scope.launch { phone.keep() }
        assertEquals("Phone says hello", phone.brain(Talker("Phone")).reply(question()).toList().joinToString(""))
        assertEquals(Pc.Away("Study PC"), phone.state.value)
    }

    @Test fun `a connection that breaks before the first word goes unnoticed`() = runBlocking {
        lateinit var net: Net
        net = Net(computer(Talker("PC") { net.pull(); awaitCancellation() }))
        val phone = paired(net)
        assertEquals("Phone says hello", phone.brain(Talker("Phone")).reply(question()).toList().joinToString(""))
        withTimeout(5_000) { phone.state.first { it is Pc.Away } }
        Unit
    }

    @Test fun `the phone carries on where the computer stopped`() = runBlocking {
        val own = Talker("Phone") { it("and blue.") }
        val heard = CompletableDeferred<Unit>()
        val net = Net(computer(Talker("PC") { it("It is red "); heard.await(); awaitCancellation() }))
        val said = StringBuilder()
        paired(net).brain(own).reply(question()).collect { said.append(it); if (said.endsWith("red ")) { heard.complete(Unit); net.pull() } }
        assertEquals("It is red and blue.", said.toString())
        assertEquals("It is red ", own.asked.single().history.single().reply)
    }

    @Test fun `half an answer for the app itself is thrown away`() = runBlocking {
        lateinit var net: Net
        net = Net(computer(Talker("PC") { it("{\"half"); net.pull(); awaitCancellation() }))
        assertEquals("Phone says hello", paired(net).brain(Talker("Phone")).reply(question(aside = true)).toList().joinToString(""))
    }

    @Test fun `half a picture is a failure in plain words`() {
        val net = Net(computer(Talker("PC") { it("<half"); awaitCancellation() }))
        assertThrows(PartFailure::class.java) { runBlocking { paired(net).brain(Talker("Phone")).reply(question(drawing = true)).collect { net.pull() } } }
    }

    @Test fun `stopping the phone stops the computer`() = runBlocking {
        val stopped = CompletableDeferred<Unit>()
        val net = Net(computer(Talker("PC") { try { it("One "); awaitCancellation() } finally { stopped.complete(Unit) } }))
        assertEquals(listOf("One "), paired(net).brain(Talker("Phone")).reply(question()).take(1).toList())
        withTimeout(5_000) { stopped.await() }
    }

    @Test fun `a photo stays on the phone when the computer's model is blind`() = runBlocking {
        val net = Net(computer(Talker("PC"), Thinker("LFM", true, false)))
        assertEquals("Phone says hello", paired(net).brain(Talker("Phone")).reply(question(ByteArray(3))).toList().joinToString(""))
    }

    @Test fun `a failure on the computer before the first word goes to the phone`() = runBlocking {
        val net = Net(computer(Talker("PC") { throw PartFailure("Out of memory") }))
        assertEquals("Phone says hello", paired(net).brain(Talker("Phone")).reply(question()).toList().joinToString(""))
    }

    @Test fun `a code works for one phone, for ten minutes, and not after five wrong tries`() {
        var time = 0L
        val desk = PairingDesk { time }
        assertFalse(desk.admits(null))
        val first = desk.open("home")
        assertEquals(first, PairingCode.read(" $first\n"))
        assertFalse(desk.admits("wrong"))
        assertTrue(desk.admits(first.secret))
        assertFalse(desk.admits(first.secret))
        val second = desk.open("home")
        time += PairingDesk.GOOD_MS
        assertFalse(desk.admits(second.secret))
        val third = desk.open("home")
        repeat(5) { assertFalse(desk.admits("wrong")) }
        assertFalse(desk.admits(third.secret))
        assertThrows(PartFailure::class.java) { PairingCode.read("https://example.com") }
    }

    @Test fun `a phone that was never let in gets nothing`() = runBlocking {
        val pc = Talker("PC")
        val phone = phone(Net(computer(pc), "stranger"), Slip(PairedComputer("home", "Study PC")))
        scope.launch { phone.keep() }
        withTimeout(5_000) { phone.state.first { it is Pc.Stranger } }
        assertEquals("Phone says hello", phone.brain(Talker("Phone")).reply(question()).toList().joinToString(""))
        assertTrue(pc.asked.isEmpty())
        assertNull(book.phones.firstOrNull())
    }

    @Test fun `a used code is refused in plain words`() {
        val net = Net(computer(Talker("PC")))
        val code = desk.open("home").toString()
        runBlocking { phone(net).pair(code) }
        val failure = assertThrows(PartFailure::class.java) { runBlocking { phone(net).pair(code) } }
        assertTrue(failure.message!!.contains("no longer good"))
    }

    @Test fun `the phone finds the computer again by itself`() = runBlocking {
        val net = Net(computer(Talker("PC")))
        val phone = paired(net)
        net.plugged = false
        phone.look()
        withTimeout(5_000) { phone.state.first { it is Pc.Away } }
        net.plugged = true
        withTimeout(5_000) { phone.state.first { it is Pc.Here && it.model != null } }
        Unit
    }
}
