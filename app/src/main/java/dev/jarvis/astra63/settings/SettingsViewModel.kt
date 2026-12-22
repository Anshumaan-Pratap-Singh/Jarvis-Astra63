package dev.jarvis.astra63.settings

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.core.DownloadFailure
import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.knowledge.PackOffer
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class SettingsState(
    val pack: PackOffer? = null,
    val unfinished: PackOffer? = null,
    val offers: List<PackOffer> = emptyList(),
    /** Bytes of the pack downloaded so far, or null when nothing is downloading. */
    val packBytes: Long? = null,
    val webSearch: Boolean = false,
    val hasKey: Boolean = false,
    val busy: Boolean = false,
    val message: String? = null,
)

/** Everything in Settings that takes time: the Wikipedia pack and the web search key. */
internal class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val packs = (app as JarvisApp).parts.knowledge.packs
    private val web = app.parts.knowledge.webSearch
    private val current = MutableStateFlow(SettingsState(webSearch = web.enabled, hasKey = web.hasKey))
    val state = current.asStateFlow()
    private var job: Job? = null

    fun open() {
        viewModelScope.launch { refresh() }
    }

    private suspend fun refresh() {
        val (pack, unfinished) = withContext(Dispatchers.IO) { packs.installed() to packs.unfinished() }
        current.update { it.copy(pack = pack, unfinished = unfinished, webSearch = web.enabled, hasKey = web.hasKey) }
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
        "Your key is removed and web search is off."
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
                current.update { it.copy(busy = false, packBytes = null, message = shown) }
                viewModelScope.launch { refresh() }
            }
        }
    }
}
