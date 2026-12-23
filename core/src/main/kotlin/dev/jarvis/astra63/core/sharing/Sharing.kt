package dev.jarvis.astra63.core.sharing

import com.google.gson.Gson
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.knowledge.Refused
import dev.jarvis.astra63.core.knowledge.Web
import dev.jarvis.astra63.core.memory.noteHoldsSecret
import dev.jarvis.astra63.core.notes.LinkedNotes
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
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

/** Where [Sharing] keeps what it knows between runs. It holds the phone's key, so it must be stored encrypted. */
interface SharingStore {
    fun read(): String?
    fun write(state: String)
}

/**
 * Lets other AIs use what Jarvis remembers, through a small server that the owner has (see `shared-memory/`). Off until
 * the owner starts it.
 *
 * Each [sync] sends every memory and note and replaces what the server had, so forgetting reaches it too. What other AIs
 * added comes back as notes. The phone's copy is always the real one.
 */
class Sharing(
    private val notes: LinkedNotes,
    private val store: SharingStore,
    open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    /**
     * @property handled Additions that were taken over or turned down, until the server has heard of it. Without them, a
     * note that the owner deletes in between would come back.
     */
    private data class State(
        val key: String, val address: String? = null, val on: Boolean = false, val guests: List<Guest> = emptyList(), val handled: List<String> = emptyList(),
    )

    private val web = Web(open)
    private val gson = Gson()
    private val lock = Mutex()

    val isOn: Boolean get() = saved()?.on == true
    val guests: List<Guest> get() = saved()?.guests.orEmpty()

    /** Where other AIs connect, or null while sharing is off. */
    val guestAddress: String? get() = saved()?.takeIf { it.on }?.let { "${it.address}/mcp" }

    /** What the server must know to recognise this phone. It is no secret: the phone's key can't be worked out from it. */
    suspend fun phoneCode(): String = lock.withLock { hash(state().key) }

    /** Starts sharing through the server at [address], and sends it everything. */
    suspend fun start(address: String): List<Note> = lock.withLock {
        val place = checked(address)
        val before = state()
        // Kept first, so that a sync that is cut off can still be found and deleted.
        write(before.copy(address = place, on = true))
        try {
            exchange()
        } catch (failure: Exception) {
            write(before)
            throw failure
        }
    }

    /** Deletes everything on the server and stops. If the server can't be reached, sharing stays on, because its copy is still there. */
    suspend fun stop() = lock.withLock {
        val state = saved()?.takeIf { it.on } ?: return@withLock
        ask(state, JsonObject().apply { addProperty("wipe", true) }.toString())
        write(state.copy(on = false, guests = emptyList(), handled = emptyList()))
    }

    /** Lets another AI in, and returns its key. This is the only time that the key can be read. */
    suspend fun allow(name: String, mayAdd: Boolean): String = lock.withLock {
        val state = sharing()
        val called = name.trim()
        if (called.isEmpty() || called.length > LONGEST_NAME) throw PartFailure("Give it a name of up to $LONGEST_NAME letters.")
        if (state.guests.any { it.name.equals(called, ignoreCase = true) }) throw PartFailure("$called already has a key. Cancel that one first to make a new one.")
        if (state.guests.size >= MOST_GUESTS) throw PartFailure("$MOST_GUESTS keys is the most. Cancel one that you no longer use.")
        val key = newKey()
        write(state.copy(guests = state.guests + Guest(hash(key), called, mayAdd)))
        try {
            exchange()
        } catch (failure: Exception) {
            write(state)
            throw failure
        }
        key
    }

    /** Shuts an AI out. If the server can't be reached, the key still works there until the next [sync], and this throws. */
    suspend fun cancel(guest: Guest): Unit = lock.withLock {
        val state = sharing()
        write(state.copy(guests = state.guests.filter { it.id != guest.id }))
        exchange()
    }

    /** Sends what changed here, and returns what other AIs added since. Does nothing while sharing is off. */
    suspend fun sync(): List<Note> = lock.withLock { if (isOn) exchange() else emptyList() }

    private suspend fun exchange(): List<Note> {
        val added = mutableListOf<Note>()
        // The second round tells the server what the first one took. More rounds are only needed after a flood.
        for (round in 1..MOST_ROUNDS) {
            val state = sharing()
            val reply = read(ask(state, everything(state)))
            write(state.copy(handled = emptyList(), guests = state.guests.map { guest -> guest.copy(usedAtMs = reply.keys.firstOrNull { it.hash == guest.id }?.used ?: guest.usedAtMs) }))
            if (reply.added.isEmpty()) break
            val names = state.guests.map { it.name }
            // Only AIs with a key can add, but the reply comes from outside all the same.
            val fine = reply.added.filter { it.source in names && it.text.isNotBlank() && it.text.length <= LONGEST_NOTE && !noteHoldsSecret(it.text) }
                .map { Note(it.id, it.text.trim(), it.created, it.created, from = it.source) }
            notes.restore(fine, reply.added.flatMap { item -> item.links.map { item.id to it } })
            write(sharing().copy(handled = reply.added.map { it.id }))
            added += fine
        }
        return added
    }

    private suspend fun everything(state: State): String {
        val map = notes.linked()
        return gson.toJson(
            mapOf(
                "items" to map.notes.map { mapOf("id" to it.id, "kind" to if (it.fact) "fact" else "note", "text" to it.text, "created" to it.createdAtMs, "updated" to it.updatedAtMs) },
                "links" to map.links.map { (first, second) -> listOf(first, second) },
                "keys" to state.guests.map { mapOf("hash" to it.id, "name" to it.name, "mayAdd" to it.mayAdd) },
                "taken" to state.handled,
            ),
        )
    }

    private suspend fun ask(state: State, body: String): Map<*, *> = try {
        web.ask("${state.address}/owner", mapOf("Authorization" to "Bearer ${state.key}", "Content-Type" to "application/json"), body)
    } catch (refused: Refused) {
        throw PartFailure(if (refused.status == 401) "The server doesn’t know this phone. Give it the phone’s code first." else "The server that shares your memory isn’t working just now.")
    }

    private class Added(val id: String, val text: String, val source: String, val created: Long, val links: List<String>)
    private class Used(val hash: String, val used: Long?)
    private class Reply(val added: List<Added>, val keys: List<Used>)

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
        )
    }

    private fun sharing() = saved()?.takeIf { it.on } ?: throw PartFailure("Switch sharing on first.")

    /** Makes a key if there is none. Only for what the owner asks for, because a new key would shut the phone out of its server. */
    private fun state(): State = saved() ?: State(newKey()).also(::write)
    private fun write(state: State) = store.write(gson.toJson(state))
    private fun saved(): State? = store.read()?.let {
        try {
            gson.fromJson(it, State::class.java)
        } catch (_: JsonParseException) {
            null
        }
    }

    private companion object {
        const val LONGEST_NAME = 40
        const val LONGEST_NOTE = 2_000
        const val MOST_GUESTS = 20
        const val MOST_ROUNDS = 6
        val random = SecureRandom()

        fun newKey(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(32).also(random::nextBytes))
        fun hash(key: String) = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }

        /** Memories and the key only ever travel encrypted. */
        fun checked(address: String): String {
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
    }
}
