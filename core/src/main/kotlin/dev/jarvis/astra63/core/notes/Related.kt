package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.memory.lightTerms
import dev.jarvis.astra63.core.memory.terms
import kotlin.math.ln
import kotlin.math.sqrt

/** Compares notes by the words they share. Rare words count for more, and so do the first few, which name the subject. */
internal class Related(private val notes: List<Note>, private val termsOf: (String) -> List<String> = ::subjectTerms) {
    private val terms = notes.associateWith { termsOf(it.text) }
    private val seen = terms.values.flatMap { it }.groupingBy { it }.eachCount()

    private fun weight(term: String) = (if (term in lightTerms) 0.25 else 1.0) * ln(1 + maxOf(notes.size, FEW) / (0.5 + (seen[term] ?: 0)))

    /** Notes close enough to [note] to offer a link, nearest first. */
    fun to(note: Note, limit: Int): List<Note> {
        val own = termsOf(note.text)
        return nearest(own, notes.filter { it.id != note.id }, limit)
    }

    /** Each note with its nearest few, as ids. Words that many notes share say little, and are skipped to keep this quick. */
    fun pairs(each: Int = 2): List<Pair<String, String>> {
        val sharing = HashMap<String, MutableList<Note>>()
        for ((note, words) in terms) for (word in words) sharing.getOrPut(word) { mutableListOf() }.add(note)
        return notes.flatMap { note ->
            val own = terms.getValue(note)
            val others = own.mapNotNull { word -> sharing.getValue(word).takeIf { it.size <= COMMON } }.flatten().toSet() - note
            nearest(own, others, each).map { if (note.id < it.id) note.id to it.id else it.id to note.id }
        }.distinct()
    }

    private fun nearest(own: List<String>, others: Collection<Note>, limit: Int): List<Note> {
        fun size(terms: List<String>) = terms.sumOf(::weight)
        return others.map { other ->
            val theirs = terms.getValue(other)
            val shared = own.filter { it in theirs }.sumOf { term ->
                weight(term) * (if (own.indexOf(term) < OPENING) SUBJECT else 1.0) * (if (theirs.indexOf(term) < OPENING) SUBJECT else 1.0)
            }
            other to if (shared == 0.0) 0.0 else shared / sqrt(size(own) * size(theirs))
        }.filter { it.second >= CLOSE }.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    /** Notes that a whole [request] is about, best first. Sharing only words such as "day" or "good" is not enough. */
    fun answering(request: String, limit: Int): List<Note> {
        val telling = termsOf(request).filter { it !in lightTerms }
        if (telling.isEmpty()) return emptyList()
        return about(request).filter { note -> terms.getValue(note).any { it in telling } }.take(limit)
    }

    /** Notes about [topic], best first. Most of what was asked for must be there. */
    fun about(topic: String, limit: Int = Int.MAX_VALUE): List<Note> {
        val asked = termsOf(topic).ifEmpty { return notes.filter { it.text.contains(topic, ignoreCase = true) }.take(limit) }
        val whole = asked.sumOf(::weight)
        return notes.map { note ->
            val theirs = terms.getValue(note)
            val opens = asked.count { theirs.indexOf(it) in 0 until OPENING } * 0.01
            note to asked.filter { it in theirs }.sumOf(::weight) / whole + opens
        }.filter { it.second >= MOST }.sortedByDescending { it.second }.take(limit).map { it.first }
    }

    private companion object {
        /** A small collection says little about which words are rare. */
        const val FEW = 30
        const val OPENING = 4
        const val COMMON = 40
        const val SUBJECT = 1.4

        /** Tuned on the sample notes in the tests. */
        const val CLOSE = 0.2
        const val MOST = 0.6
    }
}

/** Single letters are mostly the A and B of a formula. */
internal fun subjectTerms(text: String): List<String> = terms(text).filter { it.length > 1 }.distinct()
