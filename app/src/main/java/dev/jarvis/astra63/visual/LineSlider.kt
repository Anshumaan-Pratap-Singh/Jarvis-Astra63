package dev.jarvis.astra63.visual

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.graphics.Color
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
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.visual.Slider
import dev.jarvis.astra63.look.Filling
import dev.jarvis.astra63.look.Look
import kotlin.math.abs
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map

/**
 * One value that the owner can change: a plate that fills up to it.
 *
 * Its edge stays under the finger, although the value moves in steps. It settles on its step when the finger lifts.
 *
 * @param value Read while drawing, so that moving the edge composes only the number again.
 */
@Composable
internal fun LineSlider(slider: Slider, value: () -> Double, change: (Double) -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val choose by rememberUpdatedState(change)
    val read by rememberUpdatedState(value)
    val label = slider.label.ifBlank { slider.name }

    var held by remember { mutableStateOf(false) }
    var at by remember { mutableFloatStateOf(slider.share(value())) }
    LaunchedEffect(slider) {
        snapshotFlow { if (held) null else slider.share(read()) }.collectLatest { to ->
            if (to != null && to != at) animate(at, to, animationSpec = spring(0.85f, 700f)) { place, _ -> at = place }
        }
    }

    Filling(
        { LEAST + (1 - LEAST) * at },
        modifier.clearAndSetSemantics {
            contentDescription = label
            stateDescription = slider.say(read()).replace("\u2009", "")
            progressBarRangeInfo = ProgressBarRangeInfo(read().toFloat(), slider.from.toFloat()..slider.to.toFloat(), slider.stops())
            setProgress { to ->
                choose(to.toDouble())
                true
            }
        }.pointerInput(slider) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val start = LEAST * size.width
                val span = (size.width - start).coerceAtLeast(1f)
                // An edge that is caught off centre doesn't jump to the finger.
                val off = (start + at * span - down.position.x).takeIf { abs(it) < 28.dp.toPx() } ?: 0f
                val finger = watch(down)
                if (finger == Finger.Scroll) return@awaitEachGesture
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                if (finger == Finger.Tap) {
                    choose(slider.at((down.position.x - start) / span))
                    return@awaitEachGesture
                }
                held = true
                val ticks = Ticks(mapOf(slider.name to read()), down.position.x / density, 0f)
                try {
                    follow(down) { change ->
                        at = ((change.position.x + off - start) / span).coerceIn(0f, 1f)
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
    ) { colour ->
        val style = MaterialTheme.typography.titleMedium
        FlowRow(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = Look.inset, vertical = 10.dp), Arrangement.SpaceBetween, Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
            Text(label, color = colour, style = style)
            Value(slider, value, colour, style.copy(fontFeatureSettings = Look.FIGURES))
        }
    }
}

/** The live value, in a space as wide as its widest number, so that nothing beside it moves. */
@Composable
private fun Value(slider: Slider, value: () -> Double, colour: Color, style: TextStyle) {
    val measurer = rememberTextMeasurer(0)
    val density = LocalDensity.current
    val widest = remember(slider, style, density) {
        val samples = listOf(slider.from, slider.to, slider.start, slider.at(0.33f), slider.at(0.67f)).map(slider::say)
        with(density) { samples.maxOf { measurer.measure(it, style).size.width }.toDp() }
    }
    Text(
        slider.say(value()), Modifier.widthIn(min = widest), colour,
        style = style, textAlign = TextAlign.End,
    )
}

/** The least value still shows as an edge to pull. */
private const val LEAST = 0.05f
