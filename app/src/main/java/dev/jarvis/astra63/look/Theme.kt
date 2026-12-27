package dev.jarvis.astra63.look

import android.animation.ValueAnimator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.jarvis.astra63.R

/** The colours of a field: what everything lies on, the main words and lines, the quieter words, and [main] with what is written [on] it for the one thing to press. */
internal class Field(val ground: Color, val line: Color, val quiet: Color, val main: Color, val on: Color, val dark: Boolean) {
    /** What falls over the field while something lies on top of it: more of its own colour, not grey. */
    val shade get() = if (dark) Color(0xFF05030A) else line

    /** The same field inside out, for what lies on a solid plate. */
    fun turned() = Field(line, ground, ground.copy(alpha = 0.76f).compositeOver(line), main, on, !dark)

    /** The field with some of its line mixed in, for the plates that everything to press or read apart lies on. */
    val soft = line.copy(alpha = if (dark) 0.14f else 0.10f).compositeOver(ground)
}

private val LocalField = staticCompositionLocalOf { Persona.Iris.field }
private val LocalWho = staticCompositionLocalOf { Persona.Iris }
private val LocalRoom = staticCompositionLocalOf { Persona.Iris.room }
private val LocalHis = staticCompositionLocalOf { HisLook() }

/** How a character looks where he differs from how he always did, as opposed to the [Look] of the app. */
internal typealias HisLook = dev.jarvis.astra63.core.looks.Look

/** The owner has turned animations off, so shapes keep still and things fade instead of moving. */
internal val LocalStill = staticCompositionLocalOf { false }

/** The colours, sizes and habits that every place in the app shares. */
internal object Look {
    val who: Persona @Composable @ReadOnlyComposable get() = LocalWho.current

    /** What the owner has asked of [who], which the characters themselves show, and [room], what is behind them. */
    val his: HisLook @Composable @ReadOnlyComposable get() = LocalHis.current
    val room: Room @Composable @ReadOnlyComposable get() = LocalRoom.current
    val palette: Palette @Composable @ReadOnlyComposable get() = LocalRoom.current.palette
    val ground: Color @Composable @ReadOnlyComposable get() = LocalField.current.ground
    val line: Color @Composable @ReadOnlyComposable get() = LocalField.current.line
    val quiet: Color @Composable @ReadOnlyComposable get() = LocalField.current.quiet
    val main: Color @Composable @ReadOnlyComposable get() = LocalField.current.main
    val on: Color @Composable @ReadOnlyComposable get() = LocalField.current.on
    val soft: Color @Composable @ReadOnlyComposable get() = LocalField.current.soft
    val shade: Color @Composable @ReadOnlyComposable get() = LocalField.current.shade
    val still: Boolean @Composable @ReadOnlyComposable get() = LocalStill.current

    /** Glass keeps this far from the sides of the screen, and from other glass. */
    val rim = 12.dp
    val gap = 8.dp

    /** The words on glass keep this far from its side, so that they stand in one line with the words that lie on nothing. */
    val inset = 16.dp

    /** Where words begin. */
    val edge = rim + inset

    /** How round the glass is that words lie on. What is pressed is a drop, so its ends are half circles. */
    val round = 26.dp
    val corner = RoundedCornerShape(round)

    /** For what comes, goes or answers a touch: quick at first, then gentle. */
    val easeOut = CubicBezierEasing(0.22f, 1f, 0.32f, 1f)

    /** For what is already on the screen and goes somewhere else on it. It can be sent back halfway without a jolt. */
    fun <T> settle(threshold: T? = null) = spring(dampingRatio = 0.9f, stiffness = 420f, visibilityThreshold = threshold)

    /** For drops, which run on a little before they lie still. */
    fun <T> roll() = spring<T>(dampingRatio = 0.72f, stiffness = 380f)
}

// One file for each weight. HyperOS ignores the weight of a variable font and draws everything thin.
private val Text = FontFamily(
    Font(R.font.sans_light, FontWeight.Light), Font(R.font.sans_regular, FontWeight.Normal), Font(R.font.sans_medium, FontWeight.Medium), Font(R.font.sans_semibold, FontWeight.SemiBold),
)

/** For the name of the place that the owner is in, and for what the characters say. */
private val Display = FontFamily(Font(R.font.sans_display, FontWeight.SemiBold))

private fun words(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, spacing: Double = -0.006, family: FontFamily = Text) = TextStyle(
    fontFamily = family, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.em,
    lineBreak = if (size >= 23) LineBreak.Heading else LineBreak.Paragraph,
)

private fun display(size: Int, line: Int, spacing: Double = -0.03) = words(size, line, FontWeight.SemiBold, spacing, Display)

private val Words = Typography(
    // The time that an alert goes off, and the name of a place.
    displayLarge = display(64, 66, -0.045), displayMedium = display(50, 54), displaySmall = display(34, 38),
    // What he says, the longer the smaller.
    headlineLarge = display(31, 35, -0.018), headlineMedium = display(26, 31, -0.018), headlineSmall = display(22, 28, -0.012),
    // What something is called, on glass and in a list.
    titleLarge = words(19, 25, FontWeight.Normal, -0.012), titleMedium = words(17, 22, FontWeight.Medium, -0.006), titleSmall = words(15, 20, FontWeight.Medium, -0.004),
    bodyLarge = words(17, 25), bodyMedium = words(15, 21, spacing = -0.002), bodySmall = words(14, 19, spacing = 0.0),
    labelLarge = words(17, 22, FontWeight.Medium), labelMedium = words(15, 20, FontWeight.Medium), labelSmall = words(14, 18, FontWeight.Medium, 0.0),
)

/** The same letters for a film, which is drawn without the screen. */
internal val FilmWords get() = Words

private val Corners = Shapes(extraSmall = Look.corner, small = Look.corner, medium = Look.corner, large = Look.corner, extraLarge = Look.corner)

/** Material's names for the same few colours, so that its own pieces fit in wherever one is used. */
private fun Field.scheme(): ColorScheme {
    val faint = line.copy(alpha = 0.28f).compositeOver(ground)
    val base = if (dark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = line, onPrimary = ground, primaryContainer = line, onPrimaryContainer = ground, inversePrimary = ground,
        secondary = line, onSecondary = ground, secondaryContainer = soft, onSecondaryContainer = line,
        tertiary = quiet, onTertiary = ground, tertiaryContainer = soft, onTertiaryContainer = line,
        background = ground, onBackground = line, surface = ground, onSurface = line,
        surfaceVariant = soft, onSurfaceVariant = quiet, surfaceTint = line,
        inverseSurface = line, inverseOnSurface = ground,
        error = line, onError = ground, errorContainer = soft, onErrorContainer = line,
        outline = quiet, outlineVariant = faint, scrim = shade,
        surfaceBright = ground, surfaceDim = ground, surfaceContainerLowest = ground, surfaceContainerLow = ground,
        surfaceContainer = ground, surfaceContainerHigh = soft, surfaceContainerHighest = soft,
    )
}

@Composable
internal fun JarvisTheme(
    who: Persona = Persona.Iris,
    still: Boolean = !ValueAnimator.areAnimatorsEnabled(),
    his: HisLook = HisLook(),
    content: @Composable () -> Unit,
) {
    val room = remember(who, his) { who.room(his) }
    CompositionLocalProvider(LocalWho provides who, LocalHis provides his, LocalRoom provides room) { OnField(room.field, still, content) }
}

/** One of the places of the app, where its own cell gives everything its colour. */
@Composable
internal fun InPlace(where: Living, content: @Composable () -> Unit) {
    val room = LocalRoom.current
    val here = remember(room, where) { room.toned(where.tone) }
    CompositionLocalProvider(LocalRoom provides here) { OnField(here.field, LocalStill.current, content) }
}

/** Turns the colours inside out for what lies on a solid plate. */
@Composable
internal fun TurnedOver(content: @Composable () -> Unit) = OnField(LocalField.current.turned(), LocalStill.current, content)

@Composable
private fun OnField(field: Field, still: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(field.scheme(), Corners, Words) {
        CompositionLocalProvider(
            LocalField provides field,
            LocalStill provides still,
            LocalContentColor provides field.line,
            LocalTextStyle provides Words.bodyLarge,
            LocalTextSelectionColors provides TextSelectionColors(field.line, field.line.copy(alpha = 0.25f)),
            content = content,
        )
    }
}
