package dev.jarvis.astra63.look

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// An amount is a drop of glass that is drawn out along a line: how far a download is, or a value that the owner sets by pulling its end.

/** So far the line of a gauge keeps from both sides, for the knob at its end. */
internal val GaugeEdge = 15.dp

/**
 * A fine line, with glass on it as far as [share].
 *
 * @param share Read while drawing.
 * @param held How firmly the knob at its end is held, from 0 to 1, or null when there is none. Read while drawing too.
 */
@Composable
internal fun Gauge(share: () -> Float, modifier: Modifier = Modifier, held: (() -> Float)? = null) {
    val glass = rememberGlass()
    val line = Look.line.copy(alpha = 0.2f)
    Spacer(
        modifier.fillMaxWidth().height(if (held == null) 22.dp else 38.dp).drawBehind {
            val y = size.height / 2
            val edge = if (held == null) 5.dp.toPx() else GaugeEdge.toPx()
            val end = edge + (size.width - 2 * edge) * share().coerceIn(0f, 1f)
            val thick = 4.5.dp.toPx()
            drawLine(line, Offset(edge, y), Offset(size.width - edge, y), 1.5.dp.toPx(), StrokeCap.Round)
            glass?.run {
                if (end > edge) drop(Offset((edge + end) / 2, y), (end - edge) / 2 + thick, thick)
                if (held != null) drop(Offset(end, y), 0f, (13 + 4 * held()).dp.toPx(), light = held())
            }
        },
    )
}

/** What an amount is of, and how much it is. */
@Composable
internal fun Reading(name: String, reading: String, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    val style = MaterialTheme.typography.titleMedium
    Text(name, Modifier.weight(1f, fill = false), Look.line, style = style)
    Text(reading, Modifier.padding(start = 16.dp), Look.palette.second, style = style, maxLines = 1)
}

/** How far something is, with what it is and how much is done. */
@Composable
internal fun ProgressPlate(name: String, reading: String, done: Float, modifier: Modifier = Modifier) {
    val shown = animateFloatAsState(done.coerceIn(0f, 1f), tween(500, easing = Look.easeOut), label = "progress")
    ReadingPlate(modifier.progressSemantics(done.coerceIn(0f, 1f))) {
        Reading(name, reading)
        Gauge({ shown.value })
    }
}

/** Sets a value by pulling the end of the glass on its line. */
@Composable
internal fun FillSlider(
    name: String, reading: String, value: Float, range: ClosedFloatingPointRange<Float>, step: Float, modifier: Modifier = Modifier, says: String = name, onChange: (Float) -> Unit,
) {
    val feel = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val dragged by source.collectIsDraggedAsState()
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    var width by remember { mutableIntStateOf(1) }
    var finger by remember { mutableFloatStateOf(0f) }
    val edge = with(LocalDensity.current) { GaugeEdge.toPx() }
    val length = range.endInclusive - range.start
    val span = (width - 2 * edge).coerceAtLeast(1f)
    val share = animateFloatAsState(((value - range.start) / length).coerceIn(0f, 1f), Look.settle(), label = "value")
    val held = animateFloatAsState(if (dragged || focused) 1f else 0f, Look.settle(), label = "held")

    fun put(to: Float) {
        val next = (range.start + ((to - range.start) / step).roundToInt() * step).coerceIn(range)
        if (next != latest) {
            feel.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            change(next)
        }
    }

    fun putAt(x: Float) = put(range.start + ((x - edge) / span).coerceIn(0f, 1f) * length)

    val drag = rememberDraggableState { moved ->
        finger += moved
        putAt(finger)
    }
    Column(
        modifier.fillMaxWidth().onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(range, step, width) { detectTapGestures { putAt(it.x) } }
            // The end starts from where it is, wherever the finger is, so that a small change needs no aim.
            .draggable(drag, Orientation.Horizontal, interactionSource = source, onDragStarted = { finger = edge + span * (latest - range.start) / length })
            .progressSemantics(value, range, (length / step).roundToInt() - 1)
            .semantics(mergeDescendants = true) {
                contentDescription = says
                stateDescription = reading
                setProgress { put(it); true }
            }
            .onKeyEvent {
                val by = when (it.key) {
                    Key.DirectionLeft -> -step
                    Key.DirectionRight -> step
                    else -> return@onKeyEvent false
                }
                if (it.type == KeyEventType.KeyDown) put(latest + by)
                true
            }
            .focusable(interactionSource = source).padding(vertical = 8.dp),
        Arrangement.spacedBy(4.dp),
    ) {
        Reading(name, reading, Modifier.asWords())
        Gauge({ share.value }, held = { held.value })
    }
}
