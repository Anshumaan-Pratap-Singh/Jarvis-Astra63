package dev.jarvis.astra63.chat

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.reflect.TypeToken
import dev.jarvis.astra63.benchmark.toJson
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Source
import dev.jarvis.astra63.core.memory.repeats
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** A finished request as the owner sees it. */
internal data class ChatEntry(
    val id: Long,
    val request: String,
    val reply: String,
    val model: String?,
    val atMs: Long,
    val sources: List<Source> = emptyList(),
    /** Whether later requests may refer to it. Failures would only confuse the model. */
    val usable: Boolean = true,
    /** What Jarvis drew, in the picture language. Chats saved before 0.4.0 have none. */
    val picture: String? = null,
)

/**
 * The shared conversation, kept only in the app's private storage.
 * The oldest entries are dropped once there are more than [limit].
 *
 * @param saved Gets all that is left each time it was saved or cleared, so that what belongs to the rest can go as well.
 */
internal class HistoryFile(private val file: File, private val limit: Int = 500, private val saved: (List<ChatEntry>) -> Unit = {}) {
    private val current = MutableStateFlow<List<ChatEntry>>(emptyList())
    val entries = current.asStateFlow()
    private var loaded = false

    /** Goes up each time something is forgotten, so a request can tell that it caused that. */
    @Volatile var timesForgotten = 0
        private set

    @Synchronized fun load() {
        if (loaded) return
        try {
            if (file.isFile) {
                val before: List<ChatEntry>? = Gson().fromJson(file.readText(), object : TypeToken<List<ChatEntry>>() {}.type)
                current.update { before.orEmpty() + it }
            }
        } catch (_: JsonParseException) {
            // Keep the damaged file for recovery and start again.
            file.renameTo(damaged)
        }
        loaded = true
    }

    /** Shows the entry at once. Call [save] afterwards, away from the main thread. */
    fun add(entry: ChatEntry) = current.update { (it + entry).takeLast(limit) }

    /** Replaces the file in one step, so a crash leaves either the old history or the new one. */
    @Synchronized @Throws(IOException::class)
    fun save() {
        load() // Never replace saved entries that have not been read yet.
        file.absoluteFile.parentFile?.mkdirs()
        FileOutputStream(next).use { output ->
            output.write(Gson().toJson(current.value).toByteArray())
            output.fd.sync()
        }
        Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        saved(current.value)
    }

    /**
     * Drops everything that repeats the forgotten [memories], or the whole chat when they are null.
     * What is left stays on screen, but no model reads it again, because it may still hint at them.
     */
    @Synchronized fun forget(memories: List<String>?) {
        timesForgotten++
        if (memories == null) return clear()
        try {
            load()
            current.update { entries ->
                entries.filterNot { entry -> memories.any { repeats("${entry.request}\n${entry.reply}\n${entry.picture.orEmpty()}", it) } }
                    .map { it.copy(usable = false) }
            }
            damaged.delete()
            save()
        } catch (_: IOException) {
            throw PartFailure("I’ve forgotten it, but I couldn’t update the saved chat. Clear the chat to remove it there.")
        }
    }

    /** Adds entries from a backup among those that are here, oldest first, saves them, and returns how many were new. */
    @Synchronized fun restore(entries: List<ChatEntry>): Int {
        load()
        val before = current.value
        val here = before.mapTo(HashSet()) { it.id }
        val after = (before + entries.filter { here.add(it.id) }).sortedBy { it.id }.takeLast(limit)
        val added = after.count { entry -> before.none { it.id == entry.id } }
        current.value = after
        try {
            if (added > 0) save()
        } catch (_: IOException) {
            current.value = before
            throw PartFailure("Saraswati couldn’t save the restored chat. Free some storage, then try again.")
        }
        return added
    }

    @Synchronized fun clear() {
        loaded = true
        current.value = emptyList()
        for (path in listOf(file, next, damaged)) path.delete()
        saved(emptyList())
    }

    private val next get() = File("${file.path}.new")
    private val damaged get() = File("${file.path}.damaged")
}
