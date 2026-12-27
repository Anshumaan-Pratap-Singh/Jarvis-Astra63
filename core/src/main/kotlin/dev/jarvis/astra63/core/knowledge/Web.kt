package dev.jarvis.astra63.core.knowledge

import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.Source
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import kotlin.coroutines.coroutineContext

/** A service said no with this [status]. [waitMs] is how long it asked to be left alone, if it said. */
internal class Refused(val status: Int, val waitMs: Long?) : Exception("Status $status")

/** The connection that every web source shares, so that all of them keep the same limits. */
internal class Web(private val open: (URL) -> HttpURLConnection, private val agent: String = USER_AGENT, private val depth: Int = MAX_DEPTH, private val patienceMs: Int = READ_TIMEOUT_MS, private val largest: Int = MAX_REPLY) {
    /**
     * The JSON reply as maps, lists, strings and numbers. Sends a POST when there is a [body]. Throws [Refused] for any
     * status but 200, and [PartFailure] when the service can't be reached or read.
     */
    suspend fun ask(address: String, headers: Map<String, String> = emptyMap(), body: String? = null): Map<*, *> =
        read(address, headers, body, ::parse)

    /** Like [ask], for a reply that isn't JSON. */
    suspend fun text(address: String): String = read(address, mapOf("Accept" to "*/*"), null) { it }

    private suspend fun <T> read(address: String, headers: Map<String, String>, body: String?, parse: (String) -> T): T = try {
        coroutineScope {
            val connection = open(URI(address).toURL())
            // Blocking reads ignore cancellation, so closing the connection is what stops them. Undispatched, so that
            // it is already waiting if the cancellation comes at once.
            val closer = launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) {
                try {
                    awaitCancellation()
                } finally {
                    connection.disconnect()
                }
            }
            try {
                withContext(Dispatchers.IO) { parse(connection.fetch(headers, body)) }
            } finally {
                closer.cancel()
            }
        }
    } catch (_: IOException) {
        // Cancelling closes the connection, which also looks like a network error.
        coroutineContext.ensureActive()
        throw PartFailure(UNREACHABLE)
    }

    private fun HttpURLConnection.fetch(headers: Map<String, String>, body: String?): String {
        connectTimeout = CONNECT_TIMEOUT_MS
        readTimeout = patienceMs
        // A key must never follow a redirect to another site.
        instanceFollowRedirects = false
        useCaches = false
        setRequestProperty("Accept", "application/json")
        // Android's own name for itself would give away the phone's model.
        setRequestProperty("User-Agent", agent)
        headers.forEach(::setRequestProperty)
        if (body != null) {
            requestMethod = "POST"
            doOutput = true
            outputStream.use { it.write(body.toByteArray()) }
        }
        val status = responseCode
        if (status != 200) throw Refused(status, waitMs())
        return inputStream.use { String(it.readUpTo(largest), Charsets.UTF_8) }
    }

    /** Retry-After holds seconds or a date. */
    private fun HttpURLConnection.waitMs(): Long? {
        val header = getHeaderField(RETRY_AFTER)?.trim() ?: return null
        val wait = header.toLongOrNull()?.coerceAtMost(MAX_WAIT_MS / 1000)?.times(1000)
            ?: (getHeaderFieldDate(RETRY_AFTER, 0) - System.currentTimeMillis())
        return wait.takeIf { it > 0 }?.coerceAtMost(MAX_WAIT_MS)
    }

    private fun parse(reply: String): Map<*, *> = try {
        val reader = JsonReader(reply.reader())
        val value = reader.value(depth)
        if (reader.peek() != JsonToken.END_DOCUMENT) throw IOException("Unexpected text after the reply")
        value as? Map<*, *> ?: throw PartFailure(UNREADABLE)
    } catch (_: IOException) {
        throw PartFailure(UNREADABLE)
    } catch (_: IllegalStateException) {
        throw PartFailure(UNREADABLE)
    }

    /** Leaves out anything nested deeper than [depth], which no real reply needs. */
    private fun JsonReader.value(depth: Int): Any? = when (peek()) {
        JsonToken.BEGIN_OBJECT -> if (depth == 0) skipped() else {
            val values = mutableMapOf<String, Any?>()
            beginObject()
            while (hasNext()) values[nextName()] = value(depth - 1)
            endObject()
            values
        }
        JsonToken.BEGIN_ARRAY -> if (depth == 0) skipped() else {
            val values = mutableListOf<Any?>()
            beginArray()
            while (hasNext()) values += value(depth - 1)
            endArray()
            values
        }
        JsonToken.STRING -> nextString()
        JsonToken.NUMBER -> nextString().toDoubleOrNull()
        JsonToken.BOOLEAN -> nextBoolean()
        else -> skipped()
    }

    private fun JsonReader.skipped(): Any? {
        skipValue()
        return null
    }

    companion object {
        const val UNREACHABLE = "I couldn’t reach the web. Check your connection and try again."
        const val UNREADABLE = "The web search sent a reply I couldn’t read. Try again later."
        const val MAX_WAIT_MS = 24 * 60 * 60_000L

        private const val USER_AGENT = "PersonalAssistant/1.0 (Android app; one search per question)"
        private const val RETRY_AFTER = "Retry-After"
        private const val CONNECT_TIMEOUT_MS = 3_000
        private const val READ_TIMEOUT_MS = 6_000
        private const val MAX_REPLY = 512 * 1024
        private const val MAX_DEPTH = 8
    }
}

/** The objects in a JSON list. Empty when it isn't one. */
internal fun Any?.objects(): List<Map<*, *>> = (this as? List<*>).orEmpty().filterIsInstance<Map<*, *>>()

/** A search result as inert text, or null when it has no words or no safe link. */
internal fun webPassage(title: Any?, link: Any?, text: Any?, age: Any? = null): Passage? {
    val address = (link as? String)?.let(::safeLink) ?: return null
    val written = inert(fragmentText(age as? String ?: ""), MAX_AGE)
    val words = inert(fragmentText(text as? String ?: ""), MAX_PASSAGE - MAX_AGE - 2).ifEmpty { return null }
    // The address names the site, because a page can call itself anything.
    val site = address.host.lowercase().removePrefix("www.")
    val name = inert(fragmentText(title as? String ?: ""), MAX_LABEL).ifEmpty { site }
    return Passage(if (written.isEmpty()) words else "$written: $words", Source(name, site, address.toASCIIString()))
}

private fun safeLink(address: String): URI? = try {
    URI(address.take(MAX_LINK + 1)).takeIf {
        address.length <= MAX_LINK && it.scheme?.lowercase() in setOf("https", "http") &&
            !it.host.isNullOrEmpty() && it.userInfo == null
    }
} catch (_: URISyntaxException) {
    null
}

private const val MAX_LINK = 500
private const val MAX_AGE = 40
