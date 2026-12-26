package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.chat.Attached
import dev.jarvis.astra63.core.chat.pieces
import dev.jarvis.astra63.core.memory.terms

/** About as much as the meaning model reads at once. */
private const val PART = 450
private const val MOST_PARTS = 400

/** Longer than this and only the part that a request is about is read. */
internal const val SHORT_NOTE = 450

/** A long note in the parts that are searched by themselves, because one place can't stand for twenty pages. */
internal fun partsOf(note: Note): List<String> {
    if (note.text.length <= SHORT_NOTE) return listOf(titled(note, note.text))
    return Attached.Paper(note.title.orEmpty(), note.text).pieces(PART).take(MOST_PARTS).map { titled(note, it.text) }
}

/** What a long note is about is mostly said at its beginning. */
internal fun opening(note: Note) = if (note.title == null && note.text.length <= OPENING) note else note.copy(text = titled(note, note.text.take(OPENING)))

private const val OPENING = 2_000

private fun titled(note: Note, text: String) = if (note.title == null) text else "${note.title}: $text"

/** Up to [letters] of a long [note]: the parts that [score] best, in their own order. */
internal fun excerpt(note: Note, letters: Int, score: (Int) -> Double): Note {
    if (note.text.length <= letters) return note
    val parts = Attached.Paper("", note.text).pieces(PART).take(MOST_PARTS)
    var left = letters
    val kept = parts.indices.sortedByDescending(score).takeWhile { index ->
        left -= parts[index].text.length
        left >= 0
    }.ifEmpty { listOf(0) }.sorted()
    return note.copy(text = kept.joinToString(" … ") { parts[it].text })
}

/** How many of the words asked for are in a part, for when there is no place to compare. */
internal fun sharedWords(asked: Set<String>, part: String): Double = terms(part).toSet().count { it in asked }.toDouble()

private val tag = Regex("(?<![\\p{L}\\p{N}&/#])#(\\p{L}[\\p{L}\\p{N}_-]{0,30})")

/** The "#revision" tags that the owner typed. Code and web pages are full of other uses, so files have none. */
fun tagsOf(note: Note): List<String> = if (note.file != null) emptyList() else tag.findAll(note.text).map { it.groupValues[1].lowercase() }.distinct().toList()
