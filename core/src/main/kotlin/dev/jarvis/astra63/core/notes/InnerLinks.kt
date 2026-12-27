package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap

/*
 * Links that stand inside a note, written as in Obsidian: [[Name of a note]], or [[Name of a note|other words]]. A note goes
 * by its title, its heading or its first line. LinkedNotes also keeps each as an ordinary link, so that the picture, the
 * topics and other AIs follow it too, and writes a new name into the links when a note is renamed.
 */

internal val innerLink = Regex("\\[\\[([^\\[\\]\\n|]+)(?:\\|([^\\[\\]\\n]+))?]]")

private const val LONGEST_NAME = 80
private const val SHORTEST_MENTIONED = 3
private const val LONGEST_MENTIONED = 50
private val space = Regex("\\s+")
private val notInName = Regex("[\\[\\]|#]")

/** How [note] is written in a link. Empty when it has no words to go by. */
fun linkName(note: Note): String {
    val first = nameOf(note).lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    val plain = first.replace(notInName, " ").replace(space, " ").trim()
    if (plain.length <= LONGEST_NAME) return plain
    return plain.take(LONGEST_NAME).substringBeforeLast(' ').trimEnd(',', ';', ':', '.', ' ')
}

/** Names are the same whatever their capitals. A part after "#" is a heading in that note, as in Obsidian. */
internal fun linkKey(name: String): String = name.substringBefore('#').replace(space, " ").trim().trimEnd('.').lowercase()

/** The names that [text] links to, as [linkKey] gives them. */
internal fun linkedIn(text: String): Set<String> =
    if ("[[" !in text) emptySet() else innerLink.findAll(text).map { linkKey(it.groupValues[1]) }.filterTo(LinkedHashSet()) { it.isNotEmpty() }

/** [text] with its links as plain words. */
internal fun withoutLinks(text: String): String = if ("[[" !in text) text else innerLink.replace(text) { it.groupValues[2].ifEmpty { it.groupValues[1] } }

/** [text] with every link to [old] leading to [new] instead. Words that were chosen for a link stay. */
internal fun renamed(text: String, old: String, new: String): String = innerLink.replace(text) { found ->
    if (linkKey(found.groupValues[1]) != old) found.value
    else "[[$new" + (if ('#' in found.groupValues[1]) "#" + found.groupValues[1].substringAfter('#') else "") + (if (found.groupValues[2].isEmpty()) "]]" else "|${found.groupValues[2]}]]")
}

/** What each note is called in a link. When several share a name, a note comes before a memory, and then the oldest. */
class NoteNames(notes: List<Note>) {
    private val named by lazy { notes.map { it to linkName(it) }.filter { it.second.isNotEmpty() } }
    private val byKey by lazy {
        HashMap<String, Note>().also { all -> for ((note, name) in named.sortedWith(compareBy({ it.first.fact }, { it.first.createdAtMs }))) all.putIfAbsent(linkKey(name), note) }
    }

    /** The note that [[[name]]] leads to, or null when there is none yet. */
    fun find(name: String): Note? = byKey[linkKey(name)]

    /** Names to choose from after "[[" and [typed]: those that begin with it, then those with a word that does, then the rest. */
    fun like(typed: String, limit: Int = 8, except: String? = null): List<String> {
        val wanted = linkKey(typed)
        val rank = { name: String -> name.lowercase().let { if (it.startsWith(wanted)) 0 else if (" $wanted" in it) 1 else if (wanted in it) 2 else 3 } }
        // The newest first within each, because that is mostly what the owner is writing about.
        return named.asReversed().filter { it.first.id != except && byKey[linkKey(it.second)]?.id == it.first.id }.map { it.second to rank(it.second) }
            .filter { it.second < 3 }.sortedBy { it.second }.take(limit).map { it.first }
    }
}

/** Where a name stands as a word of its own. */
private fun wordsOf(name: String) = Regex("(?<![\\p{L}\\p{N}])${Regex.escape(name)}(?![\\p{L}\\p{N}])", RegexOption.IGNORE_CASE)

/** Where [text] has the name that [words] looks for, outside of links and code. */
private fun mention(text: String, words: Regex): IntRange? {
    val taken = (innerLink.findAll(text) + code.findAll(text)).map { it.range }.toList()
    return words.findAll(text).map { it.range }.firstOrNull { found -> taken.none { found.first <= it.last && it.first <= found.last } }
}

private val code = Regex("```[\\s\\S]*?```|`[^`\\n]+`")

/** Another note that names a note without a link to it. [words] are what stands around the name. */
data class Mention(val note: Note, val words: String)

/** What names [note] and isn't linked to it, newest first. A whole sentence is no name that anybody would repeat. */
fun NoteMap.mentionsOf(note: Note, limit: Int = 20): List<Mention> {
    val name = linkName(note)
    if (name.count(Char::isLetter) < SHORTEST_MENTIONED || name.length > LONGEST_MENTIONED) return emptyList()
    val words = wordsOf(name)
    val linked = links.mapNotNullTo(HashSet()) { (first, second) -> if (first == note.id) second else first.takeIf { second == note.id } }
    return notes.asReversed().asSequence().filter { it.id != note.id && it.id !in linked && it.text.contains(name, ignoreCase = true) }
        .mapNotNull { other -> mention(other.text, words)?.let { Mention(other, around(other.text, it)) } }.take(limit).toList()
}

private const val AROUND = 50

private fun around(text: String, at: IntRange): String {
    val from = maxOf(text.lastIndexOf('\n', at.first) + 1, at.first - AROUND)
    val to = minOf(text.indexOf('\n', at.last).let { if (it < 0) text.length else it }, at.last + 1 + AROUND)
    val start = if (from == 0 || text[from - 1] == '\n') from else text.indexOf(' ', from).let { if (it in from..at.first) it + 1 else from }
    val end = if (to == text.length || text[to] == '\n') to else text.lastIndexOf(' ', to).let { if (it > at.last) it else to }
    return (if (start > from || from > 0 && text[from - 1] != '\n') "…" else "") + withoutLinks(text.substring(start, end)).trim() + if (end < text.length && text[end] != '\n') "…" else ""
}

/** [text] with the first mention of [name] made into a link, or [text] itself when there is none. */
fun linkedMention(text: String, name: String): String {
    val at = mention(text, wordsOf(name)) ?: return text
    val words = text.substring(at)
    return text.replaceRange(at, if (words == name) "[[$name]]" else "[[$name|$words]]")
}

/** What is typed after an open "[[" just before the cursor, or null when no link is being written. */
fun Draft.linking(): String? {
    if (start != end) return null
    val from = text.lastIndexOf("[[", start - 1).takeIf { it >= 0 && it + 2 <= start } ?: return null
    return text.substring(from + 2, start).takeIf { typed -> typed.length <= LONGEST_NAME && typed.none { it in "[]|\n" } }
}

/** The link that is being written, finished with [name]. */
fun Draft.linkedTo(name: String): Draft {
    val typed = linking() ?: return this
    val from = start - typed.length
    val to = if (text.startsWith("]]", start)) start + 2 else start
    return Draft(text.replaceRange(from, to, "$name]]"), from + name.length + 2)
}
