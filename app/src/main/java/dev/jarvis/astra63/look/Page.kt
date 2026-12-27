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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * A place with something to read or to set. Its cell is at the top, tied to him, and its name is below them, large.
 * They give way while the owner reads on. What to go on with lies under the thumb, and only what is between them moves.
 *
 * @param key What its name is called on the way from another place. See [travels].
 * @param plates Beside the way back.
 * @param above Lies right above those plates.
 * @param low He and the name take less room, because all of [content] should be seen at once.
 * @param under Fills the whole room behind all of this, and may move too.
 */
@Composable
internal fun Page(
    title: String, key: String, back: () -> Unit, covered: Boolean = false, canLeave: Boolean = true,
    plates: (@Composable PlatesScope.() -> Unit)? = null, above: (@Composable () -> Unit)? = null, under: (@Composable BoxScope.() -> Unit)? = null, over: @Composable BoxScope.() -> Unit = {},
    low: Boolean = false, content: @Composable () -> Unit,
) = InPlace(Living.entries.find { it.name == key } ?: Living.Settings) { PageOf(title, key, back, covered, canLeave, plates, above, under, over, low, content) }

@Composable
private fun PageOf(
    title: String, key: String, back: () -> Unit, covered: Boolean, canLeave: Boolean, plates: (@Composable PlatesScope.() -> Unit)?, above: (@Composable () -> Unit)?, under: (@Composable BoxScope.() -> Unit)?,
    over: @Composable BoxScope.() -> Unit, low: Boolean, content: @Composable () -> Unit,
) = Box(Modifier.fillMaxSize()) {
    val where = Living.entries.find { it.name == key } ?: Living.Settings
    HisPart("idle", Mood.Idle)
    Behind(covered) {
        under?.invoke(this)
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            val deck: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier.padding(horizontal = Look.rim).padding(bottom = Look.rim, top = Look.gap), Arrangement.spacedBy(Look.gap)) {
                    // The way back is always there, however large the letters are. What lies above it takes what is left.
                    if (above != null) Box(Modifier.weight(1f, fill = false)) { above() }
                    Plates {
                        Word("Back", back, enabled = canLeave)
                        if (plates != null) plates(this) else Nothing(2f)
                    }
                }
            }
            // Large letters and small screens need the room more than he does.
            val his = if (LocalDensity.current.fontScale > 1.45f) 0.dp else minOf(maxHeight * 0.15f, 128.dp).takeIf { it > 84.dp }?.let { if (low) it * 0.55f else it } ?: 0.dp
            // A low and wide screen has no height to give away, so there he stands beside the page.
            if (maxWidth > maxHeight * 1.2f && maxHeight < 520.dp) Row(Modifier.fillMaxSize()) {
                Column(Modifier.weight(1f).fillMaxHeight()) {
                    HisPlace(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), { left, top, wide, high ->
                        words(-1000f, top + high)
                        only(where, left + wide * 0.18f, top + high * 0.32f, high * 0.10f)
                    }) { wide, high -> minOf(wide, high) * 0.42f }
                    PageName(title, key, Modifier.fillMaxWidth().padding(vertical = 4.dp))
                    deck(Modifier)
                }
                Box(Modifier.weight(1.35f).fillMaxHeight()) { content() }
            } else Column(Modifier.widthIn(max = 640.dp).fillMaxSize().align(Alignment.TopCenter)) {
                val room = this@BoxWithConstraints.maxWidth.coerceAtMost(640.dp).value
                val fold = with(LocalDensity.current) { remember(his) { Fold((his * 0.62f).toPx()) } }
                Column(Modifier.weight(1f).fillMaxWidth().nestedScroll(fold)) {
                    if (his > 0.dp) HisPlace(
                        Modifier.align(Alignment.End).width(his * 1.24f).layout { place, limits ->
                            val tall = (his.toPx() - fold.by).roundToInt()
                            val placed = place.measure(limits.copy(minHeight = tall, maxHeight = tall))
                            layout(placed.width, tall) { placed.place(0, 0) }
                        },
                        { left, top, wide, high ->
                            // Below their own place they only fade out, so that they reach down to the name.
                            words(-1000f, top + high + 26)
                            only(where, left + wide - room * 0.64f, top + high * 0.42f, high * 0.23f)
                        },
                    ) { _, high -> high * 0.52f } else NoPlace()
                    PageName(title, key, Modifier.fillMaxWidth().padding(top = if (his > 0.dp) 8.dp else 14.dp, bottom = if (low) 6.dp else 14.dp), low)
                    Box(Modifier.weight(1f).fillMaxWidth()) { content() }
                }
                deck(Modifier)
            }
        }
    }
    over()
}

/** The top of a page, which gives way before anything below it moves, and comes back after everything has. */
private class Fold(private val most: Float) : NestedScrollConnection {
    var by by mutableFloatStateOf(0f)
        private set

    private fun move(way: Float): Offset {
        val before = by
        by = (before - way).coerceIn(0f, most)
        return Offset(0f, before - by)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource) = if (available.y < 0) move(available.y) else Offset.Zero
    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) = if (available.y > 0) move(available.y) else Offset.Zero
}

@Composable
private fun PageName(title: String, key: String, modifier: Modifier, low: Boolean = false) = Box(modifier.padding(horizontal = Look.edge)) {
    val style = if (low) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displayMedium
    Text(
        title, Modifier.travels(key).semantics { heading() }, Look.line, maxLines = 1, softWrap = false, autoSize = TextAutoSize.StepBased(26.sp, style.fontSize, 1.sp),
        style = style,
    )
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

/**
 * Words fade at an edge that they can move past. The room shows through.
 *
 * Only the two strips at the edges are drawn aside. A copy of the whole page for every picture was the largest part of
 * what scrolling cost the graphics chip.
 */
internal fun Modifier.edges(up: () -> Boolean, down: () -> Boolean, fade: Dp = 18.dp) = drawWithContent {
    val long = ceil(fade.toPx().coerceAtMost(size.height / 2))
    val top = if (up()) long else 0f
    val bottom = if (down()) floor(size.height) - long else size.height
    clipRect(top = top, bottom = bottom) { this@drawWithContent.drawContent() }
    if (top > 0f) strip(0f, top, listOf(Color.Transparent, Color.Black))
    if (bottom < size.height) strip(bottom, size.height, listOf(Color.Black, Color.Transparent))
}

private fun ContentDrawScope.strip(from: Float, to: Float, fade: List<Color>) {
    val canvas = drawContext.canvas
    canvas.saveLayer(Rect(0f, from, size.width, to), Paint())
    clipRect(top = from, bottom = to) { this@strip.drawContent() }
    drawRect(Brush.verticalGradient(fade, from, to), Offset(0f, from), Size(size.width, to - from), blendMode = BlendMode.DstIn)
    canvas.restore()
}
