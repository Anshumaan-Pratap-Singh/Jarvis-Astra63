package dev.jarvis.astra63.chat

import com.google.gson.Gson
import com.google.gson.JsonParseException
import com.google.gson.reflect.TypeToken
import dev.jarvis.astra63.core.Source
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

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
)

/**
 * The shared conversation, kept only in the app's private storage.
 * The oldest entries are dropped once there are more than [limit].
 */
internal class HistoryFile(private val file: File, private val limit: Int = 500) {
    fun read(): List<ChatEntry> = try {
        if (file.isFile) {
            Gson().fromJson<List<ChatEntry>>(file.readText(), object : TypeToken<List<ChatEntry>>() {}.type).orEmpty()
        } else {
            emptyList()
        }
    } catch (_: JsonParseException) {
        // Keep the damaged file for recovery and start again.
        file.renameTo(File("${file.path}.damaged"))
        emptyList()
    }

    /** Replaces the file in one step, so a crash leaves either the old history or the new one. */
    @Throws(IOException::class)
    fun write(entries: List<ChatEntry>): List<ChatEntry> {
        val kept = entries.takeLast(limit)
        file.absoluteFile.parentFile?.mkdirs()
        val next = File("${file.path}.new")
        FileOutputStream(next).use { output ->
            output.write(Gson().toJson(kept).toByteArray())
            output.fd.sync()
        }
        Files.move(next.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        return kept
    }

    fun clear() {
        for (path in listOf(file.path, "${file.path}.new", "${file.path}.damaged")) File(path).delete()
    }
}
