package dev.jarvis.astra63.core.sharing

import com.google.gson.JsonParseException
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.knowledge.Refused
import dev.jarvis.astra63.core.knowledge.Web
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.memory.Placed
import dev.jarvis.astra63.core.notes.LinkedNotes
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Keeps what Jarvis remembers on the PC the same as on the phone, through the owner's own server.
 *
 * What the owner does here is sent to the phone, which decides what becomes of it (see [FromPc]), and the PC takes over what
 * the phone has. Only what was forgotten on purpose is ever deleted on the other device. Anything that is merely missing
 * there is sent again, so a lost or an empty memory on one device can't empty the other.
 */
class OnPc(
    private val memory: LongTermMemory, private val notes: LinkedNotes, private val store: SharingStore,
    open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    /** @property there The hash of what the phone has, and [here] of what was here when that came. An empty one has to be sent. */
    private data class Known(val there: String, val here: String)

    private data class State(
        val address: String, val key: String?, val known: Map<String, Known>? = null, val links: Set<Pair<String, String>>? = null, val stamp: String? = null, val at: Long? = null,
    )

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
            val taken = take(sent, reply)
            changed = changed || taken.changed
            write(taken.state.copy(at = nowMs))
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
        val map = notes.whole()
        val gone = memory.gone() + notes.gone()
        val known = HashMap(before.known.orEmpty())
        val links = HashSet(before.links.orEmpty())
        val here = map.notes.associateBy { it.id }
        val hashes = here.mapValues { it.value.hash }
        // What went without having been forgotten comes back from the phone.
        val stamp = before.stamp.takeUnless { known.keys.removeAll { it !in here && it !in gone } }

        val changes = mutableListOf<Pair<Map<String, Any?>, () -> Unit>>()
        for (note in map.notes) {
            val hash = hashes.getValue(note.id)
            val was = known[note.id]
            if (was?.here != hash) changes += mapOf("put" to note.item(), "base" to was?.there?.ifEmpty { null }) to { known[note.id] = Known(hash, hash) }
        }
        for ((id, was) in known.filterKeys { it !in here }) changes += mapOf("drop" to id, "base" to was.there) to { known -= id }
        val joined = map.links.mapNotNull { pair(it.toList()) }.toSet()
        val made = map.made.mapNotNull { pair(it.toList()) }.toSet()
        for (link in joined - links) changes += mapOf("link" to link.toList(), "made" to (link in made)) to { links += link }
        val parted = notes.parted()
        for (link in links - joined) if (link in parted) changes += mapOf("unlink" to link.toList()) to { links -= link } else links -= link

        fun now() = before.copy(known = HashMap(known), links = HashSet(links), stamp = stamp)
        var from = 0
        while (from < changes.size) {
            var size = 0L
            val batch = changes.drop(from).takeWhile { (change, _) ->
                size += 400 + ((change["put"] as? Map<*, *>)?.get("text") as? String).orEmpty().length * 3
                size <= MOST_AT_ONCE || size == 0L
            }.take(MOST_CHANGES).ifEmpty { changes.subList(from, from + 1) }
            ask(before, mapOf("changes" to batch.map { it.first }))
            batch.forEach { it.second() }
            // If this is cut off, whatever has arrived isn't sent twice.
            write(now())
            from += batch.size
        }
        return now()
    }

    private class Taken(val state: State, val changed: Boolean, val done: Boolean)

    private suspend fun take(before: State, reply: Map<*, *>): Taken {
        val map = notes.whole()
        val here = map.notes.associateByTo(HashMap()) { it.id }
        val forgottenHere = memory.gone() + notes.gone()
        val known = HashMap(before.known.orEmpty())
        val open = ids(reply["open"]).toSet()
        var changed = false
        var done = reply["more"] != true

        val dropped = mutableListOf<Note>()
        for (id in ids(reply["gone"])) {
            val note = here[id]
            // A note that was just rewritten here is worth more than its deletion, so the phone gets it back.
            if (note != null && !note.fact && note.hash != known[id]?.here) done = false
            else {
                note?.let { dropped += it }
                known -= id
            }
        }
        if (dropped.isNotEmpty()) {
            memory.drop(dropped.filter { it.fact }.map { it.memory() })
            notes.drop(dropped.filterNot { it.fact })
            dropped.forEach { here -= it.id }
            changed = true
        }
        val lost = ids(reply["lost"])
        known -= lost.toSet()
        if (lost.isNotEmpty()) done = false

        val placing = mutableListOf<Pair<Note, Note?>>()
        for (note in (reply["items"] as? List<*>).orEmpty().mapNotNull(::noteFrom)) {
            val old = here[note.id]
            val was = known[note.id]
            when {
                old == null -> if (was != null && note.id in forgottenHere) done = false else placing += note to null
                old.hash == note.hash -> known[note.id] = Known(note.hash, note.hash)
                // Changed here since it was sent. The phone hears of it in the next round.
                was == null || old.hash != was.here -> done = false
                // The phone has an older one, as after a backup.
                note.updatedAtMs < old.updatedAtMs -> {
                    known[note.id] = Known(note.hash, "")
                    done = false
                }
                else -> placing += note to old
            }
        }
        val (facts, others) = placing.partition { it.first.fact }
        val placed = facts.zip(if (facts.isEmpty()) emptyList() else memory.place(facts.map { (new, old) -> new.memory() to old?.memory() }, asIs = true)) +
            others.zip(if (others.isEmpty()) emptyList() else notes.place(others, asIs = true))
        for ((one, how) in placed) when (how) {
            Placed.Kept -> {
                known[one.first.id] = Known(one.first.hash, one.first.hash)
                here[one.first.id] = one.first
                changed = true
            }
            Placed.Changed -> done = false
            else -> Unit
        }

        val there = pairs(reply["links"])
        val made = pairs(reply["made"])
        val now = map.links.mapNotNull { pair(it.toList()) }.toSet()
        val links = before.links.orEmpty()
        fun both(link: Pair<String, String>, fine: (String) -> Boolean) = fine(link.first) && fine(link.second)
        val add = there.filter { it !in now && it !in links && both(it, here::containsKey) }
        // Only when both ends are there does a missing link mean that the owner took it away.
        val remove = links.filter { it !in there && it in now && both(it) { id -> id in known && id !in open } }
        notes.relink(add, made, remove)
        changed = changed || add.isNotEmpty() || remove.isNotEmpty()
        val kept = there.filterTo(HashSet()) { it in links || it in now || it in add } + links.filter { it !in there && !both(it) { id -> id !in open } }
        notes.group((reply["topics"] as? List<*>).orEmpty().mapNotNull(::topicFrom))
        // Only once everything has been taken is there nothing to ask for.
        return Taken(before.copy(known = known, links = kept, stamp = (reply["stamp"] as? String).takeIf { done }), changed, done)
    }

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
        const val MOST_CHANGES = 2_000
        const val MOST_AT_ONCE = 3_000_000L

        /** How often to write down that nothing is new. */
        const val AT_LEAST_MS = 60_000L
    }
}
