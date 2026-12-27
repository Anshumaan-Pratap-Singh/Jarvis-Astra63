package dev.jarvis.astra63.knowledge

import android.content.Context
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.knowledge.looksLikeTavilyKey
import dev.jarvis.astra63.settings.LockedText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The web search switch, off by default, and the owner's own Tavily key, which is optional. The key is stored
 * encrypted. Never log or display a saved key.
 */
class WebSearchSettings(context: Context) {
    private val saved = context.getSharedPreferences("web_search", Context.MODE_PRIVATE)
    private val locked = LockedText(saved, KEY, KEY)

    init {
        // Up to version 0.3 web search used Brave, whose keys are no use to Tavily.
        if (saved.contains("brave_key")) saved.edit().clear().apply()
    }

    var enabled: Boolean
        get() = saved.getBoolean(ENABLED, false)
        set(value) = saved.edit().putBoolean(ENABLED, value).apply()

    val hasKey: Boolean get() = locked.exists

    /** Throws [PartFailure] when [key] can't be a Tavily key or can't be saved safely. */
    suspend fun saveKey(key: String) = withContext(Dispatchers.IO) {
        val trimmed = key.trim()
        if (!looksLikeTavilyKey(trimmed)) throw PartFailure("That doesn’t look like a Tavily key. They start with “tvly-”.")
        if (!locked.write(trimmed)) throw PartFailure("Saraswati couldn’t save your key safely, so it wasn’t kept.")
    }

    suspend fun removeKey() = withContext(Dispatchers.IO) { locked.remove() }

    /**
     * For [dev.jarvis.astra63.core.knowledge.WebSearch]: the owner's key, or null to search without one. Throws
     * [PartFailure] when it may not search.
     */
    suspend fun key(): String? = withContext(Dispatchers.IO) {
        if (!enabled) throw PartFailure("Web search is switched off. You can turn it on in settings.")
        if (!locked.exists) return@withContext null
        locked.read() ?: throw PartFailure("Saraswati couldn’t read your Tavily key. Remove it in settings, or add it again.")
    }

    private companion object {
        const val ENABLED = "enabled"
        const val KEY = "tavily_key"
    }
}
