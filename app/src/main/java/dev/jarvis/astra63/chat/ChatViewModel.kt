package dev.jarvis.astra63.chat

import android.app.Application
import android.app.KeyguardManager
import android.net.Uri
import android.os.SystemClock
import android.os.SystemClock.elapsedRealtime
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.Parts
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.actions.JarvisAlerts
import dev.jarvis.astra63.core.HearingEvent
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.chat.Attached
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Progress
import dev.jarvis.astra63.core.chat.Waited
import dev.jarvis.astra63.core.chat.debateInShort
import dev.jarvis.astra63.core.hearing.Callee
import dev.jarvis.astra63.core.hearing.Interruption
import dev.jarvis.astra63.core.hearing.WhenLocked
import dev.jarvis.astra63.core.hearing.afterCall
import dev.jarvis.astra63.core.hearing.calledIn
import dev.jarvis.astra63.core.hearing.echoes
import dev.jarvis.astra63.core.hearing.endsCall
import dev.jarvis.astra63.core.hearing.goesOn
import dev.jarvis.astra63.core.hearing.goneOn
import dev.jarvis.astra63.core.hearing.withCall
import dev.jarvis.astra63.core.link.Pc
import dev.jarvis.astra63.core.memory.learnable
import dev.jarvis.astra63.core.memory.mayBePersonal
import dev.jarvis.astra63.core.speaking.Move
import dev.jarvis.astra63.core.speaking.VoiceModels
import dev.jarvis.astra63.core.speaking.openingFor
import dev.jarvis.astra63.core.things.Cloud
import dev.jarvis.astra63.core.things.Form
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.hearing.Chime
import dev.jarvis.astra63.hearing.Sound
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.bytesName
import dev.jarvis.astra63.look.figure.Over
import dev.jarvis.astra63.visual.Drawn
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What [who] says in a debate, and how much of [words] is spoken, or null when nobody reads it aloud. */
internal class Turn(val who: String, val words: String, val spoken: Int?)

internal data class ChatState(
    val entries: List<ChatEntry> = emptyList(),
    val installed: List<LocalModel> = emptyList(),
    val chosen: LocalModel? = null,
    val brain: BrainState = BrainState.Unloaded,
    val pc: Pc = Pc.None,
    /** The request being answered. */
    val request: String? = null,
    val partial: String = "",
    /** The picture so far, while Jarvis draws one. Finished pictures are in [ChatEntry.picture]. */
    val picture: Picture? = null,
    /** What the character on screen has turned into, until he is asked back. */
    val form: Shaped? = null,
    /** How many characters of the newest reply have been spoken, or null when Jarvis isn't reading it aloud. */
    val spoken: Int? = null,
    /** Who speaks from where in the newest reply on, when some of them argue. It stays until the next request. */
    val turns: List<Progress.Speaks> = emptyList(),
    val slow: Boolean = false,
    /** A film is running, and what is told in it isn't meant for Jarvis. */
    val filmRuns: Boolean = false,
    /** Reading Wikipedia or the web for an answer. */
    val searching: Boolean = false,
    /** Which part of a long file Jarvis is reading, and of how many. */
    val reading: Pair<Int, Int>? = null,
    /** What the owner has given Jarvis to look at. */
    val attached: Attached? = null,
    /** A file is being opened. */
    val attaching: Boolean = false,
    /** Thinking or speaking. */
    val busy: Boolean = false,
    val speaks: Boolean = true,
    val notice: String? = null,
    /** Alerts that went off while the phone was off or Jarvis was stopped. Shown until dismissed. */
    val missed: String? = null,
    val ringing: List<Alert> = emptyList(),
    val canHear: Boolean = false,
    /** The owner wants Jarvis to listen. The microphone is only open while [listening] is true. */
    val microphone: Boolean = false,
    val listening: Boolean = false,
    val heard: String = "",
    /** The newest request was said aloud a moment ago, so more of it may still come. */
    val said: Boolean = false,
    /** What the owner had said before he went on, until he has finished. Empty when that is answered already. */
    val goesOn: String? = null,
    val visible: Boolean = false,
    /** The owner called Jarvis by name and is talking with him, also when he isn't on the screen. */
    val called: Boolean = false,
    /** Jarvis listens for his name now, and understands nothing else. */
    val awaitsCall: Boolean = false,
    /** Jarvis listens while it speaks. */
    val overhears: Boolean = true,
    /** The owner began to talk while Jarvis spoke, and hasn't finished yet. */
    val interrupting: Boolean = false,
    /** How the newest request ended, or null before the first one and while the next one is being answered. */
    val outcome: Outcome? = null,
    /** When the alert that the newest request set will go off. */
    val rings: Long? = null,
    /** The search for the fastest setup, while it runs and until the owner has read its result. */
    val tuning: Tuning? = null,
) {
    /** Jarvis tries out this phone, and nothing else may keep it busy. */
    val tries get() = tuning?.running == true

    /** The PC that Jarvis thinks with now, or null while it does that here. */
    val onPc get() = (pc as? Pc.Here)?.takeIf { it.model != null }

    /** There is a language model to answer with. */
    val thinks get() = chosen != null || onPc != null

    /** The two who argue and the one who sums up, while they are all on the screen. */
    val company get() = turns.firstOrNull()?.company.orEmpty()

    /** Who has the word in a debate, and what he says. Only while it goes on. */
    val turn: Turn? get() {
        if (!busy || turns.isEmpty()) return null
        val text = if (request == null) entries.lastOrNull()?.reply.orEmpty() else partial
        val n = turns.indexOfLast { it.at <= (spoken ?: text.length) }.coerceAtLeast(0)
        val from = turns[n].at.coerceAtMost(text.length)
        val end = turns.getOrNull(n + 1)?.let { text.lastIndexOf("\n\n", it.at) } ?: text.length
        return Turn(turns[n].who, text.substring(from, end.coerceAtLeast(from)), spoken?.let { (it - from).coerceAtLeast(0) })
    }

    private val open get() = (microphone && visible || called) && canHear && thinks && ringing.isEmpty() && !tries

    /** Nobody could read the answer to a call when Jarvis isn't on the screen. */
    val aloud get() = speaks || called && !visible

    /** Nothing keeps Jarvis from listening for his name. */
    val mayBeCalled get() = !called && !busy && !mayListen && !interrupting && !tries && ringing.isEmpty() && canHear && thinks

    // Jarvis must never take its own voice or an alarm for the owner.
    val mayListen get() = open && !busy && !interrupting && !filmRuns

    /** The owner may talk over Jarvis, who then stops. This goes on until the owner has finished that sentence. */
    val mayOverhear get() = open && overhears && goesOn == null && (busy && (spoken ?: 0) > 0 || interrupting)

    /** Until Jarvis speaks, the owner may still add to his request. */
    val mayGoOn get() = open && !interrupting && !filmRuns && (goesOn != null || said && busy && (spoken ?: 0) == 0)
}

/** Something that the character has turned into: what it is called, and all its dots. */
internal class Shaped(val name: String, val cloud: Cloud)

internal class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val jarvis = app as JarvisApp
    private val parts = jarvis.parts
    private val tending = jarvis.tending
    private val settings = parts.settings
    private val current = MutableStateFlow(
        ChatState(speaks = settings.getBoolean(SPEAKS, true), microphone = settings.getBoolean(MICROPHONE, false), overhears = settings.getBoolean(OVERHEARS, true))
    )
    val state = current.asStateFlow()

    private val reading = viewModelScope.launch(Dispatchers.IO) { parts.history.load() }
    private var loading: Job? = null
    private val alerts = JarvisAlerts.book(app)

    init {
        viewModelScope.launch { parts.removeOldVoice() }
        if (parts.gaveBackChip) current.update { it.copy(notice = "The graphics chip is now only for my thinking while I think, because sharing it with drawing me can slow my answers down. You can change that in Settings, under “I’m drawn by”.") }
        viewModelScope.launch { parts.history.entries.collect { entries -> current.update { it.copy(entries = entries) } } }
        viewModelScope.launch { parts.brain.state.collect { brain -> current.update { it.copy(brain = brain) } } }
        viewModelScope.launch {
            var before = false
            parts.pc.side.state.collect { pc ->
                current.update { it.copy(pc = pc) }
                val there = current.value.onPc != null
                if (there && !before && !current.value.busy && !current.value.tries) {
                    // It gets to know the conversation, so that its first answer starts at once.
                    launch { reading.join(); readAhead(); noticeSoon() }
                }
                before = there
            }
        }
        viewModelScope.launch {
            // collectLatest waits for the microphone to be released before going on.
            current.map { if (it.mayOverhear) Ear.Over else if (it.mayListen || it.mayGoOn) Ear.Turn else Ear.Shut }.distinctUntilChanged().collectLatest {
                when (it) {
                    Ear.Turn -> listen()
                    Ear.Over -> overhear()
                    Ear.Shut -> Unit
                }
            }
        }
        viewModelScope.launch { parts.cinema.running.collect { runs -> current.update { it.copy(filmRuns = runs) } } }
        viewModelScope.launch { alerts.ringing.collect { ringing -> current.update { it.copy(ringing = ringing) } } }
    }

    /** Looks for what is installed, because models may have been added or deleted since. */
    fun look(visible: Boolean = current.value.visible) {
        val installed = JarvisModels.filter { parts.downloads.getValue(it.id).installed() != null }
        val saved = settings.getString(Parts.MODEL, null)
        val chosen = installed.find { it.id == saved } ?: installed.firstOrNull()
        current.update {
            it.copy(overhears = settings.getBoolean(OVERHEARS, true), installed = installed, chosen = chosen, canHear = parts.hearing.installed() != null, visible = visible)
        }
    }

    /** The owner is about to ask something, so the language model starts. */
    private fun ready(visible: Boolean = current.value.visible) {
        resting?.cancel()
        look(visible)
        val chosen = current.value.chosen
        if (chosen != null && !current.value.tries) load(chosen)
    }

    /** Jarvis was opened. His language model takes the longest of all, so it starts before there is anything on the screen. */
    fun wake() = ready()

    /** Call whenever the chat comes on screen. */
    fun open() {
        ready(visible = true)
        if (current.value.canHear && !settings.getBoolean(TOLD_SHARP, false) && parts.secondHearing.installed() == null) {
            settings.edit().putBoolean(TOLD_SHARP, true).apply()
            current.update { it.copy(notice = "Jarvis mishears about half as often with sharper hearing. You can download it in Settings, under Talking to Jarvis.") }
        }
        if (current.value.speaks && current.value.notice == null && !settings.getBoolean(TOLD_VOICES, false) && settings.getBoolean(Parts.OWN_VOICES, true) && parts.voices.installed() == null) {
            settings.edit().putBoolean(TOLD_VOICES, true).apply()
            current.update { it.copy(notice = "Iris, Plato and Brahma use your phone’s own voices now. For their real ones, download ${bytesName(VoiceModels.totalBytes)} in Settings, under Jarvis’s voice.") }
        }
        viewModelScope.launch {
            val asks = try {
                withContext(Dispatchers.IO) { parts.sharing.asked() }
            } catch (_: PartFailure) {
                emptyList()
            }
            if (asks.isNotEmpty()) {
                val (source, count) = asks.first().request.source to asks.count { it.request.text == null }
                val what = if (count == 0) "change something" else if (count == 1) "delete a memory" else "delete $count memories"
                current.update { it.copy(notice = it.notice ?: "$source wants to $what. Say yes or no in Settings, under Other AIs.") }
            } else if (current.value.notice == null) {
                val news = try {
                    withContext(Dispatchers.IO) { parts.sharing.news() }
                } catch (_: PartFailure) {
                    null
                }
                if (news != null) current.update { it.copy(notice = it.notice ?: news) }
            }
        }
        val voice = viewModelScope.launch { prepareVoice() }
        val meaning = viewModelScope.launch {
            // Until then he couldn't answer anyway, and everything that loads beside the model holds it up.
            loading?.join()
            try {
                parts.startMeaning()
            } catch (failure: PartFailure) {
                current.update { it.copy(notice = failure.message) }
            }
        }
        viewModelScope.launch {
            // Android forgets alarms after a force stop, so set them again every time.
            val missed = withContext(Dispatchers.IO) { JarvisAlerts.restore(getApplication()) }
            current.update { it.copy(missed = missed) }
        }
        settling = listOf(meaning, voice)
    }

    /** What still loads since the chat came on screen. */
    private var settling = emptyList<Job>()

    private suspend fun prepareVoice() = try {
        parts.voice.prepare()
        val problem = parts.voice.ownVoiceProblem
        // Said once, not each time the app opens.
        if (current.value.speaks && problem != null && settings.getString(TOLD_PROBLEM, null) != problem) {
            settings.edit().putString(TOLD_PROBLEM, problem).apply()
            current.update { it.copy(notice = problem) }
        }
        Unit
    } catch (failure: PartFailure) {
        if (current.value.speaks) current.update { it.copy(notice = failure.message) } else Unit
    }

    /** Call when the app leaves the screen. The microphone closes, but a reply in progress still finishes. */
    fun leave() {
        // Nothing can be measured without him on the screen. On the way here from the settings he isn't there yet.
        if (current.value.visible) stopTrying()
        current.update { it.copy(visible = false) }
        if (!current.value.busy && !current.value.called && !parts.roomy) parts.voice.close()
        rest()
    }

    /** The owner closed Jarvis, so the next time begins afresh. */
    fun close() = current.update { if (it.busy || it.called) it else it.copy(outcome = null, rings = null, notice = null, attached = null, form = null, tuning = null) }

    private var resting: Job? = null

    /**
     * While Jarvis waits for his name he stays in the phone's memory for days. The large models needn't: they come back when
     * he is called. As long as the phone has plenty of memory left they stay longer, so that he answers at once.
     */
    private fun rest() {
        resting?.cancel()
        if (!parts.calls.now.value.on) return
        resting = viewModelScope.launch {
            var waited = 0L
            do {
                delay(REST_AFTER_MS)
                waited += REST_AFTER_MS
            } while (tending.charging() || tending.sorts || current.value.busy || current.value.called || waited < STAYS_MS && parts.roomy)
            if (current.value.visible) return@launch
            parts.brain.unload()
            parts.closeEars()
            parts.voice.close()
        }
    }

    /** Switches model in the middle of a conversation. The new model reads the same recent exchanges. */
    fun choose(model: LocalModel) {
        if (current.value.tries || model == current.value.chosen && parts.brain.state.value !is BrainState.Failed) return
        parts.assistant.stop()
        settings.edit().putString(Parts.MODEL, model.id).apply()
        current.update { it.copy(chosen = model, notice = null) }
        load(model)
    }

    /** The model that was last asked to load. */
    private var loads: LocalModel? = null

    /** What the model was last asked to run on, or null before it was loaded. */
    private var place: WorksOn? = null

    /** Loads the model again when the owner wants it to run on something else. */
    fun reload() {
        // It loads by itself in the end.
        if (current.value.tries) return
        val model = current.value.chosen ?: return
        val before = place ?: return
        if ((before == WorksOn.Processor) == (Parts.thinksOn(settings) == WorksOn.Processor)) return
        parts.assistant.stop()
        load(model)
    }

    private fun load(model: LocalModel) {
        val file = parts.downloads.getValue(model.id).installed() ?: return
        val wanted = Parts.thinksOn(settings)
        // Coming back from another screen mustn't start it all over. The runtime can't stop halfway, so it would load twice.
        if (loading?.isActive == true && loads == model && place == wanted) return
        loads = model
        place = wanted
        loading?.cancel()
        loading = viewModelScope.launch {
            parts.brain.load(model, file, wanted)
            reading.join()
            readAhead()
            noticeSoon()
        }
    }

    private var trying: Job? = null

    /**
     * Tries the graphics chip and the processor, for the character and for the language model, once the chat is on screen.
     * [keep] gets what each of them did best on, first the character.
     */
    fun findFastest(keep: (WorksOn, WorksOn?) -> Unit) {
        if (current.value.tries) return
        parts.assistant.stop()
        noticing?.cancel()
        current.update { it.copy(tuning = Tuning(Parts.drawsOn(settings), steps = if (it.chosen == null) 2 else 4), notice = null, outcome = null) }
        trying = viewModelScope.launch {
            try {
                current.first { it.visible && !it.busy }
                loading?.join()
                settling.joinAll()
                val model = current.value.chosen
                val file = model?.let { parts.downloads.getValue(it.id).installed() }
                val found = Tuner(parts.brain).run(if (model != null && file != null) model to file else null) { now -> current.update { it.copy(tuning = now) } }
                found.best?.let { keep(it.draws, it.thinks.takeIf { _ -> file != null }) }
                current.update { it.copy(tuning = found) }
            } finally {
                if (current.value.tries) current.update { it.copy(tuning = null) }
                // The last try may have left it on the wrong one, and full of a story.
                current.value.chosen?.let(::load)
            }
        }
    }

    private fun stopTrying() {
        trying?.cancel()
    }

    private suspend fun readAhead() {
        if (current.value.onPc != null || parts.brain.state.value is BrainState.Ready) parts.assistant.prepare(exchanges())
    }

    private var noticing: Job? = null

    /** The message that couldn't be read in time. */
    private var tooSlow = 0L

    /**
     * Once the chat has been quiet for a moment, the model reads what the owner said since last time and remembers what is
     * personal. A new request stops that at once, and what is left waits for the next quiet moment.
     */
    private fun noticeSoon() {
        noticing?.cancel()
        noticing = viewModelScope.launch {
            delay(if (sortWanted()) SOON_MS else QUIET_MS)
            current.first { !it.busy && it.heard.isBlank() && it.ringing.isEmpty() && (it.onPc != null || it.brain is BrainState.Ready) }
            // Once with each model, and the chat is read again after it.
            if (current.value.brain is BrainState.Ready && parts.brain.learnToKeep()) readAhead()
            val entries = parts.history.entries.value
            // Another language is read by what it means in English.
            val said = entries.map { parts.assistant.meaningOf(it.id) ?: it.request }
            val may = learnable(said)
            // A chat from before Jarvis did this can be hundreds of messages long, and reading it all would keep the
            // graphics chip busy for minutes. So it starts with what is said from now on.
            if (!settings.contains(NOTICED)) settings.edit().putLong(NOTICED, entries.dropLast(1).lastOrNull()?.id ?: 0).apply()
            val seen = settings.getLong(NOTICED, 0)
            val found = mutableListOf<String>()
            var read = false
            var newest = 0L
            try {
                for ((index, entry) in entries.withIndex()) {
                    if (entry.id <= seen) continue
                    // Orders to the phone, forgotten messages and pictures say nothing lasting about him.
                    if (may[index] && entry.usable && entry.model != null && entry.picture == null && entry.id !in fromStrangers && mayBePersonal(said[index])) {
                        read = true
                        newest = entry.id
                        val began = SystemClock.elapsedRealtime()
                        val kept = parts.personal.notice(said[index], entry.atMs, entries.subList(maxOf(0, index - 2), index + 1).map { it.reply })
                        Log.i("Memory", "Read one message in ${SystemClock.elapsedRealtime() - began} ms and kept ${kept.size}")
                        found += kept
                    }
                    settings.edit().putLong(NOTICED, entry.id).apply()
                }
            } catch (_: TimeoutCancellationException) {
                // Too slow just now, so it is read another time. After that it is left out, or nothing newer would ever be read.
                Log.w("Memory", "Reading a message took too long")
                if (tooSlow == newest) settings.edit().putLong(NOTICED, newest).apply()
                tooSlow = newest
            } catch (_: PartFailure) {
                // The same.
            }
            // Then a few steps of sorting, or all of it while the phone charges. A new request stops this as well.
            try {
                if (sortWanted()) {
                    read = true
                    sortAll()
                } else if (parts.organiser.work(if (tending.charging()) Int.MAX_VALUE else FEW_STEPS) > 0) read = true
                val told = parts.notes.sortedAll()
                if (told != null) current.update { it.copy(notice = told) }
                else if (!current.value.busy && current.value.notice == null && found.isEmpty()) parts.notes.doubt()?.let { ask -> current.update { it.copy(notice = ask) } }
            } catch (_: TimeoutCancellationException) {
            } catch (_: PartFailure) {
            }
            if (found.isNotEmpty()) current.update { it.copy(notice = "I’ll remember this: ${found.take(3).joinToString(" ")}") }
            if (read && !current.value.busy) readAhead()
        }
    }

    private suspend fun sortWanted() = try {
        parts.notes.sortWanted()
    } catch (_: PartFailure) {
        false
    }

    /** Sorts everything, because the owner waits for it, and shows how far it is. One slow answer from the model doesn't end it. */
    private suspend fun sortAll() {
        var shown = -1
        for (attempt in 1..SORT_ATTEMPTS) try {
            parts.organiser.work {
                val done = parts.notes.sortedSoFar() / 5 * 5
                if (done != shown) current.update { it.copy(notice = "Sorting your notes: $done% done.") }
                shown = done
            }
            return
        } catch (slow: TimeoutCancellationException) {
            Log.w("Memory", "Sorting took too long, attempt $attempt")
            if (attempt == SORT_ATTEMPTS) {
                current.update { it.copy(notice = "Sorting is too slow just now, at $shown%. I’ll go on after your next message, or when you open me again.") }
                throw slow
            }
        } catch (failure: PartFailure) {
            current.update { it.copy(notice = "I couldn’t go on sorting: ${failure.message}") }
            throw failure
        }
    }

    /** Someone else is on, with another name and another voice, so the model reads the conversation again. */
    fun renamed() {
        comeBack()
        // He stands alone again, unless they are still at it.
        current.update { if (it.busy) it else it.copy(turns = emptyList()) }
        viewModelScope.launch { prepareVoice() }
        if (!current.value.busy) viewModelScope.launch { readAhead() }
    }

    private val moving = MutableSharedFlow<List<Move>>(extraBufferCapacity = 16)

    /** What the character on screen should do with his face now. */
    val moves = moving.asSharedFlow()

    /** Moves that wait until the voice has come to them. */
    private val later = ArrayList<Pair<Int, List<Move>>>()

    private fun move(moves: List<Move>, at: Int) {
        if (at == 0 || !current.value.aloud) moving.tryEmit(moves) else synchronized(later) { later += at to moves }
    }

    private fun due(spoken: Int) {
        val now = synchronized(later) { later.filter { it.first <= spoken }.also { later.removeAll(it.toSet()) } }
        for ((_, moves) in now) moving.tryEmit(moves)
    }

    private var shaping: Job? = null

    /** The character turns into [form], or back into himself. */
    private fun become(form: Form?) {
        shaping?.cancel()
        if (form == null) return current.update { it.copy(form = null) }
        shaping = viewModelScope.launch(Dispatchers.Default) {
            val shaped = Shaped(form.name, form.cloud(FORM_DOTS))
            ensureActive()
            current.update { it.copy(form = shaped) }
        }
    }

    /** The owner wants to see the character himself again. */
    fun comeBack() = become(null)

    private fun exchanges() = parts.history.entries.value.filter { it.usable }.map { Exchange(it.id, it.request, debateInShort(it.reply)) }

    /** What was said since the owner called, until the ears take it. */
    private var begun: Sound? = null

    /** When the owner called, and how often he went on since then without calling again. */
    private var calledAt = 0L
    private var wentOn = 0

    /** What was said to Jarvis while the phone was locked. It may not have been the owner, so nothing is learned from it. */
    private val fromStrangers = HashSet<Long>()

    private val locked get() = current.value.called && parts.calls.now.value.whenLocked != WhenLocked.Everything && jarvis.getSystemService(KeyguardManager::class.java).isDeviceLocked

    /** Jarvis was called by name. [sound] begins with the call, and belongs to the ears from now on. Only for the main thread. */
    fun called(callee: Callee, sound: Sound) {
        ready()
        begun = sound
        calledAt = System.currentTimeMillis()
        wentOn = 0
        current.update { it.copy(called = true, awaitsCall = false, notice = null) }
        meet(callee)
        jarvis.nearPc(true)
        viewModelScope.launch { prepareVoice() }
        viewModelScope.launch {
            // Something else came first, such as an alarm.
            delay(UNHEARD_MS)
            if (begun === sound) hangUp()
        }
    }

    /** The one whom the owner called comes on. */
    private fun meet(callee: Callee) {
        val next = Persona.entries.find { it.name == callee.name } ?: return
        if (next != jarvis.persona.value) jarvis.become(next)
    }

    /** Jarvis waits for his name again. */
    fun hangUp() {
        begun?.let { sound -> viewModelScope.launch { sound.end() } }
        begun = null
        if (!current.value.called) return
        current.update { it.copy(called = false, heard = "") }
        if (!current.value.visible) {
            jarvis.nearPc(false)
            rest()
        }
    }

    fun awaitsCall(on: Boolean) = current.update { it.copy(awaitsCall = on) }

    /**
     * Takes what the owner said.
     *
     * @param opens It begins with the call, in whatever way that was written down.
     */
    private suspend fun take(heard: String, opens: Boolean) {
        val callee = calledIn(heard)
        if (callee != null) meet(callee)
        if (!current.value.called) return send(withCall(heard), said = true)
        val request = if (opens || callee != null) afterCall(heard) else heard
        when {
            // Only his name, so now he listens to what the owner wants.
            request == null -> {
                wentOn = 0
                current.update { it.copy(heard = "") }
                Chime.Yes.play()
            }
            !opens && endsCall(request) || !opens && callee == null && ++wentOn > MOST_TURNS && !current.value.visible -> hangUp()
            else -> {
                if (callee != null) wentOn = 0
                if (!current.value.visible) viewModelScope.launch { Chime.Got.play() }
                send(request, said = true)
            }
        }
    }

    fun send(text: String) = send(text, said = false)

    private var writing: Job? = null

    /**
     * The owner writes [text]. When they stop for a moment Jarvis begins to think about it, as in a pause of somebody who speaks.
     *
     * @param sends The finger is on the button that sends it, so he begins at once.
     */
    fun writes(text: String, sends: Boolean) {
        val before = writing
        writing = null
        before?.cancel()
        // What was begun is for the request that was just sent.
        if (current.value.busy) return
        // What he has begun with is still right when nothing was written since.
        if (before != null && !sends) parts.assistant.expectNothing()
        if (text.trim().none(Char::isWhitespace)) return
        val rest = if (sends) 0 else parts.assistant.restBefore(text) ?: return
        writing = viewModelScope.launch {
            delay(rest)
            expect(text, opens = false)
        }
    }

    /** What Jarvis said at once the last time. */
    private var opening: String? = null

    /**
     * @param said It was said aloud, so the owner may only have paused.
     * @param opens Jarvis may say a word at once, before the answer.
     */
    private fun send(text: String, said: Boolean, opens: Boolean = said) {
        val request = text.trim()
        if (request.isEmpty() || current.value.busy || current.value.tries) return
        noticing?.cancel()
        writing?.cancel()
        pausing?.cancel()
        if (said) pausing = viewModelScope.launch {
            delay(GO_ON_MS)
            current.update { it.copy(said = false) }
        }
        current.update {
            it.copy(
                request = request, partial = "", picture = null, slow = false, searching = false, busy = true, spoken = if (it.aloud) 0 else null, said = said,
                notice = null, outcome = null, rings = null, tuning = null, turns = emptyList(),
            )
        }
        val words = if (opens && current.value.aloud && settings.getBoolean(OPENS, true)) openingFor(request, opening) else null
        words?.let { opening = it }
        if (!said && current.value.aloud) parts.waited = Waited.written(begun = parts.assistant.expected(request) != null)
        parts.voice.openWith(words)
        viewModelScope.launch {
            try {
                val lastAlert = withContext(Dispatchers.IO) { newestAlert()?.id ?: 0 }
                reading.join()
                val id = parts.assistant.expected(request) ?: nextId()
                val forgotten = parts.history.timesForgotten
                val model = current.value.chosen?.name
                val attached = current.value.attached
                // The next request may be about something else.
                (attached as? Attached.Paper)?.let { paper -> current.update { it.copy(attached = paper.copy(fresh = false)) } }
                val showing = parts.history.entries.value.lastOrNull()?.picture
                val stranger = locked
                if (stranger) fromStrangers += id
                val assistant = if (stranger) parts.stranger else parts.assistant
                val before = exchanges().let { all -> if (stranger) all.filter { it.id >= calledAt } else all }
                // Away from the thread that moves the screen, because reading a request and making a picture both take a while.
                val outcome = withContext(Dispatchers.Default) { assistant.answer(id, request, before, current.value.aloud, showing.takeUnless { stranger }, attached.takeUnless { stranger }, current.value.form?.name) { progress ->
                    when (progress) {
                        Progress.Slow -> current.update { it.copy(slow = true) }
                        is Progress.Searching -> current.update { it.copy(searching = progress.now) }
                        is Progress.Reading -> current.update { it.copy(reading = progress.part to progress.of, slow = false) }
                        is Progress.Partial -> {
                            parts.waited?.written()
                            current.update { it.copy(partial = progress.text, slow = false, searching = false, reading = null) }
                        }
                        // Whoever was something else is himself again for this.
                        is Progress.Speaks -> current.update { it.copy(turns = it.turns + progress, form = null) }
                        is Progress.Moving -> move(progress.moves, progress.at)
                        is Progress.Forming -> become(progress.form)
                        is Progress.Drawing -> {
                            Drawn.add(progress.picture)
                            shaping?.cancel()
                            current.update { it.copy(picture = progress.picture, form = null, slow = false) }
                        }
                        is Progress.Spoken -> {
                            due(progress.characters)
                            current.update {
                                // Only whole words, because each change builds the screen again.
                                val text = if (it.request == null) it.entries.lastOrNull()?.reply.orEmpty() else it.partial
                                it.copy(spoken = if (progress.characters > text.length) progress.characters else wholeWord(text, progress.characters))
                            }
                        }
                        // What was asked so far is asked again with the rest of it.
                        is Progress.Finished -> if (current.value.goesOn.isNullOrEmpty()) {
                            add(id, request, progress.outcome, parts.pc.side.answered ?: model, parts.history.timesForgotten > forgotten, lastAlert)
                        }
                        Progress.VoiceFailed -> current.update {
                            it.copy(spoken = null, notice = "Jarvis couldn’t speak that. Check the phone’s text-to-speech settings.")
                        }
                    }
                } }
                save()
                // The model has not read what an action or a picture added, and a long chat has to be opened again. Both are done before anybody waits for them.
                if (current.value.goesOn == null) {
                    viewModelScope.launch { readAhead() }
                    noticeSoon()
                }
                // A question of his own wants an answer.
                if (current.value.called && current.value.goesOn == null && !parts.calls.now.value.goesOn && outcome !is Outcome.NeedsClarification && !outcome.text.trimEnd().endsWith('?')) hangUp()
            } finally {
                due(Int.MAX_VALUE)
                parts.voice.openWith(null)
                current.update { it.copy(request = null, partial = "", picture = null, slow = false, searching = false, reading = null, busy = false, spoken = null) }
            }
        }
    }

    private fun nextId() = maxOf(System.currentTimeMillis(), (parts.history.entries.value.lastOrNull()?.id ?: 0) + 1)

    /** The owner may have finished with [heard], so Jarvis begins to think about it. Nobody notices unless they have. */
    private fun expect(heard: String, opens: Boolean) {
        val now = current.value
        if (now.busy || now.tries || now.attached != null || now.form != null || locked) return
        val request = (if (now.called && (opens || calledIn(heard) != null)) afterCall(heard) else heard)?.trim() ?: return
        parts.assistant.expect(nextId(), request, exchanges(), now.aloud)
    }

    private fun add(id: Long, request: String, outcome: Outcome, model: String?, forgot: Boolean, lastAlert: Long) {
        val answered = outcome as? Outcome.Answered
        val entry = if (forgot) {
            // Both the request and the reply repeat what was forgotten, so only the notice shows them, once.
            ChatEntry(id, "(removed)", "I’ve forgotten it, and removed it from this chat.", null, System.currentTimeMillis(), usable = false)
        } else {
            ChatEntry(
                id, request, outcome.text, model.takeIf { answered != null }, System.currentTimeMillis(),
                answered?.sources.orEmpty(), usable = answered != null || outcome is Outcome.Succeeded,
                // If he stops Jarvis half-way, what was drawn stays.
                picture = answered?.picture ?: current.value.picture?.source,
            )
        }
        parts.history.add(entry)
        current.update {
            it.copy(
                entries = parts.history.entries.value, request = null, partial = "", picture = null, slow = false, searching = false,
                notice = if (forgot) outcome.text else it.notice,
                outcome = outcome, rings = newestAlert()?.takeIf { alert -> outcome is Outcome.Succeeded && alert.id > lastAlert }?.dueMs,
            )
        }
    }

    /** Alerts are numbered in the order they were set. */
    private fun newestAlert() = try {
        alerts.waiting().maxByOrNull { it.id }
    } catch (_: PartFailure) {
        null
    }

    /**
     * From 0 to 1: Jarvis's voice while it speaks, and the owner's while it listens. His face reads it for every
     * frame, so it stays out of [state], where each change would build the screen again.
     */
    fun loudness() = loudness(0)

    /** The same for a picture that is seen [ahead] ns from now. Only what Jarvis says himself is known so early. */
    fun loudness(ahead: Long) = maxOf(parts.voice.mouth.loudness(ahead) ?: parts.voice.level.value, microphoneLevel)

    @Volatile private var microphoneLevel = 0f

    /** The mouth [ahead] ns from now and the look on the face, as [dev.jarvis.astra63.core.speaking.Mouth.now] gives them, or null. */
    fun mouth(ahead: Long): FloatArray? = parts.voice.mouth.now(ahead = ahead)

    private suspend fun save() {
        try {
            withContext(Dispatchers.IO) { parts.history.save() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            current.update { it.copy(notice = "Jarvis couldn’t save this chat. Free some storage.") }
        }
    }

    private var pausing: Job? = null

    /** The owner goes on with his request, so the answer to the first half of it stops. */
    private fun goOn() {
        pausing?.cancel()
        current.update { it.copy(goesOn = it.request.orEmpty(), heard = "") }
        silence()
    }

    /** Asks for everything at once that the owner said [before] a pause and after it. [more] is empty when that was nothing after all. */
    private fun askAll(before: String, more: String) = viewModelScope.launch {
        current.first { !it.busy }
        current.update { it.copy(goesOn = null, heard = "") }
        // He may only want silence.
        if (more.isEmpty() || !endsCall(more)) send(if (more.isEmpty()) before else goneOn(before, more), said = true, opens = false)
    }

    private suspend fun listen() {
        val sound = begun
        begun = null
        val ears = parts.ears() ?: return sound?.end() ?: Unit
        val began = SystemClock.elapsedRealtime()
        val lastSaid = if (sound == null && current.value.aloud) current.value.entries.lastOrNull()?.reply.orEmpty() else ""
        var opens = sound != null
        var since = 0L
        // Whether someone is speaking now, or null until the ears are open.
        val speaks = MutableStateFlow<Boolean?>(null)
        val patience = if (!current.value.called) null else viewModelScope.launch {
            speaks.collectLatest {
                if (it == false) {
                    do {
                        current.first { now -> !now.busy }
                        delay(PATIENCE_MS)
                    } while (current.value.busy)
                    hangUp()
                }
            }
        }
        val hears: (HearingEvent) -> Unit = hears@{ heard ->
            if (heard == HearingEvent.SpeechStarted) since = Waited.clock()
            val thinks = current.value.busy || current.value.goesOn != null
            val event = parts.waited?.takeIf { thinks }?.let { waited -> heard.with { waited.withoutOpening(it, since) } } ?: heard
            // While Jarvis thinks, only more of the same request counts.
            if (current.value.busy && current.value.goesOn == null && event !is HearingEvent.Level) {
                val words = (event as? HearingEvent.Partial)?.text ?: (event as? HearingEvent.Heard)?.text ?: return@hears
                // What comes from the loudspeaker isn't the owner's.
                if (!goesOn(words) || parts.waited?.spoke == true) return@hears
                goOn()
            }
            val before = current.value.goesOn
            when (event) {
                is HearingEvent.Level -> {
                    microphoneLevel = event.value
                    speaks.compareAndSet(null, false)
                    if (!current.value.listening) current.update { it.copy(listening = true) }
                }
                HearingEvent.SpeechStarted -> speaks.value = true
                is HearingEvent.Likely -> expect(if (before == null) event.text else goneOn(before, event.text), opens)
                HearingEvent.GoesOn -> parts.assistant.expectNothing()
                is HearingEvent.Partial -> {
                    current.update { it.copy(heard = if (before == null || event.text.isEmpty()) event.text else goneOn(before, event.text)) }
                    if (event.text.isEmpty()) {
                        speaks.value = false
                        parts.assistant.expectNothing()
                        if (before != null) return@hears askAll(before, "").let { }
                        // Nothing but the call, and not even that could be written down.
                        if (opens) viewModelScope.launch { take("", opens = true) }
                        opens = false
                    }
                }
                is HearingEvent.Heard -> {
                    speaks.value = false
                    val whole = if (before == null) event.text else goneOn(before, event.text)
                    parts.waited = Waited(event.quietMs, event.lateMs, parts.assistant.expected(whole) != null)
                    val first = opens
                    opens = false
                    if (before != null) return@hears askAll(before, event.text).let { }
                    // The last words of his reply can still be in the room when the microphone opens for the owner.
                    if (SystemClock.elapsedRealtime() - began > ECHO_MS || !echoes(event.text, lastSaid)) viewModelScope.launch { take(event.text, first) } else current.update { it.copy(heard = "") }
                }
            }
        }
        try {
            val silence = settings.getInt(SILENCE, DEFAULT_SILENCE_MS)
            if (sound != null) ears.listen(silence, sound, hears) else ears.listen(silence, hears)
        } catch (failure: PartFailure) {
            if (current.value.called) hangUp()
            // Leave the owner's choice saved, so Jarvis listens again next time.
            current.update { it.copy(microphone = false, notice = failure.message) }
        } finally {
            patience?.cancel()
            microphoneLevel = 0f
            current.update { it.copy(listening = false, heard = "", goesOn = null) }
            if (!current.value.busy) parts.assistant.expectNothing()
        }
    }

    /** Listens for the owner while Jarvis speaks, and stops him when it hears more than an echo. */
    private suspend fun overhear() {
        val ears = parts.ears() ?: return
        val judge = Interruption { current.value.partial.ifEmpty { current.value.entries.lastOrNull()?.reply.orEmpty() } }
        var cut = false
        try {
            ears.overhear(settings.getInt(SILENCE, DEFAULT_SILENCE_MS), { cut }) { event ->
                when (event) {
                    is HearingEvent.Level -> if (cut) microphoneLevel = event.value
                    HearingEvent.SpeechStarted, is HearingEvent.Likely, HearingEvent.GoesOn -> Unit
                    is HearingEvent.Partial -> if (cut) {
                        if (event.text.isEmpty()) current.update { it.copy(interrupting = false, heard = "") }
                        else current.update { it.copy(heard = judge.request(event.text) ?: event.text) }
                    } else if (current.value.busy && judge.cuts(event.text)) {
                        cut = true
                        current.update { it.copy(interrupting = true, listening = true) }
                        silence()
                    }
                    is HearingEvent.Heard -> if (cut || current.value.busy && judge.cuts(event.text)) {
                        cut = false
                        val request = judge.request(event.text)
                        silence()
                        viewModelScope.launch {
                            current.first { !it.busy }
                            current.update { it.copy(interrupting = false, heard = "") }
                            if (request != null) take(request, opens = false)
                        }
                    }
                }
            }
        } catch (_: PartFailure) {
            // He can still be stopped with a tap, and the microphone is tried again when it is the owner's turn.
            current.update { it.copy(overhears = false) }
        } finally {
            microphoneLevel = 0f
            current.update { it.copy(listening = false, heard = "", interrupting = false) }
        }
    }

    private enum class Ear { Shut, Turn, Over }

    fun setMicrophone(on: Boolean) {
        settings.edit().putBoolean(MICROPHONE, on).apply()
        if (!on) hangUp()
        current.update { it.copy(microphone = on, notice = null) }
    }

    /** Opens a photo or file for the next request. It is never saved. */
    fun attach(uri: Uri) {
        if (current.value.attaching) return
        current.update { it.copy(attaching = true, notice = null) }
        viewModelScope.launch {
            try {
                val attached = withContext(Dispatchers.IO) { readAttached(getApplication(), uri) }
                val chosen = current.value.chosen
                val blind = attached is Attached.Photo && chosen != null && !chosen.sees && current.value.onPc?.sees != true
                val eyes = current.value.installed.filter { it.sees }.ifEmpty { JarvisModels.filter { it.sees } }
                current.update {
                    it.copy(attached = attached, notice = if (blind) "${chosen?.name} can’t look at photos. Tap its name below and choose ${eyes.joinToString(" or ") { model -> model.name }}." else null)
                }
            } catch (failure: PartFailure) {
                current.update { it.copy(notice = failure.message) }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { forgetCameraFile(getApplication()) }
                current.update { it.copy(attaching = false) }
            }
        }
    }

    /** Words shared from another app. */
    fun attach(text: String) = current.update { it.copy(attached = Attached.Paper("Shared text", text.take(100_000)), notice = null) }

    fun detach() = current.update { it.copy(attached = null) }

    /** The owner has been asked for something that a question needs. */
    val calendarWishes = parts.diary.wishes

    /** Android has asked the owner whether Jarvis may read the calendar. Yes answers the question that needed it. */
    fun calendarAnswered(allowed: Boolean) {
        if (!allowed) return tell("I can’t answer questions about your calendar without this. You can allow it later in the phone’s settings, under Apps, Jarvis, Permissions.")
        val request = parts.history.entries.value.lastOrNull()?.request ?: return
        // Jarvis may still be saying why it asked.
        stop()
        viewModelScope.launch {
            current.first { !it.busy }
            send(request)
        }
    }

    fun tell(notice: String) = current.update { it.copy(notice = notice) }

    fun stop() {
        stopTrying()
        silence()
    }

    private fun silence() {
        parts.assistant.stop()
        parts.stranger.stop()
    }

    /** The owner has read what the search for the fastest setup found. */
    fun dismissTuning() = current.update { it.copy(tuning = null) }

    fun dismissMissed() {
        current.update { it.copy(missed = null) }
        viewModelScope.launch(Dispatchers.IO) { JarvisAlerts.clearMissed(getApplication()) }
    }

    fun stopAlerts() {
        viewModelScope.launch(Dispatchers.IO) { alerts.stop() }
    }

    fun snoozeAlerts() {
        viewModelScope.launch {
            try {
                withContext(Dispatchers.IO) { alerts.snooze() }
            } catch (failure: PartFailure) {
                current.update { it.copy(notice = failure.message) }
            }
        }
    }

    fun setSpeaks(speaks: Boolean) {
        settings.edit().putBoolean(SPEAKS, speaks).apply()
        current.update { it.copy(speaks = speaks) }
    }

    fun clear() {
        if (current.value.busy) return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { parts.history.clear() }
            comeBack()
            current.update { it.copy(attached = null, notice = null, outcome = null, rings = null, turns = emptyList()) }
            readAhead()
        }
    }

    companion object {
        /** About as many as he has himself. */
        private const val FORM_DOTS = 48_000

        const val SILENCE = "silence_ms"

        /** Whether the owner can talk over Jarvis. */
        const val OVERHEARS = "listens_while_speaking"

        /** Whether Jarvis says a word at once after a spoken request, while he thinks. */
        const val OPENS = "opens_with_a_word"
        private const val TOLD_SHARP = "told_sharp_hearing"
        private const val TOLD_PROBLEM = "told_voice_problem"
        private const val TOLD_VOICES = "told_own_voices"
        const val DEFAULT_SILENCE_MS = 500

        /** Sorting the memory takes the language model a few seconds a step, which a battery feels. */
        private const val FEW_STEPS = 3
        private const val SORT_ATTEMPTS = 4

        /** For so long after the microphone has opened, what it hears may be the end of his own reply. */
        private const val ECHO_MS = 6_000
        private const val MICROPHONE = "microphone"

        /** The newest message in which Jarvis has looked for personal things. */
        private const val NOTICED = "noticed_up_to"
        private const val QUIET_MS = 15_000L

        /** The owner waits for this one. */
        private const val SOON_MS = 2_000L

        /** So long after a call or an answer Jarvis waits for more. */
        private const val PATIENCE_MS = 8_000L

        /** For so long after a request the owner may still go on with it. */
        private const val GO_ON_MS = 4_000L

        /** So often somebody can go on without calling him again. Otherwise a television could keep him talking all night. */
        private const val MOST_TURNS = 6
        private const val UNHEARD_MS = 5_000L
        private const val REST_AFTER_MS = 10 * 60_000L
        private const val STAYS_MS = 60 * 60_000L
        private const val SPEAKS = "speak_replies"
    }
}
