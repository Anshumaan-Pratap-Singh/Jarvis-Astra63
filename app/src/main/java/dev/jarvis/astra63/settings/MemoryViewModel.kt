package dev.jarvis.astra63.settings

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.readAttached
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.backup.Earlier
import dev.jarvis.astra63.core.chat.Attached
import dev.jarvis.astra63.core.notes.LinkedNotes
import dev.jarvis.astra63.core.notes.LookBack
import dev.jarvis.astra63.core.notes.Template
import dev.jarvis.astra63.core.notes.answeredWith
import dev.jarvis.astra63.core.notes.lookBack
import dev.jarvis.astra63.core.notes.tagsOf
import dev.jarvis.astra63.core.notes.ticked
import dev.jarvis.astra63.core.notes.turnedOut
import dev.jarvis.astra63.core.notes.wordsIn
import java.io.File
import java.io.IOException
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The ways to see what Jarvis keeps. */
internal enum class MemoryView { Brain, List }

/**
 * @property map Everything Jarvis keeps, or null until it has been read.
 * @property found What the search in the list has found, newest first.
 * @property tag Only notes with this tag are in [found], unless it is null.
 * @property picture A picture that the owner is adding, or null.
 * @property earlier The note that is open, by its id, and how it read in the snapshots.
 * @property snapshots When the newest snapshot was made, or null.
 * @property back What is worth another look, or null until it has been found.
 * @property templates The ones that the owner made.
 */
internal data class MemoryState(
    val map: NoteMap? = null, val query: String = "", val found: List<Note> = emptyList(), val view: MemoryView = MemoryView.Brain, val message: String? = null,
    val tag: String? = null, val picture: NewPicture? = null, val earlier: Pair<String, List<Earlier>>? = null, val snapshots: Long? = null, val templates: List<Template> = emptyList(),
    val back: LookBack? = null,
) {
    val notes get() = map?.notes.orEmpty()

    val tags get() = notes.flatMap(::tagsOf).groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

    /** How [note] read before, without what it says now. */
    fun earlierOf(note: Note) = earlier?.takeIf { it.first == note.id }?.second.orEmpty().filter { it.text != note.text }

    /** Whether Jarvis linked these two by himself. */
    fun madeByHim(one: String, other: String) = map?.made.orEmpty().any { it == one to other || it == other to one }

    fun linkedTo(id: String): List<Note> {
        val ids = map?.links.orEmpty().mapNotNull { (first, second) -> if (first == id) second else first.takeIf { second == id } }.toSet()
        return notes.filter { it.id in ids }
    }
}

/** @property words What the owner can still change before it is saved, or null while the language model is reading it. */
internal data class NewPicture(val from: Uri, val name: String, val words: String?)

internal class MemoryViewModel(private val app: Application) : AndroidViewModel(app) {
    private val parts = (app as JarvisApp).parts
    private val memory = parts.memory
    private val notes = parts.notes
    private val current = MutableStateFlow(MemoryState(view = MemoryView.entries.find { it.name == parts.settings.getString(VIEW, null) } ?: MemoryView.Brain))
    val state = current.asStateFlow()
    private var searching: Job? = null
    private var adding: Job? = null
    private var looking: Job? = null
    private var turn = 0
    private val ticking = Mutex()

    /** Reads everything again, because the owner may have said more since. */
    fun open() {
        current.update { it.copy(query = "", message = null) }
        viewModelScope.launch { attempt { refresh() } }
    }

    fun show(view: MemoryView) {
        parts.settings.edit().putString(VIEW, view.name).apply()
        current.update { it.copy(view = view, message = null) }
    }

    /** The phone can't draw the brain. The list still has everything. */
    fun cannotDraw() = current.update {
        if (it.view == MemoryView.List) it else it.copy(view = MemoryView.List, message = "This phone couldn’t draw that, so here is the list.")
    }

    fun search(query: String) {
        current.update { it.copy(query = query) }
        searching?.cancel()
        searching = viewModelScope.launch {
            delay(150) // Wait for a pause in typing.
            attempt { find() }
        }
    }

    private suspend fun refresh() {
        val map = notes.map()
        current.update { it.copy(map = map, tag = it.tag?.takeIf { tag -> map.notes.any { note -> tag in tagsOf(note) } }) }
        withContext(Dispatchers.IO) { parts.noteFiles.keepOnly(map.notes.mapTo(HashSet()) { it.id }) }
        val (snapshots, templates) = withContext(Dispatchers.IO) { parts.snapshots.all().firstOrNull()?.takenAtMs to parts.templates.own() }
        current.update { it.copy(snapshots = snapshots, templates = templates) }
        find()
        look()
    }

    /** Finds what is worth another look, while the owner can already use the rest. */
    private fun look() {
        looking?.cancel()
        looking = viewModelScope.launch {
            attempt {
                val map = current.value.map ?: return@attempt
                val seen = withContext(Dispatchers.IO) { parts.seen.keepOnly(map.notes.mapTo(HashSet()) { it.id }); parts.seen.all() }
                val back = withContext(Dispatchers.Default) { map.lookBack(ZonedDateTime.now(), seen, turn) }
                current.update { it.copy(back = back) }
            }
        }
    }

    /** Two others that were never linked. */
    fun another() {
        turn++
        look()
    }

    /** The owner says that this is fine as it is. */
    fun fine(key: String) {
        viewModelScope.launch {
            attempt { withContext(Dispatchers.IO) { parts.seen.add(key, System.currentTimeMillis()) } }
            look()
        }
    }

    fun answer(note: Note, words: String) = change("Your answer is saved.") { notes.edit(note.id, answeredWith(note.text, words)) }
    fun turnedOut(note: Note, words: String) = change("Saved under your decision.") { notes.edit(note.id, turnedOut(note.text, words)) }

    /** Looks up how [note] read in other months. */
    fun read(note: Note) {
        if (note.fact || note.file != null) return
        viewModelScope.launch {
            val earlier = withContext(Dispatchers.IO) { parts.snapshots.earlier(note) }
            current.update { it.copy(earlier = note.id to earlier) }
        }
    }

    private suspend fun find() {
        val query = current.value.query
        // By their words, and by what they mean.
        val near = if (query.isBlank()) emptySet() else (memory.search(query, limit = 200) + memory.recall(query)).mapTo(HashSet()) { it.id } + notes.search(query).map { it.id }
        val now = current.value
        // Reading thousands of notes would hold up the typing.
        val found = withContext(Dispatchers.Default) {
            val words = query.trim().split(Regex("\\s+"))
            fun Note.says(what: String) = text.contains(what, ignoreCase = true) || title?.contains(what, ignoreCase = true) == true
            now.notes.asReversed().filter { note ->
                (now.tag == null || now.tag in tagsOf(note)) && (query.isBlank() || note.id in near || words.all(note::says))
                // What holds the very words comes before what only means the same, and the newest first within each.
            }.let { found -> if (query.isBlank()) found else found.sortedBy { note -> if (note.says(query.trim())) 0 else if (words.all(note::says)) 1 else 2 } }
        }
        // Whoever changed any of these meanwhile looks again.
        current.update { if (it.query == query && it.tag == now.tag && it.map === now.map) it.copy(found = found) else it }
    }

    /** Shows only the notes with [tag], or all of them again when it was chosen already. */
    fun filter(tag: String) {
        current.update { it.copy(tag = tag.takeIf { _ -> it.tag != tag }) }
        viewModelScope.launch { attempt { find() } }
    }

    /** Adds a PDF or text file at once. The words of a picture are shown first, because reading those can go wrong. */
    fun addFile(uri: Uri) {
        current.update { it.copy(message = "Reading the file.") }
        adding?.cancel()
        adding = viewModelScope.launch {
            attempt {
                when (val read = withContext(Dispatchers.IO) { readAttached(app, uri) }) {
                    is Attached.Paper -> {
                        val text = read.text.replace('\u000C', '\n').trim()
                        val id = notes.add(text.take(LinkedNotes.MAX_FILE), read.name.substringBeforeLast('.'), if (read.name.endsWith(".pdf", ignoreCase = true) || app.contentResolver.getType(uri) == "application/pdf") NoteFile.PDF else NoteFile.TEXT)
                        withContext(Dispatchers.IO) { parts.noteFiles.keep(id, uri) }
                        refresh()
                        current.update { it.copy(message = if (text.length > LinkedNotes.MAX_FILE) "Added the first ${100 * LinkedNotes.MAX_FILE / text.length}% of ${read.name}. The rest is too long to search." else "Added ${read.name}.") }
                    }
                    is Attached.Photo -> {
                        val name = read.name.substringBeforeLast('.')
                        val sees = (parts.brain.state.value as? BrainState.Ready)?.model?.sees == true
                        current.update { it.copy(picture = NewPicture(uri, name, if (sees) null else ""), message = null) }
                        if (sees) {
                            val words = try {
                                parts.brain.wordsIn(read)
                            } catch (_: PartFailure) {
                                ""
                            } catch (_: TimeoutCancellationException) {
                                ""
                            }
                            current.update { it.copy(picture = it.picture?.takeIf { now -> now.from == uri }?.copy(words = words)) }
                        }
                    }
                }
            }
        }
    }

    fun leavePicture() {
        adding?.cancel()
        current.update { it.copy(picture = null, message = null) }
    }

    fun addPicture(words: String) {
        val picture = current.value.picture ?: return
        current.update { it.copy(picture = null) }
        change("Added the picture.") {
            val id = notes.add(words, picture.name, NoteFile.PICTURE)
            withContext(Dispatchers.IO) { parts.noteFiles.keep(id, picture.from) }
        }
    }

    fun fileOf(note: Note): File? = if (note.file == null) null else parts.noteFiles.of(note.id)

    /** Opens the file of a note in whatever app the owner has for it. */
    fun openFile(note: Note) {
        val file = fileOf(note) ?: return current.update { it.copy(message = "That file isn’t on this phone. Its words are still here.") }
        val show = Intent(Intent.ACTION_VIEW).setDataAndType(parts.noteFiles.address(file), parts.noteFiles.type(file)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            app.startActivity(show)
        } catch (_: ActivityNotFoundException) {
            current.update { it.copy(message = "There is no app on this phone that opens this file.") }
        }
    }

    fun add(text: String) = change("Noted.") { notes.add(text) }
    fun edit(note: Note, text: String) = change("Saved.") { if (note.fact) memory.edit(note.id, text) else notes.edit(note.id, text) }

    /** Ticks the box on [line], or empties it. Taps can come faster than they are saved, so each starts from what the last one left. */
    fun tick(note: Note, line: Int) {
        viewModelScope.launch {
            ticking.withLock {
                attempt {
                    val now = current.value.notes.find { it.id == note.id } ?: return@attempt
                    notes.edit(now.id, ticked(now.text, line))
                    refresh()
                }
            }
        }
    }

    fun keepTemplate(name: String, text: String) = change("Kept as a template.") { withContext(Dispatchers.IO) { parts.templates.keep(name, text) } }
    fun deleteTemplate(name: String) = change(null) { withContext(Dispatchers.IO) { parts.templates.delete(name) } }

    fun delete(note: Note) = change("Deleted.") {
        // A forgotten fact leaves its links behind, and nothing may keep pointing at it.
        for (other in current.value.linkedTo(note.id)) notes.unlink(note.id, other.id)
        if (note.fact) memory.delete(note.id) else notes.delete(note.id)
    }

    fun link(note: Note, other: Note, linked: Boolean) = change(null) { if (linked) notes.link(note.id, other.id) else notes.unlink(note.id, other.id) }

    fun deleteAll() = change("Every memory and note is gone, and the chat is cleared.") {
        notes.deleteAll()
        memory.deleteAll()
        withContext(Dispatchers.IO) { parts.snapshots.delete(null) }
    }

    fun export(uri: Uri) = change("Your memories and notes are saved in that file.") {
        // The notes go in beside the memories, so whatever reads the older files can read this one too.
        val json = "${memory.exportJson().trimEnd().removeSuffix("}")},\"linkedNotes\":${notes.exportJson().trimEnd()}}\n"
        withContext(Dispatchers.IO) {
            (app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()).bufferedWriter().use { it.write(json) }
        }
    }

    private fun change(done: String?, task: suspend () -> Unit) {
        viewModelScope.launch {
            attempt {
                task()
                refresh()
                current.update { it.copy(message = done) }
            }
        }
    }

    private suspend fun attempt(task: suspend () -> Unit) {
        try {
            task()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: PartFailure) {
            current.update { it.copy(message = failure.message) }
        } catch (_: Exception) {
            current.update { it.copy(message = "That didn’t work. Your memories may not have changed.") }
        }
    }

    private companion object {
        const val VIEW = "memory_view"
    }
}
