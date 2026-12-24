package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.memory.lightTerms
import dev.jarvis.astra63.core.memory.terms
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

/** Compares notes by the words they share. Rare words count for more, and so do the first few, which name the subject. */
internal class Related(private val notes: List<Note>, private val terms: List<List<String>> = notes.map { subjectTerms(it.text) }) {
    /** Where each word stands: which notes have it, and whether it is among the first few there. */
    private class Found(var notes: IntArray = IntArray(2), var opens: BooleanArray = BooleanArray(2), var size: Int = 0) {
        var weight = 0.0

        fun add(note: Int, opening: Boolean) {
            if (size == notes.size) {
                notes = notes.copyOf(size * 2)
                opens = opens.copyOf(size * 2)
            }
            notes[size] = note
            opens[size++] = opening
        }

        inline fun each(work: (note: Int, opening: Boolean) -> Unit) {
            for (i in 0 until size) work(notes[i], opens[i])
        }
    }

    private val found = HashMap<String, Found>().also { found ->
        terms.forEachIndexed { note, words -> words.forEachIndexed { place, word -> found.getOrPut(word, ::Found).add(note, place < OPENING) } }
        for ((word, places) in found) places.weight = weight(word, places.size)
    }

    private fun weight(term: String, seen: Int) = (if (term in lightTerms) 0.25 else 1.0) * ln(1 + maxOf(notes.size, FEW) / (0.5 + seen))
    private fun weight(term: String) = found[term]?.weight ?: weight(term, 0)
    private val sizes by lazy { DoubleArray(notes.size) { terms[it].sumOf(::weight) } }

    // What the notes share with the one that is being compared. Kept between comparisons, because there are thousands of those.
    private val shared by lazy { DoubleArray(notes.size) }
    private val touched by lazy { IntArray(notes.size) }

    /** Notes close enough to [note] to offer a link, nearest first. */
    fun to(note: Note, limit: Int): List<Note> = nearest(subjectTerms(opening(note).text), limit, Int.MAX_VALUE) { notes[it].id != note.id }.map(notes::get)

    /** Each note with its nearest few, as ids. Words that many notes share say little, and are skipped to keep this quick. */
    fun pairs(each: Int = 2): List<Pair<String, String>> = notes.indices.flatMap { index ->
        val id = notes[index].id
        nearest(terms[index], each, COMMON) { it != index }.map { notes[it].id }.map { if (id < it) id to it else it to id }
    }.distinct()

    /** @param common Notes that share only words that more notes than this have are not looked at. */
    private inline fun nearest(own: List<String>, limit: Int, common: Int, wanted: (Int) -> Boolean): List<Int> {
        var count = 0
        val words = own.mapIndexedNotNull { place, word -> found[word]?.let { it to it.weight * if (place < OPENING) SUBJECT else 1.0 } }
        for ((places, worth) in words) if (places.size <= common) places.each { note, opening ->
            if (shared[note] == 0.0) touched[count++] = note
            shared[note] += worth * if (opening) SUBJECT else 1.0
        }
        for ((places, worth) in words) if (places.size > common) places.each { note, opening -> if (shared[note] != 0.0) shared[note] += worth * if (opening) SUBJECT else 1.0 }
        val size = own.sumOf(::weight)
        val near = ArrayList<Pair<Int, Double>>()
        for (i in 0 until count) {
            val note = touched[i]
            val close = shared[note] / sqrt(size * sizes[note])
            shared[note] = 0.0
            if (close >= CLOSE && wanted(note)) near += note to close
        }
        return near.sortedWith(compareByDescending<Pair<Int, Double>> { it.second }.thenBy { it.first }).take(limit).map { it.first }
    }

    /** Notes that a whole [request] is about, best first. Sharing only words such as "day" or "good" is not enough. */
    fun answering(request: String, limit: Int): List<Note> {
        val asked = subjectTerms(request)
        val telling = HashSet<Int>()
        for (word in asked) if (word !in lightTerms) found[word]?.each { note, _ -> telling += note }
        return if (telling.isEmpty()) emptyList() else about(asked) { it in telling }.take(limit)
    }

    /** Notes about [topic], best first. Most of what was asked for must be there. */
    fun about(topic: String, limit: Int = Int.MAX_VALUE): List<Note> {
        val asked = subjectTerms(topic).map(::meant).distinct().ifEmpty { return notes.filter { it.text.contains(topic, ignoreCase = true) }.take(limit) }
        return about(asked) { true }.take(limit)
    }

    /** The word that was probably meant, when nothing has [word] and one or two letters are wrong. */
    private fun meant(word: String): String {
        if (word in found || word.length < SHORTEST_MISTYPED || word.any(Char::isDigit)) return word
        val most = if (word.length < LONG_WORD) 1 else 2
        return found.entries.mapNotNull { (known, places) ->
            if (known.length < SHORTEST_MISTYPED || abs(known.length - word.length) > most) null else mistakes(word, known, most)?.let { Triple(known, it, places.size) }
        }.minWithOrNull(compareBy({ it.second }, { it.first[0] != word[0] }, { -it.third }, { it.first }))?.first ?: word
    }

    private fun about(asked: List<String>, wanted: (Int) -> Boolean): List<Note> {
        val whole = asked.sumOf(::weight)
        val part = HashMap<Int, Double>()
        val opens = HashMap<Int, Int>()
        for (word in asked) found[word]?.let { places ->
            places.each { note, opening ->
                part.merge(note, places.weight, Double::plus)
                if (opening) opens.merge(note, 1, Int::plus)
            }
        }
        return part.entries.filter { wanted(it.key) }.map { (note, sum) -> note to sum / whole + (opens[note] ?: 0) * 0.01 }.filter { it.second >= MOST }
            .sortedWith(compareByDescending<Pair<Int, Double>> { it.second }.thenBy { it.first }).map { notes[it.first] }
    }

    private companion object {
        /** A small collection says little about which words are rare. */
        const val FEW = 30
        const val OPENING = 4
        const val COMMON = 40
        const val SUBJECT = 1.4
        const val SHORTEST_MISTYPED = 5
        const val LONG_WORD = 8

        /** Tuned on the sample notes in the tests. */
        const val CLOSE = 0.2
        const val MOST = 0.6
    }
}

/** How many letters are wrong, missing, too many or swapped with the next one, or null for more than [most]. */
internal fun mistakes(typed: String, meant: String, most: Int): Int? {
    var before = IntArray(0)
    var last = IntArray(meant.length + 1) { it }
    for (i in 1..typed.length) {
        val now = IntArray(meant.length + 1)
        now[0] = i
        for (j in 1..meant.length) {
            now[j] = minOf(last[j] + 1, now[j - 1] + 1, last[j - 1] + if (typed[i - 1] == meant[j - 1]) 0 else 1)
            if (i > 1 && j > 1 && typed[i - 1] == meant[j - 2] && typed[i - 2] == meant[j - 1]) now[j] = minOf(now[j], before[j - 2] + 1)
        }
        if (now.min() > most) return null
        before = last
        last = now
    }
    return last[meant.length].takeIf { it <= most }
}

/** Single letters are mostly the A and B of a formula. */
internal fun subjectTerms(text: String): List<String> = terms(text).filter { it.length > 1 }.distinct()
