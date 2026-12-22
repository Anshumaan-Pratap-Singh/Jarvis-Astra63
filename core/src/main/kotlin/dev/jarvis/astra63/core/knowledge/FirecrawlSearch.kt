package dev.jarvis.astra63.core.knowledge

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import dev.jarvis.astra63.core.Passage

/** Firecrawl's search, which is free without a key up to a daily limit for each internet connection. */
internal class FirecrawlSearch(private val web: Web) : WebSource {
    override val name = "Firecrawl"

    override suspend fun search(query: String): List<Passage> {
        val body = JsonObject().apply {
            addProperty("query", query)
            addProperty("limit", 5)
            addProperty("country", "GB")
            add("sources", JsonArray().apply { add("web") })
        }
        val reply = web.ask("https://api.firecrawl.dev/v2/search", mapOf("Content-Type" to "application/json"), body.toString())
        return (reply["data"] as? Map<*, *>)?.get("web").objects().mapNotNull { webPassage(it["title"], it["url"], it["description"]) }
    }
}
