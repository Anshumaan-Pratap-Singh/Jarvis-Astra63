package dev.jarvis.astra63.core.sharing

import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.knowledge.Refused
import dev.jarvis.astra63.core.knowledge.Web
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.memory.MANY_DELETED
import dev.jarvis.astra63.core.memory.noteHoldsSecret
import dev.jarvis.astra63.core.notes.LayerOrder
import dev.jarvis.astra63.core.notes.LinkedNotes
import dev.jarvis.astra63.core.notes.layers
import dev.jarvis.astra63.core.notes.plain
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import java.net.URLEncoder
import java.security.SecureRandom
import java.time.Clock
import java.util.Base64
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Another AI that the owner has let in.
 *
 * @property id The hash of its key. The key itself is shown once and kept nowhere.
 * @property mayAdd Whether it may add notes, and not only read.
 * @property usedAtMs When it last used the memory, as of the last sync, or null.
 */
data class Guest(val id: String, val name: String, val mayAdd: Boolean, val usedAtMs: Long? = null)

/**
 * What another AI wants to be forgotten, or to say something else, because the owner told it so. A few of these are done at
 * once. Only the owner decides about many deletions, see [Sharing.asked].
 *
 * @property item The memory or note that it is about.
 * @property text Its new words, or null to forget it.
 * @property was The hash of the words that the AI saw. A request about other words is never shown.
 */
data class Request(val id: String, val item: String, val text: String?, val was: String, val source: String, val created: Long)

/** @property note What the [request] is about, as it is now. */
data class Asked(val request: Request, val note: Note)

/**
 * Opens Vercel with the server from `shared-memory/` and a Turso database filled in, for the owner to confirm.
 *
 * @param phoneCode From [Sharing.phoneCode]. It is no secret, so it may be in an address.
 */
fun vercelPage(phoneCode: String): String {
    fun coded(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")
    return "https://vercel.com/new/clone?repository-url=" + coded("https://github.com/Anshumaan-Pratap-Singh/Jarvis-Astra63/tree/main/shared-memory") +
        "&project-name=jarvis-memory&repository-name=jarvis-memory&env=PHONE_CODE&envDefaults=" + coded("{\"PHONE_CODE\":\"$phoneCode\"}") +
        "&envDescription=" + coded("Leave this as it is. It lets your phone in.") +
        "&stores=" + coded("[{\"type\":\"integration\",\"integrationSlug\":\"tursocloud\",\"productSlug\":\"database\",\"protocol\":\"storage\"}]")
}

/** The server holds the main copy, so it no longer takes what an app says that thinks the phone has it, nor a key that it doesn't know. */
private class Moved : PartFailure(CONNECT_THERE)

/** The server doesn't have the main copy, although it had before. */
private class NotMoved : PartFailure("The server that shares your memory isn’t working just now.")

private const val CONNECT_THERE = "Your website holds the main copy, and this phone isn’t connected to it. Open the website, go to Controls, press “Connect a phone”, and paste what it shows here as the address."

/** The server holds what another phone sent, or this one before it was set up anew. It keeps that until the owner says otherwise. */
class OtherPhone : PartFailure("The server still holds memories from before, and this phone can’t open them. I’ve left them as they are.")

/**
 * What the owner did to the keys of AIs on the server's own page: "open" for a new one, "shut" for one that was cancelled, or
 * "allow" when it may now change things, or no longer.
 *
 * @property guest The hash of the key.
 */
private data class Door(val id: String, val op: String, val guest: String, val name: String, val mayAdd: Boolean)

/** Who did what the owner did on the server's own page. No AI may be called that. The server has the same name. */
internal const val WEBSITE = "Your website"

/** Where [Sharing] and [OnPc] keep what they know between runs. It holds the device's key, so it must be stored encrypted. */
interface SharingStore {
    fun read(): String?
    fun write(state: String)
}

/**
 * Lets other AIs use what Jarvis remembers, through a small server that the owner has (see `shared-memory/`). Off until
 * the owner starts it.
 *
 * Each [sync] tells the server what there is and sends the words of what changed, so forgetting reaches it too. What other
 * AIs added comes back as notes, and what the owner did on the PC or on the server's own page is done here too (see
 * [FromPc]). At first the phone's copy is the real one.
 *
 * With a server from 5.0 on, the phone hands that over once, as soon as both have exactly the same (see [handOver]). From
 * then on the server has the main copy, and this phone is one of the devices that follow it (see [follow]).
 */
class Sharing(
    private val notes: LinkedNotes,
    private val store: SharingStore,
    private val memory: LongTermMemory? = null,
    private val clock: Clock = Clock.systemUTC(),
    private val pictures: Pictures? = null,
    open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    /**
     * @property handled Additions that were taken over or turned down, until the server has heard of it. Without them, a
     * note that the owner deletes in between would come back.
     * @property sent A hash of what the server knows, so that nothing is sent when nothing has changed.
     * @property pc The owner's PC, by the hash of its key. It isn't one of the [guests], because it can do more.
     * @property settled Changes from the PC that were dealt with, until the server has heard of it.
     * @property requests What other AIs ask, until the owner has answered.
     * @property removed Which AI had something forgotten without asking, and when, so that many small deletions count as one large one.
     * @property done What other AIs changed and removed since the owner was last told. Only numbers, so that nothing is left of what was forgotten.
     * @property shown A hash of the pictures that the server has.
     * @property back This phone was set up anew, so it has to fetch what the server has before it may tell the server what there is.
     * @property main The server has the main copy. Then [known], [links], [stamp], [agreed] and [grouped] say what both had when they were last
     * the same, and none of what is only for the other way counts. While [known] is null, that isn't known.
     * @property agreed The categories then, and [grouped] a hash of the topics.
     * @property joining This phone was only just connected, so what it has may be older than what was forgotten elsewhere.
     * @property answered Requests that the owner has answered or that make no sense any more, and what was done to the categories, until the server has heard of it.
     */
    private data class State(
        val key: String, val address: String? = null, val on: Boolean = false, val guests: List<Guest> = emptyList(), val handled: List<String> = emptyList(),
        val sent: String? = null, val pc: String? = null, val settled: List<Long>? = null,
        val requests: List<Request>? = null, val answered: List<String>? = null, val removed: List<Removed>? = null, val done: List<Done>? = null, val shown: String? = null, val back: Boolean? = null,
        val main: Boolean? = null, val known: Map<String, Known>? = null, val links: Set<Pair<String, String>>? = null, val stamp: String? = null, val agreed: Agreed? = null, val grouped: String? = null, val joining: Boolean? = null,
    )

    /** Categories as they travel, to tell whether anything about them has changed. */
    private data class Agreed(val shelves: List<Shelf>, val undecided: Map<String, List<String>>, val settled: Set<String>)

    private data class Removed(val source: String, val at: Long)
    private data class Done(val source: String, val changed: Int, val forgotten: Int, val sorted: Int = 0, val arranged: Int = 0)

    private val web = Web(open, patienceMs = PATIENCE_MS)

    /** The files that the owner uploaded. A [sync] never touches them, but [stop] deletes them with everything else on the server. */
    val files = FileShelf(open) { saved()?.takeIf { it.on }?.let { state -> state.address?.let { it to state.key } } }
    private val fromPc = memory?.let { FromPc(it, notes) }
    private val twin = memory?.let { Twin(it, notes, clears = true) }
    private val forgotten: suspend () -> Set<String> = { memory?.gone().orEmpty() + notes.gone() }
    private val lock = Mutex()

    val isOn: Boolean get() = saved()?.on == true

    /** Whether the website has the main copy, and this phone follows it. */
    val follows: Boolean get() = saved()?.let { it.on && it.main == true } == true
    val guests: List<Guest> get() = saved()?.guests.orEmpty()

    /** Where other AIs connect, or null while sharing is off. */
    val guestAddress: String? get() = saved()?.takeIf { it.on }?.let { "${it.address}/mcp" }

    /** What the server must know to recognise this phone. It is no secret: the phone's key can't be worked out from it. */
    suspend fun phoneCode(): String = lock.withLock { hash(state().key) }

    /** What a phone that is set up anew needs to go on with the same server, or null while sharing is off. It holds the phone's key. */
    suspend fun copy(): String? = lock.withLock { saved()?.takeIf { it.on }?.let { gson.toJson(it.carried()) } }

    /** Goes on with the server from a [copy], unless this phone shares already. The next [sync] first fetches what the server has. */
    suspend fun goOn(copy: String): Unit = lock.withLock {
        if (saved()?.on == true) return@withLock
        val state = try {
            gson.fromJson(copy, State::class.java)
        } catch (_: JsonParseException) {
            null
        }
        @Suppress("SENSELESS_COMPARISON", "USELESS_ELVIS")
        if (state?.key == null || state.address == null) return@withLock
        write(state.copy(guests = state.guests ?: emptyList(), handled = emptyList(), on = true, back = if (state.main == true) null else true))
    }

    private fun State.carried() = State(key, address, true, guests.map { it.copy(usedAtMs = null) }, pc = pc, main = main)

    /**
     * Starts sharing through the server at [address], and sends it everything. Throws [OtherPhone] when the server holds
     * something that this phone can't open.
     *
     * @param address What the owner typed, or the line from the website, which has a key for this phone behind a "#".
     * @param afresh The owner has said that this may be deleted.
     */
    suspend fun start(address: String, afresh: Boolean = false): List<Note> = lock.withLock {
        val key = LINE_WITH_KEY.find(address)
        val place = serverAddress(if (key == null) address else address.substring(0, key.range.first))
        val before = state()
        blind = false
        // Kept first, so that a sync that is cut off can still be found and deleted.
        write(if (key == null) before.copy(address = place, on = true) else State(key.groupValues[1], place, true, main = true))
        try {
            if (afresh) ask(sharing(), "{\"afresh\":true}")
            exchange()
        } catch (failure: Exception) {
            write(before)
            throw failure
        }
    }

    /**
     * Deletes everything on the server and stops. If the server can't be reached, sharing stays on, because its copy is still
     * there. When that is the main copy, it stays, and only this phone is disconnected.
     */
    suspend fun stop() = lock.withLock {
        val state = saved()?.takeIf { it.on } ?: return@withLock
        if (state.main == true) return@withLock write(State(state.key, state.address))
        ask(state, JsonObject().apply { addProperty("wipe", true) }.toString())
        write(state.copy(on = false, guests = emptyList(), handled = emptyList(), sent = null, pc = null, settled = null, requests = null, answered = null, removed = null, done = null, shown = null))
    }

    /** Lets another AI in, and returns its key. This is the only time that the key can be read. */
    suspend fun allow(name: String, mayAdd: Boolean): String = lock.withLock {
        val state = sharing()
        val called = name.trim()
        if (called.isEmpty() || called.length > LONGEST_NAME) throw PartFailure("Give it a name of up to $LONGEST_NAME letters.")
        if (called.equals(WEBSITE, ignoreCase = true)) throw PartFailure("That name is taken. Choose another one.")
        if (state.guests.any { it.name.equals(called, ignoreCase = true) }) throw PartFailure("$called already has a key. Cancel that one first to make a new one.")
        if (state.guests.size >= MOST_GUESTS) throw PartFailure("$MOST_GUESTS keys is the most. Cancel one that you no longer use.")
        val key = newKey()
        val guest = Guest(hash(key), called, mayAdd)
        if (state.main != true) {
            write(state.copy(guests = state.guests + guest))
            try {
                exchange(fresh = key)
            } catch (failure: Exception) {
                write(state)
                throw failure
            }
        }
        sharing().let { now ->
            // Without having been told, if the server turned out to have the main copy.
            if (now.main == true && now.guests.none { it.id == guest.id }) {
                door("open", guest.id, "name" to called, "mayAdd" to mayAdd, "key" to key)
                write(sharing().copy(guests = now.guests + guest))
            }
        }
        key
    }

    /** Which key the PC should have, or null while it has none. */
    val pcKeyId: String? get() = saved()?.takeIf { it.on }?.pc

    /** Gives the PC a new key, in place of any that it had. Whoever has it can change what is remembered, so it only goes to the PC itself. */
    suspend fun letPcIn(send: suspend (address: String, key: String) -> Unit): Unit = lock.withLock {
        val state = sharing()
        val key = newKey()
        write(state.copy(pc = hash(key)))
        try {
            if (state.main != true) exchange(fresh = key)
            if (sharing().main == true) door("pc", hash(key), "name" to PC, "key" to key)
            send(checkNotNull(state.address), key)
        } catch (failure: Exception) {
            // Then the PC doesn't have it, and gets another one later.
            write(sharing().copy(pc = null))
            throw failure
        }
    }

    /** Shuts the PC out, which keeps what it has. If the server can't be reached, it hears of it with the next [sync]. */
    suspend fun shutPcOut(): Unit = lock.withLock {
        val state = saved()?.takeIf { it.pc != null } ?: return@withLock
        if (state.on && state.main == true) door("shut", checkNotNull(state.pc))
        write(state.copy(pc = null))
        if (state.on && state.main != true) exchange()
    }

    /** Shuts an AI out. If the server can't be reached, the key still works there until the next [sync], and this throws. */
    suspend fun cancel(guest: Guest): Unit = lock.withLock {
        val state = sharing()
        if (state.main == true) door("shut", guest.id)
        write(state.copy(guests = state.guests.filter { it.id != guest.id }))
        if (state.main != true) exchange()
    }

    private suspend fun door(op: String, id: String, vararg more: Pair<String, Any>) {
        ask(sharing(), gson.toJson(mapOf("door" to mapOf("op" to op, "hash" to id) + more)))
    }

    /** Sends what changed here, and returns what other AIs added since. Does nothing while sharing is off. */
    suspend fun sync(): List<Note> {
        val added = lock.withLock { if (isOn) exchange() else return emptyList() }
        // The server works out what new texts mean. Meanwhile they are found by their words, so this may fail.
        try {
            for (round in 1..MOST_PLACINGS) if (!lock.withLock { isOn && !old && left(ask(sharing(), "{\"place\":true}")) > 0 }) break
        } catch (_: PartFailure) {
        }
        try {
            show()
        } catch (_: PartFailure) {
            // The next sync goes on with what is still missing.
        }
        return added
    }

    /** Sends the pictures, PDF pages and sketches that the server doesn't have, and tells it which are gone. */
    private suspend fun show() {
        val pictures = pictures ?: return
        if (blind) return
        val all = pictures.all(notes.map())
        val told = hash(gson.toJson(all))
        val missing = lock.withLock {
            val state = saved()?.takeIf { it.on && (lost || it.shown != told) } ?: return
            val reply = ask(state, gson.toJson(mapOf("pictures" to all.map { listOf(it.id, it.state, it.pages) })), mayRefuse = true)
            blind = reply == null
            (reply ?: return)["missing"] as? List<*>
        }.orEmpty().toSet()
        val batch = ArrayList<Map<String, Any>>()
        var size = 0
        suspend fun give() {
            if (batch.isNotEmpty()) lock.withLock { if (isOn) ask(sharing(), gson.toJson(mapOf("show" to batch))) }
            batch.clear()
            size = 0
        }
        for (picture in all) if (picture.id in missing) for (number in 0 until picture.pages) {
            // What can't be drawn now can't be drawn the next time either.
            val data = Base64.getEncoder().encodeToString(pictures.page(picture, number) ?: continue)
            if (data.length > MOST_AT_ONCE) continue
            if (size + data.length > MOST_AT_ONCE) give()
            batch += mapOf("id" to picture.id, "state" to picture.state, "page" to number, "data" to data)
            size += data.length + 200
        }
        give()
        lock.withLock { saved()?.takeIf { it.on }?.let { write(it.copy(shown = told)) } }
        lost = false
    }

    /** What waits for the owner's yes, the oldest first: $MANY_DELETED or more deletions by one AI within a day. */
    suspend fun asked(): List<Asked> = lock.withLock {
        val requests = saved()?.takeIf { it.on }?.requests.orEmpty()
        if (requests.isEmpty()) return@withLock emptyList()
        val here = notes.whole().notes.associateBy { it.id }
        requests.mapNotNull { request -> here[request.item]?.takeIf { fits(request, it) }?.let { Asked(request, it) } }
    }

    /** Does what [asked] is about, or doesn't, as the owner says. Throws when it can't be done, and then it can be answered again. */
    suspend fun answer(asked: Asked, yes: Boolean): Unit = lock.withLock {
        val request = asked.request
        if (sharing().requests.orEmpty().none { it.id == request.id }) return@withLock
        if (sharing().main == true) {
            // The server does it, and what comes of it arrives with the exchange.
            ask(sharing(), gson.toJson(mapOf("answer" to mapOf("ids" to listOf(request.id), "yes" to yes))))
            write(sharing().let { state -> state.copy(requests = state.requests.orEmpty().filter { it.id != request.id }) })
            exchange()
            return@withLock
        }
        if (yes) {
            val note = notes.whole().notes.find { it.id == request.item }?.takeIf { fits(request, it) } ?: throw PartFailure("That has changed since ${request.source} asked, so I left it alone.")
            carryOut(request, note)
        }
        write(sharing().let { state -> state.copy(requests = state.requests.orEmpty().filter { it.id != request.id }, answered = state.answered.orEmpty() + request.id) })
        try {
            exchange()
        } catch (_: PartFailure) {
            // It is written down, so the server hears of it with the next sync.
        }
    }

    private suspend fun carryOut(request: Request, note: Note) {
        if (note.fact) {
            val memory = memory ?: throw PartFailure("Saraswati couldn’t use its memory just now.")
            if (request.text == null) memory.delete(note.id) else memory.edit(note.id, request.text)
        } else if (request.text == null) notes.delete(note.id) else notes.edit(note.id, request.text)
    }

    /** What other AIs changed since this was last asked, in a sentence for the owner. Null when that is nothing. */
    suspend fun news(): String? = lock.withLock {
        val state = saved()?.takeIf { !it.done.isNullOrEmpty() } ?: return@withLock null
        write(state.copy(done = null))
        state.done.orEmpty().groupBy { it.source }.map { (source, all) ->
            fun some(count: Int, what: String) = if (count == 0) null else "$what ${if (count == 1) "one" else "$count"}"
            val did = listOfNotNull(some(all.sumOf { it.changed }, "changed"), some(all.sumOf { it.forgotten }, "removed"), some(all.sumOf { it.sorted }, "sorted"))
            val memories = if (did.isEmpty()) null else (listOf(did.dropLast(1).joinToString(", "), did.last()).filter { it.isNotEmpty() }.joinToString(" and ")) + " of your memories"
            "$source " + listOfNotNull(memories, "changed your categories".takeIf { all.any { it.arranged > 0 } }).joinToString(if (did.size > 1) ", and " else " and ") + ", as you asked it to."
        }.joinToString(" ")
    }

    private fun fits(request: Request, note: Note) = hash(note.text) == request.was

    private fun left(reply: Map<*, *>) = (reply["left"] as? Number)?.toInt() ?: 0

    /** The server is from before 0.4.7, as far as is known since Jarvis was opened. It has to be sent everything each time. */
    private var old = false

    /** The server is from before 3.5, so it takes no pictures. */
    private var blind = false

    /** The server may have lost its pictures, whatever is written down. */
    private var lost = false

    /** Brings this phone and the server together, whichever of them has the main copy, and returns what others added. */
    private suspend fun exchange(fresh: String? = null): List<Note> {
        if (sharing().main != true) try {
            val added = replace(fresh)
            return if (handOver()) added + follow() else added
        } catch (moved: Moved) {
            if (twin == null) throw moved
            // It was handed over already, by another phone or by this one before something was cut off.
            write(sharing().following())
        }
        return try {
            follow()
        } catch (_: NotMoved) {
            // The owner began again with an empty server. This phone has everything, so it hands it over once more.
            write(sharing().let { State(it.key, it.address, true, it.guests, pc = it.pc) })
            replace(fresh)
        }
    }

    // ---- While the server has the main copy ----

    private fun State.following() = copy(
        main = true, known = null, links = null, stamp = null, agreed = null, grouped = null, joining = true, back = null, handled = emptyList(), sent = null, settled = null, requests = null, answered = null, removed = null,
    )

    /**
     * Makes the server's copy the main one. It only agrees when it has exactly what this phone has, and nothing waits there
     * for the phone. Otherwise nothing happens on either side, and the next sync tries again.
     */
    private suspend fun handOver(): Boolean {
        val state = sharing()
        if (twin == null || old || state.back == true || state.handled.isNotEmpty() || !state.settled.isNullOrEmpty() || !state.answered.isNullOrEmpty()) return false
        val gone = forgotten()
        val map = notes.whole()
        val hashes = map.notes.associate { it.id to it.hash }
        val all = mapOf("all" to hashes.map { (id, hash) -> listOf(id, hash) }, "links" to map.links.map { it.toList() }, "made" to map.made.map { it.toList() }, "gone" to gone.sorted(), "layers" to map.layers(), "topics" to map.topics)
        // A server from before 5.0 doesn't understand it.
        if (ask(state, gson.toJson(mapOf("main" to all)), mayRefuse = true)?.get("main") != true) return false
        write(
            state.following().copy(
                known = hashes.mapValues { (_, hash) -> Known(hash, hash) }, links = map.links.mapNotNull { pair(it.toList()) }.toSet(), agreed = map.agreed(), grouped = hash(gson.toJson(map.topics)), joining = null,
            ),
        )
        return true
    }

    /** Nothing has happened on this phone since both had the same. */
    private var idle: Pair<Pair<Long, Long>, String>? = null

    /** Tells the server what the owner did here, and takes over what happened elsewhere. Returns what others added. */
    private suspend fun follow(): List<Note> {
        val twin = twin ?: throw Moved()
        val memory = checkNotNull(memory)
        val added = mutableListOf<Note>()
        val joining = sharing().known == null
        if (joining) join(twin)
        for (round in 1..MOST_ROUNDS) {
            val state = sharing()
            val changes = memory.changes() to notes.changes()
            val quiet = state.stamp != null && idle == changes to state.stamp
            if (quiet) {
                // This costs next to nothing, so it can be asked often.
                val reply = ask(state, gson.toJson(mapOf("peek" to state.stamp)))
                heard(reply)
                if (reply["same"] == true) break
            } else tell(twin)
            val sent = sharing()
            val reply = ask(sent, gson.toJson(mapOf("since" to sent.stamp, "have" to sent.known.orEmpty().map { (id, known) -> listOf(id, known.there) })))
            heard(reply)
            if (reply["items"] == null) {
                idle = sent.stamp?.let { changes to it }
                break
            }
            val taken = twin.take(sent.both(), reply)
            val arranged = takeLayers(reply)
            write(sharing().with(taken.both).let { if (arranged == null) it.copy(stamp = null) else it.copy(agreed = arranged) }.copy(grouped = hash(gson.toJson((reply["topics"] as? List<*>).orEmpty().mapNotNull(::topicFrom)))))
            added += taken.new
        }
        if (sharing().joining == true) write(sharing().copy(joining = null))
        val names = sharing().guests.map { it.name }
        return if (joining) emptyList() else added.filter { it.from in names }
    }

    /** Sends what the owner did here: to memories, to categories, and what Jarvis found. */
    private suspend fun tell(twin: Twin) {
        val before = sharing()
        val both = twin.send(before.both(), { changes -> ask(before, gson.toJson(mapOf("changes" to changes, "joining" to (before.joining == true)))) }) { write(sharing().with(it)) }
        write(sharing().with(both))
        val map = notes.whole()
        val now = map.agreed()
        val was = before.agreed ?: Agreed(emptyList(), emptyMap(), emptySet())
        if (now != was) {
            ask(before, gson.toJson(mapOf("was" to was.sent(), "layers" to now.sent())))
            write(sharing().copy(agreed = now))
        }
        val topics = hash(gson.toJson(map.topics))
        if (topics != before.grouped) {
            ask(before, gson.toJson(mapOf("group" to map.topics)))
            write(sharing().copy(grouped = topics))
        }
    }

    private suspend fun join(twin: Twin) {
        val state = sharing()
        val (both, reply) = twin.join { have -> ask(state, gson.toJson(mapOf("since" to null, "have" to have))).also(::heard) }
        val layers = reply.layers()
        if (layers != null) notes.adoptShelves(layers.shelves, both.known.keys)
        // Whatever Jarvis tidied away meanwhile, before the categories were here, comes again.
        val here = notes.whole().notes.mapTo(HashSet()) { it.id }
        write(sharing().with(both.copy(known = both.known.filterKeys { it in here })).copy(agreed = layers, grouped = hash(gson.toJson((reply["topics"] as? List<*>).orEmpty().mapNotNull(::topicFrom)))))
    }

    /** Null when the categories changed here at this very moment, so that they have to be looked at again. */
    private suspend fun takeLayers(reply: Map<*, *>): Agreed? {
        val wanted = reply.layers() ?: return sharing().agreed ?: Agreed(emptyList(), emptyMap(), emptySet())
        val now = notes.whole().shelves.map { it.plain() }
        // What was sorted here since [tell] is sent first.
        if (now != sharing().agreed?.shelves) return null
        return wanted.takeIf { now == wanted.shelves || notes.takeShelves(now, wanted.shelves) }
    }

    private fun Map<*, *>.layers(): Agreed? = (this["layers"] as? Map<*, *>)?.let { layers ->
        Agreed(
            (layers["shelves"] as? List<*>).orEmpty().mapNotNull { shelfFrom(it, emptyMap())?.plain() },
            (layers["undecided"] as? Map<*, *>).orEmpty().entries.associate { (id, between) -> "$id" to ids(between) }, ids(layers["settled"]).toSet(),
        )
    }

    private fun NoteMap.agreed() = checkNotNull(gson.fromJson(gson.toJson(mapOf("layers" to layers())), Map::class.java).layers())

    private fun Agreed.sent() = mapOf(
        "shelves" to shelves.map { shelf -> mapOf("id" to shelf.id, "name" to shelf.name, "parent" to shelf.parent, "kind" to shelf.kind.name, "byJarvis" to true.takeIf { shelf.byJarvis }, "members" to shelf.members, "goal" to shelf.goal, "step" to shelf.nextStep, "due" to shelf.due) },
        "undecided" to undecided, "settled" to settled,
    )

    private fun State.both() = Both(known.orEmpty(), links.orEmpty(), stamp)
    private fun State.with(both: Both) = copy(known = both.known, links = both.links, stamp = both.stamp)

    /** Who has a key, what waits for the owner's yes, and what AIs did, which all stand on the server now. */
    private fun heard(reply: Map<*, *>) {
        val state = sharing()
        val guests = (reply["keys"] as? List<*> ?: return).mapNotNull { it as? Map<*, *> }.mapNotNull { key ->
            Guest((key["hash"] as? String)?.takeIf(KEY_HASH::matches) ?: return@mapNotNull null, key["name"] as? String ?: return@mapNotNull null, key["mayAdd"] == true, (key["used"] as? Number)?.toLong())
        }
        val done = (reply["done"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.mapNotNull { one ->
            fun count(name: String) = (one[name] as? Number)?.toInt() ?: 0
            Done(one["source"] as? String ?: return@mapNotNull null, count("changed"), count("forgotten"), count("sorted"), count("arranged"))
        }
        val next = state.copy(guests = guests, requests = read(reply).requests, done = (state.done.orEmpty() + done).ifEmpty { null })
        if (next != state) write(next)
    }

    // ---- While this phone has the main copy ----

    /** @param fresh A key that was just made. The server locks everything, and this lets it hand that guest what opens it. */
    private suspend fun replace(fresh: String?): List<Note> {
        val added = mutableListOf<Note>()
        var asked = emptyList<Request>()
        var orders = emptyList<LayerOrder>()
        var opened = false
        if (sharing().back == true) comeBack()
        // The second round tells the server what the first one took. More rounds are only needed after a flood.
        for (round in 1..MOST_ROUNDS) {
            val state = sharing()
            val now = everything(state)
            val reply = read(told(now, state, fresh))
            asked = reply.requests
            orders = reply.orders
            // Before anything else, because an AI that was let in there may have added something already.
            val guests = through(reply.doors, state.guests)
            opened = opened || reply.doors.isNotEmpty()
            write(state.copy(handled = emptyList(), settled = null, answered = reply.doors.map { it.id }.ifEmpty { null }, sent = if (old) null else now.state, guests = guests.map { guest -> guest.copy(usedAtMs = reply.keys.firstOrNull { it.hash == guest.id }?.used ?: guest.usedAtMs) }))
            if (reply.added.isEmpty() && (reply.changes.isEmpty() || fromPc == null)) break
            val names = guests.map { it.name }
            // Only AIs with a key can add, but the reply comes from outside all the same.
            val fine = reply.added.filter { it.source in names && it.text.isNotBlank() && it.text.length <= LONGEST_NOTE && !noteHoldsSecret(it.text) }
                .map { Note(it.id, it.text.trim(), it.created, it.created, from = it.source) }
            notes.restore(fine, reply.added.flatMap { item -> item.links.map { item.id to it } })
            val settled = fromPc?.settle(reply.changes).orEmpty()
            write(sharing().copy(handled = reply.added.map { it.id }, settled = settled))
            added += fine
            if (reply.added.isEmpty() && settled.isEmpty()) break
        }
        val arranged = arrange(orders)
        if (keep(asked) || arranged || opened) {
            // The server hears at once what was done, so that the AI can see it.
            val state = sharing()
            read(told(everything(state), state, null))
            write(sharing().copy(answered = null))
        }
        return added
    }

    /** [guests] after what the owner did to them on the server's page. */
    private fun through(doors: List<Door>, guests: List<Guest>): List<Guest> = doors.fold(guests) { now, door ->
        when (door.op) {
            "shut" -> now.filter { it.id != door.guest }
            "open" -> if (now.any { it.id == door.guest }) now else now + Guest(door.guest, door.name, door.mayAdd)
            "allow" -> now.map { if (it.id == door.guest) it.copy(mayAdd = door.mayAdd) else it }
            else -> now
        }
    }

    /**
     * Takes over everything from the server. A backup can be days old, and telling the server only what was in it would
     * delete whatever came later. For the same reason nothing is told while this fails.
     */
    private suspend fun comeBack() {
        val state = sharing()
        val items = ArrayList<Note>()
        var first: Map<*, *>? = null
        var from: String? = ""
        while (from != null) {
            val reply = ask(state, gson.toJson(mapOf("back" to from)), mayRefuse = true) ?: throw PartFailure("The server that shares your memory has to be updated first.")
            if (first == null) first = reply
            items += (reply["items"] as? List<*>).orEmpty().mapNotNull(::noteFrom)
            from = (reply["next"] as? String)?.takeIf { it > from.orEmpty() }
        }
        val told = first ?: return
        val gone = ids(told["gone"]).toSet()
        val old = notes.whole()
        val here = old.notes.associateBy { it.id }
        val (facts, others) = here.values.filter { it.id in gone }.partition { it.fact }
        if (facts.isNotEmpty()) memory?.drop(facts.map { it.memory() })
        if (others.isNotEmpty()) notes.drop(others)
        memory?.turnDown(gone.toList())
        val (newFacts, newNotes) = items.filter { it.id !in gone && here[it.id]?.hash != it.hash && it.updatedAtMs >= (here[it.id]?.updatedAtMs ?: 0) }.map { it to here[it.id] }.partition { it.first.fact }
        if (newFacts.isNotEmpty()) memory?.place(newFacts.map { (new, before) -> new.memory() to before?.memory() }, asIs = true)
        if (newNotes.isNotEmpty()) notes.place(newNotes, asIs = true)
        val known = items.mapTo(HashSet()) { it.id }
        val links = pairs(told["links"])
        val linked = old.links.mapNotNull { pair(it.toList()) }.toSet()
        notes.relink(links - linked, pairs(told["made"]), linked.filter { it !in links && it.first in known && it.second in known })
        notes.group((told["topics"] as? List<*>).orEmpty().mapNotNull(::topicFrom))
        val on = old.shelves.associate { it.id to it.byHand }
        val shelves = ((told["layers"] as? Map<*, *>)?.get("shelves") as? List<*>).orEmpty().mapNotNull { shelfFrom(it, on) }
        if (shelves.isNotEmpty()) notes.restoreShelves(shelves, exactly = true)
        write(sharing().copy(back = null))
    }

    /** Does what other AIs, or the owner on the server's page, did to the categories. Nothing is lost by it, so the owner is only told. Returns whether there was anything. */
    private suspend fun arrange(orders: List<LayerOrder>): Boolean {
        if (orders.isEmpty()) return false
        val state = sharing()
        val names = state.guests.filter { it.mayAdd }.map { it.name } + WEBSITE
        val known = state.answered.orEmpty().toSet()
        val did = notes.arrange(orders.filter { it.source in names && it.id !in known })
        // The owner knows what they did themselves.
        val done = did.filter { it.source != WEBSITE }.groupBy { it.source }.map { (source, all) ->
            Done(source, 0, 0, all.filter { it.op == "put" || it.op == "off" }.flatMapTo(HashSet()) { it.ids }.size, all.count { it.op != "put" && it.op != "off" })
        }
        write(sharing().let { now -> now.copy(answered = now.answered.orEmpty() + orders.map { it.id }, done = now.done.orEmpty() + done) })
        return true
    }

    /** Does what may be done at once, and keeps what the owner has to answer. Returns whether anything was tried. The rest is answered with no, because what it is about has gone or changed, or its AI has no key any more. */
    private suspend fun keep(wanted: List<Request>): Boolean {
        val state = sharing()
        if (wanted.isEmpty() && state.requests.isNullOrEmpty()) return false
        val here = if (wanted.isEmpty()) emptyMap() else notes.whole().notes.associateBy { it.id }
        val names = state.guests.filter { it.mayAdd }.map { it.name }
        val (fine, not) = wanted.partition { request ->
            request.source in names && here[request.item]?.let { fits(request, it) } == true && (request.text == null || request.text.isNotBlank() && request.text.length <= LONGEST_CHANGE && !noteHoldsSecret(request.text))
        }
        val now = clock.millis()
        val removed = state.removed.orEmpty().filter { now - it.at in 0..DAY_MS }
        // Many deletions wait for the owner, also when an AI asks for them one by one.
        val many = fine.filter { it.text == null }.groupBy { it.source }.filter { (source, some) -> some.size + removed.count { it.source == source } >= MANY_DELETED }.keys
        // What waits already goes on waiting, whatever the owner said about the others.
        val asked = state.requests.orEmpty().mapTo(HashSet()) { it.id }
        val (waiting, atOnce) = fine.partition { it.id in asked || it.text == null && it.source in many }
        val done = ArrayList<Request>()
        val failed = ArrayList<Request>()
        for (request in atOnce) try {
            val note = notes.whole().notes.find { it.id == request.item }?.takeIf { fits(request, it) }
            if (note == null) failed += request else {
                carryOut(request, note)
                done += request
            }
        } catch (_: PartFailure) {
            failed += request
        }
        if (waiting != state.requests.orEmpty() || not.isNotEmpty() || atOnce.isNotEmpty()) write(
            sharing().copy(
                requests = waiting, answered = sharing().answered.orEmpty() + (not + done + failed).map { it.id }, removed = removed + done.filter { it.text == null }.map { Removed(it.source, now) },
                done = sharing().done.orEmpty() + done.groupBy { it.source }.map { (source, all) -> Done(source, all.count { it.text != null }, all.count { it.text == null }) },
            ),
        )
        return atOnce.isNotEmpty()
    }

    private class LastRead(val changes: Pair<Long, Long>, val guests: List<String>, val pc: String?, val everything: Everything)

    private var lastRead: LastRead? = null

    /** Reads everything only when something has changed, because this is asked every few seconds. */
    private suspend fun everything(state: State): Everything {
        suspend fun read() = Everything(notes.whole(), state, if (state.pc == null) emptySet() else forgotten())
        val memory = memory ?: return read()
        val changes = memory.changes() to notes.changes()
        val guests = state.guests.map { "${it.id} ${it.mayAdd} ${it.name}" }
        lastRead?.let { if (it.changes == changes && it.guests == guests && it.pc == state.pc) return it.everything }
        return read().also { lastRead = LastRead(changes, guests, state.pc, it) }
    }

    /** What the server should have. */
    private inner class Everything(map: NoteMap, sharing: State, gone: Set<String>) {
        val items = map.notes.map { it.item() }
        private val rest = mapOf(
            "links" to map.links.map { (first, second) -> listOf(first, second) },
            "keys" to sharing.guests.map { mapOf("hash" to it.id, "name" to it.name, "mayAdd" to it.mayAdd) } + listOfNotNull(sharing.pc?.let { mapOf("hash" to it, "name" to PC, "mayAdd" to false, "device" to true) }),
        )
        private val told = gson.toJson(rest + mapOf("all" to items.map { listOf(it["id"], it["hash"]) }, "topics" to map.topics, "made" to map.made.map { it.toList() }.sortedBy { "$it" }, "gone" to gone.sorted(), "layers" to map.layers(), "site" to true))
        val state: String = hash(told)

        fun compared(taken: List<String>, settled: List<Long>, answered: List<String>, fresh: String?) =
            told.dropLast(1) + ",\"taken\":${gson.toJson(taken)},\"settled\":${gson.toJson(settled)}" + (if (answered.isEmpty()) "" else ",\"answered\":${gson.toJson(answered)}") + (fresh?.let { ",\"fresh\":${gson.toJson(mapOf("hash" to hash(it), "key" to it))}" } ?: "") + "}"

        /** For a server from before 0.4.7, which knows no long notes. */
        fun whole(taken: List<String>): String =
            gson.toJson(rest + mapOf("items" to items.map { it - setOf("title", "file", "hash", "from", "byJarvis") + ("text" to (it["text"] as String).take(OLD_LONGEST)) }, "taken" to taken))
    }

    private suspend fun told(now: Everything, state: State, fresh: String?): Map<*, *> {
        // "Is there anything new?" costs next to nothing, so it can be asked often.
        if (!old && now.state == state.sent && state.handled.isEmpty() && state.settled.isNullOrEmpty() && state.answered.isNullOrEmpty()) ask(state, "{\"news\":true}", mayRefuse = true)?.let { return it }
        val reply = ask(state, now.compared(state.handled, state.settled.orEmpty(), state.answered.orEmpty(), fresh), mayRefuse = true)
        // It didn't know that it has everything, so it may have lost the pictures too.
        if (now.state == state.sent) lost = true
        old = reply == null
        if (reply == null) return ask(state, now.whole(state.handled))
        val missing = (reply["missing"] as? List<*>).orEmpty().toSet()
        var batch = mutableListOf<Any>()
        var size = 0
        suspend fun give() {
            if (batch.isNotEmpty()) ask(state, gson.toJson(mapOf("give" to batch)))
            batch = mutableListOf()
            size = 0
        }
        for (item in now.items) if (item["id"] in missing) {
            // Up to three bytes for a letter, as in Hindi.
            val length = (item["text"] as String).length * 3 + 400
            if (size + length > MOST_AT_ONCE) give()
            batch += item
            size += length
        }
        give()
        return reply
    }

    private suspend fun ask(state: State, body: String): Map<*, *> = ask(state, body, mayRefuse = false) ?: throw PartFailure(NOT_WORKING)

    /** Null when the server doesn't understand it and that [mayRefuse] happen. */
    private suspend fun ask(state: State, body: String, mayRefuse: Boolean): Map<*, *>? = try {
        web.ask("${state.address}/owner", mapOf("Authorization" to "Bearer ${state.key}", "Content-Type" to "application/json"), body)
    } catch (refused: Refused) {
        if (mayRefuse && refused.status == 400) null
        else if (refused.status == 409) throw OtherPhone()
        else if (refused.status == 410) throw Moved()
        else if (refused.status == 412) throw NotMoved()
        else throw PartFailure(if (refused.status == 401 && state.main == true) CONNECT_THERE else if (refused.status == 401) "The server doesn’t know this phone. Give it the phone’s code first." else NOT_WORKING)
    }

    private class Added(val id: String, val text: String, val source: String, val created: Long, val links: List<String>)
    private class Used(val hash: String, val used: Long?)
    private class Reply(val added: List<Added>, val keys: List<Used>, val changes: List<*>, val requests: List<Request>, val orders: List<LayerOrder>, val doors: List<Door>)

    /** Anything that isn't as expected is left out. */
    private fun read(reply: Map<*, *>): Reply {
        fun list(value: Any?) = (value as? List<*>).orEmpty()
        return Reply(
            list(reply["added"]).mapNotNull { it as? Map<*, *> }.mapNotNull { item ->
                Added(
                    (item["id"] as? String)?.takeIf { it.length in 1..64 } ?: return@mapNotNull null, item["text"] as? String ?: return@mapNotNull null,
                    item["source"] as? String ?: return@mapNotNull null, (item["created"] as? Number)?.toLong() ?: return@mapNotNull null, list(item["links"]).filterIsInstance<String>(),
                )
            },
            list(reply["keys"]).mapNotNull { it as? Map<*, *> }.mapNotNull { key -> Used(key["hash"] as? String ?: return@mapNotNull null, (key["used"] as? Number)?.toLong()) },
            list(reply["changes"]),
            list(reply["requests"]).mapNotNull { it as? Map<*, *> }.mapNotNull { one ->
                Request(
                    one.id("id") ?: return@mapNotNull null, one.id("item") ?: return@mapNotNull null, one["text"]?.let { it as? String ?: return@mapNotNull null },
                    one["was"] as? String ?: return@mapNotNull null, one["source"] as? String ?: return@mapNotNull null, (one["created"] as? Number)?.toLong() ?: return@mapNotNull null,
                )
            },
            list(reply["orders"]).mapNotNull { it as? Map<*, *> }.mapNotNull { one ->
                fun words(name: String) = one[name] as? String
                LayerOrder(
                    one.id("id") ?: return@mapNotNull null, words("op") ?: return@mapNotNull null, one.id("shelf") ?: return@mapNotNull null, words("source") ?: return@mapNotNull null,
                    ids(one["ids"]), words("name"), one.id("inside"), words("goal"), words("step"), words("due"),
                )
            },
            list(reply["doors"]).mapNotNull { it as? Map<*, *> }.mapNotNull { one ->
                Door(
                    one.id("id") ?: return@mapNotNull null, one["op"] as? String ?: return@mapNotNull null, (one["hash"] as? String)?.takeIf(KEY_HASH::matches) ?: return@mapNotNull null,
                    (one["name"] as? String)?.takeIf { it.isNotBlank() && it.length <= LONGEST_NAME } ?: return@mapNotNull null, one["mayAdd"] == true,
                )
            },
        )
    }

    private fun sharing() = saved()?.takeIf { it.on } ?: throw PartFailure("Switch sharing on first.")

    /** Makes a key if there is none. Only for what the owner asks for, because a new key would shut the phone out of its server. */
    private fun state(): State = saved() ?: State(newKey()).also(::write)
    private fun write(state: State) = store.write(gson.toJson(state))
    /** It is asked for often, and with thousands of memories it is long. */
    @Volatile private var parsed: Pair<String, State>? = null
    private fun saved(): State? = store.read()?.let { text ->
        parsed?.let { if (it.first == text) return it.second }
        try {
            gson.fromJson(text, State::class.java)?.also { parsed = text to it }
        } catch (_: JsonParseException) {
            null
        }
    }

    private companion object {
        const val LONGEST_NAME = 40
        const val LONGEST_NOTE = 2_000

        /** A long note may be changed too. */
        const val LONGEST_CHANGE = 20_000
        const val DAY_MS = 24 * 60 * 60_000L
        const val MOST_GUESTS = 20
        const val MOST_ROUNDS = 40
        const val PC = "PC"

        /** The server may have to wake up first, and then to work out where a whole file lies in meaning. */
        const val PATIENCE_MS = 50_000
        const val MOST_PLACINGS = 60
        const val OLD_LONGEST = 4_000

        /** Vercel turns away anything over 4.5 MB. */
        const val MOST_AT_ONCE = 3_000_000
        const val NOT_WORKING = "The server that shares your memory isn’t working just now."
        val KEY_HASH = Regex("[0-9a-f]{64}")

        /** What the website shows for another phone. */
        val LINE_WITH_KEY = Regex("/?#([\\w-]{43})\\s*$")
        val random = SecureRandom()

        fun newKey(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))
    }
}

/** Memories and the key only ever travel encrypted. */
internal fun serverAddress(address: String): String {
    val place = try {
        URI(address.trim().trimEnd('/').removeSuffix("/mcp").removeSuffix("/owner"))
    } catch (_: URISyntaxException) {
        null
    }
    if (place?.scheme != "https" || place.host.isNullOrEmpty() || place.rawUserInfo != null || place.rawQuery != null || place.rawFragment != null) {
        throw PartFailure("That isn’t a server address. It starts with “https://”.")
    }
    return place.toString()
}
