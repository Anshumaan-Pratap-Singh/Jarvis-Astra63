package dev.jarvis.astra63.core.sharing

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.memory.Placed
import dev.jarvis.astra63.core.memory.holdsSecret
import dev.jarvis.astra63.core.notes.LinkedNotes

/** @property there The hash of what the server has, and [here] of what was here when that came. An empty one has to be sent. */
internal data class Known(val there: String, val here: String)

/** What a device knows about the server: every item, every link, and the [stamp] of when it had taken everything over. */
internal data class Both(val known: Map<String, Known>, val links: Set<Pair<String, String>>, val stamp: String?)

/**
 * Keeps what is on this device the same as on the server, for the PC and, once the server holds the main copy, for the phone.
 *
 * Only what was forgotten on purpose is ever deleted on the other side. Anything that is merely missing there is sent
 * again, so a lost or an empty memory on one side can't empty the other.
 *
 * @param clears Whether a fact takes the place of what it says anew, such as another home town. One device does this for all.
 */
internal class Twin(private val memory: LongTermMemory, private val notes: LinkedNotes, private val clears: Boolean = false) {
    /**
     * Sends what the owner did here since [before].
     *
     * @param give Sends some changes, and [keep] writes down what the server knows by then, so that nothing is sent twice when this is cut off.
     */
    suspend fun send(before: Both, give: suspend (List<Map<String, Any?>>) -> Unit, keep: (Both) -> Unit): Both {
        val map = notes.whole()
        val gone = memory.gone() + notes.gone()
        val known = HashMap(before.known)
        val links = HashSet(before.links)
        val here = map.notes.associateBy { it.id }
        val hashes = here.mapValues { it.value.hash }
        // What went without having been forgotten comes back from the server.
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

        fun now() = Both(HashMap(known), HashSet(links), stamp)
        var from = 0
        while (from < changes.size) {
            var size = 0L
            val batch = changes.drop(from).takeWhile { (change, _) ->
                size += 400 + ((change["put"] as? Map<*, *>)?.get("text") as? String).orEmpty().length * 3
                size <= MOST_AT_ONCE || size == 0L
            }.take(MOST_CHANGES).ifEmpty { changes.subList(from, from + 1) }
            give(batch.map { it.first })
            batch.forEach { it.second() }
            // If this is cut off, whatever has arrived isn't sent twice.
            keep(now())
            from += batch.size
        }
        return now()
    }

    /** @property done Whether the server and this device had the same then. @property new What came that wasn't here before. */
    class Taken(val both: Both, val changed: Boolean, val done: Boolean, val new: List<Note>)

    /** Takes over what the server said. */
    suspend fun take(before: Both, reply: Map<*, *>): Taken {
        val map = notes.whole()
        val here = map.notes.associateByTo(HashMap()) { it.id }
        val forgottenHere = memory.gone() + notes.gone()
        val known = HashMap(before.known)
        val open = ids(reply["open"]).toSet()
        var changed = false
        var done = reply["more"] != true

        val dropped = mutableListOf<Note>()
        for (id in ids(reply["gone"])) {
            val note = here[id]
            // A note that was just rewritten here is worth more than its deletion, so the server gets it back.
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
                // Changed here since it was sent. The server hears of it in the next round.
                was == null || old.hash != was.here -> done = false
                // The phone has an older one, as after a backup.
                note.updatedAtMs < old.updatedAtMs -> {
                    known[note.id] = Known(note.hash, "")
                    done = false
                }
                else -> placing += note to old
            }
        }
        val new = mutableListOf<Note>()
        val unwanted = mutableListOf<String>()
        for ((one, how) in place(placing, asIs = !clears)) when (how) {
            Placed.Kept -> {
                known[one.first.id] = Known(one.first.hash, one.first.hash)
                here[one.first.id] = one.first
                if (one.second == null) new += one.first
                changed = true
            }
            Placed.Changed -> done = false
            // It is here already, or something newer about the same is, so the server is told that this one isn't wanted.
            else -> if (clears && one.first.fact && !holdsSecret(one.first.text)) {
                one.second?.let { memory.drop(listOf(it.memory())) }
                here -= one.first.id
                unwanted += one.first.id
                known[one.first.id] = Known(one.first.hash, one.first.hash)
                done = false
            }
        }
        if (unwanted.isNotEmpty()) memory.turnDown(unwanted)

        val there = pairs(reply["links"])
        val made = pairs(reply["made"])
        val now = map.links.mapNotNull { pair(it.toList()) }.toSet()
        val links = before.links
        fun both(link: Pair<String, String>, fine: (String) -> Boolean) = fine(link.first) && fine(link.second)
        val add = there.filter { it !in now && it !in links && both(it, here::containsKey) }
        // Only when both ends are there does a missing link mean that the owner took it away.
        val remove = links.filter { it !in there && it in now && both(it) { id -> id in known && id !in open } }
        notes.relink(add, made, remove)
        changed = changed || add.isNotEmpty() || remove.isNotEmpty()
        val kept = there.filterTo(HashSet()) { it in links || it in now || it in add } + links.filter { it !in there && !both(it) { id -> id !in open } }
        notes.group((reply["topics"] as? List<*>).orEmpty().mapNotNull(::topicFrom))
        // Only once everything has been taken is there nothing to ask for.
        return Taken(Both(known, kept, (reply["stamp"] as? String).takeIf { done }), changed, done, new)
    }

    /**
     * Brings this device and the server together when it isn't known what either had before: for one that was just connected
     * or set up anew. The server's copy counts, except where something was changed here later. What only this device has is
     * sent with the next [send], and nothing is ever deleted on the server.
     *
     * @param ask Gets the ids and hashes of what is here, and gives the server's answer.
     */
    suspend fun join(ask: suspend (List<List<String>>) -> Map<*, *>): Pair<Both, Map<*, *>> {
        val map = notes.whole()
        val here = map.notes.associateByTo(HashMap()) { it.id }
        val have = here.mapValuesTo(HashMap()) { it.value.hash }
        val items = LinkedHashMap<String, Note>()
        var reply: Map<*, *>
        do {
            reply = ask(have.map { (id, hash) -> listOf(id, hash) })
            val some = (reply["items"] as? List<*>).orEmpty().mapNotNull(::noteFrom)
            for (note in some) {
                items[note.id] = note
                have[note.id] = note.hash
            }
        } while (reply["more"] == true && some.isNotEmpty())

        val gone = ids(reply["gone"]).toSet()
        val dropped = here.values.filter { it.id in gone && it.id !in items }
        if (dropped.isNotEmpty()) {
            memory.drop(dropped.filter { it.fact }.map { it.memory() })
            notes.drop(dropped.filterNot { it.fact })
            dropped.forEach { here -= it.id }
        }
        val known = HashMap<String, Known>()
        val only = ids(reply["lost"]).toSet() + gone
        for ((id, hash) in have) if (id !in only) known[id] = Known(hash, if (id in items) "" else hash)
        val placing = items.values.filter { it.updatedAtMs >= (here[it.id]?.updatedAtMs ?: 0) }.map { it to here[it.id] }
        for ((one, how) in place(placing, asIs = true)) if (how == Placed.Kept) {
            known[one.first.id] = Known(one.first.hash, one.first.hash)
            here[one.first.id] = one.first
        } else if (one.second == null) known -= one.first.id

        val there = pairs(reply["links"])
        val now = map.links.mapNotNull { pair(it.toList()) }.toSet()
        notes.relink(there - now, pairs(reply["made"]), now.filter { it !in there && it.first in known && it.second in known })
        notes.group((reply["topics"] as? List<*>).orEmpty().mapNotNull(::topicFrom))
        return Both(known, there.filterTo(HashSet()) { it.first in here && it.second in here }, null) to reply
    }

    private suspend fun place(some: List<Pair<Note, Note?>>, asIs: Boolean): List<Pair<Pair<Note, Note?>, Placed>> {
        val (facts, others) = some.partition { it.first.fact }
        return facts.zip(if (facts.isEmpty()) emptyList() else memory.place(facts.map { (new, old) -> new.memory() to old?.memory() }, asIs)) +
            others.zip(if (others.isEmpty()) emptyList() else notes.place(others, asIs = true))
    }

    private companion object {
        const val MOST_CHANGES = 2_000
        const val MOST_AT_ONCE = 3_000_000L
    }
}
