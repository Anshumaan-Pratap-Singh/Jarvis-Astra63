package dev.jarvis.astra63.look

import android.widget.Button
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Everything that can be pressed is a plate: solid, with small corners, and close to the next one, as if they had been cut from one piece.
// What a character says never lies on one, because he is in the room and the plates belong to the owner.

/** What a plate is cut from. Only one at a time should be [Live]: what the owner hears or is heard through right now. */
internal enum class Stuff { Soft, Solid, Live }

private val Stuff.ground: Color
    @Composable get() = when (this) {
        Stuff.Soft -> Look.soft
        Stuff.Solid -> Look.line
        Stuff.Live -> Look.main
    }

private val Stuff.words: Color
    @Composable get() = when (this) {
        Stuff.Soft -> Look.line
        Stuff.Solid -> Look.ground
        Stuff.Live -> Look.on
    }

/** How strongly a finger shows on a plate. */
private const val TOUCHED = 0.16f

/** The least height of something to press, and of the few that are pressed most. */
internal val Low = 56.dp
internal val High = 72.dp

/**
 * A plate to press.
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
        modifier.plate(stuff, touch).clickable(touch, null, enabled, role = Role.Button, onClick = onClick)
            .then(if (says == null) Modifier else Modifier.semantics { contentDescription = says })
            .heightIn(min = tall).padding(horizontal = Look.inset, vertical = 8.dp),
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Sliding(name, if (apart) Modifier.weight(1f) else Modifier, MaterialTheme.typography.titleMedium, if (enabled) words else words.copy(alpha = 0.42f), lines = 3)
        more?.invoke(this)
    }
}

/** The ground of a plate. It answers a finger at once, and shows when the keys of a keyboard are on it. */
@Composable
internal fun Modifier.plate(stuff: Stuff, touch: MutableInteractionSource? = null): Modifier {
    val words = stuff.words
    val pressed = touch?.collectIsPressedAsState()?.value == true
    val focused = touch?.collectIsFocusedAsState()?.value == true
    val ground = stuff.ground
    val colour by animateColorAsState(if (pressed) words.copy(alpha = TOUCHED).compositeOver(ground) else ground, tween(if (pressed) 60 else 220), label = "plate")
    return clip(Look.corner).background(colour).then(if (focused) Modifier.border(2.dp, words, Look.corner) else Modifier)
}

/**
 * Plates beside each other. The one under a finger takes a little room from the others.
 *
 * With very large letters they lie below each other instead.
 */
@Composable
internal fun Plates(modifier: Modifier = Modifier, content: @Composable PlatesScope.() -> Unit) {
    if (LocalDensity.current.fontScale > 1.45f) Column(modifier.fillMaxWidth(), Arrangement.spacedBy(Look.gap)) { PlatesScope(null).content() }
    else Row(modifier.fillMaxWidth().height(IntrinsicSize.Min), Arrangement.spacedBy(Look.gap)) { PlatesScope(this).content() }
}

internal class PlatesScope(private val row: RowScope?) {
    /** @param share How wide it is, compared with the others. */
    @Composable
    fun Plate(
        name: String, onClick: () -> Unit, share: Float = 1f, stuff: Stuff = Stuff.Soft, enabled: Boolean = true, says: String? = null, tall: Dp = Low,
        more: (@Composable RowScope.() -> Unit)? = null,
    ) {
        val touch = remember { MutableInteractionSource() }
        Plate(name, onClick, wide(touch, share), stuff, enabled, says, tall, touch, more = more)
    }

    @Composable
    fun wide(touch: MutableInteractionSource, share: Float = 1f): Modifier {
        val row = row ?: return Modifier.fillMaxWidth()
        val pressed by touch.collectIsPressedAsState()
        val grip by animateFloatAsState(if (pressed && !Look.still) 1f else 0f, Look.settle(), label = "grip")
        return with(row) { Modifier.weight(share + 0.12f * grip).fillMaxHeight() }
    }
}

/** One of a few. The chosen one is solid. */
@Composable
internal fun <T> Choice(all: List<T>, chosen: T, name: (T) -> String, choose: (T) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    Plates(modifier.selectableGroup()) {
        for (each in all) {
            val touch = remember { MutableInteractionSource() }
            val on = each == chosen
            Box(
                wide(touch).plate(if (on) Stuff.Solid else Stuff.Soft, touch).selectable(on, touch, null, enabled, Role.RadioButton) { choose(each) }
                    .heightIn(min = Low).padding(horizontal = Look.inset, vertical = 8.dp),
                Alignment.CenterStart,
            ) {
                val words by animateColorAsState((if (on) Stuff.Solid else Stuff.Soft).words, tween(200), label = "words")
                Text(name(each), color = words, style = MaterialTheme.typography.titleMedium)
            }
        }
    }

@Composable
internal fun YesOrNo(on: Boolean, change: (Boolean) -> Unit, yes: String = "Yes", no: String = "No", enabled: Boolean = true) =
    Choice(listOf(true, false), on, { if (it) yes else no }, change, enabled = enabled)

/** One of a longer list, with a second line about it. */
@Composable
internal fun ChoicePlate(name: String, chosen: Boolean, onClick: () -> Unit, about: String? = null, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val touch = remember { MutableInteractionSource() }
    val stuff = if (chosen) Stuff.Solid else Stuff.Soft
    Column(
        modifier.fillMaxWidth().plate(stuff, touch).selectable(chosen, touch, null, enabled, Role.RadioButton, onClick)
            .heightIn(min = 64.dp).padding(horizontal = Look.inset, vertical = 11.dp),
        Arrangement.Center,
    ) {
        val words by animateColorAsState(stuff.words, tween(200), label = "words")
        Text(name, color = words, style = MaterialTheme.typography.titleMedium)
        if (about != null) Text(about, color = words.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall)
    }
}

/** Something to read on a plate of its own. */
@Composable
internal fun ReadingPlate(modifier: Modifier = Modifier, stuff: Stuff = Stuff.Soft, content: @Composable ColumnScope.() -> Unit) {
    val inside: @Composable () -> Unit = {
        Column(modifier.fillMaxWidth().clip(Look.corner).background(if (stuff == Stuff.Solid) Look.ground else stuff.ground).padding(horizontal = Look.inset, vertical = 14.dp), Arrangement.spacedBy(6.dp), content = content)
    }
    if (stuff == Stuff.Solid) TurnedOver(inside) else inside()
}

/** A few solid words about how something stands. New ones push the old ones out, and the label fits itself to them. */
@Composable
internal fun Label(text: String, modifier: Modifier = Modifier, stuff: Stuff = Stuff.Soft, touch: MutableInteractionSource? = null) = Box(
    modifier.plate(stuff, touch).padding(horizontal = 8.dp, vertical = 4.dp),
) { Sliding(text, Modifier, MaterialTheme.typography.titleSmall, stuff.words) }

/** Words that change: the new ones come from below and the old ones leave at the top. */
@Composable
internal fun Sliding(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleMedium, colour: Color = Look.line, lines: Int = 1) {
    val still = Look.still
    AnimatedContent(
        text, modifier.clip(Look.corner), contentAlignment = Alignment.CenterStart, label = "words",
        transitionSpec = {
            if (still) fadeIn(tween(120)) togetherWith fadeOut(tween(120))
            else (slideInVertically(tween(340, easing = Look.easeOut)) { it } togetherWith slideOutVertically(tween(260, easing = Look.easeOut)) { -it }) using SizeTransform(true) { _, _ -> tween(300, easing = Look.easeOut) }
        },
    ) { Text(it, color = colour, style = style, maxLines = lines, overflow = TextOverflow.Ellipsis) }
}
