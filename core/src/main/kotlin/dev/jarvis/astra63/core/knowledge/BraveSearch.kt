package dev.jarvis.astra63.core.knowledge

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import dev.jarvis.astra63.core.Knowledge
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
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import kotlin.coroutines.coroutineContext

/**
 * Optional web search with the owner's own Brave Search API key. Runs only when the owner asks for a search or the
 * question needs current information, and sends only the question, stripped of personal details.
 *
 * @param key Returns the key, or throws [PartFailure] with the reason when web search is off or has no key.
 */
class BraveSearch(
    private val key: suspend () -> String,
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) : Knowledge {
    override suspend fun lookUp(request: String): List<Passage> {
        val question = Question.of(request)
        if (question.need == Need.None || question.need == Need.Fact) return emptyList()
        val token = key()
        if (!looksLikeBraveKey(token)) throw PartFailure(BAD_KEY)
        val query = minimalQuery(question.topic)
        if (query.isEmpty()) throw PartFailure("Tell me what to search for, without personal details.")
        val passages = withTimeoutOrNull(TOTAL_TIMEOUT_MS) { fetch(query, token) } ?: throw PartFailure(UNREACHABLE)
        return passages.ifEmpty { throw PartFailure("The web search didn’t find anything useful.") }
    }

    private suspend fun fetch(query: String, token: String): List<Passage> = try {
        coroutineScope {
            val connection = open(URI(ENDPOINT).toURL())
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
                withContext(Dispatchers.IO) { parse(connection.search(query, token)) }
            } finally {
                closer.cancel()
            }
        }
    } catch (_: IOException) {
        // Cancelling closes the connection, which also looks like a network error.
        coroutineContext.ensureActive()
        throw PartFailure(UNREACHABLE)
    }

    private fun HttpURLConnection.search(query: String, token: String): String {
        requestMethod = "POST"
        doOutput = true
        connectTimeout = STEP_TIMEOUT_MS
        readTimeout = STEP_TIMEOUT_MS
        // The key must never follow a redirect to another site.
        instanceFollowRedirects = false
        useCaches = false
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Content-Type", "application/json")
        setRequestProperty("X-Subscription-Token", token)
        // In the body, because addresses are more likely to be logged on the way.
        outputStream.use { it.write(body(query).toByteArray()) }
        return when (responseCode) {
            200 -> inputStream.use { String(it.readUpTo(MAX_REPLY), Charsets.UTF_8) }
            401, 403, 422 -> throw PartFailure(BAD_KEY)
            402, 429 -> throw PartFailure("Your Brave key has reached its search limit. Try again later.")
            else -> throw PartFailure("Brave Search isn’t working right now. Try again later.")
        }
    }

    private fun body(query: String) = JsonObject().apply {
        addProperty("q", query)
        addProperty("country", "GB")
        addProperty("search_lang", "en")
        // A few spare results in case some are unusable.
        addProperty("count", 5)
        addProperty("safesearch", "strict")
        addProperty("text_decorations", false)
        // Search operators are off, so a query is only ever words.
        addProperty("operators", false)
        add("result_filter", JsonArray().apply { add("web") })
    }.toString()

    private fun parse(body: String): List<Passage> = try {
        val passages = mutableListOf<Passage>()
        val reader = JsonReader(body.reader())
        reader.fields { name ->
            if (name != "web" || peek() != JsonToken.BEGIN_OBJECT) return@fields skipValue()
            fields { inner ->
                if (inner != "results" || peek() != JsonToken.BEGIN_ARRAY) return@fields skipValue()
                beginArray()
                while (hasNext()) {
                    val passage = if (peek() == JsonToken.BEGIN_OBJECT) result() else null.also { skipValue() }
                    if (passage != null && passages.size < MAX_PASSAGES) passages += passage
                }
                endArray()
            }
        }
        if (reader.peek() != JsonToken.END_DOCUMENT) throw IOException("Unexpected text after the reply")
        passages
    } catch (_: IOException) {
        throw PartFailure(UNREADABLE)
    } catch (_: IllegalStateException) {
        throw PartFailure(UNREADABLE)
    }

    private fun JsonReader.result(): Passage? {
        val values = mutableMapOf<String, String>()
        fields { name ->
            if (name in WANTED && peek() == JsonToken.STRING) values[name] = nextString() else skipValue()
        }
        val link = values["url"]?.let(::safeLink) ?: return null
        val age = values["age"]?.let { inert(fragmentText(it), MAX_AGE) }.orEmpty()
        val description = values["description"].orEmpty()
        val text = inert(fragmentText(description), MAX_PASSAGE - MAX_AGE - 2).ifEmpty { return null }
        // The address names the site, because a page can call itself anything.
        val site = link.host.lowercase().removePrefix("www.")
        val title = inert(fragmentText(values["title"].orEmpty()), MAX_LABEL).ifEmpty { site }
        return Passage(if (age.isEmpty()) text else "$age: $text", Source(title, site, link.toASCIIString()))
    }

    private inline fun JsonReader.fields(each: JsonReader.(String) -> Unit) {
        beginObject()
        while (hasNext()) each(nextName())
        endObject()
    }

    private fun safeLink(address: String): URI? = try {
        URI(address.take(MAX_LINK + 1)).takeIf {
            address.length <= MAX_LINK && it.scheme?.lowercase() in setOf("https", "http") &&
                !it.host.isNullOrEmpty() && it.userInfo == null
        }
    } catch (_: URISyntaxException) {
        null
    }

    private companion object {
        const val ENDPOINT = "https://api.search.brave.com/res/v1/web/search"
        const val STEP_TIMEOUT_MS = 5_000
        const val TOTAL_TIMEOUT_MS = 8_000L
        const val MAX_REPLY = 512 * 1024
        const val MAX_PASSAGES = 2
        const val MAX_LINK = 500
        const val MAX_AGE = 40
        val WANTED = setOf("title", "url", "description", "age")

        const val BAD_KEY = "Brave rejected the search. Check your key in settings."
        const val UNREACHABLE = "I couldn’t reach the web. Check your connection and try again."
        const val UNREADABLE = "Brave Search sent a reply I couldn’t read. Try again later."
    }
}

/** Whether [key] could be a Brave key. Anything else could break out of the request header. */
fun looksLikeBraveKey(key: String): Boolean = key.matches(Regex("[A-Za-z0-9_-]{16,128}"))
