package dev.jarvis.astra63.core.hearing

import java.text.Normalizer
import java.util.Locale
import kotlin.math.abs

/**
 * Puts famous names right that a recogniser wrote down by their sound: "Walter Ulbrich", "Karl Barx" or "Amartiasen".
 *
 * Only names of several words are ever written. So many sounds one after the other hardly ever fit a famous name by chance,
 * and whoever is called something else keeps their name.
 *
 * @param names One in each line, in ordinary spelling. A name of one word only says that this word is spelled right.
 */
class FamousNames(names: Sequence<String>) {
    private class Famous(val name: String, val words: List<String>, val sound: String, val hard: Int) {
        val has = consonants(sound)
        val beats = beats(sound)
    }

    private val words = HashSet<String>()
    private val whole = HashSet<String>()

    /** By how many consonants they have. */
    private val famous: Map<Int, List<Famous>>

    init {
        val all = ArrayList<Famous>()
        val plains = HashMap<String, String>()
        val sounds = HashMap<String, String>()
        for (name in names) {
            val plain = name.split(' ').map { plains.getOrPut(it) { plain(it) } }
            if (plain.any { it.isEmpty() }) continue
            words += plain
            if (plain.size < 2) continue
            whole += plain.joinToString("")
            if (plain[0] in BEGINNINGS) continue
            val sound = name.split(' ').joinToString("") { sounds.getOrPut(it) { soundOf(it) } }
            all += Famous(name, plain, sound, hard(sound))
        }
        famous = all.groupBy { it.hard }
    }

    private class Word(all: String, from: Int) {
        /** Without the "'s" at its end, which isn't part of a name. */
        val text = all.replace(POSSESSIVE, "")
        val range = from until from + text.length
        val plain = plain(text)
        val sound = soundOf(text)

        /** The same when more of the name follows, as in "Rubik's Cube", or "George's Perek" for Georges Perec. */
        val plainInside = if (text.length < all.length) plain(all) else plain
        val soundInside = if (text.length < all.length) soundOf(all) else sound
        val named = text[0].isUpperCase()
    }

    /** The words [from] until [to] are [name]. [apart] says how much they sound like something else, for each consonant. */
    internal class Found(val from: Int, val to: Int, val at: IntRange, val name: String, val apart: Float)

    /** @param owners Whether a word is a name that the owner uses, which stays what it is. */
    fun fix(text: String, owners: (String) -> Boolean = { false }): String =
        found(text, owners).sortedByDescending { it.from }.fold(text) { fixed, one -> fixed.replaceRange(one.at, one.name) }

    internal fun found(text: String, owners: (String) -> Boolean = { false }): List<Found> {
        val heard = WORD.findAll(text).map { Word(it.value, it.range.first) }.toList()
        if (heard.none { it.named }) return emptyList()
        val stays = BooleanArray(heard.size) { owners(heard[it].text) || NUMERAL.matches(heard[it].text) }
        for (from in heard.indices) for (to in minOf(from + MOST_WORDS, heard.size) downTo from + 1) {
            if (isRight(heard.subList(from, to - 1).joinToString("") { it.plainInside } + heard[to - 1].plain)) stays.fill(true, from, to)
        }
        val found = ArrayList<Found>()
        for (from in heard.indices) {
            if (!heard[from].named || heard[from].plain in BEGINNINGS) continue
            for (to in from + 1..minOf(from + MOST_WORDS, heard.size)) {
                if (stays[to - 1] || to > from + 1 && !together(text, heard[to - 2], heard[to - 1])) break
                val goesOn = to < heard.size && heard[to].named && together(text, heard[to - 1], heard[to])
                meant(heard.subList(from, to), first = begins(text, heard[from].range.first), goesOn)?.let { (name, apart) ->
                    found += Found(from, to, heard[from].range.first..heard[to - 1].range.last, name, apart)
                }
            }
        }
        val taken = BooleanArray(heard.size)
        return found.sortedWith(compareBy({ it.apart - WIDER * (it.to - it.from) }, { it.from })).filter { one ->
            (one.from until one.to).none { taken[it] }.also { free -> if (free) taken.fill(true, one.from, one.to) }
        }
    }

    /** Whether it is a famous name as it stands, or one with an ending, as in "New Zealander" and "Academy Award". */
    private fun isRight(words: String) = words in whole || words + "s" in whole || ENDINGS.any { words.endsWith(it) && words.removeSuffix(it) in whole }

    private fun together(text: String, one: Word, next: Word) = text.substring(one.range.last + 1, next.range.first).let { it in BETWEEN }

    private fun begins(text: String, at: Int) = text.substring(0, at).trimEnd().let { it.isEmpty() || it.last() in ".?!:" }

    /**
     * Which name [heard] is, and how far its sound is from it.
     *
     * @param first It is where a sentence begins, and so has a capital letter anyway.
     * @param goesOn Another word with a capital letter follows, so it may only be half a name.
     */
    private fun meant(heard: List<Word>, first: Boolean, goesOn: Boolean): Pair<String, Float>? {
        val named = heard.count { it.named }
        if (first && named < 2) return null
        if (heard.last().let { !it.named && it.plain in BEGINNINGS }) return null
        val sound = heard.dropLast(1).joinToString("") { it.soundInside } + heard.last().sound
        val hard = hard(sound)
        if (hard < FEWEST) return null
        val known = heard.all { it.plain in words }
        if (known && goesOn || heard.size == 1 && (known || heard[0].plain.length < LONG)) return null
        val most = (if (known || named < heard.size && named < 2) SAME else if (heard.size == 1) ALONE else LIKE) * hard
        val beats = beats(sound)
        // The recogniser knows these, so it has probably heard them right.
        val sure = if (known) emptyList() else heard.map { it.plain }.filter { it in words }
        var best: Famous? = null
        var least = most
        var second = Float.MAX_VALUE
        val has = consonants(sound)
        val clearly = CLEARLY * hard
        for (count in hard - 2..hard + 2) for (one in famous[count].orEmpty()) {
            if (abs(one.sound.length - sound.length) > LONGER || missing(has, one.has) * LEAST_COST > least + clearly) continue
            val apart = apart(sound, one.sound, least + clearly) + abs(one.beats - beats) * A_BEAT + sure.count { it !in one.words } * OTHER * hard
            // Somebody else has the same surname far more often than the recogniser gets only the first name wrong.
            if (heard.size > 1 && heard.last().plain == one.words.last() && apart > SAME_SURNAME * hard) continue
            if (apart < least || best == null && apart <= least) {
                second = best?.let { least } ?: Float.MAX_VALUE
                best = one
                least = apart
            } else if (apart < second) {
                second = apart
            }
        }
        return best?.takeIf { second - least >= clearly }?.let { it.name to least / hard }
    }

    private companion object {
        val WORD = Regex("""\p{L}[\p{L}\p{M}'’]*""")
        val NUMERAL = Regex("[IVX]+")
        val POSSESSIVE = Regex("""['’]s?$""")
        val ENDINGS = listOf("s", "er", "ers", "n", "ns", "an", "ans", "ian", "ians")

        /** Words with a capital letter because a sentence or a title begins there. */
        val BEGINNINGS = (
            "a an the in on at of for from to by with about and or but if is are was were do does did can could will would shall should has have had may might " +
                "what which who whom whose when where why how that this these those there it its he she they we you i my your his her our their not no yes so as then " +
                "tell explain show give draw plot find play call make write read say let please during between under after before some many most " +
                "send ring text remind ask set add open start stop message email hey hi hello ok okay thanks thank"
            ).split(' ').toSet()
        val BETWEEN = setOf(" ", "-", "’s ", "'s ", "’ ", "' ")
        const val MOST_WORDS = 5
        const val FEWEST = 4
        const val LONG = 9
        const val LONGER = 5

        /** How far apart two sounds may be for each consonant: when all words are known ones, when it is only one word, and otherwise. */
        const val SAME = 0.04f
        const val ALONE = 0.07f
        const val LIKE = 0.17f

        /** The same when the last word is right already. */
        const val SAME_SURNAME = 0.09f

        /** What it adds when another word stands for one that the recogniser knows. */
        const val OTHER = 0.04f

        /** What a name may cost more for each word it is longer. "John Stewart Mill" is John Stuart Mill and not Jon Stewart. */
        const val WIDER = 0.05f

        /** So much further away any other name has to be. */
        const val CLEARLY = 0.03f
    }
}

private val marks = Regex("\\p{M}+")
private fun plain(word: String) = marks.replace(Normalizer.normalize(word.lowercase(Locale.ROOT), Normalizer.Form.NFD), "")
    .replace("ł", "l").replace("ø", "o").replace("ß", "ss").replace("æ", "ae").filter { it in 'a'..'z' }

private const val VOWELS = "aeiou"

private fun hard(sound: String) = sound.count { it !in VOWELS }

/** How many syllables it has. */
private fun beats(sound: String) = sound.indices.count { sound[it] in VOWELS && (it == 0 || sound[it - 1] !in VOWELS) }

/** What a syllable more or less costs. */
private const val A_BEAT = 0.4f

/** Consonants that are easily taken for each other. */
private val KINDS = listOf("td", "sSCJ", "kg", "pbvf", "nm", "lr")

/** How many consonants of each of the [KINDS] there are in [sound], in four bits each. */
private fun consonants(sound: String): Int = KINDS.withIndex().sumOf { (at, kind) -> minOf(sound.count { it in kind }, 15) shl at * 4 }

/** How many consonants one sound has more than the other. Turning one into the other costs at least [LEAST_COST] for each. */
private fun missing(one: Int, other: Int): Int {
    var sum = 0
    for (at in KINDS.indices) sum += abs((one shr at * 4 and 15) - (other shr at * 4 and 15))
    return sum
}

private const val LEAST_COST = 0.35f

/** How the letters of [word] are said, with "S" for "sh", "C" for "ch" and "J" for the beginning of "George". */
private fun soundOf(word: String): String {
    val letters = plain(word)
    val sound = StringBuilder()
    fun say(one: Char) {
        if (sound.isEmpty() || sound.last() != one) sound.append(one)
    }
    var at = 0
    while (at < letters.length) {
        val spelled = (3 downTo 1).firstNotNullOf { long -> if (at + long > letters.length) null else SPELLED[letters.substring(at, at + long)]?.let { long to it } ?: if (long == 1) 1 to letters.substring(at, at + 1) else null }
        val next = letters.getOrNull(at + 1)
        when {
            at == 0 && letters.startsWith("kn") || at == 0 && letters.startsWith("ps") || at == 0 && letters.startsWith("wr") -> say(letters[1]).also { at++ }
            at == 0 && letters[0] == 'x' -> say('s')
            // "Mata Hari" and "Doohan", but not "John" or "Dahl".
            letters[at] == 'h' && at > 0 && !(letters[at - 1] in VOWELS && next != null && next in VOWELS) -> Unit
            letters.startsWith("ew", at) && (at + 2 == letters.length || letters[at + 2] !in "eiou") -> say('u').also { at++ }
            letters[at] == 'c' && spelled.first == 1 -> say(if (next != null && next in "eiy") 's' else 'k')
            letters[at] == 'g' && spelled.first == 1 -> say(if (next != null && next in "eiy") 'J' else 'g')
            else -> spelled.second.forEach(::say)
        }
        at += spelled.first
    }
    if (sound.length > 2 && sound.last() == 'e') sound.setLength(sound.length - 1)
    return sound.toString()
}

private val SPELLED = mapOf(
    "tch" to "C", "sch" to "S", "cz" to "C", "sz" to "S", "sh" to "S", "zh" to "S", "ch" to "C", "ph" to "f", "th" to "t", "dh" to "d", "kh" to "k", "gh" to "g", "ck" to "k", "qu" to "kv",
    "dj" to "J", "dge" to "J", "x" to "ks", "q" to "k", "z" to "s", "w" to "v", "j" to "J", "y" to "i",
)

/** What it costs to take one sound for another. Some consonants are easily confused, and vowels are heard and written in many ways. */
private val INSTEAD = Array(128) { FloatArray(128) { 1f } }.also { costs ->
    fun set(one: Char, other: Char, cost: Float) {
        costs[one.code][other.code] = cost
        costs[other.code][one.code] = cost
    }
    for (vowel in VOWELS) for (code in 0 until 128) set(vowel, code.toChar(), if (code.toChar() in VOWELS) 0.4f else 1.2f)
    for (pair in listOf("ei", "ou", "ae")) set(pair[0], pair[1], 0.25f)
    for (kind in KINDS) for (one in kind) for (other in kind) set(one, other, 0.4f)
    for (pair in listOf("Ck", "Jg", "Ct", "st")) set(pair[0], pair[1], 2 * LEAST_COST)
    for (code in 0 until 128) costs[code][code] = 0f
}

private fun without(sound: Char) = when (sound) {
    in VOWELS -> 0.3f
    'r', 't', 'h' -> 0.6f
    else -> 0.9f
}

/** What it takes to turn one sound into the other, or something above [most] when it is more than that. */
private fun apart(one: String, other: String, most: Float): Float {
    var before = FloatArray(other.length + 1)
    for (j in other.indices) before[j + 1] = before[j] + without(other[j])
    var now = FloatArray(other.length + 1)
    for (a in one) {
        val costs = INSTEAD[a.code]
        val gone = without(a)
        now[0] = before[0] + gone
        var least = now[0]
        for (j in other.indices) {
            now[j + 1] = minOf(before[j] + costs[other[j].code], before[j + 1] + gone, now[j] + without(other[j]))
            least = minOf(least, now[j + 1])
        }
        if (least > most) return Float.MAX_VALUE
        before = now.also { now = before }
    }
    return before[other.length]
}
