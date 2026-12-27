package dev.jarvis.astra63.core.speaking

/** A word or a name of up to three words. */
private const val NAME = "([\\p{L}\\p{M}][\\p{L}\\p{M}'’-]*(?: [\\p{L}\\p{M}][\\p{L}\\p{M}'’-]*){0,2})"
private const val SOUND = "([\\p{L}\\p{M}][\\p{L}\\p{M}'’ -]{0,50})"
private const val BEGINS = "^(?:(?:no|hey|well|actually|please|and|but|so|oh)[, ]+)*"
private const val QUOTES = "[\"“”‘]"

private fun order(text: String) = Regex("$BEGINS$text[.!?]*$", RegexOption.IGNORE_CASE)

/** "It's pronounced brum-haa", which leaves open what is. */
private val IT_IS = order("(?:it(?:['’]s| is)|that(?:['’]s| is)) (?:pronounced(?: (?:like|as))?|said (?:like|as)) $SOUND")
private val WORD_IS = order("(?:the (?:word|name) )?$NAME is (?:pronounced(?: (?:like|as))?|said (?:like|as)) $SOUND")
private val MY_NAME = order("(?:you )?(?:say|pronounce) my name(?: (?:like|as))(?: this:?)? $SOUND")
private val SAY_LIKE = order("(?:you (?:should|have to|can) )?(?:say|pronounce) (?:the (?:word|name) )?$NAME (?:like|as) (?:this:? )?$SOUND")

/** "You're saying Brahma wrong" and "learn how I say Brahma". */
private val WRONG = order(
    "(?:you(?:['’]re| are|['’]ve been| have been| keep)? (?:still )?(?:saying|say|said|pronouncing|pronounce|pronounced) (?:the (?:word|name) )?$NAME (?:wrong|wrongly|incorrectly|badly)|" +
        "(?:that(?:['’]s| is)|this is) not how (?:you|to|i|we) (?:say|pronounce) $NAME|(?:learn|remember|practi[sc]e) how (?:i|to) (?:say|pronounce) $NAME|" +
        "you (?:don['’]t|can['’]t|didn['’]t) (?:say|pronounce) $NAME (?:right|properly|correctly))",
)
private val FORGET = order("forget (?:how (?:i|to|you) (?:say|pronounce)|the (?:pronunciation|sound) of) $NAME")
private val CHOICE = order("(?:the |number |option |i (?:like|want|choose) (?:the |number )?|it['’]s (?:the |number )?)*(one|two|three|four|first|second|third|fourth|[1-4])(?: one)?(?: is right| sounds right| please)?")
private val NONE = order("(?:none|neither)(?: of (?:them|those|these))?(?: (?:is|are|sounds?) right)?")
private val PLACES = listOf("one|first|1", "two|second|2", "three|third|3", "four|fourth|4").map { it.split('|') }
private val COUNTED = listOf("One", "Two", "Three", "Four")

private val SYLLABLE = Regex("[^aeiouy]*[aeiouy]+(?:[^aeiouy]+$|[^aeiouy](?=[^aeiouy][aeiouy]))?")
private val WIDE = mapOf('a' to "ah", 'e' to "ay", 'i' to "ee", 'o' to "oh", 'u' to "oo", 'y' to "ee")
private val SHORT = mapOf('a' to "uh", 'e' to "eh", 'i' to "ih", 'o' to "oh", 'u' to "oo", 'y' to "ih")

/** [word] with its vowels as most languages other than English say them, one syllable after another. */
private fun spelledOut(word: String, vowels: Map<Char, String>): String? {
    val parts = SYLLABLE.findAll(word.lowercase()).map { it.value }.toList()
    if (parts.joinToString("") != word.lowercase()) return null
    return parts.joinToString("-") { part ->
        val at = part.indexOfFirst { it in "aeiouy" }
        // A y before a vowel is a consonant, as in Priya.
        val from = if (part[at] == 'y' && part.getOrNull(at + 1)?.let { it in "aeiou" } == true) at + 1 else at
        val to = (from until part.length).firstOrNull { part[it] !in "aeiouy" } ?: part.length
        val sound = when (val run = part.substring(from, to)) { "aa" -> "ah"; "ee", "ea" -> "ee"; "oo", "ou" -> "oo"; "ai", "ei" -> "eye"; "au" -> "ow"; else -> vowels.getValue(run[0]) + if (run.length > 1) run.drop(1) else "" }
        part.substring(0, from) + sound + part.substring(to)
    }.replaceFirstChar(Char::uppercase)
}

/**
 * How the owner wants words to be said. He can tell Jarvis how a word sounds, or that it was wrong. Then Jarvis says it
 * in a few ways and he picks the right one by ear, because the letters alone don't settle it.
 *
 * @param saved What an earlier Jarvis kept, and [keep] keeps it for a later one.
 * @param scripts Whether the voice can read other alphabets just now.
 */
class Sayings(saved: String = "", private val keep: (String) -> Unit = {}, private val scripts: () -> Boolean = { true }) {
    private val own = LinkedHashMap<String, String>().apply {
        for (line in saved.lines()) line.split('|').takeIf { it.size == 2 }?.let { put(it[0], it[1]) }
    }
    private var offered: Pair<String, List<String>>? = null

    /** The owner's own sounds, by the word in small letters. */
    @Synchronized fun all(): Map<String, String> = LinkedHashMap(own)

    /** What to answer when [request] is about how something is said, or null. [before] is what Jarvis said last. */
    @Synchronized fun command(request: String, before: String?, ownerName: String? = null): String? {
        val text = request.replace(Regex(QUOTES), "").trim()
        val choice = offered
        offered = null
        if (choice != null) {
            CHOICE.find(text)?.let { said ->
                val at = PLACES.indexOfFirst { said.groupValues[1].lowercase() in it }
                val sound = choice.second.getOrNull(at) ?: return "There are only ${choice.second.size}. ${offer(choice.first, choice.second)}"
                return learn(choice.first, sound)
            }
            if (NONE.matches(text)) return "Then spell it for me the way it sounds. For example: say ${choice.first} like ${spelledOut(choice.first, WIDE) ?: "brum-haa"}."
        }
        FORGET.find(text)?.let { found ->
            val word = found.groupValues[1]
            return if (own.remove(word.lowercase()) == null) "I haven’t learned a way of my own to say that." else "I’ve forgotten that.".also { save() }
        }
        (SAY_LIKE.find(text)?.takeIf { alike(it.groupValues[1], it.groupValues[2]) } ?: WORD_IS.find(text)?.takeIf { it.groupValues[1].lowercase() !in listOf("it", "that", "this") })?.let { return told(it.groupValues[1], it.groupValues[2]) }
        MY_NAME.find(text)?.let { return told(ownerName ?: it.groupValues[1], it.groupValues[1]) }
        IT_IS.find(text)?.let { return told(meant(it.groupValues[1], before), it.groupValues[1]) }
        WRONG.find(text)?.let { found ->
            val word = found.groupValues.drop(1).first { it.isNotEmpty() }
            return offer(word, ways(word, null))
        }
        return null
    }

    /** The recogniser often writes the usual spelling whatever it hears. That says nothing new, so let the ear decide. */
    private fun told(word: String, sound: String): String {
        val plain = sound.trim()
        return if (plain.equals(word, ignoreCase = true)) offer(word, ways(word, null)) else learn(word, plain)
    }

    private fun learn(word: String, sound: String): String {
        own.remove(word.lowercase())
        own[word.lowercase()] = sound
        while (own.size > MOST) own.remove(own.keys.first())
        save()
        return "Thank you. From now on I’ll say $word."
    }

    private fun save() = keep(own.entries.joinToString("\n") { "${it.key}|${it.value}" })

    private fun offer(word: String, ways: List<String>): String {
        if (ways.isEmpty()) return "Spell it for me the way it sounds. For example: say Brahma like brum-haa."
        offered = word to ways
        return "Which one is right? ${ways.withIndex().joinToString(" ") { (i, way) -> "${COUNTED[i]}: $way." }}"
    }

    private fun ways(word: String, heard: String?): List<String> {
        val known = known(word)
        return listOfNotNull(
            heard, known?.first?.takeIf { it.isNotEmpty() && scripts() }, known?.second, spelledOut(word, WIDE), spelledOut(word, SHORT), spelledOut(word, WIDE)?.let(::shortened),
        ).filterNot { it.equals(own[word.lowercase()], ignoreCase = true) }.distinctBy { it.lowercase() }.take(COUNTED.size)
    }

    /** With the first vowel short and the rest wide, as in Brahma. */
    private fun shortened(sound: String) = sound.replaceFirst("ah-", "uh-").takeIf { it != sound }

    /** The word of the last reply that "it" probably is, or [sound] itself. */
    private fun meant(sound: String, before: String?): String {
        val bare = sound.lowercase().filter(Char::isLetter)
        val words = Regex("[\\p{L}\\p{M}]{3,}").findAll(before.orEmpty()).map { it.value }.toSet()
        return words.filter { begins(it[0].lowercaseChar(), bare.firstOrNull()) }.map { it to apart(it.lowercase(), bare) }
            .filter { (word, d) -> d * 2 <= maxOf(word.length, bare.length) }.minByOrNull { it.second }?.first ?: sound
    }

    /** Vowels are heard as one another more often than consonants. */
    private fun begins(a: Char, b: Char?) = a == b || b != null && a in "aeiou" && b in "aeiou"

    /** Whether [sound] can be how [word] sounds. "Say hello like a pirate" means something else. */
    private fun alike(word: String, sound: String): Boolean {
        val (a, b) = listOf(word, sound).map { it.lowercase().filter(Char::isLetter) }
        return sound.any { it.code > 0x36F } || '-' in sound || apart(a, b) * 5 <= maxOf(a.length, b.length) * 3
    }

    private fun apart(a: String, b: String): Int {
        var row = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val next = IntArray(b.length + 1) { i + 1 }
            for (j in b.indices) next[j + 1] = minOf(row[j] + (if (a[i] == b[j]) 0 else 1), row[j + 1] + 1, next[j] + 1)
            row = next
        }
        return row[b.length]
    }

    private companion object { const val MOST = 300 }
}
