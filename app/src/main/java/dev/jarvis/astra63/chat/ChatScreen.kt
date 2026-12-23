package dev.jarvis.astra63.chat

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.Wish
import dev.jarvis.astra63.core.visual.pictureWish
import dev.jarvis.astra63.core.visual.readPicture
import dev.jarvis.astra63.look.Ask
import dev.jarvis.astra63.look.Divide
import dev.jarvis.astra63.look.Drawn
import dev.jarvis.astra63.look.Face
import dev.jarvis.astra63.look.FaceStage
import dev.jarvis.astra63.look.Glyph
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Mood
import dev.jarvis.astra63.core.speaking.isHymn
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.RoundButton
import dev.jarvis.astra63.look.RoundLook
import dev.jarvis.astra63.look.Sheet
import dev.jarvis.astra63.look.Sky
import dev.jarvis.astra63.look.SheetRow
import dev.jarvis.astra63.look.SwitchRow
import dev.jarvis.astra63.look.WritingLine
import dev.jarvis.astra63.look.gives
import dev.jarvis.astra63.opening.Opening
import dev.jarvis.astra63.visual.Drawn
import dev.jarvis.astra63.visual.Readout
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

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
    val become: (Persona) -> Unit = {},
    val attachPhoto: () -> Unit = {},
    val takePhoto: () -> Unit = {},
    val attachFile: () -> Unit = {},
    val detach: () -> Unit = {},
)

/** What lies over the main screen. */
internal enum class Over { Models, Menu, Clear, Attach }

/** Connects the main screen to the phone. */
@Composable
internal fun ChatRoute(
    state: ChatState,
    chat: ChatViewModel,
    become: (Persona) -> Unit,
    stage: FaceStage?,
    openModels: () -> Unit,
    openMemories: () -> Unit,
    openSettings: () -> Unit,
    wanted: Opening? = null,
    done: () -> Unit = {},
) {
    val context = LocalContext.current
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        // If it was refused, listening fails and says what to allow.
        chat.setMicrophone(true)
    }
    val calendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { chat.calendarAnswered(it) }
    LaunchedEffect(chat) { chat.calendarWishes.collect { calendar.launch(Manifest.permission.READ_CALENDAR) } }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { if (it != null) chat.attach(it) }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) chat.attach(it) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) chat.attach(cameraFile(context)) }
    fun launching(open: () -> Unit) = try {
        open()
    } catch (_: ActivityNotFoundException) {
        chat.tell("This phone has no app for that.")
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
        openModels = openModels, openMemories = openMemories, openSettings = openSettings, become = become,
        attachPhoto = { launching { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } },
        takePhoto = { launching { camera.launch(cameraFile(context)) } },
        attachFile = { launching { files.launch(FILE_TYPES) } },
        detach = chat::detach,
    )
    // Until the chat is open, nobody knows whether Jarvis can hear.
    LaunchedEffect(wanted, state.visible) { if (wanted == Opening.Talk && state.visible) { calls.talk(); done() } }
    // Touching him is the same as pressing the button.
    stage?.tapped = {
        when (state.now(false).main) {
            Main.Talk -> calls.talk()
            Main.Mute -> calls.mute()
            Main.Stop -> {
                // Whoever stops him in the middle of a sentence wants to say something.
                val speaking = (state.spoken ?: 0) > 0
                calls.stop()
                if (speaking && state.canHear && !state.microphone) calls.talk()
            }
            Main.StopAlert, Main.Begin -> Unit
        }
    }
    // Each picture is read once, however often the screen changes.
    val pictures = remember { HashMap<String, Picture?>() }
    val pictureOf: (ChatEntry) -> Picture? = { entry -> entry.picture?.let { pictures.getOrPut(it) { Drawn.of(it) ?: readPicture(it) } } }
    val last = state.entries.lastOrNull()
    // While Jarvis works on a change, the picture to change stays in view.
    val changing = remember(state.request, last?.picture) { state.request?.let { pictureWish(it, last?.picture) } == Wish.Change }
    val newest = when {
        state.request != null -> state.picture ?: last?.takeIf { changing }?.let(pictureOf)
        // The app opens on a greeting, with everything earlier above it.
        state.outcome != null -> last?.let(pictureOf)
        else -> null
    }
    ChatScreen(state, calls, stage, newest, pictureOf, typeNow = wanted == Opening.Type, typeStarted = done)
}

/**
 * The main screen: Jarvis himself, what the owner said, the reply in large words, and the buttons under the thumb.
 *
 * @param stage Draws him. Without one, as in tests, his place stays empty.
 * @param picture The picture that belongs to the newest exchange.
 * @param pictureOf The picture saved with an earlier exchange.
 */
@Composable
internal fun ChatScreen(
    state: ChatState,
    calls: ChatCalls,
    stage: FaceStage? = null,
    picture: Picture? = null,
    pictureOf: (ChatEntry) -> Picture? = { null },
    opensWith: Over? = null,
    opensTyping: Boolean = false,
    typeNow: Boolean = false,
    typeStarted: () -> Unit = {},
) {
    val who = Look.who
    var over by rememberSaveable { mutableStateOf(opensWith) }
    var typing by rememberSaveable { mutableStateOf(opensTyping) }
    var draft by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(typeNow) {
        if (typeNow) {
            over = null
            typing = true
            typeStarted()
        }
    }

    // How a request ended stays on the screen for a while. Then he goes back to what he was doing.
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
    val now = state.now(fresh, who)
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
    // What the picture says under a finger takes the place of the large words.
    val readout = remember(subject) { Readout() }
    val morph = rememberMorph(stage, shown, readout)
    val earlier = remember(state.entries, now.entry) { if (now.entry != null) state.entries.dropLast(1) else state.entries }
    val list = rememberLazyListState(earlier.size)
    val density = LocalDensity.current
    val page = remember {
        // About right from the first moment, so that he doesn't start in the wrong place.
        with(density) { PageState(list).also { it.index = earlier.size; it.top = 52.dp.roundToPx(); it.controls = 124.dp.roundToPx() } }
    }
    val pose = if (now.mood == Mood.Speaking && who == Persona.Brahma && isHymn(subject.orEmpty(), now.words)) "chant" else now.mood.pose

    Box(Modifier.fillMaxSize()) {
        Sky(who, Modifier.matchParentSize())
        // A screen reader must not wander behind an open sheet.
        Box(if (over == null) Modifier.fillMaxSize() else Modifier.fillMaxSize().clearAndSetSemantics {}) {
            Face(stage, who, pose, now.mood, over != null || shown != null, Modifier.fillMaxSize())
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                val top: @Composable (Modifier) -> Unit = { modifier ->
                    Row(modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Cast(who, calls.become, Modifier.weight(1f, fill = false))
                        RoundButton(Glyph.Menu, "Menu", { over = Over.Menu }, size = 48.dp, look = RoundLook.Bare)
                    }
                }
                val exchanges: @Composable (Modifier) -> Unit = { modifier ->
                    ExchangePage(now, earlier, page, shown, readout, writing, pictureOf, calls, state.chosen?.name, modifier, morph)
                }
                val controls: @Composable () -> Unit = {
                    Controls(
                        now, state, calls, who, shown != null, { closed = true },
                        typing, { typing = it }, draft, { draft = it }, { over = Over.Models }, { over = Over.Attach },
                    )
                }
                if (maxWidth > maxHeight * 1.2f && maxHeight < 520.dp) {
                    Row(Modifier.fillMaxSize()) {
                        Box(Modifier.weight(1f).fillMaxHeight()) {
                            Place(stage, Modifier.fillMaxSize().padding(top = 44.dp, bottom = 12.dp))
                            Cast(who, calls.become, Modifier.padding(start = 16.dp, top = 4.dp))
                        }
                        Column(Modifier.weight(1.15f).fillMaxHeight()) {
                            RoundButton(Glyph.Menu, "Menu", { over = Over.Menu }, Modifier.align(Alignment.End).padding(end = 12.dp), 48.dp, RoundLook.Bare)
                            exchanges(Modifier.weight(1f))
                            controls()
                        }
                    }
                } else {
                    // He has the room that the words leave. They can shrink him to a third of it, and a picture to a sixth.
                    val room = (maxHeight - with(density) { (page.top + page.controls).toDp() }).coerceAtLeast(0.dp)
                    val words = with(density) { page.text.toDp() }
                    val target = when {
                        room < 230.dp || morph.away -> 0.dp
                        shown != null -> (room - words).coerceIn(room * 0.17f, room * 0.27f).coerceAtMost(210.dp)
                        else -> (room - words).coerceIn(room * 0.36f, room * 0.70f)
                    }
                    val height = animateDpAsState(target, tween(520, easing = Look.easeOut), label = "face")
                    Column(Modifier.widthIn(max = 640.dp).fillMaxSize().align(Alignment.TopCenter)) {
                        top(Modifier.onSizeChanged { page.top = it.height })
                        // Only measured again while it changes, not composed again, which would cost far more for each frame.
                        Place(stage, Modifier.fillMaxWidth().layout { room, limits ->
                            val tall = height.value.roundToPx()
                            val placed = room.measure(limits.copy(minHeight = tall, maxHeight = tall))
                            layout(placed.width, tall) { placed.place(0, 0) }
                        })
                        exchanges(Modifier.weight(1f))
                        Box(Modifier.onSizeChanged { page.controls = it.height }) { controls() }
                    }
                }
            }
        }

        Sheet(over == Over.Models, "Models", { over = null }) {
            for (model in state.installed) {
                SheetRow(model.name, { over = null; calls.choose(model) }, model.summary, chosen = model == state.chosen)
            }
            Divide(Modifier.padding(vertical = 6.dp))
            SheetRow("Download or test models", { over = null; calls.openModels() })
        }
        Sheet(over == Over.Attach, "Add a photo or file", { over = null }) {
            SheetRow("Take a photo", { over = null; calls.takePhoto() })
            SheetRow("Choose a photo", { over = null; calls.attachPhoto() })
            SheetRow("Choose a file", { over = null; calls.attachFile() }, "PDF, text or Markdown")
            Quiet("It stays on this phone and isn’t saved.", Modifier.padding(top = 8.dp))
        }
        val scope = rememberCoroutineScope()
        Sheet(over == Over.Menu, "Menu", { over = null }) {
            if (state.entries.isNotEmpty()) {
                SheetRow("Earlier", { over = null; scope.launch { page.goBack() } }, "What we’ve said so far")
            }
            SheetRow("Memories and notes", { over = null; calls.openMemories() })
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

/** How long the screen shows the way a request ended. */
private const val RESULT_MS = 7_000L

/** Keeps a place for him on the screen and tells the stage where it is. */
@Composable
private fun Place(stage: FaceStage?, modifier: Modifier) {
    val density = LocalDensity.current.density
    Spacer(
        modifier.onGloballyPositioned {
            val at = it.positionInRoot()
            val wide = it.size.width / density
            val tall = it.size.height / density
            // His hair and halo reach a little past his circle, and there is nothing to run into at the sides.
            stage?.area((at.y / density) + tall / 2, minOf(wide * 0.45f, tall / 2), at.y / density + tall + 14)
        }
    )
}

/** The three to choose from. */
@Composable
private fun Cast(who: Persona, become: (Persona) -> Unit, modifier: Modifier) {
    Row(modifier.horizontalScroll(rememberScrollState()).selectableGroup(), Arrangement.spacedBy(2.dp)) {
        for (one in Persona.entries) {
            val chosen = one == who
            val source = remember { MutableInteractionSource() }
            Box(
                Modifier.gives(source, 0.95f).selectable(chosen, source, null, role = Role.RadioButton) { become(one) }.heightIn(min = 48.dp).padding(vertical = 4.dp)
                    .background(if (chosen) Look.line else Color.Transparent, RoundedCornerShape(24.dp)).padding(horizontal = 16.dp),
                Alignment.Center,
            ) { Text(one.name, color = if (chosen) Look.ground else Look.line, style = MaterialTheme.typography.labelLarge, maxLines = 1) }
        }
    }
}

@Composable
private fun ModelName(state: ChatState, openModels: () -> Unit, modifier: Modifier = Modifier, choose: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val name = state.chosen?.name ?: if (state.visible) "No model yet" else ""
    Row(
        modifier.gives(source)
            .clickable(source, null, role = Role.Button) { if (state.installed.isEmpty()) openModels() else choose() }
            .semantics { contentDescription = if (state.chosen == null) "Download a model" else "Model: $name. Change model" }
            .heightIn(min = 48.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Text(name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (name.isNotEmpty()) Drawn(Glyph.Down)
    }
}

@Composable
private fun Controls(
    now: Now,
    state: ChatState,
    calls: ChatCalls,
    who: Persona,
    hasPicture: Boolean,
    closePicture: () -> Unit,
    typing: Boolean,
    setTyping: (Boolean) -> Unit,
    draft: String,
    setDraft: (String) -> Unit,
    chooseModel: () -> Unit,
    attach: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) {
        // Always there, so that nothing shifts when the words come and go.
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            ModelName(state, calls.openModels, Modifier.weight(1f, fill = false), chooseModel)
            Box(Modifier.padding(start = 16.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                if (now.status != null) Quiet(now.status, style = MaterialTheme.typography.bodySmall)
            }
        }
        val held = state.attached?.name
        if (held != null || state.attaching) Held(held, calls.detach)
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
            if (composing) Composer(state, calls, draft, setDraft, attach) { setTyping(false) }
            else Buttons(now, calls, who, hasPicture, closePicture, attach) { setTyping(true) }
        }
    }
}

@Composable
private fun Buttons(now: Now, calls: ChatCalls, who: Persona, hasPicture: Boolean, closePicture: () -> Unit, attach: () -> Unit, type: () -> Unit) {
    val feel = LocalHapticFeedback.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        when (now.main) {
            Main.Begin -> Unit
            Main.StopAlert -> Pill("Snooze", calls.snoozeAlerts, Modifier.heightIn(min = 64.dp), filled = false)
            else -> {
                if (hasPicture) RoundButton(Glyph.Close, "Close the picture", closePicture)
                else RoundButton(Glyph.Add, "Add a photo or file", attach, size = 48.dp, look = RoundLook.Bare)
                AskField("Ask ${who.name}", Modifier.weight(1f), type)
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
            if (now.main == Main.Begin || now.main == Main.StopAlert) Modifier.weight(1f) else Modifier.widthIn(min = 112.dp), big = true,
        )
    }
}

/** The photo or file that Jarvis has, with a way to take it back. Without a [name], it is still being opened. */
@Composable
private fun Held(name: String?, detach: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(bottom = 10.dp).background(Look.line.copy(alpha = 0.10f), RoundedCornerShape(24.dp)).heightIn(min = 48.dp).padding(start = 20.dp),
        Arrangement.SpaceBetween, Alignment.CenterVertically,
    ) {
        Text(name ?: "Opening…", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        if (name != null) RoundButton(Glyph.Close, "Remove $name", detach, size = 48.dp, look = RoundLook.Bare)
    }
}

/** Looks like the place to write, and opens it. */
@Composable
private fun AskField(hint: String, modifier: Modifier, type: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier.gives(source, 0.985f).background(Look.line.copy(alpha = 0.10f), RoundedCornerShape(32.dp))
            .clickable(source, null, role = Role.Button, onClick = type).semantics { contentDescription = "Type instead" }
            .heightIn(min = 64.dp).padding(horizontal = 22.dp),
        Alignment.CenterStart,
    ) { Text(hint, Modifier.clearAndSetSemantics {}, color = Look.quiet, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

@Composable
private fun Composer(state: ChatState, calls: ChatCalls, draft: String, setDraft: (String) -> Unit, attach: () -> Unit, close: () -> Unit) {
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val ready = draft.isNotBlank() && !state.busy && state.chosen != null
    fun send() {
        if (!ready) return
        calls.send(draft)
        setDraft("")
        close()
    }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.Bottom) {
        RoundButton(Glyph.Add, "Add a photo or file", attach, Modifier.padding(vertical = 8.dp), size = 48.dp, look = RoundLook.Bare)
        WritingLine(
            draft, setDraft, "Message", Modifier.weight(1f), showLabel = false, hint = "Ask me anything", focus = focus,
            keyboard = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
            actions = KeyboardActions(onSend = { send() }),
        )
        if (draft.isBlank()) RoundButton(Glyph.Close, "Stop typing", close)
        else RoundButton(Glyph.Send, "Send", ::send, look = RoundLook.Filled, enabled = ready)
    }
}
