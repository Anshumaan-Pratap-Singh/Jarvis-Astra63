package dev.jarvis.astra63.visual

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.jarvis.astra63.R
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.look.ScreenTest

/** Shows pictures on a page like the design's. */
abstract class PictureTest : ScreenTest() {
    internal val scroll = ScrollState(0)
    internal val felt = ArrayList<HapticFeedbackType>()

    private val haptics = object : HapticFeedback {
        override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
            felt += hapticFeedbackType
        }
    }

    internal fun show(
        name: String, picture: () -> Picture, dark: Boolean = false, textScale: Float = 1f, afterMs: Long = 1_000,
        width: Dp? = null, writing: () -> Boolean = { false },
    ) = shoot(name, dark, textScale, afterMs) { Page(dark, width) { PictureView(picture(), writing = writing()) } }

    @Composable
    internal fun Page(dark: Boolean, width: Dp? = null, content: @Composable () -> Unit) {
        val scheme = if (dark) {
            lightColorScheme(LINE_AT_NIGHT, background = Color(0xFF2A0810), onBackground = LINE_AT_NIGHT, onSurfaceVariant = Color(0xFFD98A83))
        } else {
            lightColorScheme(LINE, background = Color(0xFFF7C4BE), onBackground = LINE, onSurfaceVariant = Color(0xFF7A2B38))
        }
        MaterialTheme(scheme, typography = letters) {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                Box(Modifier.fillMaxSize().background(scheme.background), Alignment.TopCenter) {
                    Column(
                        (if (width == null) Modifier else Modifier.requiredWidth(width)).verticalScroll(scroll).padding(vertical = 32.dp),
                        Arrangement.spacedBy(16.dp),
                    ) {
                        Text("Show me", Modifier.padding(horizontal = 24.dp), scheme.onSurfaceVariant, style = letters.bodyLarge)
                        content()
                        Spacer(Modifier.height(1200.dp))
                    }
                }
            }
        }
    }

    /** The picture itself, by the start of its title. */
    internal fun picture(title: String) = compose.onNode(hasContentDescription(title, substring = true))

    private companion object {
        val LINE = Color(0xFF560D1C)
        val LINE_AT_NIGHT = Color(0xFFFFA99E)

        @OptIn(ExperimentalTextApi::class)
        val figtree = FontFamily(
            listOf(400, 500, 600, 700).map {
                Font(R.font.figtree, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
            },
        )
        val letters = Typography(
            headlineMedium = TextStyle(fontFamily = figtree, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp, letterSpacing = (-0.02).em),
            bodyLarge = TextStyle(fontFamily = figtree, fontSize = 17.sp, lineHeight = 25.sp),
        )
    }
}
