package dev.jarvis.astra63.settings

import com.google.gson.Gson
import com.google.gson.JsonParseException
import dev.jarvis.astra63.BuildConfig
import dev.jarvis.astra63.chat.ChatEntry
import dev.jarvis.astra63.chat.HistoryFile
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.backup.Snapshots
import dev.jarvis.astra63.core.backup.readArchive
import dev.jarvis.astra63.core.backup.writeArchive
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.notes.LinkedNotes
import dev.jarvis.astra63.core.notes.Template
import dev.jarvis.astra63.core.notes.Templates
import dev.jarvis.astra63.memory.NoteFiles
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate

/** What a backup is called that is made today. */
internal fun backupName() = "saraswati-backup-${LocalDate.now()}.zip"

private const val KIND = "jarvis-backup"
private const val SCHEMA = 1

/** The file. Another part of Jarvis can add a field of its own, and older versions ignore it. */
private class Saved(
    val kind: String?, val schema: Int, val version: String?, val savedAtMs: Long,
    val chat: List<ChatEntry?>?, val memories: List<Memory?>?,
    val notes: List<Note?>? = null, val links: List<List<String?>?>? = null,
    /** The links that Jarvis made by himself, which are in [links] too. */
    val made: List<List<String?>?>? = null,
    val templates: List<Template?>? = null,
    val shelves: List<Shelf?>? = null,
)

/** Puts the chat, the memories, the notes and the owner's templates into one file, and back. Keys, models and settings are left out. */
internal class Backup(
    private val history: HistoryFile,
    private val memories: suspend () -> List<Memory>,
    /** Returns how many of them were new. */
    private val addMemories: suspend (List<Memory>) -> Int,
    private val notes: suspend () -> NoteMap = { NoteMap() },
    private val addNotes: suspend (List<Note>, List<Pair<String, String>>, Set<Pair<String, String>>) -> Int = { _, _, _ -> 0 },
    private val files: () -> List<File> = { emptyList() },
    private val putFile: (String, InputStream) -> Unit = { _, _ -> },
    private val templates: Templates? = null,
    private val addShelves: suspend (List<Shelf>) -> Unit = {},
) {
    constructor(history: HistoryFile, memory: LongTermMemory, notes: LinkedNotes, files: NoteFiles, templates: Templates) :
        this(history, { memory.search("", Int.MAX_VALUE) }, memory::restore, notes::map, notes::restore, files::all, files::putBack, templates, { notes.restoreShelves(it) })

    /** Writes everything, with the PDFs and pictures, locked with [password] unless it is empty. */
    suspend fun write(out: OutputStream, password: String) = writeArchive(out, text(), files(), password)

    /** Writes only the words, without the chat. */
    suspend fun writeWords(out: OutputStream) = writeArchive(out, text(withChat = false), emptyList(), "")

    /** Whether there is nothing to lose. The chat doesn't count. */
    suspend fun nothing() = memories().isEmpty() && notes().notes.isEmpty() && templates?.own().isNullOrEmpty()

    /** Adds what is missing from a backup of any age, and returns what to tell the owner. */
    suspend fun read(input: InputStream, password: String): String {
        var said = ""
        readArchive(input, password, { said = restore(it) }) { name, content -> putFile(name, content) }
        return said
    }

    suspend fun snapshot(snapshots: Snapshots) {
        if (snapshots.due()) snapshots.take(notes(), memories())
    }

    /** Adds what has gone since [snapshot]. What was changed since stays as it is now. */
    suspend fun bringBack(snapshot: Pair<NoteMap, List<Memory>>): String {
        val (old, remembered) = snapshot
        val memories = addMemories(remembered)
        val notes = addNotes(old.notes, old.links, old.made)
        if (memories + notes > 0) addShelves(old.shelves)
        if (memories + notes == 0) return "Nothing from that day is missing."
        return "Brought back " + listOfNotNull(count(memories, "memory", "memories").takeIf { memories > 0 }, count(notes, "note", "notes").takeIf { notes > 0 }).joinToString(" and ") + "."
    }

    /** @param withChat Without it, this doesn't leave out anything that Jarvis remembers. */
    suspend fun text(withChat: Boolean = true): String {
        if (withChat) history.load()
        val kept = notes()
        val saved = Saved(
            KIND, SCHEMA, BuildConfig.VERSION_NAME, System.currentTimeMillis(), if (withChat) history.entries.value else emptyList(), memories(),
            kept.notes.filterNot { it.fact }, kept.links.map { listOf(it.first, it.second) }, kept.made.map { listOf(it.first, it.second) }, templates?.own(), kept.shelves,
        )
        return Gson().toJson(saved)
    }

    /** Adds what is missing, and returns what to tell the owner. Nothing that is here now is lost. */
    suspend fun restore(text: String): String {
        val saved = try {
            Gson().fromJson(text, Saved::class.java)
        } catch (_: JsonParseException) {
            null
        }
        if (saved?.kind != KIND) throw PartFailure("That isn’t a Saraswati backup, so nothing was restored.")
        if (saved.schema > SCHEMA) throw PartFailure("A newer version of Saraswati made this backup. Update the app to restore it.")
        val chat = history.restore(saved.chat.orEmpty().mapNotNull { it?.whole() })
        val remembered = addMemories(saved.memories.orEmpty().mapNotNull { it?.whole() })
        templates?.add(saved.templates.orEmpty().filterNotNull())
        // Notes may be linked to memories, so those come first.
        fun pairs(links: List<List<String?>?>?) = links.orEmpty().mapNotNull { ends -> ends.orEmpty().filterNotNull().takeIf { it.size == 2 }?.let { it[0] to it[1] } }
        val links = pairs(saved.links)
        val noted = addNotes(saved.notes.orEmpty().mapNotNull { it?.whole() }, links, pairs(saved.made).toSet())
        addShelves(saved.shelves.orEmpty().mapNotNull { it?.whole() })
        if (chat + remembered + noted == 0) return "Everything in that backup is already here."
        val kept = count(remembered, "memory", "memories") + if (noted > 0) ", ${count(noted, "note", "notes")}" else ""
        return "Restored $kept and ${count(chat, "message", "messages")} from the chat."
    }

    private fun count(number: Int, one: String, many: String) = "$number ${if (number == 1) one else many}"
}

// Gson fills these in without their constructors, so a field that a file leaves out is null whatever its type says.
@Suppress("SENSELESS_COMPARISON", "USELESS_ELVIS")
private fun ChatEntry.whole() = if (id <= 0 || request == null || reply == null) null else copy(sources = (sources ?: emptyList()).filterNotNull().filter { it.title != null && it.detail != null })

@Suppress("SENSELESS_COMPARISON")
private fun Memory.whole() = takeIf { id != null && text != null && createdAtMs >= 0 }

@Suppress("SENSELESS_COMPARISON")
private fun Note.whole() = takeIf { id != null && text != null && createdAtMs >= 0 }

@Suppress("SENSELESS_COMPARISON", "USELESS_ELVIS")
private fun Shelf.whole() = if (id == null || name == null) null else copy(members = (members ?: emptyList()).filterNotNull(), byHand = (byHand ?: emptySet()).filterNotNull().toSet(), kind = kind ?: ShelfKind.PLAIN)
