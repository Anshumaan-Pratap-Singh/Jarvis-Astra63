package dev.jarvis.astra63.visual

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.visual.Slider
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest

/**
 * One value that the owner can change: a line that carries a round handle. The line is heavy up to the handle.
 *
 * The handle stays under the finger, although the value moves in steps. It settles on its step when the finger lifts.
 *
 * @param value Read while drawing, so that moving the handle composes only the number again.
 */
@Composable
internal fun LineSlider(slider: Slider, value: () -> Double, change: (Double) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val choose by rememberUpdatedState(change)
    val read by rememberUpdatedState(value)
    val line = MaterialTheme.colorScheme.primary
    val ground = MaterialTheme.colorScheme.background
    val label = slider.label.ifBlank { slider.name }

    var held by remember { mutableStateOf(false) }
    var at by remember { mutableFloatStateOf(slider.share(value())) }
    val grip = animateFloatAsState(if (held) 1f else 0f, spring(0.7f, 700f), label = "grip")
    LaunchedEffect(slider) {
        snapshotFlow { if (held) null else slider.share(read()) }.collectLatest { to ->
            if (to != null && to != at) animate(at, to, animationSpec = spring(0.85f, 700f)) { place, _ -> at = place }
        }
    }

    Column(
        modifier.clearAndSetSemantics {
            contentDescription = label
            stateDescription = slider.say(read()).replace("\u2009", "")
            progressBarRangeInfo = ProgressBarRangeInfo(read().toFloat(), slider.from.toFloat()..slider.to.toFloat(), slider.stops())
            setProgress { to ->
                choose(to.toDouble())
                true
            }
        },
    ) {
        FlowRow(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.Bottom) {
            val style = MaterialTheme.typography.bodyLarge
            Text(label, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Value(slider, value, style.copy(fontWeight = FontWeight.Bold, fontFeatureSettings = "tnum"))
        }
        Canvas(
            Modifier.fillMaxWidth().height(52.dp).pointerInput(slider) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val inset = INSET.toPx()
                    val span = (size.width - 2 * inset).coerceAtLeast(1f)
                    // A handle that is caught off centre doesn't jump to the finger.
                    val off = (inset + at * span - down.position.x).takeIf { abs(it) < 28.dp.toPx() } ?: 0f
                    val finger = watch(down)
                    if (finger == Finger.Scroll) return@awaitEachGesture
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    if (finger == Finger.Tap) {
                        choose(slider.at((down.position.x - inset) / span))
                        return@awaitEachGesture
                    }
                    held = true
                    val ticks = Ticks(mapOf(slider.name to read()), down.position.x / density, 0f)
                    try {
                        follow(down) { change ->
                            at = ((change.position.x + off - inset) / span).coerceIn(0f, 1f)
                            choose(slider.at(at))
                            if (ticks.due(mapOf(slider.name to read()), change.position.x / density, 0f)) {
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
                            }
                        }
                    } finally {
                        held = false
                    }
                }
            },
        ) {
            val inset = INSET.toPx()
            val middle = size.height / 2
            val place = Offset(inset + at * (size.width - 2 * inset), middle)
            val radius = 12.dp.toPx() * (1 + 0.25f * grip.value)
            val thin = 3.dp.toPx()
            val thick = 6.dp.toPx()
            drawLine(line.copy(alpha = 0.28f), place, Offset(size.width - thin / 2, middle), thin, StrokeCap.Round)
            drawLine(line, Offset(thick / 2, middle), place, thick, StrokeCap.Round)
            drawCircle(ground, radius + 4.dp.toPx(), place)
            drawCircle(line, radius, place)
        }
    }
}

/** The live value, in a space as wide as its widest number, so that nothing beside it moves. */
@Composable
private fun Value(slider: Slider, value: () -> Double, style: TextStyle) {
    val measurer = rememberTextMeasurer(0)
    val density = LocalDensity.current
    val widest = remember(slider, style, density) {
        val samples = listOf(slider.from, slider.to, slider.start, slider.at(0.33f), slider.at(0.67f)).map(slider::say)
        with(density) { samples.maxOf { measurer.measure(it, style).size.width }.toDp() }
    }
    Text(
        slider.say(value()), Modifier.widthIn(min = widest), MaterialTheme.colorScheme.onBackground,
        style = style, textAlign = TextAlign.End,
    )
}

/** Room at each end of the line for half of a held handle. */
private val INSET = 18.dp
