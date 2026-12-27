package dev.jarvis.astra63.speed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jarvis.astra63.chat.key
import dev.jarvis.astra63.core.Stretch
import dev.jarvis.astra63.core.details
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
import kotlin.math.roundToInt

/** Starts the speed test, and shows what it found on one page, so that one screenshot has it all. */
@Composable
internal fun SpeedScreen(result: SpeedResult?, start: () -> Unit, back: () -> Unit) {
    Page("Speed test", Living.Settings.key, back, plates = { Plate(if (result == null) "Start" else "Test again", start, share = 2f, stuff = Stuff.Solid) }) {
        Scrolling {
            if (result == null) {
                News("I’ll go through the app by myself for about two minutes. First I load, hear a question, think and answer it aloud. Then I measure how evenly everything moves.", Modifier.asWords())
                Quiet("Keep your fingers off the screen until I’m done. For a fair result, close other apps, and test without the charger. Then take a screenshot of the result. It has only numbers in it, and nothing about you.", Modifier.asWords().padding(top = 10.dp))
            } else Result(result)
        }
    }
}

@Composable
private fun Result(result: SpeedResult) {
    // However large the letters are elsewhere, all of this has to fit on one screenshot.
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1f))) {
        Column {
            Text(verdict(result.seen, result.hindrances, result.waited), Modifier.asWords(), Look.line, style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 19.sp))
            Numbers(result)
        }
    }
}

@Composable
private fun Numbers(result: SpeedResult) {
    Column(Modifier.fillMaxWidth().asWords().padding(top = 8.dp)) {
        Line(listOf("", "Ball", "Page", "Late", "Worst", "Cores", "Chip"), small.copy(color = Look.quiet))
        for (each in result.seen) Seen(each)
        Text("Ball and Page: pictures a second. Worst: the longest wait in ms.", Modifier.padding(top = 4.dp), Look.quiet, style = small)
        for (fact in listOf(result.facts.dropLast(1).joinToString(" "), result.facts.last())) Text(fact, Modifier.padding(top = 3.dp), Look.quiet, style = small)
    }
}

@Composable
private fun Seen(seen: Stretch) = Column(Modifier.padding(top = 3.dp)) {
    val numbers = listOf(
        seen.ball?.perSecond.whole(), seen.page?.perSecond.whole(),
        listOfNotNull(seen.ball, seen.page).maxOfOrNull { it.late }?.let { "${(it * 100).roundToInt()}%" } ?: "–",
        listOfNotNull(seen.ball, seen.page).maxOfOrNull { it.worst }.whole(),
        "${(seen.cores * 10).roundToInt() / 10.0}", seen.chip?.let { "${(it * 100).roundToInt()}%" } ?: "–",
    )
    Line(listOf(seen.name) + numbers, MaterialTheme.typography.bodyMedium.copy(color = if (seen.jerks) Look.palette.hot else Look.line, fontFeatureSettings = "tnum", lineHeight = 17.sp))
    Text(seen.details, color = Look.quiet, style = small)
}

private val small @Composable get() = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp, lineHeight = 13.sp)

private fun Double?.whole() = this?.roundToInt()?.toString() ?: "–"

@Composable
private fun Line(words: List<String>, style: TextStyle) = Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp), Alignment.CenterVertically) {
    words.forEachIndexed { i, word -> Text(word, Modifier.weight(if (i == 0) 2.7f else 1f), style = style, textAlign = if (i == 0) TextAlign.Start else TextAlign.End, maxLines = 1, softWrap = false) }
}

/** Says at the bottom how far the test is, and lets the owner stop it. It holds still, so that it changes nothing. */
@Composable
internal fun BoxScope.Testing(state: SpeedState, stop: () -> Unit) {
    val doing = state.doing ?: return
    Box(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(Look.rim)) {
        ReadingPlate {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Testing: $doing", color = Look.line, style = MaterialTheme.typography.titleMedium)
                    Quiet("${state.step + 1} of ${state.steps}. Keep your fingers off the screen.")
                }
                Plate("Stop", stop, tall = 48.dp)
            }
        }
    }
}
