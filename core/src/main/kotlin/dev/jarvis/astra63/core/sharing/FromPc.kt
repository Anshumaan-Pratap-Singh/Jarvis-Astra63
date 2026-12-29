package dev.jarvis.astra63.core.sharing

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.memory.Placed
import dev.jarvis.astra63.core.notes.LinkedNotes
import java.util.UUID

/**
 * Does on the phone what the owner did on the PC, or on the memory server's own page.
 *
 * Nothing is lost when both changed the same thing before they heard of each other. The later wording of a note counts, and
 * the other one is kept as a note beside it. A deleted note comes back if the other device had just rewritten it. Something
 * that the owner wanted forgotten stays forgotten, whatever the other device knew.
 */
internal class FromPc(private val memory: LongTermMemory, private val notes: LinkedNotes) {
    /** Returns which of [changes] have been dealt with. Doing one twice does no harm, because the server may not hear that it was done. */
    suspend fun settle(changes: List<*>): List<Long> {
        val map = notes.whole()
        val here = map.notes.associateByTo(HashMap()) { it.id }
        val gone = memory.gone() + notes.gone()
        // Something that is here already has another id on the PC, until the PC hears of it.
        val called = HashMap<String, String>()
        val settled = mutableListOf<Long>()
        val dropped = mutableListOf<Note>()
        suspend fun drop() {
            memory.drop(dropped.filter { it.fact }.map { it.memory() })
            notes.drop(dropped.filterNot { it.fact })
            dropped.clear()
        }
        for (change in changes) {
            if (change !is Map<*, *>) continue
            val at = (change["at"] as? Number)?.toLong() ?: continue
            val id = change.id("drop")
            val sent = if (id == null) noteFrom(change["put"]) else null
            // The page doesn't know the PC's hashes, so it says which words the owner saw there.
            val base = change["base"] as? String ?: here[id ?: sent?.id]?.takeIf { hash(it.text) == change["was"] }?.hash ?: (change["was"] as? String)
            if (id != null) {
                val old = here[id]
                if (old == null) turnDown(id)
                else if (old.fact || old.hash == base) {
                    dropped += old
                    here -= id
                }
            } else {
                drop()
                if (sent != null) {
                    if (!put(sent, base, here, sent.id in gone, called)) continue
                } else {
                    fun known(link: Any?) = pair(link)?.let { (one, other) -> (called[one] ?: one) to (called[other] ?: other) }?.takeIf { it.first != it.second }
                    known(change["link"])?.let { link -> notes.relink(listOf(link).mapNotNull { pair(it.toList()) }, if (change["made"] == true) setOfNotNull(pair(link.toList())) else emptySet(), emptyList()) }
                    known(change["unlink"])?.let { (one, other) -> if (one in here && other in here) notes.unlink(one, other) }
                }
            }
            settled += at
        }
        drop()
        return settled
    }

    /** Returns false when it changed here at this very moment, so that it has to be looked at again. */
    private suspend fun put(sent: Note, base: String?, here: MutableMap<String, Note>, gone: Boolean, called: MutableMap<String, String>): Boolean {
        val old = here[sent.id]
        when {
            old == null -> if (gone && (sent.fact || base == null)) return true
            old.hash == sent.hash -> return true
            old.fact != sent.fact -> return true
            old.hash != base -> {
                val later = sent.updatedAtMs > old.updatedAtMs
                if (!old.fact && old.text != sent.text) keepBeside(if (later) old else sent, here)
                if (!later) return true
            }
        }
        when (val placed = place(sent, old)) {
            Placed.Changed -> return false
            Placed.Kept -> here[sent.id] = sent
            else -> {
                if (placed is Placed.Same) called[sent.id] = placed.id
                // What it said before isn't what the owner wants any more.
                if (old != null) {
                    if (old.fact) memory.drop(listOf(old.memory())) else notes.drop(listOf(old))
                    here -= old.id
                }
                turnDown(sent.id)
            }
        }
        return true
    }

    private suspend fun place(note: Note, instead: Note?): Placed =
        if (note.fact) memory.place(listOf(note.memory() to instead?.memory()), asIs = false).single() else notes.place(listOf(note to instead), asIs = false).single()

    /** Always under the same id, so that it is there only once however often this is done. */
    private suspend fun keepBeside(note: Note, here: MutableMap<String, Note>) {
        val beside = note.copy(id = UUID.nameUUIDFromBytes("${note.id} ${note.hash}".toByteArray()).toString())
        if (beside.id in here || beside.id in notes.gone() || here.values.any { !it.fact && it.id != note.id && it.text == note.text }) return
        // It is added before the other wording takes its place, so that it is never missing.
        if (notes.place(listOf(beside to null), asIs = true).single() != Placed.Kept) return
        here[beside.id] = beside
        notes.relink(setOfNotNull(pair(listOf(note.id, beside.id))), setOfNotNull(pair(listOf(note.id, beside.id))), emptyList())
    }

    /** The PC hears of it as something that was forgotten here. */
    private suspend fun turnDown(id: String) = memory.turnDown(listOf(id))
}
