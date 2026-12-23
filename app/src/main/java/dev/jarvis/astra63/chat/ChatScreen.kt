package dev.jarvis.astra63.chat

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.widget.Button
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.core.speaking.isHymn
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.Wish
import dev.jarvis.astra63.core.visual.pictureWish
import dev.jarvis.astra63.core.visual.readPicture
import dev.jarvis.astra63.look.Behind
import dev.jarvis.astra63.look.ChoicePlate
import dev.jarvis.astra63.look.HisPart
import dev.jarvis.astra63.look.HisPlace
import dev.jarvis.astra63.look.Label
import dev.jarvis.astra63.look.LocalHere
import dev.jarvis.astra63.look.LocalStage
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Mood
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Rising
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.rises
import dev.jarvis.astra63.opening.Opening
import dev.jarvis.astra63.visual.Drawn
import dev.jarvis.astra63.visual.Readout
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/** What the owner can do in front of the character. */
internal class ChatCalls(
    val send: (String) -> Unit = {},
    val stop: () -> Unit = {},
    val talk: () -> Unit = {},
    val mute: () -> Unit = {},
    val choose: (LocalModel) -> Unit = {},
    val tryAgain: () -> Unit = {},
    val stopAlerts: () -> Unit = {},
    val snoozeAlerts: () -> Unit = {},
    val dismissMissed: () -> Unit = {},
    val openModels: () -> Unit = {},
    val openMenu: () -> Unit = {},
    val become: (Persona) -> Unit = {},
    val attachPhoto: () -> Unit = {},
    val takePhoto: () -> Unit = {},
    val attachFile: () -> Unit = {},
    val detach: () -> Unit = {},
    /** The character should be himself again, and not what he turned into. */
    val comeBack: () -> Unit = {},
    /** How loud the microphone or his voice is right now, from 0 to 1. */
    val loudness: () -> Float = { 0f },
)

/**
 * Connects the main place to the phone.
 *
 * @param earlier Goes up each time the owner wants to see what was said before.
 */
@Composable
internal fun ChatRoute(
    state: ChatState,
    chat: ChatViewModel,
    become: (Persona) -> Unit,
    openModels: () -> Unit,
    openMenu: () -> Unit,
    openSettings: () -> Unit,
    earlier: Int = 0,
    wanted: Opening? = null,
    done: () -> Unit = {},
) {
    val stage = LocalStage.current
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
        choose = chat::choose, tryAgain = { state.chosen?.let(chat::choose) },
        stopAlerts = chat::stopAlerts, snoozeAlerts = chat::snoozeAlerts, dismissMissed = { if (state.tuning != null) chat.dismissTuning() else chat.dismissMissed() },
        openModels = openModels, openMenu = openMenu, become = become,
        attachPhoto = { launching { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) } },
        takePhoto = { launching { camera.launch(cameraFile(context)) } },
        attachFile = { launching { files.launch(FILE_TYPES) } },
        detach = chat::detach, comeBack = chat::comeBack, loudness = chat::loudness,
    )
    // Until the chat is open, nobody knows whether Jarvis can hear.
    LaunchedEffect(wanted, state.visible) { if (wanted == Opening.Talk && state.visible) { calls.talk(); done() } }
    val here = LocalHere.current
    // Touching him is the same as pressing the button.
    stage?.tapped = {
        if (here) when (state.now(false).main) {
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
    ChatScreen(state, calls, newest, pictureOf, typeNow = wanted == Opening.Type, typeStarted = done, earlierNow = earlier)
}

/**
 * The main place: the character himself, what the owner said on a plate, his answer in large words in the room, and the
 * plates under the thumb.
 *
 * @param picture The picture that belongs to the newest exchange.
 * @param pictureOf The picture saved with an earlier exchange.
 */
@Composable
internal fun ChatScreen(
    state: ChatState,
    calls: ChatCalls,
    picture: Picture? = null,
    pictureOf: (ChatEntry) -> Picture? = { null },
    choosing: Boolean = false,
    opensTyping: Boolean = false,
    typeNow: Boolean = false,
    typeStarted: () -> Unit = {},
    earlierNow: Int = 0,
) {
    val who = Look.who
    val stage = LocalStage.current
    var models by rememberSaveable { mutableStateOf(choosing) }
    var typing by rememberSaveable { mutableStateOf(opensTyping) }
    var draft by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(typeNow) {
        if (typeNow) {
            models = false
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
        // Coming back from another place doesn't make an old result new again.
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
    LaunchedEffect(stage, state.form) { stage?.form(state.form?.cloud) }
    val earlier = remember(state.entries, now.entry) { if (now.entry != null) state.entries.dropLast(1) else state.entries }
    val list = rememberLazyListState(earlier.size)
    val density = LocalDensity.current
    val page = remember {
        // About right from the first moment, so that he doesn't start in the wrong place.
        with(density) { PageState(list).also { it.index = earlier.size; it.top = 108.dp.roundToPx(); it.controls = 88.dp.roundToPx() } }
    }
    val asked = remember { earlierNow }
    LaunchedEffect(earlierNow) { if (earlierNow != asked) page.goBack() }
    HisPart(if (now.mood == Mood.Speaking && who == Persona.Brahma && isHymn(subject.orEmpty(), now.words)) "chant" else now.mood.pose, now.mood, aside = models || shown != null)

    Box(Modifier.fillMaxSize()) {
        Behind(models) {
            BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                val low = maxHeight < 420.dp * density.fontScale.coerceAtLeast(1f)
                val top: @Composable (Modifier) -> Unit = { modifier ->
                    Column(modifier.padding(top = 2.dp)) {
                        // With the keyboard open there is no room for more than what is being written about.
                        if (!low) Names(who, calls.become, Modifier.rises(0))
                        Standing(now, state, calls.openModels, Modifier.padding(start = Look.edge, end = Look.edge)) { models = true }
                    }
                }
                val exchanges: @Composable (Modifier) -> Unit = { modifier ->
                    ExchangePage(now, earlier, page, shown, { closed = true }, readout, writing, pictureOf, state.chosen?.name, modifier, morph)
                }
                val deck: @Composable () -> Unit = { TalkDeck(now, state, calls, who, typing, { typing = it }, draft) { draft = it } }
                if (maxWidth > maxHeight * 1.2f && maxHeight < 520.dp) Row(Modifier.fillMaxSize()) {
                    Column(Modifier.weight(1f).fillMaxHeight()) {
                        top(Modifier)
                        HisPlace(Modifier.fillMaxWidth().weight(1f).padding(bottom = 8.dp)) { wide, high -> minOf(wide * 0.45f, high / 2) }
                    }
                    Column(Modifier.weight(1.2f).fillMaxHeight()) {
                        exchanges(Modifier.weight(1f))
                        deck()
                    }
                } else {
                    // He has the room that the words leave. They can shrink him to a third of it, and a picture to a sixth.
                    val room = (maxHeight - with(density) { (page.top + page.controls).toDp() }).coerceAtLeast(0.dp)
                    val words = with(density) { page.text.toDp() }
                    val target = when {
                        room < 230.dp || morph.away -> 0.dp
                        page.back -> room * 0.17f
                        shown != null -> (room - words).coerceIn(room * 0.17f, room * 0.27f).coerceAtMost(210.dp)
                        else -> (room - words).coerceIn(room * 0.36f, room * 0.78f)
                    }
                    val height = animateDpAsState(target, tween(620, easing = Look.easeOut), label = "face")
                    Column(Modifier.widthIn(max = 640.dp).fillMaxSize().align(Alignment.TopCenter)) {
                        top(Modifier.onSizeChanged { page.top = it.height })
                        // Only measured again while it changes, not composed again, which would cost far more for each frame.
                        HisPlace(Modifier.fillMaxWidth().layout { room, limits ->
                            val tall = height.value.roundToPx()
                            val placed = room.measure(limits.copy(minHeight = tall, maxHeight = tall))
                            layout(placed.width, tall) { placed.place(0, 0) }
                        }) { wide, high -> minOf(wide * 0.46f, high / 2) }
                        exchanges(Modifier.weight(1f))
                        Box(Modifier.onSizeChanged { page.controls = it.height }) { deck() }
                    }
                }
            }
        }
        Rising(models, "Models", { models = false }) {
            for (model in state.installed) ChoicePlate(model.name, model == state.chosen, { models = false; calls.choose(model) }, model.summary)
            Plate("Download or test models", { models = false; calls.openModels() }, Modifier.fillMaxWidth())
        }
    }
    BackHandler(typing && !models) { typing = false }
}

/** How long the screen shows the way a request ended. */
private const val RESULT_MS = 7_000L

/** Under his name: what he is doing, and the model that he thinks with. */
@Composable
private fun Standing(now: Now, state: ChatState, openModels: () -> Unit, modifier: Modifier, choose: () -> Unit) = Row(
    modifier.heightIn(min = 48.dp).rises(2), Arrangement.spacedBy(Look.gap), Alignment.CenterVertically,
) {
    val alive = now.main != Main.Begin && (now.mood == Mood.Listening || now.mood == Mood.Speaking || now.mood == Mood.Ringing)
    Label(now.standing, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, if (alive) Stuff.Live else Stuff.Solid)
    val name = state.chosen?.name ?: if (state.visible) "No model yet" else return@Row
    // With very large letters there is only room for one of them, and what he is doing matters more.
    if (LocalDensity.current.fontScale > 1.45f && now.standing.length > 12) return@Row
    val touch = remember { MutableInteractionSource() }
    Box(
        Modifier.clickable(touch, null, role = Role.Button) { if (state.installed.isEmpty()) openModels() else choose() }
            .semantics { contentDescription = if (state.chosen == null) "Download a model" else "Model: $name. Change model" }.heightIn(min = 48.dp).widthIn(min = 48.dp),
        Alignment.CenterStart,
    ) { Label(name, touch = touch) }
}
