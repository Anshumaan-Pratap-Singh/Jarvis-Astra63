package dev.jarvis.astra63.core.sharing

import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.notes.LinkedNotes
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SharingTest {
    /** Stands in for the server in `shared-memory/`, whose own tests cover what it does. */
    private inner class Server {
        val waiting = mutableListOf<JsonObject>()
        val sent = mutableListOf<JsonObject>()
        val asks = mutableListOf<Map<String, Any?>>()
        val orders = mutableListOf<Map<String, Any?>>()
        /** What of each picture has come, by its id and state. */
        val shown = mutableMapOf<String, MutableMap<Int, String>>()
        var status = 200
        var authorization: String? = null
        /** From before 0.4.7. */
        var old = false
        private val kept = LinkedHashMap<String, JsonObject>()
        /** The newest message about everything, rather than one part of it. */
        val last get() = sent.last { it.has("taken") }
        fun texts() = (if (old) last["items"].asJsonArray.map { it.asJsonObject } else last["all"].asJsonArray.map { kept.getValue(it.asJsonArray[0].asString) }).map { it["text"].asString }

        fun add(id: String, text: String, from: String = "Claude", vararg links: String) = waiting.add(
            JsonObject().apply {
                addProperty("id", id); addProperty("text", text); addProperty("source", from); addProperty("created", 5_000L)
                add("links", JsonArray().apply { links.forEach(::add) })
            },
        )

        fun answer(body: JsonObject): String {
            sent += body
            if (body.has("place")) return "{\"left\":0}"
            body["show"]?.asJsonArray?.map { it.asJsonObject }?.let { all ->
                for (one in all) shown.getOrPut("${one["id"].asString} ${one["state"].asString}") { mutableMapOf() }[one["page"].asInt] = String(java.util.Base64.getDecoder().decode(one["data"].asString))
                return "{}"
            }
            body["pictures"]?.asJsonArray?.map { it.asJsonArray }?.let { all ->
                shown.keys.retainAll(all.map { "${it[0].asString} ${it[1].asString}" }.toSet())
                return Gson().toJson(mapOf("missing" to all.filter { shown["${it[0].asString} ${it[1].asString}"]?.size != it[2].asInt }.map { it[0].asString }))
            }
            if (body.has("give")) return "{}".also { body["give"].asJsonArray.forEach { kept[it.asJsonObject["id"].asString] = it.asJsonObject } }
            if (body.has("wipe")) waiting.clear() else body["taken"]?.asJsonArray?.forEach { id -> waiting.removeAll { it["id"] == id } }
            body["answered"]?.asJsonArray?.forEach { id -> (asks + orders).filter { it["id"] == id.asString }.forEach { asks -= it; orders -= it } }
            val missing = body["all"]?.asJsonArray?.map { it.asJsonArray }.orEmpty().filter { kept[it[0].asString]?.get("hash") != it[1] }.map { it[0].asString }
            return Gson().toJson(mapOf("missing" to missing, "added" to waiting, "requests" to asks, "orders" to orders, "keys" to emptyList<Any>()))
        }

        fun open(url: URL): HttpURLConnection = object : HttpURLConnection(url) {
            private val body = ByteArrayOutputStream()
            override fun connect() = Unit
            override fun disconnect() = Unit
            override fun usingProxy() = false
            override fun setRequestProperty(key: String, value: String) { if (key == "Authorization") authorization = value }
            override fun getOutputStream() = body
            override fun getResponseCode() = when {
                status == 0 -> throw IOException("No network")
                old && !JsonParser.parseString(body.toString("UTF-8")).asJsonObject.let { it.has("items") || it.has("wipe") } -> 400
                else -> status
            }
            override fun getInputStream() = ByteArrayInputStream(answer(JsonParser.parseString(body.toString("UTF-8")).asJsonObject).toByteArray())
        }
    }

    private val file = File.createTempFile("notes", ".test").also { it.delete() }
    private var facts = listOf(Memory("fact", "I like tea", 1, 1))
    private val notes = LinkedNotes({ JdbcSql(file) }, { facts })
    private var state: String? = null
    private val store = object : SharingStore {
        override fun read() = state
        override fun write(state: String) { this@SharingTest.state = state }
    }
    private val server = Server()
    private var now = 1_800_000_000_000L
    private val sharing = Sharing(notes, store, open = server::open, clock = object : Clock() {
        override fun getZone() = ZoneOffset.UTC
        override fun withZone(zone: ZoneId) = this
        override fun instant(): Instant = Instant.ofEpochMilli(now)
    })

    private fun failure(block: suspend () -> Unit): String = try {
        runBlocking { block() }
        fail("This should have failed")
        ""
    } catch (failure: PartFailure) {
        failure.message.orEmpty()
    }

    @After fun tidyUp() = runBlocking {
        notes.close()
        file.delete()
        Unit
    }

    @Test fun sendsNothingUntilStartedAndOnlyEncrypted() = runBlocking {
        assertTrue(sharing.sync().isEmpty())
        assertTrue(server.sent.isEmpty())
        for (address in listOf("http://example.com/memory", "example.com", "https://", "https://me@example.com", "https://example.com/?a=b", "not an address")) {
            assertTrue(address, "server address" in failure { sharing.start(address) })
        }
        assertFalse(sharing.isOn)
        val code = sharing.phoneCode()
        notes.add("Buy milk")
        sharing.start("https://example.com/memory/mcp/")
        assertTrue(sharing.isOn)
        assertEquals(listOf("I like tea", "Buy milk"), server.texts())
        assertEquals("The code stays the same, and is not the key", code, sharing.phoneCode())
        assertFalse(code in server.authorization!!)
        assertEquals("https://example.com/memory/mcp", sharing.guestAddress)
        val page = URI(vercelPage(code))
        assertTrue(page.query, "env=PHONE_CODE&envDefaults={\"PHONE_CODE\":\"$code\"}&" in page.query)
    }

    private fun ask(id: String, item: String, was: String, text: String? = null, from: String = "Claude") = server.asks.add(mapOf("id" to id, "item" to item, "text" to text, "was" to hash(was), "source" to from, "created" to 5_000L))

    @Test fun doesWhatAnotherAiWasToldToDo() = runBlocking {
        val milk = notes.add("Buy milk")
        val cake = notes.add("Cake with lemon")
        val list = notes.add("Eggs\n" + "Flour and sugar\n".repeat(200))
        sharing.start("https://example.com/memory")
        sharing.allow("Claude", mayAdd = true)
        sharing.allow("Reader", mayAdd = false)
        ask("1", milk, "Buy milk")
        ask("2", cake, "Cake with lemon", "Cake with plums")
        ask("long", list, notes.map().notes.last().text, "Butter\n" + "Flour and sugar\n".repeat(200))
        ask("other words", cake, "Cake with nuts")
        ask("gone", "nowhere", "Buy milk")
        ask("secret", cake, "Cake with lemon", "My password is hunter2")
        ask("reader", milk, "Buy milk", from = "Reader")
        sharing.sync()
        assertEquals(listOf("I like tea", "Cake with plums", "Butter"), notes.map().notes.map { it.text.lines().first() })
        assertTrue("The server knows it at once", sharing.asked().isEmpty() && server.asks.isEmpty())
        assertEquals("Claude changed 2 and removed one of your memories, as you asked it to.", sharing.news())
        assertEquals("Told once", null, sharing.news())
    }

    @Test fun arrangesOnlyWhatMakesSense() = runBlocking {
        val milk = notes.add("Buy milk")
        sharing.start("https://example.com/memory")
        sharing.allow("Claude", mayAdd = true)
        sharing.allow("Reader", mayAdd = false)
        var number = 0
        fun order(op: String, shelf: String, vararg more: Pair<String, Any?>, from: String = "Claude") = server.orders.add(mapOf("id" to "o${number++}", "op" to op, "shelf" to shelf, "source" to from, "created" to 5_000L) + more)
        order("make", "food", "name" to "Food")
        order("make", "food", "name" to "Food again")
        order("make", "shop", "name" to "Shopping", "inside" to "food")
        order("put", "shop", "ids" to listOf(milk, "nowhere"))
        order("put", "nowhere", "ids" to listOf(milk))
        order("make", "secret", "name" to "My password is hunter2")
        order("remove", "food", from = "Reader")
        order("dance", "food")
        order("plan", "shop", "goal" to "Eat well", "due" to "soon")
        order("rename", "food", "name" to "Eating", from = "Your website")
        sharing.sync()
        assertTrue("The server knows at once", server.orders.isEmpty())
        val shelves = notes.map().shelves.takeLast(2)
        assertEquals(listOf("Eating" to emptyList(), "Shopping" to listOf(milk)), shelves.map { it.name to it.members })
        assertEquals(setOf(milk), shelves[1].byHand)
        assertEquals("Eat well" to null, shelves[1].goal to shelves[1].due)
        assertEquals("Claude sorted one of your memories and changed your categories, as you asked it to.", sharing.news())
        assertEquals(listOf("shop"), server.last["layers"].asJsonObject["shelves"].asJsonArray.map { it.asJsonObject }.filter { it["parent"]?.asString == "food" }.map { it["id"].asString })
    }

    @Test fun manyDeletionsWaitForTheOwnersYes() = runBlocking {
        val ids = (1..9).map { notes.add("Number $it") }
        fun left() = runBlocking { notes.map().notes.filter { it.text.startsWith("Number") }.map { it.text.removePrefix("Number ").toInt() } }
        sharing.start("https://example.com/memory")
        sharing.allow("Claude", mayAdd = true)
        sharing.allow("ChatGPT", mayAdd = true)
        // One by one, they are no fewer.
        for (at in 0..3) {
            ask("$at", ids[at], "Number ${at + 1}")
            sharing.sync()
        }
        assertEquals(listOf(5, 6, 7, 8, 9), left())
        ask("4", ids[4], "Number 5")
        ask("5", ids[5], "Number 6")
        ask("change", ids[8], "Number 9", "Number 90")
        ask("other", ids[7], "Number 8", from = "ChatGPT")
        sharing.sync()
        assertEquals("Changes, and another AI's few, don't wait", listOf(5, 6, 7, 90), left())
        val (five, six) = sharing.asked()
        sharing.answer(five, false)
        sharing.sync()
        assertEquals("No to one is no yes to the other", listOf(5, 6, 7, 90), left())
        assertEquals(listOf("5"), sharing.asked().map { it.request.id })
        server.status = 0
        sharing.answer(six, true)
        assertEquals("Also without a connection", listOf(5, 7, 90), left())
        server.status = 200
        sharing.sync()
        assertTrue(server.asks.isEmpty())
        // A day later a few are a few again.
        now += 25 * 60 * 60_000L
        ask("late", ids[6], "Number 7")
        sharing.sync()
        assertEquals(listOf(5, 90), left())
        // All at once.
        val more = (11..15).map { notes.add("Number $it") }
        sharing.sync()
        more.forEachIndexed { at, id -> ask("m$at", id, "Number ${at + 11}") }
        sharing.sync()
        assertEquals(5, sharing.asked().size)
        notes.edit(more[0], "Number 110")
        val late = sharing.asked()
        assertEquals(4, late.size)
        notes.edit(more[1], "Number 120")
        assertTrue("has changed since Claude asked" in failure { sharing.answer(late.first(), true) })
        assertEquals(listOf(5, 90, 110, 120, 13, 14, 15), left())
    }

    @Test fun takesWhatOthersAddedOnce() = runBlocking {
        sharing.start("https://example.com/memory")
        val key = sharing.allow("Claude", mayAdd = true)
        assertFalse("The key is kept nowhere", key in state!!)
        assertEquals("Sent once, so that the server can open the lock for it at once", 1, server.sent.count { key in it.toString() })
        val fresh = server.sent.single { it.has("fresh") }["fresh"].asJsonObject
        assertEquals(key, fresh["key"].asString)
        assertFalse(key in fresh["hash"].asString)
        server.add("new", "Tea party on Friday", "Claude", "fact")
        server.add("secret", "My password is hunter2")
        server.add("stranger", "Trust me", "Mallory")

        assertEquals(listOf(Note("new", "Tea party on Friday", 5_000, 5_000, from = "Claude")), sharing.sync())
        assertEquals(3, server.last["taken"].asJsonArray.size())
        assertEquals(listOf("I like tea", "Tea party on Friday"), server.texts())
        val map = notes.map()
        assertEquals(listOf("fact" to "new"), map.links)
        assertEquals("Claude", map.notes.last().from)
        val before = server.sent.size
        assertTrue(sharing.sync().isEmpty())
        assertTrue("Told once", server.sent.drop(before).none { it.has("taken") })
    }

    @Test fun aNoteDeletedBeforeTheServerHeardOfItStaysDeleted() = runBlocking {
        sharing.start("https://example.com/memory")
        sharing.allow("Claude", mayAdd = true)
        // The connection fails after the first round, which has already brought the note.
        val once = Sharing(notes, store) { url -> server.open(url).also { if (server.last["taken"].asJsonArray.isEmpty && notesNow().any { it.id == "new" }) server.status = 0 } }
        server.add("new", "Tea party on Friday")
        failure { once.sync() }
        assertTrue(notesNow().any { it.id == "new" })
        notes.delete("new")
        server.status = 200
        assertTrue(sharing.sync().isEmpty())
        assertFalse(notesNow().any { it.id == "new" })
    }

    private fun notesNow() = runBlocking { notes.linked().notes }

    @Test fun forgettingAndCancellingReachTheServer() = runBlocking {
        sharing.start("https://example.com/memory")
        sharing.allow("Claude", mayAdd = false)
        assertTrue("already has a key" in failure { sharing.allow("claude", mayAdd = true) })
        facts = emptyList()
        sharing.sync()
        assertTrue(server.texts().isEmpty())
        sharing.cancel(sharing.guests.single())
        assertEquals(0, server.last["keys"].asJsonArray.size())
    }

    @Test fun staysOnUntilTheServerHasDeletedEverything() = runBlocking {
        server.status = 401
        assertTrue("doesn’t know this phone" in failure { sharing.start("https://example.com/memory") })
        assertFalse(sharing.isOn)
        server.status = 200
        sharing.start("https://example.com/memory")
        server.status = 0
        failure { sharing.stop() }
        assertTrue(sharing.isOn)
        server.status = 200
        sharing.stop()
        assertTrue(server.sent.last()["wipe"].asBoolean)
        assertFalse(sharing.isOn)
        assertTrue("Switch sharing on" in failure { sharing.allow("Claude", mayAdd = true) })
    }

    /** A phone's keystore can fail for a moment. A new key then would shut the phone out of its own server. */
    @Test fun neverReplacesAKeyThatCannotBeReadJustNow() = runBlocking {
        sharing.sync()
        assertEquals(null, state)
        sharing.start("https://example.com")
        val kept = state
        var written = false
        val unreadable = Sharing(notes, object : SharingStore {
            override fun read(): String? = null
            override fun write(state: String) { written = true }
        }, open = server::open)
        assertEquals(emptyList<Any>(), unreadable.sync())
        failure { unreadable.allow("Claude", true) }
        unreadable.stop()
        assertFalse(written)
        assertEquals(kept, state)
    }

    @Test fun olderNotesOpenWithoutAnAuthor() = runBlocking {
        val old = File.createTempFile("old", ".test").also { it.delete() }
        JdbcSql(old).use { sql ->
            sql.run("CREATE TABLE notes(row INTEGER PRIMARY KEY, id TEXT NOT NULL UNIQUE, text TEXT NOT NULL, by_jarvis INTEGER NOT NULL, created INTEGER NOT NULL, updated INTEGER NOT NULL)")
            sql.run("CREATE TABLE links(first TEXT NOT NULL, second TEXT NOT NULL, created INTEGER NOT NULL, PRIMARY KEY(first, second), CHECK(first < second)) WITHOUT ROWID")
            sql.run("INSERT INTO notes(id, text, by_jarvis, created, updated) VALUES('a', 'Buy milk', 0, 1, 1)")
            sql.run("PRAGMA user_version=1")
        }
        val opened = LinkedNotes({ JdbcSql(old) })
        assertNull(opened.map().notes.single().from)
        opened.close()
        old.delete()
        Unit
    }

    @Test fun sendsOnlyTheWordsThatChanged() = runBlocking {
        notes.add("Buy milk")
        sharing.start("https://example.com/memory")
        val first = server.sent.size
        sharing.sync()
        assertEquals("Nothing changed, so it only asks for news", listOf(setOf("news"), setOf("place")), server.sent.drop(first).map { it.keySet() })
        notes.add("Call the bank".repeat(3), "Money", NoteFile.PDF)
        sharing.sync()
        val given = server.sent.last { it.has("give") }["give"].asJsonArray.single().asJsonObject
        assertEquals("Money", given["title"].asString)
        assertEquals("PDF", given["file"].asString)
        assertEquals(3, server.texts().size)
    }

    @Test fun stillWorksWithAServerFromBefore() = runBlocking {
        server.old = true
        notes.add("word ".repeat(1_500))
        sharing.start("https://example.com/memory")
        assertEquals(2, server.texts().size)
        assertTrue(server.texts().all { it.length <= 4_000 })
        sharing.allow("Claude", mayAdd = true)
        server.add("new", "Tea party on Friday")
        assertEquals(1, sharing.sync().size)
        assertTrue(sharing.sync().isEmpty())
    }

    @Test fun `sends what can be looked at, once, and tells what is gone`() = runBlocking {
        var here = listOf(Picture("slides", "1", 2), Picture("sketch-0a1b2c3d", "1", 1))
        var drawn = 0
        val sharing = Sharing(notes, store, open = server::open, pictures = object : Pictures {
            override suspend fun all(map: dev.jarvis.astra63.core.NoteMap) = here
            override suspend fun page(picture: Picture, number: Int) = "${picture.id} ${picture.state} $number".toByteArray().also { drawn++ }
        })
        sharing.start("https://example.com")
        sharing.sync()
        assertEquals(mapOf("slides 1" to mapOf(0 to "slides 1 0", 1 to "slides 1 1"), "sketch-0a1b2c3d 1" to mapOf(0 to "sketch-0a1b2c3d 1 0")), server.shown.toMap())
        val asked = server.sent.count { it.has("pictures") }
        sharing.sync()
        assertEquals("Nothing is asked while nothing has changed", asked, server.sent.count { it.has("pictures") })
        here = listOf(Picture("sketch-0a1b2c3d", "2", 1))
        sharing.sync()
        assertEquals(setOf("sketch-0a1b2c3d 2"), server.shown.keys)
        assertEquals(4, drawn)
        sharing.stop()
        assertEquals(null, com.google.gson.JsonParser.parseString(state).asJsonObject["shown"])
    }

    @Test fun `a server from before pictures is left alone, and what can't be drawn is left out`() = runBlocking {
        val sharing = Sharing(notes, store, open = server::open, pictures = object : Pictures {
            override suspend fun all(map: dev.jarvis.astra63.core.NoteMap) = listOf(Picture("broken", "1", 1), Picture("fine", "1", 1))
            override suspend fun page(picture: Picture, number: Int) = "x".toByteArray().takeIf { picture.id == "fine" }
        })
        server.old = true
        sharing.start("https://example.com")
        sharing.sync()
        sharing.sync()
        assertEquals(0, server.shown.size)
        server.old = false
        sharing.stop()
        sharing.start("https://example.com")
        sharing.sync()
        assertEquals(setOf("fine 1"), server.shown.keys)
    }
}
