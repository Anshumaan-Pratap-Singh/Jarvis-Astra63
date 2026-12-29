package dev.jarvis.astra63.core.sharing

import com.google.gson.JsonParseException
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.knowledge.Refused
import dev.jarvis.astra63.core.knowledge.Web
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.notes.LinkedNotes
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps what Jarvis remembers on the PC the same as on the phone, through the owner's own server (see [Twin]).
 *
 * What the owner does here is sent there, and the PC takes over what is there. While the phone has the main copy, it decides
 * what becomes of that (see [FromPc]). Only what was forgotten on purpose is ever deleted on the other device. Anything that is merely missing
 * there is sent again, so a lost or an empty memory on one device can't empty the other.
 */
class OnPc(
    private val memory: LongTermMemory, private val notes: LinkedNotes, private val store: SharingStore,
    open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    private data class State(
        val address: String, val key: String?, val known: Map<String, Known>? = null, val links: Set<Pair<String, String>>? = null, val stamp: String? = null, val at: Long? = null,
    )

    private val twin = Twin(memory, notes)
    private val web = Web(open, patienceMs = 50_000)
    private val lock = Mutex()
    private var idle: Pair<Pair<Long, Long>, State>? = null
    @Volatile private var parsed: Pair<String, State>? = null

    /** Which key the PC has, so that the phone can tell whether it still needs one. Empty when it has none that works. */
    val keyId: String get() = saved()?.key?.let(::hash).orEmpty()
    val isOn: Boolean get() = saved()?.key != null

    /** When both were last the same, or null. */
    val lastAtMs: Long? get() = saved()?.takeIf { it.key != null }?.at

    /** The phone has given the PC a key of its own. */
    suspend fun join(address: String, key: String) = lock.withLock {
        val place = serverAddress(address)
        // What is known stays, because this is nearly always the same memory as before.
        write((saved() ?: State(place, key)).copy(address = place, key = key, stamp = null, at = null))
    }

    /** Stops, and keeps everything that is here. */
    suspend fun leave(): Unit = lock.withLock { saved()?.let { write(it.copy(key = null, at = null)) } }

    /** Returns whether anything here has changed. Does nothing until the phone has given the PC a key. */
    suspend fun sync(nowMs: Long = System.currentTimeMillis()): Boolean = lock.withLock {
        var changed = false
        for (round in 1..MOST_ROUNDS) {
            val state = saved()?.takeIf { it.key != null } ?: return@withLock changed
            val sent = send(state)
            val reply = ask(sent, mapOf("since" to sent.stamp, "have" to sent.known.orEmpty().map { (id, known) -> listOf(id, known.there) }))
            if (reply["items"] == null) {
                if (sent != state || sent.at == null || nowMs - sent.at > AT_LEAST_MS) write(sent.copy(at = nowMs))
                return@withLock changed
            }
            val taken = twin.take(sent.both(), reply)
            changed = changed || taken.changed
            write(sent.with(taken.both).copy(at = nowMs))
            if (taken.done) break
        }
        changed
    }

    /** Tells the phone what the owner did here since the last time. */
    private suspend fun send(before: State): State {
        val changes = memory.changes() to notes.changes()
        // Nothing was done here since nothing was left to send, so there is no need to read everything again.
        if (idle?.let { it.first == changes && it.second == before } == true) return before
        return sendAll(before).also { if (it == before) idle = changes to it }
    }

    private suspend fun sendAll(before: State): State {
        val sent = twin.send(before.both(), { changes -> ask(before, mapOf("changes" to changes)) }) { write(before.with(it)) }
        return if (sent == before.both()) before else before.with(sent)
    }

    private fun State.both() = Both(known.orEmpty(), links.orEmpty(), stamp)
    private fun State.with(both: Both) = copy(known = both.known, links = both.links, stamp = both.stamp)

    private suspend fun ask(state: State, what: Map<String, Any?>): Map<*, *> = try {
        web.ask("${state.address}/owner", mapOf("Authorization" to "Bearer ${state.key}", "Content-Type" to "application/json"), gson.toJson(what))
    } catch (refused: Refused) {
        if (refused.status == 401) {
            // The owner stopped sharing on the phone, or removed this PC there.
            saved()?.let { write(it.copy(key = null, at = null)) }
            throw PartFailure("Your phone no longer shares its memory with this PC.")
        }
        throw PartFailure("The server that shares your memory isn’t working just now.")
    }

    private fun write(state: State) = store.write(gson.toJson(state))
    /** It is asked for every few seconds, and with thousands of memories it is long. */
    private fun saved(): State? = store.read()?.let { text ->
        parsed?.let { if (it.first == text) return it.second }
        try {
            gson.fromJson(text, State::class.java)?.also { parsed = text to it }
        } catch (_: JsonParseException) {
            null
        }
    }

    private companion object {
        const val MOST_ROUNDS = 40

        /** How often to write down that nothing is new. */
        const val AT_LEAST_MS = 60_000L
    }
}
