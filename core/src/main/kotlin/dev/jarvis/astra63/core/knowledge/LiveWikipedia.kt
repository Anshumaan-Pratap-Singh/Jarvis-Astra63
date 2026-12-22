package dev.jarvis.astra63.core.knowledge

import dev.jarvis.astra63.core.Passage
import java.net.URLEncoder

/** The openings of today's Wikipedia articles, for when no search engine answers. */
internal class LiveWikipedia(private val web: Web) : WebSource {
    override val name = "Wikipedia"

    override suspend fun search(query: String): List<Passage> {
        val form = mapOf(
            "action" to "query", "format" to "json", "formatversion" to "2",
            "generator" to "search", "gsrsearch" to keywords(query), "gsrlimit" to "5",
            "prop" to "extracts|info", "inprop" to "url", "exintro" to "1", "explaintext" to "1", "exlimit" to "5",
        ).entries.joinToString("&") { (name, value) -> name + "=" + URLEncoder.encode(value, "UTF-8") }
        // A form keeps the query out of the address. The last header says that it only reads.
        val headers = mapOf("Content-Type" to "application/x-www-form-urlencoded", "Promise-Non-Write-API-Action" to "true")
        val pages = (web.ask("https://en.wikipedia.org/w/api.php", headers, form)["query"] as? Map<*, *>)?.get("pages").objects()
        return pages.sortedBy { it["index"] as? Double ?: Double.MAX_VALUE }
            .filterNot { (it["extract"] as? String)?.trimEnd()?.endsWith("may refer to:") == true }
            .mapNotNull { webPassage(it["title"], it["fullurl"], it["extract"]) }
    }

    /** Wikipedia looks for every word, so words that no article would hold go. */
    private fun keywords(query: String) = query.split(' ').filter { it.lowercase() !in FILLER }.joinToString(" ").ifEmpty { query }

    private companion object {
        val FILLER = setOf(
            "who", "who's", "whos", "what", "what's", "whats", "when", "where", "which", "why", "how", "is", "are", "was", "were",
            "do", "does", "did", "the", "a", "an", "there", "any", "current", "currently", "latest", "newest", "new", "recent",
            "recently", "breakthrough", "breakthroughs", "news", "today", "now", "right",
        )
    }
}
