package dev.jarvis.astra63.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.look.Divide
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.LineSpace
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.WordButton
import dev.jarvis.astra63.visual.PictureView
import dev.jarvis.astra63.visual.Readout
import dev.jarvis.astra63.visual.ReadoutText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.launch

/** Where things are on the page, for whatever moves with it. All in pixels. */
@Stable
internal class PageState(val list: LazyListState, private val space: LineSpace) {
    /** The position of the newest exchange in [list]. Everything before it is earlier. */
    var index by mutableIntStateOf(0)
    var paneLeft by mutableIntStateOf(0)
    var pictureLeft = 0f
    var pictureTop = 0f
    var pictureWidth by mutableIntStateOf(0)

    /** The words don't fit above the line, so they fade out just before it. */
    var spills by mutableStateOf(false)
        private set
    private var viewTop = 0f
    var viewHeight by mutableFloatStateOf(0f)
        private set
    private var text = 0f

    /** The least the line needs, and what the words get even when they are few, so that it seldom has to move. */
    private var line = 0f
    private var least = 0f

    /** Where the line's own space begins, from the top of the page. */
    var lineTop by mutableFloatStateOf(0f)
        private set

    fun measure(view: Float? = null, height: Float? = null, text: Float? = null, line: Float = this.line, least: Float = this.least) {
        viewTop = view ?: viewTop
        viewHeight = height ?: viewHeight
        this.text = text ?: this.text
        this.line = line
        this.least = least
        if (line == 0f) return
        val room = viewHeight - line
        spills = this.text > room
        lineTop = this.text.coerceAtLeast(least).coerceAtMost(room).coerceAtLeast(0f)
        space.top = viewTop + lineTop
        space.bottom = viewTop + viewHeight
    }

    /** How far the newest exchange was pushed down to see what came before. */
    fun slide(): Float {
        if (line == 0f) return 0f
        val info = list.layoutInfo
        val item = info.visibleItemsInfo.lastOrNull() ?: return 0f
        return if (item.index >= index) max(0f, item.offset.toFloat()) else info.viewportSize.height.toFloat()
    }

    suspend fun goBack() {
        if (index > 0) list.animateScrollToItem(index - 1)
    }

    suspend fun goToNow() = list.animateScrollToItem(index)
}

/**
 * The newest exchange, with every earlier one above it.
 *
 * @param upright The line has its space below the words. Otherwise it is beside them, and so are the words of a picture.
 */
@Composable
internal fun ExchangePage(
    now: Now,
    earlier: List<ChatEntry>,
    page: PageState,
    upright: Boolean,
    picture: Picture?,
    readout: Readout,
    writing: Boolean,
    pictureOf: (ChatEntry) -> Picture?,
    calls: ChatCalls,
    modifier: Modifier,
) {
    val list = page.list
    val index = earlier.size
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    SideEffect {
        if (page.index == index) return@SideEffect
        // Earlier exchanges arrive above, or one was added. Whoever was at the newest one stays there.
        if (list.firstVisibleItemIndex >= page.index) list.requestScrollToItem(index)
        page.index = index
    }
    // Something new to read or a voice to follow brings the page back, wherever it was.
    LaunchedEffect(now.caption, now.live) { if (now.live) page.goToNow() }
    val away by remember { derivedStateOf { page.slide() > page.viewHeight * 0.5f || (list.firstVisibleItemIndex < page.index && page.lineTop == 0f) } }
    BackHandler(away) { scope.launch { page.goToNow() } }

    BoxWithConstraints(
        modifier.fillMaxWidth().onPlaced { page.measure(view = it.positionInRoot().y, height = it.size.height.toFloat()) }
    ) {
        val tall = maxHeight
        val width = maxWidth - Look.edge * 2
        val line = if (!upright || picture != null) 0.dp else (tall * 0.36f).coerceIn(minOf(96.dp, tall * 0.5f), 260.dp)
        val least = if (upright) (tall * 0.32f).coerceAtMost(212.dp) else 0.dp
        SideEffect {
            with(density) { page.measure(line = if (picture != null && upright) 1f else line.toPx(), least = least.toPx()) }
        }
        LazyColumn(Modifier.fillMaxSize(), list) {
            itemsIndexed(earlier, key = { _, entry -> entry.id }) { i, entry ->
                Earlier(entry, day(entry, earlier.getOrNull(i - 1)), pictureOf(entry))
            }
            item(key = "now") {
                Column(Modifier.fillMaxWidth().heightIn(min = tall)) {
                    if (upright || picture == null) NowWords(now, page, calls, width, readout.takeIf { picture != null }, Modifier.onSizeChanged { page.measure(text = it.height.toFloat()) })
                    if (picture != null) {
                        PictureSlot(picture, writing, readout, page, Modifier.padding(top = 8.dp, bottom = 20.dp))
                    }
                    Spacer(Modifier.height(if (page.spills) line + FADE else line))
                }
            }
        }
        Veil(page, upright && picture == null)
        AnimatedVisibility(
            away, Modifier.align(Alignment.BottomEnd).padding(end = Look.edge, bottom = 24.dp),
            enter = fadeIn(tween(160)) + slideInVertically(tween(220, easing = Look.easeOut)) { it / 3 }, exit = fadeOut(tween(100)),
        ) { Pill("Back to now", { scope.launch { page.goToNow() } }) }
    }
}

private val FADE = 28.dp

/** Hides the words where the line has its space, and softens the edges that they scroll under. */
@Composable
private fun Veil(page: PageState, lineBelow: Boolean) {
    val ground = Look.ground
    Spacer(
        Modifier.fillMaxSize().drawWithCache {
            val fade = FADE.toPx()
            val down = Brush.verticalGradient(listOf(ground.copy(alpha = 0f), ground), 0f, fade)
            val up = Brush.verticalGradient(listOf(ground, ground.copy(alpha = 0f)), 0f, fade)
            onDrawBehind {
                val list = page.list
                val under = if (list.firstVisibleItemIndex < page.index) 1f else (list.firstVisibleItemScrollOffset / fade).coerceIn(0f, 1f)
                if (under > 0f) drawRect(up, size = Size(size.width, fade), alpha = under)
                val slide = page.slide()
                val top = if (lineBelow) min(page.lineTop + slide, size.height) else size.height
                val soft = when {
                    lineBelow && page.spills -> 1f
                    lineBelow -> (slide / fade).coerceIn(0f, 1f)
                    list.canScrollForward -> 1f
                    else -> 0f
                }
                drawRect(ground, Offset(0f, top), Size(size.width, size.height - top))
                if (soft > 0f) translate(top = top - fade) { drawRect(down, size = Size(size.width, fade), alpha = soft) }
            }
        }
    )
}

/** How many characters each size of the large words is for, from a short reply to a long one. */
private val Sizes = listOf(80, 170, 320, Int.MAX_VALUE)

/** For more than a few lines: lighter, and with full lines instead of evenly broken ones. */
private fun reading(style: TextStyle) = style.copy(fontWeight = FontWeight.Medium, lineBreak = LineBreak.Paragraph)

/**
 * The size for some words. While a reply is being written nobody knows how long it will be, so it starts at the size
 * that suits most of them. After that it only ever gets smaller, because words that grow and shrink are hard to read.
 */
@Composable
private fun sizeFor(now: Now, width: Int): TextStyle {
    val type = MaterialTheme.typography
    val styles = listOf(type.displaySmall, type.headlineLarge, reading(type.headlineMedium), reading(type.headlineSmall))
    val measurer = rememberTextMeasurer(8)
    val longest = now.words.split(' ', '\n').maxBy { it.length }
    // A long word in large letters would be cut in two on a narrow screen or with large text.
    val fits = remember(longest, width, type) {
        styles.indexOfFirst { measurer.measure(longest, it, softWrap = false, maxLines = 1).size.width <= width }.let { if (it < 0) styles.lastIndex else it }
    }
    val likely = if (now.writing) 1 else 0
    val needed = maxOf(Sizes.indexOfFirst { now.words.length <= it }, fits, likely)
    val smallest = remember(now.caption, width) { intArrayOf(0) }
    smallest[0] = maxOf(smallest[0], needed)
    return styles[smallest[0]]
}

/** The end of the word that [said] falls in. */
internal fun wholeWord(text: String, said: Int): Int {
    if (said <= 0) return 0
    var end = said.coerceAtMost(text.length)
    while (end < text.length && !text[end].isWhitespace() && !text[end - 1].isWhitespace()) end++
    return end
}

@Composable
internal fun NowWords(now: Now, page: PageState, calls: ChatCalls, width: Dp, readout: Readout?, modifier: Modifier) {
    val density = LocalDensity.current
    val ground = Look.ground
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var wordsTop by remember { mutableFloatStateOf(0f) }
    val appear = remember { Animatable(0f) }
    LaunchedEffect(now.caption) {
        appear.snapTo(0f)
        appear.animateTo(1f, tween(240, easing = Look.easeOut))
    }
    Follow(now, page, layout, wordsTop)

    val style = sizeFor(now, with(density) { width.roundToPx() })
    // A change of size is a new layout, so the words shrink into it instead of jumping.
    val size = style.fontSize.value
    var from by remember(now.caption) { mutableFloatStateOf(size) }
    val shrink = remember(now.caption, size) { Animatable(if (from == size) 1f else 0f) }
    LaunchedEffect(shrink) {
        shrink.animateTo(1f, tween(300, easing = Look.easeOut))
        from = size
    }
    Box(modifier.fillMaxWidth().padding(start = Look.edge, end = Look.edge, top = 12.dp, bottom = 12.dp)) {
        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = appear.value; translationY = (1 - appear.value) * 10.dp.toPx() }) {
            Box(Modifier.heightIn(min = 24.dp)) {
                if (now.caption.isNotEmpty()) SelectionContainer { Quiet(now.caption, maxLines = 4) }
            }
            Spacer(Modifier.height(12.dp))
            // Followed outside composition, because the picture appears after these words and must still be noticed.
            val touched by produceState(false, readout) {
                if (readout == null) value = false else snapshotFlow { readout.touched }.collect { value = it }
            }
            // Both keep their room, so that the picture doesn't move away from the first touch.
            Box(Modifier.onPlaced { wordsTop = it.positionInParent().y + 12 * density.density }) {
                Box(Modifier.shownIf(!touched)) {
                    SelectionContainer {
                        Text(
                            now.words, style = style, onTextLayout = { layout = it },
                            modifier = Modifier.graphicsLayer {
                                val left = 1 - shrink.value
                                val scale = 1 + (from / size - 1) * 0.6f * left
                                transformOrigin = TransformOrigin(0f, 0f)
                                scaleX = scale
                                scaleY = scale
                                alpha = 1 - 0.55f * left
                            }.drawWithContent {
                                drawContent()
                                // Words that Jarvis hasn't said yet are fainter, but still easy to read ahead.
                                val text = layout ?: return@drawWithContent
                                val said = wholeWord(text.layoutInput.text.text, now.spoken ?: return@drawWithContent)
                                val end = text.layoutInput.text.length
                                if (said < end) drawPath(text.getPathForRange(said, end), ground, alpha = if (style.fontSize.value >= 26) 0.42f else 0.3f)
                            },
                        )
                    }
                }
                if (readout != null) key(touched) {
                    Box(Modifier.shownIf(touched)) { ReadoutText(readout, style = MaterialTheme.typography.headlineLarge) }
                }
            }
            if (now.more != null) Quiet(now.more, Modifier.padding(top = 16.dp).semantics { liveRegion = LiveRegionMode.Polite })
            if (now.step != null) {
                Pill(
                    now.step.label, { if (now.step == Step.GotIt) calls.dismissMissed() else calls.tryAgain() },
                    Modifier.padding(top = 20.dp), filled = false,
                )
            }
            if (now.entry != null && now.spoken == null) Origin(now.entry, Modifier.padding(top = 14.dp))
        }
    }
}

/** Hides something from the eye and from a screen reader, but leaves its place empty. */
private fun Modifier.shownIf(shown: Boolean) = if (shown) this else graphicsLayer { alpha = 0f }.clearAndSetSemantics {}

/** Keeps the word being spoken in view, unless the owner has scrolled somewhere else. */
@Composable
private fun Follow(now: Now, page: PageState, layout: TextLayoutResult?, wordsTop: Float) {
    val dragged by page.list.interactionSource.collectIsDraggedAsState()
    var following by remember(now.caption) { mutableStateOf(true) }
    LaunchedEffect(dragged) { if (dragged) following = false }
    val said = now.spoken ?: return
    val text = layout ?: return
    if (text.layoutInput.text.isEmpty()) return
    val row = text.getLineForOffset((said - 1).coerceIn(0, text.layoutInput.text.length - 1))
    LaunchedEffect(row, following, page.spills) {
        if (!page.spills || page.list.firstVisibleItemIndex != page.index) return@LaunchedEffect
        val top = wordsTop + text.getLineTop(row)
        val bottom = wordsTop + text.getLineBottom(row)
        val from = page.list.firstVisibleItemScrollOffset
        val seen = page.lineTop - (bottom - top)
        val inView = top >= from && bottom <= from + seen
        if (inView) following = true
        else if (following) page.list.animateScrollToItem(page.index, (top - seen * 0.2f).toInt().coerceAtLeast(0))
    }
}

/** Where a reply came from: its sources, to open in the browser when they are on the web, and the model. */
@Composable
private fun Origin(entry: ChatEntry, modifier: Modifier = Modifier) {
    if (entry.model == null && entry.sources.isEmpty()) return
    val browser = LocalUriHandler.current
    val style = MaterialTheme.typography.labelMedium
    Column(modifier) {
        for (source in entry.sources) {
            val name = "${source.title} (${source.detail})"
            val url = source.url
            if (url == null) Quiet(name, style = style) else WordButton(name, { browser.open(url) }, style = style.copy(color = Look.quiet))
        }
        entry.model?.let { Quiet(it, style = style) }
    }
}

private fun UriHandler.open(url: String) {
    try {
        openUri(url)
    } catch (_: IllegalArgumentException) {
        // No browser, or not an address after all. The name of the source is still on the screen.
    }
}

@Composable
private fun Earlier(entry: ChatEntry, day: String?, picture: Picture?) {
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Look.edge)) {
            if (day != null) Heading(day, Modifier.padding(top = 28.dp, bottom = 16.dp), MaterialTheme.typography.titleMedium)
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Quiet(entry.request)
                    Text(entry.reply, style = reading(MaterialTheme.typography.headlineSmall))
                }
            }
        }
        if (picture != null) PictureView(picture, Modifier.padding(top = 12.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = Look.edge)) {
            Origin(entry, Modifier.padding(top = 10.dp))
            Divide(Modifier.padding(top = 22.dp, bottom = 14.dp))
        }
    }
}

/** The day, when it isn't the same as for the exchange before. */
private fun day(entry: ChatEntry, before: ChatEntry?): String? {
    fun of(it: ChatEntry) = Instant.ofEpochMilli(it.atMs).atZone(ZoneId.systemDefault()).toLocalDate()
    val day = of(entry)
    if (before != null && of(before) == day) return null
    return when (day) {
        LocalDate.now() -> "Today"
        LocalDate.now().minusDays(1) -> "Yesterday"
        else -> day.format(DateTimeFormatter.ofPattern(if (day.year == LocalDate.now().year) "EEEE d MMMM" else "d MMMM yyyy", Locale.UK))
    }
}

/** The one place on the main screen where a picture goes. The line lays itself along it, and then it fades in. */
@Composable
private fun PictureSlot(picture: Picture, writing: Boolean, readout: Readout, page: PageState, modifier: Modifier) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(280, 300)) }
    DisposableEffect(Unit) { onDispose { page.pictureWidth = 0 } }
    Box(modifier.fillMaxWidth().graphicsLayer { alpha = appear.value }) {
        PictureView(
            picture, writing = writing, edge = Look.edge, readout = readout,
            drawing = Modifier.onPlaced {
                val at = it.positionInRoot()
                page.pictureLeft = at.x
                page.pictureTop = at.y
                page.pictureWidth = it.size.width
            },
        )
    }
}
