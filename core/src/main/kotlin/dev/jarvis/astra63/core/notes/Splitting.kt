package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.memory.closing
import dev.jarvis.astra63.core.memory.opening
import dev.jarvis.astra63.core.memory.tidy

/** A part of a long note that can become a note of its own. @property lines Which lines of the note it covers. */
data class Section(val title: String, val text: String, val lines: IntRange)

private val head = Regex("^(#{1,6})\\s+(.+?)\\s*#*$")

/**
 * What [text] can be split into: its headings with what is under them, or its paragraphs when it has no headings that divide
 * it. Fewer than two are nothing to split.
 */
fun sectionsOf(text: String): List<Section> {
    val lines = text.lines()
    var fenced = false
    val heads = lines.mapIndexedNotNull { index, line ->
        if (line.trimStart().startsWith("```")) fenced = !fenced
        if (fenced) null else head.matchEntire(line)?.let { Triple(index, it.groupValues[1].length, it.groupValues[2]) }
    }
    // The first level with several headings divides the note. A single one above it is its title.
    val level = heads.map { it.second }.distinct().sorted().firstOrNull { level -> heads.count { it.second == level } >= 2 }
    if (level != null) {
        val cuts = heads.filter { it.second <= level }
        return cuts.mapIndexedNotNull { index, (at, own, name) ->
            val end = (cuts.getOrNull(index + 1)?.first ?: lines.size) - 1
            val body = lines.subList(at + 1, end + 1).joinToString("\n").trim('\n')
            if (own != level || body.isBlank()) null else Section(plainName(name), body, at..end)
        }
    }
    val parts = ArrayList<Section>()
    var from = -1
    fenced = false
    for (index in 0..lines.size) {
        val line = lines.getOrNull(index)
        if (line?.trimStart()?.startsWith("```") == true) fenced = !fenced
        if (line != null && (line.isNotBlank() || fenced)) {
            if (from < 0) from = index
        } else if (from >= 0) {
            val body = lines.subList(from, index).joinToString("\n")
            if (!head.matches(body)) parts += Section(plainName(withoutMarks(body).lineSequence().first { it.isNotBlank() }), body, from until index)
            from = -1
        }
    }
    return parts
}

/** As a name that a link can hold. */
private fun plainName(words: String): String {
    val plain = tidy(withoutLinks(withoutMarks(words)).replace(Regex("[\\[\\]|#]"), "")).trimEnd(':', '.', ',', ' ')
    if (plain.length <= NAMED) return plain.ifEmpty { "Part" }
    val sentence = plain.split(Regex("(?<=[.!?])\\s")).first().trimEnd('.', '!', '?')
    return if (sentence.length <= NAMED) sentence else sentence.take(NAMED).substringBeforeLast(' ')
}

private const val NAMED = 60

/** What is left of a note once [parts] stand on their own under [names]: a link where each one was. */
internal fun leftOf(text: String, parts: List<Section>, names: List<String>): String {
    val lines = text.lines()
    val out = ArrayList<String>()
    var at = 0
    for ((part, name) in parts.zip(names).sortedBy { it.first.lines.first }) {
        out += lines.subList(at, part.lines.first)
        out += "- [[$name]]"
        // What follows a list without a gap would belong to it.
        if (lines.getOrNull(part.lines.last)?.isBlank() == true) out += ""
        at = part.lines.last + 1
    }
    out += lines.subList(minOf(at, lines.size), lines.size)
    return out.joinToString("\n").replace(Regex("(?m)(^- \\[\\[[^\\n]*]]\\n)\\n+(?=- \\[\\[)"), "$1").trimEnd()
}

private val splitting = Regex("^(?:split|break|divide)(?: up)? (?:my |the )?(?:(?:note|notes) (?:about |on |called |titled )?(.+?)|(.+?) note)(?: up)?(?: into (?:parts|pieces|(?:smaller |separate |linked |several )*notes))?$", RegexOption.IGNORE_CASE)

/** "Split my note about the holiday". */
internal class SplitDesk(private val notes: LinkedNotes) : Desk {
    override suspend fun command(ownerText: String): Outcome? {
        val text = closing.replace(tidy(opening.replace(ownerText.trim(), "").trimEnd('.', '!', '?', ' ')), "").trim(' ', ',')
        val about = splitting.find(text)?.let { found -> found.groupValues.drop(1).first { it.isNotEmpty() } } ?: return null
        val map: NoteMap = notes.map()
        val note: Note = map.notes.filter { !it.fact && it.file == null }.let { own -> own.find { linkKey(nameOf(it)) == linkKey(about) } ?: notes.search(about).firstOrNull { !it.fact && it.file == null } }
            ?: return Outcome.Answered("I couldn’t find a note about “$about”.")
        val parts = sectionsOf(note.text)
        if (parts.size < 2) return Outcome.Answered("“${nameOf(note)}” has only one part, so there’s nothing to split.")
        return try {
            val names = notes.split(note, parts)
            Outcome.Succeeded("I split “${nameOf(note)}” into ${names.size} notes, and left a link where each one was: ${names.joinToString(", ")}.")
        } catch (failure: PartFailure) {
            Outcome.Failed(failure.message.orEmpty())
        }
    }
}
