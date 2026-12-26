package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.NoteMap
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** A PDF or picture that a note was read from. [write] copies it out. */
class KeptFile(val ending: String, val write: (OutputStream) -> Unit)

/**
 * Every note and memory as a Markdown file of its own, in one ZIP that any computer opens. Unpacked, it is also a vault for
 * Obsidian: links lead from file to file, and the dates and tags are properties.
 *
 * @param fileOf The file of a note that has one here, or null.
 */
fun NoteMap.writeMarkdown(out: OutputStream, zone: ZoneId, fileOf: (Note) -> KeptFile? = { null }) {
    val taken = HashSet<String>()
    val places = LinkedHashMap<String, Place>()
    for (note in notes) places[note.id] = Place(note.folder(), free(fileName(linkName(note)), taken))
    val topicPlaces = topics.associate { it.id to Place("Topics", free(fileName(it.name), taken)) }
    val names = NoteNames(notes)
    val beside = HashMap<String, LinkedHashSet<String>>()
    for ((first, second) in links) {
        beside.getOrPut(first, ::LinkedHashSet) += second
        beside.getOrPut(second, ::LinkedHashSet) += first
    }
    val zip = ZipOutputStream(out.buffered())
    fun put(path: String, atMs: Long?, write: (OutputStream) -> Unit) {
        zip.putNextEntry(ZipEntry(path).also { if (atMs != null && atMs > 0) it.time = atMs })
        write(zip)
        zip.closeEntry()
    }
    for (note in notes) {
        val place = places.getValue(note.id)
        val file = if (note.file == null || pageAddress(note) != null) null else fileOf(note)
        val attached = file?.let { "Files/${place.name}.${it.ending}" }
        val text = note.markdown(zone, attached, beside[note.id].orEmpty().mapNotNull { places[it]?.name }, topics.filter { note.id in it.members }.map { topicPlaces.getValue(it.id).name }) { name ->
            names.find(name)?.let { places.getValue(it.id).name }
        }
        put("${place.folder}/${place.name}.md", note.updatedAtMs) { it.write(text.toByteArray()) }
        if (file != null && attached != null) put(attached, note.updatedAtMs, file.write)
    }
    for (topic in topics) {
        val text = buildString {
            append("# ").append(topic.name).append("\n\n")
            if (topic.summary.isNotEmpty()) append("> ").append(topic.summary).append("\n\n")
            for (id in topic.members) places[id]?.let { append("- [[").append(it.name).append("]]\n") }
        }
        put("Topics/${topicPlaces.getValue(topic.id).name}.md", null) { it.write(text.toByteArray()) }
    }
    // Whoever gave the stream closes it.
    zip.finish()
    zip.flush()
}

private class Place(val folder: String, val name: String)

private fun Note.folder() = when {
    fact -> "Memories"
    pageAddress(this) != null -> "Web pages"
    else -> "Notes"
}

private fun Note.markdown(zone: ZoneId, attached: String?, linked: List<String>, topics: List<String>, fileFor: (String) -> String?) = buildString {
    fun date(atMs: Long) = DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(Instant.ofEpochMilli(atMs).atZone(zone).toLocalDateTime().withNano(0))
    append("---\n")
    if (createdAtMs > 0) append("created: ").append(date(createdAtMs)).append('\n')
    if (updatedAtMs > 0) append("updated: ").append(date(updatedAtMs)).append('\n')
    title?.let { append("title: ").append(quoted(it)).append('\n') }
    pageAddress(this@markdown)?.let { append("source: ").append(quoted(it)).append('\n') }
    from?.let { append("added by: ").append(quoted(it)).append('\n') }
    tagsOf(this@markdown).ifEmpty { null }?.let { tags -> append("tags: [").append(tags.joinToString(", ")).append("]\n") }
    append("---\n\n")
    if (attached != null) append("![[").append(attached).append("]]\n\n")
    val words = if (pageAddress(this@markdown) != null) text.substringAfter('\n').trimStart('\n') else text
    val inText = HashSet<String>()
    // A link goes by the name of the file, which can't have every sign that a note's name has.
    append(if (file != null) words else innerLink.replace(words) { found ->
        val name = found.groupValues[1].trim()
        val target = fileFor(name) ?: return@replace found.value
        inText += target
        val heading = if ('#' in name) "#" + name.substringAfter('#') else ""
        val shown = found.groupValues[2].ifEmpty { name.takeIf { it != target }.orEmpty() }
        if (shown.isEmpty() || heading.isNotEmpty() && found.groupValues[2].isEmpty()) "[[$target$heading]]" else "[[$target$heading|$shown]]"
    })
    append('\n')
    val others = linked.filter { it !in inText }
    if (others.isNotEmpty()) others.joinTo(this, "", "\n## Linked\n\n") { "- [[$it]]\n" }
    if (topics.isNotEmpty()) topics.joinTo(this, ", ", "\nTopic: ", "\n") { "[[$it]]" }
}

private fun quoted(text: String) = "\"" + text.replace("\\", "\\\\").replace("\"", "\\\"").replace('\n', ' ') + "\""

private val notInFile = Regex("[\\\\/:*?\"<>|#^\\[\\]\\p{Cntrl}]")
private val reserved = Regex("(?i)con|prn|aux|nul|com\\d|lpt\\d")

/** A name that Windows, Android, a Mac and Obsidian all allow. */
internal fun fileName(name: String): String {
    val plain = name.replace(notInFile, " ").replace(Regex("\\s+"), " ").replace(Regex(" (?=[,;.!])"), "").trim(' ', '.')
    // Some places count bytes, and most scripts need several for one letter.
    var short = plain.take(80)
    while (short.toByteArray().size > 160) short = short.dropLast(1)
    if (short.lastOrNull()?.isHighSurrogate() == true) short = short.dropLast(1)
    return short.trim(' ', '.').ifEmpty { "Note" }.let { if (reserved.matches(it)) "$it note" else it }
}

/** The names are told apart in all folders, because a link says no folder. */
private fun free(name: String, taken: MutableSet<String>): String =
    generateSequence(1) { it + 1 }.map { if (it == 1) name else "$name $it" }.first { taken.add(it.lowercase(Locale.ROOT)) }

private val address = Regex("https?://[^\\s\"<>]+")

/** The address of the web page that [note] was made from, or null when it is anything else. */
fun pageAddress(note: Note): String? = if (note.file != NoteFile.TEXT) null else note.text.substringBefore('\n').takeIf(address::matches)
