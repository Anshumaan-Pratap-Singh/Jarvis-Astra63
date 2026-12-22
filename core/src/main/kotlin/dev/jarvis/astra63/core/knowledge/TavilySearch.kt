package dev.jarvis.astra63.core.knowledge

import com.google.gson.JsonObject
import dev.jarvis.astra63.core.Passage

/** Tavily, which needs no account. [token] is the owner's own key, or null to search without one. */
internal class TavilySearch(private val web: Web, private val token: String?) : WebSource {
    override val name = if (token == null) "Tavily" else "Tavily with a key"
    override val hasKey = token != null

    override suspend fun search(query: String): List<Passage> {
        val access = if (token == null) "X-Tavily-Access-Mode" to "keyless" else "Authorization" to "Bearer $token"
        // In the body, because addresses are more likely to be logged on the way.
        val body = JsonObject().apply {
            addProperty("query", query)
            addProperty("country", "united kingdom")
            // A few spare results in case some are unusable.
            addProperty("max_results", 5)
            addProperty("safe_search", true)
        }
        val reply = web.ask("https://api.tavily.com/search", mapOf("Content-Type" to "application/json", access), body.toString())
        return reply["results"].objects().mapNotNull { webPassage(it["title"], it["url"], it["content"], it["published_date"]) }
    }
}

/** Whether [key] could be a Tavily key. Anything else could break out of the request header. */
fun looksLikeTavilyKey(key: String): Boolean = key.matches(Regex("tvly-[A-Za-z0-9_-]{10,128}"))
