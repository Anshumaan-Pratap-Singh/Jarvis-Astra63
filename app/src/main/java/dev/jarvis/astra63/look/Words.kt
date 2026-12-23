package dev.jarvis.astra63.look

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

/** Words that explain. */
@Composable
internal fun Quiet(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyMedium, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, Look.quiet, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

/** What the words below are about. */
@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.headlineMedium) =
    Text(text, modifier.semantics { heading() }, Look.line, style = style)

/** Large words that come up line by line with the place that they are in. */
@Composable
internal fun RisingWords(text: String, order: Int, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.displaySmall) {
    var lines by remember { mutableStateOf<TextLayoutResult?>(null) }
    Text(text, modifier.rises(order) { lines }, Look.line, onTextLayout = { lines = it }, style = style)
}

/** Something that has just happened, which a screen reader says by itself. */
@Composable
internal fun News(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { liveRegion = LiveRegionMode.Polite }, Look.line, style = MaterialTheme.typography.titleMedium)

/** Glass to write on. Its edge lights up while the owner writes. */
@Composable
internal fun WritingPlate(
    text: String,
    change: (String) -> Unit,
    says: String,
    modifier: Modifier = Modifier,
    hint: String = says,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else 6,
    tall: Dp = Low,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    hide: VisualTransformation = VisualTransformation.None,
    focus: FocusRequester? = null,
) {
    val glass = rememberGlass()
    val source = remember { MutableInteractionSource() }
    val writes by source.collectIsFocusedAsState()
    val light = animateFloatAsState(if (writes) 0.6f else 0f, tween(260), label = "light")
    Field(
        text, change, says, hint,
        modifier.drawBehind { glass?.run { sheet(corner = minOf(size.height / 2, Look.round.toPx()), light = light.value) } }.heightIn(min = tall).padding(horizontal = Look.inset, vertical = 14.dp),
        singleLine, maxLines, keyboard, actions, hide, focus, source,
    )
}

/** Only the words that the owner writes, for glass that holds more than them. */
@Composable
internal fun Field(
    text: String,
    change: (String) -> Unit,
    says: String,
    hint: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    maxLines: Int = 6,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    hide: VisualTransformation = VisualTransformation.None,
    focus: FocusRequester? = null,
    source: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val style = MaterialTheme.typography.bodyLarge
    BasicTextField(
        text, change,
        Modifier.fillMaxWidth().then(if (focus == null) Modifier else Modifier.focusRequester(focus)).semantics { contentDescription = says },
        textStyle = style.copy(color = Look.line), keyboardOptions = keyboard, keyboardActions = actions, singleLine = singleLine, maxLines = maxLines,
        visualTransformation = hide, cursorBrush = SolidColor(Look.palette.second), interactionSource = source,
        decorationBox = { field ->
            Box(modifier.fillMaxWidth(), Alignment.CenterStart) {
                if (text.isEmpty()) Text(hint, Modifier.clearAndSetSemantics {}, Look.quiet, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
                field()
            }
        },
    )
}

/** Opens under what it belongs to, and pushes away what comes after. */
@Composable
internal fun Opening(open: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) = AnimatedVisibility(
    open, modifier,
    enter = expandVertically(tween(420, easing = Look.easeOut), Alignment.Top) + fadeIn(tween(220, 60)),
    exit = shrinkVertically(tween(300, easing = Look.easeOut), Alignment.Top) + fadeOut(tween(120)),
) { Column { content() } }

/** The value before this one was null, for what is still on its way out. */
@Composable
internal fun <T : Any> lastOf(value: T?): T? {
    val last = remember { arrayOfNulls<Any>(1) }
    if (value != null) last[0] = value
    @Suppress("UNCHECKED_CAST")
    return last[0] as T?
}

/** A size as people write it. */
internal fun bytesName(bytes: Long) =
    if (bytes >= 1_000_000_000) String.format(Locale.UK, "%.2f\u00A0GB", bytes / 1e9) else "${bytes / 1_000_000}\u00A0MB"
