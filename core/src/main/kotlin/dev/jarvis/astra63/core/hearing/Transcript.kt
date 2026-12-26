package dev.jarvis.astra63.core.hearing

import java.util.Locale

/** Cleans up what the recogniser wrote and decides whether it is worth answering. */
object Transcript {
    // The recogniser also knows Chinese and sometimes writes a character for a cough or a mumble.
    private val foreign = Regex("[\u3040-\u30ff\u3400-\u9fff\uf900-\ufaff]+")
    /** Hindi writes most of its vowels as marks on a letter. */
    private val MARKS = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK)
    private val spaces = Regex("\\s+")
    private val spaceBeforeMark = Regex("\\s+([,.?!])")
    private val doubledMark = Regex("([,.?!])[,.?!]+")
    private val lonelyI = Regex("\\bi(?=$|[\\s,.?!]|['’](?:m|ll|ve|d)\\b)")
    private val sentenceStart = Regex("(^|[.?!]\\s+)([a-z])")
    private val numberWords = setOf(
        "oh", "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "twenty", "thirty", "forty", "fifty", "hundred", "thousand", "double",
    )

    // Hesitations, breaths and stray words that a detector can cut out of a longer sentence or a noise.
    private val fragments = setOf(
        "uh", "um", "umm", "erm", "er", "err", "hm", "hmm", "mm", "mmm", "mhm", "ah", "oh", "ooh", "eh", "huh",
        "the", "a", "an", "and", "but", "or", "so", "of", "to", "it", "is", "in", "at", "i",
    )

    /** @param anyLanguage Whether the recogniser knows more than English, so that other letters are real words. */
    fun tidy(raw: String, anyLanguage: Boolean = false): String {
        // A letter that the recogniser can't write, such as the one in "François".
        var text = raw.replace("<unk>", "").replace('，', ',').replace('。', '.').replace('？', '?').replace('！', '!')
            .let { if (anyLanguage) it else it.replace(foreign, " ") }
            .replace(spaces, " ")
            .replace(spaceBeforeMark, "$1")
            .replace(doubledMark, "$1")
            .trimStart(' ', ',', '.', '?', '!', '-')
            .trimEnd()
        if (text.length > 4 && text.none { it.isLowerCase() }) text = text.lowercase(Locale.UK)
        text = Glossary.fix(text)
        text = collapseRepeats(text.split(' ').filter { it.isNotEmpty() }).joinToString(" ")
        return text.replace(lonelyI, "I").replace(sentenceStart) { it.groupValues[1] + it.groupValues[2].uppercase(Locale.UK) }
    }

    /** False for silence, hesitations and single stray words or letters. */
    fun isMeaningful(tidied: String): Boolean {
        val words = tidied.split(' ').map(::bare).filter { it.isNotEmpty() }
        return words.any { it !in fragments && (it.length > 1 || it[0].isDigit() || it[0].isLetter() && it[0].code > 0x36F) }
    }

    /**
     * Cuts three or more of one word to one, and drops an immediately repeated phrase of two to six words.
     * Leaves spoken numbers alone, because "one two one two" may be meant.
     */
    private fun collapseRepeats(words: List<String>): List<String> {
        val kept = mutableListOf<String>()
        var index = 0
        while (index < words.size) {
            val run = words.drop(index).takeWhile { bare(it) == bare(words[index]) }
            index += run.size
            for (word in if (run.size > 2 && !isNumber(run[0])) run.takeLast(1) else run) {
                kept += word
                val size = (6 downTo 2).firstOrNull { size ->
                    val tail = kept.takeLast(size).map(::bare)
                    kept.size >= size * 2 && tail.none(::isNumber) &&
                        kept.dropLast(size).takeLast(size).map(::bare) == tail
                } ?: continue
                repeat(size) { kept.removeAt(kept.size - size - 1) }
            }
        }
        return kept
    }

    private fun isNumber(word: String) = bare(word).let { it in numberWords || it.any(Char::isDigit) }

    private fun bare(word: String) = word.lowercase(Locale.UK).trim { !it.isLetterOrDigit() && it.category !in MARKS }
}
