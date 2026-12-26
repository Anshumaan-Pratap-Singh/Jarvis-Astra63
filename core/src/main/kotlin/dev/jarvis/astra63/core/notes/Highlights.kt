package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.memory.tidy
import kotlin.math.roundToInt

/*
 * Passages that the owner marked in a PDF. Each is a note of its own: the passage as a quote, what the owner thinks of it, and
 * a link that leads back to the place, such as [[The paper#page=12&rect=100,200,820,248|Page 12]].
 */

/** A part of a page, from its top left corner. Every side is between 0 and 1. */
data class Spot(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top

    /** How much of this one lies inside of [other], from 0 to 1. */
    internal fun shareIn(other: Spot): Float {
        val across = minOf(right, other.right) - maxOf(left, other.left)
        val down = minOf(bottom, other.bottom) - maxOf(top, other.top)
        return if (across <= 0 || down <= 0 || width <= 0 || height <= 0) 0f else across * down / (width * height)
    }

    internal fun with(other: Spot) = Spot(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))

    companion object {
        /** Whatever corners the finger began and ended in. */
        fun between(x1: Float, y1: Float, x2: Float, y2: Float) = Spot(minOf(x1, x2).coerceIn(0f, 1f), minOf(y1, y2).coerceIn(0f, 1f), maxOf(x1, x2).coerceIn(0f, 1f), maxOf(y1, y2).coerceIn(0f, 1f))
    }
}

/** A word on a page and where it stands. A page has them in the order that they are read. */
data class PageWord(val text: String, val spot: Spot)

/** The words from where the finger began to where it is, as a text is marked everywhere. Empty when it began far from any. */
fun marked(words: List<PageWord>, x1: Float, y1: Float, x2: Float, y2: Float): List<PageWord> {
    fun nearest(x: Float, y: Float): Int? {
        val best = words.indices.minByOrNull { index ->
            val spot = words[index].spot
            // The line counts more than the place in it.
            maxOf(spot.left - x, x - spot.right, 0f) + 20 * maxOf(spot.top - y, y - spot.bottom, 0f)
        } ?: return null
        return best.takeIf { words[it].spot.let { spot -> maxOf(spot.top - y, y - spot.bottom) < 0.05f } }
    }
    val from = nearest(x1, y1) ?: return emptyList()
    val to = nearest(x2, y2) ?: return listOf(words[from])
    return words.subList(minOf(from, to), maxOf(from, to) + 1)
}

/** What stands in a box that the owner drew. */
fun within(words: List<PageWord>, box: Spot): List<PageWord> = words.filter { it.spot.shareIn(box) > 0.5f }

/** One spot for each line of [words], so that a mark has no gaps between them. */
fun linesOf(words: List<PageWord>): List<Spot> {
    val lines = ArrayList<Spot>()
    for (word in words) {
        val last = lines.lastOrNull()
        val same = last != null && word.spot.left >= last.left - 0.01f && minOf(word.spot.bottom, last.bottom) - maxOf(word.spot.top, last.top) > minOf(word.spot.height, last.height) / 2
        if (same) lines[lines.lastIndex] = last!!.with(word.spot) else lines += word.spot
    }
    return lines
}

/** [words] as one passage. A word that was divided at the end of a line is whole again. */
fun passageOf(words: List<PageWord>): String = words.foldIndexed(StringBuilder()) { index, text, word ->
    val before = words.getOrNull(index - 1)
    if (before != null && before.text.length > 1 && before.text.endsWith('-') && word.spot.top > before.spot.bottom - before.spot.height / 2 && word.text.first().isLowerCase()) text.setLength(text.length - 1)
    else if (text.isNotEmpty()) text.append(' ')
    text.append(word.text)
}.toString()

/** A place in a PDF, as a link writes it after the name. @property page Counted from 1. */
data class PdfPlace(val page: Int, val spots: List<Spot> = emptyList()) {
    override fun toString() = "page=$page" + if (spots.isEmpty()) "" else "&rect=" + spots.joinToString(";") { spot -> listOf(spot.left, spot.top, spot.right, spot.bottom).joinToString(",") { (it * 1000).roundToInt().toString() } }

    companion object {
        private val shape = Regex("#page=(\\d{1,5})(?:&rect=([\\d,;]+))?")

        /** The place in the name of a link, or null when it leads to a whole note. */
        fun of(link: String): PdfPlace? = shape.find(link)?.let { found ->
            PdfPlace(found.groupValues[1].toInt(), found.groupValues[2].split(';').mapNotNull { spot ->
                spot.split(',').mapNotNull { it.toIntOrNull()?.div(1000f) }.takeIf { it.size == 4 }?.let { (left, top, right, bottom) -> Spot(left, top, right, bottom) }
            })
        }
    }
}

/** The note for a passage of [pdf]. @param thought What the owner says about it. */
fun highlight(pdf: Note, place: PdfPlace, passage: String, thought: String = ""): String = buildString {
    // One line, because a quote ends with its line.
    val words = tidy(passage).take(MOST_QUOTED)
    if (words.isNotEmpty()) append("> ").append(words).append("\n\n")
    if (thought.isNotBlank()) append(thought.trim()).append("\n\n")
    append("[[").append(linkName(pdf)).append('#').append(place).append("|Page ").append(place.page).append("]] of [[").append(linkName(pdf)).append("]]")
}

private const val MOST_QUOTED = 4_000

/** A passage that is marked in a PDF, and the note that it is in. */
data class Highlight(val note: Note, val place: PdfPlace)

/** Everything that is marked in [pdf], in the order of its pages. */
fun NoteMap.highlights(pdf: Note): List<Highlight> {
    val key = linkKey(linkName(pdf))
    return notes.filter { it.file == null && "#page=" in it.text }.flatMap { note ->
        innerLink.findAll(note.text).map { it.groupValues[1] }.filter { linkKey(it) == key }.mapNotNull { PdfPlace.of(it) }.map { Highlight(note, it) }.toList()
    }.sortedWith(compareBy({ it.place.page }, { it.place.spots.firstOrNull()?.top ?: 0f }))
}

/** Whether [note] is a PDF whose pages can be looked at. */
val Note.isPdf get() = file == NoteFile.PDF
