package dev.jarvis.astra63.chat

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jarvis.astra63.look.FaceStage
import dev.jarvis.astra63.look.HisPart
import dev.jarvis.astra63.look.HisPlace
import dev.jarvis.astra63.look.Living
import dev.jarvis.astra63.look.LocalArrival
import dev.jarvis.astra63.look.LocalHere
import dev.jarvis.astra63.look.LocalStage
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Mood
import dev.jarvis.astra63.look.smooth
import dev.jarvis.astra63.look.travels

/** What the owner can do in the menu. */
internal class MenuCalls(
    val back: () -> Unit = {},
    val open: (Living) -> Unit = {},
    val talk: () -> Unit = {},
    val write: () -> Unit = {},
)

/** How the name of a place is called on the way to it. */
internal val Living.key get() = name

/**
 * Everywhere else in the app: seven cells, each tied to him by a nerve, with their names beside them. The name that is
 * touched goes along and becomes the name of the place that it leads to.
 *
 * @param stands How it stands in some of these places, which a screen reader says.
 */
@Composable
internal fun MenuScreen(stands: Map<Living, String>, calls: MenuCalls) {
    HisPart("idle", Mood.Idle, aside = false)
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val tall = maxHeight
        val row: @Composable () -> Unit = {
            TalkRow({ Drop("Talk", calls.talk) }, "Write" to calls.write, "Close" to calls.back)
        }
        // The nerves run all over the screen here.
        val nerves: FaceStage.(Float, Float, Float, Float) -> Unit = { _, _, _, _ -> words(-1000f, 10_000f) }
        if (maxWidth > maxHeight * 1.2f && maxHeight < 520.dp) Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                HisPlace(Modifier.fillMaxWidth().weight(1f), nerves) { wide, high -> minOf(wide * 0.36f, high / 2.3f) }
                row()
            }
            Ways(stands, calls.open, Modifier.weight(1.4f).fillMaxHeight())
        } else Column(Modifier.widthIn(max = 640.dp).fillMaxSize().align(Alignment.TopCenter)) {
            HisPlace(Modifier.fillMaxWidth().height(tall * if (LocalDensity.current.fontScale > 1.45f) 0.13f else 0.22f), nerves) { wide, high -> minOf(wide * 0.2f, high * 0.46f) }
            Ways(stands, calls.open, Modifier.weight(1f).fillMaxWidth())
            row()
        }
    }
}

/** The names of all places below each other, on the left and on the right in turn, and beside each of them the room for its cell. */
@Composable
private fun Ways(stands: Map<Living, String>, open: (Living) -> Unit, modifier: Modifier) = BoxWithConstraints(modifier) {
    val all = Living.entries
    val cell = minOf(maxWidth * 0.135f, 74.dp)
    val stage = LocalStage.current
    val here = LocalHere.current
    val density = LocalDensity.current
    // For each its middle in dp, its size, how much it is lit up and how much of it there is, as the stage takes them.
    val cells = remember { FloatArray(all.size * 5) }
    val tell = { if (here && cells.indices.all { it % 5 != 2 || cells[it] > 0f }) stage?.cells(cells.copyOf()) }
    val large = density.fontScale
    val each = (maxHeight / all.size).coerceAtLeast(48.dp * large.coerceIn(1f, 1.4f))
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        for ((i, where) in all.withIndex()) {
            val left = i % 2 == 0
            Way(where, stands[where], i, left, cell, stage == null, open, Modifier.fillMaxWidth().height(each)) { at, wide, near ->
                val from = with(density) { Offset(at.x.toDp().value, at.y.toDp().value) }
                val aside = minOf(wide * (0.135f + 0.02f * (i * 0.618f % 1)), 74f)
                floatArrayOf(from.x + if (left) aside else wide - aside, from.y, if (near) 19f else 14.5f, if (near) 1f else 0f, 1f).copyInto(cells, i * 5)
                tell()
            }
        }
    }
}

/**
 * One of the names.
 *
 * @param alone There is nobody to draw its cell, so it draws one itself.
 * @param placed Is told where the middle of its left side is in pixels, how wide it is in dp, and whether a finger is on it.
 */
@Composable
private fun Way(where: Living, stands: String?, order: Int, left: Boolean, cell: Dp, alone: Boolean, open: (Living) -> Unit, modifier: Modifier, placed: (Offset, Float, Boolean) -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val on = pressed || focused
    val near by animateFloatAsState(if (on) 1f else 0f, if (Look.still) snap() else Look.settle(), label = "near")
    val arrival = LocalArrival.current
    val still = Look.still
    val density = LocalDensity.current
    var at by remember { mutableStateOf<Pair<Offset, Float>?>(null) }
    LaunchedEffect(at, on) { at?.let { placed(it.first, it.second, on) } }
    val tone = where.tone
    val style = MaterialTheme.typography.headlineLarge
    Box(
        modifier.onGloballyPositioned { at = it.positionInRoot() + Offset(0f, it.size.height / 2f) to it.size.width / density.density }
            .clickable(touch, null, role = Role.Button) { open(where) }.semantics(mergeDescendants = true) { contentDescription = listOfNotNull(where.name, stands).joinToString(", ") }
            .drawBehind {
                if (!alone) return@drawBehind
                val middle = Offset(if (left) cell.toPx() else size.width - cell.toPx(), size.height / 2)
                drawCircle(tone, 14.dp.toPx(), middle, style = Stroke(1.5.dp.toPx()))
                drawCircle(tone, 6.dp.toPx(), middle)
            }.padding(horizontal = cell + 42.dp),
        if (left) Alignment.CenterStart else Alignment.CenterEnd,
    ) {
        Text(
            where.name,
            Modifier.graphicsLayer {
                val late = if (still) arrival.floatValue else smooth(0.10f + order * 0.055f, 0.55f + order * 0.06f, arrival.floatValue)
                alpha = late
                val side = if (left) 1 else -1
                translationX = side * ((if (still) 0f else (late - 1) * 30.dp.toPx()) + near * 9.dp.toPx())
            }.travels(where.key),
            lerp(Look.line, lerp(tone, Color.White, 0.35f), near), maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(18.sp, style.fontSize, 1.sp),
            style = style.copy(shadow = Shadow(Look.ground, blurRadius = with(density) { 9.dp.toPx() })),
        )
    }
}
