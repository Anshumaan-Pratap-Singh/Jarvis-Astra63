package dev.jarvis.astra63.look

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Rows that belong together, and one choice out of a few.

/** Where a row stands among those it belongs to. The first and the last one have the round corners of the whole group. */
internal class Spot(private val index: Int, private val of: Int) {
    val first get() = index == 0
    val last get() = index == of - 1

    companion object {
        val Alone = Spot(0, 1)
        val OUTER = 26.dp
        val INNER = 8.dp

        /** What shows between two rows of a group. */
        val GAP = 3.dp
    }
}

/** The surface of a row in a group. Under a finger, its corners become as round as those of the group. */
@Composable
internal fun Modifier.grouped(spot: Spot, source: InteractionSource? = null): Modifier {
    val soft = Look.soft
    val pressed = source?.collectIsPressedAsState()?.value == true
    val held = animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 110 else 260, easing = Look.easeOut), label = "corners")
    val path = remember { Path() }
    return drawBehind {
        val outer = Spot.OUTER.toPx()
        val inner = Spot.INNER.toPx() + (outer - Spot.INNER.toPx()) * held.value
        val top = CornerRadius(if (spot.first) outer else inner)
        val bottom = CornerRadius(if (spot.last) outer else inner)
        path.rewind()
        path.addRoundRect(RoundRect(Rect(Offset.Zero, size), top, top, bottom, bottom))
        drawPath(path, soft)
    }
}

/** Rows of one group, close together. */
@Composable
internal fun <T> Group(rows: List<T>, modifier: Modifier = Modifier, row: @Composable (T, Spot) -> Unit) =
    Column(modifier.fillMaxWidth(), Arrangement.spacedBy(Spot.GAP)) { rows.forEachIndexed { i, one -> row(one, Spot(i, rows.size)) } }

/**
 * Something to press in a group: its name, and how it stands.
 *
 * @param alert What it says needs the owner, so it is as strong as the name.
 * @param chosen Whether it is the one that counts, when only one of the group can.
 * @param beside What stands at the end of the row, instead of the tick of a chosen one.
 */
@Composable
internal fun GroupRow(
    title: String,
    detail: String?,
    spot: Spot,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    alert: Boolean = false,
    chosen: Boolean? = null,
    beside: @Composable (() -> Unit)? = null,
    below: @Composable (() -> Unit)? = null,
) {
    val source = remember { MutableInteractionSource() }
    val press = modifier.fillMaxWidth().gives(source, 0.985f).graphicsLayer { alpha = if (enabled) 1f else 0.45f }.grouped(spot, source)
    Column(
        (if (chosen == null) press.clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
        else press.selectable(chosen, source, null, enabled = enabled, role = Role.RadioButton, onClick = onClick))
            .heightIn(min = 68.dp).padding(horizontal = 20.dp, vertical = 13.dp),
        Arrangement.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(1.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (detail != null) {
                    if (alert) Text(detail, style = MaterialTheme.typography.titleSmall) else Quiet(detail, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (beside != null) beside() else if (chosen == true) Drawn(Glyph.Tick, weight = 2.4f)
        }
        below?.invoke()
    }
}

/**
 * One of a few, beside each other on one track. What marks the chosen one slides to the next, and can be sent back on
 * its way. When the words need more room than there is, they stand below each other.
 *
 * @param fill Whether they share the whole width.
 * @param bare Without the track, for a place that is busy enough.
 */
@Composable
internal fun <T> Segments(
    options: List<T>,
    chosen: T,
    name: (T) -> String,
    choose: (T) -> Unit,
    modifier: Modifier = Modifier,
    fill: Boolean = true,
    bare: Boolean = false,
    enabled: Boolean = true,
) {
    val line = Look.line
    val soft = Look.soft
    val inset = if (bare) 0.dp else 4.dp
    val knob = remember { Animatable(Rect.Zero, Rect.VectorConverter) }
    var places by remember { mutableStateOf(emptyList<Rect>()) }
    val target = places.getOrNull(options.indexOf(chosen))
    // What it was measured for. A new size of the screen is no reason to slide.
    val known = remember { arrayOf<Any?>(null) }
    LaunchedEffect(target) {
        if (target == null) return@LaunchedEffect
        val slides = known[0] == places && knob.value != Rect.Zero
        known[0] = places
        if (slides) knob.animateTo(target, Look.settle(Rect.VisibilityThreshold)) else knob.snapTo(target)
    }
    Layout(
        {
            for (option in options) {
                val on = option == chosen
                val source = remember { MutableInteractionSource() }
                val ink by animateColorAsState(if (on) Look.ground else line, tween(180, easing = Look.easeOut), label = "words")
                Box(
                    Modifier.gives(source, 0.96f).selectable(on, source, null, enabled = enabled, role = Role.RadioButton) { choose(option) }
                        .heightIn(min = 48.dp).padding(horizontal = if (bare) 16.dp else 12.dp, vertical = 8.dp),
                    Alignment.Center,
                ) { Text(name(option), color = ink, textAlign = TextAlign.Center, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        },
        modifier.graphicsLayer { alpha = if (enabled) 1f else 0.4f }.selectableGroup().drawBehind {
            val round = CornerRadius(SEGMENT.toPx() / 2)
            if (!bare) drawRoundRect(soft, cornerRadius = round)
            val at = knob.value
            if (at != Rect.Zero) drawRoundRect(line, at.topLeft, at.size, CornerRadius(minOf(at.height, SEGMENT.toPx()) / 2))
        },
    ) { parts, limits ->
        val pad = inset.roundToPx()
        val room = limits.maxWidth - 2 * pad
        val wants = parts.map { it.maxIntrinsicWidth(limits.maxHeight) }
        val beside = wants.sum() <= room
        // Everyone gets what its words need, and an equal part of what is left.
        val more = if (fill && beside) (room - wants.sum()) / parts.size else 0
        val placed = parts.mapIndexed { i, part ->
            val wide = if (beside) wants[i] + more else room
            part.measure(limits.copy(minWidth = wide, maxWidth = wide, minHeight = 0))
        }
        val tall = placed.maxOf { it.height }
        val next = ArrayList<Rect>()
        var x = pad
        var y = pad
        for (each in placed) {
            next += Rect(Offset(x.toFloat(), y.toFloat()), Size(each.width.toFloat(), (if (beside) tall else each.height).toFloat()))
            if (beside) x += each.width else y += each.height
        }
        val width = if (beside && !fill) x + pad else limits.maxWidth
        val height = if (beside) tall + 2 * pad else y + pad
        layout(width, height) {
            if (places != next) places = next
            placed.forEachIndexed { i, each -> each.place(next[i].left.toInt(), next[i].top.toInt()) }
        }
    }
}

private val SEGMENT: Dp = 48.dp + 8.dp
