package dev.jarvis.astra63.look

import android.widget.Button
import androidx.compose.animation.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/**
 * Something that he says about himself, with the part that the owner can change.
 *
 * @property after Empty when the sentence ends with [value]. The end of the label is its full stop then.
 */
internal data class Said(val before: String, val value: String, val after: String = "") {
    override fun toString() = before + value + after.ifEmpty { "." }
}

/** Kept together with the words beside them, and wide enough for the ends of the label. */
private const val END = "\u2009\u2009"
private fun String.together() = END + (if (length <= WHOLE) replace(' ', '\u00A0') else this) + END

/** A longer value may take more than one line. */
private const val WHOLE = 22

/**
 * A setting. He says how it is, and the part that can change stands on a solid label. Touching it opens what changes it
 * right below, and everything else steps back until that is closed.
 *
 * @param back Something else is open.
 */
@Composable
internal fun Sentence(said: Said, open: Boolean, back: Boolean, order: Int, modifier: Modifier = Modifier, alert: Boolean = false, onClick: () -> Unit, content: @Composable () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val present by animateFloatAsState(if (back && !focused) 0.34f else 1f, tween(260), label = "present")
    Column(modifier.fillMaxWidth()) {
        val line = Look.line
        val main = Look.main
        // A new value lights up in the colour of what is alive, and cools down to that of a plate.
        val rest = if (alert || open) main else line
        val label = remember { Animatable(rest) }
        val before = remember { arrayOf(said.value) }
        LaunchedEffect(said.value, rest) {
            if (before[0] != said.value && !alert) label.snapTo(main)
            before[0] = said.value
            label.animateTo(rest, tween(if (open) 160 else 700))
        }
        var lines by remember { mutableStateOf<TextLayoutResult?>(null) }
        val words = remember(said, rest, line) { written(said) }
        val ground = Look.ground
        val on = Look.on
        // The words turn over at the moment when the ground under them does.
        val lit by remember(main, line) { derivedStateOf { near(label.value, main) < near(label.value, line) } }
        Text(
            remember(words, lit, ground, on) { words.coloured(said, if (lit) on else ground) },
            Modifier.fillMaxWidth().graphicsLayer { alpha = present }.clickable(touch, null, onClickLabel = if (open) "Close" else "Change", role = Role.Button, onClick = onClick)
                .semantics { contentDescription = said.toString(); stateDescription = if (open) "Open" else "Closed" }
                .asWords().heightIn(min = 52.dp).padding(vertical = 5.dp).wrapContentHeight(Alignment.CenterVertically)
                .rises(order) { lines }
                .drawBehind { lines?.let { label(it, said, if (pressed || focused) ground.copy(alpha = 0.2f).compositeOver(label.value) else label.value) } },
            line, onTextLayout = { lines = it }, style = MaterialTheme.typography.titleLarge,
        )
        Opening(open) { Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 26.dp), Arrangement.spacedBy(Look.gap)) { content() } }
    }
}

/** How different two colours are. */
private fun near(a: Color, b: Color) = abs(a.red - b.red) + abs(a.green - b.green) + abs(a.blue - b.blue)

private fun written(said: Said) = said.before + said.value.together() + said.after

private fun String.coloured(said: Said, colour: Color): AnnotatedString = buildAnnotatedString {
    append(said.before)
    withStyle(SpanStyle(colour, fontWeight = FontWeight.SemiBold)) { append(said.value.together()) }
    append(said.after)
}

/** The solid ground under the value, one piece for each line that it takes. */
private fun DrawScope.label(lines: TextLayoutResult, said: Said, colour: Color) {
    val from = said.before.length
    val to = from + said.value.together().length
    val length = lines.layoutInput.text.length
    if (to > length || from >= to) return
    val lift = 1.dp.toPx()
    // Spaces at the end of a text take no room, so the end of the label is measured at its start.
    val end = lines.getBoundingBox(from + END.length - 1).right - lines.getBoundingBox(from).left
    val lastRow = lines.getLineForOffset(to - END.length - 1)
    for (row in lines.getLineForOffset(from)..lastRow) {
        val first = maxOf(from, lines.getLineStart(row))
        val last = minOf(to, lines.getLineEnd(row, visibleEnd = true))
        if (first >= last) continue
        val left = lines.getBoundingBox(first).left
        val right = if (row == lastRow) lines.getBoundingBox(to - END.length - 1).right + end else lines.getBoundingBox(last - 1).right
        val top = lines.getLineTop(row) + lift * 2
        drawRoundRect(colour, Offset(left, top), Size(right - left, lines.getLineBottom(row) - lift - top), CornerRadius(5.dp.toPx()))
    }
}
