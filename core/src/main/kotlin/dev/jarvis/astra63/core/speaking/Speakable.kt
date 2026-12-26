package dev.jarvis.astra63.core.speaking

import dev.jarvis.astra63.core.language.languageOf

private const val CODE_NOTICE = "The code is on your screen."

private val CODE_BLOCK = Regex("(?m)^[ \\t]*```[\\s\\S]*?(?:```|\\z)")
private val TABLE_RULE = Regex("[|:\\-\\s]*-[|:\\-\\s]*")
private val QUOTE_MARK = Regex("^\\s*(?:>\\s*)+")
private val HEADING = Regex("^\\s*#{1,6}\\s+")
private val BULLET = Regex("^\\s*[\\-*+•‣–]\\s+(?:\\[[ xX]\\]\\s+)?")
private val NUMBERED = Regex("^([\\s*_]*\\d{1,3})[.)]\\s+")
private val HTML_TAG = Regex("</?(?!http)[a-zA-Z][^<>]*>")
private val LINK = Regex("!?\\[([^\\[\\]]*)\\]\\([^()\\s]*(?:\\([^()\\s]*\\)[^()\\s]*)*(?:\\s+\"[^\"]*\")?\\)")
private val FOOTNOTE = Regex("\\[\\^?\\d+\\]")
private val WEB_ADDRESS = Regex("<?https?://(?:www\\.)?([\\w.\\-]*\\w)(?::\\d+)?(?:[/?#][^\\s>]*?)?>?(?=[.,;:!?)\\]\"'”’*_]*(?:\\s|$))")
/** A sum between two dollar signs, as in "$5 + 4 = 9$", where they aren't money. */
private val FORMULA = Regex("(\\$\\$?)(?=\\S)([^\\$]*[=+^×÷*\\\\][^\\$]*)(?<=\\S)\\1(?!\\d)")
private val TIMES = Regex("(?<=\\d)\\s*\\*\\s*(?=\\d)")
private val ABOUT = Regex("(?<![\\w~])~(?=\\d)")
private val SNAKE_CASE = Regex("(?<=[A-Za-z0-9])_+(?=[A-Za-z0-9])")
private val SUMS = listOf(
    Regex("\\s*×\\s*") to " times ", Regex("\\s*÷\\s*") to " divided by ", Regex("(?<=[\\d)²³]) [+] (?=[\\d(√−])") to " plus ", Regex("(?<=[\\d)²³]) − (?=[\\d(√])") to " minus ",
    Regex("(?<![\\d\\w])−(?=[\\d(√])") to "minus ", Regex("√\\s*") to "the square root of ", Regex("(?<=[\\w)])²") to " squared", Regex("(?<=[\\w)])³") to " cubed",
    Regex("(?<=[\\d)])\\^(?=[\\d(−])") to " to the power of ", Regex("(?<=[\\d)²³%]) = (?=[\\d−])") to " equals ",
)
private val MARKS = Regex("\\\\(?=[^\\w\\s])|[*_`]|~~")
private val ARROW = Regex("\\s*[←-⇿]\\s*")
private val EMOJI = Regex("[\\x{1F000}-\\x{1FAFF}\\x{E0020}-\\x{E007F}\\u2300-\\u23FF\\u2600-\\u27BF\\u2B00-\\u2BFF\\uFE0F\\u200D\\u20E3]")
private val LATIN_SHORT_FORMS = listOf(
    Regex("(?i)\\be\\.\\s?g\\.,?") to "for example",
    Regex("(?i)\\bi\\.\\s?e\\.,?") to "that is",
)
private val SPACES = Regex("\\s+")
private val SPACE_BEFORE_MARK = Regex("\\s+(?=[.,!?;:](?:\\s|$))")

private const val CLOSERS = "\"'”’)]"

/**
 * The words to say for [text], without Markdown, links or emoji. Blank when there is nothing to say.
 * The screen keeps showing the original. A finished line gets a full stop, so that the voice pauses.
 */
fun speakable(text: String): String {
    val lines = CODE_BLOCK.replace(text, "$CODE_NOTICE\n").split('\n')
    val spoken = StringBuilder()
    var lineFinished = false
    lines.forEachIndexed { index, line ->
        val words = speakableLine(line)
        if (words.none(Char::isLetterOrDigit)) return@forEachIndexed
        if (lineFinished && !words.first().isLowerCase()) spoken.endSentence()
        if (spoken.isNotEmpty()) spoken.append(' ')
        spoken.append(words)
        lineFinished = index < lines.lastIndex
    }
    if (lineFinished) spoken.endSentence()
    return spoken.toString()
}

private fun speakableLine(line: String): String {
    if (TABLE_RULE.matches(line)) return ""
    var words = line.replace(QUOTE_MARK, "").replace(HEADING, "").replace(BULLET, "").replace(NUMBERED, "$1, ")
    if (words.trim().startsWith('|')) words = words.trim().trim('|').split('|').joinToString(", ") { it.trim() }
    words = words
        .replace(HTML_TAG, " ")
        .replace(LINK, "$1")
        .replace(FOOTNOTE, "")
        .replace(WEB_ADDRESS, "$1")
        .replace(FORMULA, "$2")
        .replace(TIMES, " times ")
        .replace(ABOUT, "about ")
        .replace(SNAKE_CASE, " ")
        .replace(MARKS, "")
        .replace(ARROW, ", ")
        .replace(EMOJI, " ")
    // These are read out in English, and a voice for another language has words of its own for them.
    val english = languageOf(words) == null
    if (english && words.any { it in "×÷√²³−^" }) for ((sign, said) in SUMS) words = words.replace(sign, said)
    if (english) for ((short, long) in LATIN_SHORT_FORMS) words = words.replace(short, long)
    return words.replace(SPACES, " ").replace(SPACE_BEFORE_MARK, "").trim().removePrefix(", ")
}

private fun StringBuilder.endSentence() {
    if (last { it !in CLOSERS } !in ".!?…,;:।。！？؟") append('.')
}
