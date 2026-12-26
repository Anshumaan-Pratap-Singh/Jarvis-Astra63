package dev.jarvis.astra63.chat

import android.text.format.DateFormat
import android.util.Log
import android.view.accessibility.AccessibilityManager
import android.widget.Button
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.jarvis.astra63.core.chat.speeches
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.Label
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.edges
import dev.jarvis.astra63.look.rises
import dev.jarvis.astra63.look.title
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
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Where things are on the page, in pixels. */
@Stable
internal class PageState(val list: LazyListState) {
    /** The position of the newest exchange in [list]. Everything before it is earlier. */
    var index by mutableIntStateOf(0)

    /** How tall the page is, and how much of it the words need. The character gets what is left. */
    var viewHeight by mutableFloatStateOf(0f)
    var text by mutableFloatStateOf(0f)

    /** What the words still grow by until they have the room of the line that he speaks now. */
    var growing = 0f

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

    /** The owner looks at what came before, so the page needs the room more than the character does. */
    var back by mutableStateOf(false)

    /** The page goes a long way by itself. */
    var leaping by mutableStateOf(false)
        private set

    /** How far the newest exchange was pushed down to see what came before. */
    fun slide(): Float {
        val info = list.layoutInfo
        val item = info.visibleItemsInfo.lastOrNull() ?: return 0f
        return if (item.index >= index) max(0f, item.offset.toFloat()) else info.viewportSize.height.toFloat()
    }

    /** The page is on its way to something new. */
    private var arriving by mutableStateOf(false)

    suspend fun goBack() {
        // A page that has only just opened first goes to what is newest.
        withFrameNanos {}
        snapshotFlow { arriving }.first { !it }
        if (index == 0) return
        browsing = true
        leaping = true
        try {
            list.animateScrollToItem(index - 1)
        } finally {
            leaping = false
        }
    }

    suspend fun goToNow() {
        browsing = false
        list.animateScrollToItem(index)
    }

    /** Goes to something new, even when a finger or something else that moves the page stops it on the way. */
    suspend fun arrive() {
        browsing = false
        Log.i("Page", "To $index from ${list.firstVisibleItemIndex}, ${list.firstVisibleItemScrollOffset} down")
        arriving = true
        try {
            go { true }
        } finally {
            arriving = false
        }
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

/** The newest exchange, right below him, with every earlier one above it. */
@Composable
internal fun ExchangePage(
    now: Now,
    earlier: List<ChatEntry>,
    page: PageState,
    picture: Picture?,
    closePicture: () -> Unit,
    readout: Readout,
    writing: Boolean,
    pictureOf: (ChatEntry) -> Picture?,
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
    // A small pull is enough to go back, and it lasts until the newest exchange is all there again. In between, the page
    // changes its own height, so nothing in between may decide.
    LaunchedEffect(page) {
        snapshotFlow {
            when {
                !page.browsing || list.firstVisibleItemIndex >= page.index -> false
                page.leaping || page.slide() > page.viewHeight * 0.1f -> true
                else -> null
            }
        }.collect { if (it != null) page.back = it }
    }
    // The page grows and shrinks at its top. What the owner reads stays where it is on the screen meanwhile.
    LaunchedEffect(page) {
        var before = page.viewHeight
        snapshotFlow { page.viewHeight }.collect {
            if (page.back && !page.leaping && before > 0) list.dispatchRawDelta(before - it)
            before = it
        }
    }
    val away by remember { derivedStateOf { page.back || list.firstVisibleItemIndex < page.index && page.slide() > page.viewHeight * 0.5f } }
    BackHandler(away) { scope.launch { page.goToNow() } }

    BoxWithConstraints(modifier.fillMaxWidth().onSizeChanged { page.viewHeight = it.height.toFloat() }) {
        val tall = maxHeight
        val width = maxWidth - Look.edge * 2
        LazyColumn(Modifier.fillMaxSize().edges({ list.canScrollBackward }, { list.canScrollForward }).onWheel { page.browsing = true }, list) {
            itemsIndexed(earlier, key = { _, entry -> entry.id }) { i, entry ->
                Earlier(entry, day(entry, earlier.getOrNull(i - 1)), pictureOf(entry))
            }
            item(key = "now") {
                // It fills the page, so that nothing earlier shows above it.
                Box(Modifier.fillMaxWidth().heightIn(min = tall), if (picture == null) Alignment.TopCenter else Alignment.BottomCenter) {
                    Column(Modifier.fillMaxWidth().onSizeChanged { page.text = it.height + page.growing }) {
                        NowWords(now, index, page, model, width, readout.takeIf { picture != null })
                        if (picture != null) Frame(picture, Modifier.padding(bottom = Look.gap), writing, readout, morph, closePicture)
                    }
                }
            }
        }
        AnimatedVisibility(
            away, Modifier.align(Alignment.BottomCenter).padding(horizontal = Look.rim).padding(bottom = Look.gap),
            enter = slideInVertically(tween(320, easing = Look.easeOut)) { it } + fadeIn(tween(100)), exit = slideOutVertically(tween(200, easing = Look.easeOut)) { it } + fadeOut(tween(160)),
        ) { Plate("Back to now", { scope.launch { page.goToNow() } }, stuff = Stuff.Solid) }
    }
}

/** Tells of a mouse wheel, which moves a page without a drag. */
private fun Modifier.onWheel(moved: () -> Unit) = pointerInput(Unit) {
    awaitPointerEventScope { while (true) if (awaitPointerEvent(PointerEventPass.Initial).type == PointerEventType.Scroll) moved() }
}

/** A picture on glass of its own, because it hides what lies behind its shapes. What changes it is right below. */
@Composable
private fun Frame(picture: Picture, modifier: Modifier, writing: Boolean = false, readout: Readout? = null, morph: Morph? = null, close: (() -> Unit)? = null) {
    val density = LocalDensity.current.density
    val still = Look.still
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(620, 80, LinearEasing)) }
    PictureView(
        picture,
        modifier.padding(horizontal = Look.rim).fillMaxWidth().graphicsLayer { alpha = morph?.seen ?: 1f }.rises({ appear.value }, still),
        writing = writing, readout = readout,
        drawing = if (morph == null) Modifier else Modifier.onGloballyPositioned { it.positionInRoot().let { at -> morph.moved(at.x / density, at.y / density) } },
        close = close,
    )
}

/** Words that a model put between two pairs of asterisks, but not powers such as 2**3. */
private val strong = Regex("""(?<![\w*])\*\*(?=\S)([^*\n]+?)(?<=\S)\*\*(?![\w*])""")

/** Out of sight, but still there, so that each word keeps its place in the reply while he says it. */
private val unseen = SpanStyle(color = Color.Transparent, fontSize = 0.01.sp)

/** In a debate the names stand out, and so does what a model made bold. */
private fun withNames(reply: String) = buildAnnotatedString {
    append(reply)
    for (bold in strong.findAll(reply)) {
        val (first, last) = bold.range.first to bold.range.last + 1
        addStyle(unseen, first, first + 2)
        addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), first + 2, last - 2)
        addStyle(unseen, last - 2, last)
    }
    var at = 0
    for (speech in speeches(reply)) {
        at = reply.indexOf(speech.text, at)
        addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), at - speech.who.length - 2, at - 1)
        at += speech.text.length
    }
}

/** How many characters each size of the large words is for, from a short reply to a long one. */
private val Sizes = listOf(80, 170, 320, Int.MAX_VALUE)

/** For more than a few lines: these begin at the left and are full, instead of standing in the middle and being evenly broken. */
private fun reading(style: TextStyle) = style.copy(lineBreak = LineBreak.Paragraph)

/**
 * The size for some words. While a reply is being written nobody knows how long it will be, so it starts at the size
 * that suits most of them. After that it only ever gets smaller, because words that grow and shrink are hard to read.
 */
@Composable
private fun sizeFor(now: Now, width: Int): TextStyle {
    val type = MaterialTheme.typography
    val styles = remember(type) { listOf(type.headlineLarge, type.headlineMedium, type.headlineSmall).map { it.copy(textAlign = TextAlign.Center) } + reading(type.bodyLarge) }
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

/** What the owner says, or what they asked, which is smaller and quieter than the answer. It comes up from where they said it. */
@Composable
private fun Asked(text: String, turn: Int, hears: Boolean, modifier: Modifier = Modifier) {
    val still = Look.still
    val come = remember(turn) { Animatable(0f) }
    LaunchedEffect(come) { come.animateTo(1f, tween(if (still) 160 else 520, easing = Look.easeOut)) }
    val size by animateFloatAsState(if (hears) 21f else 15f, tween(if (still) 1 else 420, easing = Look.easeOut), label = "size")
    val colour by animateColorAsState(if (hears) Look.line else Look.quiet, tween(420), label = "colour")
    SelectionContainer(
        modifier.fillMaxWidth().padding(horizontal = Look.edge).graphicsLayer {
            alpha = (come.value * 3).coerceAtMost(1f)
            if (!still) translationY = (1 - come.value) * 84.dp.toPx()
        },
    ) {
        Text(
            text, Modifier.fillMaxWidth(), colour, textAlign = TextAlign.Center, maxLines = if (hears) 5 else 3, overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = size.sp, lineHeight = (size * 1.36f).sp),
        )
    }
}

@Composable
internal fun NowWords(now: Now, turn: Int, page: PageState, model: String?, width: Dp, readout: Readout?) {
    val density = LocalDensity.current
    var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
    var wordsTop by remember { mutableFloatStateOf(0f) }
    val still = Look.still
    val said = now.spoken?.let { wholeWord(now.words, it) } ?: Int.MAX_VALUE
    // The room for them grows with each line that he begins, like subtitles.
    val line = layout?.takeIf { now.spoken != null && it.layoutInput.text.isNotEmpty() }?.let { it.getLineForOffset((said - 1).coerceIn(0, it.layoutInput.text.length - 1)) }
    val until = line?.let { layout?.getLineBottom(it) }
    val tall = remember(now.caption) { Animatable(0f) }
    LaunchedEffect(tall, until) {
        val aim = until ?: return@LaunchedEffect
        if (tall.value == 0f || still) tall.snapTo(aim) else tall.animateTo(aim, tween(360, easing = Look.easeOut))
    }
    Follow(now, page, if (line == null) 0f else wordsTop + (layout?.getLineTop(line) ?: 0f))
    val words = remember(now.caption) { Newest() }
    LaunchedEffect(words, said) { words.reach(said) }

    // Words that nobody reads aloud come up line by line.
    val come = remember(now.caption, now.greets) { Animatable(if (now.spoken != null) 1f else 0f) }
    LaunchedEffect(come) { come.animateTo(1f, tween(if (still) 200 else 760, easing = LinearEasing)) }

    val style = sizeFor(now, with(density) { width.roundToPx() })
    val second = Look.palette.second
    val spokenNow = remember(second) { ColorFilter.tint(second) }
    // A change of size is a new layout, so the words shrink into it instead of jumping.
    val size = style.fontSize.value
    var from by remember(now.caption) { mutableFloatStateOf(size) }
    val shrink = remember(now.caption, size) { Animatable(if (from == size) 1f else 0f) }
    LaunchedEffect(shrink) {
        shrink.animateTo(1f, tween(340, easing = Look.easeOut))
        from = size
    }
    Column(Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 14.dp)) {
        when {
            now.hears -> Asked(now.words, turn, hears = true)
            now.asks -> Asked(now.caption, turn, hears = false)
            now.caption.isNotEmpty() && now.caption != now.standing -> Quiet(now.caption, Modifier.fillMaxWidth().padding(horizontal = Look.edge), MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center), maxLines = 4)
        }
        if (now.hears || now.waits) return@Column
        if (now.rings != null) RingsAt(now.rings, Modifier.fillMaxWidth().padding(start = Look.edge, end = Look.edge, top = 4.dp).rises({ come.value }, still))
        val touched = readout?.touched == true
        // Both keep their room, so that the picture doesn't move away from the first touch.
        Box(Modifier.fillMaxWidth().padding(horizontal = Look.edge).padding(top = 8.dp).onPlaced { wordsTop = it.positionInParent().y + 14 * density.density }) {
            Box(
                Modifier.shownIf(!touched).layout { words, limits ->
                    val all = words.measure(limits)
                    val now = if (until == null) all.height else (if (tall.value > 0f) tall.value else until).roundToInt().coerceAtMost(all.height)
                    page.growing = if (until == null) 0f else (until.roundToInt().coerceAtMost(all.height) - now).toFloat()
                    layout(all.width, now) { all.place(0, 0) }
                },
            ) {
                SelectionContainer {
                    Text(
                        remember(now.words) { withNames(now.words) }, style = style, color = Look.line, onTextLayout = { layout = it },
                        modifier = Modifier.fillMaxWidth().graphicsLayer {
                            val left = 1 - shrink.value
                            val scale = 1 + (from / size - 1) * 0.6f * left
                            transformOrigin = TransformOrigin(if (style.textAlign == TextAlign.Center) 0.5f else 0f, 0f)
                            scaleX = scale
                            scaleY = scale
                            alpha = 1 - 0.55f * left
                        }.rises({ come.value }, still) { layout }.drawWithContent {
                            // Each word comes up in colour as he says it. The rest keeps its place, so that nothing jumps.
                            val text = layout
                            val end = text?.layoutInput?.text?.length ?: 0
                            if (text == null || said >= end) return@drawWithContent drawContent()
                            val last = min(said, words.end)
                            val newest = words.before.coerceIn(0, last)
                            if (newest > 0) clipPath(text.getPathForRange(0, newest)) { this@drawWithContent.drawContent() }
                            if (last == newest) return@drawWithContent
                            val away = if (still) 0f else (1 - words.shown.value) * style.fontSize.toPx() * 0.5f
                            drawContext.canvas.saveLayer(Rect(Offset.Zero, this.size), Paint().apply { alpha = words.shown.value; colorFilter = spokenNow })
                            clipPath(text.getPathForRange(newest, last)) { translate(top = away) { this@drawWithContent.drawContent() } }
                            drawContext.canvas.restore()
                        },
                    )
                }
            }
            if (readout != null) Box(Modifier.shownIf(touched)) { ReadoutText(readout, Modifier.fillMaxWidth(), MaterialTheme.typography.headlineMedium.copy(textAlign = TextAlign.Center)) }
        }
        if (now.more != null) Quiet(now.more, Modifier.fillMaxWidth().padding(horizontal = Look.edge).padding(top = 10.dp).semantics { liveRegion = LiveRegionMode.Polite }, MaterialTheme.typography.bodyMedium.copy(textAlign = TextAlign.Center))
        if (now.entry != null && now.spoken == null) Origin(now.entry, Modifier.fillMaxWidth().padding(horizontal = Look.edge).padding(top = 6.dp), chosen = model, middle = true)
    }
}

/** The words that he has only just said, which are still coming up. */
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
        shown.animateTo(1f, tween(170, easing = Look.easeOut))
    }
}

/** Hides something from the eye and from a screen reader, but leaves its place empty. */
private fun Modifier.shownIf(shown: Boolean) = if (shown) this else graphicsLayer { alpha = 0f }.clearAndSetSemantics {}

/**
 * Keeps the line that he speaks in view, unless the owner has scrolled somewhere else.
 *
 * @param top Where that line is, from the beginning of the newest exchange.
 */
@Composable
private fun Follow(now: Now, page: PageState, top: Float) {
    if (now.spoken == null) return
    val list = page.list
    val line by rememberUpdatedState(top)
    var following by remember(now.caption) { mutableStateOf(true) }
    LaunchedEffect(page, now.caption) {
        list.interactionSource.interactions.collect {
            if (it is DragInteraction.Start) following = false
            // Whoever goes back to the end wants to read along again.
            if (it is DragInteraction.Stop && !list.canScrollForward) following = true
        }
    }
    LaunchedEffect(page, following) {
        if (following) snapshotFlow {
            val item = list.layoutInfo.visibleItemsInfo.lastOrNull()?.takeIf { it.index == page.index && list.firstVisibleItemIndex == page.index }
            // All the way down, but never so far that a picture below the words pushes the line out.
            if (item == null) 0f else minOf(item.size - page.viewHeight, line)
        }.collect { if (it > list.firstVisibleItemScrollOffset + 1) list.requestScrollToItem(page.index, it.roundToInt()) }
    }
}

/** Where a reply came from: its sources, to open in the browser when they are on the web, and the model. */
@Composable
private fun Origin(entry: ChatEntry, modifier: Modifier = Modifier, chosen: String? = null, middle: Boolean = false) {
    // The model that is chosen now goes without saying.
    val model = entry.model.takeIf { it != chosen }
    if (model == null && entry.sources.isEmpty()) return
    val browser = LocalUriHandler.current
    Column(modifier, horizontalAlignment = if (middle) Alignment.CenterHorizontally else Alignment.Start) {
        for (source in entry.sources) {
            val name = "${source.title}, ${source.detail}"
            val url = source.url
            val touch = remember { MutableInteractionSource() }
            Box(
                (if (url == null) Modifier else Modifier.clickable(touch, null, onClickLabel = "Open in the browser", role = Role.Button) { browser.open(url) }).heightIn(min = 48.dp).widthIn(min = 48.dp),
                Alignment.CenterStart,
            ) { if (url == null) Quiet(name, style = MaterialTheme.typography.bodySmall) else Label(name, touch = touch) }
        }
        model?.let { Quiet(it, Modifier.padding(top = 4.dp), MaterialTheme.typography.bodySmall) }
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
        if (day != null) Heading(day, Modifier.fillMaxWidth().padding(horizontal = Look.edge).padding(top = 28.dp, bottom = 26.dp), MaterialTheme.typography.headlineLarge.copy(textAlign = TextAlign.Center))
        SelectionContainer(Modifier.padding(horizontal = Look.edge)) { Text(entry.request, color = Look.palette.second, style = MaterialTheme.typography.bodyMedium) }
        SelectionContainer(Modifier.padding(horizontal = Look.edge).padding(top = 6.dp)) { Text(withNames(entry.reply), color = Look.line, style = reading(MaterialTheme.typography.bodyLarge)) }
        if (picture != null) Frame(picture, Modifier.padding(top = 14.dp))
        Origin(entry, Modifier.padding(horizontal = Look.edge).padding(top = 6.dp))
        // Far more space than inside an exchange is what keeps two of them apart.
        Spacer(Modifier.height(44.dp))
    }
}

/** The day, when it isn't the same as for the exchange before. */
private fun day(entry: ChatEntry, before: ChatEntry?) = whenSaid(entry.atMs).takeIf { before == null || it != whenSaid(before.atMs) }

/** The day of something in the past. */
internal fun whenSaid(atMs: Long): String {
    val day = Instant.ofEpochMilli(atMs).atZone(ZoneId.systemDefault()).toLocalDate()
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
    Row(modifier.clearAndSetSemantics { contentDescription = "Goes off at $time $half".trim() }, Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
        Text(time, Modifier.alignByBaseline(), color = Look.line, style = MaterialTheme.typography.displayLarge, maxLines = 1)
        if (half.isNotEmpty()) Text(half, Modifier.alignByBaseline(), color = Look.line, style = MaterialTheme.typography.headlineLarge)
    }
}
