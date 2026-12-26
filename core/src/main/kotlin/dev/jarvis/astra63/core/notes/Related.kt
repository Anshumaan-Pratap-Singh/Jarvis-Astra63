package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.memory.lightTerms
import dev.jarvis.astra63.core.memory.terms
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.sqrt

/** Compares notes by the words they share. Rare words count for more, and so do the first few, which name the subject. */
internal class Related private constructor(private val notes: List<Note>, private val terms: List<List<String>>, private val found: Map<String, Found>) {
    constructor(notes: List<Note>, terms: List<List<String>> = notes.map { subjectTerms(it.text) }) : this(notes, terms, foundIn(terms))

    init {
        for ((word, places) in found) places.weight = weight(word, places.size)
    }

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

    private fun weight(term: String, seen: Int) = (if (term in lightTerms) 0.25 else 1.0) * ln(1 + maxOf(notes.size, FEW) / (0.5 + seen))
    private fun weight(term: String) = found[term]?.weight ?: weight(term, 0)
    private val sizes by lazy { DoubleArray(notes.size) { terms[it].sumOf(::weight) } }

    /** What the notes share with the one that is being compared. Used again for the next, because there are thousands of those. */
    private class Desk(size: Int) {
        val shared = DoubleArray(size)
        val touched = IntArray(size)
    }

    /** Notes close enough to [note] to offer a link, nearest first. */
    fun to(note: Note, limit: Int, least: Double = CLOSE): List<Note> = Desk(notes.size).nearest(subjectTerms(opening(note).text), limit, Int.MAX_VALUE, least) { notes[it].id != note.id }.map(notes::get)

    /** Each note with its nearest few, as ids. Words that many notes share say little, and are skipped to keep this quick. */
    fun pairs(each: Int = 2): List<Pair<String, String>> {
        val stretches = notes.indices.chunked(STRETCH)
        sizes
        return stretches.together(2) { stretch ->
            val desk = Desk(notes.size)
            stretch.flatMap { index ->
                val id = notes[index].id
                desk.nearest(terms[index], each, COMMON) { it != index }.map { notes[it].id }.map { if (id < it) id to it else it to id }
            }
        }.flatten().distinct()
    }

    /** @param common Notes that share only words that more notes than this have are not looked at. */
    private inline fun Desk.nearest(own: List<String>, limit: Int, common: Int, least: Double = CLOSE, wanted: (Int) -> Boolean): List<Int> {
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
            if (close >= least && wanted(note)) near += note to close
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

    /** Whether [about] has nothing to correct in [topic]. */
    fun knows(topic: String) = subjectTerms(topic).let { asked -> asked.isNotEmpty() && asked.all { it in found } }

    companion object {
        private fun foundIn(terms: List<List<String>>) = HashMap<String, Found>().also { found ->
            terms.forEachIndexed { note, words -> words.forEachIndexed { place, word -> found.getOrPut(word, ::Found).add(note, place < OPENING) } }
        }

        /**
         * Looks only for the words of one [request], which is many times quicker than reading all words when there is just one
         * question. It is good for [answering] that request, and for [about] when it [knows] every word.
         *
         * @param kept The words of each of [all] as [ReadWords.toKeep] gives them.
         */
        fun onlyFor(request: String, all: List<Note>, kept: List<String>): Related {
            val asked = subjectTerms(request)
            val found = HashMap<String, Found>()
            val parts = ArrayList<Note>(all.size)
            all.forEachIndexed { index, note ->
                val words = kept[index]
                for (word in asked) {
                    var part = parts.size
                    var line = 0
                    var at = words.indexOf(word)
                    while (at >= 0) {
                        val end = at + word.length
                        if ((at > 0 && words[at - 1] > ' ') || (end < words.length && words[end] > ' ')) {
                            at = words.indexOf(word, at + 1)
                            continue
                        }
                        while (true) {
                            val next = words.indexOf('\n', line)
                            if (next < 0 || next > at) break
                            part++
                            line = next + 1
                        }
                        var before = 0
                        for (i in line until at) if (words[i] == ' ') before++
                        found.getOrPut(word, ::Found).add(part, before < OPENING)
                        // Each word is there once in a part.
                        val next = words.indexOf('\n', end)
                        at = if (next < 0) -1 else words.indexOf(word, next)
                    }
                }
                parts += note
                var next = words.indexOf('\n')
                while (next >= 0) {
                    parts += note
                    next = words.indexOf('\n', next + 1)
                }
            }
            return Related(parts, emptyList(), found)
        }

        /** A small collection says little about which words are rare. */
        private const val FEW = 30
        private const val OPENING = 4
        private const val COMMON = 40

        /** So many notes are compared by one thread at a time. */
        private const val STRETCH = 300
        private const val SUBJECT = 1.4
        private const val SHORTEST_MISTYPED = 5
        private const val LONG_WORD = 8

        /** Tuned on the sample notes in the tests. */
        private const val CLOSE = 0.2
        private const val MOST = 0.6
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
