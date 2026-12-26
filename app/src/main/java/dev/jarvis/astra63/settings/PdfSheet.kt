package dev.jarvis.astra63.settings

import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.notes.Highlight
import dev.jarvis.astra63.core.notes.LetterModels
import dev.jarvis.astra63.core.notes.PageWord
import dev.jarvis.astra63.core.notes.PdfPlace
import dev.jarvis.astra63.core.notes.Spot
import dev.jarvis.astra63.core.notes.linesOf
import dev.jarvis.astra63.core.notes.marked
import dev.jarvis.astra63.core.notes.passageOf
import dev.jarvis.astra63.core.notes.within
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.WritingPlate
import dev.jarvis.astra63.memory.Leaves
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The pages of a PDF that is kept, from one [place] on. */
internal data class Viewing(val id: String, val place: PdfPlace? = null) : MemorySheet

internal class PdfCalls(
    /** The pages of a PDF, or null when its file isn't here. Whoever asks closes them. */
    val open: suspend (Note) -> Leaves? = { null },
    val keep: (pdf: Note, place: PdfPlace, passage: String, thought: String) -> Unit = { _, _, _, _ -> },
)

/** What the finger has marked. @property box Drawn on a page that is only a picture, or null when words are marked. */
private data class Mark(val words: List<PageWord>, val box: Spot?) {
    val spots get() = box?.let(::listOf) ?: linesOf(words)
}

/**
 * Pages of a PDF over the whole screen. One finger marks a passage, two fingers move and enlarge the page. Touching a mark
 * that was kept opens its note.
 */
@Composable
internal fun PdfView(pdf: Note, place: PdfPlace?, kept: List<Highlight>, calls: PdfCalls, back: () -> Unit, open: (Note) -> Unit) {
    var leaves by remember(pdf.id) { mutableStateOf<Leaves?>(null) }
    var problem by remember(pdf.id) { mutableStateOf<String?>(null) }
    LaunchedEffect(pdf.id) {
        try {
            leaves = calls.open(pdf)
            if (leaves == null) problem = "That file isn’t on this phone. Its words are still in the note."
        } catch (failure: PartFailure) {
            problem = failure.message
        }
    }
    // What was open goes, not what has just taken its place.
    val opened = leaves
    DisposableEffect(opened) { onDispose { opened?.close() } }
    BackHandler { back() }
    Column(
        Modifier.fillMaxSize().background(Look.ground).windowInsetsPadding(WindowInsets.safeDrawing).padding(Look.rim).semantics { paneTitle = "Pages"; isTraversalGroup = true },
        Arrangement.spacedBy(Look.gap),
    ) {
        val now = leaves
        if (now == null) {
            Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { Quiet(problem ?: "Opening it.") }
            Plates { Plate("Back", back, tall = 64.dp) }
        } else Pages(pdf, now, place, kept, calls.keep, back, open)
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Pages(pdf: Note, leaves: Leaves, place: PdfPlace?, kept: List<Highlight>, keep: (Note, PdfPlace, String, String) -> Unit, back: () -> Unit, open: (Note) -> Unit) {
    var page by rememberSaveable(pdf.id, place) { mutableIntStateOf(((place?.page ?: 1) - 1).coerceIn(0, maxOf(0, leaves.count - 1))) }
    val words by produceState<List<PageWord>?>(null, leaves, page) { value = null; value = try { leaves.words(page) } catch (_: PartFailure) { emptyList() } }
    var mark by remember(page) { mutableStateOf<Mark?>(null) }
    var passage by remember(page) { mutableStateOf("") }
    var thought by remember(page) { mutableStateOf("") }
    // Null until it is known whether what is in the box can be read.
    var unread by remember(page) { mutableStateOf(false) }
    var fetched by remember(page) { mutableStateOf<Float?>(null) }
    var message by remember(page) { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    var reading by remember { mutableStateOf<Job?>(null) }
    fun read(box: Spot, fetch: Boolean) {
        reading?.cancel()
        reading = scope.launch {
            message = if (fetch) null else "Reading it."
            try {
                val found = leaves.read(page, box, fetch) { fetched = it }
                unread = found == null
                passage = found.orEmpty()
                message = if (found?.isEmpty() == true) "I found no words there. You can still keep the place." else null
            } catch (failure: PartFailure) {
                message = failure.message
            } finally {
                fetched = null
            }
        }
    }
    val here = kept.filter { it.place.page == page + 1 }
    Leaf(
        leaves, page, words, mark, here, place?.spots.orEmpty().takeIf { place?.page == page + 1 }.orEmpty(), Modifier.weight(1f),
        { new -> mark = new; if (new == null) { reading?.cancel(); passage = ""; unread = false; message = null } },
        { done -> if (done.box == null || done.words.isNotEmpty()) passage = passageOf(done.words) else read(done.box, fetch = false) },
    ) { touched -> open(touched.note) }
    val marks = mark
    if (marks != null) Column(Modifier.heightIn(max = 330.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(Look.gap)) {
        ReadingPlate { Quiet(fetched?.let { "Getting what reads pictures: ${(it * 100).toInt()}%." } ?: message ?: passage.ifEmpty { "This page is a picture, so its words can’t be marked. You can keep the place with a thought of your own." }.let { if (it.length > 400) it.take(400) + "…" else it }) }
        if (unread && fetched == null) Plate("Read the words in it (${LetterModels.totalBytes / 1_000_000} MB, once)", { marks.box?.let { read(it, fetch = true) } }, Modifier.fillMaxWidth())
        WritingPlate(thought, { thought = it }, "What you think of it", Modifier.fillMaxWidth(), "Your thought, if you have one")
        Plates {
            Plate("Leave it", { mark = null; passage = ""; thought = ""; unread = false }, tall = 64.dp)
            Plate("Keep this passage", { keep(pdf, PdfPlace(page + 1, marks.spots), passage, thought); mark = null; passage = ""; thought = ""; unread = false }, stuff = Stuff.Live, enabled = fetched == null && (passage.isNotEmpty() || thought.isNotBlank()), tall = 64.dp)
        }
    } else {
        Quiet("Page ${page + 1} of ${leaves.count}. " + if (words?.isEmpty() == true) "Draw a box around a passage to keep it." else "Draw a finger over a passage to keep it.")
        Plates {
            Plate("Back", back, tall = 64.dp)
            Plate("Page before", { page-- }, enabled = page > 0, tall = 64.dp)
            Plate("Next page", { page++ }, enabled = page < leaves.count - 1, tall = 64.dp)
        }
    }
}

/** One page with its marks. */
@Composable
private fun Leaf(
    leaves: Leaves, page: Int, words: List<PageWord>?, mark: Mark?, kept: List<Highlight>, shown: List<Spot>, modifier: Modifier,
    change: (Mark?) -> Unit, done: (Mark) -> Unit, touch: (Highlight) -> Unit,
) = BoxWithConstraints(modifier.fillMaxWidth().clipToBounds()) {
    val density = LocalDensity.current
    val wide = with(density) { maxWidth.toPx() }
    val high = with(density) { maxHeight.toPx() }
    var failed by remember(page) { mutableStateOf<String?>(null) }
    // Drawn twice as large as it is shown, so that it stays sharp when it is enlarged.
    val picture by produceState<Bitmap?>(null, leaves, page, wide) { value = null; value = try { leaves.picture(page, (wide * 2).roundToInt().coerceIn(1, 3_000)) } catch (failure: PartFailure) { failed = failure.message; null } }
    var zoom by remember(page) { mutableFloatStateOf(1f) }
    var moved by remember(page) { mutableStateOf(Offset.Zero) }
    val now = picture ?: return@BoxWithConstraints Box(Modifier.fillMaxSize(), Alignment.Center) { Quiet(failed ?: "Drawing the page.") }
    val fit = minOf(wide / now.width, high / now.height)
    val size = Size(now.width * fit * zoom, now.height * fit * zoom)
    fun kept(at: Offset) = Offset(if (size.width <= wide) (wide - size.width) / 2 else at.x.coerceIn(wide - size.width, 0f), if (size.height <= high) (high - size.height) / 2 else at.y.coerceIn(high - size.height, 0f))
    val corner = kept(moved)
    val area by rememberUpdatedState(Rect(corner, size))
    val known by rememberUpdatedState(words)
    val marks by rememberUpdatedState(kept)
    val image = remember(now) { now.asImageBitmap() }
    val hue = Look.palette.hot
    Canvas(
        Modifier.fillMaxSize().semantics { contentDescription = "Page ${page + 1} of ${leaves.count}" }.pointerInput(page) {
            awaitEachGesture {
                val down = awaitFirstDown()
                fun at(place: Offset) = Offset((place.x - area.left) / area.width, (place.y - area.top) / area.height)
                val from = at(down.position)
                var last: Mark? = null
                var travelled = 0f
                var two = false
                while (true) {
                    val event = awaitPointerEvent()
                    if (event.changes.none { it.pressed }) break
                    if (event.changes.count { it.pressed } > 1) {
                        // A second finger means that the page is moved and nothing is marked.
                        if (!two && last != null) change(null)
                        two = true
                        last = null
                        val centre = event.calculateCentroid()
                        val by = (zoom * event.calculateZoom()).coerceIn(1f, 6f) / zoom
                        if (centre != Offset.Unspecified) moved = centre - (centre - area.topLeft) * by + event.calculatePan()
                        zoom *= by
                    } else if (!two) {
                        val finger = event.changes.first { it.pressed }
                        travelled = maxOf(travelled, (finger.position - down.position).getDistance())
                        if (travelled > viewConfiguration.touchSlop) {
                            val to = at(finger.position)
                            val all = known ?: emptyList()
                            last = if (all.isEmpty()) Mark(emptyList(), Spot.between(from.x, from.y, to.x, to.y)) else marked(all, from.x, from.y, to.x, to.y).takeIf { it.isNotEmpty() }?.let { Mark(it, null) }
                            change(last)
                        }
                    }
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
                val made = last
                if (made != null) {
                    // A box that nobody could have drawn on purpose.
                    if (made.box != null && (made.box.width < 0.02f || made.box.height < 0.01f)) change(null) else done(made)
                } else if (!two) {
                    change(null)
                    marks.find { mark -> mark.place.spots.any { from.x in it.left..it.right && from.y in it.top..it.bottom } }?.let(touch)
                }
            }
        },
    ) {
        drawImage(image, IntOffset.Zero, IntSize(now.width, now.height), IntOffset(corner.x.roundToInt(), corner.y.roundToInt()), IntSize(size.width.roundToInt(), size.height.roundToInt()))
        fun paint(spot: Spot, colour: Color) = drawRect(colour, Offset(corner.x + spot.left * size.width, corner.y + spot.top * size.height), Size(spot.width * size.width, spot.height * size.height), blendMode = BlendMode.Multiply)
        for (one in kept) for (spot in one.place.spots) paint(spot, KEPT)
        for (spot in shown) drawRect(hue, Offset(corner.x + spot.left * size.width, corner.y + spot.top * size.height), Size(spot.width * size.width, spot.height * size.height), style = Stroke(2.dp.toPx()))
        for (spot in mark?.spots.orEmpty()) paint(spot, MARKED)
    }
}

/** Colours of a felt pen. They lie over a white page, whatever colours the room has. */
private val KEPT = Color(0xFFFFE680)
private val MARKED = Color(0xFFA8D8FF)
