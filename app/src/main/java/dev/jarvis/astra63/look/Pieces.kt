package dev.jarvis.astra63.look

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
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

/** The one shape for things to press: in the main colour for the most important one on the screen, and quiet for the rest. */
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
            .background(if (filled) Look.main else line.copy(alpha = 0.10f), shape)
            .clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .heightIn(min = if (big) 64.dp else 52.dp)
            .padding(horizontal = if (big) 20.dp else 22.dp, vertical = 12.dp),
        Alignment.Center,
    ) {
        val words = @Composable { name: String ->
            Text(
                name, color = if (filled) Look.on else line, textAlign = TextAlign.Center,
                style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.labelLarge,
            )
        }
        // The big one keeps its place while what it does changes, so the new word takes over from the old one.
        if (big) AnimatedContent(text, contentAlignment = Alignment.Center, label = "word", transitionSpec = { Turnover }) { words(it) } else words(text)
    }
}

/** One word moves up and out, and the next one comes after it. */
private val Turnover = ContentTransform(
    slideInVertically(tween(260, easing = Look.easeOut)) { it / 2 } + fadeIn(tween(180, 40)),
    slideOutVertically(tween(180, easing = Look.easeOut)) { -it / 2 } + fadeOut(tween(110)), sizeTransform = SizeTransform(false) { _, _ -> tween(260, easing = Look.easeOut) },
)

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
        Text(text, Modifier.drawBehind { rule(line, size.height + 2.dp.toPx(), 1.5.dp.toPx()) }, style = style)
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
                RoundLook.Outlined -> Modifier.background(line.copy(alpha = 0.10f), shape)
                RoundLook.Filled -> Modifier.background(Look.main, shape)
                RoundLook.Bare -> Modifier
            }
        ).clickable(source, null, enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        Alignment.Center,
    ) { Drawn(glyph, colour = if (look == RoundLook.Filled) Look.on else line) }
}

internal enum class RoundLook { Outlined, Filled, Bare }

/** Small drawings for buttons, all with the same round pen. */
internal enum class Glyph(val box: Float, val path: String) {
    Menu(24f, "M4 8h16M4 16h10"),
    Down(14f, "M3 5l4 4 4-4"),
    Keyboard(26f, "M5.5 6h15a3 3 0 0 1 3 3v8a3 3 0 0 1-3 3h-15a3 3 0 0 1-3-3V9a3 3 0 0 1 3-3zM7 10.5h.01M11 10.5h.01M15 10.5h.01M19 10.5h.01M9 15.5h8"),
    Close(24f, "M6 6l12 12M18 6L6 18"),
    Back(24f, "M20 12H5M11 5l-7 7 7 7"),
    Send(24f, "M12 20V5M5 11.5L12 4.5l7 7"),
    Add(24f, "M12 5v14M5 12h14"),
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

/** A name with a switch, and what it does. The whole row can be pressed. */
@Composable
internal fun SwitchRow(text: String, on: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, detail: String? = null, style: TextStyle = MaterialTheme.typography.titleMedium) {
    val source = remember { MutableInteractionSource() }
    val feel = LocalHapticFeedback.current
    Row(
        modifier.fillMaxWidth().gives(source, 0.985f).toggleable(on, source, null, role = Role.Switch) {
            feel.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            onChange(it)
        }.heightIn(min = 56.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(20.dp), if (detail == null) Alignment.CenterVertically else Alignment.Top,
    ) {
        Column(Modifier.weight(1f).padding(top = if (detail == null) 0.dp else 5.dp), Arrangement.spacedBy(4.dp)) {
            Text(text, style = style)
            if (detail != null) Quiet(detail)
        }
        Knot(on)
    }
}

/** The switch. Its bead stretches on the way over, and comes to rest round. */
@Composable
private fun Knot(on: Boolean) {
    val line = Look.line
    val main = Look.main
    val dark = Look.on
    val at = animateFloatAsState(if (on) 1f else 0f, Look.settle(), label = "switch")
    Spacer(
        Modifier.size(56.dp, 34.dp).drawBehind {
            val f = at.value.coerceIn(0f, 1f)
            val corner = CornerRadius(size.height / 2)
            drawRoundRect(line, cornerRadius = corner, alpha = 0.16f * (1 - f))
            drawRoundRect(main, cornerRadius = corner, alpha = f)
            val half = size.height / 2
            val x = half + (size.width - 2 * half) * f
            val r = 10.dp.toPx() + 1.5.dp.toPx() * f
            val long = r + 5.dp.toPx() * 4 * f * (1 - f)
            val bead = CornerRadius(r)
            drawRoundRect(line, Offset(x - long, half - r), Size(2 * long, 2 * r), bead, alpha = 1 - f)
            drawRoundRect(dark, Offset(x - long, half - r), Size(2 * long, 2 * r), bead, alpha = f)
        }
    )
}

/** A place to write. */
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
    style: TextStyle = MaterialTheme.typography.bodyLarge,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    actions: KeyboardActions = KeyboardActions.Default,
    hide: VisualTransformation = VisualTransformation.None,
    focus: FocusRequester? = null,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val line = Look.line
    val main = Look.main
    val shape = RoundedCornerShape(28.dp)
    val ring = animateFloatAsState(if (focused) 1f else 0f, tween(180, easing = Look.easeOut), label = "ring")
    Column(modifier) {
        if (showLabel) Text(label, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleSmall)
        BasicTextField(
            value, onChange,
            Modifier.fillMaxWidth().then(if (focus != null) Modifier.focusRequester(focus) else Modifier).semantics { contentDescription = label },
            textStyle = style.copy(color = line),
            keyboardOptions = keyboard, keyboardActions = actions, singleLine = singleLine, maxLines = maxLines,
            visualTransformation = hide, interactionSource = source, cursorBrush = SolidColor(line),
            decorationBox = { field ->
                Box(
                    Modifier.background(line.copy(alpha = 0.10f), shape).drawBehind {
                        val wide = 2.dp.toPx() * ring.value
                        if (wide > 0f) drawRoundRect(main, Offset(wide / 2, wide / 2), Size(size.width - wide, size.height - wide), CornerRadius(28.dp.toPx() - wide / 2), Stroke(wide))
                    }.heightIn(min = 56.dp).padding(horizontal = 20.dp, vertical = 12.dp),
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
