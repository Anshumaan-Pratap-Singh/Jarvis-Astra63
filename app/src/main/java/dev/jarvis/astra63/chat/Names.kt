package dev.jarvis.astra63.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Persona
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * The names of the characters in one endless line. Whoever is in the room stands at its beginning. The others follow, half
 * out of the picture, and come in when the line is pulled or one of them is touched.
 */
@Composable
internal fun Names(who: Persona, become: (Persona) -> Unit, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth().clipToBounds()) {
    val all = Persona.entries
    val count = all.size
    val style = MaterialTheme.typography.displayLarge.let { largest ->
        // The longest name has to fit, also on a small screen and with large letters.
        val measurer = rememberTextMeasurer()
        val room = constraints.maxWidth
        remember(largest, room) {
            val widest = all.maxOf { measurer.measure(it.name, largest).size.width }
            val most = room * 0.72f
            if (widest <= most) largest else largest.copy(fontSize = largest.fontSize * (most / widest), lineHeight = largest.lineHeight * (most / widest))
        }
    }

    // How far the line has been pulled, in names. It only ever goes on, so that the first one follows the last.
    val at = remember { Animatable(who.ordinal.toFloat()) }
    val feel = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val now by rememberUpdatedState(who)
    val choose by rememberUpdatedState(become)
    var first by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(who) {
        val from = at.value
        val nearest = generateSequence(floor(from).toInt() - count) { it + 1 }.filter { it.mod(count) == who.ordinal }.take(3).minBy { abs(it - from) }
        at.animateTo(nearest.toFloat(), Look.settle())
    }
    val pull = rememberDraggableState { by -> scope.launch { at.snapTo(at.value - by / first) } }
    val ink = Look.line
    Layout(
        {
            // Two rounds, because the ones behind the last name are the first ones again.
            for (i in 0 until count * 2) {
                val each = all[i % count]
                Text(
                    each.name,
                    if (i < count) Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.RadioButton) { if (each != now) choose(each) }
                        .semantics { role = Role.RadioButton; selected = each == who }.padding(start = Look.edge)
                    else Modifier.clickable(remember { MutableInteractionSource() }, null) { if (each != now) choose(each) }.clearAndSetSemantics {}.padding(start = Look.edge),
                    ink, style = style, maxLines = 1, softWrap = false,
                )
            }
        },
        Modifier.selectableGroup().draggable(pull, Orientation.Horizontal, onDragStopped = { speed ->
            val aim = at.value - (speed * 0.12f / first).coerceIn(-0.8f, 0.8f)
            val next = aim.roundToInt()
            val chosen = all[next.mod(count)]
            if (chosen != now) {
                feel.performHapticFeedback(HapticFeedbackType.SegmentTick)
                choose(chosen)
            }
            at.animateTo(next.toFloat(), Look.settle())
        }),
    ) { names, limits ->
        val placed = names.map { it.measure(limits.copy(minWidth = 0, minHeight = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity)) }
        val gap = 2.dp.roundToPx()
        layout(limits.maxWidth, placed.maxOf { it.height }) {
            val start = floor(at.value).toInt()
            val part = at.value - start
            first = (placed[start.mod(count)].width + gap).toFloat()
            var x = -part * first
            for (i in 0 until count * 2 - 1) {
                val index = (start + i).mod(count).let { if (i < count) it else it + count }
                val here = x
                // The nearer to the front, the more it is there.
                val away = (abs(i - part)).coerceIn(0f, 1f)
                if (here < limits.maxWidth) placed[index].placeWithLayer(here.roundToInt(), 0) { alpha = 1 - 0.46f * away }
                x += placed[index].width + gap
            }
        }
    }
}
