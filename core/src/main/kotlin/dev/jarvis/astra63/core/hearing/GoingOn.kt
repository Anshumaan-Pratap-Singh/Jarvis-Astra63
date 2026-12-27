package dev.jarvis.astra63.core.hearing

/** Kind words that change nothing about what was asked. */
private val POLITE = Regex("""\W*(?:(?:please|thanks|thank you|cheers|okay|ok|now|then|mate|iris|plato|brahma|saraswati|jarvis)\W*)+""", RegexOption.IGNORE_CASE)

/** Words that only have a capital because the hearing took them for the beginning of a sentence. */
private val SMALL = setOf(
    "a", "an", "the", "and", "or", "but", "so", "because", "if", "when", "while", "that", "which", "who", "where", "in", "on", "at", "for", "from", "to", "of", "by", "with", "without",
    "about", "after", "before", "between", "during", "near", "next", "this", "tomorrow", "today", "tonight", "now", "my", "your", "his", "her", "our", "their", "is", "are", "not", "as",
    "like", "than", "then", "please", "also", "instead", "especially", "except", "into", "over", "under", "until", "using", "it", "every", "all", "only",
)

/** Whether [heard], which the owner said while Jarvis was already thinking about what came before, belongs to the request. */
fun goesOn(heard: String): Boolean = Transcript.isMeaningful(heard) && !POLITE.matches(heard)

/** One request out of what the owner said [before] a pause and after it. */
fun goneOn(before: String, more: String): String {
    val start = before.trimEnd(' ', '.', ',', '?', '!', '…')
    if (start.isEmpty()) return more
    val first = more.takeWhile { it.isLetter() }
    val rest = if (first.lowercase() in SMALL) more.replaceFirstChar(Char::lowercase) else more
    return "$start $rest".let { if (before.trimEnd().endsWith('?')) it.trimEnd('.') + if (it.endsWith('?')) "" else "?" else it }
}
