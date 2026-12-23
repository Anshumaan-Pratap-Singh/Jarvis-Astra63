package dev.jarvis.astra63.core.hearing

private val CALLS = Regex(
    "\\b(?:stop|wait|hold on|hang on|pause|shut up|be quiet|quiet|enough|excuse me|listen|never mind|nevermind|cancel|no no|ruko|ruk jao|bas|chup)\\b|(?<!\\p{L})(?:रुको|रुक जाओ|बस|चुप|सुनो)(?!\\p{L})",
    RegexOption.IGNORE_CASE,
)
private val ONLY_CALLS = Regex(
    "(?:(?:ok|okay|please|now|just|iris|plato|brahma|jarvis|hey|oh|no|yes|it|that|talking|speaking|a|minute|second|moment|there|thanks|thank|you|for|me|stop|wait|hold|hang|on|pause|shut|up|be|quiet|enough|excuse|listen|never|mind|nevermind|cancel|ruko|bas|chup) ?)+",
    RegexOption.IGNORE_CASE,
)

private fun words(text: String) = text.lowercase().split(Regex("[^\\p{L}\\p{M}\\d']+")).filter { it.isNotEmpty() }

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
