package dev.jarvis.astra63.look

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * Every screen but the main one: a way back that stays in place, and a page that scrolls beneath it.
 *
 * @param title Its name, which stands beside the way back once the large one has scrolled away.
 * @param away How much of the large title is gone, from 0 to 1.
 * @param covered A sheet from [sheets] is open, so a screen reader must not reach the page.
 * @param body Gets the space to leave at its end for the navigation bar.
 */
@Composable
internal fun Page(
    back: () -> Unit,
    canLeave: Boolean = true,
    covered: Boolean = false,
    sheets: @Composable BoxScope.() -> Unit = {},
    title: String = "",
    away: () -> Float = { 0f },
    modifier: Modifier = Modifier,
    body: @Composable (PaddingValues) -> Unit,
) {
    Box(modifier.fillMaxSize().background(Look.ground)) {
        Column(
            (if (covered) Modifier.clearAndSetSemantics {} else Modifier).fillMaxSize()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)).imePadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.widthIn(max = 640.dp).fillMaxWidth().padding(start = 12.dp, top = 4.dp, end = Look.edge), verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Glyph.Back, "Back", back, size = 48.dp, look = RoundLook.Bare, enabled = canLeave)
                // The large one is the heading for a screen reader.
                Text(
                    title, Modifier.padding(start = 4.dp).clearAndSetSemantics {}.graphicsLayer {
                        val seen = away()
                        alpha = seen
                        translationY = (1 - seen) * 10.dp.toPx()
                    },
                    style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Box(Modifier.widthIn(max = 640.dp).fillMaxWidth().weight(1f)) {
                body(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom).asPaddingValues())
            }
        }
        sheets()
    }
}

/** A page of ordinary content, one thing below the other. */
@Composable
internal fun ScrollingPage(
    title: String,
    back: () -> Unit,
    canLeave: Boolean = true,
    covered: Boolean = false,
    sheets: @Composable BoxScope.() -> Unit = {},
    scroll: ScrollState = rememberScrollState(),
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) = Page(back, canLeave, covered, sheets, title, scroll.titleAway(), modifier) { end ->
    Column(
        Modifier.fillMaxSize().underEdge { scroll.value.toFloat() }.verticalScroll(scroll).padding(horizontal = Look.edge).padding(end),
    ) {
        Title(title)
        content()
        Box(Modifier.padding(bottom = 32.dp))
    }
}

@Composable
internal fun Title(text: String) = Heading(text, Modifier.padding(top = 14.dp, bottom = 12.dp), MaterialTheme.typography.displaySmall)

/** How much of a [Title] at the top of the page has gone under the edge. It follows the finger, both ways. */
@Composable
internal fun titleAway(scrolled: () -> Float): () -> Float {
    val density = LocalDensity.current
    return remember(scrolled, density) {
        val from = with(density) { 34.dp.toPx() }
        val over = with(density) { 22.dp.toPx() }
        val away = { ((scrolled() - from) / over).coerceIn(0f, 1f) }
        away
    }
}

@Composable
private fun ScrollState.titleAway() = titleAway(remember(this) { { value.toFloat() } })

/** Softens the top edge once something has scrolled under it. */
@Composable
internal fun Modifier.underEdge(scrolled: () -> Float): Modifier {
    val ground = Look.ground
    return drawWithContent {
        drawContent()
        val tall = 24.dp.toPx()
        val under = (scrolled() / tall).coerceIn(0f, 1f)
        if (under > 0f) drawRect(Brush.verticalGradient(listOf(ground, ground.copy(alpha = 0f)), 0f, tall), size = Size(size.width, tall), alpha = under)
    }
}

/** A part of a page: things about one subject, well apart from the next one. */
@Composable
internal fun Part(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().padding(top = 36.dp), Arrangement.spacedBy(14.dp)) {
        Heading(title, style = MaterialTheme.typography.headlineSmall)
        content()
    }
}

/** One thing to set, with what belongs to it close by and the next one further away. The [first] one follows the title. */
@Composable
internal fun Block(modifier: Modifier = Modifier, first: Boolean = false, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().padding(top = if (first) 8.dp else 28.dp), Arrangement.spacedBy(10.dp), content = content)

/** News about what is happening, read aloud once by a screen reader. */
@Composable
internal fun News(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium)

/** A download: how far it is in words and on the line, and a way to pause. */
@Composable
internal fun Downloading(done: Long, total: Long, pause: () -> Unit) {
    val part = if (total > 0) (done.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.Bottom) {
            Text("${(part * 100).toInt()}%", Modifier.weight(1f), style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = Look.FIGURES), maxLines = 1)
            Quiet("${bytesName(done)} of ${bytesName(total)}", Modifier.padding(bottom = 5.dp), MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = Look.FIGURES))
        }
        ProgressLine(part, Modifier.padding(top = 10.dp))
        Pill("Pause download", pause, Modifier.padding(top = 14.dp), filled = false)
    }
}

internal fun bytesName(bytes: Long) =
    if (bytes >= 1_000_000_000) String.format(java.util.Locale.UK, "%.2f\u00A0GB", bytes / 1e9) else "${bytes / 1_000_000}\u00A0MB"
