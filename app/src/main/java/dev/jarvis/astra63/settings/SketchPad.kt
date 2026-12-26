package dev.jarvis.astra63.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.jarvis.astra63.core.notes.Dot
import dev.jarvis.astra63.core.notes.Form
import dev.jarvis.astra63.core.notes.SKETCH_COLOURS
import dev.jarvis.astra63.core.notes.Sketch
import dev.jarvis.astra63.core.notes.SketchMark
import dev.jarvis.astra63.core.notes.lines
import dev.jarvis.astra63.core.notes.simpler
import dev.jarvis.astra63.look.Ask
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.WritingPlate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Sketches wherever notes are shown or written.
 *
 * @property version Changes when one of them does. @property open Shows the pad with the sketch of this id, or an empty one
 * for null. Its second argument gets the id and the words of what was saved.
 */
internal class Pads(val version: Int = 0, val read: suspend (String) -> Sketch? = { null }, val open: (id: String?, saved: (String, String) -> Unit) -> Unit = { _, _ -> })

internal class SketchCalls(
    val read: suspend (String) -> Sketch? = { null },
    /** Keeps it under this id, and writes its words into the notes that have it. */
    val save: (id: String, sketch: Sketch) -> Unit = { _, _ -> },
)

internal val LocalPads = compositionLocalOf { Pads() }

/** @property id Null for a new one. */
internal class OpenPad(val id: String?, val saved: (String, String) -> Unit)

/** A sketch in a note. Touching it opens the pad. */
@Composable
internal fun SketchCard(id: String, words: String, saved: (String, String) -> Unit = { _, _ -> }) {
    val pads = LocalPads.current
    val sketch by produceState<Result<Sketch?>?>(null, id, pads.version) { value = Result.success(pads.read(id)) }
    val now = sketch?.getOrNull()
    if (sketch != null && now == null) return Quiet(if (words.isEmpty()) "A sketch that isn’t on this phone." else "A sketch that isn’t on this phone. Written in it: $words")
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Change", role = Role.Button) { pads.open(id, saved) }
            .semantics { contentDescription = if (words.isEmpty()) "Sketch" else "Sketch: $words" },
    ) { Drawn(now ?: Sketch(tall = 0.6f), Modifier.fillMaxWidth().aspectRatio(1 / (now?.tall ?: 0.6f))) }
}

@Composable
private fun Drawn(sketch: Sketch, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    val ink = Look.line
    Canvas(modifier.background(Look.quiet.copy(alpha = 0.08f))) { for (mark in sketch.marks) draw(mark, ink, measurer) }
}

private fun colour(index: Int, ink: Color) = if (index == 0) ink else Color(android.graphics.Color.parseColor(SKETCH_COLOURS[index]))

/** The canvas is as wide as the sketch. */
private fun DrawScope.draw(mark: SketchMark, ink: Color, measurer: TextMeasurer) {
    val wide = size.width
    val hue = colour(mark.colour, ink)
    fun Dot.at() = Offset(x * wide, y * wide)
    when (mark) {
        is SketchMark.Pen -> if (mark.dots.size == 1) drawCircle(hue, mark.thick * wide / 2, mark.dots[0].at()) else {
            // Curves through the middles look like handwriting. Straight pieces would show their corners.
            val path = Path().apply {
                moveTo(mark.dots[0].x * wide, mark.dots[0].y * wide)
                for (index in 1 until mark.dots.lastIndex) {
                    val here = mark.dots[index].at()
                    val next = mark.dots[index + 1].at()
                    quadraticTo(here.x, here.y, (here.x + next.x) / 2, (here.y + next.y) / 2)
                }
                mark.dots.last().at().let { lineTo(it.x, it.y) }
            }
            drawPath(path, hue, style = Stroke(mark.thick * wide, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        is SketchMark.Figure -> {
            val corner = Offset(min(mark.from.x, mark.to.x) * wide, min(mark.from.y, mark.to.y) * wide)
            val area = Size(abs(mark.to.x - mark.from.x) * wide, abs(mark.to.y - mark.from.y) * wide)
            val line = Stroke(mark.thick * wide, cap = StrokeCap.Round, join = StrokeJoin.Round)
            when (mark.form) {
                Form.Box -> drawRect(hue, corner, area, style = line)
                Form.Oval -> drawOval(hue, corner, area, style = line)
                Form.Line, Form.Arrow -> for ((from, to) in mark.lines()) drawLine(hue, from.at(), to.at(), mark.thick * wide, StrokeCap.Round)
            }
        }
        // Its size belongs to the drawing, so it doesn't grow with the letters of the phone.
        is SketchMark.Words -> drawText(measurer.measure(mark.text, TextStyle(hue, (mark.size * wide).toSp(), lineHeight = 1.25.em)), topLeft = mark.at.at())
    }
}

private enum class Tool(val words: String) { Pen("Pen"), Line("Line"), Arrow("Arrow"), Box("Box"), Oval("Circle"), Words("Text"), Eraser("Eraser") }
private enum class Thick(val words: String, val size: Float) { Fine("Fine", 0.004f), Middle("Medium", 0.008f), Broad("Thick", 0.018f) }

private val COLOUR_NAMES = listOf("Ink", "Red", "Blue", "Green", "Orange")

/** The pad over the whole screen. A finger or a pen draws. Once a pen has touched it, a hand that rests on it does nothing. */
@Composable
internal fun SketchPad(begun: Sketch?, save: (Sketch) -> Unit, back: () -> Unit) {
    var sketch by remember(begun) { mutableStateOf(begun) }
    var undo by remember(begun) { mutableStateOf(emptyList<Sketch>()) }
    var redo by remember(begun) { mutableStateOf(emptyList<Sketch>()) }
    var tool by remember { mutableStateOf(Tool.Pen) }
    var hue by remember { mutableIntStateOf(0) }
    var thick by remember { mutableStateOf(Thick.Middle) }
    var writesAt by remember { mutableStateOf<Dot?>(null) }
    var words by remember { mutableStateOf("") }
    var leaves by remember { mutableStateOf(false) }
    fun step(from: Sketch, to: Sketch) {
        if (from == to) return
        undo = (undo + from).takeLast(MOST_STEPS)
        redo = emptyList()
        sketch = to
    }
    val out = { if (undo.isEmpty()) back() else leaves = true }
    BackHandler { out() }
    Box(Modifier.fillMaxSize().background(Look.ground).semantics { paneTitle = "Sketch"; isTraversalGroup = true }) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).padding(Look.rim), Arrangement.spacedBy(Look.gap)) {
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) {
                val free = maxHeight / maxWidth
                // A new sketch is as high as there is room.
                val now = sketch ?: Sketch(tall = free.coerceIn(0.4f, 1.8f)).also { sketch = it }
                val wide = min(maxWidth.value, maxHeight.value / now.tall).dp
                Paper(now, tool, hue, thick.size, Modifier.size(wide, wide * now.tall), { writesAt = it }) { to -> step(now, to) }
            }
            val at = writesAt
            if (at != null) {
                WritingPlate(words, { words = it }, "What to write", Modifier.fillMaxWidth(), "It stands where you touched", maxLines = 3)
                Plates {
                    Plate("Leave it", { writesAt = null; words = "" }, tall = 64.dp)
                    Plate("Write it", { sketch?.let { step(it, it.copy(marks = it.marks + SketchMark.Words(words.trim(), at, 0.03f + thick.size * 2, hue))) }; writesAt = null; words = "" }, stuff = Stuff.Live, enabled = words.isNotBlank(), tall = 64.dp)
                }
                return@Column
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(Look.gap)) {
                for (one in Tool.entries) Plate(one.words, { tool = one }, stuff = if (one == tool) Stuff.Solid else Stuff.Soft)
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(Look.gap), Alignment.CenterVertically) {
                for (index in SKETCH_COLOURS.indices) Box(
                    Modifier.size(48.dp).selectable(index == hue, remember { MutableInteractionSource() }, null, role = Role.RadioButton) { hue = index }.semantics { contentDescription = COLOUR_NAMES[index] }, Alignment.Center,
                ) { Spacer(Modifier.size(if (index == hue) 34.dp else 26.dp).background(colour(index, Look.line), CircleShape).border(2.dp, if (index == hue) Look.palette.second else Color.Transparent, CircleShape)) }
                for (one in Thick.entries) Plate(one.words, { thick = one }, stuff = if (one == thick) Stuff.Solid else Stuff.Soft)
                Plate("Undo", { sketch?.let { redo = redo + it }; sketch = undo.last(); undo = undo.dropLast(1) }, enabled = undo.isNotEmpty())
                Plate("Redo", { sketch?.let { undo = undo + it }; sketch = redo.last(); redo = redo.dropLast(1) }, enabled = redo.isNotEmpty())
            }
            Plates {
                Plate("Back", out, tall = 64.dp)
                Plate("Save sketch", { sketch?.let(save) }, stuff = Stuff.Live, enabled = sketch?.marks.orEmpty().isNotEmpty() && undo.isNotEmpty(), tall = 64.dp)
            }
        }
        Ask(leaves, "Leave this sketch?", "What you drew since you opened it will be gone.", "Leave it", { leaves = false }) { leaves = false; back() }
    }
}

private const val MOST_STEPS = 100

@Composable
private fun Paper(sketch: Sketch, tool: Tool, hue: Int, thick: Float, modifier: Modifier, write: (Dot) -> Unit, change: (Sketch) -> Unit) {
    val measurer = rememberTextMeasurer()
    val ink = Look.line
    var drawing by remember { mutableStateOf<SketchMark?>(null) }
    var erasing by remember { mutableStateOf<Sketch?>(null) }
    var pen by remember { mutableStateOf(false) }
    val now by rememberUpdatedState(sketch)
    val near = with(LocalDensity.current) { 10.dp.toPx() }
    Canvas(
        modifier.clip(RoundedCornerShape(14.dp)).background(Look.quiet.copy(alpha = 0.08f)).semantics { contentDescription = "Drawing area" }.pointerInput(tool, hue, thick) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val byPen = down.type == PointerType.Stylus || down.type == PointerType.Eraser
                if (byPen) pen = true else if (pen && down.type == PointerType.Touch) return@awaitEachGesture
                val wide = size.width.toFloat()
                fun at(place: Offset) = Dot((place.x / wide).coerceIn(0f, 1f), (place.y / wide).coerceIn(0f, now.tall))
                val from = at(down.position)
                val erases = tool == Tool.Eraser || down.type == PointerType.Eraser
                val dots = arrayListOf(from)
                fun mark(to: Dot): SketchMark? = when (tool) {
                    Tool.Pen -> SketchMark.Pen(dots.toList(), hue, thick)
                    Tool.Line -> SketchMark.Figure(Form.Line, from, to, hue, thick)
                    Tool.Arrow -> SketchMark.Figure(Form.Arrow, from, to, hue, thick)
                    Tool.Box -> SketchMark.Figure(Form.Box, from, to, hue, thick)
                    Tool.Oval -> SketchMark.Figure(Form.Oval, from, to, hue, thick)
                    Tool.Words, Tool.Eraser -> null
                }
                if (erases) erasing = now.erased(from, near / wide)
                var last = from
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val finger = event.changes.find { it.id == down.id } ?: break
                        if (!finger.pressed) break
                        // The phone reports several places at once, and all of them belong to the line.
                        val places = finger.historical.map { it.position } + finger.position
                        for (place in places) {
                            last = at(place)
                            if (erases) erasing = erasing?.erased(last, near / wide) else dots += last
                        }
                        if (!erases) drawing = mark(last)
                        finger.consume()
                    }
                    val moves = max(abs(last.x - from.x), abs(last.y - from.y)) * wide > near / 2
                    when {
                        erases -> erasing?.let(change)
                        tool == Tool.Words -> write(from)
                        tool == Tool.Pen -> change(now.copy(marks = now.marks + SketchMark.Pen(if (moves) simpler(dots) else listOf(from), hue, thick)))
                        moves -> mark(last)?.let { change(now.copy(marks = now.marks + it)) }
                    }
                } finally {
                    drawing = null
                    erasing = null
                }
            }
        },
    ) {
        for (mark in (erasing ?: sketch).marks) draw(mark, ink, measurer)
        drawing?.let { draw(it, ink, measurer) }
    }
}
