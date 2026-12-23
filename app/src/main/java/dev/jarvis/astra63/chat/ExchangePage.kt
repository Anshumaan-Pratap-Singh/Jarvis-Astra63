package dev.jarvis.astra63.chat

import android.text.format.DateFormat
import android.util.Log
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.WordButton
import dev.jarvis.astra63.visual.PictureView
import dev.jarvis.astra63.visual.Readout
import dev.jarvis.astra63.visual.ReadoutText
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Where things are on the page, in pixels. */
@Stable
internal class PageState(val list: LazyListState) {
    /** The position of the newest exchange in [list]. Everything before it is earlier. */
    var index by mutableIntStateOf(0)

    /** How tall the page is, and how much of it the words need. The character gets what is left. */
    var viewHeight by mutableFloatStateOf(0f)
    var text by mutableFloatStateOf(0f)

    /** The rows above and below, which don't move. */
    var top by mutableIntStateOf(0)
    var controls by mutableIntStateOf(0)

    val spills get() = text > viewHeight + 1

    /** The owner went to something earlier, so the page stays there until something new happens. */
    var browsing by mutableStateOf(false)

    /** Something other than the owner moved the page away from the newest exchange. */
    val strayed get() = !browsing && !list.isScrollInProgress && away

    /** Whether the newest exchange isn't at the top, though it could be. */
    private val away get() = list.firstVisibleItemIndex < index && list.canScrollForward

    /** How far the newest exchange was pushed down to see what came before. */
    fun slide(): Float {
        val info = list.layoutInfo
        val item = info.visibleItemsInfo.lastOrNull() ?: return 0f
        return if (item.index >= index) max(0f, item.offset.toFloat()) else info.viewportSize.height.toFloat()
    }

    suspend fun goBack() {
        browsing = true
        if (index > 0) list.animateScrollToItem(index - 1)
    }

    suspend fun goToNow() {
        browsing = false
        list.animateScrollToItem(index)
    }

    /** Goes to something new, even when a finger or something else that moves the page stops it on the way. */
    suspend fun arrive() {
        browsing = false
        Log.i("Page", "To $index from ${list.firstVisibleItemIndex}, ${list.firstVisibleItemScrollOffset} down")
        go { true }
    }

    /** Goes back to the newest exchange, unless the owner wants to be somewhere else. */
    suspend fun comeBack() {
        Log.w("Page", "Back to $index from ${list.firstVisibleItemIndex}, ${list.firstVisibleItemScrollOffset} down")
        go { !browsing }
    }

    private suspend fun go(still: () -> Boolean) {
        do {
            try {
                list.animateScrollToItem(index)
            } catch (_: CancellationException) {
                currentCoroutineContext().ensureActive()
            }
            withFrameNanos {}
        } while (still() && away)
    }
}

/** The newest exchange, with every earlier one above it. */
@Composable
internal fun ExchangePage(
    now: Now,
    earlier: List<ChatEntry>,
    page: PageState,
    picture: Picture?,
    readout: Readout,
    writing: Boolean,
    pictureOf: (ChatEntry) -> Picture?,
    calls: ChatCalls,
    model: String?,
    modifier: Modifier,
    morph: Morph? = null,
) {
    val list = page.list
    val index = earlier.size
    val scope = rememberCoroutineScope()
    SideEffect {
        if (page.index == index) return@SideEffect
        // Earlier exchanges arrive above, or one was added. Whoever was at the newest one stays there.
        if (list.firstVisibleItemIndex >= page.index) list.requestScrollToItem(index)
        page.index = index
    }
    // Something new to read or a voice to follow brings the page back once, wherever it was. Each time it gets there before
    // it looks at what is new since, or words that come quickly would keep it from ever getting there. A quick answer may
    // never have been live.
    val turn by rememberUpdatedState(if (now.live || now.entry != null) now.caption to index else null)
    val touching = LocalContext.current.getSystemService(AccessibilityManager::class.java)
    LaunchedEffect(page) {
        snapshotFlow { turn }.filterNotNull().collectLatest {
            page.arrive()
            // A screen reader moves the page in the same way as everything else, so then it stays where it is.
            while (true) {
                snapshotFlow { page.strayed }.first { it && !touching.isTouchExplorationEnabled }
                page.comeBack()
            }
        }
    }
    LaunchedEffect(page) { list.interactionSource.interactions.collect { if (it is DragInteraction.Start) page.browsing = true } }
    val away by remember { derivedStateOf { list.firstVisibleItemIndex < page.index && page.slide() > page.viewHeight * 0.5f } }
    BackHandler(away) { scope.launch { page.goToNow() } }

    BoxWithConstraints(modifier.fillMaxWidth().onSizeChanged { page.viewHeight = it.height.toFloat() }) {
        val tall = maxHeight
        val width = maxWidth - Look.edge * 2
        LazyColumn(Modifier.fillMaxSize().softEdges(list).onWheel { page.browsing = true }, list) {
            itemsIndexed(earlier, key = { _, entry -> entry.id }) { i, entry ->
                Earlier(entry, day(entry, earlier.getOrNull(i - 1)), pictureOf(entry))
            }
            item(key = "now") {
                // It fills the page, so that nothing earlier shows above it.
                Box(Modifier.fillMaxWidth().heightIn(min = tall)) {
                    Column(Modifier.fillMaxWidth().onSizeChanged { page.text = it.height.toFloat() }) {
                        NowWords(now, page, calls, model, width, readout.takeIf { picture != null }, Modifier)
                        if (picture != null) Card(picture, Modifier.padding(top = 4.dp, bottom = 16.dp), writing, readout, morph)
                    }
                }
            }
        }
        AnimatedVisibility(
            away, Modifier.align(Alignment.BottomEnd).padding(end = Look.edge, bottom = 20.dp),
            enter = fadeIn(tween(160)) + slideInVertically(tween(220, easing = Look.easeOut)) { it / 3 }, exit = fadeOut(tween(100)),
        ) { Pill("Back to now", { scope.launch { page.goToNow() } }) }
    }
}

/** Tells of a mouse wheel, which moves a page without a drag. */
private fun Modifier.onWheel(moved: () -> Unit) = pointerInput(Unit) {
    awaitPointerEventScope { while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Scroll) moved() }
}

/** Words fade away at an edge that they can scroll past. The character and his light show through. */
private fun Modifier.softEdges(list: LazyListState) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val fade = 26.dp.toPx()
    if (list.canScrollBackward) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, fade), size = Size(size.width, fade), blendMode = BlendMode.DstIn)
    if (list.canScrollForward) {
        val top = size.height - fade
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), top, size.height), Offset(0f, top), Size(size.width, fade), blendMode = BlendMode.DstIn)
    }
}

/** A picture on ground of its own, because it hides what lies behind its shapes. */
@Composable
private fun Card(picture: Picture, modifier: Modifier, writing: Boolean = false, readout: Readout? = null, morph: Morph? = null) {
    val density = LocalDensity.current.density
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(320, 60, Look.easeOut)) }
    val shape = RoundedCornerShape(28.dp)
    Box(
        modifier.padding(horizontal = 12.dp).fillMaxWidth().graphicsLayer { alpha = appear.value * (morph?.seen ?: 1f); translationY = (1 - appear.value) * 14.dp.toPx() }
            .clip(shape).background(Look.ground).border(1.dp, Look.line.copy(alpha = 0.14f), shape).padding(vertical = 14.dp),
    ) {
        PictureView(
            picture, writing = writing, edge = 16.dp, readout = readout,
            drawing = if (morph == null) Modifier else Modifier.onGloballyPositioned { it.positionInRoot().let { at -> morph.moved(at.x / density, at.y / density) } },
        )
    }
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
internal fun NowWords(now: Now, page: PageState, calls: ChatCalls, model: String?, width: Dp, readout: Readout?, modifier: Modifier) {
    val density = LocalDensity.current
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var wordsTop by remember { mutableFloatStateOf(0f) }
    val appear = remember { Animatable(0f) }
    LaunchedEffect(now.caption) {
        appear.snapTo(0f)
        appear.animateTo(1f, tween(240, easing = Look.easeOut))
    }
    Follow(now, page, layout, wordsTop)
    val said = now.spoken?.let { wholeWord(now.words, it) } ?: Int.MAX_VALUE
    val words = remember(now.caption) { Newest() }
    LaunchedEffect(words, said) { words.reach(said) }

    val style = sizeFor(now, with(density) { width.roundToPx() })
    // A change of size is a new layout, so the words shrink into it instead of jumping.
    val size = style.fontSize.value
    var from by remember(now.caption) { mutableFloatStateOf(size) }
    val shrink = remember(now.caption, size) { Animatable(if (from == size) 1f else 0f) }
    LaunchedEffect(shrink) {
        shrink.animateTo(1f, tween(300, easing = Look.easeOut))
        from = size
    }
    Box(modifier.fillMaxWidth().padding(start = Look.edge, end = Look.edge, top = 6.dp, bottom = 12.dp)) {
        Column(Modifier.fillMaxWidth().graphicsLayer { alpha = appear.value; translationY = (1 - appear.value) * 10.dp.toPx() }) {
            // What is going on stands right under him. A reply reads like a page.
            val side = if (now.short) Modifier.align(Alignment.CenterHorizontally) else Modifier
            if (now.caption.isNotEmpty()) {
                SelectionContainer(side) { Quiet(now.caption, maxLines = 4) }
                Spacer(Modifier.height(8.dp))
            }
            if (now.rings != null) RingsAt(now.rings, side.padding(bottom = 6.dp))
            val touched = readout?.touched == true
            // Both keep their room, so that the picture doesn't move away from the first touch.
            Box(Modifier.onPlaced { wordsTop = it.positionInParent().y + 6 * density.density }.then(side)) {
                Box(Modifier.shownIf(!touched)) {
                    SelectionContainer {
                        Text(
                            now.words, style = if (now.short) style.copy(textAlign = TextAlign.Center) else style, onTextLayout = { layout = it },
                            modifier = Modifier.graphicsLayer {
                                val left = 1 - shrink.value
                                val scale = 1 + (from / size - 1) * 0.6f * left
                                transformOrigin = TransformOrigin(if (now.short) 0.5f else 0f, 0f)
                                scaleX = scale
                                scaleY = scale
                                alpha = 1 - 0.55f * left
                            }.drawWithContent {
                                // Each word appears as he says it. The rest keeps its place, so that nothing jumps.
                                val text = layout
                                val end = text?.layoutInput?.text?.length ?: 0
                                if (text == null || said >= end) return@drawWithContent drawContent()
                                val said = min(said, words.end)
                                val newest = words.before.coerceIn(0, said)
                                if (newest > 0) clipPath(text.getPathForRange(0, newest)) { this@drawWithContent.drawContent() }
                                if (said == newest) return@drawWithContent
                                drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { alpha = words.shown.value })
                                clipPath(text.getPathForRange(newest, said)) { this@drawWithContent.drawContent() }
                                drawContext.canvas.restore()
                            },
                        )
                    }
                }
                if (readout != null) Box(Modifier.shownIf(touched)) { ReadoutText(readout, style = MaterialTheme.typography.headlineLarge) }
            }
            if (now.more != null) Quiet(now.more, side.padding(top = 12.dp).semantics { liveRegion = LiveRegionMode.Polite })
            if (now.step != null) {
                Pill(
                    now.step.label, { if (now.step == Step.GotIt) calls.dismissMissed() else calls.tryAgain() },
                    side.padding(top = 16.dp), filled = false,
                )
            }
            if (now.entry != null && now.spoken == null) Origin(now.entry, Modifier.padding(top = 14.dp), chosen = model)
        }
    }
}

/** The words that he has only just said, which fade in. */
private class Newest {
    /** Where they begin. */
    var before by mutableIntStateOf(0)
        private set

    /** Where they end. */
    var end by mutableIntStateOf(0)
        private set
    val shown = Animatable(0f)

    suspend fun reach(said: Int) {
        shown.snapTo(0f)
        before = end
        end = said
        shown.animateTo(1f, tween(110))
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
        val seen = page.viewHeight - (bottom - top)
        val inView = top >= from && bottom <= from + seen
        if (inView) following = true
        else if (following) page.list.animateScrollToItem(page.index, (top - seen * 0.2f).toInt().coerceAtLeast(0))
    }
}

/** Where a reply came from: its sources, to open in the browser when they are on the web, and the model. */
@Composable
private fun Origin(entry: ChatEntry, modifier: Modifier = Modifier, chosen: String? = null) {
    // The row below already names the model that is chosen now.
    val model = entry.model.takeIf { it != chosen }
    if (model == null && entry.sources.isEmpty()) return
    val browser = LocalUriHandler.current
    val style = MaterialTheme.typography.labelMedium
    Column(modifier) {
        for (source in entry.sources) {
            val name = "${source.title} (${source.detail})"
            val url = source.url
            if (url == null) Quiet(name, style = style) else WordButton(name, { browser.open(url) }, style = style.copy(color = Look.quiet))
        }
        model?.let { Quiet(it, style = style) }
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
            if (day != null) Heading(day, Modifier.padding(top = 20.dp, bottom = 20.dp), MaterialTheme.typography.titleMedium)
            SelectionContainer {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Quiet(entry.request)
                    Text(entry.reply, style = reading(MaterialTheme.typography.headlineSmall))
                }
            }
        }
        if (picture != null) Card(picture, Modifier.padding(top = 12.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = Look.edge)) {
            Origin(entry, Modifier.padding(top = 10.dp))
            // Far more space than inside an exchange is what keeps two of them apart.
            Spacer(Modifier.height(44.dp))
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

/** When an alert that was just set goes off. */
@Composable
private fun RingsAt(atMs: Long, modifier: Modifier) {
    val whole = DateFormat.is24HourFormat(LocalContext.current)
    val time = SimpleDateFormat(if (whole) "HH:mm" else "h:mm", Locale.UK).format(Date(atMs))
    val half = if (whole) "" else SimpleDateFormat("a", Locale.UK).format(Date(atMs)).lowercase()
    Row(modifier.clearAndSetSemantics { contentDescription = "Goes off at $time $half".trim() }, Arrangement.spacedBy(8.dp)) {
        Text(time, Modifier.alignByBaseline(), color = Look.line, style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"), maxLines = 1)
        if (half.isNotEmpty()) Text(half, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge)
    }
}
