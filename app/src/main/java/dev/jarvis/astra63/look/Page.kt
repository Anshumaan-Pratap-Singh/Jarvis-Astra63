package dev.jarvis.astra63.look

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * A place with something to read or to set. Its name stands at the top and he beside it, the plates to go on with lie under
 * the thumb, and only what is between them moves.
 *
 * @param key What its name is called on the way from another place. See [travels].
 * @param plates Between the way back and the right side.
 * @param above Lies right above those plates.
 * @param under Fills the whole room behind all of this, and moves too, so he holds still meanwhile.
 */
@Composable
internal fun Page(
    title: String, key: String, back: () -> Unit, covered: Boolean = false, canLeave: Boolean = true,
    plates: (@Composable PlatesScope.() -> Unit)? = null, above: (@Composable () -> Unit)? = null, under: (@Composable BoxScope.() -> Unit)? = null, over: @Composable BoxScope.() -> Unit = {},
    content: @Composable () -> Unit,
) = Box(Modifier.fillMaxSize()) {
    HisPart("idle", Mood.Idle, aside = true, rests = under != null)
    Behind(covered) {
        under?.invoke(this)
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val deck: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier.padding(horizontal = Look.rim).padding(bottom = Look.rim, top = Look.gap), Arrangement.spacedBy(Look.gap)) {
                    above?.invoke()
                    Plates {
                        Plate("Back", back, enabled = canLeave, tall = 64.dp)
                        plates?.invoke(this)
                    }
                }
            }
            val low = maxHeight < 420.dp
            // A low and wide screen has no height to give away, so there he stands beside the page.
            if (maxWidth > maxHeight * 1.2f && maxHeight < 520.dp) Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    PageName(title, key, Modifier.padding(start = Look.edge, top = 10.dp))
                    HisPlace(Modifier.weight(1f).fillMaxWidth().padding(8.dp))
                    deck(Modifier)
                }
                Box(Modifier.weight(1.35f).fillMaxHeight()) { content() }
            } else Column(Modifier.widthIn(max = 640.dp).fillMaxSize().align(Alignment.TopCenter)) {
                val large = LocalDensity.current.fontScale > 1.45f
                Row(Modifier.fillMaxWidth().heightIn(min = if (low) 52.dp else 96.dp).padding(start = Look.edge, end = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    PageName(title, key, Modifier.weight(1f).padding(vertical = 6.dp))
                    if (!large && !low) HisPlace(Modifier.size(HIS_SIZE))
                }
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                deck(Modifier)
            }
        }
    }
    over()
}

/** So much room he has beside the name of a place. */
private val HIS_SIZE = 88.dp

@Composable
private fun PageName(title: String, key: String, modifier: Modifier) = Box(modifier) {
    Text(title, Modifier.travels(key).semantics { heading() }, Look.line, style = MaterialTheme.typography.displaySmall)
}

/** The part of a page that moves. */
@Composable
internal fun Scrolling(scroll: ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.fillMaxSize().edges({ scroll.value > 0 }, { scroll.canScrollForward }).verticalScroll(scroll).padding(horizontal = Look.rim),
) {
    content()
    Spacer(Modifier.height(28.dp))
}

/** Words begin a little further in than plates. */
internal fun Modifier.asWords() = padding(horizontal = Look.inset)

/** Words fade at an edge that they can move past. The room shows through. */
internal fun Modifier.edges(up: () -> Boolean, down: () -> Boolean, fade: Dp = 18.dp) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val long = fade.toPx()
    if (up()) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, long), size = Size(size.width, long), blendMode = BlendMode.DstIn)
    if (down()) {
        val top = size.height - long
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), top, size.height), Offset(0f, top), Size(size.width, long), blendMode = BlendMode.DstIn)
    }
}
