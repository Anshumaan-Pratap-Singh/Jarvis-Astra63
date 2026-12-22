package dev.jarvis.astra63.chat

import android.Manifest
import android.content.pm.PackageManager
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.core.visual.Moment
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.Wish
import dev.jarvis.astra63.core.visual.pictureWish
import dev.jarvis.astra63.core.visual.readPicture
import dev.jarvis.astra63.look.Ask
import dev.jarvis.astra63.look.Divide
import dev.jarvis.astra63.look.Drawn
import dev.jarvis.astra63.look.Glyph
import dev.jarvis.astra63.look.LineMode
import dev.jarvis.astra63.look.LineSpace
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.RoundButton
import dev.jarvis.astra63.look.RoundLook
import dev.jarvis.astra63.look.Sheet
import dev.jarvis.astra63.look.SheetRow
import dev.jarvis.astra63.look.SwitchRow
import dev.jarvis.astra63.look.ThreadLine
import dev.jarvis.astra63.look.WritingLine
import dev.jarvis.astra63.look.gives
import dev.jarvis.astra63.look.lastOf
import dev.jarvis.astra63.look.traceOf
import dev.jarvis.astra63.look.underEdge
import dev.jarvis.astra63.visual.PictureView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What the owner can do on the main screen. */
internal class ChatCalls(
    val send: (String) -> Unit = {},
    val stop: () -> Unit = {},
    val talk: () -> Unit = {},
    val mute: () -> Unit = {},
    val choose: (LocalModel) -> Unit = {},
    val tryAgain: () -> Unit = {},
    val setSpeaks: (Boolean) -> Unit = {},
    val clear: () -> Unit = {},
    val stopAlerts: () -> Unit = {},
    val snoozeAlerts: () -> Unit = {},
    val dismissMissed: () -> Unit = {},
    val openModels: () -> Unit = {},
    val openMemories: () -> Unit = {},
    val openSettings: () -> Unit = {},
)

/** What lies over the main screen. */
internal enum class Over { Models, Menu, Clear }

/**
 * Draws a picture that Jarvis made. A parameter, so that tests can stand something in for it. The last modifier is for
 * the drawing alone, without any words or sliders around it, because the line has to know where that is.
 */
internal typealias DrawPicture = @Composable (picture: Picture, modifier: Modifier, writing: Boolean, drawing: Modifier) -> Unit

private val drawPicture: DrawPicture = { picture, modifier, writing, _ -> PictureView(picture, modifier, writing) }

/** Connects the main screen to the phone. */
@Composable
internal fun ChatRoute(
    state: ChatState,
    chat: ChatViewModel,
    openModels: () -> Unit,
    openMemories: () -> Unit,
    openSettings: () -> Unit,
) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // If it was refused, listening fails and says what to allow.
        chat.setMicrophone(true)
    }
    val calls = ChatCalls(
        send = chat::send, stop = chat::stop,
        talk = {
            when {
                !state.canHear -> openSettings()
                context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED -> chat.setMicrophone(true)
                else -> ask.launch(Manifest.permission.RECORD_AUDIO)
            }
        },
        mute = { chat.setMicrophone(false) },
        choose = chat::choose, tryAgain = { state.chosen?.let(chat::choose) }, setSpeaks = chat::setSpeaks, clear = chat::clear,
        stopAlerts = chat::stopAlerts, snoozeAlerts = chat::snoozeAlerts, dismissMissed = chat::dismissMissed,
        openModels = openModels, openMemories = openMemories, openSettings = openSettings,
    )
    // Each picture is read once, however often the screen changes.
    val pictures = remember { HashMap<String, Picture?>() }
    val pictureOf: (ChatEntry) -> Picture? = { entry -> entry.picture?.let { pictures.getOrPut(it) { readPicture(it) } } }
    val last = state.entries.lastOrNull()
    // While Jarvis works on a change, the picture to change stays in view.
    val changing = remember(state.request, last?.picture) { state.request?.let { pictureWish(it, last?.picture) } == Wish.Change }
    val newest = if (state.request == null || (state.picture == null && changing)) last?.let(pictureOf) else state.picture
    ChatScreen(state, calls, chat::loudness, newest, pictureOf)
}

/**
 * The main screen: what the owner said, the reply in large words, the line, and the buttons under the thumb.
 *
 * @param loudness From 0 to 1, read for every frame.
 * @param picture The picture that belongs to the newest exchange. The line turns into it.
 * @param pictureOf The picture saved with an earlier exchange.
 */
@Composable
internal fun ChatScreen(
    state: ChatState,
    calls: ChatCalls,
    loudness: () -> Float = { 0f },
    picture: Picture? = null,
    pictureOf: (ChatEntry) -> Picture? = { null },
    draw: DrawPicture = drawPicture,
    opensWith: Over? = null,
    opensTyping: Boolean = false,
) {
    var over by rememberSaveable { mutableStateOf(opensWith) }
    var typing by rememberSaveable { mutableStateOf(opensTyping) }
    var draft by rememberSaveable { mutableStateOf("") }

    // The circle or the break stays for a while after a request ends. Then the line goes back to what Jarvis is doing.
    var fresh by remember {
        mutableStateOf(state.outcome != null && System.currentTimeMillis() - (state.entries.lastOrNull()?.atMs ?: 0) < RESULT_MS)
    }
    val before = remember { state.outcome }
    LaunchedEffect(state.outcome, state.busy) {
        // Coming back from another screen doesn't make an old result new again.
        if (state.outcome !== before) fresh = state.outcome != null
        if (!state.busy) {
            delay(RESULT_MS)
            fresh = false
        }
    }
    val now = state.now(fresh)
    val view = LocalView.current
    LaunchedEffect(state.outcome) {
        // Jarvis reads replies aloud itself. Only when it doesn't should a screen reader do it, once, when it is finished.
        val text = state.outcome?.text ?: return@LaunchedEffect
        @Suppress("DEPRECATION")
        if (!state.speaks) view.announceForAccessibility(text)
    }

    val subject = state.request ?: state.entries.lastOrNull()?.request
    var closed by remember(subject) { mutableStateOf(false) }
    val shown = picture.takeUnless { closed || state.ringing.isNotEmpty() }
    val writing = state.request != null
    val space = remember { LineSpace() }
    val earlier = remember(state.entries, now.entry) { if (now.entry != null) state.entries.dropLast(1) else state.entries }
    val list = rememberLazyListState(earlier.size)
    val page = remember { PageState(list, space).also { it.index = earlier.size } }
    val trace = rememberTrace(shown, page)
    val density = LocalDensity.current

    Box(Modifier.fillMaxSize().background(Look.ground)) {
        // A screen reader must not wander behind an open sheet.
        Box(if (over == null) Modifier.fillMaxSize() else Modifier.fillMaxSize().clearAndSetSemantics {}) {
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                val exchanges: @Composable (Modifier, Boolean) -> Unit = { modifier, upright ->
                    ExchangePage(now, earlier, page, upright, shown, writing, pictureOf, draw, calls, modifier)
                }
                val controls: @Composable () -> Unit = {
                    Controls(
                        now, state, calls, shown != null, { closed = true },
                        typing, { typing = it }, draft, { draft = it },
                    )
                }
                if (maxWidth > maxHeight * 1.2f && maxHeight < 520.dp) {
                    Row(Modifier.fillMaxSize()) {
                        Column(Modifier.weight(1.15f).fillMaxHeight()) {
                            ModelName(state, calls.openModels) { over = Over.Models }
                            exchanges(Modifier.weight(1f), false)
                        }
                        Column(Modifier.weight(1f).fillMaxHeight()) {
                            RoundButton(Glyph.Menu, "Menu", { over = Over.Menu }, Modifier.align(Alignment.End).padding(end = 12.dp), 48.dp, RoundLook.Bare)
                            BoxWithConstraints(
                                Modifier.weight(1f).fillMaxWidth().onPlaced {
                                    val at = it.positionInRoot()
                                    page.paneLeft = at.x.toInt()
                                    space.top = at.y
                                    space.bottom = at.y + it.size.height
                                }
                            ) {
                                // The picture has the other side to itself, and the line has gone into it.
                                if (shown != null) {
                                    val room = maxWidth - Look.edge * 2
                                    val scroll = rememberScrollState()
                                    Box(Modifier.fillMaxSize().underEdge { scroll.value.toFloat() }.verticalScroll(scroll)) {
                                        NowWords(now, page, calls, room, Modifier)
                                    }
                                }
                            }
                            controls()
                        }
                    }
                } else {
                    Column(Modifier.widthIn(max = 640.dp).fillMaxSize().align(Alignment.TopCenter)) {
                        Row(Modifier.fillMaxWidth().padding(end = 12.dp, top = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            ModelName(state, calls.openModels, Modifier.weight(1f, fill = false)) { over = Over.Models }
                            RoundButton(Glyph.Menu, "Menu", { over = Over.Menu }, size = 48.dp, look = RoundLook.Bare)
                        }
                        exchanges(Modifier.weight(1f), true)
                        controls()
                    }
                }
            }
            ThreadLine(
                if (shown != null && trace.ready) LineMode.Picture else now.line, space,
                Modifier.fillMaxSize().padding(start = with(density) { page.paneLeft.toDp() }),
                loudness, calm = writing, slide = page::slide, trace = trace.points, emerges = page.paneLeft > 0,
            )
            Result(now, space, page::slide, Modifier.padding(start = with(density) { page.paneLeft.toDp() }))
        }

        Sheet(over == Over.Models, "Models", { over = null }) {
            for (model in state.installed) {
                SheetRow(model.name, { over = null; calls.choose(model) }, model.summary, chosen = model == state.chosen)
            }
            Divide(Modifier.padding(vertical = 6.dp))
            SheetRow("Download or test models", { over = null; calls.openModels() })
        }
        val scope = rememberCoroutineScope()
        Sheet(over == Over.Menu, "Menu", { over = null }) {
            if (state.entries.isNotEmpty()) {
                SheetRow("Earlier", { over = null; scope.launch { page.goBack() } }, "What we’ve said so far")
            }
            SheetRow("Memories", { over = null; calls.openMemories() })
            SheetRow("Models", { over = null; calls.openModels() })
            SheetRow("Settings", { over = null; calls.openSettings() })
            SwitchRow("Read replies aloud", state.speaks, calls.setSpeaks, style = MaterialTheme.typography.headlineMedium)
            Divide(Modifier.padding(vertical = 6.dp))
            SheetRow("Clear chat", { over = Over.Clear }, enabled = state.entries.isNotEmpty() && !state.busy)
        }
        Ask(
            over == Over.Clear, "Clear this chat?", "This deletes the whole conversation from your phone. You can’t undo it.",
            "Clear chat", { over = null }, calls.clear,
        )
    }
    BackHandler(typing && over == null) { typing = false }
}

/** How long the line shows the way a request ended. */
private const val RESULT_MS = 7_000L

@Composable
private fun ModelName(state: ChatState, openModels: () -> Unit, modifier: Modifier = Modifier, choose: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val name = state.chosen?.name ?: if (state.visible) "No model yet" else ""
    Row(
        modifier.padding(start = 12.dp).gives(source)
            .clickable(source, null, role = Role.Button) { if (state.installed.isEmpty()) openModels() else choose() }
            .semantics { contentDescription = if (state.chosen == null) "Download a model" else "Model: $name. Change model" }
            .heightIn(min = 48.dp).padding(horizontal = 12.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Text(name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (name.isNotEmpty()) Drawn(Glyph.Down)
    }
}

/** What the circle holds: a time, or a tick. */
@Composable
private fun Result(now: Now, space: LineSpace, slide: () -> Float, modifier: Modifier) {
    val density = LocalDensity.current
    val tall = with(density) { (space.bottom - space.top).coerceAtLeast(0f).toDp() }
    val shown = lastOf(now.takeIf { it.done })
    BoxWithConstraints(modifier.fillMaxWidth().offset { IntOffset(0, space.top.toInt()) }.height(tall), Alignment.Center) {
        // The same sum as the line's own circle.
        val r = minOf(128.dp * (tall / 380.dp).coerceAtMost(1f), maxWidth * 0.33f)
        AnimatedVisibility(
            now.done, Modifier.graphicsLayer { translationY = slide(); alpha = (1 - slide() / (size.height * 2).coerceAtLeast(1f)).coerceIn(0f, 1f) },
            enter = fadeIn(tween(180, 170)) + scaleIn(tween(260, 170, Look.easeOut), 0.92f), exit = fadeOut(tween(90)),
        ) {
            val rings = shown?.rings
            if (rings == null) Drawn(Glyph.Tick, size = r, weight = 2.1f) else Clock(rings, r)
        }
    }
}

@Composable
private fun Clock(atMs: Long, r: Dp) {
    val whole = DateFormat.is24HourFormat(LocalContext.current)
    val time = SimpleDateFormat(if (whole) "HH:mm" else "h:mm", Locale.UK).format(Date(atMs))
    val half = if (whole) null else SimpleDateFormat("a", Locale.UK).format(Date(atMs)).lowercase()
    Column(
        Modifier.clearAndSetSemantics { contentDescription = "Goes off at $time ${half.orEmpty()}" },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // It must fit the circle, so it doesn't grow with the owner's text size. The words above say the same.
        val size = with(LocalDensity.current) { (r * 0.6f).toSp() }
        Text(
            time, maxLines = 1, softWrap = false,
            style = MaterialTheme.typography.displayLarge.copy(
                fontWeight = FontWeight.Bold, fontSize = size, lineHeight = size, letterSpacing = (-0.035).em, fontFeatureSettings = "tnum",
            ),
        )
        if (half != null) Text(half, style = MaterialTheme.typography.titleLarge.copy(fontSize = size * 0.32f, lineHeight = size * 0.36f))
    }
}

@Composable
private fun Controls(
    now: Now,
    state: ChatState,
    calls: ChatCalls,
    hasPicture: Boolean,
    closePicture: () -> Unit,
    typing: Boolean,
    setTyping: (Boolean) -> Unit,
    draft: String,
    setDraft: (String) -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(start = Look.edge, end = Look.edge, bottom = 12.dp)) {
        // Always there, so that the line doesn't shift when the words come and go.
        Box(Modifier.fillMaxWidth().heightIn(min = 34.dp).padding(bottom = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, Alignment.CenterStart) {
            if (now.status != null) Quiet(now.status, style = MaterialTheme.typography.bodySmall)
        }
        AnimatedContent(
            typing, contentAlignment = Alignment.BottomCenter, label = "controls",
            transitionSpec = {
                if (targetState) {
                    (slideInVertically(tween(260, easing = Look.easeOut)) { it / 2 } + fadeIn(tween(160))) togetherWith fadeOut(tween(90)) using SizeTransform(false)
                } else {
                    fadeIn(tween(200, 60)) togetherWith (slideOutVertically(tween(180, easing = Look.easeOut)) { it / 2 } + fadeOut(tween(120))) using SizeTransform(false)
                }
            },
        ) { composing ->
            if (composing) Composer(state, calls, draft, setDraft) { setTyping(false) }
            else Buttons(now, calls, hasPicture, closePicture) { setTyping(true) }
        }
    }
}

@Composable
private fun Buttons(now: Now, calls: ChatCalls, hasPicture: Boolean, closePicture: () -> Unit, type: () -> Unit) {
    val feel = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        when (now.main) {
            Main.Begin -> Unit
            Main.StopAlert -> Pill("Snooze", calls.snoozeAlerts, Modifier.heightIn(min = 64.dp), filled = false)
            else -> {
                if (hasPicture) RoundButton(Glyph.Close, "Close the picture", closePicture)
                RoundButton(Glyph.Keyboard, "Type instead", type)
            }
        }
        Pill(
            now.main.label,
            {
                when (now.main) {
                    Main.Begin -> calls.openModels()
                    Main.Talk -> {
                        feel.performHapticFeedback(HapticFeedbackType.ToggleOn)
                        calls.talk()
                    }
                    Main.Mute -> {
                        feel.performHapticFeedback(HapticFeedbackType.ToggleOff)
                        calls.mute()
                    }
                    Main.Stop -> calls.stop()
                    Main.StopAlert -> calls.stopAlerts()
                }
            },
            Modifier.weight(1f), big = true,
        )
    }
}

@Composable
private fun Composer(state: ChatState, calls: ChatCalls, draft: String, setDraft: (String) -> Unit, close: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val ready = draft.isNotBlank() && !state.busy && state.chosen != null
    fun send() {
        if (!ready) return
        calls.send(draft)
        setDraft("")
        close()
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.Bottom) {
        WritingLine(
            draft, setDraft, "Message", Modifier.weight(1f), showLabel = false, hint = "Ask me anything", focus = focus,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            actions = KeyboardActions(onSend = { send() }),
        )
        if (draft.isBlank()) RoundButton(Glyph.Close, "Stop typing", close)
        else RoundButton(Glyph.Send, "Send", ::send, look = RoundLook.Filled, enabled = ready)
    }
}

/** The curve that the line turns into, once it is known. */
internal class Trace(val ready: Boolean, val points: FloatArray?)

@Composable
private fun rememberTrace(picture: Picture?, page: PageState): Trace {
    var trace by remember { mutableStateOf(Trace(false, null)) }
    val density = LocalDensity.current.density
    LaunchedEffect(picture, page.pictureWidth) {
        if (picture == null) {
            trace = Trace(false, null)
            return@LaunchedEffect
        }
        // It keeps the first curve it finds. Later lines of the picture draw themselves.
        if (trace.points != null || page.pictureWidth == 0) return@LaunchedEffect
        val width = page.pictureWidth / density
        val points = withContext(Dispatchers.Default) {
            try {
                val moment = Moment(width, picture.height(width)) { text, size, _ -> text.length * size * 0.55f }
                traceOf(picture.frame(moment).marks)
            } catch (_: RuntimeException) {
                null
            }
        }
        val left = (page.pictureLeft - page.paneLeft) / density
        val top = page.pictureTop / density
        points?.let { for (i in it.indices step 2) { it[i] += left; it[i + 1] += top } }
        trace = Trace(true, points)
    }
    return trace
}
