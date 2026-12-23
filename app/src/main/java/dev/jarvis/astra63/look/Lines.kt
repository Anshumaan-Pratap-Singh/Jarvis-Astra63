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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.progressSemantics
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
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

// Plain lines: between things, showing how far a download is, and setting a value.

/** A straight line with round ends, from [from] to [to]. */
internal fun DrawScope.rule(colour: Color, y: Float, weight: Float, from: Float = 0f, to: Float = size.width, alpha: Float = 1f) {
    if (to - from > weight) drawLine(colour, Offset(from + weight / 2, y), Offset(to - weight / 2, y), weight, StrokeCap.Round, alpha = alpha)
}

/** Keeps two things apart. */
@Composable
internal fun Divide(modifier: Modifier = Modifier) {
    val colour = Look.quiet
    Spacer(modifier.fillMaxWidth().height(12.dp).drawBehind { rule(colour, 2.dp.toPx(), 1.dp.toPx(), alpha = 0.4f) })
}

/** How far something is. */
@Composable
internal fun ProgressLine(done: Float, modifier: Modifier = Modifier) {
    val line = Look.line
    val main = Look.main
    val shown = animateFloatAsState(done.coerceIn(0f, 1f), tween(400, easing = Look.easeOut), label = "progress")
    Spacer(
        modifier.fillMaxWidth().height(8.dp).progressSemantics(done.coerceIn(0f, 1f)).drawBehind {
            val y = size.height / 2
            val weight = size.height
            rule(line, y, weight, alpha = 0.16f)
            rule(main, y, weight, to = (size.width * shown.value).coerceAtLeast(weight * 1.01f))
        }
    )
}

/** Sets a value by moving a bead along a line. */
@Composable
internal fun BeadSlider(
    value: Float,
    onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    label: String,
    reading: String,
    modifier: Modifier = Modifier,
) {
    val line = Look.line
    val main = Look.main
    val ground = Look.ground
    val feel = LocalHapticFeedback.current
    val source = remember { MutableInteractionSource() }
    val dragged by source.collectIsDraggedAsState()
    val focused by source.collectIsFocusedAsState()
    val grip = animateFloatAsState(if (dragged || focused) 1f else 0f, tween(160, easing = Look.easeOut), label = "bead")
    val latest by rememberUpdatedState(value)
    val change by rememberUpdatedState(onChange)
    var width by remember { mutableIntStateOf(1) }
    var finger by remember { mutableFloatStateOf(0f) }
    val length = range.endInclusive - range.start
    val inset = with(LocalDensity.current) { INSET.dp.toPx() }

    fun put(to: Float) {
        val next = (range.start + ((to - range.start) / step).roundToInt() * step).coerceIn(range)
        if (next != latest) {
            feel.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            change(next)
        }
    }

    fun putAt(x: Float) = put(range.start + ((x - inset) / (width - 2 * inset)).coerceIn(0f, 1f) * length)

    val drag = rememberDraggableState { moved ->
        finger += moved
        putAt(finger)
    }
    Spacer(
        modifier.fillMaxWidth().height(52.dp).onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(range, step) { detectTapGestures { putAt(it.x) } }
            .draggable(drag, Orientation.Horizontal, interactionSource = source, onDragStarted = { finger = it.x })
            .progressSemantics(value, range, (length / step).roundToInt() - 1)
            .semantics {
                contentDescription = label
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
            .focusable(interactionSource = source)
            .drawBehind {
                val y = size.height / 2
                val f = ((value - range.start) / length).coerceIn(0f, 1f)
                val x = inset + (size.width - 2 * inset) * f
                val weight = (6 + 4 * grip.value).dp.toPx()
                rule(line, y, weight, alpha = 0.18f)
                rule(main, y, weight, to = x)
                // A ring of the ground keeps the bead apart from its line.
                drawCircle(ground, (15 + 3 * grip.value).dp.toPx(), Offset(x, y))
                drawCircle(line, (11 + 3 * grip.value).dp.toPx(), Offset(x, y))
            }
    )
}

private const val INSET = 18
