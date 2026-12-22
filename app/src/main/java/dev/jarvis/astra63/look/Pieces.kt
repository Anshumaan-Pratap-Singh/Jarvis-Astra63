package dev.jarvis.astra63.look

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Every button, switch and field in the app. They answer a touch by giving way a little, never with a ripple.

/** Shrinks a little under the finger, and shows a ring when a keyboard has reached it. */
@Composable
internal fun Modifier.gives(source: InteractionSource, to: Float = 0.97f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val focused by source.collectIsFocusedAsState()
    val still = Look.still
    val ring = Look.line
    val press = animateFloatAsState(if (pressed) 1f else 0f, tween(if (pressed) 90 else 180, easing = Look.easeOut), label = "press")
    return graphicsLayer {
        val size = 1 - (1 - to) * press.value
        if (still) {
            alpha = 1 - 0.3f * press.value
        } else {
            scaleX = size
            scaleY = size
        }
    }.drawWithContent {
        drawContent()
        if (focused) {
            val out = 5.dp.toPx()
            drawRoundRect(
                ring, Offset(-out, -out), Size(size.width + 2 * out, size.height + 2 * out),
                CornerRadius(size.height / 2 + out), Stroke(2.5.dp.toPx()),
            )
        }
    }
}

/** The one shape for things to press: filled for the main one on the screen, and outlined for the rest. */
@Composable
internal fun Pill(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
    big: Boolean = false,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(if (big) 42.dp else 28.dp)
    val line = Look.line
    Box(
        modifier.gives(source, if (big) 0.975f else 0.97f)
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .then(if (filled) Modifier.background(line, shape) else Modifier.border(2.dp, line, shape))
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = if (big) 84.dp else 56.dp)
            .padding(horizontal = if (big) 20.dp else 24.dp, vertical = 12.dp),
        Alignment.Center,
    ) {
        Text(
            text, color = if (filled) Look.ground else line, textAlign = TextAlign.Center,
            style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
        )
    }
}

/** Plain words to press, for what matters least on a screen. */
@Composable
internal fun WordButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, style: TextStyle = MaterialTheme.typography.labelLarge) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.gives(source).graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .defaultMinSize(48.dp, 48.dp),
        Alignment.CenterStart,
    ) {
        val line = Look.line
        Text(text, Modifier.drawBehind { slack(line, size.height + 2.dp.toPx(), 2.dp.toPx(), 1.5.dp.toPx()) }, style = style)
    }
}

@Composable
internal fun RoundButton(
    glyph: Glyph,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 64.dp,
    look: RoundLook = RoundLook.Outlined,
    enabled: Boolean = true,
) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(size / 2)
    val line = Look.line
    Box(
        modifier.size(size).gives(source, 0.94f).graphicsLayer { alpha = if (enabled) 1f else 0.4f }.then(
            when (look) {
                RoundLook.Outlined -> Modifier.border(2.dp, line, shape)
                RoundLook.Filled -> Modifier.background(line, shape)
                RoundLook.Bare -> Modifier
            }
        ).clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) { Drawn(glyph, colour = if (look == RoundLook.Filled) Look.ground else line) }
}

internal enum class RoundLook { Outlined, Filled, Bare }

/** Drawn with the same round pen as the line. */
internal enum class Glyph(val box: Float, val path: String) {
    Menu(24f, "M4 8h16M4 16h10"),
    Down(14f, "M3 5l4 4 4-4"),
    Keyboard(26f, "M5.5 6h15a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3h-15a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3zM7 10.5h.01M11 10.5h.01M15 10.5h.01M19 10.5h.01M9 15.5h8"),
    Close(24f, "M6 6l12 12M18 6L6 18"),
    Back(24f, "M20 12H5M11 5l-7 7 7 7"),
    Send(24f, "M12 20V5M5 11.5L12 4.5l7 7"),
    Tick(24f, "M4.5 12.5l5 5L19.5 7"),
}

@Composable
internal fun Drawn(glyph: Glyph, modifier: Modifier = Modifier, size: Dp = glyph.box.dp, colour: Color = Look.line, weight: Float = 2f) {
    val path = remember(glyph) { PathParser().parsePathString(glyph.path).toPath() }
    Spacer(
        modifier.size(size).drawBehind {
            scale(this.size.width / glyph.box, Offset.Zero) {
                drawPath(path, colour, style = Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    )
}

/** A name with a switch. The whole row can be pressed. */
@Composable
internal fun SwitchRow(text: String, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.titleMedium) {
    val source = remember { MutableInteractionSource() }
    val feel = LocalHapticFeedback.current
    Row(
        modifier.fillMaxWidth().gives(source, 0.985f).toggleable(on, source, null, role = Role.Switch) {
            feel.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onChange(it)
        }.heightIn(min = 56.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f), style = style)
        Knot(on)
    }
}

/** The switch: a slack line that is pulled tight around its knob when it is on. */
@Composable
private fun Knot(on: Boolean) {
    val line = Look.line
    val ground = Look.ground
    val at = animateFloatAsState(if (on) 1f else 0f, tween(220, easing = Look.easeOut), label = "switch")
    Spacer(
        Modifier.size(58.dp, 34.dp).drawBehind {
            val f = at.value
            val edge = 1.dp.toPx()
            val corner = CornerRadius(size.height / 2)
            drawRoundRect(line.copy(alpha = f), cornerRadius = corner)
            drawRoundRect(line, Offset(edge, edge), Size(size.width - 2 * edge, size.height - 2 * edge), CornerRadius(size.height / 2 - edge), Stroke(2 * edge))
            val r = size.height / 2
            val x = r + (size.width - 2 * r) * f
            // The ground shows through under the knob as it crosses.
            drawCircle(line, (8 + 1 * f).dp.toPx(), Offset(x, r), alpha = 1 - f)
            drawCircle(ground, (8 + 3 * f).dp.toPx(), Offset(x, r), alpha = f)
        }
    )
}

/** One of a few, side by side. */
@Composable
internal fun Choice(text: String, chosen: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val source = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier.gives(source, 0.96f).graphicsLayer { alpha = if (enabled) 1f else 0.4f }
            .then(if (chosen) Modifier.background(Look.line, shape) else Modifier.border(2.dp, Look.line, shape))
            .selectable(chosen, source, null, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp).padding(horizontal = 18.dp, vertical = 10.dp),
        Alignment.Center,
    ) { Text(text, color = if (chosen) Look.ground else Look.line, style = MaterialTheme.typography.labelLarge) }
}

/** A place to write, with the line under it. */
@Composable
internal fun WritingLine(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = false,
    maxLines: Int = if (singleLine) 1 else 5,
    showLabel: Boolean = true,
    hint: String = "",
    style: TextStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Medium),
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    hide: VisualTransformation = VisualTransformation.None,
    focus: FocusRequester? = null,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val line = Look.line
    val pull = animateFloatAsState(if (focused) 1f else 0f, tween(220, easing = Look.easeOut), label = "field")
    Column(modifier) {
        if (showLabel) Text(label, color = Look.quiet, style = MaterialTheme.typography.bodySmall)
        BasicTextField(
            value, onChange,
            Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier).semantics { contentDescription = label },
            textStyle = style.copy(color = line),
            keyboardOptions = keyboard, keyboardActions = actions, singleLine = singleLine, maxLines = maxLines,
            visualTransformation = hide, interactionSource = source, cursorBrush = SolidColor(line),
            decorationBox = { field ->
                Box(
                    Modifier.drawBehind { slack(line, size.height - 6.dp.toPx(), 5.dp.toPx() * (1 - pull.value), (1.5f + 1.5f * pull.value).dp.toPx()) }
                        .heightIn(min = 52.dp).padding(top = 10.dp, bottom = 16.dp),
                    Alignment.CenterStart,
                ) {
                    if (value.isEmpty() && hint.isNotEmpty()) Text(hint, color = Look.quiet, style = style, maxLines = 1)
                    field()
                }
            },
        )
    }
}

@Composable
internal fun Heading(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.headlineMedium) =
    Text(text, modifier.semantics { heading() }, style = style)

@Composable
internal fun Quiet(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyMedium, maxLines: Int = Int.MAX_VALUE) =
    Text(text, modifier, color = Look.quiet, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis)
