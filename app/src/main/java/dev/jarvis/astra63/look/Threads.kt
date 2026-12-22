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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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

// The line at work elsewhere: between things, showing how far a download is, and setting a value.

/** A thread hung from [from] to [to], sagging by [sag] in the middle. */
internal fun DrawScope.slack(colour: Color, y: Float, sag: Float, weight: Float, from: Float = 0f, to: Float = size.width) {
    if (to - from < 1f) return
    val path = Path().apply {
        moveTo(from, y)
        quadraticTo((from + to) / 2, y + 2 * sag, to, y)
    }
    drawPath(path, colour, style = Stroke(weight, cap = StrokeCap.Round))
}

/** Keeps two things apart. */
@Composable
internal fun Divide(modifier: Modifier = Modifier) {
    val colour = Look.quiet.copy(alpha = 0.55f)
    Spacer(modifier.fillMaxWidth().height(12.dp).drawBehind { slack(colour, 2.dp.toPx(), 4.dp.toPx(), 1.5.dp.toPx()) })
}

/** How far something is: what is done is pulled tight, and the rest still hangs slack. */
@Composable
internal fun ThreadProgress(done: Float, modifier: Modifier = Modifier) {
    val line = Look.line
    val shown = animateFloatAsState(done.coerceIn(0f, 1f), tween(400, easing = Look.easeOut), label = "progress")
    Spacer(
        modifier.fillMaxWidth().height(36.dp).progressSemantics(done.coerceIn(0f, 1f)).drawBehind {
            val y = 6.dp.toPx()
            val edge = 5.dp.toPx()
            val x = edge + (size.width - 2 * edge) * shown.value
            slack(line, y, 22.dp.toPx() * (1 - shown.value), 2.dp.toPx(), x, size.width - edge)
            drawLine(line, Offset(edge, y), Offset(x, y), 9.dp.toPx(), StrokeCap.Round)
        }
    )
}

/** Sets a value by moving a bead along the line. */
@Composable
internal fun ThreadSlider(
    value: Float,
    onChange: (Float) -> Unit,
    range: ClosedFloatingPointRange<Float>,
    step: Float,
    label: String,
    reading: String,
    modifier: Modifier = Modifier,
) {
    val line = Look.line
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
                slack(line, y, 7.dp.toPx() * (1 - f), 2.dp.toPx(), x, size.width - 2.dp.toPx())
                drawLine(line, Offset(4.dp.toPx(), y), Offset(x, y), 8.dp.toPx(), StrokeCap.Round)
                drawCircle(ground, (18 + 4 * grip.value).dp.toPx(), Offset(x, y))
                drawCircle(line, (13 + 4 * grip.value).dp.toPx(), Offset(x, y))
            }
    )
}

private const val INSET = 18
