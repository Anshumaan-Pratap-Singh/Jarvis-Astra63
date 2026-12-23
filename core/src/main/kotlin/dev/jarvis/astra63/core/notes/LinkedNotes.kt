package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Notes
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.memory.Choice
import dev.jarvis.astra63.core.memory.Sql
import dev.jarvis.astra63.core.memory.choiceFrom
import dev.jarvis.astra63.core.memory.json
import dev.jarvis.astra63.core.memory.noteHoldsSecret
import dev.jarvis.astra63.core.memory.spokenBack
import dev.jarvis.astra63.core.memory.tidy
import dev.jarvis.astra63.core.memory.transaction
import dev.jarvis.astra63.core.memory.withoutDontSave
import java.time.Clock
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Bump with a migration in [LinkedNotes.connect]. Exports carry it too. */
const val NOTES_SCHEMA = 2

/**
 * The owner's notes and the links between them, in one SQLite file of their own.
 *
 * Safe to call from any thread. Opens the database on first use.
 *
 * @param open Opens the database. Called at most once unless it fails or [close] is called.
 * @param facts What Jarvis remembers. Notes can be linked to it, and nothing here changes it.
 */
class LinkedNotes(
    private val open: () -> Sql,
    private val facts: suspend () -> List<Memory> = { emptyList() },
    private val clock: Clock = Clock.systemDefaultZone(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : Notes {
    private val lock = Mutex()
    private var database: Sql? = null

    // What the last turn was about. Never written to storage.
    private var question: Question? = null
    private var lastSaid: String? = null
    private var lastSaved: String? = null

    // Working out the terms of every note again for each request would be slow on a phone.
    private val termsRead = HashMap<String, List<String>>()

    private sealed class Question(val askedAt: Long) {
        class Words(askedAt: Long) : Question(askedAt)
        class Links(val note: String, val others: List<String>, askedAt: Long) : Question(askedAt)

        /** @property notes Empty means every note. */
        class Deleting(val notes: List<String>, askedAt: Long) : Question(askedAt)
    }

    override suspend fun command(ownerText: String, lastRequest: String?, lastReply: String?): Outcome? = use { sql ->
        val said = lastSaid
        lastSaid = null
        question?.let { asked ->
            question = null
            if (clock.millis() - asked.askedAt <= QUESTION_LASTS_MS) answer(sql, asked, ownerText)?.let { return@use it }
        }
        when (val command = noteCommand(ownerText, loose = true)) {
            null -> {
                lastSaid = ownerText
                null
            }
            is NoteCommand.Save -> save(sql, command.text)
            NoteCommand.SaveLast -> if (said != null && withoutDontSave(said) == null && !turnsElsewhere(said)) save(sql, written(said)) else askForWords()
            // A reply that failed is not in the chat's history, so the newest one there may answer something older.
            NoteCommand.SaveReply -> if (lastReply != null && (said == null || said == lastRequest)) save(sql, lastReply, byJarvis = true) else askForWords()
            NoteCommand.SaveNext -> askForWords()
            is NoteCommand.Find -> find(sql, command)
            NoteCommand.Latest -> latest(sql)
            is NoteCommand.LinksOf -> linksOf(sql, command.topic)
            is NoteCommand.Link -> link(sql, command)
            is NoteCommand.Unlink -> unlink(sql, command)
            is NoteCommand.Delete -> askToDelete(sql, command.topic)
            NoteCommand.DeleteAll -> askToDeleteAll(sql)
        }
    }

    override suspend fun movedOn() = lock.withLock {
        question = null
        lastSaid = null
    }

    override suspend fun recall(request: String, memories: List<Memory>): List<Note> = use { sql ->
        val notes = notes(sql)
        if (notes.isEmpty()) return@use emptyList()
        val about = Related(notes) { termsRead.getOrPut(it) { subjectTerms(it) } }.answering(request, RECALLED)
        val found = memories.map { it.id } + about.map { it.id }
        val near = LinkedHashSet<String>()
        val links = links(sql)
        for (id in found) for ((first, second) in links) {
            if (first == id) near += second else if (second == id) near += first
        }
        near -= found.toSet()
        // Reading every fact is only worth it when a link leads to one.
        val byId = notes.associateBy { it.id }
        val all = if (near.all { it in byId }) byId else everything(sql).associateBy { it.id }
        (about + near.mapNotNull(all::get)).take(RECALLED)
    }

    override suspend fun map(): NoteMap = use { sql -> linked(sql).let { it.copy(related = Related(it.notes).pairs()) } }

    /** Like [map], without comparing the notes, which takes longest. */
    internal suspend fun linked(): NoteMap = use(::linked)

    private suspend fun linked(sql: Sql): NoteMap {
        val everything = everything(sql)
        val ids = everything.mapTo(HashSet()) { it.id }
        // A fact may have been forgotten since it was linked.
        return NoteMap(everything, links(sql).filter { (first, second) -> first in ids && second in ids })
    }

    override suspend fun add(text: String) = use { sql -> insert(sql, checked(text), false); Unit }

    override suspend fun edit(id: String, text: String) = use { sql ->
        val words = checked(text)
        if (note(sql, id) == null) throw PartFailure("That note no longer exists.")
        sql.run("UPDATE notes SET text = ?, updated = ? WHERE id = ?", words, clock.millis(), id)
        termsRead.clear()
        sql.run("VACUUM")
    }

    override suspend fun delete(id: String) = use { sql -> erase(sql, listOf(id)) }
    override suspend fun deleteAll() = use(::eraseAll)

    override suspend fun link(first: String, second: String) = use { sql ->
        val ids = everything(sql).map { it.id }
        if (first !in ids || second !in ids) throw PartFailure("One of those no longer exists.")
        join(sql, first, second)
    }

    override suspend fun unlink(first: String, second: String) = use { sql -> part(sql, first, second) }

    override suspend fun exportJson(): String = use { sql ->
        val notes = notes(sql).joinToString(",\n") {
            "{\"id\":${json(it.id)},\"text\":${json(it.text)},\"byJarvis\":${it.byJarvis},\"from\":${it.from?.let(::json)},\"createdAtMs\":${it.createdAtMs},\"updatedAtMs\":${it.updatedAtMs}}"
        }
        val links = links(sql).joinToString(",") { (first, second) -> "[${json(first)},${json(second)}]" }
        "{\"schema\":$NOTES_SCHEMA,\"exportedAtMs\":${clock.millis()},\"notes\":[\n$notes\n],\"links\":[$links]}\n"
    }

    /** Adds notes and links from a backup, with their own dates, and returns how many notes were new. What is here now stays. */
    suspend fun restore(notes: List<Note>, links: List<Pair<String, String>>): Int = use { sql ->
        val facts = everything(sql).filter { it.fact }.map { it.id }
        var added = 0
        sql.transaction {
            // A note that was also written here keeps the id that it has here, and the backup's links go to that one.
            val here = HashMap<String, String>()
            val byText = notes(sql).associateTo(HashMap()) { it.text to it.id }
            for (old in notes.filterNot { it.fact }.sortedBy { it.createdAtMs }) {
                val words = old.text.trim()
                if (words.isEmpty() || problem(words) != null) continue
                val same = note(sql, old.id)?.id ?: byText[words]
                if (same == null) {
                    sql.run("INSERT INTO notes(id, text, by_jarvis, source, created, updated) VALUES(?, ?, ?, ?, ?, ?)", old.id, words, if (old.byJarvis) 1 else 0, old.from, old.createdAtMs, old.updatedAtMs)
                    byText[words] = old.id
                    added++
                }
                here[old.id] = same ?: old.id
            }
            val ids = notes(sql).mapTo(HashSet(facts)) { it.id }
            for ((first, second) in links) {
                val (one, other) = (here[first] ?: first) to (here[second] ?: second)
                if (one in ids && other in ids) join(sql, one, other)
            }
        }
        added
    }

    /** Lets go of the database. The next call opens it again. */
    suspend fun close() = withContext(io) {
        lock.withLock {
            database?.close()
            database = null
            termsRead.clear()
        }
    }

    // ---- Storage ----

    private suspend fun <T> use(work: suspend (Sql) -> T): T = withContext(io) {
        lock.withLock {
            try {
                work(database ?: connect())
            } catch (error: CancellationException) {
                throw error
            } catch (error: PartFailure) {
                throw error
            } catch (_: Exception) {
                // SQLite's own message could quote a note.
                throw PartFailure("I couldn’t open your notes just now.")
            }
        }
    }

    private fun connect(): Sql {
        val sql = open()
        var ready = false
        try {
            // Deleted text is overwritten, and never copied to temporary files on disk.
            sql.run("PRAGMA secure_delete=ON")
            sql.run("PRAGMA temp_store=MEMORY")
            val version = sql.read("PRAGMA user_version") { it.long(0) }.single()
            if (version > NOTES_SCHEMA) throw PartFailure("These notes were saved by a newer version of Jarvis. Update the app to use them.")
            if (version == 0L) sql.transaction {
                sql.run(
                    "CREATE TABLE notes(row INTEGER PRIMARY KEY, id TEXT NOT NULL UNIQUE, text TEXT NOT NULL, " +
                        "by_jarvis INTEGER NOT NULL, created INTEGER NOT NULL, updated INTEGER NOT NULL)",
                )
                // Either end may be a fact, which lives in another file. The lower id comes first, so no pair is there twice.
                sql.run("CREATE TABLE links(first TEXT NOT NULL, second TEXT NOT NULL, created INTEGER NOT NULL, PRIMARY KEY(first, second), CHECK(first < second)) WITHOUT ROWID")
                sql.run("CREATE INDEX links_second ON links(second)")
            }
            // Which other AI added a note, since 0.4.6.
            if (version < 2L) sql.transaction {
                sql.run("ALTER TABLE notes ADD COLUMN source TEXT")
                sql.run("PRAGMA user_version=$NOTES_SCHEMA")
            }
            ready = true
            return sql.also { database = it }
        } finally {
            if (!ready) sql.close()
        }
    }

    private fun notes(sql: Sql, where: String = "", vararg arguments: Any?) =
        sql.read("SELECT id, text, by_jarvis, created, updated, coalesce(source, '') FROM notes $where ORDER BY row", *arguments) {
            Note(it.text(0), it.text(1), it.long(3), it.long(4), byJarvis = it.long(2) != 0L, from = it.text(5).ifEmpty { null })
        }

    private fun note(sql: Sql, id: String) = notes(sql, "WHERE id = ?", id).singleOrNull()

    private fun links(sql: Sql) = sql.read("SELECT first, second FROM links ORDER BY created, first, second") { it.text(0) to it.text(1) }

    private suspend fun everything(sql: Sql): List<Note> {
        val remembered = try {
            facts()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // Notes still work while memory doesn't.
            emptyList()
        }
        return (notes(sql) + remembered.map { Note(it.id, it.text, it.createdAtMs, it.updatedAtMs, fact = true) }).sortedBy { it.createdAtMs }
    }

    private fun insert(sql: Sql, text: String, byJarvis: Boolean): Note {
        val now = clock.millis()
        val note = Note(UUID.randomUUID().toString(), text, now, now, byJarvis = byJarvis)
        sql.run("INSERT INTO notes(id, text, by_jarvis, created, updated) VALUES(?, ?, ?, ?, ?)", note.id, text, if (byJarvis) 1 else 0, now, now)
        lastSaved = note.id
        return note
    }

    private fun join(sql: Sql, one: String, other: String) {
        if (one != other) sql.run("INSERT OR IGNORE INTO links VALUES(?, ?, ?)", minOf(one, other), maxOf(one, other), clock.millis())
    }

    private fun part(sql: Sql, one: String, other: String) = sql.run("DELETE FROM links WHERE first = ? AND second = ?", minOf(one, other), maxOf(one, other))

    private fun erase(sql: Sql, ids: List<String>) {
        sql.transaction {
            for (id in ids) {
                sql.run("DELETE FROM links WHERE first = ? OR second = ?", id, id)
                sql.run("DELETE FROM notes WHERE id = ?", id)
            }
        }
        if (lastSaved in ids) lastSaved = null
        termsRead.clear()
        sql.run("VACUUM")
    }

    private fun eraseAll(sql: Sql) {
        sql.transaction {
            sql.run("DELETE FROM links")
            sql.run("DELETE FROM notes")
        }
        lastSaved = null
        termsRead.clear()
        sql.run("VACUUM")
    }

    // ---- What Jarvis says ----

    private fun problem(text: String) = when {
        noteHoldsSecret(text) -> "I never keep passwords, PINs or card numbers, so I haven’t noted that."
        text.length > MAX_LENGTH -> "That’s too long for one note. Try one idea to a note, in $MAX_LENGTH characters or fewer."
        else -> null
    }

    private fun checked(text: String): String {
        val words = text.trim()
        if (words.isEmpty()) throw PartFailure("Write something in the note first.")
        problem(words)?.let { throw PartFailure(it) }
        return words
    }

    private suspend fun save(sql: Sql, text: String, byJarvis: Boolean = false): Outcome {
        val words = text.trim()
        problem(words)?.let { return Outcome.Failed(it) }
        notes(sql, "WHERE text = ? COLLATE NOCASE", words).firstOrNull()?.let {
            lastSaved = it.id
            return Outcome.Succeeded("You already have that note.")
        }
        val before = everything(sql)
        val note = insert(sql, words, byJarvis)
        val near = Related(before).to(note, OFFERED)
        val saved = "Noted: ${note.quoted(LONG)}."
        if (near.isEmpty()) return Outcome.Succeeded(saved)
        question = Question.Links(note.id, near.map { it.id }, clock.millis())
        return Outcome.Succeeded(
            if (near.size == 1) "$saved It looks related to ${near[0].quoted()}. Shall I link them?"
            else "$saved It looks related to ${numbered(near)}. Shall I link them all, or just one?",
        )
    }

    private fun askForWords(): Outcome {
        question = Question.Words(clock.millis())
        return Outcome.NeedsClarification("What should I note?")
    }

    private suspend fun answer(sql: Sql, asked: Question, reply: String): Outcome? = when (asked) {
        is Question.Words -> when {
            choiceFrom(reply, emptyList()) == Choice.None -> Outcome.Cancelled("OK, I haven’t noted anything.")
            noteCommand(reply, loose = true) != null || turnsElsewhere(reply) || withoutDontSave(reply) != null -> null
            else -> save(sql, written(reply))
        }
        is Question.Links -> {
            val options = everything(sql).filter { it.id in asked.others }.sortedBy { asked.others.indexOf(it.id) }
            val note = note(sql, asked.note)
            if (note == null || options.isEmpty() || noteCommand(reply) != null) null else when (val choice = chosen(reply, options)) {
                null -> null
                Choice.None -> Outcome.Cancelled("OK, no links.")
                else -> {
                    val picked = if (choice is Choice.At) listOf(options[choice.index]) else options
                    picked.forEach { join(sql, note.id, it.id) }
                    Outcome.Succeeded("Linked to ${listed(picked)}.")
                }
            }
        }
        is Question.Deleting -> if (asked.notes.isEmpty()) when (choiceFrom(reply, listOf(""))) {
            Choice.None -> Outcome.Cancelled("OK, I’ve kept your notes.")
            null -> null
            else -> {
                eraseAll(sql)
                Outcome.Succeeded("All your notes are deleted.")
            }
        } else {
            val options = asked.notes.mapNotNull { note(sql, it) }
            when (val choice = if (options.isEmpty()) null else choiceFrom(reply, options.map { it.text })) {
                null -> null
                Choice.None -> Outcome.Cancelled("OK, I’ve kept ${if (options.size == 1) "it" else "them"}.")
                else -> {
                    val picked = if (choice is Choice.At) listOf(options[choice.index]) else options
                    erase(sql, picked.map { it.id })
                    Outcome.Succeeded("Deleted ${listed(picked)}.")
                }
            }
        }
    }

    /** "Yes" links them all, and "yes, the second one" links that one. */
    private fun chosen(reply: String, options: List<Note>): Choice? {
        val picked = agreeing.replace(reply, "")
        val texts = options.map { it.text }
        return picked.takeIf { it.isNotBlank() }?.let { choiceFrom(it, texts) } ?: choiceFrom(reply, texts)
            ?: Choice.All.takeIf { choiceFrom(reply, listOf("")) is Choice.At }
    }

    private suspend fun find(sql: Sql, asked: NoteCommand.Find): Outcome? {
        val found = Related(notes(sql)).about(asked.topic)
        if (found.isEmpty()) return if (asked.mine) none(asked.topic) else null
        if (found.size == 1) return Outcome.Answered(readOut(sql, found[0]))
        val more = if (found.size > SPOKEN) " The rest are in Notes, in the menu." else ""
        return Outcome.Answered("You have ${found.size} notes about that: ${numbered(found.take(SPOKEN))}.$more")
    }

    private fun none(topic: String) = Outcome.Answered("I couldn’t find a note about “$topic”.")

    private suspend fun readOut(sql: Sql, note: Note): String {
        val others = linkedTo(sql, note)
        val source = if (note.from != null) "${note.from} added this: " else if (note.byJarvis) "You kept this from one of my replies: " else ""
        return "$source“${note.text}”" + if (others.isEmpty()) "" else "\n\nIt’s linked to ${listed(others)}."
    }

    private suspend fun linkedTo(sql: Sql, note: Note): List<Note> {
        val ids = links(sql).mapNotNull { (first, second) -> if (first == note.id) second else first.takeIf { second == note.id } }
        return if (ids.isEmpty()) emptyList() else everything(sql).filter { it.id in ids }
    }

    private fun latest(sql: Sql): Outcome {
        val notes = notes(sql).asReversed()
        if (notes.isEmpty()) return Outcome.Answered("You don’t have any notes yet. Say “note this”, and then what to note.")
        if (notes.size == 1) return Outcome.Answered("You have 1 note: ${notes[0].quoted(LONG)}.")
        val newest = if (notes.size > SPOKEN) "The newest are " else "They are "
        return Outcome.Answered("You have ${notes.size} notes. $newest${numbered(notes.take(SPOKEN))}. They’re all in Notes, in the menu.")
    }

    private suspend fun linksOf(sql: Sql, topic: String): Outcome {
        val note = Related(everything(sql)).about(topic, 1).firstOrNull() ?: return none(topic)
        val others = linkedTo(sql, note)
        return Outcome.Answered(if (others.isEmpty()) "${note.quoted()} isn’t linked to anything yet." else "${note.quoted()} is linked to ${listed(others)}.")
    }

    private suspend fun link(sql: Sql, asked: NoteCommand.Link): Outcome {
        val everything = Related(everything(sql))
        val first = if (asked.first == null) lastSaved?.let { note(sql, it) } ?: return Outcome.NeedsClarification("Which note should I link?")
        else everything.about(asked.first, 1).firstOrNull() ?: return none(asked.first)
        val second = everything.about(asked.second, 2).firstOrNull { it.id != first.id } ?: return none(asked.second)
        join(sql, first.id, second.id)
        return Outcome.Succeeded("Linked ${first.quoted()} to ${second.quoted()}.")
    }

    private suspend fun unlink(sql: Sql, asked: NoteCommand.Unlink): Outcome {
        val everything = everything(sql)
        val firsts = Related(everything).about(asked.first).map { it.id }
        val seconds = Related(everything).about(asked.second).map { it.id }
        val pair = links(sql).firstOrNull { (a, b) -> a in firsts && b in seconds || b in firsts && a in seconds }
            ?: return Outcome.Answered("I couldn’t find a link between those.")
        part(sql, pair.first, pair.second)
        val (one, other) = everything.filter { it.id == pair.first || it.id == pair.second }
        return Outcome.Succeeded("${one.quoted()} and ${other.quoted()} are no longer linked.")
    }

    private fun askToDelete(sql: Sql, topic: String?): Outcome {
        val found = if (topic == null) listOfNotNull(lastSaved?.let { note(sql, it) }) else Related(notes(sql)).about(topic)
        if (found.isEmpty()) return if (topic == null) Outcome.NeedsClarification("Which note should I delete?") else none(topic)
        val options = found.take(OFFERED)
        question = Question.Deleting(options.map { it.id }, clock.millis())
        if (options.size == 1) return Outcome.NeedsClarification("Shall I delete ${options[0].quoted(LONG)}?")
        return Outcome.NeedsClarification("I found ${numbered(options)}. Which one should I delete, or all of them?")
    }

    private fun askToDeleteAll(sql: Sql): Outcome {
        val count = notes(sql).size
        if (count == 0) return Outcome.Succeeded("You don’t have any notes.")
        question = Question.Deleting(emptyList(), clock.millis())
        return Outcome.NeedsClarification("That deletes ${if (count == 1) "your only note" else "all $count notes"} and their links for good. Shall I go ahead?")
    }

    private companion object {
        const val MAX_LENGTH = 2_000
        const val OFFERED = 3
        const val RECALLED = 4
        const val SPOKEN = 4
        const val SHORT = 60
        const val LONG = 160
        const val QUESTION_LASTS_MS = 2 * 60 * 1000L
        val agreeing = Regex("^\\W*(?:(?:yes|yeah|yep|sure|ok(?:ay)?|please|just|only|link(?: it)?(?: to| with)?)\\b[ ,.]*)+", RegexOption.IGNORE_CASE)

        fun Note.quoted(most: Int = SHORT) = "“${brief(if (fact) spokenBack(text) else text, most)}”"
        fun numbered(notes: List<Note>) = notes.mapIndexed { index, note -> "${index + 1}, ${note.quoted()}" }.joinToString("; ")
        fun listed(notes: List<Note>) = notes.map { it.quoted() }.let { if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString(", ") + " and " + it.last() }
    }
}

/** The first sentence or so of a note, to tell it from the others. */
fun brief(text: String, most: Int): String {
    val plain = tidy(text).trimEnd('.')
    if (plain.length <= most) return plain
    val sentence = Regex("^.{8,}?[.!?](?= )").find(plain)?.value?.trimEnd('.')
    if (sentence != null && sentence.length <= most) return sentence
    return plain.take(most).substringBeforeLast(' ').trimEnd(',', ';', ':', ' ') + "…"
}
