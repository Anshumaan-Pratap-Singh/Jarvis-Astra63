package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.ChatEntry
import dev.jarvis.astra63.chat.HistoryFile
import dev.jarvis.astra63.chat.LiteRtBrain
import dev.jarvis.astra63.core.ComputerModels
import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.Gemma26B
import dev.jarvis.astra63.core.GemmaE4B
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.notes.LinkedNotes
import dev.jarvis.astra63.core.notes.asks
import dev.jarvis.astra63.core.notes.LookBack
import dev.jarvis.astra63.core.notes.Seen
import dev.jarvis.astra63.core.notes.lookBack
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Assistant
import dev.jarvis.astra63.core.hearing.Corrections
import dev.jarvis.astra63.core.hearing.OwnNames
import dev.jarvis.astra63.core.speaking.Sayings
import dev.jarvis.astra63.core.chat.Attached
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Progress
import dev.jarvis.astra63.core.chat.debateInShort
import dev.jarvis.astra63.core.looks.Looks
import dev.jarvis.astra63.core.memory.Personal
import dev.jarvis.astra63.core.memory.learnable
import dev.jarvis.astra63.core.memory.mayBePersonal
import dev.jarvis.astra63.core.speaking.ChosenVoice
import dev.jarvis.astra63.core.speaking.Move
import dev.jarvis.astra63.core.things.Cloud
import dev.jarvis.astra63.core.visual.Paintings
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.madeIn
import dev.jarvis.astra63.droid.content.Context
import dev.jarvis.astra63.memory.openMemory
import dev.jarvis.astra63.memory.openNotes
import dev.jarvis.astra63.visual.Drawn
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A model on its way here, with how much of it has arrived, or being checked. */
internal data class Coming(val model: LocalModel, val bytes: Long, val checking: Boolean = false)

internal data class PcState(
    val entries: List<ChatEntry> = emptyList(),
    val installed: List<LocalModel> = emptyList(),
    val chosen: LocalModel? = null,
    val brain: BrainState = BrainState.Unloaded,
    val coming: Coming? = null,
    /** The voice that he speaks with. */
    val speaks: ChosenVoice = ChosenVoice.Iris,
    /** The request being answered. */
    val request: String? = null,
    val partial: String = "",
    val picture: Picture? = null,
    val form: Shaped? = null,
    val reading: Pair<Int, Int>? = null,
    val attached: Attached? = null,
    val attaching: Boolean = false,
    val busy: Boolean = false,
    val outcome: Outcome? = null,
    val notice: String? = null,
    val memories: List<Memory>? = null,
    val notes: List<Note> = emptyList(),
    /** Those and the memories, with their links and topics. */
    val map: NoteMap = NoteMap(),
    /** What is worth another look among them. */
    val back: LookBack? = null,
    /** How many characters of the reply he has said aloud, or null when he only writes. */
    val spoken: Int? = null,
) {
    /** The reply is written, and he is still saying it. */
    val finishes get() = busy && request == null
}

/** Something that the character has turned into: what it is called, and all its dots. */
internal class Shaped(val name: String, val cloud: Cloud)

/**
 * Jarvis on a PC. He only ever opens what the owner hands him and what is in his own [folder]. There is nothing in here
 * that could open, read or change anything else on the PC, and there should never be.
 */
internal class Jarvis(val folder: File, private val scope: CoroutineScope, open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }) {
    val context = Context(folder)
    val settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val downloads = ComputerModels.associate { it.id to ModelDownload(File(folder, "models"), it.file) }
    private val current = MutableStateFlow(PcState(speaks = ChosenVoice.named(settings.getString(VOICE, null)) ?: ChosenVoice.before(settings.getString("character", null), one = false, speaker = null)))
    val painting: Painting = Painting(folder, settings, scope, ::tell, ::withCard)
    private val history = HistoryFile(File(folder, "chat/history.json")) { left -> painting.images.keepOnly(left.mapNotNullTo(HashSet()) { madeIn(it.picture) }) }
    val brain = LiteRtBrain(context.cacheDir, ::contextOf, LONGEST_REPLY) { settings.edit().putString("$NONSENSE ${it.id}", version).apply() }
    private val memory = openMemory(context) { forgotten -> history.forget(forgotten) }
    private val notes: LinkedNotes = openNotes(context, { memory.search("", MOST_FACTS) }, memory::places).also { it.asks(brain, memory) { brain.state.value is BrainState.Ready } }

    private val seen = Seen(File(folder, "seen.json")).also { notes.seen = it::all }
    private var turn = 0

    /** What he remembers, shared with the owner's phone once that has given this PC a key. */
    val oneMemory = OneMemory(File(folder, "one-memory"), memory, notes, scope, open) { if (current.value.memories != null) showMemories() }
    private val personal = Personal(brain, memory)
    val looks = Looks({ settings.getString("look_$it", null) }, { name, look -> settings.edit().putString("look_$name", look).apply() })
    val state = current.asStateFlow()

    /** The words that he misheard and the owner put right. */
    private val corrections = Corrections(settings.getString(CORRECTIONS, null).orEmpty()) { settings.edit().putString(CORRECTIONS, it).apply() }

    /** So that he writes the people that the owner talks about the way the owner does. */
    private val names = OwnNames({ memory.changes() to notes.changes() }, corrections = corrections) {
        // What others wrote is full of names that the owner never says.
        notes.map().notes.asSequence().filter { it.file == null && !it.byJarvis }.flatMap { listOfNotNull(it.title, it.text) }
    }

    /** How the owner wants words to be said. */
    private val sayings = Sayings(settings.getString(SAYINGS, null).orEmpty(), { settings.edit().putString(SAYINGS, it).apply() }) { talking.state.value.aloud }
    val talking: Talking = Talking(folder, context, scope, names, sayings::all, { current.value.speaks }, ::tell)
    private val assistant = Assistant(
        brain = brain, voice = talking.voice, memory = memory, notes = notes, sayings = sayings, corrections = corrections, looks = looks, painter = painting,
        today = { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK)) },
    )
    private val moving = MutableSharedFlow<List<Move>>(extraBufferCapacity = 16)

    /** What the character should do with his face now. */
    val moves = moving.asSharedFlow()

    private val reading = scope.launch(Dispatchers.IO) { history.load() }
    private var loading: Job? = null
    private var download: Job? = null
    private var noticing: Job? = null
    private var shaping: Job? = null

    /** Nobody can see the window, so the microphone stays closed. */
    private val hidden = MutableStateFlow(false)

    init {
        Paintings.find = painting.images::find
        scope.launch { history.entries.collect { entries -> current.update { it.copy(entries = entries) } } }
        scope.launch { brain.state.collect { brain -> current.update { it.copy(brain = brain) } } }
        // Never while he answers or speaks, because a PC would hear him too.
        scope.launch {
            combine(current, talking.state, hidden) { now, talk, hidden -> talk.microphone && !hidden && !now.busy && now.brain is BrainState.Ready }
                .distinctUntilChanged().collectLatest { if (it) talking.listen(if (talking.state.value.aloud) history.entries.value.lastOrNull()?.reply.orEmpty() else "", ::send) }
        }
        scope.launch {
            lookForModels()
            current.value.chosen?.let(::load)
            loading?.join()
            talking.prepare()
        }
        // So that Memories opens at once, and the first question about a note needn't wait.
        scope.launch { trying { notes.catchUp() } }
    }

    /** What the owner wants [model] to work on. Each model has its own, because only some of them fit on a graphics card. */
    fun worksOn(model: LocalModel) = WorksOn.named(settings.getString("$THINKS_ON ${model.id}", null))

    /** The graphics card got [model] wrong. A new version of Jarvis tries again, and so does choosing the card by hand. */
    fun wroteNonsense(model: LocalModel) = settings.getString("$NONSENSE ${model.id}", null) == version

    fun workOn(model: LocalModel, place: WorksOn) {
        if (place == worksOn(model)) return
        assistant.stop()
        settings.edit().putString("$THINKS_ON ${model.id}", place.name).apply()
        if (place == WorksOn.Chip) settings.edit().putString("$NONSENSE ${model.id}", null).apply()
        current.update { it.copy(notice = null) }
        load(model)
    }

    private suspend fun lookForModels() {
        val installed = withContext(Dispatchers.IO) { ComputerModels.filter { downloads.getValue(it.id).installed() != null } }
        val saved = settings.getString(MODEL, null)
        current.update { it.copy(installed = installed, chosen = installed.find { model -> model.id == saved } ?: installed.find { model -> model == GemmaE4B } ?: installed.firstOrNull()) }
    }

    private fun load(model: LocalModel) {
        val file = downloads.getValue(model.id).installed() ?: return
        loading?.cancel()
        loading = scope.launch {
            brain.load(model, file, placeFor(model, worksOn(model), wroteNonsense(model)))
            reading.join()
            readAhead()
        }
    }

    /**
     * Runs [act] with nothing of the language model on the graphics card. A card with 8 GB can't hold both, and would go back and
     * forth between them for minutes. The model is loaded again right after that.
     */
    private suspend fun withCard(act: suspend () -> Unit) {
        loading?.join()
        val there = brain.state.value as? BrainState.Ready
        if (there?.backend != "GPU") return act()
        // This waits for an answer that is being written.
        brain.unload(soon = true)
        try {
            act()
        } finally {
            if (brain.state.value is BrainState.Loading && loading?.isActive != true) current.value.chosen?.let(::load)
        }
    }

    // ---- Models ----

    fun choose(model: LocalModel) {
        if (model == current.value.chosen && brain.state.value !is BrainState.Failed) return
        assistant.stop()
        settings.edit().putString(MODEL, model.id).apply()
        current.update { it.copy(chosen = model, notice = null) }
        load(model)
    }

    /** Fetches a model that the owner asked for. It goes on where it stopped the last time. */
    fun get(model: LocalModel) {
        if (download?.isActive == true) return
        current.update { it.copy(coming = Coming(model, downloads.getValue(model.id).downloadedBytes()), notice = null) }
        download = scope.launch {
            try {
                downloads.getValue(model.id).fetch { progress ->
                    when (progress) {
                        is DownloadProgress.Transferring -> current.update { it.copy(coming = Coming(model, progress.bytes)) }
                        DownloadProgress.Verifying -> current.update { it.copy(coming = Coming(model, model.file.bytes, checking = true)) }
                    }
                }
                lookForModels()
                if (brain.state.value is BrainState.Unloaded) current.value.chosen?.let(::load)
            } catch (failure: IOException) {
                tell(failure.message.orEmpty().onPc())
            } finally {
                current.update { it.copy(coming = null) }
            }
        }
    }

    fun pause() {
        download?.cancel()
    }

    fun remove(model: LocalModel) {
        scope.launch {
            try {
                if (model == current.value.chosen) {
                    assistant.stop()
                    loading?.cancel()
                    brain.unload()
                }
                downloads.getValue(model.id).delete()
            } catch (failure: IOException) {
                tell(failure.message.orEmpty())
            }
            lookForModels()
            if (brain.state.value is BrainState.Unloaded) current.value.chosen?.let(::load)
        }
    }

    /** How much of a model that was stopped halfway is here. */
    fun begun(model: LocalModel) = downloads.getValue(model.id).downloadedBytes()

    // ---- The chat ----

    private fun exchanges() = history.entries.value.filter { it.usable }.map { Exchange(it.id, it.request, debateInShort(it.reply)) }

    private suspend fun readAhead() {
        if (brain.state.value is BrainState.Ready) assistant.prepare(exchanges())
    }

    fun choose(voice: ChosenVoice) {
        settings.edit().putString(VOICE, voice.name).apply()
        current.update { it.copy(speaks = voice) }
    }

    fun send(text: String) {
        val request = text.trim()
        if (request.isEmpty()) return
        if (current.value.finishes) {
            // The owner has read enough, and goes on.
            assistant.stop()
            scope.launch {
                current.first { !it.busy }
                send(request)
            }
        }
        if (current.value.busy) return
        noticing?.cancel()
        current.update { it.copy(request = request, partial = "", picture = null, busy = true, notice = null, outcome = null, spoken = if (talking.state.value.aloud) 0 else null) }
        scope.launch {
            try {
                reading.join()
                val id = maxOf(System.currentTimeMillis(), (history.entries.value.lastOrNull()?.id ?: 0) + 1)
                val forgotten = history.timesForgotten
                val model = current.value.chosen?.name
                val attached = current.value.attached
                // A photo belongs to one request, and a file stays until it is taken away.
                if (attached is Attached.Paper) current.update { it.copy(attached = attached.copy(fresh = false)) }
                val outcome = withContext(Dispatchers.Default) {
                    assistant.answer(id, request, exchanges(), speak = current.value.spoken != null, history.entries.value.lastOrNull()?.picture, attached, current.value.form?.name) { progress ->
                        when (progress) {
                            is Progress.Reading -> current.update { it.copy(reading = progress.part to progress.of) }
                            is Progress.Partial -> current.update { it.copy(partial = progress.text, reading = null) }
                            is Progress.Speaks -> current.update { it.copy(form = null) }
                            is Progress.Moving -> whenSaid(progress.at) { moving.tryEmit(progress.moves) }
                            is Progress.Spoken -> {
                                due(progress.characters)
                                current.update { it.copy(spoken = progress.characters) }
                            }
                            Progress.VoiceFailed -> {
                                current.update { it.copy(spoken = null) }
                                tell(talking.voice.problem ?: "I couldn’t say that aloud. The reply is on your screen.")
                            }
                            is Progress.Forming -> become(progress.form)
                            is Progress.Drawing -> {
                                Drawn.add(progress.picture)
                                current.update { it.copy(picture = progress.picture) }
                            }
                            is Progress.Finished -> add(id, request, progress.outcome, model, history.timesForgotten > forgotten)
                            else -> Unit
                        }
                    }
                }
                try {
                    withContext(Dispatchers.IO) { history.save() }
                } catch (_: IOException) {
                    tell("I couldn’t save this chat. Free some space on your PC.")
                }
                if (outcome !is Outcome.Answered || outcome.picture != null) scope.launch { readAhead() }
                noticeSoon()
            } finally {
                due(Int.MAX_VALUE)
                current.update { it.copy(request = null, partial = "", picture = null, reading = null, busy = false, spoken = null) }
            }
        }
    }

    /** What waits until the voice has come to that character of the reply. */
    private val later = ArrayList<Pair<Int, () -> Unit>>()

    private fun whenSaid(at: Int, does: () -> Unit) {
        if (current.value.spoken == null) does() else synchronized(later) { later += at to does }
    }

    private fun due(spoken: Int) {
        val now = synchronized(later) { later.filter { it.first <= spoken }.also { later.removeAll(it) } }
        for ((_, does) in now) does()
    }

    fun hide(hidden: Boolean) {
        this.hidden.value = hidden
    }

    private fun become(form: dev.jarvis.astra63.core.things.Form?) {
        shaping?.cancel()
        if (form == null) return current.update { it.copy(form = null) }
        shaping = scope.launch(Dispatchers.Default) {
            val shaped = Shaped(form.name, form.cloud(FORM_DOTS))
            current.update { it.copy(form = shaped) }
        }
    }

    private fun add(id: Long, request: String, outcome: Outcome, model: String?, forgot: Boolean) {
        val answered = outcome as? Outcome.Answered
        history.add(
            if (forgot) ChatEntry(id, "(removed)", "I’ve forgotten it, and removed it from this chat.", null, System.currentTimeMillis(), usable = false)
            else ChatEntry(
                id, request, outcome.text.onPc(), model.takeIf { answered != null }, System.currentTimeMillis(), answered?.sources.orEmpty(),
                usable = answered != null || outcome is Outcome.Succeeded, picture = answered?.picture ?: current.value.picture?.source,
            ),
        )
        current.update { it.copy(entries = history.entries.value, request = null, partial = "", picture = null, outcome = outcome) }
    }

    /** Once the chat has been quiet for a moment, he remembers what was personal in it. A new request stops that. */
    private fun noticeSoon() {
        noticing?.cancel()
        noticing = scope.launch {
            delay(QUIET_MS)
            current.first { !it.busy && it.brain is BrainState.Ready }
            val entries = history.entries.value
            val may = learnable(entries.map { it.request })
            val seen = settings.getLong(NOTICED, 0)
            val found = ArrayList<String>()
            try {
                for ((index, entry) in entries.withIndex()) {
                    if (entry.id <= seen) continue
                    if (may[index] && entry.usable && entry.model != null && entry.picture == null && mayBePersonal(entry.request))
                        found += personal.notice(entry.request, entry.atMs, entries.subList(maxOf(0, index - 2), index + 1).map { it.reply })
                    settings.edit().putLong(NOTICED, entry.id).apply()
                }
            } catch (_: TimeoutCancellationException) {
                // The next quiet moment is another chance.
            } catch (_: PartFailure) {
                // The same.
            }
            if (found.isNotEmpty()) {
                tell("I’ll remember this: ${found.take(3).joinToString(" ")}")
                if (current.value.memories != null) showMemories()
            }
        }
    }

    fun stop() = assistant.stop()

    fun clear() {
        if (current.value.busy) return
        scope.launch {
            withContext(Dispatchers.IO) { history.clear() }
            current.update { it.copy(attached = null, notice = null, outcome = null, form = null) }
            readAhead()
        }
    }

    // ---- What the owner hands him ----

    fun attach(file: File) {
        if (current.value.attaching) return
        current.update { it.copy(attaching = true, notice = null) }
        scope.launch {
            try {
                val attached = withContext(Dispatchers.IO) { readAttached(file, context.cacheDir) }
                val chosen = current.value.chosen
                current.update { it.copy(attached = attached) }
                if (attached is Attached.Photo && chosen != null && !chosen.sees) tell("${chosen.name} can’t look at photos. Choose ${ComputerModels.filter { it.sees }.joinToString(" or ") { it.name }} under Models.")
            } catch (failure: PartFailure) {
                tell(failure.message.orEmpty())
            } finally {
                current.update { it.copy(attaching = false) }
            }
        }
    }

    fun detach() = current.update { it.copy(attached = null) }
    fun tell(notice: String?) = current.update { it.copy(notice = notice) }

    // ---- What he remembers ----

    fun showMemories() {
        scope.launch {
            val all = trying { memory.search("", MOST_FACTS) } ?: return@launch
            val map = trying { notes.map() } ?: return@launch
            current.update { it.copy(memories = all, notes = map.notes.filterNot { note -> note.fact }, map = map) }
            val back = trying {
                withContext(Dispatchers.Default) {
                    seen.keepOnly(map.notes.mapTo(HashSet()) { it.id })
                    map.lookBack(ZonedDateTime.now(), seen.all(), turn)
                }
            }
            current.update { it.copy(back = back) }
        }
    }

    /** Two others that were never linked. */
    fun another() {
        turn++
        showMemories()
    }

    /** The owner says that this is fine as it is. */
    fun fine(key: String) = keep { withContext(Dispatchers.IO) { seen.add(key, System.currentTimeMillis()) } }
    fun link(one: Note, other: Note) = keep { notes.link(one.id, other.id) }
    fun note(text: String, done: () -> Unit) = keep(done) { notes.add(text) }

    /** @param done Only when it went well, so that what the owner wrote isn't lost otherwise. */
    fun change(note: Note, text: String, done: () -> Unit = {}) = keep(done) { notes.edit(note.id, text) }
    fun change(one: Memory, text: String, done: () -> Unit) = keep(done) {
        memory.edit(one.id, text)
        readAhead()
    }

    private fun keep(done: () -> Unit = {}, what: suspend () -> Unit) {
        scope.launch {
            tell(null)
            if (trying { what(); true } == true) done()
            showMemories()
        }
    }

    /** What belongs to [query] by its words or by what they mean, by id. */
    suspend fun near(query: String): Set<String> =
        trying { (memory.search(query, limit = 200) + memory.recall(query)).mapTo(HashSet()) { it.id } + notes.search(query).map { it.id } }.orEmpty()

    fun forget(one: Memory) {
        scope.launch {
            trying { memory.delete(one.id) }
            showMemories()
            readAhead()
        }
    }

    fun delete(note: Note) {
        scope.launch {
            trying { notes.delete(note.id) }
            showMemories()
        }
    }

    private suspend fun <T> trying(what: suspend () -> T): T? = try {
        what()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (failure: Exception) {
        tell((failure as? PartFailure)?.message ?: "I couldn’t open my memory.")
        null
    }

    companion object {
        const val MODEL = "chat_model"
        private const val MOST_FACTS = 100_000
        const val THINKS_ON = "model_on"
        const val NONSENSE = "nonsense"
        private const val CORRECTIONS = "corrections"
        private const val SAYINGS = "sayings"

        /** The voice that the owner chose. */
        private const val VOICE = "voice"
        val version = System.getProperty("jpackage.app-version") ?: "here"
        private const val NOTICED = "noticed_up_to"
        private const val QUIET_MS = 15_000L
        private const val FORM_DOTS = 48_000
        private const val LONGEST_REPLY = 1_200

        /** The Gemmas can have more before them at once than a phone has room for. The others were made for this much. */
        fun contextOf(model: LocalModel) = if (model.sees) 4_096 else 2_048

        /**
         * Gemma 4 26B takes about 15 GB of a graphics card, which few have. The processor uses the PC's own memory instead, and
         * only a few parts of that model work on each word. The others try the graphics card first.
         */
        fun placeFor(model: LocalModel, wanted: WorksOn, wroteNonsense: Boolean = false) =
            if (model.chipOnly) WorksOn.Chip else if (wanted == WorksOn.Automatic && (model == Gemma26B || wroteNonsense)) WorksOn.Processor else wanted

        /** Several parts were written for a phone, and say so when something goes wrong. */
        fun String.onPc() = replace("your phone", "your PC").replace("This phone", "This PC").replace("this phone", "this PC").replace("Tap its name below and choose", "Under Models, choose").replace("graphics chip", "graphics card").replace("Check that microphone access is on in Quick Settings.", "Check that Windows lets desktop apps use the microphone: Settings, Privacy, Microphone.").replace("Tap Try again", "Choose it again under Models")
    }
}
