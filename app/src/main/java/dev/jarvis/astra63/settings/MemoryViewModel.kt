package dev.jarvis.astra63.settings

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.PartFailure
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The ways to see what Jarvis keeps. */
internal enum class MemoryView { Brain, List }

/**
 * @property map Everything Jarvis keeps, or null until it has been read.
 * @property found What the search in the list has found, newest first.
 */
internal data class MemoryState(
    val map: NoteMap? = null, val query: String = "", val found: List<Note> = emptyList(), val view: MemoryView = MemoryView.Brain, val message: String? = null,
) {
    val notes get() = map?.notes.orEmpty()

    fun linkedTo(id: String): List<Note> {
        val ids = map?.links.orEmpty().mapNotNull { (first, second) -> if (first == id) second else first.takeIf { second == id } }.toSet()
        return notes.filter { it.id in ids }
    }
}

internal class MemoryViewModel(private val app: Application) : AndroidViewModel(app) {
    private val parts = (app as JarvisApp).parts
    private val memory = parts.memory
    private val notes = parts.notes
    private val current = MutableStateFlow(MemoryState(view = MemoryView.entries.find { it.name == parts.settings.getString(VIEW, null) } ?: MemoryView.Brain))
    val state = current.asStateFlow()
    private var searching: Job? = null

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
        current.update { it.copy(map = map) }
        find()
    }

    private suspend fun find() {
        val query = current.value.query
        val facts = if (query.isBlank()) emptySet() else memory.search(query, limit = 200).mapTo(HashSet()) { it.id }
        val words = query.trim().split(Regex("\\s+"))
        current.update { now ->
            now.copy(found = now.notes.asReversed().filter { note -> note.id in facts || words.all { note.text.contains(it, ignoreCase = true) } })
        }
    }

    fun add(text: String) = change("Noted.") { notes.add(text) }
    fun edit(note: Note, text: String) = change("Saved.") { if (note.fact) memory.edit(note.id, text) else notes.edit(note.id, text) }
    fun delete(note: Note) = change("Deleted.") {
        // A forgotten fact leaves its links behind, and nothing may keep pointing at it.
        for (other in current.value.linkedTo(note.id)) notes.unlink(note.id, other.id)
        if (note.fact) memory.delete(note.id) else notes.delete(note.id)
    }

    fun link(note: Note, other: Note, linked: Boolean) = change(null) { if (linked) notes.link(note.id, other.id) else notes.unlink(note.id, other.id) }

    fun deleteAll() = change("Every memory and note is gone, and the chat is cleared.") {
        notes.deleteAll()
        memory.deleteAll()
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
