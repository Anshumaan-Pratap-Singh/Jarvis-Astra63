package dev.jarvis.astra63.core.hearing

import java.text.Normalizer
import java.util.Locale

/**
 * Writes names the way the owner writes them. No recogniser can know whether a sister is Kavya or Kavia, because both sound
 * the same. The owner's memories and notes do know. So a name that sounds like one of [names] becomes that one.
 *
 * @param names The most frequent first. Of two that sound the same, the first counts.
 */
class KnownNames(names: Collection<String>) {
    private class Known(val name: String, val sound: Sound) {
        val common = name.lowercase(Locale.UK) in COMMON_NAMES
    }

    private val spelled = names.reversed().associateBy { it.lowercase(Locale.UK) }
    private val known = names.map { Known(it, Sound.of(it)) }.filter { it.sound.rough.length >= 2 }.groupBy { it.sound.rough }

    /** Whether it is one of the names, in this spelling. */
    fun has(word: String) = word.lowercase(Locale.UK) in spelled

    fun fix(text: String): String {
        if (known.isEmpty()) return text
        return WORD.replace(text) { word ->
            // Every sentence begins with a capital letter, so there it takes more to be a name.
            val begins = beginsSentence(text, word.range.first)
            if (begins && !DOES.containsMatchIn(text.substring(word.range.last + 1))) word.value else meant(word.value, if (begins) 0f else CLOSE)
        }
    }

    /** Recognisers write a name with a capital letter, even one that they don't know. */
    private fun meant(heard: String, most: Float): String {
        if (!heard[0].isUpperCase()) return heard
        val plain = heard.lowercase(Locale.UK)
        spelled[plain]?.let { return it }
        if (plain in ORDINARY) return heard
        val sound = Sound.of(heard)
        val alike = known[sound.rough] ?: return heard
        alike.find { it.sound.letters == sound.letters }?.let { return it.name }
        // What the recogniser knows well it also hears well, so there only the spelling can be another one.
        if (plain in COMMON_NAMES) return heard
        val (best, distance) = alike.filter { !it.common }.map { it to it.sound.distance(sound) }.minByOrNull { it.second } ?: return heard
        return if (distance <= most) best.name else heard
    }

    companion object {
        val NONE = KnownNames(emptyList())
        private val WORD = Regex("""\p{L}[\p{L}\p{M}]+(?:-\p{L}[\p{L}\p{M}]+)?""")

        /** What follows somebody's name when a sentence begins with it. */
        private val DOES = Regex("""^(?:['’]s|,? (?:is|was|has|had|will|and|said|says|told|wants|likes|loves|lives|works|called|asked|came|comes)\b)""")
        private const val CLOSE = 0.75f

        /** Written with a capital letter, but not a name that anybody would misspell. */
        private val ORDINARY = (
            "monday tuesday wednesday thursday friday saturday sunday january february march april may june july august september october " +
                "november december english british god okay mr mrs ms dr mum dad"
            ).split(' ').toSet()

        /** The names in what the owner wrote or said, the most frequent first. */
        fun of(texts: Sequence<String>): KnownNames {
            val counts = HashMap<String, Int>()
            for (text in texts) for (word in WORD.findAll(text)) {
                val name = word.value
                if (!name[0].isUpperCase() || name.none(Char::isLowerCase) || name.lowercase(Locale.UK) in ORDINARY) continue
                if (!beginsSentence(text, word.range.first) || DOES.containsMatchIn(text.substring(word.range.last + 1)) && name !in PRONOUNS) counts.merge(name, 1, Int::plus)
            }
            return KnownNames(counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key })
        }

        private val PRONOUNS = "He She It That This There Who What Everybody Everyone Somebody Someone Nobody One Which Here Today Tomorrow Yesterday Work School".split(' ').toSet()

        private fun beginsSentence(text: String, at: Int) = text.substring(0, at).trimEnd(' ', '\n', '“', '"', '‘', '(', '-', '*', '#').let { it.isEmpty() || it.last() in ".?!:" } ||
            text.lastIndexOf('\n', at).let { it >= 0 && text.substring(it, at).isBlank() }
    }
}

/**
 * Roughly how a name sounds: its consonants, and which vowels come before, between and after them. English spelling is too
 * loose for more, and the consonants are what a recogniser gets right.
 */
internal class Sound(val letters: String, private val consonants: String, private val vowels: List<Set<Char>>) {
    /** The consonants without the difference between a "t" and a "d", which is easily misheard. */
    val rough = consonants.map { ROUGH[it] ?: it }.joinToString("")

    /** How far apart two names with the same [rough] consonants are. 0 when they sound the same. */
    fun distance(other: Sound): Float {
        val hard = consonants.indices.count { consonants[it] != other.consonants[it] } * 0.5
        return (hard + vowels.indices.sumOf { apart(vowels[it], other.vowels[it], it) }).toFloat()
    }

    private fun apart(here: Set<Char>, there: Set<Char>, at: Int): Double = when {
        here == there -> 0.0
        here.isEmpty() || there.isEmpty() -> if (at == 0) 1.0 else if (at == vowels.lastIndex) 0.75 else 0.5
        here.any { it in there } -> 0.25
        else -> 1.0
    }

    companion object {
        private val ROUGH = mapOf('d' to 't', 'b' to 'p', 'g' to 'k', 'v' to 'f', 'S' to 's')

        /** How letters are said, with "S" for "sh" and "C" for "ch". */
        private val SPELLINGS = listOf(
            "^kn" to "n", "^wr" to "r", "^bh" to "b", "tch" to "C", "sch" to "S", "cz" to "C", "sz" to "S", "sh" to "S", "zh" to "S", "ch" to "C", "ph" to "f",
            "[bm]h" to "v", "th" to "t", "dh" to "d", "kh" to "k", "gh" to "g", "ck" to "k", "qu" to "kv", "x" to "ks", "c(?=[eiy])" to "s", "[cq]" to "k", "z" to "s", "w" to "v",
            "(?<=.)h" to "", "(?<=nn)e$" to "", "(.)\\1" to "$1", "y" to "i",
        ).map { (spelling, sound) -> Regex(spelling) to sound }

        fun of(name: String): Sound {
            val plain = Normalizer.normalize(name.lowercase(Locale.UK), Normalizer.Form.NFD).filter { it.isLetter() }.replace('ł', 'l').replace('ø', 'o')
            val letters = SPELLINGS.fold(plain) { word, (spelling, sound) -> spelling.replace(word, sound) }
            val consonants = StringBuilder()
            val vowels = arrayListOf(HashSet<Char>())
            for (letter in letters) when (letter) {
                'a' -> vowels.last() += 'a'
                'e', 'i' -> vowels.last() += 'i'
                'o', 'u' -> vowels.last() += 'u'
                else -> {
                    consonants.append(letter)
                    vowels += HashSet<Char>()
                }
            }
            return Sound(letters, consonants.toString(), vowels)
        }
    }
}
