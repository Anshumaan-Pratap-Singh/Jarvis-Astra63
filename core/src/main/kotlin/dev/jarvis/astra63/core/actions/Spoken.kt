package dev.jarvis.astra63.core.actions

/**
 * What the owner said, as plain lower-case words with digits for numbers. Each word remembers where it
 * came from, so a reminder keeps the owner's own wording: "Call Dave" and not "call dave".
 */
internal class Spoken private constructor(private val source: String, private val words: List<Word>) {
    private data class Word(val text: String, val start: Int, val end: Int)

    val tokens: List<String> = words.map { it.text }
    val text: String = tokens.joinToString(" ")
    val size get() = words.size

    fun slice(from: Int, to: Int = size) = Spoken(source, words.subList(from.coerceIn(0, to), to))

    /** The words that a regular expression matched in [text]. */
    fun slice(range: IntRange): Spoken {
        var offset = 0
        val inside = words.filter { word ->
            val start = offset
            offset += word.text.length + 1
            start >= range.first && start <= range.last
        }
        return Spoken(source, inside)
    }

    operator fun plus(other: Spoken) = Spoken(source, words + other.words)

    /** The owner's wording. Recognisers that shout in capitals are turned back into ordinary text. */
    fun original(): String {
        if (words.isEmpty()) return ""
        val pieces = mutableListOf<String>()
        var start = words.first().start
        var end = words.first().end
        for ((before, word) in words.zipWithNext()) {
            // Words that were cut out of the middle leave a gap.
            if (source.substring(before.end, word.start).any { it.isLetterOrDigit() }) {
                pieces += source.substring(start, end)
                start = word.start
            }
            end = word.end
        }
        pieces += source.substring(start, end)
        val text = pieces.joinToString(" ")
        val shouting = source.none { it.isLowerCase() } && source.count { it.isUpperCase() } > 3
        return if (shouting) text.lowercase() else text
    }

    companion object {
        private val token = Regex(
            """(\d{1,2})[:.](\d{2})(?![\d])|\d+\.\d+|\d+(?:st|nd|rd|th)\b|\d+|[ap]\s?\.\s?m\b\.?|o\s?['’]?\s?clock\b|%|&|£|\p{L}+(?:['’]\p{L}+)*"""
        )
        private val units = listOf(
            "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve",
            "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen",
        ).withIndex().associate { it.value to it.index } + mapOf("nought" to 0, "fourty" to 40)
        private val tens = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety")
            .withIndex().associate { it.value to (it.index + 2) * 10 } + ("fourty" to 40)
        // "second" is left alone because it is also a unit of time.
        private val ordinals = listOf(
            "first", "", "third", "fourth", "fifth", "sixth", "seventh", "eighth", "ninth", "tenth", "eleventh",
            "twelfth", "thirteenth", "fourteenth", "fifteenth", "sixteenth", "seventeenth", "eighteenth", "nineteenth",
        ).withIndex().associate { it.value to it.index + 1 } + mapOf("twentieth" to 20, "thirtieth" to 30)
        private val soundsLike = mapOf(
            "won" to 1, "to" to 2, "too" to 2, "free" to 3, "tree" to 3, "for" to 4, "fore" to 4, "fife" to 5,
            "sicks" to 6, "sick" to 6, "ate" to 8, "nein" to 9, "tent" to 10, "tan" to 10, "thirsty" to 30,
        )
        private val timeUnit = Regex("seconds?|secs?|minutes?|mins?|minuets?|hours?|hrs?")

        fun of(source: String): Spoken {
            val lower = String(CharArray(source.length) { source[it].lowercaseChar() })
            val raw = token.findAll(lower).map { match ->
                val text = match.value
                val normal = when {
                    match.groups[1] != null -> "${match.groupValues[1]}:${match.groupValues[2]}"
                    text == "%" -> "percent"
                    text == "&" -> "and"
                    text == "£" -> "pounds"
                    text.contains("clock") && text.startsWith("o") -> "oclock"
                    text[0].isDigit() && text.last().isLetter() -> text.dropLast(2) + "th"
                    text.length > 1 && text[0] in "ap" && text.contains('.') -> "${text[0]}m"
                    else -> text.replace("'", "").replace("’", "")
                }
                Word(normal, match.range.first, match.range.last + 1)
            }.toList()
            return Spoken(source, mishearings(numbers(letters(raw))))
        }

        /** "7 a m" and "wi fi" arrive as separate letters from some recognisers. */
        private fun letters(words: List<Word>): List<Word> = join(words) { a, b ->
            if ((a == "a" || a == "p") && b == "m" || a == "whats" && b == "app") a + b else null
        }

        private fun numbers(words: List<Word>): List<Word> {
            val result = mutableListOf<Word>()
            var i = 0
            while (i < words.size) {
                val start = i
                var value = tens[words[i].text] ?: units[words[i].text]
                val ordinal = ordinals[words[i].text]
                if (value == null) {
                    result += if (ordinal != null) words[i].copy(text = "${ordinal}th") else words[i]
                    i++
                    continue
                }
                i++
                var suffix = ""
                fun unitAfterTens() {
                    if (words[i - 1].text !in tens) return
                    val next = words.getOrNull(i)?.text ?: return
                    val unit = units[next]?.takeIf { it in 1..9 }
                    val last = ordinals[next]?.takeIf { it in 1..9 }
                    if (unit != null) value = value!! + unit
                    else if (last != null) { value = value!! + last; suffix = "th" }
                    if (unit != null || last != null) i++
                }
                unitAfterTens()
                if (suffix.isEmpty() && words.getOrNull(i)?.text == "hundred" && value!! in 1..23) {
                    value = value!! * 100
                    i++
                    val after = if (words.getOrNull(i)?.text == "and") i + 1 else i
                    val rest = words.getOrNull(after)?.text?.let { tens[it] ?: units[it] }
                    if (rest != null && rest > 0 && value!! < 1000) {
                        value = value!! + rest
                        i = after + 1
                        unitAfterTens()
                    }
                }
                result += Word("$value$suffix", words[start].start, words[i - 1].end)
            }
            return result
        }

        /** Turns "a timer for for minutes" and "wake me at ate" back into numbers, only where a number must be. */
        private fun mishearings(words: List<Word>): List<Word> = words.mapIndexed { i, word ->
            val number = soundsLike[word.text] ?: return@mapIndexed word
            val before = words.getOrNull(i - 1)?.text
            val after = words.getOrNull(i + 1)?.text
            val counts = after?.matches(timeUnit) == true &&
                before in setOf("for", "4", "in", "a", "another", "my")
            val hour = (before in setOf("at", "past", "half") ||
                before in setOf("for", "to") && word.text !in setOf("free", "sick", "tent", "tan", "thirsty")) &&
                number in 1..12 && (after == null || after in setOf("am", "pm", "oclock", "tomorrow", "tonight", "thirty"))
            if (counts || hour) word.copy(text = "$number") else word
        }

        private fun join(words: List<Word>, rule: (String, String) -> String?): List<Word> {
            val result = mutableListOf<Word>()
            for (word in words) {
                val last = result.lastOrNull()
                val joined = last?.let { rule(it.text, word.text) }
                if (joined != null) result[result.lastIndex] = Word(joined, last.start, word.end) else result += word
            }
            return result
        }
    }
}
