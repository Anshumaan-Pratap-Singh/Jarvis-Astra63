package dev.jarvis.astra63.core.sharing

import com.google.gson.Gson
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.knowledge.Refused
import dev.jarvis.astra63.core.knowledge.Web
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** A file that the owner uploaded. @property type Its media type, as the phone or the browser named it. */
data class OwnFile(val id: String, val name: String, val type: String, val size: Long, val addedAtMs: Long)

/** @property files The newest first. @property used How many bytes they take, of [room]. @property largest How large one may be. */
data class OwnFiles(val files: List<OwnFile>, val used: Long, val room: Long, val largest: Long)

/**
 * The files that the owner put on the server, see `shared-memory/lib/files.js`. They are only there, and only [upload] puts
 * one there. Nothing may call it but the owner's yes to exactly that file: no sync, no background work and no language model.
 *
 * @param door Where the server is and the phone's key for it, or null while sharing is off.
 */
class FileShelf internal constructor(open: (URL) -> HttpURLConnection, private val door: () -> Pair<String, String>?) {
    private val web = Web(open, patienceMs = PATIENCE_MS, largest = LARGEST_REPLY)

    /** Whether there is a server to keep files on. */
    val isOn: Boolean get() = door() != null

    suspend fun all(): OwnFiles {
        val reply = ask("list", emptyMap(), OLD)
        val files = (reply["files"] as? List<*>).orEmpty().mapNotNull { it as? Map<*, *> }.mapNotNull { one ->
            OwnFile(
                one["id"] as? String ?: return@mapNotNull null, one["name"] as? String ?: return@mapNotNull null, one["type"] as? String ?: "application/octet-stream",
                one.number("size") ?: return@mapNotNull null, one.number("added") ?: 0,
            )
        }
        return OwnFiles(files, reply.number("used") ?: 0, reply.number("room") ?: 0, reply.number("largest") ?: 0)
    }

    /**
     * Uploads one file that the owner has just said yes to. Whatever stops it, nothing of it stays there.
     *
     * @param size Exactly how long [content] is.
     * @param words What was read in it, when it isn't text itself, so that other AIs can read it too.
     * @param done Is told how much is there, from 0 to 1.
     */
    suspend fun upload(name: String, type: String, size: Long, content: InputStream, words: String? = null, done: (Float) -> Unit = {}) {
        val begun = ask("begin", mapOf("name" to name.trim().take(LONGEST_NAME), "type" to type, "size" to size), "The server didn’t take $name. There may not be enough room left.")
        val id = begun["id"] as? String ?: throw PartFailure(NOT_WORKING)
        try {
            val piece = begun.number("piece")?.toInt()?.takeIf { it in 1..LARGEST_PIECE } ?: throw PartFailure(NOT_WORKING)
            var sent = 0L
            while (sent < size) {
                val bytes = withContext(Dispatchers.IO) { content.next(minOf(piece.toLong(), size - sent).toInt()) }
                if (bytes.isEmpty()) throw IOException("$sent of $size bytes")
                val put = mapOf("id" to id, "number" to sent / piece, "data" to Base64.getEncoder().encodeToString(bytes))
                again { ask("put", put) }
                sent += bytes.size
                done(sent.toFloat() / size)
            }
            again { ask("finish", mapOf("id" to id) + if (words.isNullOrBlank()) emptyMap() else mapOf("words" to words.take(MOST_WORDS))) }
        } catch (failure: Exception) {
            withContext(NonCancellable) {
                try {
                    ask("drop", mapOf("id" to id))
                } catch (_: PartFailure) {
                    // Nobody can see half a file, and the server throws it away after a day.
                }
            }
            throw if (failure is IOException) PartFailure("I couldn’t read $name.", failure) else failure
        }
    }

    /** Writes [file] into [to]. */
    suspend fun fetch(file: OwnFile, to: OutputStream, done: (Float) -> Unit = {}) {
        var had = 0L
        var number = 0
        while (had < file.size) {
            val bytes = try {
                Base64.getDecoder().decode(again { ask("get", mapOf("id" to file.id, "number" to number), "${file.name} isn’t on the server any more.") }["data"] as? String ?: "")
            } catch (_: IllegalArgumentException) {
                ByteArray(0)
            }
            if (bytes.isEmpty()) throw PartFailure(NOT_WORKING)
            withContext(Dispatchers.IO) { to.write(bytes) }
            had += bytes.size
            number++
            done((had.toFloat() / file.size).coerceAtMost(1f))
        }
    }

    /** Deletes it for good. */
    suspend fun delete(file: OwnFile) {
        ask("drop", mapOf("id" to file.id))
    }

    /** A connection may drop for a moment. The server doesn't mind being asked the same twice. */
    private suspend fun <T> again(what: suspend () -> T): T {
        repeat(TRIES - 1) {
            try {
                return what()
            } catch (_: PartFailure) {
                delay(WAIT_MS)
            }
        }
        return what()
    }

    private suspend fun ask(what: String, given: Map<String, Any>, refused: String = NOT_WORKING): Map<*, *> {
        val (address, key) = door() ?: throw PartFailure("Switch sharing on first.")
        return try {
            web.ask("$address/owner", mapOf("Authorization" to "Bearer $key", "Content-Type" to "application/json"), gson.toJson(mapOf("file" to mapOf(what to given))))
        } catch (no: Refused) {
            if (no.status == 409) throw OtherPhone()
            throw PartFailure(when (no.status) { 400 -> refused; 401 -> "The server doesn’t know this phone. Give it the phone’s code first."; else -> NOT_WORKING })
        }
    }

    private fun Map<*, *>.number(name: String) = (this[name] as? Number)?.toLong()

    private companion object {
        val gson = Gson()
        const val LONGEST_NAME = 200
        const val MOST_WORDS = 1_000_000
        const val LARGEST_PIECE = 3_000_000

        /** A piece is a third longer on its way. */
        const val LARGEST_REPLY = 4_500_000
        const val PATIENCE_MS = 50_000
        const val TRIES = 3
        const val WAIT_MS = 1_500L
        const val OLD = "The server that shares your memory has to be updated before it can keep files."
        const val NOT_WORKING = "The server that keeps your files isn’t working just now."
    }
}

/** The next [most] bytes, or fewer at the end. Android has `readNBytes` only since version 13. */
private fun InputStream.next(most: Int): ByteArray {
    val bytes = ByteArray(most)
    var had = 0
    while (had < most) {
        val more = read(bytes, had, most - had)
        if (more < 0) break
        had += more
    }
    return bytes.copyOf(had)
}
