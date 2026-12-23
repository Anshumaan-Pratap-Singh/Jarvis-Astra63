package dev.jarvis.astra63.settings

import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.look.Ask
import dev.jarvis.astra63.look.Glyph
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.JarvisTheme
import dev.jarvis.astra63.look.Kind
import dev.jarvis.astra63.look.HisLook
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.MOST_NODES
import dev.jarvis.astra63.look.MemoryStage
import dev.jarvis.astra63.look.News
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.Room
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.RoundButton
import dev.jarvis.astra63.look.RoundLook
import dev.jarvis.astra63.look.Segments
import dev.jarvis.astra63.look.Sheet
import dev.jarvis.astra63.look.SheetRow
import dev.jarvis.astra63.look.Sky
import dev.jarvis.astra63.look.Spot
import dev.jarvis.astra63.look.Title
import dev.jarvis.astra63.look.TurnedOver
import dev.jarvis.astra63.look.WritingLine
import dev.jarvis.astra63.look.gives
import dev.jarvis.astra63.look.grouped
import dev.jarvis.astra63.look.kind
import dev.jarvis.astra63.look.lastOf
import dev.jarvis.astra63.look.title
import dev.jarvis.astra63.look.underEdge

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

/** The brain lies on Brahma's dark red, whoever is chosen. The list keeps the owner's choice. */
private fun MemoryView.colours(chosen: Persona) = when (this) {
    MemoryView.Brain -> Persona.Brahma
    MemoryView.List -> chosen
}

/**
 * Connects the memories to the phone.
 *
 * @param dress Fits the bars at the edges of the screen to the colours of a room, or to those of the chosen character's when null.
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
    val room = if (state.view == MemoryView.List) Look.room else state.view.colours(Look.who).room
    DisposableEffect(room) {
        dress(room)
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

/** What lies over the screen. */
internal sealed interface MemorySheet {
    data object Writing : MemorySheet
    data class Changing(val note: Note) : MemorySheet
    data class Linking(val id: String) : MemorySheet
}

/** @param stage Draws the brain. Without it only its place is empty. */
@Composable
internal fun MemoryScreen(state: MemoryState, calls: MemoryCalls, stage: MemoryStage? = null, opened: String? = null, sheet: MemorySheet? = null) =
    CompositionLocalProvider(LocalName provides Look.who.name) { JarvisTheme(state.view.colours(Look.who), Look.still, if (state.view == MemoryView.List) Look.his else HisLook()) {
        var openId by remember { mutableStateOf(opened) }
        var over by remember { mutableStateOf(sheet) }
        var deleting by remember { mutableStateOf<Note?>(null) }
        var deletingAll by remember { mutableStateOf(false) }
        val open = state.notes.find { it.id == openId }
        val list = state.view == MemoryView.List
        val covered = over != null || deleting != null || deletingAll || list && open != null
        BackHandler(openId != null && !covered) { openId = null }
        val details: @Composable (Note) -> Unit = { note ->
            Details(note, state.linkedTo(note.id), { openId = it }, { over = MemorySheet.Linking(note.id) }, { over = MemorySheet.Changing(note) })
        }

        Box(Modifier.fillMaxSize().background(Look.ground)) {
            BoxWithConstraints((if (covered) Modifier.clearAndSetSemantics {} else Modifier).fillMaxSize()) {
                if (list) Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).imePadding()) {
                    Top(state.view, calls)
                    MemoryList(state, calls, { openId = it.id }, { over = MemorySheet.Writing }) { deletingAll = true }
                } else {
                    val wide = maxWidth > maxHeight
                    var top by remember { mutableFloatStateOf(0f) }
                    var tall by remember { mutableFloatStateOf(0f) }
                    val density = LocalDensity.current.density
                    val height = maxHeight.value
                    Sky(Modifier.fillMaxSize())
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            if (stage != null) Drawing(stage, state, openId, top, if (wide) height else height - tall) { openId = it }
                            Top(state.view, calls, Modifier.onSizeChanged { top = it.height / density }.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)))
                            if (!wide) Panel(false, Modifier.align(Alignment.BottomCenter).onSizeChanged { tall = it.height / density }) {
                                if (open != null) Opened({ openId = null }) { details(open) } else Overview(state) { over = MemorySheet.Writing }
                            }
                        }
                        if (wide) Panel(true, Modifier.width(360.dp).fillMaxHeight()) {
                            if (open != null) Opened({ openId = null }) { details(open) } else Overview(state) { over = MemorySheet.Writing }
                        }
                    }
                }
            }

            val shown = lastOf(open.takeIf { list })
            Sheet(list && open != null && over == null && deleting == null, "Memory", { openId = null }) { shown?.let { details(it) } }

            var written by remember(over is MemorySheet.Writing) { mutableStateOf("") }
            Sheet(over is MemorySheet.Writing, "New note", { over = null }) {
                Heading("Write a note", Modifier.padding(top = 6.dp, bottom = 14.dp))
                Words(written) { written = it }
                Pill("Save note", { over = null; calls.add(written) }, Modifier.fillMaxWidth().padding(top = 20.dp), enabled = written.isNotBlank())
            }

            val changing = lastOf((over as? MemorySheet.Changing)?.note)
            var text by remember(changing?.id, over is MemorySheet.Changing) { mutableStateOf(changing?.text.orEmpty()) }
            Sheet(over is MemorySheet.Changing, "Change", { over = null }) {
                Heading(if (changing?.fact == true) "Change this memory" else "Change this note", Modifier.padding(top = 6.dp, bottom = 14.dp))
                Words(text) { text = it }
                Row(Modifier.fillMaxWidth().padding(top = 20.dp), Arrangement.spacedBy(12.dp)) {
                    Pill("Delete", { over = null; deleting = changing }, Modifier.weight(1f), filled = false)
                    Pill("Save", { over = null; changing?.let { calls.edit(it, text) } }, Modifier.weight(1.4f), enabled = text.isNotBlank() && text != changing?.text)
                }
            }

            val from = lastOf(state.notes.find { it.id == (over as? MemorySheet.Linking)?.id })
            Sheet(over is MemorySheet.Linking, "Links", { over = null }) { if (from != null) Links(from, state, calls) }

            val leaving = lastOf(deleting)
            Ask(
                deleting != null, if (leaving?.fact == true) "Delete this memory?" else "Delete this note?",
                "“${title(leaving?.text.orEmpty(), 80)}” and its links will be gone for good.", "Delete", { deleting = null },
            ) { openId = null; leaving?.let(calls.delete) }
            Ask(
                deletingAll, "Delete every memory and note?",
                "${named()} will forget everything it has learned about you, and your notes, their links and this chat will be gone. You can’t undo this.",
                "Delete everything", { deletingAll = false }, calls.deleteAll,
            )
        }
    } }

/** Who the owner talks to. The brain keeps its own colours, whoever that is. */
private val LocalName = staticCompositionLocalOf { Persona.Iris.name }

@Composable
private fun named() = LocalName.current

/** The way back, and the two ways to look. */
@Composable
private fun Top(view: MemoryView, calls: MemoryCalls, modifier: Modifier = Modifier) = Row(
    modifier.fillMaxWidth().padding(start = 12.dp, top = 4.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically,
) {
    RoundButton(Glyph.Back, "Back", calls.back, size = 48.dp, look = RoundLook.Bare)
    Spacer(Modifier.weight(1f))
    Segments(MemoryView.entries, view, { it.name }, calls.show, Modifier.padding(start = 8.dp, end = 16.dp), fill = false)
}

@Composable
private fun Drawing(stage: MemoryStage, state: MemoryState, open: String?, top: Float, floor: Float, picked: (String?) -> Unit) {
    val still = Look.still
    stage.picked = picked
    LaunchedEffect(stage, state.map) { state.map?.let(stage::load) }
    LaunchedEffect(stage, open) { stage.open(open) }
    LaunchedEffect(stage, still) { stage.still(still) }
    LaunchedEffect(stage, top, floor) { if (top > 0f && floor > top) stage.area(top, floor) }
    LifecycleStartEffect(stage) {
        stage.resume()
        onStopOrDispose { stage.pause() }
    }
    AndroidView({ stage.view() }, Modifier.fillMaxSize().clearAndSetSemantics {})
}

/** The words that belong to the brain, on a panel of the same colours turned inside out. */
@Composable
private fun Panel(side: Boolean, modifier: Modifier, content: @Composable () -> Unit) = TurnedOver {
    val shape = if (side) RoundedCornerShape(topStart = 32.dp, bottomStart = 32.dp) else RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp)
    val edges = if (side) WindowInsetsSides.Vertical + WindowInsetsSides.End else WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal
    Box(
        modifier.widthIn(max = 640.dp).fillMaxWidth().clip(shape).background(Look.ground).semantics { isTraversalGroup = true }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(edges)).padding(start = Look.edge, end = Look.edge, top = 20.dp, bottom = 18.dp),
    ) { content() }
}

@Composable
private fun Overview(state: MemoryState, write: () -> Unit) = Column(Modifier.verticalScroll(rememberScrollState())) {
    val facts = state.notes.count { it.fact }
    val notes = state.notes.size - facts
    val links = state.map?.links.orEmpty().size
    if (state.map != null) {
        Heading(
            listOfNotNull(
                counted(facts, "memory", "memories"), counted(notes, "note", "notes"), counted(links, "link", "links"),
            ).joinToString(", ").ifEmpty { "Nothing saved yet" },
        )
        Quiet(
            when {
                state.notes.isEmpty() -> "Say “note this…” or “remember that…”, and it appears here."
                state.notes.size > MOST_NODES -> "This shows the newest $MOST_NODES. The list has them all."
                else -> "Tap one to read it."
            },
            Modifier.padding(top = 6.dp),
        )
        if (state.notes.map { it.kind }.distinct().size > 1) FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(18.dp), Arrangement.spacedBy(6.dp)) {
            for (kind in Kind.entries) if (state.notes.any { it.kind == kind }) Row(verticalAlignment = Alignment.CenterVertically) {
                Dot(kind)
                Text(kind.short, style = MaterialTheme.typography.labelMedium)
            }
        }
    }
    state.message?.let { News(it, Modifier.padding(top = 10.dp)) }
    Pill("Write a note", write, Modifier.fillMaxWidth().padding(top = 16.dp))
}

private fun counted(count: Int, one: String, many: String) = if (count == 0) null else "$count ${if (count == 1) one else many}"

@Composable
private fun Opened(close: () -> Unit, content: @Composable () -> Unit) = Box {
    content()
    RoundButton(Glyph.Close, "Close", close, Modifier.align(Alignment.TopEnd), size = 48.dp, look = RoundLook.Bare)
}

/** One memory or note, whose it is, and what it is linked to. */
@Composable
private fun Details(note: Note, linked: List<Note>, open: (String) -> Unit, link: () -> Unit, change: () -> Unit) = Column {
    Row(Modifier.heightIn(min = 48.dp).padding(end = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Dot(note.kind)
        Quiet(note.from?.let { "Added by $it" } ?: note.kind.words(named()), style = MaterialTheme.typography.bodySmall)
    }
    Box(Modifier.heightIn(max = 190.dp).verticalScroll(rememberScrollState(), enabled = true)) {
        Text(note.text, style = if (note.text.length < 120) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge)
    }
    if (linked.isEmpty()) Quiet("Not linked to anything yet.", Modifier.padding(top = 12.dp))
    else Row(Modifier.padding(top = 14.dp).horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        for (other in linked) Chip(other) { open(other.id) }
    }
    Column(Modifier.fillMaxWidth().padding(top = 16.dp), Arrangement.spacedBy(12.dp)) {
        // Side by side there is no room for large letters.
        if (LocalDensity.current.fontScale > 1.5f) {
            Pill("Change", change, Modifier.fillMaxWidth(), filled = false)
            Pill("Link", link, Modifier.fillMaxWidth())
        } else Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Pill("Change", change, Modifier.weight(1f), filled = false)
            Pill("Link", link, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Chip(note: Note, open: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier.gives(source).background(Look.line.copy(alpha = 0.10f), shape).clickable(source, null, onClickLabel = "Open", role = Role.Button, onClick = open)
            .heightIn(min = 48.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(note.kind)
        Text(title(note.text, 30), style = MaterialTheme.typography.titleSmall)
    }
}

private val Kind.short get() = when (this) {
    Kind.Fact -> "Memories"
    Kind.Own -> "Notes"
    Kind.Reply -> "Replies you kept"
}

/** The colours of the nodes, a little deeper where the panel is pale. */
@Composable
private fun Dot(kind: Kind) {
    val colour = when (kind) {
        Kind.Fact -> Color(0xFFE89C14)
        Kind.Own -> Color(0xFF2FA394)
        Kind.Reply -> Color(0xFFD9689F)
    }
    Spacer(Modifier.padding(end = 8.dp).size(10.dp).background(colour, CircleShape).border(1.dp, Look.line.copy(alpha = 0.35f), CircleShape))
}

@Composable
private fun Words(text: String, change: (String) -> Unit) = WritingLine(
    text, change, "Words", showLabel = false, maxLines = 8, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences),
)

/** Everything that [note] could be linked to. A tick shows what it is linked to now. */
@Composable
private fun Links(note: Note, state: MemoryState, calls: MemoryCalls) {
    var query by remember(note.id) { mutableStateOf("") }
    val linked = state.linkedTo(note.id).mapTo(HashSet()) { it.id }
    // The order stays while the owner ticks, so that nothing jumps from under the finger.
    val first = remember(note.id) { linked.toSet() }
    val others = state.notes.asReversed().filter { it.id != note.id && it.text.contains(query.trim(), ignoreCase = true) }.sortedBy { it.id !in first }
    Heading("Link “${title(note.text, 40)}” to", Modifier.padding(top = 6.dp, bottom = 14.dp))
    if (state.notes.size > 6) WritingLine(query, { query = it }, "Search", Modifier.padding(bottom = 8.dp), singleLine = true, showLabel = false, hint = "Search")
    if (others.isEmpty()) Quiet(if (query.isBlank()) "There is nothing else to link to yet." else "No matches.", Modifier.padding(vertical = 12.dp))
    for (other in others.take(SHOWN)) {
        val on = other.id in linked
        SheetRow(title(other.text, 90), { calls.link(note, other, !on) }, other.from?.let { "Added by $it" } ?: other.kind.words(named()), chosen = on)
    }
    if (others.size > SHOWN) Quiet("Search to see the other ${others.size - SHOWN}.", Modifier.padding(top = 12.dp))
}

private const val SHOWN = 30

@Composable
private fun MemoryList(state: MemoryState, calls: MemoryCalls, open: (Note) -> Unit, write: () -> Unit, deleteAll: () -> Unit) {
    val list = rememberLazyListState()
    val end = WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues()
    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = 640.dp).fillMaxSize().underEdge { if (list.firstVisibleItemIndex > 0) 1_000f else list.firstVisibleItemScrollOffset.toFloat() },
            list, PaddingValues(start = Look.edge, end = Look.edge, bottom = end.calculateBottomPadding() + 32.dp),
        ) {
            item {
                Title("Memories and notes")
                WritingLine(state.query, calls.search, "Search your memories and notes", Modifier.padding(top = 8.dp), singleLine = true, showLabel = false, hint = "Search")
                state.message?.let { News(it, Modifier.padding(top = 12.dp)) }
                if (state.map != null && state.found.isEmpty()) {
                    Quiet(if (state.query.isBlank()) "Nothing yet. Say “note this…” or “remember that…”, or just chat." else "No matches.", Modifier.padding(top = 20.dp))
                }
            }
            itemsIndexed(state.found, key = { _, note -> note.id }) { i, note ->
                MemoryRow(note, state.linkedTo(note.id).size, Spot(i, state.found.size), Modifier.animateItem(tween(200), Look.settle(IntOffset.VisibilityThreshold), tween(120))) { open(note) }
            }
            item {
                FlowRow(Modifier.padding(top = 28.dp), Arrangement.spacedBy(12.dp), Arrangement.spacedBy(12.dp)) {
                    Pill("Write a note", write)
                    if (state.notes.isNotEmpty()) {
                        Pill("Save a copy", calls.export, filled = false)
                        Pill("Delete everything", deleteAll, filled = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun MemoryRow(note: Note, links: Int, spot: Spot, modifier: Modifier, open: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Column(
        modifier.padding(top = if (spot.first) 20.dp else Spot.GAP).fillMaxWidth().gives(source, 0.985f).grouped(spot, source)
            .clickable(source, null, onClickLabel = "Open", role = Role.Button, onClick = open)
            .heightIn(min = 68.dp).padding(horizontal = 20.dp, vertical = 14.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Text(title(note.text, 200), style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium, lineHeight = 24.sp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Dot(note.kind)
            Quiet(listOfNotNull(note.from?.let { "Added by $it" } ?: note.kind.words(named()), counted(links, "link", "links")).joinToString(", "), style = MaterialTheme.typography.bodySmall)
        }
    }
}
