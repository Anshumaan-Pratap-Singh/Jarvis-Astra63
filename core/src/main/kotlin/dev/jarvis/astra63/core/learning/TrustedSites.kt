package dev.jarvis.astra63.core.learning

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.knowledge.CLOSING_SECTIONS
import dev.jarvis.astra63.core.knowledge.Keywords
import dev.jarvis.astra63.core.knowledge.Web
import dev.jarvis.astra63.core.knowledge.articleParagraphs
import dev.jarvis.astra63.core.knowledge.decodeEntities
import dev.jarvis.astra63.core.knowledge.fragmentText
import dev.jarvis.astra63.core.knowledge.normalise
import dev.jarvis.astra63.core.knowledge.objects
import dev.jarvis.astra63.core.knowledge.stem
import java.net.URLEncoder
import kotlin.math.max

/** A page that a site offers. */
internal data class Lead(val title: String, val url: String)

/** A site that Jarvis may learn from by itself. Each one offers its pages to programs, under a licence that allows copies. */
internal interface TrustedSite {
    val name: String

    /** The best few pages about [query]. When it is [near], they are the neighbours of the page with that title. */
    suspend fun find(query: String, near: Boolean): List<Lead>

    /** The paragraphs of a page. Empty when it isn't worth keeping. */
    suspend fun read(lead: Lead): List<String>
}

internal fun trustedSites(web: Web): List<TrustedSite> = listOf(
    Wiki(web, "Wikipedia", "en.wikipedia.org", most = 3),
    Wiki(web, "Wikibooks", "en.wikibooks.org"),
    Wiki(web, "Wikiversity", "en.wikiversity.org"),
    Wiki(web, "Wikivoyage", "en.wikivoyage.org"),
    MedlinePlus(web),
    GovUk(web),
)

/**
 * One of the Wikimedia sites. Text by its contributors, under CC BY-SA 4.0.
 *
 * @param most Pages for each topic. Anything but 3 or more is a side source, whose pages must be about the topic itself.
 */
private class Wiki(private val web: Web, override val name: String, private val host: String, private val most: Int = 1) : TrustedSite {
    override suspend fun find(query: String, near: Boolean): List<Lead> {
        val widens = near && most > 1
        val many = if (widens) ALIKE else most
        val reply = ask("query", "list" to "search", "srsearch" to if (widens) "morelike:$query" else query, "srlimit" to "${max(many, 3)}", "srprop" to "")["query"] as? Map<*, *>
        val found = reply?.get("search").objects().mapNotNull { it["title"] as? String }
            .filter { most > 1 || isAbout(query, it.substringAfterLast('/')) }.take(many)
        return (if (widens) found + linked(query) else found).distinct().map { Lead(it, "https://$host/wiki/" + encode(it.replace(' ', '_')).replace("%2F", "/").replace("%3A", ":")) }
    }

    /** What the opening of a page mentions. Some of it is only loosely related, such as the people and places behind an idea. */
    private suspend fun linked(title: String): List<String> {
        val page = try {
            ask("parse", "page" to title, "redirects" to "1", "section" to "0", "prop" to "links")["parse"] as? Map<*, *>
        } catch (_: PartFailure) {
            // The pages that are like it are enough.
            return emptyList()
        }
        val titles = page?.get("links").objects().filter { (it["ns"] as? Number)?.toInt() == 0 && it["exists"] == true }.mapNotNull { it["title"] as? String }
            .filter { !it.endsWith("(identifier)") && !it.endsWith("(disambiguation)") && it != title }
        // They come in the order of the alphabet, so these are from all over the opening.
        return if (titles.size <= LINKED) titles else List(LINKED) { titles[it * titles.size / LINKED] }
    }

    override suspend fun read(lead: Lead): List<String> {
        val answer = ask("query", "prop" to "extracts", "titles" to lead.title, "redirects" to "1", "explaintext" to "1", "exlimit" to "1")["query"] as? Map<*, *>
        val page = answer?.get("pages").objects().firstOrNull()
        val paragraphs = extractParagraphs(page?.get("extract") as? String ?: "")
        return if (paragraphs.firstOrNull()?.endsWith("may refer to:") == true) emptyList() else paragraphs
    }

    private suspend fun ask(action: String, vararg fields: Pair<String, String>): Map<*, *> {
        val form = (listOf("action" to action, "format" to "json", "formatversion" to "2") + fields).joinToString("&") { (name, value) -> "$name=${encode(value)}" }
        val headers = mapOf("Content-Type" to "application/x-www-form-urlencoded", "Promise-Non-Write-API-Action" to "true")
        return web.ask("https://$host/w/api.php", headers, form)
    }

    private companion object {
        /** How many pages like another one, and how many that it mentions, are read next. */
        const val ALIKE = 6
        const val LINKED = 12
    }
}

/** Health topics from the US National Library of Medicine. The summaries are in the public domain. */
private class MedlinePlus(private val web: Web) : TrustedSite {
    override val name = "MedlinePlus.gov"

    override suspend fun find(query: String, near: Boolean) = search(query).map { it.first }.filter { isAbout(query, it.title) }.take(1)
    override suspend fun read(lead: Lead) = search(lead.title).firstOrNull { it.first.url == lead.url }?.second.orEmpty()

    private suspend fun search(query: String): List<Pair<Lead, List<String>>> =
        DOCUMENT.findAll(web.text("https://wsearch.nlm.nih.gov/ws/query?db=healthTopics&retmax=3&term=${encode(query)}")).mapNotNull { match ->
            val url = decodeEntities(match.groupValues[1]).takeIf { it.startsWith("https://medlineplus.gov/") } ?: return@mapNotNull null
            val parts = CONTENT.findAll(match.groupValues[2]).groupBy({ it.groupValues[1] }, { decodeEntities(it.groupValues[2]) })
            val title = parts["title"]?.firstOrNull()?.let(::fragmentText)?.trim()?.ifEmpty { null } ?: return@mapNotNull null
            Lead(title, url) to articleParagraphs(parts["FullSummary"].orEmpty().joinToString("\n"))
        }.toList()

    private companion object {
        val DOCUMENT = Regex("""<document\b[^>]*\burl="([^"]+)"[^>]*>(.*?)</document>""", RegexOption.DOT_MATCHES_ALL)
        val CONTENT = Regex("""<content name="(title|FullSummary)">(.*?)</content>""", RegexOption.DOT_MATCHES_ALL)
    }
}

/** Guidance from the British government, under the Open Government Licence 3.0. */
private class GovUk(private val web: Web) : TrustedSite {
    override val name = "GOV.UK"

    override suspend fun find(query: String, near: Boolean) =
        web.ask("$HOME/api/search.json?count=3&fields=title,link&q=${encode(query)}")["results"].objects().mapNotNull {
            val path = (it["link"] as? String)?.takeIf(PATH::matches) ?: return@mapNotNull null
            Lead(it["title"] as? String ?: return@mapNotNull null, HOME + path)
        }.filter { isAbout(query, it.title) }.take(1)

    override suspend fun read(lead: Lead): List<String> {
        val details = web.ask("$HOME/api/content" + lead.url.removePrefix(HOME))["details"] as? Map<*, *> ?: return emptyList()
        val parts = details["parts"].objects().map { it["body"] } + details["body"]
        return parts.flatMap { articleParagraphs(it as? String ?: "") }
    }

    private companion object {
        const val HOME = "https://www.gov.uk"
        val PATH = Regex("""(?:/[a-z0-9_.-]+)+""")
    }
}

/**
 * Whether a page called [title] is about [query] itself. The side sources answer any search with something, so without
 * this most of what they give would be noise.
 */
internal fun isAbout(query: String, title: String): Boolean {
    val asked = Keywords(query)
    val subject = asked.words.indices.filter { asked.weight(it) >= 1.0 }.map { stem(asked.words[it]) }.toSet()
    val named = Keywords(title)
    val about = named.words.indices.filter(named::isContent).map { stem(named.words[it]) }.toSet()
    if (subject.isEmpty() || about.isEmpty()) return false
    val shared = about.count { it in subject }
    return shared == about.size || shared == subject.size && about.size <= subject.size + 1
}

/** The prose of a plain-text extract, without its headings, lists of names, formulas and closing sections. */
internal fun extractParagraphs(extract: String): List<String> {
    val paragraphs = mutableListOf<String>()
    for (line in extract.lineSequence().map { it.trim() }) {
        val heading = HEADING.matchEntire(line)
        if (heading != null) {
            if (normalise(heading.groupValues[1]) in CLOSING_SECTIONS) break
        } else if ("\\displaystyle" !in line && (line.length >= SHORTEST || paragraphs.isEmpty() && line.isNotEmpty())) {
            paragraphs += line
        }
    }
    return paragraphs
}

private fun encode(text: String) = URLEncoder.encode(text, "UTF-8")

/** Shorter lines are captions, names in a list or pieces of a formula. */
private const val SHORTEST = 40
private val HEADING = Regex("""={2,6}\s*(.+?)\s*={2,6}""")
