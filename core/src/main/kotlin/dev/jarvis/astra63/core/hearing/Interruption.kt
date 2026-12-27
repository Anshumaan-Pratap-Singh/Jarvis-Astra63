package dev.jarvis.astra63.core.hearing

private val CALLS = Regex(
    "\\b(?:stop|wait|hold on|hang on|pause|shut up|be quiet|quiet|enough|excuse me|listen|never mind|nevermind|cancel|no no|ruko|ruk jao|bas|chup)\\b|(?<!\\p{L})(?:रुको|रुक जाओ|बस|चुप|सुनो)(?!\\p{L})",
    RegexOption.IGNORE_CASE,
)
private val ONLY_CALLS = Regex(
    "(?:(?:ok|okay|please|now|just|iris|plato|brahma|saraswati|jarvis|hey|oh|no|yes|it|that|talking|speaking|a|minute|second|moment|there|thanks|thank|you|for|me|stop|wait|hold|hang|on|pause|shut|up|be|quiet|enough|excuse|listen|never|mind|nevermind|cancel|ruko|bas|chup) ?)+",
    RegexOption.IGNORE_CASE,
)

private fun words(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{M}\\d']+")).filter { it.isNotEmpty() }

/** The words, with "I've" as two and every apostrophe alike, because he may say one and a microphone hear the other. */
private fun spelled(text: String) = words(text.replace('’', '\'').replace(Regex("(?<=\\p{L})'(?=(?:ve|m|ll|re|d)\\b)", RegexOption.IGNORE_CASE), " '")).map { it.trim('\'') }.filter { it.isNotEmpty() }

private val MYSELF = setOf("i", "my", "me", "mine", "myself", "we", "our", "us")

/**
 * Whether [heard] is something that Jarvis himself said in [reply], and not the owner. Nearly all of its words have to be
 * there in the same order and close together. With [asMyself] that goes for "I" and "my" as well, which tells his "I
 * changed my dots" from the owner's own words, which he repeats with "you" and "your".
 */
fun echoes(heard: String, reply: String, asMyself: Boolean = false): Boolean {
    val words = spelled(heard)
    val said = spelled(reply)
    if (words.size < 4) return false
    val reach = words.size + 2 + words.size / 4
    for (from in 0..maxOf(0, said.size - reach)) {
        val near = said.subList(from, minOf(said.size, from + reach))
        val shared = shared(words, near)
        if (shared.size * 5 >= words.size * 4 && (!asMyself || shared.count { it in MYSELF } == words.count { it in MYSELF })) return true
    }
    return false
}

/** The longest row of words that both have in the same order. */
private fun shared(a: List<String>, b: List<String>): List<String> {
    val long = Array(a.size + 1) { IntArray(b.size + 1) }
    for (i in a.indices.reversed()) for (j in b.indices.reversed()) long[i][j] = if (a[i] == b[j]) long[i + 1][j + 1] + 1 else maxOf(long[i + 1][j], long[i][j + 1])
    var i = 0
    var j = 0
    return buildList {
        while (i < a.size && j < b.size) if (a[i] == b[j]) { add(a[i]); i++; j++ } else if (long[i + 1][j] >= long[i][j + 1]) i++ else j++
    }
}

/**
 * Tells the owner's voice from Jarvis's own, which the microphone also hears while Jarvis speaks. Phones take most of
 * that echo away but not all, so what counts is whether the words are his.
 *
 * @param saying Everything in the reply so far.
 */
class Interruption(private val saying: () -> String) {
    /** Whether these are the owner's words, so that Jarvis should stop. */
    fun cuts(heard: String): Boolean {
        val said = words(saying()).toHashSet()
        val call = CALLS.find(heard)
        if (call != null && words(call.value).any { it !in said }) return true
        val all = words(heard)
        val own = all.count { it !in said }
        return own >= 3 && own * 10 >= all.size * 6
    }

    /** What the owner asked, without an echo before it. Null when he only wanted silence. */
    fun request(heard: String): String? {
        if (ONLY_CALLS.matches(words(heard).joinToString(" "))) return null
        val said = " " + words(saying()).joinToString(" ") + " "
        val parts = heard.trim().split(Regex("\\s+"))
        // The longest beginning that Jarvis was just saying. Three words in a row are no accident.
        val echo = (parts.size downTo 3).firstOrNull { many -> " " + words(parts.take(many).joinToString(" ")).joinToString(" ") + " " in said } ?: 0
        return parts.drop(echo).joinToString(" ").trimStart(' ', ',', '.', '?', '!').replaceFirstChar(Char::uppercase).takeIf { Transcript.isMeaningful(it) }
    }
}
