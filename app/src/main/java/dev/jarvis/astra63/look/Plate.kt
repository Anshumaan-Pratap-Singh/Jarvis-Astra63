package dev.jarvis.astra63.look

import android.widget.Button
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

// Everything that can be pressed is a cell. What matters most is full of the colour of the place, what is chosen has a skin of it, and
// everything else is a dark card. What a character says never lies on any, because he is in the room and the cards belong to the owner.

/** What a plate is made of. Only one at a time should be [Live]: what the owner hears or is heard through right now. */
internal enum class Stuff { Soft, Solid, Live }

private val Stuff.words: Color
    @Composable get() = if (this == Stuff.Soft) Look.line else rememberGlass()?.words(this == Stuff.Live) ?: Look.on

/** The least height of something to press, and of the few that are pressed most. */
internal val Low = 52.dp
internal val High = 60.dp

/**
 * Something to press.
 *
 * @param says What a screen reader calls it, when that isn't [name].
 * @param more Goes behind the name, to the end of the plate.
 * @param apart The name takes all the room, and [more] stands at the very end.
 */
@Composable
internal fun Plate(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stuff: Stuff = Stuff.Soft,
    enabled: Boolean = true,
    says: String? = null,
    tall: Dp = Low,
    touch: MutableInteractionSource = remember { MutableInteractionSource() },
    apart: Boolean = false,
    more: (@Composable RowScope.() -> Unit)? = null,
) {
    val words = stuff.words
    Row(
        modifier.plate(stuff, touch, enabled).clickable(touch, null, enabled, role = Role.Button, onClick = onClick)
            .then(if (says == null) Modifier else Modifier.semantics { contentDescription = says })
            .heightIn(min = tall).padding(horizontal = Look.inset, vertical = 8.dp),
        Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        Sliding(name, if (apart) Modifier.weight(1f) else Modifier, MaterialTheme.typography.titleMedium, if (enabled) words else words.copy(alpha = 0.42f), lines = 3, middle = !apart)
        more?.invoke(this)
    }
}

/** The glass of a plate. It gives way and lights up under a finger, and shows when the keys of a keyboard are on it. */
@Composable
internal fun Modifier.plate(stuff: Stuff, touch: InteractionSource? = null, enabled: Boolean = true): Modifier {
    val glass = rememberGlass()
    val pressed = touch?.collectIsPressedAsState()?.value == true
    val focused = touch?.collectIsFocusedAsState()?.value == true
    val still = Look.still
    val light = animateFloatAsState(if (pressed) 1f else if (focused) 0.5f else 0f, tween(if (pressed) 60 else 360), label = "light")
    val gives = animateFloatAsState(if (pressed && !still) 1f else 0f, Look.settle(), label = "gives")
    val there = animateFloatAsState(if (enabled) 1f else 0.5f, tween(220), label = "there")
    return graphicsLayer {
        // Large glass gives way by as much as small glass, and not by as much of its size.
        val part = 1 - gives.value * (5.dp.toPx() / size.width.coerceAtLeast(1f)).coerceAtMost(0.05f)
        scaleX = part
        scaleY = part
    }.drawBehind { if (glass != null) glassOf(glass, stuff, there.value, light.value) }.then(if (focused) Modifier.border(2.dp, Look.line, Look.corner) else Modifier)
}

/** What [Modifier.plate] draws, filling the whole of what it is on. */
private fun DrawScope.glassOf(glass: Glass, stuff: Stuff, alpha: Float, light: Float) = with(glass) {
    if (stuff == Stuff.Soft) sheet(corner = minOf(size.minDimension / 2, Look.round.toPx()), alpha = alpha, light = light)
    else solid(minOf(size.minDimension / 2, High.toPx() / 2), alpha, stuff == Stuff.Live, light)
}

/** A word to press that lies on nothing, for the ways out of a place. */
@Composable
internal fun Word(name: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, says: String? = null, tall: Dp = High, touch: MutableInteractionSource = remember { MutableInteractionSource() }) {
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val lit by animateColorAsState(Look.line.copy(alpha = if (!enabled) 0.3f else if (pressed || focused) 1f else 0.78f), tween(if (pressed) 60 else 300), label = "word")
    Box(
        modifier.clickable(touch, null, enabled, role = Role.Button, onClick = onClick).then(if (says == null) Modifier else Modifier.semantics { contentDescription = says })
            .heightIn(min = tall).widthIn(min = 64.dp).padding(horizontal = 6.dp),
        Alignment.Center,
    ) { Text(name, color = lit, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Normal), maxLines = 1) }
}

/**
 * Plates beside each other. The one under a finger takes a little room from the others.
 *
 * With very large letters they lie below each other instead.
 */
@Composable
internal fun Plates(modifier: Modifier = Modifier, content: @Composable PlatesScope.() -> Unit) {
    if (LocalDensity.current.fontScale > 1.45f) Column(modifier.fillMaxWidth(), Arrangement.spacedBy(Look.gap)) { PlatesScope(null).content() }
    else Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(Look.gap), Alignment.CenterVertically) { PlatesScope(this).content() }
}

internal class PlatesScope(private val row: RowScope?) {
    /** @param share How wide it is, compared with the others. */
    @Composable
    fun Plate(
        name: String, onClick: () -> Unit, share: Float = 1f, stuff: Stuff = Stuff.Soft, enabled: Boolean = true, says: String? = null, tall: Dp = Low,
        touch: MutableInteractionSource = remember { MutableInteractionSource() }, more: (@Composable RowScope.() -> Unit)? = null,
    ) {
        Plate(name, onClick, wide(touch, share), stuff, enabled, says, tall, touch, more = more)
    }

    @Composable
    fun Word(name: String, onClick: () -> Unit, share: Float = 1f, enabled: Boolean = true, says: String? = null) {
        val touch = remember { MutableInteractionSource() }
        Word(name, onClick, wide(touch, share), enabled, says, touch = touch)
    }

    /** Keeps so much room free. */
    @Composable
    fun Nothing(share: Float) {
        if (row != null) with(row) { Spacer(Modifier.weight(share)) }
    }

    @Composable
    fun wide(touch: MutableInteractionSource, share: Float = 1f): Modifier {
        val row = row ?: return Modifier.fillMaxWidth()
        val pressed by touch.collectIsPressedAsState()
        val grip by animateFloatAsState(if (pressed && !Look.still) 1f else 0f, Look.settle(), label = "grip")
        return with(row) { Modifier.weight(share + 0.12f * grip).fillMaxHeight() }
    }
}

/** One of a few, each with a skin of its own. The colour lies on the chosen one, and rolls to the next. */
@Composable
internal fun <T> Choice(all: List<T>, chosen: T, name: (T) -> String, choose: (T) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val glass = rememberGlass()
    val here = all.indexOf(chosen)
    val beside = LocalDensity.current.fontScale <= 1.45f
    val at = animateFloatAsState(here.coerceAtLeast(0).toFloat(), if (Look.still) snap() else Look.roll(), label = "drop")
    val there = animateFloatAsState(if (here < 0) 0f else if (enabled) 1f else 0.5f, tween(200), label = "there")
    val each: @Composable (T, Modifier) -> Unit = { one, place ->
        val touch = remember { MutableInteractionSource() }
        val on = one == chosen
        Box(
            place.then(if (beside) Modifier else Modifier.plate(if (on) Stuff.Solid else Stuff.Soft, touch)).selectable(on, touch, null, enabled, Role.RadioButton) { choose(one) }
                .heightIn(min = Low).padding(horizontal = 10.dp, vertical = 8.dp),
            Alignment.Center,
        ) {
            val words by animateColorAsState(Look.line.copy(alpha = if (!enabled) 0.42f else if (on || !beside) 1f else 0.86f), tween(200), label = "words")
            val style = if (all.size > 2) MaterialTheme.typography.titleSmall else MaterialTheme.typography.titleMedium
            Text(name(one), color = if (on && !beside) Stuff.Solid.words else words, textAlign = TextAlign.Center, style = if (on) style.copy(fontWeight = FontWeight.SemiBold) else style)
        }
    }
    if (!beside) Column(modifier.fillMaxWidth().selectableGroup(), Arrangement.spacedBy(Look.gap)) { for (one in all) each(one, Modifier.fillMaxWidth()) }
    else Row(
        modifier.fillMaxWidth().height(IntrinsicSize.Min).drawBehind {
            glass?.run {
                val wide = size.width / all.size
                val apart = if (all.size > 1) 3.5.dp.toPx() else 0f
                val alpha = if (enabled) 1f else 0.5f
                for (i in all.indices) sheet(wide * i + if (i > 0) apart else 0f, 0f, wide * (i + 1) - if (i < all.lastIndex) apart else 0f, size.height, size.height / 2, alpha)
                // On its way it is longer, as a drop that rolls is.
                val stretch = wide * 0.25f * abs(at.value - at.value.roundToInt())
                chosen((wide * at.value + (if (at.value > 0.5f) apart else 0f) - stretch).coerceAtLeast(0f), 0f, (wide * (at.value + 1) - (if (at.value < all.lastIndex - 0.5f) apart else 0f) + stretch).coerceAtMost(size.width), size.height, there.value)
            }
        }.selectableGroup(),
        verticalAlignment = Alignment.CenterVertically,
    ) { for (one in all) each(one, Modifier.weight(1f).fillMaxHeight()) }
}

@Composable
internal fun YesOrNo(on: Boolean, change: (Boolean) -> Unit, yes: String = "Yes", no: String = "No", enabled: Boolean = true) =
    Choice(listOf(true, false), on, { if (it) yes else no }, change, enabled = enabled)

/** One of a longer list, with a second line about it. The cell before it lights up when it is chosen. */
@Composable
internal fun ChoicePlate(name: String, chosen: Boolean, onClick: () -> Unit, about: String? = null, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val glass = rememberGlass()
    val full = animateFloatAsState(if (chosen) 1f else 0f, if (Look.still) snap() else Look.roll(), label = "full")
    val light = animateFloatAsState(if (pressed || focused) 1f else 0f, tween(if (pressed) 60 else 360), label = "light")
    Row(
        modifier.fillMaxWidth().drawBehind { glass?.run { sheet(corner = Look.round.toPx(), alpha = light.value * 0.8f) } }
            .selectable(chosen, touch, null, enabled, Role.RadioButton, onClick).heightIn(min = 58.dp).padding(horizontal = 12.dp, vertical = 9.dp),
        Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
    ) {
        Bead({ full.value }, 26.dp)
        Column {
            Text(name, color = Look.line, style = MaterialTheme.typography.titleMedium)
            if (about != null) Text(about, color = Look.quiet, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** A small cell, which rests until there is something in it. */
@Composable
internal fun Bead(full: () -> Float, wide: Dp, modifier: Modifier = Modifier, stuff: Stuff = Stuff.Solid) {
    val glass = rememberGlass()
    Spacer(
        modifier.size(wide).drawBehind {
            glass?.run {
                val now = full()
                if (now < 1f) rest(center, size.width / 2)
                if (now > 0f) drop(center, 0f, size.width / 2 * (0.35f + 0.65f * now), now.coerceIn(0f, 1f), stuff == Stuff.Live)
            }
        },
    )
}

/** Something to read on glass of its own. */
@Composable
internal fun ReadingPlate(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val glass = rememberGlass()
    Column(modifier.fillMaxWidth().drawBehind { glass?.run { sheet(corner = Look.round.toPx()) } }.padding(horizontal = Look.inset + 2.dp, vertical = 16.dp), Arrangement.spacedBy(6.dp), content = content)
}

/** A few words about how something stands. New ones push the old ones out, and the glass fits itself to them. */
@Composable
internal fun Label(text: String, modifier: Modifier = Modifier, stuff: Stuff = Stuff.Soft, touch: MutableInteractionSource? = null) = Box(
    modifier.plate(stuff, touch).padding(horizontal = 12.dp, vertical = 6.dp),
) { Sliding(text, Modifier, MaterialTheme.typography.titleSmall, stuff.words) }

/** Words that change: the new ones come from below and the old ones leave at the top. */
@Composable
internal fun Sliding(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleMedium, colour: Color = Look.line, lines: Int = 1, middle: Boolean = false) {
    val still = Look.still
    AnimatedContent(
        text, modifier.clipToBounds(), contentAlignment = if (middle) Alignment.Center else Alignment.CenterStart, label = "words",
        transitionSpec = {
            if (still) fadeIn(tween(120)) togetherWith fadeOut(tween(120))
            else (slideInVertically(tween(340, easing = Look.easeOut)) { it } togetherWith slideOutVertically(tween(260, easing = Look.easeOut)) { -it }) using SizeTransform(true) { _, _ -> tween(300, easing = Look.easeOut) }
        },
    ) { Text(it, color = colour, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = if (middle) TextAlign.Center else null) }
}
