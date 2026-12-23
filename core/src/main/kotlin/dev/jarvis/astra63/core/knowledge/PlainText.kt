package dev.jarvis.astra63.core.knowledge

/**
 * The readable paragraphs of an article, in order. Drops tables, notes, navigation, references and other
 * furniture, and stops at the closing sections. Copes with broken or cut-off HTML.
 */
internal fun articleParagraphs(html: String): List<String> {
    val paragraphs = mutableListOf<String>()
    val current = StringBuilder()
    var heading = false
    var skipping: String? = null
    var depth = 0

    fun finish(): Boolean {
        val text = decodeEntities(current).replace(EMPTY_BRACKETS, "").replace(BRACKET_LEFTOVER, "(").trim()
        current.setLength(0)
        if (heading) return text.lowercase() !in CLOSING_SECTIONS
        if (text.any { it.isLetter() } && !text.startsWith(KIWIX_FOOTER)) paragraphs += text
        return true
    }

    var index = 0
    while (index < html.length) {
        val open = html.indexOf('<', index).let { if (it < 0) html.length else it }
        if (skipping == null) current.append(html, index, open)
        if (open >= html.length - 1) break
        if (html.startsWith("<!--", open)) {
            index = html.indexOf("-->", open + 4).let { if (it < 0) html.length else it + 3 }
            continue
        }
        val closing = html[open + 1] == '/'
        val nameStart = if (closing) open + 2 else open + 1
        var nameEnd = nameStart
        while (nameEnd < html.length && html[nameEnd].isLetterOrDigit()) nameEnd++
        val name = html.substring(nameStart, nameEnd).lowercase()
        if (!html[open + 1].isLetter() && html[open + 1] !in "/!?") {
            if (skipping == null) current.append('<')
            index = open + 1
            continue
        }
        val end = html.tagEnd(nameEnd)
        index = minOf(end + 1, html.length)

        if (name in RAW_TEXT && !closing) {
            index = html.indexOf("</$name", index, ignoreCase = true).let { if (it < 0) html.length else it }
            continue
        }
        if (skipping != null) {
            if (name == skipping && html[end - 1] != '/') depth += if (closing) -1 else 1
            if (depth == 0) skipping = null
            continue
        }
        if (!closing && name !in VOID && html[end - 1] != '/' && isFurniture(name, html.substring(nameEnd, end))) {
            skipping = name
            depth = 1
            continue
        }
        if (name in BLOCKS) {
            if (!finish()) return paragraphs
            heading = !closing && name.length == 2 && name[0] == 'h' && name[1] in '1'..'6'
        } else if (name == "br") {
            current.append(' ')
        }
    }
    finish()
    return paragraphs
}

/** The plain text of a short piece of HTML, such as a search result. */
internal fun fragmentText(html: String): String = decodeEntities(html.replace(TAG, ""))

/** The index of the tag's closing bracket, ignoring any inside quoted attributes. */
private fun String.tagEnd(start: Int): Int {
    var quote: Char? = null
    for (index in start until length) {
        val char = this[index]
        when {
            quote != null -> if (char == quote) quote = null
            char == '"' || char == '\'' -> quote = char
            char == '>' -> return index
        }
    }
    return length
}

private fun isFurniture(name: String, attributes: String): Boolean {
    if (name in FURNITURE) return true
    if (attributes.length < SHORTEST_CLASS) return false
    if (("display" in attributes || "respelling" in attributes) && HIDDEN.containsMatchIn(attributes)) return true
    val classes = CLASS.find(attributes)?.let { it.groupValues[1] + it.groupValues[2] } ?: return false
    return classes.split(' ', '\n', '\t').any { it.lowercase() in FURNITURE_CLASSES }
}

internal fun decodeEntities(text: CharSequence): String = ENTITY.replace(text) { match ->
    val name = match.groupValues[1]
    val code = when {
        name.startsWith("#x", ignoreCase = true) -> name.drop(2).toIntOrNull(16)
        name.startsWith("#") -> name.drop(1).toIntOrNull()
        else -> NAMED[name]?.code
    }
    if (code != null && Character.isValidCodePoint(code)) String(Character.toChars(code)) else match.value
}

private val FURNITURE = setOf("table", "figure", "nav", "footer", "aside", "math", "svg", "button", "select", "audio", "video", "head")
private val RAW_TEXT = setOf("script", "style", "noscript", "template", "textarea", "title")
private val VOID = setOf("br", "hr", "img", "input", "link", "meta", "wbr", "source", "track", "area", "base", "col", "embed")
private val BLOCKS = setOf(
    "p", "div", "section", "article", "blockquote", "ul", "ol", "li", "dl", "dt", "dd", "pre", "summary", "details",
    "h1", "h2", "h3", "h4", "h5", "h6", "body", "main", "header", "hr",
)

/** The classes that Wikipedia marks as not part of the prose, including those its own summaries leave out. */
private val FURNITURE_CLASSES = setOf(
    "reference", "references", "reflist", "refbegin", "mw-references-wrap", "infobox", "navbox", "navbar", "sidebar",
    "vertical-navbox", "hatnote", "dablink", "rellink", "metadata", "ambox", "mbox-small", "noprint", "noexcerpt",
    "nomobile", "shortdescription", "thumb", "gallery", "toc", "mw-editsection", "mw-empty-elt", "catlinks",
    "printfooter", "sistersitebox", "side-box", "portalbox", "sortkey", "error", "mw-ext-cite-error", "mwe-math-element",
    "ext-phonos", "ipa", "ipa-label", "listen", "geo-inline", "coordinates",
)
internal val CLOSING_SECTIONS = setOf(
    "see also", "references", "external links", "further reading", "notes", "notes and references", "bibliography",
    "citations", "sources", "footnotes",
)
private val NAMED = mapOf(
    "amp" to '&', "lt" to '<', "gt" to '>', "quot" to '"', "apos" to '\'', "nbsp" to ' ', "ndash" to '–', "mdash" to '—',
    "hellip" to '…', "lsquo" to '‘', "rsquo" to '’', "ldquo" to '“', "rdquo" to '”', "minus" to '−', "times" to '×',
    "deg" to '°', "pound" to '£', "euro" to '€', "thinsp" to ' ', "shy" to '\u00ad',
)
private const val SHORTEST_CLASS = 8
private const val KIWIX_FOOTER = "This article is issued from"
private val CLASS = Regex("""\bclass\s*=\s*(?:"([^"]*)"|'([^']*)')""", RegexOption.IGNORE_CASE)
private val HIDDEN = Regex("""display\s*:\s*none|\btitle="[^"]*respelling""", RegexOption.IGNORE_CASE)
private val ENTITY = Regex("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z]{2,8});")
private val TAG = Regex("<[a-zA-Z/!][^>]{0,2000}>")
private val EMPTY_BRACKETS = Regex("""\s?\([\s,;:]*\)""")
private val BRACKET_LEFTOVER = Regex("""\([\s,;:]+""")
