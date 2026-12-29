package dev.jarvis.astra63.settings

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.jarvis.astra63.chat.FILE_TYPES
import dev.jarvis.astra63.chat.key
import dev.jarvis.astra63.chat.words
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.knowledge.addressIn
import dev.jarvis.astra63.core.notes.LetterModels
import dev.jarvis.astra63.core.notes.PdfPlace
import dev.jarvis.astra63.core.notes.Section
import dev.jarvis.astra63.core.notes.Shape
import dev.jarvis.astra63.core.notes.Sketch
import dev.jarvis.astra63.core.notes.TEMPLATES
import dev.jarvis.astra63.core.notes.ago
import dev.jarvis.astra63.core.notes.begun
import dev.jarvis.astra63.core.notes.blanksIn
import dev.jarvis.astra63.core.notes.highlights
import dev.jarvis.astra63.core.notes.isPdf
import dev.jarvis.astra63.core.notes.isPlace
import dev.jarvis.astra63.core.notes.nameOf
import dev.jarvis.astra63.core.notes.newSketchId
import dev.jarvis.astra63.core.notes.pageAddress
import dev.jarvis.astra63.core.notes.shapesOf
import dev.jarvis.astra63.core.visual.Words
import dev.jarvis.astra63.look.Ask
import dev.jarvis.astra63.look.ChoicePlate
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.JarvisTheme
import dev.jarvis.astra63.look.Kind
import dev.jarvis.astra63.look.Label
import dev.jarvis.astra63.look.LOOSE
import dev.jarvis.astra63.look.Living
import dev.jarvis.astra63.look.LocalHere
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.LookCalls
import dev.jarvis.astra63.look.LookingBack
import dev.jarvis.astra63.look.MOST_NODES
import dev.jarvis.astra63.look.MemoryStage
import dev.jarvis.astra63.look.News
import dev.jarvis.astra63.look.Opening
import dev.jarvis.astra63.look.Page
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.ProgressPlate
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Rising
import dev.jarvis.astra63.look.Room
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.WritingPlate
import dev.jarvis.astra63.look.dress
import dev.jarvis.astra63.look.edges
import dev.jarvis.astra63.look.kind
import dev.jarvis.astra63.look.lastOf
import dev.jarvis.astra63.look.plate
import dev.jarvis.astra63.look.rises
import dev.jarvis.astra63.look.room
import dev.jarvis.astra63.look.tissues
import dev.jarvis.astra63.look.title
import dev.jarvis.astra63.look.tones
import kotlin.coroutines.resume
import kotlinx.coroutines.launch

/** What the owner can do with the memories and notes. */
internal class MemoryCalls(
    val back: () -> Unit = {},
    val show: (MemoryView) -> Unit = {},
    val search: (String) -> Unit = {},
    val add: (String) -> Unit = {},
    val filter: (String) -> Unit = {},
    val addFile: () -> Unit = {},
    val addPicture: (String) -> Unit = {},
    val leavePicture: () -> Unit = {},
    val openFile: (Note) -> Unit = {},
    val edit: (Note, String) -> Unit = { _, _ -> },
    val delete: (Note) -> Unit = {},
    /** The owner is reading this note, so its earlier versions may be wanted. */
    val read: (Note) -> Unit = {},
    val link: (note: Note, other: Note, linked: Boolean) -> Unit = { _, _, _ -> },
    val deleteAll: () -> Unit = {},
    val export: () -> Unit = {},
    /** Ticks the box on this line of a note, or empties it. */
    val tick: (Note, Int) -> Unit = { _, _ -> },
    val keepTemplate: (name: String, text: String) -> Unit = { _, _ -> },
    val deleteTemplate: (String) -> Unit = {},
    val look: LookCalls = LookCalls(),
    val exportMarkdown: () -> Unit = {},
    /** Saves the web page whose address this is. */
    val savePage: (String) -> Unit = {},
    /** Makes the name of the first in the second a link. */
    val linkMention: (Note, Note) -> Unit = { _, _ -> },
    val shelves: ShelfCalls = ShelfCalls(),
    /** The owner's answer when a new note disagrees with an old one: save it, save it in place of the old one, or neither. */
    val settle: (save: Boolean, replace: Boolean) -> Unit = { _, _ -> },
    val tasks: TaskCalls = TaskCalls(),
    /** Keeps a number, such as "72.4 kg", for something like "Weight". */
    val log: (name: String, amount: String) -> Unit = { _, _ -> },
    val scribe: ScribeCalls = ScribeCalls(),
    val split: (Note, List<Section>) -> Unit = { _, _ -> },
    /** Reads the words in the picture that is being added, after downloading what that needs. */
    val readPicture: () -> Unit = {},
    /** The same for a picture that is kept already. */
    val readKept: (Note) -> Unit = {},
    val pdf: PdfCalls = PdfCalls(),
    val sketches: SketchCalls = SketchCalls(),
    val files: FileCalls = FileCalls(),
)

/** The brain only shows in the dark, so when the owner has asked for a pale room it hangs in the usual one. */
private fun MemoryView.fits(room: Room) = this == MemoryView.List || room.field.dark

/**
 * Connects the memories to the phone.
 *
 * @param ask Takes a file to the chat, to ask about it.
 * @param dress Changes the room, or gives it back his own colours when null.
 */
@Composable
internal fun MemoryRoute(memories: MemoryViewModel, back: () -> Unit, ask: (Uri) -> Unit, dress: (Room?) -> Unit) {
    val state by memories.state.collectAsState()
    val context = LocalContext.current
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) memories.export(uri)
    }
    val exportMarkdown = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        if (uri != null) memories.exportMarkdown(uri)
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) memories.addFile(it) }
    val kept by memories.files.state.collectAsState()
    val fileCalls = fileCalls(memories.files, ask)
    val stage = remember { MemoryStage(context) }
    DisposableEffect(stage) {
        stage.failed = memories::cannotDraw
        onDispose { stage.close() }
    }
    LaunchedEffect(Unit) {
        memories.open()
        // A screen reader can't see the brain, so it starts with the list.
        if (context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true) memories.show(MemoryView.List)
    }
    val room = if (state.view.fits(Look.room)) null else Persona.room
    val here = LocalHere.current
    DisposableEffect(room, here) {
        if (here) dress(room)
        onDispose { dress(null) }
    }
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { memories.scribing.listen(true) }
    val scribe = remember(memories) {
        memories.scribing.run {
            ScribeCalls({ on -> if (on && context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) microphone.launch(Manifest.permission.RECORD_AUDIO) else listen(on) }, write, tidy, change, leave, save)
        }
    }
    // The microphone closes when the owner looks at something else.
    LifecycleStartEffect(memories) { onStopOrDispose { memories.scribing.listen(false) } }
    MemoryScreen(
        state,
        MemoryCalls(
            back, memories::show, memories::search, memories::add, memories::filter, { files.launch(FILE_TYPES + "image/*") }, memories::addPicture, memories::leavePicture, memories::openFile,
            memories::edit, memories::delete, memories::read, memories::link, memories::deleteAll,
            { export.launch("jarvis-memories.json") }, memories::tick, memories::keepTemplate, memories::deleteTemplate,
            LookCalls({}, memories::another, { one, other -> memories.link(one, other, true) }, memories::answer, memories::turnedOut, memories::fine),
            { exportMarkdown.launch("jarvis-notes.zip") }, { memories.save(it) }, memories::linkMention,
            ShelfCalls(memories::addShelf, memories::renameShelf, memories::moveShelf, memories::removeShelf, memories::put, memories::locate, memories::decide), memories::settle, memories.tasks, memories::log, scribe, memories::split, memories::readPicture, memories::readKept, memories.pdf, memories.sketches, fileCalls,
        ),
        stage, files = kept,
    )
}

/** What has risen over the memories. */
internal interface MemorySheet {
    data object Writing : MemorySheet
    data class Changing(val note: Note) : MemorySheet
    data class Linking(val id: String) : MemorySheet

    /** Keeps [text] to begin other notes with. */
    data class NewTemplate(val text: String, val name: String) : MemorySheet
    data object OwnTemplates : MemorySheet

    /** A whole note, with nothing beside it. */
    data class Reading(val id: String) : MemorySheet

    /** What names a note without a link to it. */
    data class Mentions(val id: String) : MemorySheet

    /** How a note read before. */
    data class Before(val id: String) : MemorySheet

    /** @property id The topic that is open, or null for all of them. */
    data class Topics(val id: String? = null) : MemorySheet
    data object LookingBack : MemorySheet
}

/**
 * Everything that Jarvis has kept. The brain hangs in the room, and each of its dots is a memory or a note. The list has the
 * same in words. What is open lies on the plates below, so that the rest can still be touched.
 *
 * @param stage Draws the brain. Without it only its place is empty.
 */
@Composable
internal fun MemoryScreen(state: MemoryState, calls: MemoryCalls, stage: MemoryStage? = null, opened: String? = null, sheet: MemorySheet? = null, files: FilesState = FilesState()) {
    var pad by remember { mutableStateOf<OpenPad?>(null) }
    val pads = remember(state.sketched, calls) { Pads(state.sketched, calls.sketches.read) { id, saved -> pad = OpenPad(id, saved) } }
    CompositionLocalProvider(LocalKept provides state.map, LocalPads provides pads) {
        val all: @Composable () -> Unit = {
            Box(if (pad == null) Modifier else Modifier.clearAndSetSemantics {}) { Memories(state, calls, stage, opened, sheet, files) }
            pad?.let { now ->
                val begun by produceState<Result<Sketch?>?>(if (now.id == null) Result.success(null) else null, now) { if (now.id != null) value = Result.success(calls.sketches.read(now.id)) }
                begun?.let { was ->
                    SketchPad(was.getOrNull(), { sketch ->
                        val id = now.id ?: newSketchId()
                        calls.sketches.save(id, sketch)
                        now.saved(id, sketch.words)
                        pad = null
                    }) { pad = null }
                }
            }
        }
        if (state.view.fits(Look.room)) all() else JarvisTheme(Look.still) { all() }
    }
}

@Composable
private fun Memories(state: MemoryState, calls: MemoryCalls, stage: MemoryStage?, opened: String?, sheet: MemorySheet?, files: FilesState) {
    var openId by remember { mutableStateOf(opened) }
    var over by remember { mutableStateOf(sheet) }
    // Files that another app shared wait for the owner's yes.
    LaunchedEffect(files.picked) { if (files.picked.isNotEmpty()) over = FileSheet }
    var only by remember { mutableStateOf<Kind?>(null) }
    // The brain can also show a single category, by its id.
    var part by remember { mutableStateOf<String?>(null) }
    val tissues = remember(state.map) { state.map?.tissues().orEmpty() }
    val lit = remember(state.map, only, part) {
        val kind = only
        if (kind != null) state.notes.filter { it.kind == kind }.mapTo(HashSet()) { it.id } else tissues.find { it.shelf.id == part }?.members
    }
    var deleting by remember { mutableStateOf<Note?>(null) }
    var deletingAll by remember { mutableStateOf(false) }
    // It waits here until it is saved, also when the owner looks something up first.
    var written by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    val open = state.notes.find { it.id == openId }
    LaunchedEffect(open?.id, open?.updatedAtMs) { open?.let(calls.read) }
    val list = state.view == MemoryView.List
    // A link inside a note leads to that note, or begins one when there is none yet.
    val follow = { name: String ->
        val found = state.names.find(name)
        val place = PdfPlace.of(name)
        if (found?.isPdf == true && place != null) over = Viewing(found.id, place)
        else if (found != null) { over = null; openId = found.id } else {
            if (written.text.isBlank()) written = "# ${name.substringBefore('#').trim()}\n".let { TextFieldValue(it, TextRange(it.length)) }
            over = MemorySheet.Writing
        }
    }
    val covered = over != null || state.picture != null || state.disputed != null || deleting != null || deletingAll
    BackHandler(open != null && !covered) { openId = null }
    var top by remember { mutableFloatStateOf(0f) }
    var floor by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current.density

    Page(
        "Memories", Living.Memories.key, { if (open != null) openId = null else calls.back() }, covered,
        plates = {
            if (open != null) {
                if (open.text.length > LONGEST_CHANGED) Plate("Delete", { deleting = open }, tall = 64.dp) else Plate("Change", { over = MemorySheet.Changing(open) }, tall = 64.dp)
                Plate("Link", { over = MemorySheet.Linking(open.id) }, tall = 64.dp)
            } else {
                Plate("Write a note", { over = MemorySheet.Writing }, share = 1.5f, stuff = Stuff.Solid, tall = 64.dp)
                Plate(if (list) "Brain" else "List", { calls.show(if (list) MemoryView.Brain else MemoryView.List) }, tall = 64.dp)
            }
        },
        above = {
            val shown = lastOf(open)
            Opening(open != null) { if (shown != null) OpenNote(shown, state, calls, { over = MemorySheet.Topics(it) }, { over = MemorySheet.Before(shown.id) }, { over = MemorySheet.Reading(shown.id) }, { over = MemorySheet.Mentions(shown.id) }, { over = it }, follow) { openId = it } }
        },
        under = if (list) null else ({ if (stage != null) Drawing(stage, state, openId, lit, top, floor) { openId = it } }),
        over = {
            Rising(over is MemorySheet.Writing, "New note", { over = null }) {
                if (written.text.isBlank()) TemplateRow(state.templates, { if (blanksIn(it).isEmpty()) written = it.begins() else over = LongSheet.Blanks(it) }) { over = MemorySheet.OwnTemplates }
                NoteField(written, "What do you want to keep?", names = state.names) { written = it }
                // Nothing but an address is a page to keep.
                val page = addressIn(written.text.trim())?.takeIf { it.second.isEmpty() }?.first
                Plate(if (written.text.isBlank()) "Talk, and let it be tidied up" else "Tidy this up", { calls.scribe.write(listOf(state.scribe.said, written.text).filter { it.isNotBlank() }.joinToString("\n")); written = TextFieldValue(); over = LongSheet.Scribe }, Modifier.fillMaxWidth())
                if (written.text.isBlank()) Plate("Add a PDF or a picture instead", { over = null; calls.addFile() }, Modifier.fillMaxWidth())
                Plates {
                    Plate("Keep writing later", { over = null }, tall = 64.dp)
                    if (page != null) Plate("Save the page", { over = null; calls.savePage(page); written = TextFieldValue() }, stuff = Stuff.Live, tall = 64.dp)
                    else Plate("Save note", { over = null; calls.add(written.text); written = TextFieldValue() }, stuff = Stuff.Live, enabled = written.text.isNotBlank(), tall = 64.dp)
                }
            }
            val viewing = over as? Viewing
            if (viewing != null) state.notes.find { it.id == viewing.id }?.let { pdf ->
                PdfView(pdf, viewing.place, remember(state.map, pdf) { state.map?.highlights(pdf).orEmpty() }, calls.pdf, { over = null }) { note -> over = null; openId = note.id }
            }
            Rising(over is LongSheet.Scribe, "Talk it through", { over = null; calls.scribe.leave() }) { Scribe(state.scribe, calls.scribe) { over = null } }
            val asking = lastOf(over as? LongSheet.Blanks)
            Rising(over is LongSheet.Blanks, asking?.template?.name.orEmpty(), { over = MemorySheet.Writing }) { asking?.let { Blanks(it.template) { note -> written = note; over = MemorySheet.Writing } } }
            val splitting = lastOf(state.notes.find { it.id == (over as? LongSheet.Splitting)?.id })
            Rising(over is LongSheet.Splitting, "Split this note", { over = null }) { splitting?.let { Splitting(it) { parts -> over = null; calls.split(it, parts) } } }
            val changing = lastOf((over as? MemorySheet.Changing)?.note)
            var text by remember(changing?.id, over is MemorySheet.Changing) { mutableStateOf(TextFieldValue(changing?.text.orEmpty())) }
            Rising(over is MemorySheet.Changing, if (changing?.fact == true) "Change this memory" else "Change this note", { over = null }) {
                NoteField(text, "Words", formats = changing?.fact != true, names = state.names, own = changing?.id) { text = it }
                if (changing?.fact == false && changing.file == null) Plate("Keep as a template", { over = MemorySheet.NewTemplate(text.text, title(nameOf(changing), 40)) }, Modifier.fillMaxWidth(), enabled = text.text.isNotBlank())
                if (changing != null && text.text == changing.text && remember(changing.text) { splits(changing) }) Plate("Split into several notes", { over = LongSheet.Splitting(changing.id) }, Modifier.fillMaxWidth())
                Plates {
                    Plate("Delete", { over = null; deleting = changing }, tall = 64.dp)
                    Plate("Save", { over = null; changing?.let { calls.edit(it, text.text) } }, share = 1.4f, stuff = Stuff.Live, enabled = text.text.isNotBlank() && text.text != changing?.text, tall = 64.dp)
                }
            }
            Rising(over is MemorySheet.NewTemplate, "New template", { over = null }) { lastOf(over as? MemorySheet.NewTemplate)?.let { NewTemplate(it, calls) { over = null } } }
            Rising(over is MemorySheet.OwnTemplates, "Your templates", { over = MemorySheet.Writing }) { OwnTemplates(state.templates, calls) }
            val from = lastOf(state.notes.find { it.id == (over as? MemorySheet.Linking)?.id })
            Rising(over is MemorySheet.Linking, "Links", { over = null }) { if (from != null) Links(from, state, calls) { over = null } }

            val now = lastOf(state.notes.find { it.id == (over as? MemorySheet.Before)?.id })
            val read = lastOf(state.notes.find { it.id == (over as? MemorySheet.Reading)?.id })
            Rising(over is MemorySheet.Reading, read?.shown(60).orEmpty(), { over = null }) {
                if (read != null) {
                    val page = pageAddress(read) != null
                    ReadingPlate { Shapes(remember(read.text) { shapesOf(read.body().take(LONGEST_CHANGED)) }, state.names.takeIf { !page }, follow, if (page) null else ({ calls.tick(read, it) })) }
                }
            }
            val named = lastOf(state.notes.find { it.id == (over as? MemorySheet.Mentions)?.id })
            Rising(over is MemorySheet.Mentions, "Mentioned without a link", { over = null }) {
                if (named != null) Mentions(named, state, calls) { over = null; openId = it }
            }
            Rising(over is MemorySheet.Before, "Earlier versions", { over = null }) {
                for (old in now?.let(state::earlierOf).orEmpty()) ReadingPlate {
                    Heading(day(old.takenAtMs))
                    Shapes(remember(old) { shapesOf(old.text.take(READ_HERE)) })
                    Plate("Put this one back", { over = null; now?.let { calls.edit(it, old.text) } }, Modifier.fillMaxWidth())
                }
            }

            Rising(over is MemorySheet.Topics, "Groups", { over = null }) {
                lastOf(over as? MemorySheet.Topics)?.let { Topics(it.id, state, { id -> over = MemorySheet.Topics(id) }) { id -> over = null; openId = id } }
            }
            val shelf = lastOf(over as? ShelfSheet)
            Rising(over is ShelfSheet, shelf?.title(state).orEmpty(), { over = null }) { shelf?.let { ShelfSheets(it, state, calls, { next -> over = next }) { id -> over = null; openId = id } } }
            Rising(over is FileSheet, "Files", { over = null; calls.files.leave() }) { Files(files, calls.files) }
            val number = lastOf(over as? NumberSheet)
            Rising(over is NumberSheet, number?.name ?: "Numbers", { over = null }) { number?.let { Numbers(it, state, calls.log, { next -> over = next }) { id -> over = null; openId = id } } }
            val task = lastOf(over as? TaskSheet)
            Rising(over is TaskSheet, task?.title().orEmpty(), { over = null }) {
                task?.let {
                    TaskSheets(it, state, calls.tasks, { next -> over = next }, { day ->
                        if (written.text.isBlank()) written = begun((state.templates + TEMPLATES).first { it.name.equals("Day", ignoreCase = true) }, day).let { text -> TextFieldValue(text, TextRange(text.length)) }
                        over = MemorySheet.Writing
                    }) { id -> over = null; openId = id }
                }
            }
            val disputed = lastOf(state.disputed)
            Rising(state.disputed != null, "This doesn’t agree with something", { calls.settle(false, false) }) {
                if (disputed != null) Disagreement(disputed, { calls.settle(true, false) }, { calls.settle(true, true) }, {
                    calls.settle(false, false)
                    written = TextFieldValue(disputed.words, TextRange(disputed.words.length))
                    over = MemorySheet.Writing
                }) { calls.settle(false, false) }
            }
            Rising(over is MemorySheet.LookingBack, "Look back", { over = null }) {
                val look = calls.look
                state.back?.let { LookingBack(it, LookCalls({ note -> over = null; openId = note.id }, look.another, look.link, look.answer, look.turnedOut, look.fine)) }
            }
            Rising(state.picture != null, "New picture", calls.leavePicture) { lastOf(state.picture)?.let { AddPicture(it, calls) } }

            val leaving = lastOf(deleting)
            Ask(
                deleting != null, if (leaving?.fact == true) "Delete this memory?" else "Delete this note?",
                "“${leaving?.shown(80).orEmpty()}” and its links will be gone" + if (state.onSite) ", here and on your website. You can put it back there for 30 days." else if (leaving == null || leaving.fact || !leaving.isIn(state.snapshots)) " for good." else ". It stays in your monthly snapshots, under Backup in the settings.", "Delete", { deleting = null },
            ) { openId = null; leaving?.let(calls.delete) }
            Ask(
                deletingAll, "Delete every memory and note?",
                "${Persona.NAME} will forget everything it has learned about you, and your notes, their links, the snapshots and this chat will be gone. " +
                    if (state.onSite) "That includes your website, where a backup stays under Controls for a while." else "You can’t undo this.",
                "Delete everything", { deletingAll = false }, calls.deleteAll,
            )
        },
    ) {
        if (list) MemoryList(state, calls, only, { only = it }, { over = it }, openId, { openId = it.id }) { deletingAll = true }
        else Column(
            Modifier.fillMaxSize().onGloballyPositioned {
                floor = (it.positionInRoot().y + it.size.height) / density
            },
        ) {
            Column(Modifier.onGloballyPositioned { top = (it.positionInRoot().y + it.size.height) / density }) {
                Counts(state, only, { over = it }, { only = it; part = null }) {
                    for (tissue in tissues) Choice(tissue.shelf.name, part == tissue.shelf.id, tissue.tone) { part = tissue.shelf.id.takeIf { it != part }; only = null }
                }
                val hint = when {
                    state.map == null -> null
                    state.notes.isEmpty() -> "Nothing saved yet. Say “note this…” or “remember that…”, and it appears here."
                    state.notes.size > MOST_NODES -> "This shows the newest $MOST_NODES. The list has them all."
                    else -> null
                }
                if (hint != null) Quiet(hint, Modifier.padding(horizontal = Look.edge, vertical = 8.dp))
                state.message?.let { News(it, Modifier.padding(horizontal = Look.edge, vertical = 8.dp)) }
            }
        }
    }
}

/** The ways into the memories, and how many there are of each kind. Touching a kind leaves only those. */
@Composable
private fun Counts(state: MemoryState, only: Kind?, go: (MemorySheet) -> Unit, choose: (Kind?) -> Unit, more: @Composable () -> Unit = {}) {
    if (state.notes.isEmpty()) return Row(Modifier.padding(horizontal = Look.edge)) { Way("Files") { go(FileSheet) } }
    val links = state.map?.links.orEmpty().size
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Look.edge), Arrangement.spacedBy(Look.gap), Alignment.CenterVertically) {
        Way("Categories") { go(ShelfSheet.Open()) }
        Way("Files") { go(FileSheet) }
        Way("Tasks") { go(TaskSheet.All()) }
        Way("Calendar") { go(TaskSheet.All(TaskView.Calendar)) }
        Way("Projects") { go(TaskSheet.Projects) }
        Way("Numbers") { go(NumberSheet()) }
        if (state.back != null) Way("Look back") { go(MemorySheet.LookingBack) }
    }
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Look.edge), Arrangement.spacedBy(Look.gap), Alignment.CenterVertically) {
        for (kind in Kind.entries) {
            val many = state.notes.count { it.kind == kind }
            if (many == 0) continue
            Choice(kind.count(many), only == kind) { choose(kind.takeIf { only != kind }) }
        }
        more()
        val groups = state.map?.topics.orEmpty().size
        if (groups > 0) Way(counted(groups, "group", "groups")) { go(MemorySheet.Topics()) }
        if (links > 0) Quiet(counted(links, "link", "links"), Modifier.padding(start = 8.dp), MaterialTheme.typography.titleSmall)
    }
}

/** Something that can be shown alone, with the colour of its cells. */
@Composable
private fun Choice(name: String, chosen: Boolean, tone: Color? = null, choose: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Box(Modifier.selectable(chosen, touch, null, role = Role.Checkbox, onClick = choose).heightIn(min = 48.dp).widthIn(min = 48.dp), Alignment.CenterStart) {
        Row(Modifier.plate(if (chosen) Stuff.Solid else Stuff.Soft, touch).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            if (tone != null) Dot(tone)
            Text(name, color = if (chosen) Look.ground else Look.line, style = MaterialTheme.typography.titleSmall)
        }
    }
}

/** A label that leads somewhere. */
@Composable
private fun Way(name: String, go: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Box(Modifier.clickable(touch, null, onClickLabel = "Show", role = Role.Button, onClick = go).heightIn(min = 48.dp).widthIn(min = 48.dp), Alignment.CenterStart) { Label(name, touch = touch) }
}

private fun Kind.count(many: Int) = when (this) {
    Kind.Fact -> counted(many, "memory", "memories")
    Kind.Own -> counted(many, "note", "notes")
    Kind.Reply -> counted(many, "kept reply", "kept replies")
}

internal fun counted(count: Int, one: String, many: String) = "$count ${if (count == 1) one else many}"

@Composable
private fun Drawing(stage: MemoryStage, state: MemoryState, open: String?, lit: Set<String>?, top: Float, floor: Float, picked: (String?) -> Unit) {
    val still = Look.still
    stage.picked = picked
    LaunchedEffect(stage, state.map) { state.map?.let(stage::load) }
    val ground = Look.ground
    LaunchedEffect(stage, ground) { stage.ground(ground) }
    LaunchedEffect(stage, open) { stage.open(open) }
    LaunchedEffect(stage, lit) { stage.only(lit) }
    LaunchedEffect(stage, still) { stage.still(still) }
    LaunchedEffect(stage, top, floor) { if (top > 0f && floor > top) stage.area(top, floor) }
    LifecycleStartEffect(stage) {
        stage.resume()
        onStopOrDispose { stage.pause() }
    }
    AndroidView({ stage.view() }, Modifier.fillMaxSize().clearAndSetSemantics {})
}

/** One memory or note, whose it is, and what it is linked to. */
@Composable
private fun OpenNote(note: Note, state: MemoryState, calls: MemoryCalls, topic: (String) -> Unit, before: () -> Unit, whole: () -> Unit, mentions: () -> Unit, go: (MemorySheet) -> Unit, follow: (String) -> Unit, open: (String) -> Unit) = ReadingPlate {
    val linked = state.linkedTo(note.id)
    val tones = remember(state.map) { state.map?.tones().orEmpty() }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(tones[note.id] ?: LOOSE)
        Quiet(listOfNotNull(note.whose(), note.since()).joinToString(", "), style = MaterialTheme.typography.bodySmall)
    }
    note.title?.let { Text(it, color = Look.line, style = MaterialTheme.typography.headlineMedium) }
    // A whole file would take seconds to lay out.
    val page = pageAddress(note) != null
    val body = note.body()
    val text = if (body.length > READ_HERE) body.take(READ_HERE) + "…" else body
    // What the owner said, or a file holds, has no marks.
    val shapes = remember(text) { if (note.fact || note.file != null && !page) null else shapesOf(text).takeIf { it.size > 1 || it.firstOrNull() !is Shape.Words || "[[" in text } }
    Box(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
        if (shapes != null) Shapes(shapes, state.names.takeIf { !page }, follow, if (page) null else ({ calls.tick(note, it) }))
        else Text(text, color = Look.line, style = if (text.length < 120 && note.title == null) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge)
    }
    if (linked.isEmpty()) Quiet("Not linked to anything yet.", style = MaterialTheme.typography.bodySmall)
    else Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(Look.gap)) {
        for (other in linked) {
            val touch = remember { MutableInteractionSource() }
            Row(
                Modifier.plate(Stuff.Soft, touch).clickable(touch, null, onClickLabel = "Open", role = Role.Button) { open(other.id) }.heightIn(min = 48.dp).padding(horizontal = Look.inset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dot(tones[other.id] ?: LOOSE)
                Text(other.shown(30), color = Look.line, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
    if (linked.any { state.madeByHim(note.id, it.id) }) Quiet("${Persona.NAME} made some of these links. Under Link you can undo them.", style = MaterialTheme.typography.bodySmall)
    val own = state.map?.topics.orEmpty().firstOrNull { note.id in it.members }
    val changed = state.earlierOf(note).isNotEmpty()
    val mentioned = state.mentionsOf(note).size
    val long = (note.file == null || page) && !note.fact && (text.length > 400 || shapes.orEmpty().size > 6)
    val places = state.shelves.filter { note.id in it.members }
    Plate(if (places.isEmpty()) "Put it in a category" else "In ${places.joinToString(" and ") { it.name }}", { go(ShelfSheet.Placing(note.id)) }, Modifier.fillMaxWidth())
    if (own != null || note.file != null || changed || long || mentioned > 0) Plates {
        if (long) Plate("Read it all", whole)
        if (changed) Plate("Earlier versions", before)
        if (mentioned > 0) Plate("Mentioned in $mentioned more", mentions)
        if (own != null) Plate("Group: ${own.name}", { topic(own.id) })
        if (note.isPdf) Plate("Read and mark it", { go(Viewing(note.id)) })
        if (note.file == NoteFile.PICTURE || note.isPdf && note.text.length < SCANNED) Plate("Read its words", { calls.readKept(note) })
        if (note.file != null) Plate(if (page) "Open the page" else if (note.file == NoteFile.PICTURE) "Open the picture" else "Open the file", { calls.openFile(note) })
    }
}

/** Its words, without the address that a web page begins with. */
private fun Note.body() = if (pageAddress(this) == null) text else text.substringAfter('\n').trimStart('\n')

/** What names [note] without a link to it, each with a way to link it. */
@Composable
private fun Mentions(note: Note, state: MemoryState, calls: MemoryCalls, open: (String) -> Unit) {
    val found = state.mentionsOf(note)
    ReadingPlate { Quiet(if (found.isEmpty()) "Everything that names it is linked." else "These name “${note.shown(40)}” and aren’t linked to it.") }
    for (mention in found) ReadingPlate {
        Quiet(listOfNotNull(mention.note.whose(), mention.note.since()).joinToString(", "), style = MaterialTheme.typography.bodySmall)
        Text(mention.words, color = Look.line, style = MaterialTheme.typography.bodyLarge)
        Plates {
            Plate("Open it", { open(mention.note.id) })
            Plate("Link it", { calls.linkMention(note, mention.note) }, stuff = Stuff.Solid)
        }
    }
}

private const val READ_HERE = 3_000

/** A PDF with fewer letters than this is only pictures of pages. */
private const val SCANNED = 200

/** A longer text can't be changed here, only deleted. */
private const val LONGEST_CHANGED = 20_000

@Composable
internal fun Note.whose() = if (isPlace()) "A place" else from?.let { "Added by $it" } ?: when (file) {
    NoteFile.PDF -> "A PDF you added"
    NoteFile.PICTURE -> "A picture you added"
    NoteFile.TEXT -> if (pageAddress(this) != null) "A web page you saved" else "A file you added"
    null -> kind.words(Persona.NAME)
}

/** How long it has been here. Something without a date came from an old backup. */
private fun Note.since() = if (createdAtMs > 0) ago(createdAtMs) else null

/** Whether a snapshot was made since. */
private fun Note.isIn(snapshots: Long?) = snapshots != null && createdAtMs < snapshots

/** What it is called, or how it begins. */
internal fun Note.shown(most: Int) = title(nameOf(this), most)

/** The topics that Jarvis found, or one of them with everything in it. */
@Composable
private fun Topics(id: String?, state: MemoryState, choose: (String) -> Unit, open: (String) -> Unit) {
    val topics = state.map?.topics.orEmpty()
    val topic = topics.find { it.id == id }
    if (topic == null) {
        ReadingPlate {
            Heading("Groups")
            Quiet("${Persona.NAME} groups linked memories and names each group.")
        }
        for (one in topics.sortedByDescending { it.members.size }) ChoicePlate(one.name, false, { choose(one.id) }, "${one.members.size} memories and notes")
        return
    }
    ReadingPlate {
        Heading(topic.name)
        if (topic.summary.isNotBlank()) {
            Text(topic.summary, color = Look.line, style = MaterialTheme.typography.bodyLarge)
            Quiet("${Persona.NAME} wrote this from the ${topic.members.size} below.", style = MaterialTheme.typography.bodySmall)
        }
    }
    for (note in state.notes) if (note.id in topic.members) ChoicePlate(note.shown(90), false, { open(note.id) }, note.whose())
}

/** The words of a picture, to check before they are kept, because only those can be searched. */
@Composable
private fun AddPicture(picture: NewPicture, calls: MemoryCalls) {
    var words by remember(picture.from, picture.words) { mutableStateOf(picture.words.orEmpty()) }
    ReadingPlate {
        Heading("Add this picture")
        Quiet(
            when {
                picture.words == null -> "${Persona.NAME} is reading it. This can take a minute."
                picture.words.isEmpty() -> "Write what is in it, so that it can be found again."
                else -> "Check what ${Persona.NAME} read. The picture is found by these words."
            },
        )
    }
    if (picture.fetched != null) ProgressPlate("Getting what reads pictures", "${(picture.fetched * 100).toInt()}%", picture.fetched)
    else if (picture.canRead && picture.words != null) Plate("Read the words in it (${LetterModels.totalBytes / 1_000_000} MB, once)", calls.readPicture, Modifier.fillMaxWidth())
    if (picture.words != null) Words(words, "What is in it") { words = it }
    Plates {
        Plate("Cancel", calls.leavePicture, tall = 64.dp)
        if (picture.words != null) Plate("Save picture", { calls.addPicture(words) }, stuff = Stuff.Live, enabled = words.isNotBlank(), tall = 64.dp)
    }
}

/** The owner's own #tags. Choosing one leaves only its notes. */
@Composable
private fun Tags(tags: List<String>, chosen: String?, choose: (String) -> Unit) = Row(
    Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Look.edge), Arrangement.spacedBy(Look.gap), Alignment.CenterVertically,
) {
    for (tag in tags) {
        val touch = remember { MutableInteractionSource() }
        Box(Modifier.selectable(tag == chosen, touch, null, role = Role.Checkbox) { choose(tag) }.heightIn(min = 48.dp).widthIn(min = 48.dp), Alignment.CenterStart) {
            Label("#$tag", stuff = if (tag == chosen) Stuff.Solid else Stuff.Soft, touch = touch)
        }
    }
}

/** The colour of a memory's cell. */
@Composable
private fun Dot(tone: Color) {
    Spacer(Modifier.padding(end = 7.dp).size(9.dp).background(tone, CircleShape))
}

@Composable
private fun Words(text: String, hint: String, change: (String) -> Unit) = WritingPlate(
    text, change, "Words", hint = hint, maxLines = 9, tall = 132.dp, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
)

/** Everything that [note] could be linked to. What it is linked to now is solid. */
@Composable
private fun Links(note: Note, state: MemoryState, calls: MemoryCalls, close: () -> Unit) {
    var query by remember(note.id) { mutableStateOf("") }
    val linked = state.linkedTo(note.id).mapTo(HashSet()) { it.id }
    // The order stays while the owner chooses, so that nothing jumps from under the finger.
    val first = remember(note.id) { linked.toSet() }
    val others = state.notes.asReversed().filter { it.id != note.id && (it.text.contains(query.trim(), ignoreCase = true) || it.title?.contains(query.trim(), ignoreCase = true) == true) }.sortedBy { it.id !in first }
    ReadingPlate { Heading("Link “${note.shown(40)}” to") }
    if (state.notes.size > 6) WritingPlate(query, { query = it }, "Search", singleLine = true)
    if (others.isEmpty()) ReadingPlate { Quiet(if (query.isBlank()) "There is nothing else to link to yet." else "No matches.") }
    for (other in others.take(SHOWN)) {
        val on = other.id in linked
        ChoicePlate(other.shown(90), on, { calls.link(note, other, !on) }, if (state.madeByHim(note.id, other.id)) "${Persona.NAME} linked this. Tap to undo." else other.whose())
    }
    if (others.size > SHOWN) ReadingPlate { Quiet("Search to see the other ${others.size - SHOWN}.") }
    Plate("Done", close, Modifier.fillMaxWidth(), Stuff.Live)
}

private const val SHOWN = 30

@Composable
private fun MemoryList(state: MemoryState, calls: MemoryCalls, only: Kind?, choose: (Kind?) -> Unit, go: (MemorySheet) -> Unit, openId: String?, open: (Note) -> Unit, deleteAll: () -> Unit) {
    val list = rememberLazyListState()
    val found = if (only == null) state.found else state.found.filter { it.kind == only }
    // Finding them reads every note, which must not happen with every letter that is typed.
    val tags = remember(state.map) { state.tags }
    val tones = remember(state.map) { state.map?.tones().orEmpty() }
    LazyColumn(Modifier.fillMaxSize().edges({ list.canScrollBackward }, { list.canScrollForward }), list, PaddingValues(bottom = 32.dp)) {
        item {
            Column(Modifier.padding(horizontal = Look.rim)) {
                WritingPlate(state.query, calls.search, "Search your memories and notes", singleLine = true)
            }
            Counts(state, only, go, choose)
            if (tags.isNotEmpty()) Tags(tags, state.tag, calls.filter)
            state.message?.let { News(it, Modifier.padding(horizontal = Look.edge).padding(top = 8.dp)) }
            if (state.map != null && found.isEmpty()) {
                Quiet(if (state.query.isBlank()) "Nothing yet. Say “note this…” or “remember that…”, or just chat." else "No matches.", Modifier.padding(horizontal = Look.edge).padding(top = 16.dp))
            }
            Spacer(Modifier.height(10.dp))
        }
        itemsIndexed(found, key = { _, note -> note.id }) { i, note ->
            Kept(
                nameOf(note), listOfNotNull(note.whose(), note.since(), state.linkedTo(note.id).size.takeIf { it > 0 }?.let { counted(it, "link", "links") }).joinToString(", "),
                (i - list.firstVisibleItemIndex).coerceIn(0, 10) + 2, Modifier.animateItem(tween(200), Look.settle(IntOffset.VisibilityThreshold), tween(120)), tones[note.id] ?: LOOSE, chosen = note.id == openId,
            ) { open(note) }
        }
        if (state.notes.isNotEmpty()) item {
            Plates(Modifier.padding(horizontal = Look.rim).padding(top = 28.dp)) {
                Plate("Save a copy", calls.export)
                Plate("Delete everything", deleteAll)
            }
            Plate("Save as Markdown files", calls.exportMarkdown, Modifier.padding(horizontal = Look.rim).padding(top = Look.gap).fillMaxWidth())
        }
    }
}

/** Something that was kept, in words that lie on nothing, with a line about it. */
@Composable
internal fun Kept(text: String, about: String, order: Int, modifier: Modifier = Modifier, tone: Color? = null, chosen: Boolean = false, open: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val lit by animateFloatAsState(if (chosen || pressed || focused) 1f else 0f, tween(if (pressed) 60 else 240), label = "lit")
    val soft = Look.soft
    Column(
        modifier.fillMaxWidth().padding(horizontal = Look.rim).clip(Look.corner).drawBehind { drawRect(soft, alpha = lit) }
            .clickable(touch, null, onClickLabel = "Open", role = Role.Button, onClick = open).heightIn(min = 64.dp).padding(horizontal = Look.inset, vertical = 11.dp).rises(order),
        Arrangement.spacedBy(3.dp),
    ) {
        Text(title(text, 200), color = Look.line, style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 27.sp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (tone != null) Dot(tone)
            Quiet(about, style = MaterialTheme.typography.bodySmall)
        }
    }
}
