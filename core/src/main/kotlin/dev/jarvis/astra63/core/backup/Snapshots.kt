package dev.jarvis.astra63.core.backup

import com.google.gson.Gson
import com.google.gson.JsonParseException
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import java.io.File
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.YearMonth
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** What there was on one day. */
data class Snapshot(val takenAtMs: Long, val notes: Int, val memories: Int)

/** How a note read before it was changed. */
data class Earlier(val takenAtMs: Long, val title: String?, val text: String)

/**
 * Keeps how the notes and memories were, once a month for a year, so that something deleted or changed by mistake can be
 * brought back. They stay on this phone, so they are no use when it is lost: that is what a backup is for.
 *
 * Forgetting is still forgetting. A memory that the owner has told Jarvis to forget goes from the snapshots too, see [forget].
 *
 * @param folder Private to Jarvis. The PDFs and pictures of deleted notes wait in it for as long as a snapshot has the note.
 */
class Snapshots(private val folder: File, private val clock: Clock = Clock.systemDefaultZone()) {
    // Gson fills these in without a constructor, so a field that a damaged file leaves out is null whatever its type says.
    private class Kept(val takenAtMs: Long, val notes: List<Note>?, val memories: List<Memory>?, val links: List<List<String>>?, val made: List<List<String>>?, val shelves: List<Shelf>? = null)

    private val gson = Gson()
    private val waiting = File(folder, "files")

    /** Newest first. */
    @Synchronized fun all(): List<Snapshot> = files().mapNotNull(::read).map { Snapshot(it.takenAtMs, it.notes.orEmpty().size, it.memories.orEmpty().size) }

    /** Whether this month has none yet. */
    @Synchronized fun due(): Boolean {
        val newest = files().firstOrNull()?.name?.substringBefore('.')?.toLongOrNull() ?: return true
        return YearMonth.from(Instant.ofEpochMilli(newest).atZone(clock.zone)) < YearMonth.now(clock)
    }

    @Synchronized fun take(notes: NoteMap, memories: List<Memory>) {
        val own = notes.notes.filterNot { it.fact }
        if (own.isEmpty() && memories.isEmpty()) return
        val now = clock.millis()
        write(File(folder, "$now.json.gz"), Kept(now, own, memories, notes.links.map { it.toList() }, notes.made.map { it.toList() }, notes.shelves))
        files().drop(MOST).forEach(File::delete)
        tidy()
    }

    /** Everything in the snapshot of [takenAtMs], or null when it is gone. */
    @Synchronized fun open(takenAtMs: Long): Pair<NoteMap, List<Memory>>? = read(File(folder, "$takenAtMs.json.gz"))?.let { kept ->
        fun pairs(links: List<List<String>>?) = links.orEmpty().filter { it.size == 2 }.map { (first, second) -> first to second }
        NoteMap(kept.notes.orEmpty(), pairs(kept.links), made = pairs(kept.made).toSet(), shelves = kept.shelves.orEmpty()) to kept.memories.orEmpty()
    }

    /** How [note] read before, newest first, without what it says now or said twice. */
    @Synchronized fun earlier(note: Note): List<Earlier> = files().mapNotNull(::read)
        .mapNotNull { kept -> kept.notes.orEmpty().find { it.id == note.id }?.let { Earlier(kept.takenAtMs, it.title, it.text) } }
        .distinctBy { it.text }.filter { it.text != note.text }

    /** Takes these memories out of every snapshot, or all of them when null. Notes stay. */
    fun forget(memories: List<String>?) {
        val all = synchronized(this) { files().mapNotNull(::read).flatMap { it.memories.orEmpty() } }
        // It may have read differently in another month.
        val gone = if (memories == null) null else all.filter { it.text in memories }.mapTo(HashSet()) { it.id }
        leave { gone != null && it.id !in gone }
    }

    /** Takes every memory out that isn't one of these [ids] any more, for one that had other words when it was forgotten. */
    fun rememberOnly(ids: Set<String>) = leave { it.id in ids }

    @Synchronized private fun leave(stays: (Memory) -> Boolean) {
        for (file in files()) {
            val kept = read(file) ?: continue
            val left = kept.memories.orEmpty().filter(stays)
            if (left.size == kept.memories.orEmpty().size) continue
            val gone = kept.memories.orEmpty().mapTo(HashSet()) { it.id } - left.map { it.id }.toSet()
            fun without(links: List<List<String>>?) = links.orEmpty().filter { link -> link.none { it in gone } }
            write(file, Kept(kept.takenAtMs, kept.notes, left, without(kept.links), without(kept.made), kept.shelves?.map { it.copy(members = it.members - gone, byHand = it.byHand - gone) }))
        }
    }

    /** Deletes one snapshot, or all of them when null, with the files that only it needed. */
    @Synchronized fun delete(takenAtMs: Long?) {
        if (takenAtMs == null) folder.deleteRecursively() else File(folder, "$takenAtMs.json.gz").delete()
        tidy()
    }

    // ---- The PDFs and pictures of deleted notes ----

    /** Takes over the [file] of a deleted [note] if a snapshot still has that note. Deletes it otherwise. */
    @Synchronized fun letGo(note: String, file: File) {
        if (note in mentioned()) {
            waiting.mkdirs()
            val place = File(waiting, file.name)
            if (!file.renameTo(place)) file.copyTo(place, overwrite = true)
        }
        file.delete()
    }

    /** The files that wait here for a note to come back. */
    @Synchronized fun waiting(): List<File> = waiting.listFiles().orEmpty().toList()

    private fun tidy() {
        val here = waiting.listFiles().orEmpty()
        if (here.isNotEmpty()) mentioned().let { all -> here.filter { it.nameWithoutExtension !in all }.forEach(File::delete) }
    }

    private fun mentioned() = files().mapNotNull(::read).flatMapTo(HashSet()) { kept -> kept.notes.orEmpty().filter { it.file != null }.map { it.id } }

    private fun files() = folder.listFiles { file -> file.name.endsWith(".json.gz") }.orEmpty().sortedByDescending { it.name.substringBefore('.').toLongOrNull() ?: 0 }

    private fun read(file: File): Kept? = try {
        if (file.exists()) GZIPInputStream(file.inputStream()).bufferedReader().use { gson.fromJson(it, Kept::class.java) } else null
    } catch (_: IOException) {
        null
    } catch (_: JsonParseException) {
        null
    }

    /** Written beside it first, so that a phone that switches off leaves the old one whole. */
    private fun write(file: File, kept: Kept) {
        folder.mkdirs()
        val part = File(folder, "${file.name}.part")
        GZIPOutputStream(part.outputStream()).bufferedWriter().use { gson.toJson(kept, it) }
        if (!part.renameTo(file)) throw IOException("Couldn't replace ${file.name}")
    }

    private companion object {
        const val MOST = 12
    }
}
