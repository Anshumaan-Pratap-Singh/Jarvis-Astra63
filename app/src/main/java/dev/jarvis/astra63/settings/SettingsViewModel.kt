package dev.jarvis.astra63.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.Parts
import dev.jarvis.astra63.chat.ChatViewModel
import dev.jarvis.astra63.core.DownloadFailure
import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.knowledge.PackOffer
import dev.jarvis.astra63.core.speaking.BritishSpeaker
import dev.jarvis.astra63.speaking.BritishTalker
import dev.jarvis.astra63.look.FrameCount
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class SettingsState(
    val pack: PackOffer? = null,
    val unfinished: PackOffer? = null,
    val offers: List<PackOffer> = emptyList(),
    /** Bytes of the pack downloaded so far, or null when nothing is downloading. */
    val packBytes: Long? = null,
    val hearing: Boolean = false,
    val hearingBytes: Long? = null,
    val meaning: Boolean = false,
    val meaningBytes: Long? = null,
    val silenceMs: Int = ChatViewModel.DEFAULT_SILENCE_MS,
    val speed: Float = Parts.DEFAULT_SPEED,
    /** Describes the voice in use once it has been heard. */
    val voice: String? = null,
    val speaker: BritishSpeaker = BritishSpeaker.George,
    val ownVoice: Boolean = false,
    val voiceBytes: Long? = null,
    /** How speech and the screen have been doing, in numbers. */
    val report: List<String> = emptyList(),
    val webSearch: Boolean = false,
    val hasKey: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
)

/** Everything in Settings that takes time: downloads and the web search key. */
internal class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val parts = (app as JarvisApp).parts
    private val packs = parts.knowledge.packs
    private val web = parts.knowledge.webSearch
    private val saved = parts.settings
    private val current = MutableStateFlow(
        SettingsState(
            webSearch = web.enabled, hasKey = web.hasKey,
            speed = saved.getFloat(Parts.SPEED, Parts.DEFAULT_SPEED),
            speaker = BritishSpeaker.named(saved.getString(Parts.SPEAKER, null)),
            silenceMs = saved.getInt(ChatViewModel.SILENCE, ChatViewModel.DEFAULT_SILENCE_MS),
        )
    )
    val state = current.asStateFlow()
    private var job: Job? = null

    fun open() {
        viewModelScope.launch { refresh() }
    }

    private suspend fun refresh() {
        val (pack, unfinished) = withContext(Dispatchers.IO) { packs.installed() to packs.unfinished() }
        val hearing = parts.hearing.installed() != null
        val meaning = parts.meaningDownload.installed() != null
        val ownVoice = parts.voiceDownload.installed() != null
        current.update {
            it.copy(pack = pack, unfinished = unfinished, hearing = hearing, meaning = meaning, ownVoice = ownVoice, webSearch = web.enabled, hasKey = web.hasKey, report = report())
        }
    }

    private fun report() = listOfNotNull(
        parts.voice.lastReply?.let { "Last speech: $it" } ?: "Speech: nothing spoken yet.",
        parts.voice.ownVoiceProblem,
        FrameCount.describe(),
    )

    fun installHearing() = work("Downloading speech recognition…") {
        current.update { it.copy(hearingBytes = parts.hearing.downloadedBytes()) }
        parts.hearing.download { progress ->
            if (progress is DownloadProgress.Transferring) current.update { it.copy(hearingBytes = progress.bytes) }
        }
        "Jarvis can listen now. Tap Talk in the chat."
    }

    fun removeHearing() = work("Removing speech recognition…") {
        parts.closeEars()
        parts.hearing.delete()
        "Speech recognition removed."
    }

    fun installMeaning() = work("Downloading better memory search…") {
        current.update { it.copy(meaningBytes = parts.meaningDownload.downloadedBytes()) }
        parts.meaningDownload.fetch { progress ->
            if (progress is DownloadProgress.Transferring) current.update { it.copy(meaningBytes = progress.bytes) }
        }
        current.update { it.copy(meaningBytes = null, message = "Reading your memories…") }
        parts.startMeaning()
        "Better memory search is on."
    }

    fun removeMeaning() = work("Removing better memory search…") {
        parts.removeMeaning()
        "Better memory search removed. Jarvis still searches your memories by their words."
    }

    fun setSpeed(speed: Float) {
        saved.edit().putFloat(Parts.SPEED, speed).apply()
        current.update { it.copy(speed = speed) }
    }

    fun setSpeaker(speaker: BritishSpeaker) {
        saved.edit().putString(Parts.SPEAKER, speaker.name).apply()
        current.update { it.copy(speaker = speaker) }
    }

    fun installVoice() = work("Downloading the British voice…") {
        current.update { it.copy(voiceBytes = parts.voiceDownload.downloadedBytes()) }
        parts.voiceDownload.fetch { progress ->
            if (progress is DownloadProgress.Transferring) current.update { it.copy(voiceBytes = progress.bytes) }
        }
        "The British voice is ready. Tap Hear the voice. The first time takes a few seconds."
    }

    fun removeVoice() = work("Removing the British voice…") {
        parts.voice.close()
        parts.voiceDownload.delete()
        current.update { it.copy(voice = null) }
        "Jarvis now uses your phone’s voice."
    }

    fun tryVoice() = work("Speaking…") {
        parts.voice.ownVoiceProblem = null
        val voice = parts.voice.prepare()
        val advice = when {
            voice is BritishTalker -> " It makes speech ${"%.1f".format(Locale.UK, voice.pace)} times faster than you hear it."
            parts.voice.ownVoiceProblem != null -> " ${parts.voice.ownVoiceProblem}"
            !voice.british -> " Download the British voice for a better one."
            else -> ""
        }
        current.update { it.copy(voice = "Using ${voice.name}.$advice") }
        // The words arrive about as fast as a model writes them.
        parts.voice.speak(flow {
            for (word in "Hello, this is how I sound. I start speaking after the first few words, and carry on while the rest is written.".split(" ")) {
                emit("$word ")
                delay(110)
            }
        })
        null
    }

    fun setSilence(ms: Int) {
        saved.edit().putInt(ChatViewModel.SILENCE, ms).apply()
        current.update { it.copy(silenceMs = ms) }
    }

    fun findPacks() = work("Asking Kiwix for the newest packs…") {
        val offers = packs.offers()
        current.update { it.copy(offers = offers) }
        null
    }

    fun install(offer: PackOffer) = work("Downloading Wikipedia…") {
        current.update { it.copy(packBytes = packs.downloadedBytes(offer)) }
        packs.install(offer) { progress ->
            when (progress) {
                is DownloadProgress.Transferring -> current.update { it.copy(packBytes = progress.bytes) }
                DownloadProgress.Verifying -> current.update { it.copy(message = "Checking and indexing the pack…") }
            }
        }
        current.update { it.copy(offers = emptyList()) }
        "Wikipedia is ready to use offline."
    }

    fun removePack() = work("Removing Wikipedia…") {
        packs.remove()
        "Wikipedia removed."
    }

    fun setWebSearch(on: Boolean) {
        web.enabled = on
        current.update { it.copy(webSearch = on) }
    }

    fun saveKey(key: String) = work("Saving your key…") {
        web.saveKey(key)
        web.enabled = true
        "Web search is on."
    }

    fun removeKey() = work("Removing your key…") {
        web.removeKey()
        "Your key is removed. Web search still works without one, with a lower limit."
    }

    fun cancel() {
        job?.cancel()
    }

    /** Runs one task at a time. [task] returns what to tell the owner, or null for nothing. */
    private fun work(starting: String, task: suspend () -> String?) {
        if (current.value.busy) return
        current.update { it.copy(busy = true, message = starting) }
        job = viewModelScope.launch {
            var message: String? = null
            try {
                message = task()
            } catch (cancelled: CancellationException) {
                message = "Stopped. You can carry on later."
                throw cancelled
            } catch (failure: PartFailure) {
                message = failure.message
            } catch (failure: DownloadFailure) {
                message = failure.message
            } catch (_: IOException) {
                message = "The connection failed. Check it, then try again."
            } finally {
                val shown = message
                current.update { it.copy(busy = false, packBytes = null, hearingBytes = null, meaningBytes = null, voiceBytes = null, message = shown) }
                viewModelScope.launch { refresh() }
            }
        }
    }
}
