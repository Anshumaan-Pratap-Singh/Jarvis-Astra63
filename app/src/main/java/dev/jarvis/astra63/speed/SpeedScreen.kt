package dev.jarvis.astra63.speed

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jarvis.astra63.chat.key
import dev.jarvis.astra63.core.Stretch
import dev.jarvis.astra63.core.details
import dev.jarvis.astra63.core.said
import dev.jarvis.astra63.core.verdict
import dev.jarvis.astra63.look.Living
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.News
import dev.jarvis.astra63.look.Page
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Scrolling
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.asWords
import dev.jarvis.astra63.look.rememberLife
import kotlin.math.cos
import kotlin.math.roundToInt

/** Starts the speed test, and shows what it found on one page, so that one screenshot has it all. */
@Composable
internal fun SpeedScreen(result: SpeedResult?, start: () -> Unit, back: () -> Unit) {
    Page("Speed test", Living.Settings.key, back, plates = { Plate(if (result == null) "Start" else "Test again", start, share = 2f, stuff = Stuff.Solid) }, low = result != null) {
        val scroll = rememberScrollState()
        Scrolling(scroll) {
            if (result == null) {
                News("I’ll go through the app by myself for about two minutes. First I load, hear a question, think and answer it aloud. Then I measure how evenly everything moves.", Modifier.asWords())
                Quiet("Keep your fingers off the screen until I’m done. For a fair result, close other apps, and test without the charger. Then take a screenshot of the result. It has only numbers in it, and nothing about you.", Modifier.asWords().padding(top = 10.dp))
            } else Result(result, scroll)
        }
    }
}

@Composable
private fun Result(result: SpeedResult, scroll: ScrollState) {
    // However large the letters are elsewhere, all of this has to fit on one screenshot.
    val density = LocalDensity.current
    var share by remember(result) { mutableFloatStateOf(1f) }
    // It isn't known before it is laid out for the first time.
    val over = scroll.maxValue in 1 until Int.MAX_VALUE
    LaunchedEffect(over, share) { if (over && share > SMALLEST) share -= 0.04f }
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1f) * share)) {
        Column {
            Text(verdict(result.seen, result.hindrances, result.steps.orEmpty()), Modifier.asWords(), Look.line, style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp, lineHeight = 17.sp))
            result.steps?.let { Text(it.said(), Modifier.asWords().padding(top = 4.dp), Look.quiet, style = small) }
            Numbers(result)
        }
    }
}

@Composable
private fun Numbers(result: SpeedResult) {
    Column(Modifier.fillMaxWidth().asWords().padding(top = 8.dp)) {
        Line(listOf("", "Ball", "Page", "Late", "Worst", "Cores", "Chip"), small.copy(color = Look.quiet))
        for (each in result.seen) Seen(each)
        Text("Ball and Page: pictures a second. Worst: longest wait in ms. ~ is worked out from what I had on the chip.", Modifier.padding(top = 4.dp), Look.quiet, style = small)
        for (fact in listOf(result.facts.dropLast(1).joinToString(" "), result.facts.last())) Text(fact, Modifier.padding(top = 3.dp), Look.quiet, style = small)
    }
}

@Composable
private fun Seen(seen: Stretch) = Column(Modifier.padding(top = 3.dp)) {
    val numbers = listOf(
        seen.ball?.perSecond.whole(), seen.page?.perSecond.whole(),
        listOfNotNull(seen.ball, seen.page).maxOfOrNull { it.late }?.let { "${(it * 100).roundToInt()}%" } ?: "–",
        listOfNotNull(seen.ball, seen.page).maxOfOrNull { it.worst }.whole(),
        "${(seen.cores * 10).roundToInt() / 10.0}", seen.chip?.let { "${if (seen.chipGuessed) "~" else ""}${(it * 100).roundToInt()}%" } ?: "–",
    )
    Line(listOf(seen.name) + numbers, MaterialTheme.typography.bodyMedium.copy(color = if (seen.jerks) Look.palette.hot else Look.line, fontFeatureSettings = "tnum", lineHeight = 16.sp))
    Text(seen.details, color = Look.quiet, style = small)
}

/** Smaller letters than this, as a share of their usual size, nobody could read on a photo. */
private const val SMALLEST = 0.74f

private val small @Composable get() = MaterialTheme.typography.bodySmall.copy(fontSize = 10.5.sp, lineHeight = 12.sp)

private fun Double?.whole() = this?.roundToInt()?.toString() ?: "–"

@Composable
private fun Line(words: List<String>, style: TextStyle) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
    words.forEachIndexed { i, word -> Text(word, Modifier.weight(if (i == 0) 2.7f else 1f), style = style, textAlign = if (i == 0) TextAlign.Start else TextAlign.End, maxLines = 1, softWrap = false) }
}

@Composable
private fun Moving() {
    val life = rememberLife()
    val light = Look.palette.hot
    Canvas(Modifier.fillMaxWidth().padding(bottom = 6.dp).height(3.dp)) {
        val long = size.width / 4
        drawRoundRect(light, Offset((size.width - long) * (0.5f - 0.5f * cos(life.floatValue * 2)), 0f), Size(long, size.height), CornerRadius(size.height / 2))
    }
}

/** Says at the bottom how far the test is, and lets the owner stop it. A small light always moves on it, so that there is a page to measure in each step. */
@Composable
internal fun BoxScope.Testing(state: SpeedState, stop: () -> Unit) {
    val doing = state.doing ?: return
    Box(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(Look.rim)) {
        ReadingPlate {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Moving()
                    Text("Testing: $doing", color = Look.line, style = MaterialTheme.typography.titleMedium)
                    Quiet("${state.step + 1} of ${state.steps}. Keep your fingers off the screen.")
                }
                Plate("Stop", stop, tall = 48.dp)
            }
        }
    }
}
