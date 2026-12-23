package dev.jarvis.astra63.visual

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import kotlin.math.max
import kotlinx.coroutines.delay

/**
 * What a picture says about the finger or the sliders. A picture shows it by itself, unless whoever shows the picture
 * hands it one of these. Then the words can take the place of others, with [ReadoutText].
 */
@Stable
internal class Readout {
    internal var scene: Scene? by mutableStateOf(null)

    /** Sentences that it may say, to keep room for the longest. */
    internal var examples by mutableStateOf(emptyList<String>())

    /** The sentence now. It changes with every move of a finger, so read it only where it is shown. */
    val words: String? by derivedStateOf { scene?.readout }

    /** Whether the owner has touched the picture or moved a slider, so that this is what they want to read. */
    val touched: Boolean by derivedStateOf { words != null && scene?.values?.isNotEmpty() == true }

    /** Keeps the picture still while something is on its way into it. */
    internal fun hold(on: Boolean) { scene?.held = on }

    /** See [Scene.dots]. */
    suspend fun dots(count: Int): ByteArray = scene?.dots(count) ?: ByteArray(0)

    /** It changes by itself, too often to be read out. */
    internal val runs get() = scene?.runs == true
}

/** The sentence of a [readout], with room for the longest one so that nothing around it moves. */
@Composable
internal fun ReadoutText(readout: Readout, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.headlineMedium) {
    val words = readout.words
    if (words == null && readout.examples.isEmpty()) return
    val figures = style.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val measurer = rememberTextMeasurer(0)
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val width = constraints.maxWidth
        val expected = remember(readout.examples, width, figures, density) {
            readout.examples.maxOfOrNull { measurer.measure(it, figures, constraints = Constraints(maxWidth = width), density = density).size.height } ?: 0
        }
        var needed by remember(readout.examples, width, figures, density) { mutableIntStateOf(0) }

        // Only what holds still is read out, so that a finger or a clock doesn't talk without end.
        var settled by remember { mutableStateOf(words) }
        LaunchedEffect(words, readout.runs) {
            delay(600)
            settled = words
        }
        Box(Modifier.heightIn(min = with(density) { max(expected, needed).toDp() })) {
            if (words != null) Text(
                words,
                Modifier.clearAndSetSemantics {
                    contentDescription = if (readout.runs) words else settled ?: words
                    if (!readout.runs) liveRegion = LiveRegionMode.Polite
                },
                MaterialTheme.colorScheme.onBackground,
                onTextLayout = { needed = max(needed, it.size.height) },
                style = figures,
            )
        }
    }
}
