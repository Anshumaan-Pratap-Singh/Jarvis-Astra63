package dev.jarvis.astra63.look

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

// A plate shows an amount by filling up: how far a download is, how large a model is, or a value that the owner sets by pulling its edge.

/**
 * A plate that is solid up to [share] of its width. The words on it change colour where the edge crosses them.
 *
 * @param share Read while drawing.
 * @param content Is drawn twice, in the colour that it is given.
 */
@Composable
internal fun Filling(share: () -> Float, modifier: Modifier = Modifier, ground: Color = Look.soft, full: Color = Look.line, content: @Composable (Color) -> Unit) {
    val words = if (full == Look.line) Look.ground else Look.on
    Box(modifier.clip(Look.corner).background(ground), propagateMinConstraints = true) {
        content(Look.line)
        Box(
            Modifier.matchParentSize().clearAndSetSemantics {}.drawWithContent {
                val edge = size.width * share().coerceIn(0f, 1f)
                if (edge > 0f) clipRect(right = edge) {
                    drawRect(full)
                    this@drawWithContent.drawContent()
                }
            },
            propagateMinConstraints = true,
        ) { content(words) }
    }
}

/** How far something is, with what it is and how much is done. */
@Composable
internal fun ProgressPlate(name: String, reading: String, done: Float, modifier: Modifier = Modifier) {
    val shown = animateFloatAsState(done.coerceIn(0f, 1f), tween(500, easing = Look.easeOut), label = "progress")
    Filling({ shown.value }, modifier.fillMaxWidth().progressSemantics(done.coerceIn(0f, 1f)), full = Look.main) { Reading(name, reading, it) }
}

@Composable
private fun Reading(name: String, reading: String, colour: Color) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Look.inset, vertical = 10.dp), Arrangement.SpaceBetween, Alignment.CenterVertically,
) {
    val style = MaterialTheme.typography.titleMedium
    Text(name, Modifier.weight(1f, fill = false), colour, style = style)
    Text(reading, Modifier.padding(start = 16.dp), colour, style = style.copy(fontFeatureSettings = Look.FIGURES), maxLines = 1)
}

/** Sets a value by pulling the edge of what fills the plate. */
@Composable
internal fun FillSlider(
    name: String, reading: String, value: Float, range: ClosedFloatingPointRange<Float>, step: Float, modifier: Modifier = Modifier, says: String = name, onChange: (Float) -> Unit,
) {
    val feel = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    var width by remember { mutableIntStateOf(1) }
    var finger by remember { mutableFloatStateOf(0f) }
    val length = range.endInclusive - range.start
    val share = animateFloatAsState(LEAST + (1 - LEAST) * ((value - range.start) / length).coerceIn(0f, 1f), Look.settle(), label = "value")

    fun put(to: Float) {
        val next = (range.start + ((to - range.start) / step).roundToInt() * step).coerceIn(range)
        if (next != latest) {
            feel.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            change(next)
        }
    }

    fun putAt(x: Float) = put(range.start + ((x / width - LEAST) / (1 - LEAST)).coerceIn(0f, 1f) * length)

    val drag = rememberDraggableState { moved ->
        finger += moved
        putAt(finger)
    }
    Filling(
        { share.value },
        modifier.fillMaxWidth().then(if (focused) Modifier.border(2.dp, Look.line, Look.corner) else Modifier).onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(range, step) { detectTapGestures { putAt(it.x) } }
            // The edge starts from where it is, wherever the finger is, so that a small change needs no aim.
            .draggable(drag, Orientation.Horizontal, interactionSource = source, onDragStarted = { finger = width * (LEAST + (1 - LEAST) * (latest - range.start) / length) })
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
            .focusable(interactionSource = source),
    ) { Reading(name, reading, it) }
}

/** The least value still shows as an edge to pull. */
private const val LEAST = 0.06f
