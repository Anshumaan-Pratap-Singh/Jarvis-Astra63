package dev.jarvis.astra63.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.ChatEntry
import dev.jarvis.astra63.core.ComputerModels
import dev.jarvis.astra63.core.GemmaE4B
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.core.images.LargeImageModels
import dev.jarvis.astra63.core.link.PairedPhone
import dev.jarvis.astra63.core.notes.ago
import dev.jarvis.astra63.core.notes.answeredWith
import dev.jarvis.astra63.core.notes.brief
import dev.jarvis.astra63.core.notes.nameOf
import dev.jarvis.astra63.core.notes.turnedOut
import dev.jarvis.astra63.core.speaking.ChosenVoice
import dev.jarvis.astra63.core.speaking.Feeling
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.readPicture
import dev.jarvis.astra63.desktop.Jarvis.Companion.onPc
import dev.jarvis.astra63.look.Choice
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.High
import dev.jarvis.astra63.look.JarvisTheme
import dev.jarvis.astra63.look.Label
import dev.jarvis.astra63.look.Living
import dev.jarvis.astra63.look.LivingPicture
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.LookCalls
import dev.jarvis.astra63.look.LookingBack
import dev.jarvis.astra63.look.Opening
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.ProgressPlate
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.Word
import dev.jarvis.astra63.look.WritingPlate
import dev.jarvis.astra63.look.bytesName
import dev.jarvis.astra63.look.edges
import dev.jarvis.astra63.look.his
import dev.jarvis.astra63.look.lastOf
import dev.jarvis.astra63.look.rememberLife
import dev.jarvis.astra63.visual.Drawn
import dev.jarvis.astra63.visual.PictureView
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.delay

/** The places on the right of him. */
internal enum class Place(val title: String) { Chat("Chat"), Models("Models"), Images("Images"), Voice("Voice"), Phone("Your phone"), Memories("Memories") }

/** The whole window. He is on the left with the wind round him, and what the owner reads and writes is on the right. */
@Composable
internal fun Screen(jarvis: Jarvis, phones: Phones, stage: Stage?, choose: () -> Unit, copy: (String) -> Unit, first: Place? = null) {
    val state by jarvis.state.collectAsState()
    val linked by phones.state.collectAsState()
    val looks by jarvis.looks.now.collectAsState()
    val talk by jarvis.talking.state.collectAsState()
    val paints by jarvis.painting.state.collectAsState()
    var place by remember { mutableStateOf(first ?: if (state.installed.isEmpty() && state.entries.isEmpty()) Place.Models else Place.Chat) }
    JarvisTheme(his = looks.his()) {
        Box(Modifier.fillMaxSize().drawBehind { drawRect(Brush.verticalGradient(listOf(Persona.room.far, Persona.room.far))) }.then(if (stage == null) Modifier else with(stage) { Modifier.watched() })) {
            if (stage != null) Him(stage, state, talk, looks)
            Row(Modifier.fillMaxSize()) {
                Left(jarvis, state, talk, linked, paints, stage, Modifier.weight(1f).fillMaxHeight())
                Column(Modifier.weight(1.08f).widthIn(max = 720.dp).fillMaxHeight().padding(top = 20.dp, end = 24.dp, bottom = 20.dp), Arrangement.spacedBy(12.dp)) {
                    Choice(Place.entries, place, { it.title }, { place = it })
                    val still = Look.still
                    AnimatedContent(
                        place, Modifier.weight(1f).fillMaxWidth(), label = "place",
                        transitionSpec = {
                            if (still) fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                            else (slideInVertically(tween(460, 60, Look.easeOut)) { it / 14 } + fadeIn(tween(260, 60))) togetherWith (slideOutVertically(tween(180, easing = Look.easeOut)) { -it / 28 } + fadeOut(tween(140)))
                        },
                    ) { now ->
                        when (now) {
                            Place.Chat -> Chat(jarvis, state, talk, choose) { place = it }
                            Place.Models -> Models(jarvis, state)
                            Place.Images -> ImagesPlace(jarvis.painting, paints, state)
                            Place.Voice -> VoicePlace(jarvis.talking, talk, state.notice)
                            Place.Phone -> PhonePlace(jarvis, phones, linked, copy, hasModel = state.installed.isNotEmpty())
                            Place.Memories -> Memories(jarvis, state)
                        }
                    }
                }
            }
        }
    }
}

/** What he does, and the picture of him behind everything. */
@Composable
private fun Him(stage: Stage, state: PcState, talk: TalkState, looks: Map<String, dev.jarvis.astra63.look.HisLook>) {
    val room = Look.room
    val still = Look.still
    LaunchedEffect(stage, room) { stage.show(room) }
    LaunchedEffect(stage, looks) { stage.looks(looks) }
    LaunchedEffect(stage, still) { stage.still(still) }
    LaunchedEffect(stage, state.form) { stage.form(state.form?.cloud) }
    val thinks = state.busy && !state.finishes && state.partial.isEmpty() || state.brain is BrainState.Loading
    val pose = if ((state.spoken ?: 0) > 0) "speak" else if (state.brain is BrainState.Loading) "load" else if (thinks) "think" else if (talk.listening) "hear" else "idle"
    val mood = when {
        state.brain is BrainState.Failed -> Feeling.Sad
        state.busy && !thinks -> Feeling.Happy
        else -> Feeling.Calm
    }
    LaunchedEffect(stage, pose, mood) { stage.pose(pose, mood.ordinal) }
    stage.Picture(Modifier.fillMaxSize())
}

@Composable
private fun Left(jarvis: Jarvis, state: PcState, talk: TalkState, linked: PhonesState, paints: PaintingState, stage: Stage?, modifier: Modifier) = Column(modifier.padding(horizontal = 24.dp, vertical = 20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    val density = LocalDensity.current.density
    var window by remember { mutableStateOf(0f) }
    LaunchedEffect(stage, jarvis) { if (stage != null) jarvis.moves.collect(stage::perform) }
    Spacer(
        Modifier.weight(1f).fillMaxWidth().onGloballyPositioned {
            var root = it
            while (true) root = root.parentLayoutCoordinates ?: break
            window = root.size.width / density
            val at = it.positionInRoot()
            val wide = it.size.width / density
            val high = it.size.height / density
            val top = at.y / density
            stage?.area(top + high * 0.52f, minOf(wide * 0.86f, high * 0.84f) / 2, top + high + 10, at.x / density + wide / 2 - window / 2)
        },
    )
    val name = MaterialTheme.typography.displayMedium
    Text(Persona.NAME, Modifier.semantics { heading() }, Look.line, style = name)
    Box(Modifier.padding(top = 4.dp, bottom = 16.dp).height(28.dp), Alignment.Center) { Text(doing(state, talk, linked, paints), Modifier.semantics { liveRegion = LiveRegionMode.Polite }, Look.quiet, style = MaterialTheme.typography.bodyMedium, maxLines = 1) }
    // A PC has no voice of its own that would do.
    Choice(ChosenVoice.entries - ChosenVoice.System, state.speaks, { it.name }, jarvis::choose, Modifier.widthIn(max = 420.dp))
}

/** What is going on, in one line. */
private fun doing(state: PcState, talk: TalkState, linked: PhonesState, paints: PaintingState): String = when {
    paints.busy -> if (state.busy) "Painting" else "Painting for your phone"
    linked.working > 0 && !state.busy -> "Answering your phone"
    state.reading != null -> "Reading part ${state.reading.first} of ${state.reading.second}"
    (state.spoken ?: 0) > 0 -> "Speaking"
    state.finishes -> "Answering"
    state.busy && state.partial.isEmpty() && state.picture == null -> "Thinking"
    state.busy -> if (state.picture != null) "Drawing" else "Answering"
    state.brain is BrainState.Loading -> "Loading ${state.brain.model.name}"
    state.brain is BrainState.Failed -> "Something went wrong"
    state.coming != null -> "Downloading ${state.coming.model.name}"
    talk.coming != null -> "Downloading: ${talk.coming.title}"
    paints.coming != null -> "Downloading: images"
    talk.listening -> "Listening"
    state.brain is BrainState.Ready -> "${state.brain.model.name} on the ${if (state.brain.backend == "GPU") "graphics card" else "processor"}"
    state.installed.isEmpty() -> "I need a language model first"
    else -> "Ready"
}

// ---- The chat ----

@Composable
private fun Chat(jarvis: Jarvis, state: PcState, talk: TalkState, choose: () -> Unit, go: (Place) -> Unit) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
    val list = rememberLazyListState()
    val pictures = remember { HashMap<String, Picture?>() }
    val now = state.request != null
    val count = state.entries.size + if (now) 1 else 0
    LaunchedEffect(count) { if (count > 0) list.scrollToItem(0) }
    // The newest is at the bottom and stays there while it grows, unless the owner has scrolled up to read.
    if (count == 0) Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal = Look.inset), Arrangement.Center) {
        Text(if (state.installed.isEmpty()) "Let’s get you a language model." else "What’s on your mind?", color = Look.line, style = MaterialTheme.typography.displaySmall)
        Quiet(
            if (state.installed.isEmpty()) "It runs on this PC, and nothing you say leaves it." else "Ask me anything, hand me a photo or a PDF, or say “draw” and I’ll show you.",
            Modifier.padding(top = 10.dp, bottom = 18.dp), MaterialTheme.typography.bodyLarge,
        )
        if (state.installed.isEmpty()) Plate("Choose a model", { go(Place.Models) }, stuff = Stuff.Solid)
    } else LazyColumn(
        Modifier.weight(1f).fillMaxWidth().edges({ list.canScrollForward }, { list.canScrollBackward }), list, reverseLayout = true,
        verticalArrangement = Arrangement.spacedBy(28.dp), contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 26.dp),
    ) {
        if (now) item("now") { Turn(state.request.orEmpty(), state.partial, state.picture, null, newest = true, writing = true) }
        items(state.entries.asReversed(), { it.id }) { entry ->
            val picture = entry.picture?.let { source -> pictures.getOrPut(source) { Drawn.of(source) ?: readPicture(source) } }
            Turn(entry.request, entry.reply, picture, entry, newest = !now && entry === state.entries.last(), writing = false)
        }
    }
    Opening(state.notice != null) {
        val said = lastOf(state.notice).orEmpty()
        ReadingPlate { Row(verticalAlignment = Alignment.CenterVertically) {
            Text(said, Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, Look.line, style = MaterialTheme.typography.bodyMedium)
            Word("Close", { jarvis.tell(null) }, tall = 40.dp)
        } }
    }
    Opening(state.attached != null) {
        val attached = lastOf(state.attached)
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Label(attached?.name.orEmpty(), Modifier.weight(1f, fill = false))
            Word("Take away", jarvis::detach, tall = 40.dp)
        }
    }
    Composer(jarvis, state, talk, choose) { go(Place.Voice) }
}

@Composable
private fun Turn(request: String, reply: String, picture: Picture?, entry: ChatEntry?, newest: Boolean, writing: Boolean) = Column(Modifier.fillMaxWidth().padding(horizontal = Look.inset), Arrangement.spacedBy(10.dp)) {
    SelectionContainer { Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(request, color = Look.palette.second, style = MaterialTheme.typography.titleMedium)
        // What was just said is larger, and becomes one of the lines above when the next thing is said.
        if (reply.isNotBlank()) Text(reply.onPc(), color = Look.line, style = if (newest && reply.length < 420) MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Light) else MaterialTheme.typography.bodyLarge)
    } }
    if (picture != null) PictureView(picture, Modifier.widthIn(max = 560.dp).padding(top = 4.dp), writing)
    if (entry != null && newest) Quiet(listOfNotNull(DateFormat.getTimeInstance(DateFormat.SHORT, Locale.UK).format(Date(entry.atMs)), entry.model).joinToString(", "), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Composer(jarvis: Jarvis, state: PcState, talk: TalkState, choose: () -> Unit, voice: () -> Unit) {
    var text by remember { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    val ready = state.brain is BrainState.Ready || state.brain is BrainState.Loading
    fun send() {
        if (text.isBlank() || state.busy && !state.finishes || !ready) return
        jarvis.send(text)
        text = ""
    }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(verticalArrangement = Arrangement.spacedBy(Look.gap)) {
        // Round the field and not in it, because only what is outside it hears of a key before the field does.
        Box(
            Modifier.onPreviewKeyEvent {
                // Enter asks, and with Shift it begins a new line.
                (it.key == Key.Enter || it.key == Key.NumPadEnter) && !it.isShiftPressed && (it.type != KeyEventType.KeyDown || true.also { _ -> send() })
            },
        ) {
            WritingPlate(
                text, { text = it }, "What to ask",
                hint = if (talk.listening) talk.heard.ifEmpty { "Listening" } else "Ask ${Persona.NAME}", tall = High, focus = focus,
            )
        }
        Plates {
            Plate(if (state.attaching) "Opening" else "Add a file", choose, enabled = !state.attaching)
            if (state.entries.isNotEmpty() && !state.busy) Plate("Clear chat", jarvis::clear)
            if (talk.microphone) Plate("Stop listening", { jarvis.talking.microphone(false) }, stuff = Stuff.Live)
            else Plate("Talk", { if (Sense.Hearing in talk.here) jarvis.talking.microphone(true) else voice() }, enabled = ready)
            if (state.busy && (text.isBlank() || !state.finishes)) Plate("Stop", jarvis::stop, stuff = Stuff.Live) else Plate("Ask", ::send, stuff = Stuff.Solid, enabled = text.isNotBlank() && ready)
        }
    }
}

// ---- The other places ----

/** A place with a living picture and a sentence at the top. */
@Composable
private fun Reading(title: String, about: String, picture: Living, content: @Composable ColumnScope.() -> Unit) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize().edges({ scroll.value > 0 }, { scroll.canScrollForward }).verticalScroll(scroll).padding(bottom = 24.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = Look.inset, vertical = 14.dp), Arrangement.spacedBy(22.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, Modifier.semantics { heading() }, Look.line, style = MaterialTheme.typography.displaySmall)
                Quiet(about, Modifier.padding(top = 8.dp), MaterialTheme.typography.bodyLarge)
            }
            LivingPicture(picture, rememberLife(), Modifier.size(132.dp))
        }
        content()
    }
}

@Composable
private fun Models(jarvis: Jarvis, state: PcState) = Reading("Models", "Everything that I think with runs on this PC. The larger ones answer better.", Living.Models) {
    var asks by remember { mutableStateOf<LocalModel?>(null) }
    (state.brain as? BrainState.Failed)?.let { ReadingPlate { Text(it.message.onPc(), color = Look.line, style = MaterialTheme.typography.bodyMedium) } }
    if (state.notice != null) ReadingPlate { Text(state.notice, color = Look.line, style = MaterialTheme.typography.bodyMedium) }
    // The best one for a PC comes first.
    for (model in ComputerModels.sortedByDescending { it.file.bytes }) ReadingPlate {
        val here = model in state.installed
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Heading(model.name, style = MaterialTheme.typography.titleLarge)
                Quiet(listOfNotNull(aboutOnPc(model), "sees photos".takeIf { model.sees }, bytesName(model.file.bytes)).joinToString(", "))
            }
            if (here && model == state.chosen) Label("In use", stuff = Stuff.Solid)
        }
        if (here && model == state.chosen) {
            var place by remember(model) { mutableStateOf(jarvis.worksOn(model)) }
            if (!model.chipOnly) Choice(WorksOn.entries, place, ::placeName, { place = it; jarvis.workOn(model, it) }, Modifier.padding(vertical = 12.dp))
            Quiet(
                when ((state.brain as? BrainState.Ready)?.backend) {
                    "GPU" -> "Working on the graphics card now."
                    "CPU" -> if (jarvis.wroteNonsense(model)) "This model writes nonsense on your graphics card, so it works on the processor now. That is slower. A smaller model may do well on the card."
                    else "Working on the processor now, with the PC’s own memory."
                    else -> if (model.chipOnly) "Works only on the graphics card." else "What it works on. Automatic picks what suits this model."
                },
            )
        }
        val coming = state.coming?.takeIf { it.model == model }
        when {
            coming != null -> {
                ProgressPlate(
                    if (coming.checking) "Checking" else "${bytesName(coming.bytes)} of ${bytesName(model.file.bytes)}", "${coming.bytes * 100 / model.file.bytes}%", (coming.bytes.toDouble() / model.file.bytes).toFloat(),
                )
                Plate("Pause", jarvis::pause, Modifier.fillMaxWidth(), enabled = !coming.checking)
            }
            asks == model -> Plates {
                Plate("Keep it", { asks = null })
                Plate("Yes, remove it", { asks = null; jarvis.remove(model) }, stuff = Stuff.Solid)
            }
            here -> Plates {
                if (model != state.chosen || state.brain is BrainState.Failed) Plate("Use this one", { jarvis.choose(model) }, stuff = Stuff.Solid)
                Plate("Remove", { asks = model }, enabled = !state.busy)
            }
            else -> Plate(if (jarvis.begun(model) > 0) "Go on downloading" else "Download", { jarvis.get(model) }, Modifier.fillMaxWidth(), if (model == GemmaE4B) Stuff.Solid else Stuff.Soft, state.coming == null)
        }
    }
}

private fun placeName(place: WorksOn) = when (place) {
    WorksOn.Automatic -> "Automatic"
    WorksOn.Processor -> "Processor"
    WorksOn.Chip -> "Graphics card"
}

private fun aboutOnPc(model: LocalModel) = when (model) {
    GemmaE4B -> "Good answers, and the safe choice for a card with 8 GB"
    else -> model.summary
}

@Composable
private fun ImagesPlace(painting: Painting, state: PaintingState, all: PcState) = Reading("Images", "Ask for an image of anything, and I’ll paint it on this PC. Your phone gets its images from here too while it’s connected.", Living.Models) {
    var asks by remember { mutableStateOf(false) }
    if (all.notice != null) ReadingPlate { Text(all.notice, color = Look.line, style = MaterialTheme.typography.bodyMedium) }
    if (state.card == "") ReadingPlate { Text(Painting.NO_CARD, color = Look.line, style = MaterialTheme.typography.bodyMedium) }
    ReadingPlate {
        val bytes = LargeImageModels.totalBytes
        Heading(LargeImageModels.NAME, style = MaterialTheme.typography.titleLarge)
        Quiet("Photos, paintings and drawings, also with words in them, ${bytesName(bytes)}", Modifier.padding(bottom = 12.dp))
        if (state.here) {
            Choice(Finish.entries, state.finish, { it.title }, painting::finish)
            Quiet(
                listOfNotNull(
                    if (state.finish == Finish.Best) "Larger, with more detail." else "Smaller and in half the steps, so it takes a fraction of the time.",
                    state.seconds?.let { "The last image took $it seconds." }, state.card?.ifEmpty { null }?.let { "I paint on the $it." },
                ).joinToString(" "),
                Modifier.padding(vertical = 12.dp),
            )
        }
        when {
            state.coming != null -> {
                ProgressPlate(if (state.checking) "Checking" else "${bytesName(state.coming)} of ${bytesName(bytes)}", "${state.coming * 100 / bytes}%", (state.coming.toDouble() / bytes).toFloat())
                Plate("Pause", painting::pause, Modifier.fillMaxWidth(), enabled = !state.checking)
            }
            asks -> Plates {
                Plate("Keep it", { asks = false })
                Plate("Yes, remove it", { asks = false; painting.remove() }, stuff = Stuff.Solid)
            }
            state.here -> Plate("Remove", { asks = true }, Modifier.fillMaxWidth(), enabled = !state.busy)
            else -> Plate(if (painting.begun() > 0) "Go on downloading" else "Download", { painting.get() }, Modifier.fillMaxWidth(), Stuff.Solid)
        }
    }
    if (state.here) Quiet("In the chat, say “Make me an image of a lighthouse in a storm”, and then “make it night”. If I think on the graphics card, I leave it while I paint and load again after that.", Modifier.padding(horizontal = Look.inset, vertical = 8.dp))
    Quiet(
        "By downloading it you accept the FLUX Kommunity License: free for yourself, and for businesses with less than US$5 million a year. Its text is at huggingface.co/black-forest-labs/flux-3-image-klein. ${LargeImageModels.NOTICE} leejet made the model smaller.",
        Modifier.padding(horizontal = Look.inset, vertical = 8.dp), MaterialTheme.typography.bodySmall,
    )
}

private val SPEEDS = listOf("Slower" to 0.85f, "Normal" to 1f, "Faster" to 1.2f)

@Composable
private fun VoicePlace(talking: Talking, talk: TalkState, notice: String?) = Reading("Voice", "I can say my answers aloud, and you can talk to me. All of it happens on this PC, and no sound is ever kept.", Living.Earlier) {
    var asks by remember { mutableStateOf<Sense?>(null) }
    for (says in listOfNotNull(talk.problem, notice)) ReadingPlate { Text(says, color = Look.line, style = MaterialTheme.typography.bodyMedium) }
    for (sense in Sense.entries) ReadingPlate {
        val here = sense in talk.here
        Heading(sense.title, style = MaterialTheme.typography.titleLarge)
        Quiet("${sense.about}, ${bytesName(sense.bytes)}")
        if (here && sense == Sense.Voices) {
            Choice(listOf(true, false), talk.speaks, { if (it) "Speak my answers" else "Only write" }, talking::speak, Modifier.padding(top = 12.dp))
            Choice(SPEEDS, SPEEDS.minBy { abs(it.second - talk.speed) }, { it.first }, { talking.speed(it.second) }, Modifier.padding(vertical = 12.dp))
        }
        if (here && sense == Sense.Hearing) Quiet("Click “Talk” in the chat and just speak. The microphone is off while I answer, while the window is minimised, and until you click it after each start.", Modifier.padding(vertical = 12.dp))
        when {
            talk.coming == sense -> {
                ProgressPlate(if (talk.checking) "Checking" else "${bytesName(talk.bytes)} of ${bytesName(sense.bytes)}", "${talk.bytes * 100 / sense.bytes}%", (talk.bytes.toDouble() / sense.bytes).toFloat())
                Plate("Pause", talking::pause, Modifier.fillMaxWidth(), enabled = !talk.checking)
            }
            asks == sense -> Plates {
                Plate("Keep it", { asks = null })
                Plate("Yes, remove it", { asks = null; talking.remove(sense) }, stuff = Stuff.Solid)
            }
            here -> Plate("Remove", { asks = sense }, Modifier.fillMaxWidth())
            // The other two are of no use without this.
            sense > Sense.Hearing && Sense.Hearing !in talk.here -> Quiet("Download my hearing first.", Modifier.padding(top = 12.dp))
            else -> Plate(if (talking.begun(sense) > 0) "Go on downloading" else "Download", { talking.get(sense) }, Modifier.fillMaxWidth(), if (sense <= Sense.Hearing) Stuff.Solid else Stuff.Soft, talk.coming == null)
        }
    }
}

@Composable
private fun PhonePlace(jarvis: Jarvis, phones: Phones, state: PhonesState, copy: (String) -> Unit, hasModel: Boolean) = Reading(
    "Your phone", "While Saraswati is open here, your phone thinks with this PC’s language model and gets its images from here, from anywhere. When it can’t reach the PC, it uses its own.", Living.Earlier,
) {
    val code = lastOf(state.code)
    Opening(state.code != null) {
        ReadingPlate {
            Heading("Show this to Saraswati on your phone", style = MaterialTheme.typography.titleLarge)
            Quiet("There, open Settings and choose “Your PC”. The code is good for ten minutes and for one phone.")
            Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), Alignment.Center) { if (code != null) Qr(code, Look.palette.ground, Modifier.widthIn(max = 340.dp)) }
            Plates {
                Plate("Copy the code", { code?.let(copy) })
                Plate("Cancel", phones::uninvite)
            }
        }
    }
    if (state.code == null) Plate(
        if (state.opening) "Getting on the network" else if (state.phones.isEmpty()) "Connect your phone" else "Connect another phone", phones::invite, Modifier.fillMaxWidth(),
        if (state.phones.isEmpty()) Stuff.Solid else Stuff.Soft, !state.opening, tall = High,
    )
    state.problem?.let { ReadingPlate { Text(it, color = Look.line, style = MaterialTheme.typography.bodyMedium) } }
    if (!hasModel) ReadingPlate { Text("This PC has no language model yet, so your phone keeps using its own until you download one under Models.", color = Look.line, style = MaterialTheme.typography.bodyMedium) }
    val one by jarvis.oneMemory.state.collectAsState()
    if (state.phones.isNotEmpty()) ReadingPlate { Text(one.says(), color = Look.line, style = MaterialTheme.typography.bodyMedium) }
    var asks by remember { mutableStateOf<PairedPhone?>(null) }
    for (phone in state.phones) ReadingPlate {
        Heading(phone.name, style = MaterialTheme.typography.titleLarge)
        Quiet("Connected since ${DateFormat.getDateInstance(DateFormat.LONG, Locale.UK).format(Date(phone.sinceMs))}")
        if (asks == phone) Plates {
            Plate("Keep it", { asks = null })
            Plate("Yes, remove it", { asks = null; phones.remove(phone) }, stuff = Stuff.Solid)
        } else Plate("Remove this phone", { asks = phone }, Modifier.fillMaxWidth())
    }
    Quiet(
        "Your phone can only ask questions here, have images made and share what I remember. It can’t open, see or change anything else on this PC. What is sent is encrypted from the phone to the PC, and helper servers only see that the two are talking.",
        Modifier.padding(horizontal = Look.inset, vertical = 8.dp),
    )
}

/** What he remembers and the owner's notes: to look back on, to search, and to change. */
@Composable
private fun Memories(jarvis: Jarvis, state: PcState) {
    LaunchedEffect(jarvis) { jarvis.showMemories() }
    val one by jarvis.oneMemory.state.collectAsState()
    val nothing = state.memories.isNullOrEmpty() && state.notes.isEmpty()
    var looks by remember { mutableStateOf(false) }
    var query by remember { mutableStateOf("") }
    var near by remember { mutableStateOf(emptySet<String>()) }
    var written by remember { mutableStateOf<String?>(null) }
    // What was opened from somewhere else stands first.
    var first by remember { mutableStateOf<String?>(null) }
    // Deleting reaches the phone too, so it takes a second click.
    var asks by remember { mutableStateOf<String?>(null) }
    var changing by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(query) {
        near = emptySet()
        if (query.isNotBlank()) {
            delay(150) // Wait for a pause in typing.
            near = jarvis.near(query)
        }
    }
    val words = query.trim().split(Regex("\\s+"))
    fun fits(id: String, text: String) = query.isBlank() || id in near || words.all { text.contains(it, ignoreCase = true) }

    @Composable
    fun row(id: String, title: String?, text: String, word: String, full: String, save: (String) -> Unit, go: () -> Unit) = ReadingPlate {
        if (title != null) Heading(title, style = MaterialTheme.typography.titleLarge)
        val now = changing?.takeIf { it.first == id }
        if (now != null) {
            WritingPlate(now.second, { changing = id to it }, "Words", maxLines = 14)
            Plates {
                Plate("Cancel", { changing = null })
                Plate("Save", { save(now.second) }, stuff = Stuff.Live, enabled = now.second.isNotBlank() && now.second != full)
            }
            return@ReadingPlate
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            SelectionContainer(Modifier.weight(1f)) { Text(text, color = Look.line, style = MaterialTheme.typography.bodyLarge) }
            if (asks != id) {
                if (full.length <= LONGEST_CHANGED) Word("Change", { changing = id to full }, tall = 44.dp)
                Word(word, { asks = id }, tall = 44.dp)
            }
        }
        val linked = state.map.links.mapNotNull { (a, b) -> if (a == id) b else a.takeIf { b == id } }.toSet()
        if (linked.isNotEmpty()) Quiet("Linked to " + state.map.notes.filter { it.id in linked }.joinToString("; ") { "“${brief(nameOf(it), 60)}”" }, style = MaterialTheme.typography.bodySmall)
        if (asks == id) Plates {
            Plate("Keep it", { asks = null })
            Plate(if (one.on) "$word it here and on your phone" else "$word it", { asks = null; go() }, stuff = Stuff.Solid)
        }
    }
    Reading("Memories", if (nothing) "Tell me something about yourself, or say “remember” or “note this”, and I’ll keep it." else "What I remember about you, and your notes. ${one.says()}", Living.Memories) {
        if (state.notice != null) ReadingPlate { Text(state.notice, color = Look.line, style = MaterialTheme.typography.bodyMedium) }
        val writes = written
        if (writes != null) {
            WritingPlate(writes, { written = it }, "What do you want to keep?", maxLines = 14)
            Plates {
                Plate("Cancel", { written = null })
                Plate("Save note", { jarvis.note(writes) { written = null } }, stuff = Stuff.Live, enabled = writes.isNotBlank())
            }
        } else Plates {
            Plate("Write a note", { written = "" }, stuff = Stuff.Solid)
            if (!nothing) Plate(if (looks) "Show the list" else "Look back", { looks = !looks; first = null })
        }
        if (nothing) return@Reading
        if (looks) {
            state.back?.let {
                LookingBack(
                    it, LookCalls({ note -> first = note.id; query = ""; looks = false }, jarvis::another, jarvis::link, { note, words -> jarvis.change(note, answeredWith(note.text, words)) }, { note, words -> jarvis.change(note, turnedOut(note.text, words)) }, jarvis::fine),
                )
            }
            return@Reading
        }
        WritingPlate(query, { query = it; first = null }, "Search your memories and notes", singleLine = true)
        val facts = state.memories.orEmpty().filter { fits(it.id, it.text) }.sortedByDescending { it.updatedAtMs }
        val notes = state.notes.filter { fits(it.id, "${it.title.orEmpty()} ${it.text}") }.sortedByDescending { it.updatedAtMs }
        val rows = facts.map { fact ->
            fact.id to @Composable { row(fact.id, null, fact.text, "Forget", fact.text, { jarvis.change(fact, it) { changing = null } }) { jarvis.forget(fact) } }
        } + notes.map { note ->
            note.id to @Composable {
                row(note.id, note.title ?: "Note, ${ago(note.createdAtMs)}", if (note.text.length > LONGEST_SHOWN) note.text.take(LONGEST_SHOWN) + "…" else note.text, "Delete", note.text, { jarvis.change(note, it) { changing = null } }) { jarvis.delete(note) }
            }
        }
        if (rows.isEmpty()) ReadingPlate { Quiet("No matches.") }
        for ((id, draw) in rows.sortedByDescending { it.first == first }.take(MOST_ROWS)) key(id) { draw() }
        if (rows.size > MOST_ROWS) ReadingPlate { Quiet("Search to see the other ${rows.size - MOST_ROWS}.") }
    }
}

/** More at once would make the page slow. */
private const val MOST_ROWS = 200
private const val LONGEST_CHANGED = 20_000
private const val LONGEST_SHOWN = 1_200
