package dev.jarvis.astra63.core.sharing

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.Topic
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.notes.LinkedNotes
import dev.jarvis.astra63.core.notes.pathOf
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Proxy
import java.net.URI
import java.net.URL
import java.nio.ByteBuffer
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.concurrent.TimeUnit
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** The phone and the PC against the real server in `shared-memory/`, which needs Node and `npm ci` there. Every memory here is made up. */
open class TwoDevicesTest {
    /** Whether the phone may hand its main copy over to the server. */
    protected open val moves = true
    private val folder = File.createTempFile("devices", "").also { it.delete(); it.mkdirs() }
    private lateinit var server: Process
    private var port = 0
    private var now = 1_766_000_000_000L
    private val clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: java.time.ZoneId?) = this
        override fun instant(): Instant = Instant.ofEpochMilli(++now)
    }

    /** Requests fail before they are sent, or after the server has done them. */
    private var cutBefore = 0
    private var cutAfter = 0

    private fun open(url: URL): HttpURLConnection {
        val real = URI("$url".replace("https://example.com", "http://127.0.0.1:$port")).toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection
        if (cutBefore == 0 && cutAfter == 0) return real
        return object : HttpURLConnection(url) {
            override fun connect() = Unit
            override fun disconnect() = real.disconnect()
            override fun usingProxy() = false
            override fun setRequestProperty(key: String, value: String) = real.setRequestProperty(key, value)
            override fun getOutputStream(): ByteArrayOutputStream = object : ByteArrayOutputStream() {
                override fun close() {
                    if (cutBefore > 0 && --cutBefore == 0) throw IOException("No network")
                    real.requestMethod = "POST"
                    real.doOutput = true
                    real.outputStream.use { it.write(toByteArray()) }
                }
            }
            override fun getResponseCode() = real.responseCode.also { if (cutAfter > 0 && --cutAfter == 0) throw IOException("No network") }
            override fun getInputStream() = ByteArrayInputStream(real.inputStream.readBytes())
        }
    }

    private inner class Device(val name: String) {
        val forgotten = mutableListOf<String?>()
        var files = 0
        var pictures = emptyList<Picture>()
        val drawn = mutableListOf<String>()
        lateinit var memory: LongTermMemory
        lateinit var notes: LinkedNotes
        var state: String? = null
        val store = object : SharingStore {
            override fun read() = state
            override fun write(state: String) { this@Device.state = state }
        }
        lateinit var phone: Sharing
        lateinit var pc: OnPc

        init { start() }

        /** Opens it with empty databases, as after everything on it was lost. What it knows about the server stays. */
        fun start() {
            files++
            memory = LongTermMemory({ JdbcSql(File(folder, "$name$files.memory")) }, clock, onForgotten = { words -> if (words == null) forgotten += null else forgotten += words })
            notes = LinkedNotes({ JdbcSql(File(folder, "$name$files.notes")) }, { memory.search("", 100_000) }, clock)
            phone = Sharing(notes, store, memory, open = ::open, pictures = object : Pictures {
                override suspend fun all(map: dev.jarvis.astra63.core.NoteMap) = pictures
                override suspend fun page(picture: Picture, number: Int) = byteArrayOf(-1, -40, -1, number.toByte()).also { drawn += "${picture.id} $number" }
            })
            pc = OnPc(memory, notes, store, ::open)
        }

        suspend fun remember(text: String) = memory.command("Remember that $text")
        suspend fun facts() = memory.search("", 1_000).map { it.text }.sorted()
        suspend fun texts() = notes.map().notes.filterNot { it.fact }.map { it.text }.sorted()
        suspend fun all() = notes.map().let { map ->
            val words = map.notes.associate { it.id to it.text }
            Triple(map.notes.map { it.copy() }.sortedBy(Note::id), map.links.map { setOf(it.first, it.second) }.toSet(), map.topics.map { topic -> topic.name to topic.members.map(words::get) })
        }
        suspend fun id(text: String) = notes.map().notes.single { it.text == text }.id
        suspend fun forget(text: String) = memory.delete(memory.search("", 1_000).single { it.text == text }.id)
    }

    private lateinit var phone: Device
    private lateinit var pc: Device

    private val place = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "shared-memory") }.first { it.isDirectory }

    private fun startServer() {
        startServer(moves)
    }

    private fun startServer(moves: Boolean) {
        server = ProcessBuilder(listOfNotNull("node", "test/serve.js", "$folder/server.db", "before".takeUnless { moves })).directory(place).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        port = server.inputStream.bufferedReader().readLine().toInt()
    }

    @Before fun start() {
        assumeTrue("Run npm ci in shared-memory first", File(place, "node_modules").isDirectory)
        startServer()
        phone = Device("phone")
        pc = Device("pc")
    }

    @After fun stop() = runBlocking {
        if (::server.isInitialized) server.destroy().also { server.waitFor(5, TimeUnit.SECONDS) }
        for (device in listOfNotNull(if (::phone.isInitialized) phone else null, if (::pc.isInitialized) pc else null)) {
            device.memory.close()
            device.notes.close()
        }
        folder.deleteRecursively()
        Unit
    }

    private suspend fun connect() {
        phone.phone.start("https://example.com")
        phone.phone.letPcIn { address, key -> pc.pc.join(address, key) }
        meet()
    }

    private suspend fun meet() {
        for (time in 1..3) {
            pc.pc.sync()
            phone.phone.sync()
        }
        pc.pc.sync()
        assertEquals(phone.all(), pc.all())
    }

    private suspend fun both(facts: List<String>? = null, notes: List<String>? = null) = listOf(phone, pc).forEach { device ->
        facts?.let { assertEquals(device.name, it.sorted(), device.facts()) }
        notes?.let { assertEquals(device.name, it.sorted(), device.texts()) }
    }

    @Test fun firstMeetingBringsBothTogether() = runBlocking {
        phone.remember("I like tea")
        phone.remember("my sister is called Priya")
        val cake = phone.notes.add("Cake with lemon")
        phone.notes.link(cake, phone.id("I like tea"))
        pc.remember("I like tea")
        pc.remember("I work at a museum")
        val plan = pc.notes.add("Plan for the museum", "Plan")
        pc.notes.add("Cake with lemon")
        pc.notes.link(plan, pc.id("I like tea"))
        connect()
        both(phone.facts().also { assertEquals(3, it.size) }, listOf("Cake with lemon", "Plan for the museum"))
        val links = pc.all().second
        assertEquals("The PC's link leads to the phone's copy of the same memory", setOf(setOf(cake, phone.id("I like tea")), setOf(plan, phone.id("I like tea"))), links)
        assertEquals("Plan", phone.notes.map().notes.single { it.id == plan }.title)
        assertFalse("The key is only on the PC", Regex("\"key\":\"([^\"]+)").find(pc.state!!)!!.groupValues[1] in phone.state!!)
    }

    @Test fun whatIsDoneOnOneReachesTheOther() = runBlocking {
        phone.remember("I like tea")
        connect()
        val note = pc.notes.add("Buy milk")
        pc.remember("I like jazz")
        pc.notes.link(note, pc.id("I like tea"))
        meet()
        both(listOf("I like jazz", "I like tea"), listOf("Buy milk"))
        assertEquals(1, phone.all().second.size)
        phone.notes.edit(note, "Buy oat milk")
        meet()
        both(notes = listOf("Buy oat milk"))
        pc.notes.unlink(note, pc.id("I like tea"))
        pc.memory.edit(pc.id("I like jazz"), "I like slow jazz")
        meet()
        both(listOf("I like slow jazz", "I like tea"))
        assertTrue(phone.all().second.isEmpty())
        phone.notes.link(note, phone.id("I like tea"))
        meet()
        assertEquals("Linked again after it was taken away on the PC", 1, pc.all().second.size)
        pc.forget("I like tea")
        phone.notes.delete(note)
        meet()
        both(listOf("I like slow jazz"), emptyList())
        assertEquals("The chat on the phone drops it too", listOf<String?>("I like tea"), phone.forgotten)
        assertFalse("Nothing is new now", pc.pc.sync())
    }

    @Test fun filesGoUpOnlyWhenAskedAndComeBackWhole() = runBlocking {
        connect()
        val files = phone.phone.files
        phone.notes.add("Lecture notes", "Lecture", dev.jarvis.astra63.core.NoteFile.PDF)
        meet()
        assertEquals("A sync uploads no file", emptyList<OwnFile>(), files.all().files)
        val bytes = Random(1).nextBytes(2_500_000)
        val told = mutableListOf<Float>()
        cutAfter = 3
        files.upload("Café plan.pdf", "application/pdf", bytes.size.toLong(), ByteArrayInputStream(bytes), "The plan") { told += it }
        assertEquals(listOf(true, 3, 1f), listOf(told == told.sorted(), told.size, told.last()))
        val kept = files.all().files.single()
        assertEquals(listOf<Any>("Café plan.pdf", "application/pdf", 2_500_000L), listOf(kept.name, kept.type, kept.size))
        val out = ByteArrayOutputStream()
        cutBefore = 2
        files.fetch(kept, out)
        assertTrue(bytes.contentEquals(out.toByteArray()))
        // Shorter than it said, as when the card is taken out.
        try {
            files.upload("Broken", "", 5_000_000, ByteArrayInputStream(bytes))
            fail()
        } catch (_: PartFailure) {
        }
        assertEquals(listOf(kept), files.all().files)
        meet()
        files.delete(kept)
        assertEquals(OwnFiles(emptyList(), 0, 3_000_000_000, 100_000_000), files.all())
        phone.phone.stop()
        assertFalse(files.isOn)
    }

    @Test fun offlineChangesToTheSameThingLoseNothing() = runBlocking {
        for (text in listOf("One", "Two", "Three", "Four")) phone.notes.add(text)
        phone.remember("I like tea")
        phone.remember("I like jazz")
        connect()
        // Neither hears of the other until both are done.
        pc.notes.edit(pc.id("One"), "One, from the PC")
        phone.notes.edit(phone.id("One"), "One, from the phone")
        phone.notes.edit(phone.id("Two"), "Two, from the phone")
        pc.notes.edit(pc.id("Two"), "Two, from the PC")
        phone.notes.delete(phone.id("Three"))
        pc.notes.edit(pc.id("Three"), "Three, rewritten on the PC")
        pc.notes.delete(pc.id("Four"))
        phone.notes.edit(phone.id("Four"), "Four, rewritten on the phone")
        phone.memory.edit(phone.id("I like tea"), "I like green tea")
        pc.forget("I like tea")
        pc.memory.edit(pc.id("I like jazz"), "I like slow jazz")
        phone.forget("I like jazz")
        meet()
        both(emptyList(), listOf("One, from the PC", "One, from the phone", "Two, from the PC", "Two, from the phone", "Three, rewritten on the PC", "Four, rewritten on the phone"))
        meet()
        assertEquals("And nothing is kept twice", 6, pc.texts().size)
    }

    @Test fun aLostMemoryIsFilledAgainFromTheOther() = runBlocking {
        phone.remember("I like tea")
        val note = phone.notes.add("Buy milk")
        phone.notes.link(note, phone.id("I like tea"))
        connect()
        val before = phone.all()
        phone.start()
        phone.phone.sync()
        meet()
        assertEquals(before, phone.all())
        pc.start()
        meet()
        assertEquals(before, pc.all())
        pc.state = null
        phone.phone.letPcIn { address, key -> pc.pc.join(address, key) }
        meet()
        assertEquals(before, pc.all())
        assertTrue(phone.forgotten.isEmpty() && pc.forgotten.isEmpty())
    }

    /** Jarvis was deleted from the phone and installed again, and Android put back a copy that is older than what the server has. */
    @Test fun aPhoneThatIsSetUpAnewGoesOnWhereItWas() = runBlocking {
        phone.remember("I like tea")
        phone.remember("I like jazz")
        val milk = phone.notes.add("Buy milk")
        val rates = phone.notes.add("Interest rates rose in 1979")
        phone.notes.link(milk, phone.id("I like tea"))
        val module = phone.notes.addShelf("Macroeconomics", phone.notes.map().shelves.single { it.name == "Education" }.id)
        phone.notes.renameShelf(phone.notes.map().shelves.single { it.kind == ShelfKind.PEOPLE }.id, "People")
        connect()
        val key = phone.phone.allow("Claude", mayAdd = true)
        val old = phone.notes.map() to phone.memory.search("", 100)
        val copy = phone.phone.copy()!!
        assertEquals("The key of another AI is nowhere", false, key in copy)
        // All of this came after the copy.
        phone.notes.edit(milk, "Buy oat milk")
        phone.notes.unlink(milk, phone.id("I like tea"))
        phone.forget("I like jazz")
        phone.remember("I work at a museum")
        phone.notes.link(milk, rates)
        phone.notes.restoreShelves(listOf(dev.jarvis.astra63.core.Shelf(module, "Macroeconomics", members = listOf(rates), byHand = setOf(rates))))
        meet()
        val before = phone.all()
        useWith(key, "remember", """{"text":"Added while the phone was away"}""")
        pc.notes.add("Written on the PC meanwhile")
        pc.pc.sync()

        phone.state = null
        phone.start()
        phone.memory.restore(old.second)
        phone.notes.restore(old.first.notes, old.first.links, old.first.made)
        phone.notes.restoreShelves(old.first.shelves)
        phone.phone.goOn(copy)
        cutBefore = 1
        failure { phone.phone.sync() }
        phone.phone.sync()
        meet()
        assertEquals(listOf("Added while the phone was away", "Buy oat milk", "Interest rates rose in 1979", "Written on the PC meanwhile"), phone.texts())
        assertEquals(listOf("I like tea", "I work at a museum"), phone.facts())
        assertEquals(before.second, phone.all().second)
        val shelves = phone.notes.map().shelves
        assertEquals("Education › Macroeconomics", shelves.pathOf(shelves.single { rates in it.members }))
        assertEquals(listOf("People"), shelves.filter { it.kind == ShelfKind.PEOPLE && it.parent == null }.map { it.name })
        assertTrue("The other AI needs no new key", "oat milk" in useWith(key, "search_memory", """{"query":"oat milk"}"""))

        // Without any copy but the key, everything comes from the server.
        phone.state = null
        phone.start()
        phone.phone.goOn(copy)
        meet()
        assertEquals(before.second, phone.all().second)
        assertEquals(4, phone.texts().size)
        assertEquals(2, phone.facts().size)
    }

    @Test fun aPhoneWithAnotherKeyDeletesNothingUnasked() = runBlocking {
        phone.remember("I like tea")
        connect()
        // The server is told the new phone's code by its owner. Here a new one is started on the same database.
        server.destroy()
        server.waitFor(5, TimeUnit.SECONDS)
        startServer()
        phone.state = null
        phone.start()
        phone.remember("I am new")
        if (moves) {
            for (afresh in listOf(false, true)) assertTrue("Connect a phone" in failure { phone.phone.start("https://example.com", afresh) })
            assertFalse(phone.phone.isOn)
            meetAgain()
            return@runBlocking
        }
        assertTrue("still holds" in failure { phone.phone.start("https://example.com") }.orEmpty())
        assertFalse(phone.phone.isOn)
        phone.phone.start("https://example.com", afresh = true)
        assertTrue(phone.phone.isOn)
        assertEquals(listOf("I am new"), phone.facts())
    }

    @Test fun deletingEverythingReachesTheOtherButNotWhatIsNew() = runBlocking {
        phone.remember("I like tea")
        phone.notes.add("Buy milk")
        connect()
        pc.notes.add("Written while the phone was away")
        phone.memory.deleteAll()
        phone.notes.deleteAll()
        meet()
        both(emptyList(), listOf("Written while the phone was away"))
        assertEquals("Forgotten things don't come back when the PC is connected anew", Unit, phone.phone.letPcIn { address, key -> pc.pc.join(address, key) })
        meet()
        both(emptyList(), listOf("Written while the phone was away"))
    }

    @Test fun whatWasForgottenWhileApartStaysForgotten() = runBlocking {
        phone.remember("I like tea")
        phone.remember("I like jazz")
        connect()
        phone.phone.shutPcOut()
        assertEquals("Your phone no longer shares its memory with this PC.", failure { pc.pc.sync() })
        assertFalse(pc.pc.isOn)
        assertEquals(listOf("I like jazz", "I like tea"), pc.facts())
        assertFalse(pc.pc.sync())
        phone.forget("I like tea")
        pc.remember("I like rain")
        pc.state = null
        phone.phone.letPcIn { address, key -> pc.pc.join(address, key) }
        meet()
        both(listOf("I like jazz", "I like rain"))
        phone.phone.stop()
        if (moves) pc.pc.sync() else failure { pc.pc.sync() }
        assertEquals("Stopping leaves both as they are", phone.facts(), pc.facts())
    }

    @Test fun somethingNewerAboutTheSameTakesItsPlaceOnBoth() = runBlocking {
        phone.remember("my name is Robin")
        connect()
        pc.remember("my name is Alex")
        meet()
        both(listOf("My name is Alex").let { phone.facts() })
        assertEquals(1, phone.facts().size)
        assertTrue("Alex" in phone.facts().single())
    }

    @Test fun topicsAndOtherAisReachThePc() = runBlocking {
        val cake = phone.notes.add("Cake with lemon")
        val party = phone.notes.add("Party on Friday")
        phone.notes.link(cake, party)
        phone.notes.group(listOf(Topic("t", "Party", "A party with cake.", listOf(cake, party))))
        connect()
        assertEquals(listOf("Party" to listOf<String?>("Cake with lemon", "Party on Friday")), pc.all().third)
        phone.notes.restore(listOf(Note("x", "Balloons", 5, 5, from = "Claude"), Note("y", "Written by him", 6, 6, byJarvis = true)), listOf("x" to cake), setOf("x" to cake))
        meet()
        assertEquals("Claude", pc.notes.map().notes.single { it.id == "x" }.from)
        assertTrue(pc.notes.map().notes.single { it.id == "y" }.byJarvis)
        assertEquals(1, pc.notes.map().made.size)
    }

    /** Another AI uses the memory. */
    private fun useWith(key: String, name: String, given: String): String {
        val asked = URI("http://127.0.0.1:$port/mcp").toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection
        asked.requestMethod = "POST"
        asked.doOutput = true
        asked.setRequestProperty("Authorization", "Bearer $key")
        asked.outputStream.use { it.write("""{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"$name","arguments":$given}}""".toByteArray()) }
        return asked.inputStream.readBytes().toString(Charsets.UTF_8)
    }

    @Test fun anAiSortsAndThePhoneHasTheSame() = runBlocking {
        phone.remember("I like tea")
        val rates = phone.notes.add("Interest rates rose in 1979")
        val app = phone.notes.add("The app needs a login page")
        phone.notes.command("add a module called Macroeconomics")
        connect()
        val key = phone.phone.allow("Claude", mayAdd = true)
        fun use(name: String, given: String) = useWith(key, name, given)
        suspend fun where(id: String) = phone.notes.map().let { map -> map.shelves.filter { id in it.members }.map { map.shelves.pathOf(it) } }
        assertTrue(use("list_categories", "{}").let { "Macroeconomics" in it && "\\\"notSorted\\\": 3" in it })
        assertTrue("Sorted" in use("sort_memories", """{"moves":[{"ids":["$rates"],"to":"Education › Macroeconomics › Interest rates"},{"ids":["$app"],"to":"projects"}]}"""))
        assertTrue("Made" in use("change_category", """{"action":"make","name":"Drinks"}"""))
        assertTrue("Sorted" in use("sort_memories", """{"moves":[{"ids":["${phone.id("I like tea")}"],"to":"Drinks"}]}"""))
        val before = use("list_categories", "{}")
        phone.phone.sync()
        assertEquals(listOf("Education › Macroeconomics › Interest rates"), where(rates))
        assertEquals(listOf("Projects I’m currently pursuing"), where(app))
        assertEquals(listOf("Drinks"), where(phone.id("I like tea")))
        assertEquals("Claude sorted 3 of your memories and changed your categories, as you asked it to.", phone.phone.news())
        if (!moves) assertTrue("\\\"changesToCategories\\\": 0" in use("memory_status", "{}"))
        assertEquals("The phone has what the AI saw", before, use("list_categories", "{}"))
        // The owner's own changes reach the AI too.
        phone.notes.command("rename the Drinks category to Tea and coffee")
        phone.phone.sync()
        assertTrue("Tea and coffee" in use("list_categories", "{}"))
        meet()
    }

    @Test fun anAiAsksThePhoneDecidesAndThePcHearsOfIt() = runBlocking {
        phone.remember("I like tea")
        val cake = phone.notes.add("Cake with lemon")
        connect()
        val key = phone.phone.allow("Claude", mayAdd = true)
        fun use(name: String, given: String) = useWith(key, name, given)
        assertTrue((if (moves) "Forgotten: 1" else "1 to forget") in use("forget_memories", """{"ids":["${phone.id("I like tea")}"]}"""))
        assertTrue((if (moves) "It says now" else "Passed on") in use("edit_memory", """{"id":"$cake","find":"lemon","with":"plums"}"""))
        both(listOf("I like tea"), listOf("Cake with lemon"))
        phone.phone.sync()
        assertTrue("The AI sees it at once", "Cake with plums" in use("recent_memories", "{}"))
        meet()
        both(emptyList(), listOf("Cake with plums"))
        assertTrue(phone.phone.asked().isEmpty())
        assertTrue((if (moves) "\\\"waitingForTheOwnersYes\\\": 0" else "\\\"requestsForTheOwner\\\": 0") in use("memory_status", "{}"))
        assertFalse("tea" in use("recent_memories", "{}"))
    }

    /** Whatever happens in whatever order, and wherever the connection breaks, both end up the same and no note is lost. */
    @Test fun anyOrderEndsTheSame() = runBlocking {
        connect()
        val random = Random(7)
        var count = 0
        val wanted = HashSet<String>()
        for (step in 1..260) {
            val device = if (random.nextBoolean()) phone else pc
            val map = device.notes.map()
            val some = map.notes.randomOrNull(random)
            when (random.nextInt(15)) {
                0, 1, 2 -> "Note ${++count}".let { device.notes.add(it); wanted += it }
                3 -> device.remember("box ${++count} is blue")
                4, 5 -> if (some != null) {
                    val text = if (some.fact) "Box ${++count} is red" else "Note ${++count}"
                    if (some.fact) device.memory.edit(some.id, text) else { device.notes.edit(some.id, text); wanted -= some.text; wanted += text }
                }
                6 -> if (some != null && random.nextInt(3) == 0) { if (some.fact) device.memory.delete(some.id) else { device.notes.delete(some.id); wanted -= some.text } }
                7 -> map.notes.randomOrNull(random)?.let { other -> if (some != null && some.id != other.id) device.notes.link(some.id, other.id) }
                8 -> map.links.randomOrNull(random)?.let { device.notes.unlink(it.first, it.second) }
                9, 10 -> if (some != null && !some.fact && random.nextBoolean()) {
                    // The same one on both, before either has heard of the other.
                    for (one in listOf(phone, pc)) if (one.notes.map().notes.any { it.id == some.id && it.text == some.text }) "Note ${++count}".let { one.notes.edit(some.id, it); wanted -= some.text; wanted += it }
                }
                else -> {
                    when (random.nextInt(4)) { 0 -> cutBefore = 1 + random.nextInt(3); 1 -> cutAfter = 1 + random.nextInt(3) }
                    try {
                        if (device === phone) phone.phone.sync() else pc.pc.sync()
                    } catch (_: PartFailure) {
                    }
                    cutBefore = 0
                    cutAfter = 0
                }
            }
        }
        meet()
        val lost = wanted - phone.texts().toSet()
        assertEquals("Lost", emptySet<String>(), lost)
        assertEquals("Twice", phone.texts().toSet().size, phone.texts().size)
    }

    private suspend fun failure(work: suspend () -> Unit): String = try {
        work()
        fail("This should have failed")
        ""
    } catch (failure: PartFailure) {
        failure.message.orEmpty()
    }

    @Test fun `the real server asks for each picture once, also after a sync that was cut off`() = runBlocking {
        phone.phone.start("https://example.com")
        phone.pictures = listOf(Picture("slides", "1", 2), Picture("photo", "1", 1))
        phone.phone.sync()
        assertEquals(listOf("slides 0", "slides 1", "photo 0"), phone.drawn)
        phone.phone.sync()
        phone.pictures = phone.pictures.drop(1) + Picture("new", "1", 1)
        cutBefore = 4
        phone.phone.sync()
        cutBefore = 0
        phone.phone.sync()
        assertTrue("${phone.drawn}", phone.drawn.drop(3).all { it == "new 0" } && phone.drawn.size in 4..5)
        val before = phone.drawn.size
        phone.phone.sync()
        assertEquals(before, phone.drawn.size)
    }

    // ---- What the owner does on the server's own page ----

    /** The page in a browser, with an authenticator app beside it. */
    private inner class Page(private val key: String) {
        private var pass: String? = null
        private val secret: String

        init {
            secret = tell(mapOf("do" to "look"))["secret"] as String
            tell(mapOf("do" to "protect", "secret" to secret, "code" to codeAt(secret, System.currentTimeMillis() / 30_000)))
        }

        /** Each code works once, so this is the next one, which the server takes already. */
        fun newPhone() = "https://example.com/#" + does("letPhoneIn", "code" to codeAt(secret, System.currentTimeMillis() / 30_000 + 1))["key"]

        private fun codeAt(secret: String, step: Long): String {
            val bits = secret.map { "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567".indexOf(it).toString(2).padStart(5, '0') }.joinToString("")
            val bytes = bits.chunked(8).filter { it.length == 8 }.map { it.toInt(2).toByte() }.toByteArray()
            val sum = Mac.getInstance("HmacSHA1").apply { init(SecretKeySpec(bytes, "HmacSHA1")) }.doFinal(ByteBuffer.allocate(8).putLong(step).array())
            return ((ByteBuffer.wrap(sum).getInt(sum[19].toInt() and 15) and 0x7fffffff) % 1_000_000).toString().padStart(6, '0')
        }

        private fun tell(what: Map<String, Any?>): Map<*, *> {
            val here = URI("http://127.0.0.1:$port/brain").toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection
            here.requestMethod = "POST"
            here.doOutput = true
            here.setRequestProperty("Authorization", "Bearer $key")
            pass?.let { here.setRequestProperty("X-Pass", it) }
            here.outputStream.use { it.write(gson.toJson(what).toByteArray()) }
            assertEquals("$what", 200, here.responseCode)
            return gson.fromJson(here.inputStream.bufferedReader().readText(), Map::class.java).also { (it["pass"] as? String)?.let { new -> pass = new } }
        }

        fun does(name: String, vararg given: Pair<String, Any?>) = tell(mapOf("do" to "control", "name" to name, "given" to mapOf(*given)))["result"] as Map<*, *>
        fun list(name: String) = (does("look")[name] as List<*>).map { it as Map<*, *> }
    }

    private suspend fun page(): Page {
        phone.phone.start("https://example.com")
        return Page(phone.phone.allow("Brain page", mayAdd = false)).also { phone.phone.sync() }
    }

    @Test fun thePhoneDoesWhatTheOwnerDidOnThePage() = runBlocking {
        phone.remember("I like tea")
        val cake = phone.notes.add("Cake with lemon", "Cake")
        phone.notes.add("Old plan")
        val page = page()
        val shed = page.does("add", "text" to "Paint the shed", "title" to "Shed")["id"] as String
        page.does("edit", "id" to cake, "text" to "Cake with carrots", "title" to "Best cake")
        page.does("edit", "id" to cake, "text" to "Cake with plums", "title" to "Best cake")
        page.does("edit", "id" to phone.id("I like tea"), "text" to "I like coffee")
        page.does("forget", "ids" to listOf(phone.id("Old plan")))
        page.does("link", "add" to listOf(listOf(shed, cake)))
        val garden = page.does("makeShelf", "name" to "Garden")["id"] as String
        page.does("sort", "id" to shed, "shelves" to listOf(garden))
        phone.phone.sync()
        assertEquals(listOf("I like coffee"), phone.facts())
        assertEquals("Neither wording is kept twice", listOf("Cake with plums", "Paint the shed"), phone.texts())
        val map = phone.notes.map()
        assertEquals("Best cake", map.notes.single { it.id == cake }.title)
        assertEquals(setOf(setOf(shed, cake)), phone.all().second)
        assertEquals(listOf(shed), map.shelves.single { it.name == "Garden" }.members)
        assertEquals("The owner needn't be told what they did", null, phone.phone.news())
        phone.phone.sync()
        val waits = (page.does("look")["status"] as Map<*, *>)["waitingForThePhone"] as Map<*, *>?
        if (waits != null) assertEquals("Nothing is left waiting", listOf(0.0, 0.0), listOf(waits["changesFromThePc"], waits["changesToCategories"]))

        for (one in page.list("past").filter { it["what"] == "deleted" }) page.does("putBack", "id" to one["id"])
        phone.phone.sync()
        assertEquals(listOf("Cake with plums", "Old plan", "Paint the shed"), phone.texts())
    }

    @Test fun aNoteThatChangedOnThePhoneTooIsKeptInBothWordings() = runBlocking {
        val cake = phone.notes.add("Cake with lemon")
        val page = page()
        phone.notes.edit(cake, "Cake with nuts")
        page.does("edit", "id" to cake, "text" to "Cake with plums")
        phone.phone.sync()
        assertEquals(listOf("Cake with nuts", "Cake with plums"), phone.texts())
    }

    @Test fun thePhoneTakesOverWhoWasLetInOnThePage() = runBlocking {
        val page = page()
        phone.phone.allow("Claude", mayAdd = true)
        phone.phone.allow("Reader", mayAdd = false)
        val key = page.does("letIn", "name" to "ChatGPT", "mayAdd" to true)["key"] as String
        val ids = page.list("guests").associate { it["name"] to it["id"] }
        page.does("sendAway", "id" to ids["Claude"])
        page.does("allow", "id" to ids["Reader"], "mayAdd" to true)
        val added = URI("http://127.0.0.1:$port/mcp").toURL().openConnection(Proxy.NO_PROXY) as HttpURLConnection
        added.requestMethod = "POST"
        added.doOutput = true
        added.setRequestProperty("Authorization", "Bearer $key")
        added.outputStream.use { it.write("""{"jsonrpc":"2.0","id":1,"method":"tools/call","params":{"name":"remember","arguments":{"text":"The boat is blue"}}}""".toByteArray()) }
        assertEquals(200, added.responseCode)
        assertTrue(added.inputStream.bufferedReader().readText().let { "isError\":true" !in it })
        phone.phone.sync()
        assertEquals("What the new one added before the phone knew it isn't lost", listOf("The boat is blue"), phone.texts())
        assertEquals(listOf("Brain page" to false, "ChatGPT" to true, "Reader" to true), phone.phone.guests.map { it.name to it.mayAdd }.sortedBy { it.first })
        phone.phone.cancel(phone.phone.guests.single { it.name == "ChatGPT" })
        phone.phone.sync()
        assertEquals("The phone has the last word again", listOf("Brain page", "Reader"), page.list("guests").map { it["name"] })
    }

    @Test fun whatIsDoneOnThePageReachesThePc() = runBlocking {
        phone.remember("I like tea")
        connect()
        val page = Page(phone.phone.allow("Brain page", mayAdd = false))
        phone.phone.sync()
        page.does("add", "text" to "Paint the shed")
        page.does("forget", "ids" to listOf(phone.id("I like tea")))
        meet()
        both(emptyList(), listOf("Paint the shed"))
    }

    // ---- How the main copy goes to the server ----

    private suspend fun Device.shelves() = notes.map().let { map ->
        val words = map.notes.associate { it.id to it.text }
        map.shelves.associate { map.shelves.pathOf(it) to it.members.mapNotNull(words::get).toSet() }.filter { (_, members) -> members.isNotEmpty() }
    }

    private suspend fun fill() {
        phone.remember("I like tea")
        phone.remember("I live in Leeds")
        val milk = phone.notes.add("Buy milk = 2 pints & <bread>'s crust")
        val rates = phone.notes.add("Interest rates rose in 1979", "Rates")
        phone.notes.link(milk, phone.id("I like tea"))
        phone.notes.putOn(rates, phone.notes.addShelf("Macroeconomics", phone.notes.map().shelves.single { it.name == "Education" }.id))
        phone.notes.putOn(milk, phone.notes.addShelf("Food", null))
        phone.notes.group(listOf(Topic("t", "Kitchen", "What is drunk.", listOf(milk, phone.id("I like tea")))))
        phone.notes.delete(phone.notes.add("Never mind"))
    }

    private suspend fun restartServer(moves: Boolean) {
        server.destroy()
        server.waitFor(5, TimeUnit.SECONDS)
        startServer(moves)
        // It knows the first phone that comes as the owner's.
        cutBefore = 0
        cutAfter = 0
        if (::phone.isInitialized && phone.phone.isOn) phone.phone.sync()
    }

    @Test fun theMainCopyMovesOnceTheServerIsNewEnough() = runBlocking {
        fill()
        restartServer(moves = false)
        connect()
        val before = Triple(phone.all(), phone.shelves(), phone.notes.map())
        assertFalse(phone.phone.follows)
        restartServer(moves = true)
        phone.phone.sync()
        assertTrue(phone.phone.follows)
        assertEquals(before, Triple(phone.all(), phone.shelves(), phone.notes.map()))
        meet()
        assertEquals(before.first, pc.all())
        pc.remember("I like jazz")
        phone.notes.delete(phone.id("Interest rates rose in 1979"))
        meet()
        both(listOf("I like jazz", "I like tea", "I live in Leeds"), listOf("Buy milk = 2 pints & <bread>'s crust"))
    }

    @Test fun whereverTheMoveIsCutOffNothingIsLost() = runBlocking {
        assumeTrue(moves)
        fill()
        val before = phone.all() to phone.shelves()
        for (after in listOf(false, true)) for (at in 1..7) {
            phone.state = null
            server.destroy()
            server.waitFor(5, TimeUnit.SECONDS)
            File("$folder/server.db").delete()
            startServer(moves = true)
            phone.phone.start("https://example.com")
            phone.phone.stop()
            server.destroy()
            server.waitFor(5, TimeUnit.SECONDS)
            folder.listFiles { file -> file.name.startsWith("server.db") }.orEmpty().forEach { it.delete() }
            startServer(moves = true)
            if (after) cutAfter = at else cutBefore = at
            try {
                phone.phone.start("https://example.com")
            } catch (_: PartFailure) {
            }
            cutBefore = 0
            cutAfter = 0
            if (!phone.phone.isOn) phone.phone.start("https://example.com")
            phone.phone.sync()
            phone.phone.sync()
            assertTrue("$after $at", phone.phone.follows)
            assertEquals("$after $at", before, phone.all() to phone.shelves())
            val other = Device("other$after$at")
            val page = Page(phone.phone.allow("Brain page", mayAdd = false))
            other.phone.start(page.newPhone())
            assertEquals("$after $at", before, other.all() to other.shelves())
        }
    }

    @Test fun anEmptyPhoneOrAnOlderAppEmptiesNothing() = runBlocking {
        assumeTrue(moves)
        fill()
        connect()
        val before = phone.all() to phone.shelves()
        // An app from before, with the same key: it thinks that it has the main copy.
        val state = gson.fromJson(phone.state, Map::class.java)
        phone.state = gson.toJson(state.filterKeys { it in setOf("key", "address", "on", "guests", "handled", "pc") })
        phone.start()
        phone.remember("I am new here")
        phone.phone.sync()
        assertTrue(phone.phone.follows)
        phone.forget("I am new here")
        phone.phone.sync()
        assertEquals(before, phone.all() to phone.shelves())
        meet()

        // A backup of long ago comes back on it, and it is connected again.
        phone.notes.edit(phone.id("Interest rates rose in 1979"), "Interest rates rose in 1981")
        phone.forget("I like tea")
        meet()
        val now = phone.all().first
        phone.state = gson.toJson(state.filterKeys { it in setOf("key", "address", "on", "guests", "handled", "pc") })
        phone.start()
        phone.memory.restore(before.first.first.filter { it.fact }.map { dev.jarvis.astra63.core.Memory(it.id, it.text, it.createdAtMs, it.updatedAtMs) })
        phone.notes.restore(before.first.first, emptyList())
        meet()
        assertEquals("What is newer on the server counts", now, phone.all().first)
    }

    private suspend fun meetAgain() {
        pc.pc.sync()
        assertEquals("The server still has everything", listOf("I like tea"), pc.facts())
    }

    @Test fun aSecondPhoneGetsEverythingAndBothGoOn() = runBlocking {
        assumeTrue(moves)
        fill()
        val page = page()
        val second = Device("second")
        second.notes.add("Only on the second phone")
        second.remember("I like tea")
        second.phone.start(page.newPhone())
        phone.phone.sync()
        second.phone.sync()
        assertEquals(phone.all(), second.all())
        assertEquals(phone.shelves(), second.shelves())
        assertEquals(2, phone.facts().size)
        assertTrue("Only on the second phone" in phone.texts())
        val food = second.notes.map().shelves.single { it.name == "Food" }.id
        second.notes.renameShelf(food, "Shopping")
        phone.notes.putOn(phone.id("Only on the second phone"), food)
        page.does("makeShelf", "name" to "Garden")
        for (time in 1..2) {
            second.phone.sync()
            phone.phone.sync()
        }
        assertEquals(phone.shelves(), second.shelves())
        assertEquals(setOf("Only on the second phone", "Buy milk = 2 pints & <bread>'s crust"), phone.shelves()["Shopping"])
        assertTrue(second.notes.map().shelves.any { it.name == "Garden" })
        second.phone.stop()
        assertFalse(second.phone.isOn)
        phone.phone.sync()
        assertEquals("Disconnecting one deletes nothing", 3, phone.texts().size)
        second.phone.start("https://example.com")
        assertTrue("With the key that it has", second.phone.follows)
        Unit
    }

    @Test fun nothingNewCostsOneQuestion() = runBlocking {
        assumeTrue(moves)
        fill()
        connect()
        phone.phone.sync()
        // The first is about news, the second about places in meaning.
        cutBefore = 3
        phone.phone.sync()
        assertEquals(1, cutBefore)
        cutBefore = 0
    }

    /** Two phones, a PC and the page change the same things, and the connection breaks now and then. */
    @Test fun manyDevicesEndTheSame() = runBlocking {
        assumeTrue(moves)
        fill()
        connect()
        val page = Page(phone.phone.allow("Brain page", mayAdd = false))
        val second = Device("second")
        second.phone.start(page.newPhone())
        val random = Random(7)
        val written = HashSet<String>()
        fun new() = "Note number ${written.size}".also { written += it }
        for (step in 1..150) {
            val device = listOf(phone, second, pc)[random.nextInt(3)]
            val some = device.notes.map().notes.filterNot { it.fact }.randomOrNull(random)
            val shelf = device.notes.map().shelves.filter { it.kind == ShelfKind.PLAIN }.randomOrNull(random)
            when (random.nextInt(10)) {
                0, 1 -> device.notes.add(new())
                2 -> some?.let { device.notes.edit(it.id, new()) }
                3 -> some?.let { device.notes.delete(it.id) }
                4 -> if (device !== pc && some != null && shelf != null) device.notes.putOn(some.id, shelf.id)
                5 -> if (device !== pc) try { device.notes.addShelf("Shelf ${random.nextInt(8)}", shelf?.id?.takeIf { random.nextBoolean() }) } catch (_: PartFailure) { }
                6 -> if (device !== pc && shelf != null && random.nextInt(3) == 0) device.notes.removeShelf(shelf.id)
                7 -> page.does("add", "text" to new())
                else -> {
                    if (random.nextInt(4) == 0) if (random.nextBoolean()) cutBefore = random.nextInt(1, 6) else cutAfter = random.nextInt(1, 6)
                    try { if (device === pc) pc.pc.sync() else device.phone.sync() } catch (_: PartFailure) { }
                    cutBefore = 0
                    cutAfter = 0
                }
            }
        }
        for (time in 1..4) {
            phone.phone.sync()
            second.phone.sync()
            pc.pc.sync()
        }
        assertEquals(phone.all(), second.all())
        assertEquals(phone.all(), pc.all())
        assertEquals(phone.shelves(), second.shelves())
        assertEquals("Twice", phone.texts().size, phone.texts().toSet().size)
        cutBefore = 3
        phone.phone.sync()
        assertEquals("Then it is quiet", 1, cutBefore)
        cutBefore = 0
    }
}

/** The same while the phone has the main copy, as with a server from before 5.0. */
class TwoDevicesBeforeTest : TwoDevicesTest() {
    override val moves = false
}
