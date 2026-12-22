package dev.jarvis.astra63.chat

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.actions.JarvisAlerts
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.LocalModel
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Progress
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class ChatState(
    val entries: List<ChatEntry> = emptyList(),
    val installed: List<LocalModel> = emptyList(),
    val chosen: LocalModel? = null,
    val brain: BrainState = BrainState.Unloaded,
    /** The request being answered. */
    val request: String? = null,
    val partial: String = "",
    val slow: Boolean = false,
    /** Thinking or speaking. */
    val busy: Boolean = false,
    val speaks: Boolean = true,
    val notice: String? = null,
    /** Alerts that went off while the phone was off or Jarvis was stopped. Shown until dismissed. */
    val missed: String? = null,
    val ringing: List<Alert> = emptyList(),
)

internal class ChatViewModel(app: Application) : AndroidViewModel(app) {
    private val parts = (app as JarvisApp).parts
    private val settings = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val current = MutableStateFlow(ChatState(speaks = settings.getBoolean(SPEAKS, true)))
    val state = current.asStateFlow()

    private val reading = viewModelScope.launch {
        val entries = withContext(Dispatchers.IO) { parts.history.read() }
        current.update { it.copy(entries = entries) }
    }
    private var loading: Job? = null
    private val alerts = JarvisAlerts.book(app)

    init {
        viewModelScope.launch { parts.brain.state.collect { brain -> current.update { it.copy(brain = brain) } } }
        viewModelScope.launch { alerts.ringing.collect { ringing -> current.update { it.copy(ringing = ringing) } } }
    }

    /** Call whenever the chat comes on screen. Models may have been added, deleted or unloaded since. */
    fun open() {
        val installed = JarvisModels.filter { parts.downloads.getValue(it.id).installed() != null }
        val saved = settings.getString(MODEL, null)
        val chosen = installed.find { it.id == saved } ?: installed.firstOrNull()
        current.update { it.copy(installed = installed, chosen = chosen) }
        if (chosen != null) load(chosen)
        viewModelScope.launch {
            // Android forgets alarms after a force stop, so set them again every time.
            val missed = withContext(Dispatchers.IO) { JarvisAlerts.restore(getApplication()) }
            current.update { it.copy(missed = missed) }
        }
        viewModelScope.launch {
            try {
                parts.voice.prepare()
            } catch (failure: PartFailure) {
                if (current.value.speaks) current.update { it.copy(notice = failure.message) }
            }
        }
    }

    /** Call when the app leaves the screen. A reply in progress still finishes. */
    fun leave() {
        if (!current.value.busy) parts.voice.close()
    }

    /** Switches model in the middle of a conversation. The new model reads the same recent exchanges. */
    fun choose(model: LocalModel) {
        if (model == current.value.chosen && parts.brain.state.value !is BrainState.Failed) return
        parts.assistant.stop()
        settings.edit().putString(MODEL, model.id).apply()
        current.update { it.copy(chosen = model, notice = null) }
        load(model)
    }

    private fun load(model: LocalModel) {
        val file = parts.downloads.getValue(model.id).installed() ?: return
        loading?.cancel()
        loading = viewModelScope.launch {
            parts.brain.load(model, file)
            reading.join()
            readAhead()
        }
    }

    private suspend fun readAhead() {
        if (parts.brain.state.value is BrainState.Ready) parts.assistant.prepare(exchanges())
    }

    private fun exchanges() = current.value.entries.filter { it.usable }.map { Exchange(it.id, it.request, it.reply) }

    fun send(text: String) {
        val request = text.trim()
        if (request.isEmpty() || current.value.busy) return
        current.update { it.copy(request = request, partial = "", slow = false, busy = true, notice = null) }
        viewModelScope.launch {
            try {
                reading.join()
                val id = maxOf(System.currentTimeMillis(), (current.value.entries.lastOrNull()?.id ?: 0) + 1)
                val model = current.value.chosen?.name
                val outcome = parts.assistant.answer(id, request, exchanges(), current.value.speaks) { progress ->
                    when (progress) {
                        Progress.Slow -> current.update { it.copy(slow = true) }
                        is Progress.Partial -> current.update { it.copy(partial = progress.text, slow = false) }
                        is Progress.Finished -> add(id, request, progress.outcome, model)
                        Progress.VoiceFailed -> current.update {
                            it.copy(notice = "Jarvis couldn’t speak that. Check the phone’s text-to-speech settings.")
                        }
                    }
                }
                save()
                // The model has not read what an action added, so let it catch up in the background.
                if (outcome !is Outcome.Answered) viewModelScope.launch { readAhead() }
            } finally {
                current.update { it.copy(request = null, partial = "", slow = false, busy = false) }
            }
        }
    }

    private fun add(id: Long, request: String, outcome: Outcome, model: String?) {
        val answered = outcome as? Outcome.Answered
        val entry = ChatEntry(
            id, request, outcome.text, model.takeIf { answered != null }, System.currentTimeMillis(),
            answered?.sources.orEmpty(), usable = answered != null || outcome is Outcome.Succeeded,
        )
        current.update { it.copy(entries = it.entries + entry, request = null, partial = "", slow = false) }
    }

    private suspend fun save() {
        try {
            val kept = withContext(Dispatchers.IO) { parts.history.write(current.value.entries) }
            current.update { it.copy(entries = kept) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: IOException) {
            current.update { it.copy(notice = "Jarvis couldn’t save this chat. Free some storage.") }
        }
    }

    fun stop() = parts.assistant.stop()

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
            current.update { it.copy(entries = emptyList(), notice = null) }
            readAhead()
        }
    }

    private companion object {
        const val MODEL = "chat_model"
        const val SPEAKS = "speak_replies"
    }
}
