package dev.jarvis.astra63.settings

import com.google.gson.Gson
import com.google.gson.JsonParseException
import dev.jarvis.astra63.BuildConfig
import dev.jarvis.astra63.chat.ChatEntry
import dev.jarvis.astra63.chat.HistoryFile
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.memory.LongTermMemory

private const val KIND = "jarvis-backup"
private const val SCHEMA = 1

/** The file. Another part of Jarvis can add a field of its own, and older versions ignore it. */
private class Saved(
    val kind: String?, val schema: Int, val version: String?, val savedAtMs: Long,
    val chat: List<ChatEntry?>?, val memories: List<Memory?>?,
)

/** Puts the chat and the memories into one file, and back. Keys, models and settings are left out. */
internal class Backup(
    private val history: HistoryFile,
    private val memories: suspend () -> List<Memory>,
    /** Returns how many of them were new. */
    private val addMemories: suspend (List<Memory>) -> Int,
) {
    constructor(history: HistoryFile, memory: LongTermMemory) : this(history, { memory.search("", Int.MAX_VALUE) }, memory::restore)

    suspend fun text(): String {
        history.load()
        val saved = Saved(KIND, SCHEMA, BuildConfig.VERSION_NAME, System.currentTimeMillis(), history.entries.value, memories())
        return Gson().toJson(saved)
    }

    /** Adds what is missing, and returns what to tell the owner. Nothing that is here now is lost. */
    suspend fun restore(text: String): String {
        val saved = try {
            Gson().fromJson(text, Saved::class.java)
        } catch (_: JsonParseException) {
            null
        }
        if (saved?.kind != KIND) throw PartFailure("That isn’t a Jarvis backup, so nothing was restored.")
        if (saved.schema > SCHEMA) throw PartFailure("A newer version of Jarvis made this backup. Update the app to restore it.")
        val chat = history.restore(saved.chat.orEmpty().mapNotNull { it?.whole() })
        val remembered = addMemories(saved.memories.orEmpty().mapNotNull { it?.whole() })
        if (chat + remembered == 0) return "Everything in that backup is already here."
        return "Restored ${count(remembered, "memory", "memories")} and ${count(chat, "message", "messages")} from the chat."
    }

    private fun count(number: Int, one: String, many: String) = "$number ${if (number == 1) one else many}"
}

// Gson fills these in without their constructors, so a field that a file leaves out is null whatever its type says.
@Suppress("SENSELESS_COMPARISON", "USELESS_ELVIS")
private fun ChatEntry.whole() = if (id <= 0 || request == null || reply == null) null else copy(sources = (sources ?: emptyList()).filterNotNull().filter { it.title != null && it.detail != null })

@Suppress("SENSELESS_COMPARISON")
private fun Memory.whole() = takeIf { id != null && text != null && createdAtMs >= 0 }
