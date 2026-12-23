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
    /** What falls over the field while a sheet is open: more of its own colour, not grey. */
    val shade get() = if (dark) Color(0xFF05030A) else line

    /** The same field inside out, for a sheet that lies on top. */
    fun turned() = Field(line, ground, ground.copy(alpha = 0.76f).compositeOver(line), main, on, !dark)

    /** The field with a little of its line mixed in, for a surface that lies on it: a row, a button, a place to write. */
    val soft = line.copy(alpha = if (dark) 0.11f else 0.075f).compositeOver(ground)
}

private val LocalField = staticCompositionLocalOf { Persona.Iris.field }
private val LocalWho = staticCompositionLocalOf { Persona.Iris }
private val LocalRoom = staticCompositionLocalOf { Persona.Iris.room }
private val LocalHis = staticCompositionLocalOf { HisLook() }

/** How a character looks where he differs from how he always did, as opposed to the [Look] of the app. */
internal typealias HisLook = dev.jarvis.astra63.core.looks.Look

/** The owner has turned animations off, so shapes keep still and things fade instead of moving. */
internal val LocalStill = staticCompositionLocalOf { false }

/** The colours, words and habits that every screen shares. */
internal object Look {
    val who: Persona @Composable @ReadOnlyComposable get() = LocalWho.current

    /** What the owner has asked of [who], which the characters themselves show, and [room], what is behind them. */
    val his: HisLook @Composable @ReadOnlyComposable get() = LocalHis.current
    val room: Room @Composable @ReadOnlyComposable get() = LocalRoom.current
    val ground: Color @Composable @ReadOnlyComposable get() = LocalField.current.ground
    val line: Color @Composable @ReadOnlyComposable get() = LocalField.current.line
    val quiet: Color @Composable @ReadOnlyComposable get() = LocalField.current.quiet
    val main: Color @Composable @ReadOnlyComposable get() = LocalField.current.main
    val on: Color @Composable @ReadOnlyComposable get() = LocalField.current.on
    val soft: Color @Composable @ReadOnlyComposable get() = LocalField.current.soft
    val still: Boolean @Composable @ReadOnlyComposable get() = LocalStill.current

    /** The space at the sides of every screen. */
    val edge = 24.dp

    /** For what comes, goes or answers a touch: quick at first, then gentle. */
    val easeOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    /** For what is already on the screen and goes somewhere else on it. It can be sent back halfway without a jolt. */
    fun <T> settle(threshold: T? = null) = spring(dampingRatio = 0.86f, stiffness = 520f, visibilityThreshold = threshold)

    /** Figures of one width, so that a number that changes stays where it is. */
    const val FIGURES = "tnum"
}

// One file for each weight. HyperOS ignores the weight of a variable font and draws everything thin.
internal val Figtree = FontFamily(
    Font(R.font.figtree_regular, FontWeight.Normal), Font(R.font.figtree_medium, FontWeight.Medium),
    Font(R.font.figtree_semibold, FontWeight.SemiBold), Font(R.font.figtree_bold, FontWeight.Bold),
)

private fun words(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, spacing: Double = 0.0) = TextStyle(
    fontFamily = Figtree, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.em,
    lineBreak = if (size >= 20) LineBreak.Heading else LineBreak.Paragraph,
)

private val Words = Typography(
    displayLarge = words(56, 60, FontWeight.SemiBold, -0.03),
    displayMedium = words(44, 49, FontWeight.SemiBold, -0.03),
    displaySmall = words(35, 40, FontWeight.SemiBold, -0.025),
    headlineLarge = words(29, 35, FontWeight.SemiBold, -0.02),
    headlineMedium = words(24, 31, FontWeight.SemiBold, -0.017),
    headlineSmall = words(21, 29, FontWeight.SemiBold, -0.01),
    titleLarge = words(20, 26, FontWeight.SemiBold, -0.01),
    titleMedium = words(17, 23, FontWeight.SemiBold, -0.003),
    titleSmall = words(15, 20, FontWeight.SemiBold),
    bodyLarge = words(17, 26),
    bodyMedium = words(16, 23),
    bodySmall = words(14, 20, spacing = 0.003),
    labelLarge = words(16, 22, FontWeight.SemiBold),
    labelMedium = words(14, 20, FontWeight.Medium, 0.003),
    labelSmall = words(13, 18, FontWeight.Medium, 0.005),
)

private val Rounded = Shapes(
    extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(32.dp), extraLarge = RoundedCornerShape(42.dp),
)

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

/** Turns the colours inside out for whatever lies on top. */
@Composable
internal fun TurnedOver(content: @Composable () -> Unit) = OnField(LocalField.current.turned(), LocalStill.current, content)

@Composable
private fun OnField(field: Field, still: Boolean, content: @Composable () -> Unit) {
    MaterialTheme(field.scheme(), Rounded, Words) {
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
