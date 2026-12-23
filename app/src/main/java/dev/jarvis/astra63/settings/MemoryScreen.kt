package dev.jarvis.astra63.settings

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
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
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.jarvis.astra63.chat.Ways
import dev.jarvis.astra63.chat.words
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.visual.Words
import dev.jarvis.astra63.look.Ask
import dev.jarvis.astra63.look.ChoicePlate
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.HisLook
import dev.jarvis.astra63.look.JarvisTheme
import dev.jarvis.astra63.look.Kind
import dev.jarvis.astra63.look.LocalHere
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.MOST_NODES
import dev.jarvis.astra63.look.MemoryStage
import dev.jarvis.astra63.look.News
import dev.jarvis.astra63.look.Opening
import dev.jarvis.astra63.look.Page
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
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
import dev.jarvis.astra63.look.title
import kotlin.coroutines.resume
import kotlinx.coroutines.launch

/** What the owner can do with the memories and notes. */
internal class MemoryCalls(
    val back: () -> Unit = {},
    val show: (MemoryView) -> Unit = {},
    val search: (String) -> Unit = {},
    val add: (String) -> Unit = {},
    val edit: (Note, String) -> Unit = { _, _ -> },
    val delete: (Note) -> Unit = {},
    val link: (note: Note, other: Note, linked: Boolean) -> Unit = { _, _, _ -> },
    val deleteAll: () -> Unit = {},
    val export: () -> Unit = {},
)

/** The brain only shows in the dark, so for a pale character it is in Brahma's room. */
private fun MemoryView.colours(chosen: Persona, his: HisLook) = if (this == MemoryView.List || chosen.room(his).field.dark) chosen else Persona.Brahma

/**
 * Connects the memories to the phone.
 *
 * @param dress Changes the room, or gives it back the colours of the chosen character when null.
 */
@Composable
internal fun MemoryRoute(memories: MemoryViewModel, back: () -> Unit, dress: (Room?) -> Unit) {
    val state by memories.state.collectAsState()
    val context = LocalContext.current
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) memories.export(uri)
    }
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
    val who = state.view.colours(Look.who, Look.his)
    val room = if (who == Look.who) null else who.room
    val here = LocalHere.current
    DisposableEffect(room, here) {
        if (here) dress(room)
        onDispose { dress(null) }
    }
    MemoryScreen(
        state,
        MemoryCalls(
            back, memories::show, memories::search, memories::add, memories::edit, memories::delete, memories::link, memories::deleteAll,
        ) { export.launch("jarvis-memories.json") },
        stage,
    )
}

/** What has risen over the memories. */
internal sealed interface MemorySheet {
    data object Writing : MemorySheet
    data class Changing(val note: Note) : MemorySheet
    data class Linking(val id: String) : MemorySheet
}

/** Who the owner talks to. The brain may lie in another one's room. */
private val LocalName = staticCompositionLocalOf { Persona.Iris.name }

/**
 * Everything that Jarvis has kept. The brain hangs in the room, and each of its dots is a memory or a note. The list has the
 * same in words. What is open lies on the plates below, so that the rest can still be touched.
 *
 * @param stage Draws the brain. Without it only its place is empty.
 */
@Composable
internal fun MemoryScreen(state: MemoryState, calls: MemoryCalls, stage: MemoryStage? = null, opened: String? = null, sheet: MemorySheet? = null) {
    val chosen = Look.who
    val who = state.view.colours(chosen, Look.his)
    CompositionLocalProvider(LocalName provides chosen.name) {
        if (who == chosen) Memories(state, calls, stage, opened, sheet) else JarvisTheme(who, Look.still) { Memories(state, calls, stage, opened, sheet) }
    }
}

@Composable
private fun Memories(state: MemoryState, calls: MemoryCalls, stage: MemoryStage?, opened: String?, sheet: MemorySheet?) {
    var openId by remember { mutableStateOf(opened) }
    var over by remember { mutableStateOf(sheet) }
    var only by remember { mutableStateOf<Kind?>(null) }
    var deleting by remember { mutableStateOf<Note?>(null) }
    var deletingAll by remember { mutableStateOf(false) }
    val open = state.notes.find { it.id == openId }
    val list = state.view == MemoryView.List
    val covered = over != null || deleting != null || deletingAll
    BackHandler(open != null && !covered) { openId = null }
    var top by remember { mutableFloatStateOf(0f) }
    var floor by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current.density

    Page(
        "Memories", Ways.MEMORIES, { if (open != null) openId = null else calls.back() }, covered,
        plates = {
            if (open != null) {
                Plate("Change", { over = MemorySheet.Changing(open) }, tall = 64.dp)
                Plate("Link", { over = MemorySheet.Linking(open.id) }, tall = 64.dp)
            } else {
                Plate("Write a note", { over = MemorySheet.Writing }, share = 1.5f, stuff = Stuff.Solid, tall = 64.dp)
                Plate(if (list) "Brain" else "List", { calls.show(if (list) MemoryView.Brain else MemoryView.List) }, tall = 64.dp)
            }
        },
        above = {
            val shown = lastOf(open)
            Opening(open != null) { if (shown != null) OpenNote(shown, state.linkedTo(shown.id)) { openId = it } }
        },
        under = if (list) null else ({ if (stage != null) Drawing(stage, state, openId, only, top, floor) { openId = it } }),
        over = {
            var written by remember(over is MemorySheet.Writing) { mutableStateOf("") }
            Rising(over is MemorySheet.Writing, "New note", { over = null }) {
                Words(written, "What do you want to keep?") { written = it }
                Plates {
                    Plate("Keep writing later", { over = null }, tall = 64.dp)
                    Plate("Save note", { over = null; calls.add(written) }, stuff = Stuff.Live, enabled = written.isNotBlank(), tall = 64.dp)
                }
            }
            val changing = lastOf((over as? MemorySheet.Changing)?.note)
            var text by remember(changing?.id, over is MemorySheet.Changing) { mutableStateOf(changing?.text.orEmpty()) }
            Rising(over is MemorySheet.Changing, if (changing?.fact == true) "Change this memory" else "Change this note", { over = null }) {
                Words(text, "Words") { text = it }
                Plates {
                    Plate("Delete", { over = null; deleting = changing }, tall = 64.dp)
                    Plate("Save", { over = null; changing?.let { calls.edit(it, text) } }, share = 1.4f, stuff = Stuff.Live, enabled = text.isNotBlank() && text != changing?.text, tall = 64.dp)
                }
            }
            val from = lastOf(state.notes.find { it.id == (over as? MemorySheet.Linking)?.id })
            Rising(over is MemorySheet.Linking, "Links", { over = null }) { if (from != null) Links(from, state, calls) { over = null } }

            val leaving = lastOf(deleting)
            Ask(
                deleting != null, if (leaving?.fact == true) "Delete this memory?" else "Delete this note?",
                "“${title(leaving?.text.orEmpty(), 80)}” and its links will be gone for good.", "Delete", { deleting = null },
            ) { openId = null; leaving?.let(calls.delete) }
            Ask(
                deletingAll, "Delete every memory and note?",
                "${LocalName.current} will forget everything it has learned about you, and your notes, their links and this chat will be gone. You can’t undo this.",
                "Delete everything", { deletingAll = false }, calls.deleteAll,
            )
        },
    ) {
        if (list) MemoryList(state, calls, only, { only = it }, openId, { openId = it.id }) { deletingAll = true }
        else Column(
            Modifier.fillMaxSize().onGloballyPositioned {
                floor = (it.positionInRoot().y + it.size.height) / density
            },
        ) {
            Column(Modifier.onGloballyPositioned { top = (it.positionInRoot().y + it.size.height) / density }) {
                Counts(state, only) { only = it }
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

/** How many there are of each kind. Touching a label leaves only those. */
@Composable
private fun Counts(state: MemoryState, only: Kind?, choose: (Kind?) -> Unit) {
    if (state.notes.isEmpty()) return
    val links = state.map?.links.orEmpty().size
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Look.edge), Arrangement.spacedBy(Look.gap), Alignment.CenterVertically) {
        for (kind in Kind.entries) {
            val many = state.notes.count { it.kind == kind }
            if (many == 0) continue
            val touch = remember { MutableInteractionSource() }
            Box(
                Modifier.selectable(only == kind, touch, null, role = Role.Checkbox) { choose(kind.takeIf { only != kind }) }.heightIn(min = 48.dp).widthIn(min = 48.dp), Alignment.CenterStart,
            ) {
                val stuff = if (only == kind) Stuff.Solid else Stuff.Soft
                Row(Modifier.plate(stuff, touch).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Dot(kind)
                    Text(kind.count(many), color = if (only == kind) Look.ground else Look.line, style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        if (links > 0) Quiet(counted(links, "link", "links"), Modifier.padding(start = 8.dp), MaterialTheme.typography.titleSmall)
    }
}

private fun Kind.count(many: Int) = when (this) {
    Kind.Fact -> counted(many, "memory", "memories")
    Kind.Own -> counted(many, "note", "notes")
    Kind.Reply -> counted(many, "kept reply", "kept replies")
}

private fun counted(count: Int, one: String, many: String) = "$count ${if (count == 1) one else many}"

@Composable
private fun Drawing(stage: MemoryStage, state: MemoryState, open: String?, only: Kind?, top: Float, floor: Float, picked: (String?) -> Unit) {
    val still = Look.still
    stage.picked = picked
    LaunchedEffect(stage, state.map) { state.map?.let(stage::load) }
    LaunchedEffect(stage, open) { stage.open(open) }
    LaunchedEffect(stage, only) { stage.only(only) }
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
private fun OpenNote(note: Note, linked: List<Note>, open: (String) -> Unit) = ReadingPlate(stuff = Stuff.Solid) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Dot(note.kind)
        Quiet(note.whose(), style = MaterialTheme.typography.bodySmall)
    }
    Box(Modifier.heightIn(max = 210.dp).verticalScroll(rememberScrollState())) {
        Text(note.text, color = Look.line, style = if (note.text.length < 120) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.bodyLarge)
    }
    if (linked.isEmpty()) Quiet("Not linked to anything yet.", style = MaterialTheme.typography.bodySmall)
    else Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(Look.gap)) {
        for (other in linked) {
            val touch = remember { MutableInteractionSource() }
            Row(
                Modifier.plate(Stuff.Soft, touch).clickable(touch, null, onClickLabel = "Open", role = Role.Button) { open(other.id) }.heightIn(min = 48.dp).padding(horizontal = Look.inset),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Dot(other.kind)
                Text(title(other.text, 30), color = Look.line, style = MaterialTheme.typography.titleSmall)
            }
        }
    }
}

@Composable
private fun Note.whose() = from?.let { "Added by $it" } ?: kind.words(LocalName.current)

/** The colours of the dots, a little deeper where the ground is pale. */
@Composable
private fun Dot(kind: Kind) {
    val colour = when (kind) {
        Kind.Fact -> Color(0xFFE89C14)
        Kind.Own -> Color(0xFF2FA394)
        Kind.Reply -> Color(0xFFD9689F)
    }
    Spacer(Modifier.padding(end = 7.dp).size(9.dp).background(colour, CircleShape))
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
    val others = state.notes.asReversed().filter { it.id != note.id && it.text.contains(query.trim(), ignoreCase = true) }.sortedBy { it.id !in first }
    ReadingPlate(stuff = Stuff.Solid) { Heading("Link “${title(note.text, 40)}” to") }
    if (state.notes.size > 6) WritingPlate(query, { query = it }, "Search", singleLine = true)
    if (others.isEmpty()) ReadingPlate { Quiet(if (query.isBlank()) "There is nothing else to link to yet." else "No matches.") }
    for (other in others.take(SHOWN)) {
        val on = other.id in linked
        ChoicePlate(title(other.text, 90), on, { calls.link(note, other, !on) }, other.whose())
    }
    if (others.size > SHOWN) ReadingPlate { Quiet("Search to see the other ${others.size - SHOWN}.") }
    Plate("Done", close, Modifier.fillMaxWidth(), Stuff.Live)
}

private const val SHOWN = 30

@Composable
private fun MemoryList(state: MemoryState, calls: MemoryCalls, only: Kind?, choose: (Kind?) -> Unit, openId: String?, open: (Note) -> Unit, deleteAll: () -> Unit) {
    val list = rememberLazyListState()
    val found = if (only == null) state.found else state.found.filter { it.kind == only }
    LazyColumn(Modifier.fillMaxSize().edges({ list.canScrollBackward }, { list.canScrollForward }), list, PaddingValues(bottom = 32.dp)) {
        item {
            Column(Modifier.padding(horizontal = Look.rim)) {
                WritingPlate(state.query, calls.search, "Search your memories and notes", singleLine = true)
            }
            Counts(state, only, choose)
            state.message?.let { News(it, Modifier.padding(horizontal = Look.edge).padding(top = 8.dp)) }
            if (state.map != null && found.isEmpty()) {
                Quiet(if (state.query.isBlank()) "Nothing yet. Say “note this…” or “remember that…”, or just chat." else "No matches.", Modifier.padding(horizontal = Look.edge).padding(top = 16.dp))
            }
            Spacer(Modifier.height(10.dp))
        }
        itemsIndexed(found, key = { _, note -> note.id }) { i, note ->
            Kept(
                note.text, listOfNotNull(note.whose(), state.linkedTo(note.id).size.takeIf { it > 0 }?.let { counted(it, "link", "links") }).joinToString(", "),
                (i - list.firstVisibleItemIndex).coerceIn(0, 10) + 2, Modifier.animateItem(tween(200), Look.settle(IntOffset.VisibilityThreshold), tween(120)), note.kind, chosen = note.id == openId,
            ) { open(note) }
        }
        if (state.notes.isNotEmpty()) item {
            Plates(Modifier.padding(horizontal = Look.rim).padding(top = 28.dp)) {
                Plate("Save a copy", calls.export)
                Plate("Delete everything", deleteAll)
            }
        }
    }
}

/** Something that was kept, in words that lie on nothing, with a line about it. */
@Composable
internal fun Kept(text: String, about: String, order: Int, modifier: Modifier = Modifier, kind: Kind? = null, chosen: Boolean = false, open: () -> Unit) {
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
            if (kind != null) Dot(kind)
            Quiet(about, style = MaterialTheme.typography.bodySmall)
        }
    }
}
