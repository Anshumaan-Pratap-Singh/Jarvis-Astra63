package dev.jarvis.astra63.look

import android.widget.Button
import androidx.compose.animation.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Something that he says about himself, with the part that the owner can change.
 *
 * @property after Empty when the sentence ends with [value]. A full stop follows then.
 */
internal data class Said(val before: String, val value: String, val after: String = "") {
    override fun toString() = before + value + after.ifEmpty { "." }
}

/**
 * A setting: a bead on a string that runs through all of them. Its name, and in his words how it is, with the part that
 * can change in colour. Touching it opens what changes it right below, and everything else steps back until that is closed.
 *
 * @param title A short name for it. Without one, only the sentence stands there.
 * @param back Something else is open.
 * @param alert It needs the owner, so its bead glows.
 */
@Composable
internal fun Sentence(
    said: Said, open: Boolean, back: Boolean, order: Int, modifier: Modifier = Modifier, title: String? = null, alert: Boolean = false, onClick: () -> Unit, content: @Composable () -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val present by animateFloatAsState(if (back && !focused) 0.34f else 1f, tween(260), label = "present")
    val full = animateFloatAsState(if (open || alert) 1f else if (pressed) 0.5f else 0f, if (Look.still) snap() else Look.roll(), label = "full")
    val glass = rememberGlass()
    val light = animateFloatAsState(if ((pressed || focused) && !open) 1f else 0f, tween(if (pressed) 60 else 360), label = "light")
    // A new value lights up, and cools down to the colour of every value.
    val rest = Look.palette.second
    val hot = Look.palette.hot
    val value = remember { Animatable(rest) }
    val before = remember { arrayOf(said.value) }
    LaunchedEffect(said.value, rest) {
        if (before[0] != said.value) value.snapTo(hot)
        before[0] = said.value
        value.animateTo(rest, tween(900))
    }
    Column(modifier.fillMaxWidth().graphicsLayer { alpha = present }.string(Look.palette.second.copy(alpha = 0.34f))) {
        Row(
            Modifier.fillMaxWidth().drawBehind { glass?.run { sheet(left = BEADS.toPx(), corner = Look.round.toPx(), alpha = light.value * 0.8f) } }
                .clickable(touch, null, onClickLabel = if (open) "Close" else "Change", role = Role.Button, onClick = onClick)
                .semantics { contentDescription = said.toString(); stateDescription = if (open) "Open" else "Closed" }.heightIn(min = 64.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.width(BEADS), Alignment.Center) { Bead({ full.value }, 22.dp, stuff = if (alert) Stuff.Live else Stuff.Solid) }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 9.dp).rises(order), Arrangement.spacedBy(1.dp)) {
                if (title != null) Text(title, color = Look.line, style = MaterialTheme.typography.titleLarge)
                Text(
                    buildAnnotatedString {
                        append(said.before)
                        withStyle(SpanStyle(value.value, fontWeight = FontWeight.Medium)) { append(said.value) }
                        append(said.after.ifEmpty { "." })
                    },
                    color = if (title == null) Look.line else Look.quiet, style = if (title == null) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyMedium,
                )
            }
        }
        Opening(open) { Column(Modifier.fillMaxWidth().padding(start = BEADS, top = 4.dp, bottom = 26.dp), Arrangement.spacedBy(Look.gap)) { content() } }
    }
}

/** The string that the beads hang on. It swings out between them, and ends where the next piece of it begins. */
private fun Modifier.string(colour: Color) = drawBehind {
    val middle = BEADS.toPx() / 2
    val swings = (size.height / 84.dp.toPx()).roundToInt().coerceAtLeast(1) * 2 * PI.toFloat() / size.height
    val path = Path().apply { moveTo(middle, 0f) }
    val steps = (size.height / 8.dp.toPx()).roundToInt().coerceAtLeast(4)
    for (i in 1..steps) {
        val y = size.height * i / steps
        path.lineTo(middle + 3.dp.toPx() * sin(y * swings), y)
    }
    drawPath(path, colour, style = Stroke(1.2.dp.toPx()))
}

/** How wide the column is that the beads hang in. */
private val BEADS = 40.dp
