package dev.jarvis.astra63.core.knowledge

import dev.jarvis.astra63.core.PartFailure
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL
import java.nio.charset.Charset
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * A web page that the owner wants to keep.
 *
 * @property text Its words with the marks of Markdown. Empty when the page has none without its scripts.
 */
data class WebPage(val address: String, val title: String, val text: String)

private val shared = Regex("https?://[^\\s\"<>]+", RegexOption.IGNORE_CASE)

/** The web address in [text], and what else it says. Null when there is none. */
fun addressIn(text: String): Pair<String, String>? {
    val found = shared.find(text) ?: return null
    val address = found.value.trimEnd('.', ',', ';', '!', '?', '\'', '’', '”').let { if (it.endsWith(')') && '(' !in it) it.dropLast(1) else it }
    val rest = text.removeRange(found.range).trim().trim('"', '“', '”').trim()
    return address to rest
}

/** Fetches a page only when the owner asks for that very page. It sends nothing about him, and runs none of the page's scripts. */
class WebPages(private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }) {
    /** @param called What the app that shared the page calls it, for when the page doesn't say. */
    suspend fun fetch(address: String, called: String? = null): WebPage {
        val first = safe(address) ?: throw PartFailure("That isn’t the address of a web page.")
        try {
            return coroutineScope {
                var connection: HttpURLConnection? = null
                // Blocking reads ignore cancellation, so closing the connection is what stops them.
                val closer = launch(Dispatchers.IO, CoroutineStart.UNDISPATCHED) {
                    try {
                        awaitCancellation()
                    } finally {
                        connection?.disconnect()
                    }
                }
                try {
                    withContext(Dispatchers.IO) {
                        var at = first
                        repeat(MOST_MOVES) {
                            val one = open(at.toURL()).also { connection = it }
                            coroutineContext.ensureActive()
                            one.connectTimeout = CONNECT_MS
                            one.readTimeout = READ_MS
                            one.instanceFollowRedirects = false
                            one.useCaches = false
                            one.setRequestProperty("User-Agent", AGENT)
                            one.setRequestProperty("Accept", "text/html,application/xhtml+xml,text/plain;q=0.8")
                            one.setRequestProperty("Accept-Language", "en-GB,en;q=0.8")
                            val status = one.responseCode
                            if (status in 300..399) {
                                val next = one.getHeaderField("Location")?.let { place -> try { at.resolve(place.trim().replace(" ", "%20")).toString() } catch (_: IllegalArgumentException) { null } }
                                one.disconnect()
                                at = next?.let(::safe) ?: throw PartFailure(UNREADABLE)
                                return@repeat
                            }
                            if (status == 401 || status == 402 || status == 403 || status == 451) throw PartFailure("That site doesn’t let me read the page. It may need you to sign in.")
                            if (status == 404 || status == 410) throw PartFailure("There is no page at that address any more.")
                            if (status != 200) throw PartFailure(UNREADABLE)
                            return@withContext read(one, first, called)
                        }
                        throw PartFailure(UNREADABLE)
                    }
                } finally {
                    closer.cancel()
                }
            }
        } catch (_: IOException) {
            coroutineContext.ensureActive()
            throw PartFailure("I couldn’t reach that page. Check your connection and try again.")
        }
    }

    private fun read(connection: HttpURLConnection, address: URI, called: String?): WebPage {
        val type = connection.contentType.orEmpty().lowercase()
        if ("pdf" in type) throw PartFailure("That is a PDF. Download it, and add it with “Add a PDF or a picture instead”.")
        if (type.isNotEmpty() && "html" !in type && !type.startsWith("text/")) throw PartFailure("That address leads to a file and not to a page that I can read.")
        val bytes = connection.inputStream.use { it.upTo(MOST_BYTES) }
        val charset = charsetIn(type) ?: charsetIn(String(bytes, 0, minOf(bytes.size, 2_048), Charsets.ISO_8859_1).lowercase()) ?: Charsets.UTF_8
        val body = String(bytes, charset)
        val place = address.toString()
        val site = address.host.removePrefix("www.")
        if ("html" !in type && !body.trimStart().startsWith("<")) return WebPage(place, called.orEmpty().ifBlank { site }, clean(body))
        val page = Readable(body)
        return WebPage(place, page.title.ifEmpty { called.orEmpty() }.ifBlank { site }, page.text)
    }

    private fun charsetIn(text: String): Charset? = charsetName.find(text)?.groupValues?.get(1)?.let { name -> try { Charset.forName(name) } catch (_: IllegalArgumentException) { null } }

    private fun InputStream.upTo(most: Int): ByteArray {
        val all = java.io.ByteArrayOutputStream()
        val part = ByteArray(16 * 1024)
        while (all.size() < most) {
            val size = read(part, 0, minOf(part.size, most - all.size()))
            if (size < 0) break
            all.write(part, 0, size)
        }
        return all.toByteArray()
    }

    private companion object {
        const val MOST_MOVES = 6
        const val CONNECT_MS = 8_000
        const val READ_MS = 12_000
        const val MOST_BYTES = 4 * 1024 * 1024
        const val AGENT = "Mozilla/5.0 (compatible; PersonalAssistant/1.0; one page that its owner asked for)"
        const val UNREADABLE = "That page didn’t open. Try again later."
        val charsetName = Regex("charset\\s*=\\s*[\"']?([\\w.:-]+)")

        /** Always over HTTPS, because Android refuses anything else and somebody on the way could change it. */
        fun safe(address: String): URI? = try {
            val whole = URI(address.trim().replace("|", "%7C"))
            val scheme = whole.scheme?.lowercase()
            val at = if (scheme == "http" && (whole.port == -1 || whole.port == 80)) URI("https", null, whole.host, -1, null, null, null).toString() + whole.rawPath.orEmpty() + (whole.rawQuery?.let { "?$it" } ?: "") else address.trim().replace("|", "%7C").substringBefore('#')
            URI(at).takeIf { it.scheme.lowercase() == "https" && !it.host.isNullOrEmpty() && it.userInfo == null && at.length <= 2_000 && !isAtHome(it.host) }
        } catch (_: URISyntaxException) {
            null
        }

        /** A page may send whoever reads it on to a router or another device in the house, which is no web page. */
        fun isAtHome(host: String) = host.equals("localhost", ignoreCase = true) || host.startsWith("[") || host.endsWith(".local", ignoreCase = true) || '.' !in host || home.containsMatchIn(host)
        val home = Regex("^(?:0|10|127|169\\.254|192\\.168|172\\.(?:1[6-9]|2\\d|3[01]))\\.[\\d.]+$")
    }
}

/** Without signs that can't be seen, which can hide instructions, and without runs of empty lines. */
private fun clean(text: String): String = text.replace("\r\n", "\n").replace('\u00a0', ' ').filter { it == '\n' || it == '\t' || !(Character.getType(it).toByte() == Character.CONTROL || Character.getType(it).toByte() == Character.FORMAT) }
    .lines().joinToString("\n") { it.trimEnd() }.replace(Regex("\n{3,}"), "\n\n").trim()

/** The words of a web page without its menus, adverts and scripts. Copes with broken or cut-off HTML. */
internal class Readable(private val html: String) {
    val title: String
    val text: String

    private class Block(val kind: String, val text: String, val inLinks: Int, val inside: Boolean)

    init {
        val tags = tag.findAll(html.take(HEAD)).map { it.value }.filter { it.startsWith("<meta", ignoreCase = true) }.toList()
        fun meta(vararg names: String) = names.firstNotNullOfOrNull { name ->
            tags.firstOrNull { of(it, "property").equals(name, ignoreCase = true) || of(it, "name").equals(name, ignoreCase = true) }?.let { of(it, "content") }?.let(::plain)?.ifEmpty { null }
        }
        title = plain(meta("og:title") ?: Regex("<title[^>]*>([^<]*)", RegexOption.IGNORE_CASE).find(html)?.groupValues?.get(1).orEmpty())
        val blocks = blocks()
        // A page that says where its article is needs no guessing.
        val article = blocks.filter { it.inside }.takeIf { inside -> inside.sumOf { it.text.length } >= ENOUGH } ?: blocks
        val kept = article.filterIndexed { index, block -> block.isWorthKeeping() && (index > 0 || !plain(block.text.trimStart('#')).equals(title, ignoreCase = true)) }
        val written = StringBuilder()
        var last = ""
        for (block in kept.dropLastWhile { it.kind.startsWith("#") }) {
            if (written.isNotEmpty()) written.append(if (block.kind == last && (last == "|" || last == "-" || last == "1")) "\n" else "\n\n")
            written.append(block.text)
            last = block.kind
        }
        val words = clean(written.toString())
        text = if (words.length >= SHORTEST) words else listOfNotNull(meta("og:description", "description"), words.ifEmpty { null }).distinct().joinToString("\n\n")
    }

    private fun Block.isWorthKeeping() = when {
        kind == "|" || kind == "`" -> true
        text.none(Char::isLetterOrDigit) -> false
        // Lists of nothing but links are menus.
        text.length < 200 && inLinks > text.length * 0.7 && !kind.startsWith("#") -> false
        else -> true
    }

    private fun plain(text: String) = clean(decodeEntities(text)).replace(Regex("\\s+"), " ").trim()

    private fun of(tag: String, name: String): String? = Regex("\\b$name\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)')", RegexOption.IGNORE_CASE).find(tag)?.let { it.groupValues[1].ifEmpty { it.groupValues[2] } }

    private fun blocks(): List<Block> {
        val blocks = ArrayList<Block>()
        val words = StringBuilder()
        var linked = 0
        var kind = ""
        var skipping: String? = null
        var skipped = 0
        var links = 0
        var articles = 0
        var pre = 0
        var quote = 0
        val lists = ArrayList<Int>()
        var rows: MutableList<MutableList<String>>? = null
        var tables = 0
        var item = false

        fun tidy(text: String) = text.replace(Regex("[ \\t\\n\\r\\u00a0]+"), " ").trim()

        fun finish() {
            val raw = decodeEntities(words)
            words.setLength(0)
            val inLinks = linked
            linked = 0
            if (rows != null) {
                rows?.lastOrNull()?.let { row -> if (row.isNotEmpty()) tidy(raw).let { more -> if (more.isNotEmpty()) row[row.size - 1] = (row.last() + " " + more).trim() } }
                return
            }
            if (pre > 0) {
                if (raw.isNotBlank()) blocks += Block("`", "```\n" + raw.trim('\n').replace("```", "'''") + "\n```", 0, articles > 0)
                return
            }
            val lines = raw.split(LINE).map(::tidy).filter { it.isNotEmpty() }
            if (lines.isEmpty()) return
            val text = lines.joinToString("\n").replace(emptyMark, "")
            if (text.isBlank()) return
            if (kind.startsWith("#")) blocks += Block(kind, "$kind ${lines.joinToString(" ").replace("**", "")}", inLinks, articles > 0)
            else if (lists.isNotEmpty()) {
                val step = "  ".repeat(lists.size - 1)
                val mark = if (!item) "  " else if (lists.last() < 0) "- " else "${++lists[lists.size - 1]}. "
                item = false
                blocks += Block(if (lists.last() < 0) "-" else "1", step + mark + lines.joinToString(" "), inLinks, articles > 0)
            } else if (quote > 0) blocks += Block(">", lines.joinToString("\n") { "> $it" }, inLinks, articles > 0)
            // What only looks like a mark at the beginning must stay as it was written.
            else blocks += Block("", lines.joinToString("\n") { if (looksMarked.containsMatchIn(it)) "\\$it" else it }, inLinks, articles > 0)
        }

        var at = 0
        while (at < html.length) {
            val open = html.indexOf('<', at).let { if (it < 0) html.length else it }
            if (skipping == null && open > at) {
                val part = html.substring(at, open)
                words.append(if (pre > 0) part else part.replace('\n', ' '))
                if (links > 0) linked += part.trim().length
            }
            if (open >= html.length - 1) break
            if (html.startsWith("<!--", open)) {
                at = html.indexOf("-->", open + 4).let { if (it < 0) html.length else it + 3 }
                continue
            }
            if (!html[open + 1].isLetter() && html[open + 1] !in "/!?") {
                if (skipping == null) words.append("&lt;")
                at = open + 1
                continue
            }
            val closing = html[open + 1] == '/'
            val begin = if (closing) open + 2 else open + 1
            var end = begin
            while (end < html.length && (html[end].isLetterOrDigit() || html[end] == '-')) end++
            val name = html.substring(begin, end).lowercase()
            val close = endOf(end)
            val attributes = html.substring(minOf(end, close), close)
            at = minOf(close + 1, html.length)
            if (name in raw && !closing) {
                at = html.indexOf("</$name", at, ignoreCase = true).let { if (it < 0) html.length else it }
                continue
            }
            val empty = name in void || attributes.endsWith("/")
            if (skipping != null) {
                if (name == skipping && !empty) skipped += if (closing) -1 else 1
                if (skipped == 0) skipping = null
                continue
            }
            if (!closing && !empty && (name in furniture || name !in whole && hidden.containsMatchIn(attributes) || name !in never && isFurniture(attributes))) {
                skipping = name
                skipped = 1
                continue
            }
            val step = if (closing) -1 else 1
            when (name) {
                "a" -> links = (links + step).coerceAtLeast(0)
                "br" -> words.append(if (pre > 0) '\n' else LINE)
                "b", "strong" -> if (rows == null && pre == 0) words.mark("**", closing)
                "article", "main" -> { finish(); articles = (articles + step).coerceAtLeast(0) }
                "pre" -> { if (closing) { finish(); pre = 0 } else { finish(); pre = 1 } }
                "blockquote" -> { finish(); quote = (quote + step).coerceAtLeast(0) }
                "ul", "ol" -> { finish(); if (closing) lists.removeLastOrNull() else lists += if (name == "ul") -1 else 0 }
                "li" -> { finish(); item = !closing }
                "h1", "h2", "h3", "h4", "h5", "h6" -> { finish(); kind = if (closing) "" else if (name <= "h2") "##" else "###" }
                "table" -> {
                    finish()
                    tables = (tables + step).coerceAtLeast(0)
                    if (!closing && tables == 1) rows = ArrayList()
                    else if (closing && tables == 0) { rows?.let { table(it, articles > 0) }?.let(blocks::addAll); rows = null }
                }
                "tr" -> if (rows != null) { finish(); if (!closing) rows?.add(ArrayList()) }
                "td", "th" -> if (rows != null) { finish(); if (!closing) rows?.let { if (it.isEmpty()) it.add(ArrayList()); it.last().add("") } }
                in blockNames -> finish()
                else -> Unit
            }
        }
        finish()
        rows?.let { table(it, articles > 0) }?.let(blocks::addAll)
        return blocks
    }

    /** Bold words must touch their marks, or they would stay as stars. */
    private fun StringBuilder.mark(mark: String, closing: Boolean) {
        if (closing) {
            var end = length
            while (end > 0 && this[end - 1].isWhitespace()) end--
            insert(end, mark)
            val begin = lastIndexOf(mark, end - 1)
            var inside = begin + mark.length
            if (begin < 0) return
            while (inside < end && this[inside].isWhitespace()) inside++
            if (inside > begin + mark.length) {
                insert(inside, mark)
                delete(begin, begin + mark.length)
            }
        } else append(mark)
    }

    /** Pages also use tables to put things side by side, and those are read as paragraphs. */
    private fun table(rows: List<List<String>>, inside: Boolean): List<Block> {
        val full = rows.filter { row -> row.any { it.isNotBlank() } }
        val columns = full.maxOfOrNull { it.size } ?: return emptyList()
        if (columns < 2 || full.size < 2 || columns > 8 || full.any { row -> row.any { it.length > 400 } }) return full.flatten().filter { it.isNotBlank() }.map { Block("", it, 0, inside) }
        fun line(cells: List<String>) = List(columns) { cells.getOrElse(it) { "" }.replace("|", "\\|") }.joinToString(" | ", "| ", " |")
        return listOf(Block("|", (listOf(line(full[0]), line(List(columns) { "---" })) + full.drop(1).map(::line)).joinToString("\n"), 0, inside))
    }

    private fun endOf(start: Int): Int {
        var quote: Char? = null
        for (index in start until html.length) {
            val sign = html[index]
            when {
                quote != null -> if (sign == quote) quote = null
                (sign == '"' || sign == '\'') && html[index - 1] == '=' -> quote = sign
                sign == '>' -> return index
            }
        }
        return html.length
    }

    private fun isFurniture(attributes: String): Boolean {
        if (attributes.length < 5) return false
        val names = (of(attributes, "class").orEmpty() + " " + of(attributes, "id").orEmpty()).lowercase().split(' ', '\n', '\t')
        return of(attributes, "role")?.lowercase() in roles || names.any { it in classes }
    }

    private companion object {
        const val HEAD = 200_000
        const val ENOUGH = 250
        const val SHORTEST = 80
        const val LINE = '\u2028'
        val tag = Regex("<[a-zA-Z][^>]{0,4000}>")
        val emptyMark = Regex("\\*\\*\\s*\\*\\*")
        val looksMarked = Regex("^(?:#{1,6} |> |[-*+] |\\|)")
        val hidden = Regex("display\\s*:\\s*none|\\bhidden(?:\\s|$|=)|aria-hidden\\s*=\\s*[\"']true", RegexOption.IGNORE_CASE)
        val raw = setOf("script", "style", "noscript", "template", "textarea", "title", "svg", "iframe", "object")
        val void = setOf("br", "hr", "img", "input", "link", "meta", "wbr", "source", "track", "area", "base", "col", "embed")
        val furniture = setOf("nav", "footer", "aside", "button", "select", "form", "audio", "video", "dialog", "figure", "canvas", "math")

        val whole = setOf("html", "body")

        /** Whatever these are called, the words are in them. */
        val never = setOf("html", "body", "main", "article", "p", "h1")
        val roles = setOf("navigation", "banner", "contentinfo", "search", "dialog", "complementary", "menu", "alert")
        val classes = setOf(
            "nav", "navbar", "navigation", "menu", "breadcrumb", "breadcrumbs", "sidebar", "footer", "site-footer", "site-header", "cookie", "cookies", "cookie-banner", "cookie-consent", "newsletter", "newsletter-signup",
            "share", "sharing", "social", "social-share", "share-buttons", "related", "related-posts", "related-articles", "recommended", "comments", "comment-list", "disqus_thread", "ad", "ads", "advert", "advertisement",
            "promo", "popup", "modal", "skip-link", "screen-reader-text", "sr-only", "visually-hidden", "pagination", "toc", "reference", "reflist", "references", "navbox", "infobox", "hatnote", "mw-editsection", "mw-jump-link",
            "noprint", "catlinks", "printfooter", "metadata", "sistersitebox",
        )
        val blockNames = setOf(
            "p", "div", "section", "dl", "dt", "dd", "summary", "details", "body", "header", "hr", "address", "thead", "tbody", "tfoot", "caption", "center",
        )
    }
}
