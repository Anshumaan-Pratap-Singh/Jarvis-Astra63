package dev.jarvis.astra63.chat

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Persona
import kotlin.math.abs

/**
 * The names of the characters, beside each other above whoever is in the room. Another one comes when their name is
 * touched, or when the row is pushed to the side.
 */
@Composable
internal fun Names(who: Persona, become: (Persona) -> Unit, modifier: Modifier = Modifier) = BoxWithConstraints(modifier.fillMaxWidth(), Alignment.Center) {
    val all = Persona.entries
    val style = MaterialTheme.typography.titleMedium.let { largest ->
        // All of them have to fit, also on a small screen and with large letters.
        val measurer = rememberTextMeasurer()
        val room = constraints.maxWidth - with(LocalDensity.current) { (GAP * all.size + Look.rim * 2).toPx() }
        remember(largest, room) {
            val wide = all.sumOf { measurer.measure(it.name, largest.copy(fontWeight = FontWeight.SemiBold)).size.width }
            if (wide <= room) largest else largest.copy(fontSize = largest.fontSize * (room / wide), lineHeight = largest.lineHeight * (room / wide))
        }
    }
    val feel = LocalHapticFeedback.current
    val now by rememberUpdatedState(who)
    val choose by rememberUpdatedState(become)
    val enough = with(LocalDensity.current) { 44.dp.toPx() }
    var pushed by remember { mutableFloatStateOf(0f) }
    val push = rememberDraggableState { pushed += it }
    val nerve = Look.main
    Row(
        Modifier.selectableGroup().draggable(push, Orientation.Horizontal, onDragStarted = { pushed = 0f }, onDragStopped = { speed ->
            val way = pushed + speed * 0.12f
            if (abs(way) < enough) return@draggable
            feel.performHapticFeedback(HapticFeedbackType.SegmentTick)
            choose(all[(now.ordinal + if (way < 0) 1 else -1).mod(all.size)])
        }).padding(horizontal = Look.rim),
    ) {
        for (each in all) {
            val here = animateFloatAsState(if (each == who) 1f else 0f, tween(if (Look.still) 1 else 420, easing = Look.easeOut), label = "here")
            val touch = remember { MutableInteractionSource() }
            val pressed by touch.collectIsPressedAsState()
            Box(
                // Android doesn't tell a screen reader about letters that can't be seen, so the name belongs to the button itself.
                Modifier.selectable(each == who, touch, null, role = Role.RadioButton) { if (each != who) become(each) }
                    .semantics { text = AnnotatedString(each.name) }.heightIn(min = 48.dp).padding(horizontal = GAP / 2).drawBehind {
                        // A short nerve runs out under the one who is here.
                        val share = here.value
                        if (share < 0.01f) return@drawBehind
                        val y = size.height - 7.dp.toPx()
                        drawLine(nerve, Offset(0f, y), Offset(size.width * share, y), 1.5.dp.toPx(), alpha = share)
                        drawCircle(nerve, 3.5.dp.toPx(), Offset(0f, y), share)
                        drawCircle(Color.White, 1.4.dp.toPx(), Offset(0f, y), share)
                    },
                Alignment.Center,
            ) {
                // Both weights lie on each other, so that the names beside it stay where they are.
                Text(each.name, Modifier.clearAndSetSemantics {}.graphicsLayer { alpha = here.value }, Look.line, style = style.copy(fontWeight = FontWeight.SemiBold), maxLines = 1, softWrap = false)
                Text(
                    each.name, Modifier.clearAndSetSemantics {}.graphicsLayer { alpha = (1 - here.value) * if (pressed) 1f else 0.8f }, Look.line,
                    style = style.copy(fontWeight = FontWeight.Normal), maxLines = 1, softWrap = false,
                )
            }
        }
    }
}

private val GAP = 24.dp
