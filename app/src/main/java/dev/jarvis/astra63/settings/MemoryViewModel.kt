package dev.jarvis.astra63.settings

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.readAttached
import dev.jarvis.astra63.core.HearingEvent
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.backup.Earlier
import dev.jarvis.astra63.core.chat.Attached
import dev.jarvis.astra63.core.knowledge.WebPages
import dev.jarvis.astra63.core.knowledge.addressIn
import dev.jarvis.astra63.core.notes.KeptFile
import dev.jarvis.astra63.core.notes.LinkedNotes
import dev.jarvis.astra63.core.notes.LookBack
import dev.jarvis.astra63.core.notes.Mention
import dev.jarvis.astra63.core.notes.NoteNames
import dev.jarvis.astra63.core.notes.Section
import dev.jarvis.astra63.core.notes.Sketch
import dev.jarvis.astra63.core.notes.Spot
import dev.jarvis.astra63.core.notes.TaskState
import dev.jarvis.astra63.core.notes.Template
import dev.jarvis.astra63.core.notes.answeredWith
import dev.jarvis.astra63.core.notes.highlight
import dev.jarvis.astra63.core.notes.isPdf
import dev.jarvis.astra63.core.notes.linkName
import dev.jarvis.astra63.core.notes.linkedMention
import dev.jarvis.astra63.core.notes.lookBack
import dev.jarvis.astra63.core.notes.mentionsOf
import dev.jarvis.astra63.core.notes.pageAddress
import dev.jarvis.astra63.core.notes.scribe
import dev.jarvis.astra63.core.notes.sketchFile
import dev.jarvis.astra63.core.notes.sketchFiles
import dev.jarvis.astra63.core.notes.sketchesIn
import dev.jarvis.astra63.core.notes.tagsOf
import dev.jarvis.astra63.core.notes.tasksIn
import dev.jarvis.astra63.core.notes.ticked
import dev.jarvis.astra63.core.notes.turnedOut
import dev.jarvis.astra63.core.notes.withSketchWords
import dev.jarvis.astra63.core.notes.withoutOverride
import dev.jarvis.astra63.core.notes.wordsIn
import dev.jarvis.astra63.core.notes.writeMarkdown
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.memory.PdfPages
import java.io.File
import java.io.IOException
import java.time.ZoneId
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
 * @property names What each note is called in a link.
 * @property mentions The note that is open, by its id, and what names it without a link.
 * @property templates The ones that the owner made.
 * @property scribe What the owner talks about at length.
 * @property sketched Goes up whenever a sketch is saved.
 * @property disputed A new note that disagrees with something, until the owner has decided.
 */
internal data class MemoryState(
    val map: NoteMap? = null, val query: String = "", val found: List<Note> = emptyList(), val view: MemoryView = MemoryView.Brain, val message: String? = null,
    val tag: String? = null, val picture: NewPicture? = null, val earlier: Pair<String, List<Earlier>>? = null, val snapshots: Long? = null, val templates: List<Template> = emptyList(),
    val back: LookBack? = null, val names: NoteNames = NoteNames(map?.notes.orEmpty()), val mentions: Pair<String, List<Mention>>? = null,
    val disputed: Disputed? = null, val scribe: Scribing = Scribing(), val sketched: Int = 0,
    /** Whether the main copy is on the owner's website, which keeps what is deleted for a while. */
    val onSite: Boolean = false,
) {
    val notes get() = map?.notes.orEmpty()
    val shelves get() = map?.shelves.orEmpty()

    val tags get() = notes.flatMap(::tagsOf).groupingBy { it }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

    /** How [note] read before, without what it says now. */
    fun earlierOf(note: Note) = earlier?.takeIf { it.first == note.id }?.second.orEmpty().filter { it.text != note.text }

    fun mentionsOf(note: Note) = mentions?.takeIf { it.first == note.id }?.second.orEmpty()

    /** Whether Jarvis linked these two by himself. */
    fun madeByHim(one: String, other: String) = map?.made.orEmpty().any { it == one to other || it == other to one }

    fun linkedTo(id: String): List<Note> {
        val ids = map?.links.orEmpty().mapNotNull { (first, second) -> if (first == id) second else first.takeIf { second == id } }.toSet()
        return notes.filter { it.id in ids }
    }
}

/**
 * @property words What the owner can still change before it is saved, or null while it is being read.
 * @property canRead What reads the words can be downloaded.
 * @property fetched How much of that is here, from 0 to 1, while it is being downloaded.
 */
internal data class NewPicture(val from: Uri, val name: String, val words: String?, val canRead: Boolean = false, val fetched: Float? = null)

/**
 * What the owner talks about at length, until it is saved as a tidy note.
 *
 * @property said All of it so far. @property hearing What is being said now. @property done How much of it is tidied up, from
 * 0 to 1, or null while that isn't going on. @property tidy The note that came out of it.
 */
internal data class Scribing(val said: String = "", val hearing: String = "", val listens: Boolean = false, val done: Float? = null, val tidy: String? = null, val problem: String? = null)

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
    private val pages = WebPages()

    /** What the owner uploaded. */
    val files = FilesModel(app, viewModelScope, parts.sharing.files)
    private val ticking = Mutex()

    /** Reads everything again, because the owner may have said more since. */
    fun open() {
        // A page that was just shared is still being read.
        current.update { it.copy(query = "", message = it.message.takeIf { adding?.isActive == true }) }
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
        // Working out thousands of names would hold up the screen.
        val names = withContext(Dispatchers.Default) { NoteNames(map.notes).also { it.find("") } }
        current.update { it.copy(map = map, names = names, tag = it.tag?.takeIf { tag -> map.notes.any { note -> tag in tagsOf(note) } }) }
        withContext(Dispatchers.IO) { parts.noteFiles.keepOnly(map.notes.mapTo(HashSet()) { it.id } + map.sketchFiles()) }
        val (snapshots, templates) = withContext(Dispatchers.IO) { parts.snapshots.all().firstOrNull()?.takenAtMs to parts.templates.own() }
        val onSite = withContext(Dispatchers.IO) { parts.sharing.follows }
        current.update { it.copy(snapshots = snapshots, templates = templates, onSite = onSite) }
        current.value.mentions?.let { (id, _) -> map.notes.find { it.id == id }?.let { mentioned(it) } }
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
        viewModelScope.launch { mentioned(note) }
        if (note.fact || note.file != null) return
        viewModelScope.launch {
            val earlier = withContext(Dispatchers.IO) { parts.snapshots.earlier(note) }
            current.update { it.copy(earlier = note.id to earlier) }
        }
    }

    /** Looks for what names [note] without a link to it. */
    private suspend fun mentioned(note: Note) {
        val map = current.value.map ?: return
        val found = withContext(Dispatchers.Default) { map.mentionsOf(note) }
        current.update { it.copy(mentions = note.id to found) }
    }

    /** Makes the name of [note] in [other] a link. What can't have links inside is linked as a whole. */
    fun linkMention(note: Note, other: Note) = change(null) {
        val name = linkName(note)
        val text = linkedMention(other.text, name)
        if (other.fact || other.file != null || text == other.text || current.value.names.find(name)?.id != note.id) notes.link(note.id, other.id) else notes.edit(other.id, text)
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
                when (val read = withContext(Dispatchers.IO) { readAttached(app, uri, scans = true) }) {
                    is Attached.Paper -> {
                        val text = read.text.replace('\u000C', '\n').trim().ifEmpty { "A PDF of scanned pages. Under “Read its words” they can be found, too." }
                        val id = notes.add(text.take(LinkedNotes.MAX_FILE), read.name.substringBeforeLast('.'), if (read.name.endsWith(".pdf", ignoreCase = true) || app.contentResolver.getType(uri) == "application/pdf") NoteFile.PDF else NoteFile.TEXT)
                        withContext(Dispatchers.IO) { parts.noteFiles.keep(id, uri) }
                        refresh()
                        current.update { it.copy(message = if (text.length > LinkedNotes.MAX_FILE) "Added the first ${100 * LinkedNotes.MAX_FILE / text.length}% of ${read.name}. The rest is too long to search." else "Added ${read.name}.") }
                    }
                    is Attached.Photo -> {
                        val name = read.name.substringBeforeLast('.')
                        val sees = (parts.brain.state.value as? BrainState.Ready)?.model?.sees == true
                        val reads = parts.pictureWords.ready
                        current.update { it.copy(picture = NewPicture(uri, name, if (sees || reads) null else "", canRead = !reads), message = null) }
                        // The model that sees can say what else is there, but it takes a minute, so it only looks when there are no words.
                        val words = wordsIn(uri).orEmpty().ifEmpty {
                            if (!sees) "" else try {
                                parts.brain.wordsIn(read)
                            } catch (_: PartFailure) {
                                ""
                            } catch (_: TimeoutCancellationException) {
                                ""
                            }
                        }
                        if (sees || reads) current.update { it.copy(picture = it.picture?.takeIf { now -> now.from == uri }?.copy(words = words)) }
                    }
                }
            }
        }
    }

    private suspend fun wordsIn(uri: Uri): String? = try {
        parts.pictureWords.read(ImageDecoder.createSource(app.contentResolver, uri))
    } catch (_: PartFailure) {
        null
    }

    /** Downloads what reads the words in pictures, once, and reads this one. */
    fun readPicture() {
        val picture = current.value.picture ?: return
        fun change(with: (NewPicture) -> NewPicture) = current.update { state -> state.copy(picture = state.picture?.let { if (it.from == picture.from) with(it) else it }) }
        adding?.cancel()
        adding = viewModelScope.launch {
            try {
                change { it.copy(fetched = 0f) }
                parts.pictureWords.fetch { done -> change { it.copy(fetched = done) } }
                change { it.copy(fetched = null, canRead = false, words = null) }
                val words = wordsIn(picture.from).orEmpty()
                change { it.copy(words = words) }
                if (words.isEmpty()) current.update { it.copy(message = "I found no words in that picture.") }
            } catch (failure: PartFailure) {
                change { it.copy(fetched = null) }
                current.update { it.copy(message = failure.message) }
            }
        }
    }

    /** Reads the words in a picture that is already kept, and adds those that its note doesn't have. */
    fun readKept(note: Note) {
        current.update { it.copy(message = "Reading the picture.") }
        adding?.cancel()
        adding = viewModelScope.launch {
            attempt {
                val file = withContext(Dispatchers.IO) { parts.noteFiles.of(note.id) } ?: throw PartFailure("The picture isn’t on this phone.")
                if (!parts.pictureWords.ready) parts.pictureWords.fetch { done -> current.update { it.copy(message = "Downloading what reads pictures: ${(100 * done).toInt()}%.") } }
                val words = if (!note.isPdf) parts.pictureWords.read(ImageDecoder.createSource(file)).orEmpty() else PdfPages(app, file, parts.pictureWords).use { pages ->
                    (0 until minOf(pages.count, MOST_SCANNED)).map { page ->
                        current.update { it.copy(message = "Reading page ${page + 1} of ${pages.count}.") }
                        pages.read(page, Spot(0f, 0f, 1f, 1f), fetch = false).orEmpty()
                    }.filter { it.isNotEmpty() }.joinToString("\n\n")
                }
                val fresh = words.lines().filter { line -> line.isNotBlank() && !note.text.contains(line.trim(), ignoreCase = true) }
                if (fresh.isNotEmpty()) notes.edit(note.id, note.text.trimEnd() + "\n\n" + fresh.joinToString("\n"))
                refresh()
                current.update { it.copy(message = if (words.isEmpty()) "I found no words in that picture." else if (fresh.isEmpty()) "The note already has every word in it." else "Added the words in the picture.") }
            }
        }
    }

    val pdf = PdfCalls(
        { note -> withContext(Dispatchers.IO) { fileOf(note)?.let { PdfPages(app, it, parts.pictureWords) } } },
        // What a book says needn't agree with the owner's notes.
        { pdf, place, passage, thought -> change("Kept the passage from page ${place.page}.") { notes.add(highlight(pdf, place, passage, thought)) } },
    )

    val sketches = SketchCalls({ id -> withContext(Dispatchers.IO) { sketch(id) } }) { id, sketch ->
        viewModelScope.launch {
            attempt {
                withContext(Dispatchers.IO) { parts.noteFiles.keep(sketchFile(id), "sketch", sketch.file()) }
                current.update { it.copy(sketched = it.sketched + 1) }
                // What is written in it is found by the search, so the notes say it too.
                val having = notes.map().notes.filter { it.file == null && id in sketchesIn(it.text) }
                for (note in having) withSketchWords(note.text, id, sketch.words).let { if (it != note.text) notes.edit(note.id, it) }
                if (having.isNotEmpty()) refresh()
            }
        }
    }

    private fun sketch(id: String): Sketch? = parts.noteFiles.of(sketchFile(id))?.let { Sketch.of(it.readText()) }

    // ---- Talking at length ----

    private var hearing: Job? = null
    private var tidying: Job? = null

    private fun scribe(with: (Scribing) -> Scribing) = current.update { it.copy(scribe = with(it.scribe)) }

    val scribing = ScribeCalls(::listen, { said -> scribe { it.copy(said = said, tidy = null) } }, ::tidyUp, { tidy -> scribe { it.copy(tidy = tidy) } }, ::leaveScribe) { note -> leaveScribe(); scribe { Scribing() }; add(note) }

    /** Writes down what the owner says until they stop it, however long they pause. Only the words are kept. */
    private fun listen(on: Boolean) {
        hearing?.cancel()
        if (!on) return
        tidying?.cancel()
        scribe { it.copy(listens = true, done = null, tidy = null, problem = null) }
        hearing = viewModelScope.launch {
            // Whoever waits for his name would hold the microphone.
            parts.calls.teaches.value = true
            try {
                val ears = withContext(Dispatchers.IO) { parts.ears() } ?: throw PartFailure("${Persona.NAME} can’t hear yet. Turn hearing on in the settings first, or write here.")
                ears.listen(PAUSE_MS) { event ->
                    when (event) {
                        is HearingEvent.Partial -> scribe { it.copy(hearing = event.text) }
                        is HearingEvent.Heard -> scribe { it.copy(said = listOf(it.said.trimEnd(), event.text).filter(String::isNotEmpty).joinToString(" "), hearing = "") }
                        else -> Unit
                    }
                }
            } catch (failure: PartFailure) {
                scribe { it.copy(problem = failure.message) }
            } finally {
                parts.calls.teaches.value = false
                // What was half said counts, too.
                scribe { it.copy(listens = false, said = listOf(it.said.trimEnd(), it.hearing).filter(String::isNotEmpty).joinToString(" "), hearing = "") }
            }
        }
    }

    private fun tidyUp() {
        hearing?.cancel()
        tidying?.cancel()
        tidying = viewModelScope.launch {
            hearing?.join()
            scribe { it.copy(done = 0f, problem = null) }
            try {
                val note = withContext(Dispatchers.Default) { parts.brain.scribe(current.value.scribe.said) { done -> scribe { it.copy(done = done) } } }
                scribe { it.copy(tidy = note.note()) }
            } catch (failure: PartFailure) {
                scribe { it.copy(problem = failure.message) }
            } finally {
                scribe { it.copy(done = null) }
            }
        }
    }

    /** The words stay until they are saved. */
    private fun leaveScribe() {
        hearing?.cancel()
        tidying?.cancel()
    }

    /** Makes notes of these parts of [note]. */
    fun split(note: Note, parts: List<Section>) = change("Split into ${if (parts.size == 1) "one new note" else "${parts.size} new notes"}.") { notes.split(note, parts) }

    /** Saves what another app shared, or what the owner pasted: a web page when there is an address in it, and otherwise the words. */
    fun save(shared: String, called: String? = null) {
        val (address, words) = addressIn(shared) ?: return add(shared)
        current.update { it.copy(message = "Reading the page.") }
        adding?.cancel()
        adding = viewModelScope.launch {
            attempt {
                val page = pages.fetch(address, called)
                // Browsers put the words that the owner had selected before the address, and other apps the name of the page.
                val chosen = words.takeIf { it.length > 1 && !it.equals(page.title, ignoreCase = true) && !it.equals(called, ignoreCase = true) }
                notes.addPage(page.copy(text = listOfNotNull(chosen?.lines()?.joinToString("\n") { "> $it" }, page.text.ifEmpty { null }).joinToString("\n\n")))
                refresh()
                current.update { it.copy(message = if (page.text.isEmpty()) "Saved the address of ${page.title}. I couldn’t read any words on the page." else "Saved ${page.title}.") }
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
        pageAddress(note)?.let { address ->
            return try {
                app.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(address)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: ActivityNotFoundException) {
                current.update { it.copy(message = "There is no browser on this phone.") }
            }
        }
        val file = fileOf(note) ?: return current.update { it.copy(message = "That file isn’t on this phone. Its words are still here.") }
        val show = Intent(Intent.ACTION_VIEW).setDataAndType(parts.noteFiles.address(file), parts.noteFiles.type(file)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            app.startActivity(show)
        } catch (_: ActivityNotFoundException) {
            current.update { it.copy(message = "There is no app on this phone that opens this file.") }
        }
    }

    /** Saves a note, or asks first when it disagrees with something. */
    fun add(text: String) {
        val words = withoutOverride(text)
        viewModelScope.launch {
            attempt {
                val against = if (words != null) emptyList() else {
                    current.update { it.copy(message = "Checking your other notes.") }
                    notes.against(text)
                }
                if (against.isNotEmpty()) return@attempt current.update { it.copy(message = null, disputed = Disputed(text, against)) }
                notes.add(words ?: text)
                refresh()
                current.update { it.copy(message = "Noted.") }
            }
        }
    }

    fun settle(save: Boolean, replace: Boolean) {
        val disputed = current.value.disputed ?: return
        current.update { it.copy(disputed = null) }
        if (save) change(if (replace) "Replaced." else "Noted.") { if (replace) notes.replace(disputed.words, disputed.against) else notes.add(disputed.words) }
    }

    fun addShelf(name: String, parent: String?) = change(null) { notes.addShelf(name, parent) }
    fun renameShelf(shelf: Shelf, name: String) = change(null) { notes.renameShelf(shelf.id, name) }
    fun moveShelf(shelf: Shelf, parent: String?) = change(null) { notes.moveShelf(shelf.id, parent) }
    fun removeShelf(shelf: Shelf) = change(null) { notes.removeShelf(shelf.id) }
    fun put(note: Note, shelf: Shelf, on: Boolean) = change(null) { if (on) notes.putOn(note.id, shelf.id) else notes.takeOff(note.id, shelf.id) }

    fun locate(place: Note, where: String) = change(null) { notes.placeIn(place.id, where) }

    fun decide(note: Note, shelves: List<Shelf>) = change(null) { notes.decide(note, shelves) }

    fun log(name: String, amount: String) = change(null) { notes.trackers.log(name, amount) }

    val tasks = TaskCalls(
        add = { words, project -> change(null) { notes.tasks.add(words, project) } },
        set = { task, to -> change(null) { if (!notes.tasks.set(task, to)) throw PartFailure(MOVED) } },
        change = { task, words, due, repeat ->
            change(null) {
                val day = if (due == KEEP) task.due else if (due.isBlank()) null else notes.tasks.understood(due) ?: throw PartFailure("I didn’t understand “$due” as a day.")
                if (!notes.tasks.change(task, words, day, repeat)) throw PartFailure(MOVED)
            }
        },
        remove = { task -> change("Removed.") { if (!notes.tasks.word(task, "")) throw PartFailure(MOVED) } },
        plan = { shelf, goal, next, due ->
            change(null) { notes.plan(shelf.id, goal, next, if (due == KEEP) shelf.due else if (due.isBlank()) null else (notes.tasks.understood(due) ?: throw PartFailure("I didn’t understand “$due” as a day.")).day.toString()) }
        },
        understood = { notes.tasks.understood(it) },
    )

    fun edit(note: Note, text: String) = change("Saved.") {
        if (note.fact) {
            memory.edit(note.id, text)
            notes.reworded(note, note.copy(text = text))
        } else notes.edit(note.id, text)
    }

    /** Ticks the box on [line], or empties it. Taps can come faster than they are saved, so each starts from what the last one left. */
    fun tick(note: Note, line: Int) {
        viewModelScope.launch {
            ticking.withLock {
                attempt {
                    val now = current.value.notes.find { it.id == note.id } ?: return@attempt
                    val task = tasksIn(now).find { it.line == line }
                    // An empty box is no task yet, and only gets its tick.
                    if (task == null) notes.edit(now.id, ticked(now.text, line)) else if (!notes.tasks.set(task, if (task.done) TaskState.TO_DO else TaskState.DONE)) throw PartFailure(MOVED)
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

    /** Everything as Markdown files, which any app can read and Obsidian can open as they are. */
    fun exportMarkdown(uri: Uri) = change("Your notes are saved as Markdown files, in one ZIP file.") {
        val map = notes.map()
        withContext(Dispatchers.IO) {
            (app.contentResolver.openOutputStream(uri, "wt") ?: throw IOException()).use { out ->
                map.writeMarkdown(out, ZoneId.systemDefault(), ::sketch) { note -> fileOf(note)?.let { file -> KeptFile(file.extension) { to -> file.inputStream().use { it.copyTo(to) } } } }
            }
        }
    }

    private fun change(done: String?, task: suspend () -> Unit) {
        viewModelScope.launch {
            attempt {
                task()
                refresh()
                (app as JarvisApp).tending.ring()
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

        /** Nobody answers, so a pause ends no more than a sentence. */
        const val PAUSE_MS = 900

        /** A page takes a second or two. */
        const val MOST_SCANNED = 60
        const val MOVED = "That note has just changed. Please try again."
    }
}
