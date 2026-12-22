package dev.jarvis.astra63.look

import android.animation.ValueAnimator
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.jarvis.astra63.R

/** The three colours of a field: what everything lies on, the line and the main words, and the quieter words. */
internal class Field(val ground: Color, val line: Color, val quiet: Color, val dark: Boolean) {
    /** What falls over the field while a sheet is open: more of its own colour, not grey. */
    val shade get() = if (dark) Color(0xFF0D0205) else line

    /** The same field inside out, for a sheet that lies on top. */
    fun turned() = Field(line, ground, ground.copy(alpha = 0.76f).compositeOver(line), !dark)
}

private val Day = Field(Color(0xFFF7C4BE), Color(0xFF560D1C), Color(0xFF7A2B38), dark = false)
private val Night = Field(Color(0xFF2A0810), Color(0xFFFFA99E), Color(0xFFD98A83), dark = true)

private val LocalField = staticCompositionLocalOf { Day }

/** The owner has turned animations off, so shapes keep still and things fade instead of moving. */
internal val LocalStill = staticCompositionLocalOf { false }

/** The colours, words and habits that every screen shares. */
internal object Look {
    val ground: Color @Composable @ReadOnlyComposable get() = LocalField.current.ground
    val line: Color @Composable @ReadOnlyComposable get() = LocalField.current.line
    val quiet: Color @Composable @ReadOnlyComposable get() = LocalField.current.quiet
    val still: Boolean @Composable @ReadOnlyComposable get() = LocalStill.current

    /** The space at the sides of every screen. */
    val edge = 24.dp

    /** For what comes, goes or answers a touch: quick at first, then gentle. */
    val easeOut = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)
}

@OptIn(ExperimentalTextApi::class)
private fun figtree(weight: FontWeight) =
    Font(R.font.figtree, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

internal val Figtree = FontFamily(
    figtree(FontWeight.Normal), figtree(FontWeight.Medium), figtree(FontWeight.SemiBold), figtree(FontWeight.Bold),
)

private fun words(size: Int, line: Int, weight: FontWeight = FontWeight.Normal, spacing: Double = 0.0) = TextStyle(
    fontFamily = Figtree, fontWeight = weight, fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.em,
    lineBreak = if (size >= 21) LineBreak.Heading else LineBreak.Paragraph,
)

private val Words = Typography(
    displayLarge = words(56, 60, FontWeight.SemiBold, -0.03),
    displayMedium = words(44, 49, FontWeight.SemiBold, -0.03),
    displaySmall = words(36, 41, FontWeight.SemiBold, -0.025),
    headlineLarge = words(30, 35, FontWeight.SemiBold, -0.02),
    headlineMedium = words(26, 32, FontWeight.SemiBold, -0.02),
    headlineSmall = words(22, 28, FontWeight.SemiBold, -0.015),
    titleLarge = words(22, 28, FontWeight.Bold, -0.01),
    titleMedium = words(17, 24, FontWeight.SemiBold),
    titleSmall = words(15, 20, FontWeight.SemiBold),
    bodyLarge = words(17, 25),
    bodyMedium = words(17, 24),
    bodySmall = words(15, 21),
    labelLarge = words(17, 22, FontWeight.SemiBold),
    labelMedium = words(15, 20, FontWeight.Medium),
    labelSmall = words(14, 18, FontWeight.Medium),
)

private val Rounded = Shapes(
    extraSmall = RoundedCornerShape(12.dp), small = RoundedCornerShape(16.dp), medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(32.dp), extraLarge = RoundedCornerShape(42.dp),
)

/** Material's names for the same few colours, so that its own pieces fit in wherever one is used. */
private fun Field.scheme(): ColorScheme {
    val soft = line.copy(alpha = 0.10f).compositeOver(ground)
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
    dark: Boolean = isSystemInDarkTheme(),
    still: Boolean = !ValueAnimator.areAnimatorsEnabled(),
    content: @Composable () -> Unit,
) = OnField(if (dark) Night else Day, still, content)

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
