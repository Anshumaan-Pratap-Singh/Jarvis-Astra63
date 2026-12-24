package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note

/** The words of notes and memories as they are searched. Working them out takes far longer than anything done with them, so they are kept. */
internal class ReadWords {
    private class Read(val mark: Long, val parts: List<List<String>>)

    private val parts = HashMap<String, Read>()
    private val openings = HashMap<String, Read>()

    // The same few thousand words over and over, so each is held once.
    private val once = HashMap<String, String>()

    val isEmpty get() = parts.isEmpty()

    /** Of each of [partsOf]. */
    fun ofParts(note: Note): List<List<String>> = read(parts, note) { partsOf(note).map(::subjectTerms) }

    /** Of [opening], which for anything short is all of it. */
    fun ofOpening(note: Note): List<String> =
        if (note.text.length <= SHORT_NOTE) ofParts(note).first() else read(openings, note) { listOf(subjectTerms(opening(note).text)) }.first()

    private inline fun read(from: HashMap<String, Read>, note: Note, work: () -> List<List<String>>): List<List<String>> {
        val mark = mark(note)
        from[note.id]?.let { if (it.mark == mark) return it.parts }
        return work().also { from[note.id] = Read(mark, it) }
    }

    fun has(note: Note) = parts[note.id]?.mark == mark(note)

    /** Searches the parts of [notes], so that one word on page nine of a file doesn't make all of it an answer. A note can come up several times. */
    fun inParts(notes: List<Note>): Related {
        val each = ArrayList<Note>(notes.size)
        val words = ArrayList<List<String>>(notes.size)
        for (note in notes) for (part in ofParts(note)) {
            each += note
            words += part
        }
        return Related(each, words)
    }

    fun inOpenings(notes: List<Note>) = Related(notes, notes.map(::ofOpening))

    /** For storage, and [take] reads it again. */
    fun toKeep(note: Note) = ofParts(note).joinToString("\n") { it.joinToString(" ") }

    fun take(id: String, mark: Long, kept: String) {
        val read = ArrayList<List<String>>(1)
        var part = ArrayList<String>()
        var from = 0
        for (at in 0..kept.length) {
            val end = if (at == kept.length) '\n' else kept[at]
            if (end != ' ' && end != '\n') continue
            if (at > from) kept.substring(from, at).let { part += once.getOrPut(it) { it } }
            from = at + 1
            if (end == '\n') {
                read += part
                part = ArrayList()
            }
        }
        parts[id] = Read(mark, read)
    }

    fun forget(ids: Collection<String>) {
        parts.keys -= ids.toSet()
        openings.keys -= ids.toSet()
        once.clear()
    }

    fun keepOnly(ids: Set<String>) {
        parts.keys.retainAll(ids)
        openings.keys.retainAll(ids)
        once.clear()
    }

    companion object {
        /** Like [toKeep], without keeping it here. */
        fun workedOut(note: Note) = partsOf(note).joinToString("\n") { subjectTerms(it).joinToString(" ") }

        /** Raise it whenever [subjectTerms] or [partsOf] would give something else for the same note. */
        private const val VERSION = 1L

        /** Changes with the words of [note], and with how they are worked out. */
        fun mark(note: Note) = (VERSION shl 40) xor (note.text.hashCode() * 31L + note.title.hashCode())
    }
}
