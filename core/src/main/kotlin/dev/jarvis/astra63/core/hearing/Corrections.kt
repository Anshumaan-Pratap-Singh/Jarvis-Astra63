package dev.jarvis.astra63.core.hearing

import java.util.Locale
import kotlin.math.abs

/**
 * What the owner really said.
 *
 * @param request What Jarvis answers now, or null when there is nothing to answer yet.
 * @param said What he says first, or nothing.
 */
class Corrected(val request: String?, val said: String = "")

private const val LEAD = "^(?:(?:no|nope|sorry|wait|hey|well|actually|oh|saraswati|jarvis|iris|plato|brahma)[,.! ]+)*"
private const val WRONG = "(?:(?:you (?:heard|got|have) (?:me|it|that|this) wrong|(?:you )?misheard(?: me| it| that)?)[,.:; ]+)"
private const val SAID = "(?:i (?:just )?said|i was saying|i(?:['’]m| am) saying)"
private const val MEANT = "(?:i (?:just )?(?:meant|mean))"
private const val IT_IS = "(?:(?:it|that)(?:['’]s| is| was| should be)|(?:it )?should be)"
private const val LETTER = "(?:double )?\\p{L}"
private const val SPELLED = "($LETTER(?:[-–. ,]+$LETTER){2,})"

private fun said(text: String) = Regex("$text[.,!? ]*$", RegexOption.IGNORE_CASE)

/** "I said Euston, not Houston", "Euston, not Houston". */
private val NOT_THAT = said("$LEAD$WRONG?(?:(?:$SAID|$MEANT|$IT_IS)[,: ]+)?(\\S.{0,58}?(?<! or))(,| -| –)?(?: and)? not (\\S.{0,38}?)")

/** "I didn't say Houston, I said Euston", "not Houston, Euston". */
private val BUT_THIS = said("$LEAD$WRONG?(?:i (?:didn['’]t|did not) (?:say|mean)|i (?:don['’]t|do not) mean|(?:it['’]s |it is )?not) (\\S.{0,38}?)[,.;:]+ (?:(?:but|$SAID|$MEANT|$IT_IS)[,: ]+)*(\\S.{0,58}?)")
private val THIS = said("$LEAD(?:$WRONG?($SAID|$MEANT)|$WRONG$IT_IS?)[,: ]+(\\S.{0,200}?)")
private val BY_LETTERS = said("$LEAD(?:(?:$SAID|$MEANT|$IT_IS)[,: ]+)?(?:(\\S{2,}?)[,.: ]+)?(?:(?:(?:it|that)(?:['’]s| is) )?(?:spelled|spelt|written)[,: ]+)?$SPELLED")
private val SPELLS = Regex("spelled|spelt|written", RegexOption.IGNORE_CASE)
private val FORGET = said("$LEAD(?:please )?(?:forget (?:that i said|the word)|stop hearing) (\\S.{0,40}?)")

/** What follows "I said" when somebody tells what happened. */
private val TELLS = Regex("^(?:that|it|so|no|yes|yeah|nothing|goodbye|hello|hi|sorry|thanks?|please|to (?:him|her|them|my|the)|something)\\b", RegexOption.IGNORE_CASE)
private val NUMBER = Regex("(?<![\\p{L}\\p{N}])(?:\\d{1,2}[:.]\\d{2}(?: ?[ap]\\.?m\\b\\.?)?|\\d+(?:[.,]\\d+)*)", RegexOption.IGNORE_CASE)
private val WORDS = Regex("[\\p{L}\\p{M}\\p{N}]+(?:['’-][\\p{L}\\p{M}\\p{N}]+)*")

/** Easily misheard, but nobody always means the other one. */
private val NEVER = (
    "monday tuesday wednesday thursday friday saturday sunday january february march april may june july august september october november " +
        "december one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen " +
        "twenty thirty forty fifty sixty seventy eighty ninety hundred thousand million billion first second third fourth fifth half quarter am pm " +
        "yes no not can can't could couldn't is isn't was wasn't do don't does doesn't did didn't will won't would wouldn't he she him her his hers they them " +
        "their there here this that these those and or but for from with without the a an to too in on at by of off up down left right"
    ).split(' ').toSet()

/**
 * The words that Jarvis misheard and the owner put right, such as "No, I said Euston". He answers what was really asked, and
 * from then on writes that word when he hears the wrong one. This is the only way in which he can get to know a word that no
 * recogniser knows and that stands in none of the owner's notes.
 *
 * A word that is ordinary is only put right beside the same neighbours, because the next time the owner may really mean it.
 *
 * @param saved What an earlier Jarvis kept, and [keep] keeps it for a later one.
 */
class Corrections(saved: String = "", private val keep: (String) -> Unit = {}) {
    /** What is heard, in small letters, and what the owner means by it. Nothing when they have said both. */
    private val own = LinkedHashMap<String, String>().apply {
        for (line in saved.lines()) line.split('|').takeIf { it.size == 2 && it[0].isNotEmpty() }?.let { put(it[0], it[1]) }
    }

    private class Fix(val pattern: Regex, val meant: Map<String, String>)

    @Volatile private var fix = made()

    /** The request that was put right last, and what it became. */
    private var last: Pair<String, String>? = null

    /** A request in which a word was heard wrong twice. */
    private var open: Pair<String, IntRange>? = null

    /** [text] as the owner means it. */
    fun fix(text: String): String = fix?.let { now ->
        now.pattern.replace(text) { heard -> now.meant[heard.value.lowercase(Locale.UK)]?.let { like(heard.value, it) } ?: heard.value }
    } ?: text

    /** What the owner means when [request] puts right what they said [before], as Jarvis heard it. Null when it is about something else. */
    @Synchronized fun corrected(request: String, before: String?): Corrected? {
        val text = request.replace(Regex("[\"“”‘]"), "").trim()
        FORGET.find(text)?.let { found -> forget(found.groupValues[1])?.let { return Corrected(null, it) } }
        val waiting = open
        open = null
        val old = last?.takeIf { it.first == before }?.second ?: before ?: return null
        val answer = put(text, old, waiting) ?: return null
        last = request to (answer.request ?: old)
        return answer
    }

    private fun put(text: String, old: String, waiting: Pair<String, IntRange>?): Corrected? {
        BY_LETTERS.find(text)?.let { found ->
            val word = joined(found.groupValues[2])
            waiting?.let { (request, at) -> return replaced(request, at, word) }
            // "Plan B C D" isn't a spelled word.
            if (SPELLS.containsMatchIn(text) || THIS.containsMatchIn(text) || found.groupValues[1].equals(word, ignoreCase = true)) return nearest(old, word)?.let { replaced(old, it, word) }
        }
        for ((order, that, this_) in listOf(Triple(BUT_THIS, 1, 2), Triple(NOT_THAT, 3, 1))) {
            val found = order.find(text) ?: continue
            val (wrong, right) = found.groupValues[that] to found.groupValues[this_].trim(',', ' ')
            if (order === NOT_THAT && found.groupValues[2].isEmpty() && !alike(wrong, right)) continue
            if (WORDS.findAll(right).count() > WORDS.findAll(wrong).count() + 1) continue
            val at = whole(old, wrong) ?: nearest(old, wrong)?.takeIf { alike(wrong, right) } ?: continue
            if (wrong.equals(right, ignoreCase = true)) return again(old, at)
            // The first word of a sentence has its capital letter only from that.
            return replaced(old, at, if (text.startsWith(right) && old[at.first].isLowerCase() && !alike(wrong, right)) right.replaceFirstChar(Char::lowercase) else right)
        }
        val found = THIS.find(text) ?: return null
        val right = found.groupValues[2].trim(',', ' ')
        val certain = !Regex(MEANT, RegexOption.IGNORE_CASE).matches(found.groupValues[1])
        if (certain && plain(right) == plain(old)) return Corrected(old)
        if (TELLS.containsMatchIn(right)) return null
        val count = WORDS.findAll(right).count()
        if (NUMBER.matches(right)) return NUMBER.findAll(old).singleOrNull()?.let { replaced(old, it.range, right) }
        if (count <= SHORT) whole(old, right)?.let { return if (certain) again(old, it) else null }
        nearest(old, right)?.let { return replaced(old, it, right) }
        return if (certain && count >= SHORT) Corrected(right.replaceFirstChar(Char::uppercase) + text.takeLastWhile { it in ".!?" }) else null
    }

    private fun again(old: String, at: IntRange): Corrected {
        open = old to at
        return Corrected(null, "I hear “${old.substring(at)}” again. Spell it for me, one letter after the other, or write it.")
    }

    private fun replaced(old: String, at: IntRange, right: String): Corrected {
        val word = like(old.substring(at), right)
        val learned = differences(old, at, word).filter { (there, meant) -> learn(old, there, meant) }.map { it.second }
        return Corrected(old.replaceRange(at, word), thanks(learned))
    }

    private fun thanks(words: List<String>) = if (words.isEmpty()) "" else "Got it, ${words.joinToString(" and ")}."

    /** Whether the owner will always mean [right] when the words [at] are heard. */
    private fun learn(old: String, at: IntRange, right: String): Boolean {
        val heard = old.substring(at)
        val (from, to) = plain(heard) to plain(right)
        if (from == to || !alike(heard, right) || (WORDS.findAll(from) + WORDS.findAll(to)).any { it.value in NEVER || it.value[0].isDigit() }) return false
        if (own[from]?.isEmpty() == true) return false
        if (own[to]?.let(::plain) == from) {
            // They know both, so only what is around the word could tell which.
            own[to] = ""
            own[from] = ""
            save()
            return false
        }
        val name = heard[0].isUpperCase() && old.substring(0, at.first).trimEnd().let { it.isNotEmpty() && it.last() !in ".?!:" }
        val (key, meant) = if (name) from to right else {
            val near = neighbours(old, at) ?: return false
            plain(old.substring(near)) to old.substring(near.first, at.first) + right + old.substring(at.last + 1, near.last + 1)
        }
        own.remove(key)
        own[key] = meant
        while (own.size > MOST) own.remove(own.keys.first())
        save()
        return true
    }

    /** The words [at] together with those beside them, as far as the first one that says something. */
    private fun neighbours(old: String, at: IntRange): IntRange? {
        val words = WORDS.findAll(old).map { it.range }.toList()
        fun tells(word: IntRange) = old.substring(word).let { it.length >= TELLING && it.lowercase(Locale.UK) !in NEVER }
        words.filter { it.first > at.last }.take(NEAR).firstOrNull(::tells)?.let { return at.first..it.last }
        return words.filter { it.last < at.first }.takeLast(NEAR).lastOrNull(::tells)?.let { it.first..at.last }
    }

    private fun forget(word: String): String? {
        val gone = own.filter { (heard, meant) -> plain(word) in listOf(heard, plain(meant)) }.keys.toList()
        if (gone.isEmpty()) return null
        own.keys.removeAll(gone.toSet())
        save()
        return "I’ve forgotten that."
    }

    private fun save() {
        fix = made()
        keep(own.entries.joinToString("\n") { "${it.key}|${it.value}" })
    }

    private fun made(): Fix? {
        val meant = own.filterValues { it.isNotEmpty() }.ifEmpty { return null }
        val heard = meant.keys.sortedByDescending { it.length }.joinToString("|", transform = Regex::escape)
        return Fix(Regex("(?<![\\p{L}\\p{M}\\p{N}])(?:$heard)(?![\\p{L}\\p{M}\\p{N}])", RegexOption.IGNORE_CASE), meant)
    }

    private companion object {
        /** Up to so many words are a word that was heard wrong. More are the whole request once more. */
        const val SHORT = 3
        const val MOST = 300
        const val NEAR = 3
        const val TELLING = 5

        /** Up to this, two words sound nearly the same. 0 is the same, and 1 is nothing in common. */
        const val CLOSE = 0.4f

        /** For words so short that one letter is much of them, and for whole sentences. */
        const val CLOSER = 0.34f

        /** One word is seldom heard as two. */
        const val OTHER_COUNT = 0.1f

        fun plain(text: String) = WORDS.findAll(text.lowercase(Locale.UK).replace('’', '\'')).joinToString(" ") { it.value }

        /** [right] with the capital letter of [heard], unless it has its own. */
        fun like(heard: String, right: String) = if (heard[0].isUpperCase()) right.replaceFirstChar(Char::uppercase) else right

        fun joined(letters: String): String {
            val word = StringBuilder()
            var twice = false
            for (part in WORDS.findAll(letters.replace('-', ' ')).map { it.value }) {
                if (part.equals("double", ignoreCase = true)) twice = true else { repeat(if (twice) 2 else 1) { word.append(part.lowercase(Locale.UK)) }; twice = false }
            }
            return word.toString()
        }

        fun whole(text: String, words: String): IntRange? =
            Regex("(?<![\\p{L}\\p{M}\\p{N}])${Regex.escape(words)}(?![\\p{L}\\p{M}\\p{N}])", RegexOption.IGNORE_CASE).findAll(text).lastOrNull()?.range

        fun alike(one: String, other: String) = apart(one, other) <= CLOSE

        /** How differently the two sound, from 0 to 1. */
        fun apart(one: String, other: String): Float {
            val (a, b) = listOf(one, other).map { Sound.of(it.replace(SILENT, "")).letters }
            if (a.isEmpty() || b.isEmpty()) return 1f
            return edits(a.toList(), b.toList()) { x, y -> if (x == y) 0f else if (SIMILAR.any { x in it && y in it }) 0.5f else 1f } / maxOf(a.length, b.length)
        }

        /** As in "sale", which sounds like "sail". */
        val SILENT = Regex("(?<=[aiou]\\p{L})e\\b")
        val SIMILAR = listOf("aeiou", "mn", "sS", "td", "pb", "kg", "fv")

        fun <T> edits(a: List<T>, b: List<T>, cost: (T, T) -> Float): Float {
            var row = FloatArray(b.size + 1) { it.toFloat() }
            for (i in a.indices) {
                val next = FloatArray(b.size + 1) { i + 1f }
                for (j in b.indices) next[j + 1] = minOf(row[j] + cost(a[i], b[j]), row[j + 1] + 1, next[j] + 1)
                row = next
            }
            return row[b.size]
        }

        /** The words of [text] that sound most like [right], or null when none does. */
        fun nearest(text: String, right: String): IntRange? {
            val words = WORDS.findAll(text).map { it.range }.toList()
            val count = WORDS.findAll(right).count()
            return words.indices.flatMap { from -> (maxOf(1, count - 1)..count + 1).mapNotNull { size -> words.getOrNull(from + size - 1)?.let { to -> words[from].first..to.last to abs(size - count) } } }
                .map { (at, more) -> at to apart(text.substring(at), right) + more * OTHER_COUNT }.filter { it.second <= if (count > SHORT || right.count(Char::isLetter) < 4) CLOSER else CLOSE }.minByOrNull { it.second }?.first
        }

        /** Where [right] has other words than [old] has [at] its place. */
        fun differences(old: String, at: IntRange, right: String): List<Pair<IntRange, String>> {
            val a = WORDS.findAll(old, at.first).takeWhile { it.range.last <= at.last }.toList()
            val b = WORDS.findAll(right).toList()
            fun same(x: MatchResult, y: MatchResult) = x.value.equals(y.value, ignoreCase = true)
            // The longest row of words that both have, one after another.
            val length = Array(a.size + 1) { IntArray(b.size + 1) }
            for (i in a.indices.reversed()) for (j in b.indices.reversed()) length[i][j] = if (same(a[i], b[j])) length[i + 1][j + 1] + 1 else maxOf(length[i + 1][j], length[i][j + 1])
            val found = ArrayList<Pair<IntRange, String>>()
            var (i, j) = 0 to 0
            var (from, begin) = 0 to 0
            while (i <= a.size && j <= b.size) {
                val end = i == a.size && j == b.size
                if (end || i < a.size && j < b.size && same(a[i], b[j])) {
                    if (i > from && j > begin && i - from <= SHORT && j - begin <= SHORT) found += a[from].range.first..a[i - 1].range.last to right.substring(b[begin].range.first, b[j - 1].range.last + 1)
                    if (end) break
                    from = ++i
                    begin = ++j
                } else if (j == b.size || i < a.size && length[i + 1][j] >= length[i][j + 1]) i++ else j++
            }
            return found
        }
    }
}
