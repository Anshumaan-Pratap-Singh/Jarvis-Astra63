package dev.jarvis.astra63.core.knowledge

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
 * Optional web search with Tavily, which needs no account. Runs only when the owner asks for a search or the question
 * needs current information, and sends only the question, stripped of personal details.
 *
 * @param key Returns the owner's own key, or null to search without one. Throws [PartFailure] with the reason when web
 * search is off.
 */
class TavilySearch(
    private val key: suspend () -> String?,
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) : Knowledge {
    override suspend fun lookUp(request: String): List<Passage> {
        val question = Question.of(request)
        if (question.need == Need.None || question.need == Need.Fact) return emptyList()
        val token = key()
        if (token != null && !looksLikeTavilyKey(token)) throw PartFailure(BAD_KEY)
        val query = minimalQuery(question.topic)
        if (query.isEmpty()) throw PartFailure("Tell me what to search for, without personal details.")
        val passages = withTimeoutOrNull(TOTAL_TIMEOUT_MS) { fetch(query, token) } ?: throw PartFailure(UNREACHABLE)
        return passages.ifEmpty { throw PartFailure("The web search didn’t find anything useful.") }
    }

    private suspend fun fetch(query: String, token: String?): List<Passage> = try {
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

    private fun HttpURLConnection.search(query: String, token: String?): String {
        requestMethod = "POST"
        doOutput = true
        connectTimeout = STEP_TIMEOUT_MS
        readTimeout = STEP_TIMEOUT_MS
        // The key must never follow a redirect to another site.
        instanceFollowRedirects = false
        useCaches = false
        setRequestProperty("Accept", "application/json")
        setRequestProperty("Content-Type", "application/json")
        if (token == null) setRequestProperty("X-Tavily-Access-Mode", "keyless") else setRequestProperty("Authorization", "Bearer $token")
        // In the body, because addresses are more likely to be logged on the way.
        outputStream.use { it.write(body(query).toByteArray()) }
        return when (responseCode) {
            200 -> inputStream.use { String(it.readUpTo(MAX_REPLY), Charsets.UTF_8) }
            401, 403 -> throw PartFailure(if (token == null) NO_KEYLESS else BAD_KEY)
            429, 432, 433 -> throw PartFailure(if (token == null) NO_KEYLESS else "Your Tavily key has reached its limit for now. Try again later.")
            else -> throw PartFailure("Web search isn’t working right now. Try again later.")
        }
    }

    private fun body(query: String) = JsonObject().apply {
        addProperty("query", query)
        addProperty("country", "united kingdom")
        // A few spare results in case some are unusable.
        addProperty("max_results", 5)
        addProperty("safe_search", true)
    }.toString()

    private fun parse(body: String): List<Passage> = try {
        val passages = mutableListOf<Passage>()
        val reader = JsonReader(body.reader())
        reader.fields { name ->
            if (name != "results" || peek() != JsonToken.BEGIN_ARRAY) return@fields skipValue()
            beginArray()
            while (hasNext()) {
                val passage = if (peek() == JsonToken.BEGIN_OBJECT) result() else null.also { skipValue() }
                if (passage != null && passages.size < MAX_PASSAGES) passages += passage
            }
            endArray()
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
        val age = values["published_date"]?.let { inert(fragmentText(it), MAX_AGE) }.orEmpty()
        val description = values["content"].orEmpty()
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
        const val ENDPOINT = "https://api.tavily.com/search"
        const val STEP_TIMEOUT_MS = 6_000
        const val TOTAL_TIMEOUT_MS = 10_000L
        const val MAX_REPLY = 512 * 1024
        const val MAX_PASSAGES = 3
        const val MAX_LINK = 500
        const val MAX_AGE = 40
        val WANTED = setOf("title", "url", "content", "published_date")

        const val BAD_KEY = "Tavily rejected the search. Check your key in settings."
        const val NO_KEYLESS = "Free web search has reached its limit for now. Try later, or add a free Tavily key in settings."
        const val UNREACHABLE = "I couldn’t reach the web. Check your connection and try again."
        const val UNREADABLE = "The web search sent a reply I couldn’t read. Try again later."
    }
}

/** Whether [key] could be a Tavily key. Anything else could break out of the request header. */
fun looksLikeTavilyKey(key: String): Boolean = key.matches(Regex("tvly-[A-Za-z0-9_-]{10,128}"))
