package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Notes
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.Topic
import dev.jarvis.astra63.core.memory.Asking
import dev.jarvis.astra63.core.memory.Choice
import dev.jarvis.astra63.core.memory.MANY_DELETED
import dev.jarvis.astra63.core.knowledge.WebPage
import dev.jarvis.astra63.core.memory.Embedder
import dev.jarvis.astra63.core.memory.MemoryCommand
import dev.jarvis.astra63.core.memory.memoryCommand
import dev.jarvis.astra63.core.memory.GONE
import dev.jarvis.astra63.core.memory.Placed
import dev.jarvis.astra63.core.memory.Sql
import dev.jarvis.astra63.core.memory.choiceFrom
import dev.jarvis.astra63.core.memory.Place
import dev.jarvis.astra63.core.memory.clearWinner
import dev.jarvis.astra63.core.memory.gone
import dev.jarvis.astra63.core.memory.farAhead
import dev.jarvis.astra63.core.memory.json
import dev.jarvis.astra63.core.memory.mayBeOwn
import dev.jarvis.astra63.core.memory.namesIn
import dev.jarvis.astra63.core.memory.noteHoldsSecret
import dev.jarvis.astra63.core.memory.pack
import dev.jarvis.astra63.core.memory.spokenBack
import dev.jarvis.astra63.core.memory.terms
import dev.jarvis.astra63.core.memory.tidy
import dev.jarvis.astra63.core.memory.transaction
import dev.jarvis.astra63.core.memory.withoutDontSave
import java.time.LocalDate
import java.time.Clock
import java.time.Instant
import java.time.ZonedDateTime
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Bump with a migration in [LinkedNotes.connect]. Exports carry it too. */
const val NOTES_SCHEMA = 3

/**
 * The owner's notes and the links between them, in one SQLite file of their own.
 *
 * Safe to call from any thread. Opens the database on first use.
 *
 * @param open Opens the database. Called at most once unless it fails or [close] is called.
 * @param facts What Jarvis remembers. Notes can be linked to it, and nothing here changes it.
 * @param factPlaces Where those lie in meaning, by id.
 */
class LinkedNotes(
    private val open: () -> Sql,
    private val facts: suspend () -> List<Memory> = { emptyList() },
    private val clock: Clock = Clock.systemDefaultZone(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    private val factPlaces: suspend () -> Map<String, ByteArray> = { emptyMap() },
) : Notes {
    /** Adds search by meaning. Without it, or when it fails, notes are found by their words alone. */
    @Volatile
    var embedder: Embedder? = null

    /** What the owner said is fine as it is, and needn't be shown again. */
    @Volatile
    var seen: () -> Map<String, Long> = { emptyMap() }
    private var sparks = 0

    /** Asks the language model whether two things that the owner wrote can't both be true. Without it only their words are compared. */
    @Volatile
    var contradicts: (suspend (old: String, new: String) -> Boolean)? = null

    /** Changes what is remembered, because a memory lives elsewhere: keeps a statement, or rewords the memory with that id. */
    @Volatile
    var keepFact: (suspend (statement: String) -> Outcome?)? = null

    @Volatile
    var changeFact: (suspend (id: String, text: String) -> Unit)? = null

    private val asking = Asking()
    private val meaningLock = Mutex()
    private val lock = Mutex()
    private var database: Sql? = null

    // SQLite counts the changes from nothing each time that a file is opened.
    private var opened = 0L

    // What the last turn was about. Never written to storage.
    private var question: Question? = null
    private var lastSaid: String? = null
    private var lastSaved: String? = null

    private var words = ReadWords()

    /** The words as they are kept, with their marks, until all of them have been read. */
    private var unread: Map<String, Pair<Long, String>>? = null

    /** All notes as they were after so many changes, ready to be searched. */
    private class Ready(val changes: Long, val notes: List<Note>) {
        var parts: Related? = null
        var places: Map<String, Array<Place?>>? = null
        var map: Pair<List<Memory>, NoteMap>? = null

        /** With the memories. */
        var all: Pair<List<Memory>, Related>? = null
    }

    private var ready: Ready? = null

    /** The last request that one note was by far the nearest to, and that note. */
    @Volatile private var ahead: Pair<String, String>? = null

    // Which lie nearest to each other, from the last time that somebody asked.
    private val nearLock = Mutex()
    private var nearest: Pair<String, Nearest>? = null
    private var nearestKept: Map<String, Nearest.Kept> = emptyMap()

    private val background = CoroutineScope(SupervisorJob() + io)
    private var sweeping: Job? = null

    private sealed class Question(val askedAt: Long) {
        class Words(askedAt: Long) : Question(askedAt)

        /** @property notes Empty means every note. @property sure Only yes or no is left to say, about all of them. */
        class Deleting(val notes: List<String>, askedAt: Long, val sure: Boolean = false) : Question(askedAt)

        /** Where [note] should go. The owner may only see this once they look at the phone again. */
        class Placing(val note: String, askedAt: Long) : Question(askedAt)

        /** Which of [notes] the owner wants to [edit]. With one, only its new words are missing. */
        class Editing(val notes: List<String>, val edit: Edit, askedAt: Long) : Question(askedAt)

        /** @property against What [new] disagrees with. */
        class Disagreeing(val new: New, val against: List<Against>, askedAt: Long) : Question(askedAt)

        /** The owner wants [new] to say something else. */
        class Rewording(val new: New, askedAt: Long) : Question(askedAt)
    }

    private enum class Kind { NOTE, FACT, DECISION }

    /** Something that the owner wants to keep. @property on What it should be put on, or null. */
    private data class New(val words: String, val kind: Kind = Kind.NOTE, val byJarvis: Boolean = false, val on: String? = null)

    /** Takes what still has to be compared with everything else, which mustn't hold up the database. */
    private class Held(var new: New? = null)

    /** Tasks, projects and birthdays. */
    val tasks = TaskDesk(this)

    /** Numbers from day to day. */
    val trackers = TrackerDesk(this)
    private val desks: List<Desk> = listOf(tasks, TableDesk(this), trackers, RundownDesk(this), SplitDesk(this))

    override suspend fun command(ownerText: String, lastRequest: String?, lastReply: String?): Outcome? {
        for (desk in desks) desk.command(ownerText)?.let { outcome ->
            movedOn()
            return outcome
        }
        val held = Held()
        val outcome = use { sql -> understood(sql, ownerText, lastRequest, lastReply, held) }
        return held.new?.let { checkedSave(it) } ?: outcome
    }

    private suspend fun understood(sql: Sql, ownerText: String, lastRequest: String?, lastReply: String?, held: Held): Outcome? {
        val said = lastSaid
        lastSaid = null
        question?.let { asked ->
            question = null
            if (clock.millis() - asked.askedAt <= if (asked is Question.Placing) PLACING_LASTS_MS else QUESTION_LASTS_MS) answer(sql, asked, ownerText, held)?.let { return it }
        }
        editCommand(ownerText)?.let { asked -> return onEdit(sql, asked) }
        placement(ownerText)?.let { (name, where) -> onPlacement(sql, name, where)?.let { return it } }
        shelfCommand(ownerText)?.let { asked -> onShelves(sql, asked, held)?.let { return it } }
        return when (val command = noteCommand(ownerText, loose = true)) {
            null -> {
                lastSaid = ownerText
                null
            }
            is NoteCommand.Save -> save(sql, New(command.text), held)
            NoteCommand.SaveLast -> if (said != null && withoutDontSave(said) == null && !turnsElsewhere(said)) save(sql, New(written(said)), held) else askForWords()
            // A reply that failed is not in the chat's history, so the newest one there may answer something older.
            NoteCommand.SaveReply -> if (lastReply != null && (said == null || said == lastRequest)) save(sql, New(lastReply, byJarvis = true), held) else askForWords()
            NoteCommand.SaveNext -> askForWords()
            is NoteCommand.Find -> find(sql, command)
            NoteCommand.Latest -> latest(sql)
            is NoteCommand.LinksOf -> linksOf(sql, command.topic)
            is NoteCommand.Link -> link(sql, command)
            is NoteCommand.Unlink -> unlink(sql, command)
            is NoteCommand.Delete -> askToDelete(sql, command.topic)
            NoteCommand.DeleteAll -> askToDeleteAll(sql)
            NoteCommand.LookBack -> lookBack(sql)
            NoteCommand.Spark -> spark(sql)
            NoteCommand.Questions -> questions(sql)
            NoteCommand.Decisions -> decisions(sql)
            NoteCommand.Disagreeing -> disagreeing(sql)
            is NoteCommand.During -> during(sql, command.whenever)
            is NoteCommand.Thinking -> thinking(sql, command.topic)
            is NoteCommand.Person -> person(sql, command.name)
            is NoteCommand.Answer -> complete(sql, command.topic, "an open question", { it.isOpenQuestion() }) { answeredWith(it, command.words) }
            is NoteCommand.TurnedOut -> complete(sql, command.topic, "a decision", { it.isDecision() }) { turnedOut(it, command.words) }
        }
    }

    override suspend fun movedOn() = lock.withLock {
        question = null
        lastSaid = null
    }

    override suspend fun recall(request: String, memories: List<Memory>, wide: Boolean): List<Note> = recall(request, memories, wide, typed = false)

    /** @param typed The owner is looking for a note, so nothing suggests that the request may be about the world instead. */
    private suspend fun recall(request: String, memories: List<Memory>, wide: Boolean, typed: Boolean): List<Note> {
        if (use { sql -> notes(sql, "LIMIT 1").isEmpty() && links(sql).isEmpty() }) return emptyList()
        val model = embedder
        val wanted = asking.place(model, request)
        return use { sql ->
            val ready = ready(sql)
            val notes = ready.notes
            val most = if (wide) WIDE else RECALLED
            val byWord = whole(notes, (partsFor(sql, request) ?: parts(sql)).answering(request, most * 3)).take(most)
            val near = if (wanted == null || model == null) emptyMap() else places(sql, ready, model)
            val question = wanted?.let(::Place)
            val level = if (wide) model?.near else if (aboutNotes.containsMatchIn(request) || mayBeOwn(request)) model?.likely else model?.certain
            val closest = near.mapValues { (_, parts) -> parts.maxOf { it?.closeness(question!!) ?: -1.0 } }
            val enough = when {
                model == null -> 1.0
                // Whoever looks for a note would rather see one that is only near than nothing.
                typed -> maxOf(model.likely - 0.02, (closest.values.maxOrNull() ?: 1.0) - 0.03)
                else -> minOf(checkNotNull(level), farAhead(model, closest.values))
            }
            val best = closest.filterValues { it >= enough }
            ahead = if (model == null || typed || wide) null else clearWinner(model, closest)?.let { request to it }
            val byMeaning = notes.filter { it.id in best }.sortedByDescending { best[it.id] }.take(most)
            val about = (byWord.filter { it.id in best } + byWord + byMeaning).distinctBy { it.id }.take(most)
            val found = memories.map { it.id } + about.map { it.id }
            val beside = LinkedHashSet<String>()
            // What shares a topic with something found is worth reading when the request is wide.
            if (wide) for (topic in topics(sql)) if (topic.members.count { it in found } * 2 >= topic.members.size) beside += topic.members
            val links = links(sql)
            for (id in found) for ((first, second) in links) {
                if (first == id) beside += second else if (second == id) beside += first
            }
            beside -= found.toSet()
            // Reading every fact is only worth it when a link leads to one.
            val byId = notes.associateBy { it.id }
            val all = if (beside.all { it in byId }) byId else everything(sql).associateBy { it.id }
            val asked = subjectTerms(request).toSet()
            (about + beside.mapNotNull(all::get)).take(most).map { note ->
                val close = near[note.id]
                val parts by lazy { partsOf(note) }
                excerpt(note, if (wide) WIDE_LETTERS else SHORT_NOTE) { close?.getOrNull(it)?.closeness(question!!) ?: sharedWords(asked, parts.getOrElse(it) { "" }) }
            }
        }
    }

    override suspend fun standsOut(request: String): String? = ahead?.takeIf { it.first == request }?.second

    /** The notes that these parts are from. */
    private fun whole(notes: List<Note>, parts: List<Note>): List<Note> {
        val ids = parts.mapTo(LinkedHashSet()) { it.id }
        val byId = notes.filter { it.id in ids }.associateBy { it.id }
        return ids.map(byId::getValue)
    }

    /** Where the parts of every note lie. */
    private fun places(sql: Sql, ready: Ready, model: Embedder): Map<String, Array<Place?>> = ready.places ?: HashMap<String, Array<Place?>>().also { places ->
        sql.read("SELECT note, part, vector FROM places WHERE model = ? ORDER BY note, part DESC", model.id) {
            val part = it.long(1).toInt()
            // The last part comes first, so there is room for all of them.
            places.getOrPut(it.text(0)) { arrayOfNulls(part + 1) }[part] = Place(it.bytes(2))
        }
        ready.places = places
    }

    /** Nothing is read again until something changes. */
    private fun ready(sql: Sql): Ready {
        val changes = changes(sql)
        ready?.let { if (it.changes == changes) return it }
        val notes = notes(sql)
        // Links and places change more often than the notes themselves.
        return Ready(changes, notes).also { new -> new.parts = ready?.takeIf { it.notes == notes }?.parts }.also { ready = it }
    }

    private fun parts(sql: Sql): Related = ready(sql).let { ready ->
        ready.parts ?: run {
            if (words.isEmpty) for ((id, kept) in unread ?: keptWords(sql)) words.take(id, kept.first, kept.second)
            unread = null
            words.inParts(ready.notes).also { ready.parts = it }
        }
    }

    /**
     * The notes with only the words of [request] looked up, for a question that comes before [readAhead] is done. Null when
     * all words are there already, or when many of them have to be worked out anyway.
     */
    private fun partsFor(sql: Sql, request: String): Related? {
        val ready = ready(sql)
        if (ready.parts != null || !words.isEmpty) return null
        val kept = unread ?: keptWords(sql).also { unread = it }
        var missing = 0
        val each = ready.notes.map { note ->
            kept[note.id]?.takeIf { it.first == ReadWords.mark(note) }?.second ?: if (++missing > FEW_MISSING) return null else ReadWords.workedOut(note)
        }
        return Related.onlyFor(request, ready.notes, each)
    }

    private fun keptWords(sql: Sql): Map<String, Pair<Long, String>> = HashMap<String, Pair<Long, String>>().also { kept ->
        sql.read("SELECT note, mark, words FROM words") { kept[it.text(0)] = it.long(1) to it.text(2) }
    }

    /** What the owner said about [topic], in notes, or in memories too. */
    private suspend fun about(sql: Sql, topic: String, facts: Boolean): List<Note> {
        if (!facts) return whole(ready(sql).notes, (partsFor(sql, topic)?.takeIf { it.knows(topic) } ?: parts(sql)).about(topic))
        parts(sql)
        val known = readFacts()
        val everything = everything(sql, known)
        val all = ready(sql).all?.takeIf { it.first == known }?.second ?: words.inParts(everything).also { ready(sql).all = known to it }
        return whole(everything, all.about(topic))
    }

    /**
     * What the owner may be looking for when they type [query] in Memories, best first: by the words of notes and memories,
     * even with a letter wrong, and by what notes mean.
     */
    suspend fun search(query: String): List<Note> {
        if (query.isBlank()) return emptyList()
        val byWord = use { sql -> about(sql, query, facts = true) }
        return (byWord + recall(query, emptyList(), wide = false, typed = true)).distinctBy { it.id }
    }

    /** Works out the words of every note, so that the first question doesn't have to wait for that. */
    suspend fun readAhead() {
        readWords()
        // A few at a time, because the owner may ask something meanwhile.
        val unread = use { sql ->
            val kept = HashMap<String, Long>()
            sql.read("SELECT note, mark FROM words") { kept[it.text(0)] = it.long(1) }
            parts(sql)
            ready(sql).notes.filter { kept[it.id] != ReadWords.mark(it) }
        }
        for (some in unread.chunked(READ_AT_ONCE)) use { sql ->
            sql.transaction {
                for (note in some) if (note(sql, note.id)?.text == note.text) sql.run("INSERT OR REPLACE INTO words VALUES(?, ?, ?)", note.id, ReadWords.mark(note), words.toKeep(note))
            }
        }
        use { sql ->
            parts(sql)
            embedder?.let { places(sql, ready(sql), it) }
        }
        sweep()
    }

    /** The longest part of [readAhead]. A question can be answered meanwhile. */
    private suspend fun readWords() {
        val (notes, kept) = use { sql -> if (words.isEmpty) ready(sql).notes to (unread ?: keptWords(sql)) else null } ?: return
        val (read, index) = withContext(io) {
            val read = ReadWords()
            for ((id, one) in kept) read.take(id, one.first, one.second)
            read to read.inParts(notes)
        }
        use { sql ->
            if (!words.isEmpty) return@use
            val now = ready(sql)
            read.keepOnly(now.notes.mapTo(HashSet()) { it.id })
            words = read
            unread = null
            if (now.notes == notes) now.parts = index
        }
    }

    override suspend fun map(): NoteMap {
        val model = embedder
        val (map, places) = use { sql -> linked(sql).let { it to if (model == null) emptyMap() else firstPlaces(sql, model) } }
        // Comparing can take a while the first time, and a question must not wait for it.
        return withContext(io) { map.copy(related = related(map.notes, model, places)) }
    }

    /**
     * Pairs that lie close in meaning, or that share telling words while there is no meaning model.
     *
     * @param held The database, for whoever is in the middle of [use]. Asking for it again would wait forever.
     */
    private suspend fun related(notes: List<Note>, model: Embedder?, places: Map<String, Place>, held: Sql? = null): List<Pair<String, String>> {
        if (model == null) return byWords(notes, held)
        // Comparing thousands with each other would take seconds.
        if (places.size < notes.size / 2 || places.size > MOST_COMPARED) return byWords(notes, held)
        val ids = notes.mapTo(HashSet()) { it.id }
        val wanted = places.filterKeys { it in ids }
        if (held != null) {
            // Whoever is comparing now may be waiting for the database, so this doesn't wait for them.
            if (!nearLock.tryLock()) return Nearest(model.alike, nearestKept(held, model, remember = false)).pairs(wanted)
            try {
                val known = nearest?.takeIf { it.first == model.id }?.second ?: Nearest(model.alike, nearestKept(held, model)).also { nearest = model.id to it }
                return known.pairs(wanted)
            } finally {
                nearLock.unlock()
            }
        }
        return nearLock.withLock {
            val known = nearest?.takeIf { it.first == model.id }?.second ?: Nearest(model.alike, use { nearestKept(it, model) }).also { nearest = model.id to it }
            known.pairs(wanted).also { keep(model, known) }
        }
    }

    /** Which share the most telling words. Every note counts for how telling a word is, so any change means comparing all of them again. */
    private suspend fun byWords(notes: List<Note>, held: Sql?): List<Pair<String, String>> {
        val mark = notes.fold(notes.size.toLong()) { all, note -> (all * 31 + ReadWords.mark(note)) * 31 + note.id.hashCode() }
        suspend fun <T> within(work: suspend (Sql) -> T) = if (held != null) work(held) else use(work)
        val kept = within { sql -> sql.read("SELECT pairs FROM alike WHERE mark = ?", mark) { it.text(0) }.singleOrNull() }
        if (kept != null) return kept.split('\n').filter { it.isNotEmpty() }.map { it.substringBefore(' ') to it.substringAfter(' ') }
        // A list of its own, because nothing else may use the shared one while this works.
        val pairs = Related(notes, notes.together { subjectTerms(opening(it).text) }).pairs()
        within { sql ->
            sql.transaction {
                sql.run("DELETE FROM alike")
                sql.run("INSERT INTO alike VALUES(?, ?)", mark, pairs.joinToString("\n") { "${it.first} ${it.second}" })
            }
        }
        return pairs
    }

    private fun nearestKept(sql: Sql, model: Embedder, remember: Boolean = true): List<Nearest.Kept> {
        fun close(value: Long) = value / CLOSENESS
        return sql.read("SELECT id, mark, coalesce(first, ''), first_close, coalesce(second, ''), second_close FROM nearest WHERE model = ?", model.id) {
            Nearest.Kept(it.text(0), it.long(1), it.text(2).ifEmpty { null }, close(it.long(3)), it.text(4).ifEmpty { null }, close(it.long(5)))
        }.also { kept -> if (remember) nearestKept = kept.associateBy { it.id } }
    }

    /** Only what is new is written. */
    private suspend fun keep(model: Embedder, known: Nearest) {
        val now = known.toKeep().associateBy { it.id }
        val new = now.values.filter { it != nearestKept[it.id] }
        val gone = nearestKept.keys - now.keys
        nearestKept = now
        if (new.isEmpty() && gone.isEmpty()) return
        use { sql ->
            sql.transaction {
                for (id in gone) sql.run("DELETE FROM nearest WHERE id = ?", id)
                for (one in new) sql.run(
                    "INSERT OR REPLACE INTO nearest VALUES(?, ?, ?, ?, ?, ?, ?)",
                    one.id, model.id, one.mark, one.first, (one.firstClose * CLOSENESS).toLong(), one.second, (one.secondClose * CLOSENESS).toLong(),
                )
            }
        }
    }

    private suspend fun firstPlaces(sql: Sql, model: Embedder): Map<String, Place> {
        val first = HashMap<String, Place>()
        val known = ready(sql).places
        // The other parts of long files are only needed for a question.
        if (known == null) sql.read("SELECT note, vector FROM places WHERE part = 0 AND model = ?", model.id) { first[it.text(0)] = Place(it.bytes(1)) }
        else for ((id, parts) in known) parts[0]?.let { first[id] = it }
        for ((id, place) in factPlaces()) first[id] = Place(place)
        return first
    }

    /** Like [map], without comparing the notes, which takes longest. */
    internal suspend fun linked(): NoteMap = use(::linked)

    private suspend fun linked(sql: Sql): NoteMap {
        val facts = readFacts()
        ready(sql).map?.let { if (it.first == facts) return it.second }
        return linked(sql, facts).also { if (factsRead) ready(sql).map = facts to it }
    }

    private suspend fun linked(sql: Sql, facts: List<Memory>): NoteMap {
        val everything = everything(sql, facts)
        val ids = everything.mapTo(HashSet()) { it.id }
        // A fact may have been forgotten since it was linked.
        val links = links(sql).filter { (first, second) -> first in ids && second in ids }
        val made = sql.read("SELECT first, second FROM links WHERE made = 1") { it.text(0) to it.text(1) }.toSet()
        return NoteMap(everything, links, made = links.filterTo(HashSet()) { it in made }, topics = topics(sql, everything), shelves = sql.shelves(ids)).let { it.copy(undecided = sql.undecided(everything, it.shelves)) }
    }

    /** Works ahead, so that the owner needn't wait: reads every new note, also for search by meaning when there is a model, and compares them. Call it in the background after a change and when the app opens. */
    suspend fun catchUp() {
        readAhead()
        val embedder = embedder
        meaningLock.withLock {
            try {
                if (embedder != null) use { sql -> sql.run("DELETE FROM places WHERE model <> ? OR note NOT IN (SELECT id FROM notes)", embedder.id) }
                while (embedder != null) {
                    val waiting = use { sql -> notes(sql, "WHERE id NOT IN (SELECT note FROM places WHERE part = 0) ORDER BY row LIMIT $PLACED_AT_ONCE") }.ifEmpty { break }
                    for (note in waiting) {
                        val places = partsOf(note).map { pack(embedder.embed(it, isQuestion = false)) }
                        use { sql ->
                            // It may have changed or gone while the model was working.
                            if (note(sql, note.id)?.text == note.text) sql.transaction {
                                places.forEachIndexed { part, place -> sql.run("INSERT OR REPLACE INTO places VALUES(?, ?, ?, ?)", note.id, part, embedder.id, place) }
                            }
                        }
                    }
                }
                // The first time takes longest, and then the owner needn't wait for it when they open Memories.
                map().lookBack(now())
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Notes are still found by their words, and the next call tries again.
            }
        }
    }

    // ---- What Jarvis sorts by himself, for Organiser ----

    /**
     * What to compare next.
     *
     * @property near The few that [note] may belong with, and isn't linked to.
     * @property clear Which of [near], by id, more than one thing speaks for. A link to any other needs a second look.
     */
    internal data class Unsorted(val note: Note, val near: List<Note>, val clear: Set<String>)

    /**
     * One note or memory that has not been compared yet, with the few that it may belong with. After those come notes with few
     * links, to compare with what their neighbours are linked to. Null when nothing is left.
     */
    internal suspend fun unsorted(): Unsorted? = use { sql ->
        // The note of a place is linked by its name alone.
        val everything = everything(sql).filterNot { it.isPlace() }
        val seen = sql.read("SELECT id, words FROM sorted") { it.text(0) to it.long(1) }.toMap()
        val links = links(sql)
        val settled = links.toSet() + sql.read("SELECT first, second FROM apart") { it.text(0) to it.text(1) }
        val next = everything.asReversed().firstOrNull { seen[it.id] != sortedMark(it) } ?: return@use neighbours(everything, links, settled)
        fun open(other: Note) = other.id != next.id && (minOf(other.id, next.id) to maxOf(other.id, next.id)) !in settled
        val model = embedder
        val places = model?.let { firstPlaces(sql, it) }.orEmpty()
        val own = places[next.id]
        val byMeaning = if (model == null || own == null) emptyList() else everything.filter(::open).mapNotNull { other -> places[other.id]?.let { other to own.closeness(it) } }
            .filter { it.second >= model.alike }.sortedByDescending { it.second }.take(OFFERED).map { it.first }
        val byId = everything.associateBy { it.id }
        val related = words.inOpenings(everything)
        val byWord = related.to(opening(next), OFFERED).filter(::open).map { byId.getValue(it.id) }
        // The same tag, or somebody with the same name, says more than most words.
        val tags = tagsOf(next).toSet()
        val people = namesIn(next.text.take(NAMED_IN)).mapTo(HashSet()) { it.name }
        val byName = if (tags.isEmpty() && people.isEmpty()) emptyList() else everything.asReversed().filter { other ->
            open(other) && (tags.isNotEmpty() && tagsOf(other).any { it in tags } || people.any { it in other.text } && namesIn(other.text.take(NAMED_IN)).any { it.name in people })
        }.take(OFFERED)
        // Something that nothing is near to still deserves a try, with less to go by.
        val faint = if (byMeaning.isNotEmpty() || byWord.size + byName.size > 1) emptyList() else related.to(opening(next), OFFERED, FAINT).filter(::open).map { byId.getValue(it.id) }
        val all = byMeaning + byWord + byName + faint
        val near = all.distinctBy { it.id }.take(OFFERED * 2)
        Unsorted(next, near, listOf(byMeaning, byWord, byName).flatMap { found -> found.map { it.id } }.groupingBy { it }.eachCount().filterValues { it > 1 }.keys)
    }

    /** With other words, or once there is a model that knows what notes mean, a note may belong with something that it didn't before. */
    private fun sortedMark(note: Note): Long = note.text.hashCode().toLong() * 31 + (embedder?.id?.hashCode() ?: 0)

    /** Two that are linked to the same note often belong together too. Finding that out also shows which links hold nothing. */
    private fun neighbours(everything: List<Note>, links: List<Pair<String, String>>, settled: Set<Pair<String, String>>): Unsorted? {
        val byId = everything.associateBy { it.id }
        val beside = HashMap<String, LinkedHashSet<String>>()
        for ((first, second) in links) if (first in byId && second in byId) {
            beside.getOrPut(first, ::LinkedHashSet) += second
            beside.getOrPut(second, ::LinkedHashSet) += first
        }
        for (note in everything.asReversed()) {
            val own = beside[note.id] ?: continue
            if (own.size >= HELD) continue
            val near = own.flatMap { beside.getValue(it) }.filter { it != note.id && it !in own && (minOf(it, note.id) to maxOf(it, note.id)) !in settled }.groupingBy { it }.eachCount()
            if (near.isEmpty()) continue
            val best = near.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).take(2).map { byId.getValue(it.key) }
            return Unsorted(note, best, best.mapTo(HashSet()) { it.id })
        }
        return null
    }

    /** [note] belongs with [joined] of the ones it was compared with, and not with [others]. */
    internal suspend fun sort(note: Note, joined: List<Note>, others: List<Note>) = use { sql ->
        val now = everything(sql).associateBy { it.id }
        // Any of them may have changed or gone while the model was thinking.
        fun same(it: Note) = now[it.id]?.text == it.text
        if (same(note)) sql.transaction {
            for (other in joined.filter(::same)) {
                val (first, second) = minOf(note.id, other.id) to maxOf(note.id, other.id)
                val undone = sql.read("SELECT 1 FROM apart WHERE first = ? AND second = ? AND owner = 1", first, second) { it.long(0) }.isNotEmpty()
                if (!undone) sql.run("INSERT OR IGNORE INTO links(first, second, created, made) VALUES(?, ?, ?, 1)", first, second, clock.millis())
            }
            for (other in others.filter(::same)) sql.run("INSERT OR IGNORE INTO apart VALUES(?, ?, 0)", minOf(note.id, other.id), maxOf(note.id, other.id))
            sql.run("INSERT OR REPLACE INTO sorted VALUES(?, ?)", note.id, sortedMark(note))
        }
    }

    /** A group of linked notes without an up-to-date summary, with the topic that it grew from. Null when every group has one. */
    internal suspend fun unnamed(): Pair<List<Note>, Topic?>? = use { sql ->
        val map = linked(sql)
        val byId = map.notes.associateBy { it.id }
        val groups = groupsIn(map.notes.filterNot { it.isPlace() }.map { it.id }, map.links, map.made)
        val gone = map.topics.filter { topic -> groups.none { group -> alike(group, topic.members) } }
        for (topic in gone) sql.run("DELETE FROM topics WHERE id = ?", topic.id)
        val topics = map.topics - gone.toSet()
        val stale = sql.read("SELECT id FROM topics WHERE members LIKE '$STALE%'") { it.text(0) }.toSet()
        for (group in groups) {
            val own = topics.filter { alike(group, it.members) }.maxByOrNull { topic -> topic.members.count { it in group } }
            if (own == null || own.id in stale || own.members.toSet() != group.toSet()) return@use group.map(byId::getValue) to own
        }
        null
    }

    internal suspend fun name(topic: Topic, members: List<Note>) = use { sql ->
        val now = everything(sql).associateBy { it.id }
        if (members.all { now[it.id]?.text == it.text }) sql.transaction {
            sql.run("DELETE FROM topics WHERE id = ?", topic.id)
            sql.run("INSERT INTO topics VALUES(?, ?, ?, ?)", topic.id, topic.name, topic.summary, members.joinToString(",") { "${it.id}:${it.text.hashCode()}" })
        }
    }

    /**
     * Topics from another phone's backup would be about other notes, so they are always worked out here.
     *
     * When something in a topic is forgotten or reworded, the topic stays with the rest. Its summary goes at once, and so does
     * a name with a word that none of the rest has, until [Organiser] writes new ones.
     */
    private suspend fun topics(sql: Sql, everything: List<Note>? = null): List<Topic> {
        val rows = sql.read("SELECT id, name, summary, members FROM topics ORDER BY rowid") { listOf(it.text(0), it.text(1), it.text(2), it.text(3)) }
        if (rows.isEmpty()) return emptyList()
        val here = (everything ?: everything(sql)).associateBy { it.id }
        return rows.mapNotNull { (id, name, summary, members) ->
            val read = members.removePrefix(STALE).split(',').map { it.substringBefore(':') to it.substringAfter(':') }
            // A summary must not outlive anything it was written from.
            if (read.all { (member, hash) -> here[member]?.text?.hashCode()?.toString() == hash }) return@mapNotNull Topic(id, name, summary, read.map { it.first })
            if (!factsRead) return@mapNotNull null
            val left = read.mapNotNull { here[it.first] }
            if (left.size < FEWEST) return@mapNotNull null.also { sql.run("DELETE FROM topics WHERE id = ?", id) }
            val known = left.flatMapTo(HashSet()) { terms("${it.title.orEmpty()} ${it.text}") }
            val topic = Topic(id, if (terms(name).all { it in known }) name else UNNAMED, "", left.map { it.id })
            sql.run("UPDATE topics SET name = ?, summary = '', members = ? WHERE id = ?", topic.name, STALE + left.joinToString(",") { "${it.id}:${it.text.hashCode()}" }, id)
            topic
        }
    }

    /** Drops what was written from memories that have been forgotten. Call it after that, or it happens at the next look. */
    suspend fun tidyUp() = use { sql ->
        val ids = everything(sql).mapTo(HashSet()) { it.id }
        if (factsRead) {
            topics(sql)
            for ((first, second) in links(sql)) if (first !in ids || second !in ids) sql.run("DELETE FROM links WHERE first = ? AND second = ?", first, second)
            sql.read("SELECT first, second FROM apart") { it.text(0) to it.text(1) }
                .filter { it.first !in ids || it.second !in ids }.forEach { (first, second) -> sql.run("DELETE FROM apart WHERE first = ? AND second = ?", first, second) }
            sql.read("SELECT id FROM sorted") { it.text(0) }.filter { it !in ids }.forEach { sql.run("DELETE FROM sorted WHERE id = ?", it) }
            tendPlaces(sql)
            sql.transaction { sql.pruneShelves(ids) }
            forgetWords(everything(sql))
            sql.run("VACUUM")
        }
    }

    override suspend fun add(text: String, title: String?, file: NoteFile?): String = use { sql -> insert(sql, checked(if (file == null) text else withoutSecrets(text), file), false, title?.let(::tidy)?.take(TITLE)?.ifEmpty { null }, file).id }

    /** Keeps the words of a web page, below its address. Throws [PartFailure] when it is here already. */
    suspend fun addPage(page: WebPage): String = use { sql ->
        val title = tidy(page.title).take(TITLE).ifEmpty { null }
        notes(sql, "WHERE file = ? AND substr(text, 1, ?) = ?", NoteFile.TEXT.name, page.address.length + 1, page.address + "\n").firstOrNull()?.let { throw PartFailure("You already saved that page, as ${it.quoted()}.") }
        // The address stays whole, because it is what opens the page again.
        val words = withoutSecrets(page.text).take(MAX_FILE - page.address.length - 2)
        insert(sql, checked("${page.address}\n\n$words", NoteFile.TEXT), false, title, NoteFile.TEXT).id
    }

    override suspend fun edit(id: String, text: String) = use { sql -> reword(sql, id, text) }

    /** Rewords a note from what it says now. False when [words] gives null, because it no longer says what it should. */
    internal suspend fun change(id: String, words: (String) -> String?): Boolean = use { sql ->
        val now = note(sql, id)?.text ?: return@use false
        val next = words(now) ?: return@use false
        // A list without anything on it is of no use.
        if (next.isBlank()) erase(sql, listOf(id)) else reword(sql, id, next)
        true
    }

    /**
     * Makes a note of each of the [parts] of a [note], and leaves a link where it was. They stand under the same categories.
     * All of it happens, or none. Throws [PartFailure] when the note no longer says the same.
     *
     * @return What the new ones are called.
     */
    suspend fun split(note: Note, parts: List<Section>): List<String> = use { sql ->
        if (parts.isEmpty()) return@use emptyList()
        if (note(sql, note.id)?.text != note.text) throw PartFailure("That note has just changed. Please try again.")
        val facts = readFacts()
        val taken = everything(sql, facts).mapTo(HashSet()) { linkKey(nameOf(it)) }
        val names = parts.map { part ->
            // Two notes with one name could not both be linked to.
            generateSequence(1) { it + 1 }.map { if (it == 1) part.title else "${part.title} ($it)" }.first { taken.add(linkKey(it)) }
        }
        sql.transaction {
            for ((part, name) in parts.zip(names)) {
                val now = clock.millis()
                val new = Note(UUID.randomUUID().toString(), checked(part.text), now, now, byJarvis = note.byJarvis, title = name)
                insert(sql, new)
                weave(sql, new, before = null, emptyList())
                sql.run("INSERT OR IGNORE INTO shelved SELECT ?, shelf, made FROM shelved WHERE note = ?", new.id, note.id)
            }
            val left = checked(leftOf(note.text, parts, names))
            sql.run("UPDATE notes SET text = ?, updated = ? WHERE id = ?", left, clock.millis(), note.id)
            reworded(sql, note.id)
            weave(sql, note.copy(text = left), note, emptyList())
        }
        tidied(sql, listOf(note))
        names
    }

    private suspend fun reword(sql: Sql, id: String, text: String) {
        val old = note(sql, id) ?: throw PartFailure("That note no longer exists.")
        val words = checked(text, old.file).let { if (old.file == null) pinTasks(it, old.text, now()) else it }
        if (words == old.text) return
        var renamed = emptyList<Note>()
        val facts = factsFor(sql, old.text + text)
        sql.transaction {
            sql.run("UPDATE notes SET text = ?, updated = ? WHERE id = ?", words, clock.millis(), id)
            reworded(sql, id)
            renamed = rename(sql, old, old.copy(text = words), facts)
            weave(sql, old.copy(text = words), old, facts)
        }
        tidied(sql, listOf(old) + renamed)
    }

    private fun reworded(sql: Sql, id: String) {
        sql.run("DELETE FROM words WHERE note = ?", id)
        sql.run("DELETE FROM places WHERE note = ?", id)
        // With other words it may belong with something that it didn't before.
        sql.run("DELETE FROM apart WHERE owner = 0 AND (first = ? OR second = ?)", id, id)
    }

    /** Writes the file again without what is no longer in it. SQLite has already overwritten the words themselves, but it may have moved them before that. */
    private suspend fun sweep() {
        try {
            use(::sweepNow)
        } catch (error: CancellationException) {
            throw error
        } catch (_: PartFailure) {
            // It is still written down, so the next start does it.
        }
    }

    private fun sweepNow(sql: Sql) {
        if (sql.read("SELECT 1 FROM unswept") { it.long(0) }.isEmpty()) return
        sql.run("DELETE FROM unswept")
        sql.run("VACUUM")
    }

    /** Leaves no copy of words that are no longer here. The file itself is swept a moment later, so that the owner needn't wait for it. */
    private suspend fun tidied(sql: Sql, old: List<Note>) {
        topics(sql)
        ready = null
        words.forget(old.map { it.id })
        unread = null
        LastPeople.forget()
        sql.run("INSERT OR IGNORE INTO unswept VALUES(1)")
        sweeping?.cancel()
        sweeping = background.launch {
            delay(SWEEP_AFTER_MS)
            sweep()
        }
    }

    /** Keeps the words of the notes that are still here, because working out all of them again would hold up the next question. */
    private fun forgetWords(left: List<Note>) {
        ready = null
        unread = null
        LastPeople.forget()
        words.keepOnly(left.mapTo(HashSet()) { it.id })
    }

    override suspend fun delete(id: String) = use { sql ->
        erase(sql, listOf(id))
        tendPlaces(sql)
        Unit
    }
    override suspend fun deleteAll() = use(::eraseAll)

    override suspend fun link(first: String, second: String) = use { sql ->
        val ids = everything(sql).map { it.id }
        if (first !in ids || second !in ids) throw PartFailure("One of those no longer exists.")
        join(sql, first, second)
        sql.run("DELETE FROM written WHERE first = ? AND second = ?", minOf(first, second), maxOf(first, second))
    }

    override suspend fun unlink(first: String, second: String) = use { sql -> part(sql, first, second) }

    override suspend fun exportJson(): String = use { sql ->
        val notes = notes(sql).joinToString(",\n") {
            "{\"id\":${json(it.id)},\"text\":${json(it.text)},\"title\":${it.title?.let(::json)},\"file\":${it.file?.let { file -> json(file.name) }},\"byJarvis\":${it.byJarvis},\"from\":${it.from?.let(::json)},\"createdAtMs\":${it.createdAtMs},\"updatedAtMs\":${it.updatedAtMs}}"
        }
        val links = links(sql).joinToString(",") { (first, second) -> "[${json(first)},${json(second)}]" }
        fun text(words: String?) = words?.let(::json).toString()
        val shelves = sql.shelves(everything(sql).mapTo(HashSet()) { it.id }).joinToString(",\n") {
            "{\"id\":${json(it.id)},\"name\":${json(it.name)},\"parent\":${text(it.parent)},\"byJarvis\":${it.byJarvis},\"members\":[${it.members.joinToString(",", transform = ::json)}]," +
                "\"byHand\":[${it.byHand.joinToString(",", transform = ::json)}],\"kind\":${json(it.kind.name)},\"goal\":${text(it.goal)},\"nextStep\":${text(it.nextStep)},\"due\":${text(it.due)}}"
        }
        "{\"schema\":$NOTES_SCHEMA,\"exportedAtMs\":${clock.millis()},\"notes\":[\n$notes\n],\"links\":[$links],\"shelves\":[\n$shelves\n]}\n"
    }

    /** Adds notes and links from a backup, with their own dates, and returns how many notes were new. What is here now stays. */
    suspend fun restore(notes: List<Note>, links: List<Pair<String, String>>, made: Set<Pair<String, String>> = emptySet()): Int = use { sql ->
        val facts = everything(sql).filter { it.fact }.map { it.id }
        var added = 0
        sql.transaction {
            // A note that was also written here keeps the id that it has here, and the backup's links go to that one.
            val here = HashMap<String, String>()
            val byText = notes(sql).associateTo(HashMap()) { it.text to it.id }
            for (old in notes.filterNot { it.fact }.sortedBy { it.createdAtMs }) {
                val words = old.text.trim()
                if (words.isEmpty() || problem(words, old.file) != null) continue
                val same = note(sql, old.id)?.id ?: byText[words]
                if (same == null) {
                    insert(sql, old.copy(text = words))
                    byText[words] = old.id
                    added++
                }
                here[old.id] = same ?: old.id
            }
            val ids = notes(sql).mapTo(HashSet(facts)) { it.id }
            for ((first, second) in links) {
                val (one, other) = (here[first] ?: first) to (here[second] ?: second)
                if (one in ids && other in ids) join(sql, one, other, byJarvis = (first to second) in made)
            }
        }
        added
    }

    // ---- For the owner's other device ----

    /** Like [linked], but never without the memories, which would then look forgotten. */
    internal suspend fun whole(): NoteMap = use { sql -> linked(sql).also { if (!factsRead) throw PartFailure("Saraswati couldn’t use its memory just now.") } }

    /** Which notes were deleted here, by id. */
    internal suspend fun gone(): Set<String> = use { it.gone() }

    /** Which links the owner took away. */
    internal suspend fun parted(): Set<Pair<String, String>> = use { sql -> sql.read("SELECT first, second FROM apart WHERE owner = 1") { it.text(0) to it.text(1) }.toHashSet() }

    /** Remembers that these are not wanted here. */
    internal suspend fun turnDown(ids: List<String>) = use { sql -> ids.forEach { sql.run("INSERT OR IGNORE INTO gone VALUES(?)", it) } }

    /**
     * Puts each of these in the place of the one beside it, or adds it when that is null. Nothing happens to one that has
     * changed here meanwhile.
     *
     * @param asIs The other device has decided already, so the same words may be here twice.
     */
    internal suspend fun place(notes: List<Pair<Note, Note?>>, asIs: Boolean): List<Placed> = use { sql ->
        val placed = sql.transaction {
            notes.map { (note, instead) ->
                if (note(sql, note.id) != instead) return@map Placed.Changed
                if (note.text.isBlank() || note.file == null && noteHoldsSecret(note.text)) return@map Placed.Refused
                if (!asIs) sql.read("SELECT id FROM notes WHERE text = ? AND id <> ?", note.text, note.id) { it.text(0) }.firstOrNull()?.let { return@map Placed.Same(it) }
                if (instead == null) insert(sql, note)
                else {
                    sql.run("UPDATE notes SET text = ?, by_jarvis = ?, source = ?, updated = ?, title = ?, file = ? WHERE id = ?", note.text, if (note.byJarvis) 1 else 0, note.from, note.updatedAtMs, note.title, note.file?.name, note.id)
                    reworded(sql, note.id)
                }
                Placed.Kept
            }
        }
        notes.mapNotNull { it.second }.let { if (it.isNotEmpty()) tidied(sql, it) }
        placed
    }

    /** Deletes these, except what has changed meanwhile. */
    internal suspend fun drop(notes: List<Note>) = use { sql -> notes.filter { note(sql, it.id) == it }.map { it.id }.let { if (it.isNotEmpty()) erase(sql, it) } }

    /** Takes over how things are linked on the other device. */
    internal suspend fun relink(add: Collection<Pair<String, String>>, made: Set<Pair<String, String>>, remove: Collection<Pair<String, String>>) {
        if (add.isEmpty() && remove.isEmpty()) return
        use { sql ->
            val ids = everything(sql).mapTo(HashSet()) { it.id }
            sql.transaction {
                for ((first, second) in remove) sql.run("DELETE FROM links WHERE first = ? AND second = ?", first, second)
                for (link in add) if (link.first in ids && link.second in ids) join(sql, link.first, link.second, byJarvis = link in made)
            }
        }
    }

    /** Takes over the topics that the other device found. */
    internal suspend fun group(topics: List<Topic>) = use { sql ->
        val everything = everything(sql)
        val texts = everything.associate { it.id to it.text.hashCode() }
        val fine = topics.filter { topic -> topic.members.isNotEmpty() && topic.members.all { it in texts } }
        if (factsRead && topics(sql, everything) != fine) sql.transaction {
            sql.run("DELETE FROM topics")
            for (topic in fine) sql.run("INSERT INTO topics VALUES(?, ?, ?, ?)", topic.id, topic.name, topic.summary, topic.members.joinToString(",") { "$it:${texts[it]}" })
        }
    }

    /** Goes up with every change, so that others can tell cheaply whether there is anything new to pass on. */
    suspend fun changes(): Long = use(::changes)

    private fun changes(sql: Sql): Long = (opened shl 40) + sql.read("SELECT total_changes()") { it.long(0) }.single()

    /** Lets go of the database. The next call opens it again. */
    suspend fun close() = withContext(io) {
        lock.withLock {
            sweeping?.cancel()
            database?.let {
                try {
                    sweepNow(it)
                } finally {
                    it.close()
                }
            }
            database = null
            opened++
            forgetWords(emptyList())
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
            if (version > NOTES_SCHEMA) throw PartFailure("These notes were saved by a newer version of Saraswati. Update the app to use them.")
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
                sql.run("PRAGMA user_version=2")
            }
            // Long notes and files, search by meaning, and what Jarvis sorts by himself.
            if (version < 3L) sql.transaction {
                sql.run("ALTER TABLE notes ADD COLUMN title TEXT")
                sql.run("ALTER TABLE notes ADD COLUMN file TEXT")
                sql.run("ALTER TABLE links ADD COLUMN made INTEGER NOT NULL DEFAULT 0")
                sql.run("CREATE TABLE places(note TEXT NOT NULL, part INTEGER NOT NULL, model TEXT NOT NULL, vector BLOB NOT NULL, PRIMARY KEY(note, part)) WITHOUT ROWID")
                // Pairs that Jarvis must not link: the owner took the link away, or the language model saw nothing in common.
                sql.run("CREATE TABLE apart(first TEXT NOT NULL, second TEXT NOT NULL, owner INTEGER NOT NULL, PRIMARY KEY(first, second)) WITHOUT ROWID")
                sql.run("CREATE TABLE sorted(id TEXT PRIMARY KEY, words INTEGER NOT NULL) WITHOUT ROWID")
                sql.run("CREATE TABLE topics(id TEXT PRIMARY KEY, name TEXT NOT NULL, summary TEXT NOT NULL, members TEXT NOT NULL)")
                sql.run("PRAGMA user_version=$NOTES_SCHEMA")
            }
            sql.run(GONE)
            // What can always be worked out again. An older version of the app leaves these tables alone, so whatever it changed is noticed by its mark.
            sql.run("CREATE TABLE IF NOT EXISTS words(note TEXT PRIMARY KEY, mark INTEGER NOT NULL, words TEXT NOT NULL) WITHOUT ROWID")
            sql.run("CREATE TABLE IF NOT EXISTS nearest(id TEXT PRIMARY KEY, model TEXT NOT NULL, mark INTEGER NOT NULL, first TEXT, first_close INTEGER NOT NULL, second TEXT, second_close INTEGER NOT NULL) WITHOUT ROWID")
            sql.run("CREATE TABLE IF NOT EXISTS alike(mark INTEGER PRIMARY KEY, pairs TEXT NOT NULL)")
            // Links that stand in the text of a note, so that taking them out of it also takes them away.
            sql.run("CREATE TABLE IF NOT EXISTS written(first TEXT NOT NULL, second TEXT NOT NULL, PRIMARY KEY(first, second)) WITHOUT ROWID")
            sql.run("CREATE TABLE IF NOT EXISTS unswept(since INTEGER PRIMARY KEY)")
            sql.run("CREATE TABLE IF NOT EXISTS wanted(what TEXT PRIMARY KEY) WITHOUT ROWID")
            sortAsked = sql.read("SELECT 1 FROM wanted WHERE what = '$SORT'") { it.long(0) }.isNotEmpty()
            sql.prepareShelves()
            sql.run("DELETE FROM words WHERE note NOT IN (SELECT id FROM notes)")
            ready = true
            return sql.also { database = it }
        } finally {
            if (!ready) sql.close()
        }
    }

    private fun notes(sql: Sql, where: String = "", vararg arguments: Any?) =
        sql.read("SELECT id, text, by_jarvis, created, updated, coalesce(source, ''), coalesce(title, ''), coalesce(file, '') FROM notes ${where.ifEmpty { "ORDER BY row" }}", *arguments) {
            Note(
                it.text(0), it.text(1), it.long(3), it.long(4), byJarvis = it.long(2) != 0L, from = it.text(5).ifEmpty { null },
                title = it.text(6).ifEmpty { null }, file = it.text(7).let { name -> NoteFile.entries.firstOrNull { file -> file.name == name } },
            )
        }

    private fun note(sql: Sql, id: String) = notes(sql, "WHERE id = ?", id).singleOrNull()

    private fun links(sql: Sql) = sql.read("SELECT first, second FROM links ORDER BY created, first, second") { it.text(0) to it.text(1) }

    private var factsRead = true

    private suspend fun readFacts(): List<Memory> = try {
        facts().also { factsRead = true }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        // Notes still work while memory doesn't. Nothing may be thrown away then, because every fact seems to be gone.
        factsRead = false
        emptyList()
    }

    private suspend fun everything(sql: Sql, remembered: List<Memory>? = null): List<Note> {
        val facts = remembered ?: readFacts()
        return (ready(sql).notes + facts.map(::asNote)).sortedBy { it.createdAtMs }
    }

    private suspend fun insert(sql: Sql, text: String, byJarvis: Boolean, title: String? = null, file: NoteFile? = null): Note {
        val now = clock.millis()
        val note = Note(UUID.randomUUID().toString(), if (file == null) pinTasks(text, null, now()) else text, now, now, byJarvis = byJarvis, title = title, file = file)
        val facts = factsFor(sql, text)
        sql.transaction {
            insert(sql, note)
            weave(sql, note, before = null, facts)
        }
        lastSaved = note.id
        return note
    }

    private fun insert(sql: Sql, note: Note) {
        sql.run("INSERT INTO notes(id, text, by_jarvis, source, created, updated, title, file) VALUES(?, ?, ?, ?, ?, ?, ?, ?)",
            note.id, note.text, if (note.byJarvis) 1 else 0, note.from, note.createdAtMs, note.updatedAtMs, note.title, note.file?.name)
        sql.run("DELETE FROM gone WHERE id = ?", note.id)
    }

    // ---- Links inside the notes ----

    /** The owner changed a memory. Its new name goes into the links to it. */
    suspend fun reworded(old: Note, new: Note) = use { sql ->
        val facts = factsFor(sql, "")
        val changed = sql.transaction { rename(sql, old, new, facts) }
        if (changed.isNotEmpty()) tidied(sql, changed)
    }

    /** Everything whose text could have a link, but for files and web pages, where brackets mean something else. */
    private fun withLinks(sql: Sql, limit: String = "") = notes(sql, "WHERE file IS NULL AND text LIKE '%[[%' ORDER BY row $limit")

    /** The memories, which a link may lead to as well. Empty when neither [text] nor any note has a link. */
    private suspend fun factsFor(sql: Sql, text: String): List<Note> =
        if ("[[" !in text && withLinks(sql, "LIMIT 1").isEmpty()) emptyList() else readFacts().map(::asNote)

    private fun asNote(it: Memory) = Note(it.id, it.text, it.createdAtMs, it.updatedAtMs, fact = true)

    /**
     * Makes links of what [note] names in brackets, and of the brackets elsewhere that waited for a note with its name. One
     * that the owner has undone stays undone while the words stay.
     *
     * @param before How it was, or null when it is new.
     */
    private fun weave(sql: Sql, note: Note, before: Note?, facts: List<Note>) {
        val now = if (note.file == null) linkedIn(note.text) else emptySet()
        val earlier = before?.takeIf { it.file == null }?.let { linkedIn(it.text) }.orEmpty()
        val name = linkKey(linkName(note))
        val isNew = before == null || linkKey(linkName(before)) != name
        val waiting = if (isNew && name.isNotEmpty()) withLinks(sql).filter { it.id != note.id && name in linkedIn(it.text) } else emptyList()
        if (now == earlier && waiting.isEmpty()) return
        val names = NoteNames(notes(sql) + facts)
        fun written(one: String, other: String) {
            if (one == other) return
            val (first, second) = minOf(one, other) to maxOf(one, other)
            // A link that the owner made by hand doesn't go with the words.
            val byHand = sql.read("SELECT 1 FROM links WHERE first = ? AND second = ? AND made = 0", first, second) { it.long(0) }.isNotEmpty()
            join(sql, first, second)
            if (!byHand) sql.run("INSERT OR IGNORE INTO written VALUES(?, ?)", first, second)
        }
        for (new in now - earlier) names.find(new)?.let { written(note.id, it.id) }
        if (names.find(name)?.id == note.id) for (other in waiting) written(other.id, note.id)
        for (gone in earlier - now) {
            val other = names.find(gone) ?: continue
            // The other one may still name this one.
            if (other.file == null && !other.fact && name in linkedIn(other.text)) continue
            val (first, second) = minOf(note.id, other.id) to maxOf(note.id, other.id)
            if (sql.read("SELECT 1 FROM written WHERE first = ? AND second = ?", first, second) { it.long(0) }.isEmpty()) continue
            sql.run("DELETE FROM links WHERE first = ? AND second = ?", first, second)
            sql.run("DELETE FROM written WHERE first = ? AND second = ?", first, second)
        }
    }

    /** Writes the new name of a note into the links to it, and returns those notes as they were. */
    private fun rename(sql: Sql, old: Note, new: Note, facts: List<Note>): List<Note> {
        val from = linkKey(linkName(old))
        val to = linkName(new)
        if (from.isEmpty() || to.isEmpty() || from == linkKey(to)) return emptyList()
        val naming = withLinks(sql).filter { from in linkedIn(it.text) && it.id != old.id }.ifEmpty { return emptyList() }
        // The links may lead to another note with that name.
        val others = (notes(sql) + facts).filter { it.id != old.id } + old
        if (NoteNames(others).find(from)?.id != old.id) return emptyList()
        return naming.filter { note ->
            val words = renamed(note.text, from, to)
            (words.length <= MAX_LENGTH).also { fits ->
                if (!fits) return@also
                sql.run("UPDATE notes SET text = ?, updated = ? WHERE id = ?", words, clock.millis(), note.id)
                reworded(sql, note.id)
            }
        }
    }

    private fun join(sql: Sql, one: String, other: String, byJarvis: Boolean = false) {
        if (one == other) return
        val (first, second) = minOf(one, other) to maxOf(one, other)
        sql.run("DELETE FROM apart WHERE first = ? AND second = ?", first, second)
        sql.run("INSERT INTO links(first, second, created, made) VALUES(?, ?, ?, ?) ON CONFLICT DO UPDATE SET made = min(made, excluded.made)", first, second, clock.millis(), if (byJarvis) 1 else 0)
    }

    private fun part(sql: Sql, one: String, other: String) = sql.transaction {
        val (first, second) = minOf(one, other) to maxOf(one, other)
        sql.run("DELETE FROM links WHERE first = ? AND second = ?", first, second)
        sql.run("INSERT OR REPLACE INTO apart VALUES(?, ?, 1)", first, second)
    }

    /** @param byOwner Then Jarvis doesn't make a place among them again. */
    private suspend fun erase(sql: Sql, ids: List<String>, byOwner: Boolean = true) {
        val old = ids.mapNotNull { note(sql, it) }
        sql.transaction {
            if (byOwner) for (place in old) if (place.isPlace()) sql.run("INSERT OR IGNORE INTO unwanted VALUES(?, ?)", DELETED_PLACE, placeMark(place.title.orEmpty()))
            for (id in ids) {
                sql.run("DELETE FROM links WHERE first = ? OR second = ?", id, id)
                sql.run("DELETE FROM apart WHERE first = ? OR second = ?", id, id)
                sql.run("DELETE FROM written WHERE first = ? OR second = ?", id, id)
                sql.run("DELETE FROM sorted WHERE id = ?", id)
                sql.unshelve(id)
                sql.run("DELETE FROM places WHERE note = ?", id)
                sql.run("DELETE FROM words WHERE note = ?", id)
                sql.run("DELETE FROM notes WHERE id = ?", id)
                sql.run("INSERT OR IGNORE INTO gone VALUES(?)", id)
            }
        }
        if (lastSaved in ids) lastSaved = null
        tidied(sql, old)
    }

    private fun eraseAll(sql: Sql) {
        sql.transaction {
            sql.run("INSERT OR IGNORE INTO gone SELECT id FROM notes")
            for (table in listOf("links", "apart", "written", "sorted", "places", "words", "nearest", "topics", "notes")) sql.run("DELETE FROM $table")
            sql.eraseShelves()
            sql.run("DELETE FROM wanted")
            sortAsked = false
        }
        lastSaved = null
        forgetWords(emptyList())
        sql.run("VACUUM")
    }

    // ---- What Jarvis says ----

    private fun problem(text: String, file: NoteFile? = null) = when {
        file != null -> if (text.length > MAX_FILE) "That file is too long to keep." else null
        noteHoldsSecret(text) -> "I never keep passwords, PINs or card numbers, so I haven’t noted that."
        text.length > MAX_LENGTH -> "That’s too long for one note. Split it into parts of $MAX_LENGTH characters or fewer, or add it as a file."
        else -> null
    }

    private fun checked(text: String, file: NoteFile? = null): String {
        val words = text.trim()
        if (words.isEmpty()) throw PartFailure("Write something in the note first.")
        problem(words, file)?.let { throw PartFailure(it) }
        return words
    }

    /** Keeps it at once when the owner said to override, and otherwise leaves it in [held], to be compared first. */
    private suspend fun save(sql: Sql, new: New, held: Held): Outcome {
        val override = if (new.byJarvis) null else withoutOverride(new.words)
        val words = (override ?: new.words).trim()
        if (new.kind != Kind.FACT) {
            problem(words)?.let { return Outcome.Failed(it) }
            notes(sql, "WHERE text = ? COLLATE NOCASE", words).firstOrNull()?.let {
                lastSaved = it.id
                if (new.on != null) sql.shelve(it.id, new.on, byJarvis = false)
                return Outcome.Succeeded("You already have that note.")
            }
        }
        if (override != null) return keepNew(sql, new.copy(words = words))
        held.new = new.copy(words = words)
        return Outcome.Cancelled("")
    }

    private suspend fun keepNew(sql: Sql, new: New): Outcome {
        if (new.kind == Kind.FACT) return keepFact?.invoke(new.words) ?: Outcome.Failed("I couldn’t remember that just now.")
        val note = insert(sql, new.words, new.byJarvis)
        val on = new.on?.let { id -> sql.shelfNames().find { it.id == id } } ?: return Outcome.Succeeded("Noted: ${note.quoted(LONG)}.")
        sql.shelve(note.id, on.id, byJarvis = false)
        return Outcome.Succeeded("Noted under ${on.name}: ${note.quoted(LONG)}.")
    }

    // ---- What disagrees ----

    /**
     * Something kept that can't be true together with something new.
     *
     * @property passage The part of [note] that says so. All of it, for a short one.
     */
    data class Against(val note: Note, val passage: String)

    private suspend fun checkedSave(new: New): Outcome {
        val against = against(new.words)
        return use { sql -> if (against.isEmpty()) keepNew(sql, new) else ask(new, against) }
    }

    private fun ask(new: New, against: List<Against>): Outcome {
        question = Question.Disagreeing(new, against, clock.millis())
        fun Against.told() = "${ago(note.createdAtMs, now())} you ${if (note.fact) "told me" else if (note.isDecision()) "decided" else "noted"} “${brief(if (note.fact) spokenBack(passage) else passage, LONG)}”"
        val first = if (new.kind == Kind.DECISION) "Before you settle on that" else "Before I save that"
        val what = if (against.size == 1) "it doesn’t agree with something. ${against[0].told().replaceFirstChar(Char::uppercase)}." else "it doesn’t agree with ${against.size} things.\n\n${against.joinToString("\n") { "- ${it.told().replaceFirstChar(Char::uppercase)}." }}\n\n"
        return Outcome.NeedsClarification("$first, $what${if (against.size == 1) " " else ""}Should I save the new one anyway, replace the old ${if (against.size == 1) "one" else "ones"}, change the new one, or leave it?")
    }

    private suspend fun decided(sql: Sql, asked: Question.Disagreeing, reply: String, held: Held): Outcome? = when (val verdict = verdict(reply)) {
        null -> null
        Verdict.Leave -> Outcome.Cancelled("OK, I haven’t saved ${if (asked.new.kind == Kind.DECISION) "that decision" else "it"}. ${if (asked.against.size == 1) "The old one stays" else "The old ones stay"} as ${if (asked.against.size == 1) "it is" else "they are"}.")
        Verdict.KeepBoth -> keepNew(sql, asked.new)
        Verdict.Replace -> replaced(sql, asked.new, asked.against)
        is Verdict.Instead -> if (verdict.words == null) {
            question = Question.Rewording(asked.new, clock.millis())
            Outcome.NeedsClarification("What should it say instead?")
        } else save(sql, asked.new.copy(words = instead(asked.new.words, verdict.words)), held)
    }

    /**
     * Puts the new words where the first of the old ones were, so that its links stay. Of a long note only the passage that
     * disagreed is changed.
     */
    private suspend fun replaced(sql: Sql, new: New, against: List<Against>): Outcome {
        val here = against.mapNotNull { old -> (if (old.note.fact) old.note else note(sql, old.note.id))?.let { old.copy(note = it) } }
        var kept: Note? = null
        for (old in here) when {
            old.note.fact -> changeFact?.invoke(old.note.id, new.words)?.also { if (kept == null) kept = old.note }
            old.passage == old.note.text -> if (kept == null) reword(sql, old.note.id, new.words).also { kept = old.note } else erase(sql, listOf(old.note.id))
            else -> reword(sql, old.note.id, old.note.text.replaceFirst(old.passage, if (kept == null) new.words else "").replace(Regex(" {2,}"), " ").trim()).also { kept = old.note }
        }
        val into = kept ?: return keepNew(sql, new)
        if (!into.fact) {
            lastSaved = into.id
            if (new.on != null) sql.shelve(into.id, new.on, byJarvis = false)
        }
        return Outcome.Succeeded("Replaced. It now says “${brief(new.words, LONG)}”.")
    }

    /** The owner chose [text] over what it disagrees with. */
    suspend fun replace(text: String, against: List<Against>) {
        use { sql -> replaced(sql, New(checked(text)), against) }
    }

    override suspend fun objection(ownerText: String): Outcome? {
        if (withoutOverride(ownerText) != null) return null
        val command = memoryCommand(ownerText)
        val new = when {
            command is MemoryCommand.Remember -> New(command.statement, Kind.FACT)
            command == null && !tidy(ownerText).endsWith("?") && noteCommand(ownerText, loose = true) == null && isDecided(ownerText) -> New(written(ownerText), Kind.DECISION)
            else -> return null
        }
        if (new.kind == Kind.FACT && keepFact == null || noteHoldsSecret(new.words)) return null
        val against = against(new.words).ifEmpty { return null }
        return use { ask(new, against) }
    }

    /**
     * What is kept already and can't be true together with [text]. The few that are about the same thing are compared by the
     * language model, for as long as the owner can be expected to wait, and by their words when it can't say.
     */
    suspend fun against(text: String): List<Against> {
        val new = Note("", text.trim(), clock.millis(), clock.millis())
        if (new.text.isEmpty() || new.text.length > MOST_CHECKED || new.isOpenQuestion()) return emptyList()
        val model = embedder
        val placed = try {
            model?.embed(new.text, isQuestion = false)?.let(::pack)?.let(::Place)
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        val near = use { sql ->
            val everything = everything(sql).filter { it.file == null && !it.byJarvis && !it.isOpenQuestion() && !it.text.equals(new.text, ignoreCase = true) }
            val byId = everything.associateBy { it.id }
            val byWord = words.inOpenings(everything(sql)).to(new, AGAINST * 4, FAINT).mapNotNull { byId[it.id] }
            val byMeaning = if (model == null || placed == null) emptyList() else firstPlaces(sql, model).mapNotNull { (id, place) -> byId[id]?.let { it to placed.closeness(place) } }
                .filter { it.second >= model.alike }.sortedByDescending { it.second }.take(AGAINST).map { it.first }
            (byMeaning + byWord).distinctBy { it.id }
        }
        val mine = subjectTerms(new.text).toSet()
        val passages = near.map { Against(it, passageOf(it, mine)) }
        val plain = passages.filter { disagree(new, it.note.copy(text = it.passage)) }
        val judge = contradicts ?: return plain.take(AGAINST)
        val found = ArrayList<Against>()
        val judged = HashSet<Against>()
        withTimeoutOrNull(JUDGED_MS) {
            for (old in (plain + passages).distinct().take(AGAINST)) {
                val no = try {
                    judge(old.passage, new.text)
                } catch (_: PartFailure) {
                    break
                }
                judged += old
                if (no) found += old
            }
        }
        // What there was no time for still counts when its words say so.
        return found + plain.filter { it !in judged }.take(AGAINST)
    }

    /** The sentence or line of a long note that shares the most with what is new. */
    private fun passageOf(note: Note, mine: Set<String>): String {
        if (note.text.length <= PASSAGE) return note.text
        val sentences = Regex("[^.!?\\n]+(?:[.!?](?=\\S)[^.!?\\n]+)*[.!?]*").findAll(note.text).map { it.value.trim() }.filter { it.length > 3 }.toList()
        return sentences.maxByOrNull { sharedWords(mine, it) } ?: note.text
    }

    // ---- Categories ----

    /** Returns the id of the new one. */
    suspend fun addShelf(name: String, parent: String?): String = use { sql -> sql.transaction { sql.addShelf(name, parent, byJarvis = false).id } }
    suspend fun renameShelf(id: String, name: String) = use { sql ->
        sql.transaction { sql.renameShelf(id, name) }
        tendPlaces(sql)
        Unit
    }
    suspend fun moveShelf(id: String, parent: String?) = use { sql ->
        sql.transaction { sql.moveShelf(id, parent) }
        tendPlaces(sql)
        Unit
    }

    /** What the owner wants with a project. @param due As "2027-06-01", or null. */
    suspend fun plan(id: String, goal: String?, nextStep: String?, due: String?) = use { sql -> plan(sql, id, goal, nextStep, due) }

    private fun plan(sql: Sql, id: String, goal: String?, nextStep: String?, due: String?) {
        fun kept(words: String?) = words?.let(::tidy)?.take(PLAN)?.ifEmpty { null }
        sql.run("UPDATE shelves SET goal = ?, step = ?, due = ?, made = 0 WHERE id = ?", kept(goal), kept(nextStep), due, id)
    }

    /** Everything that is due, for reminders. Throws [PartFailure] when the memories can't be read, so that no reminder goes missing. */
    suspend fun bells(): List<Bell> = whole().bells(now().toLocalDate())

    /** What is on it stays, and is sorted again when it is nowhere else. */
    suspend fun removeShelf(id: String) = use { sql ->
        sql.transaction { sql.removeShelf(id) }
        tendPlaces(sql)
        Unit
    }

    /** The owner puts a note or memory somewhere, where it stays. It can be in several places. */
    suspend fun putOn(note: String, shelf: String) = use { sql ->
        putOn(sql, note, shelf)
        tendPlaces(sql)
        Unit
    }

    private fun putOn(sql: Sql, id: String, shelf: String) = sql.transaction { placeOn(sql, id, shelf) }

    private fun placeOn(sql: Sql, id: String, shelf: String) {
        // A place is in one city only, so it leaves the one where it was.
        val all = sql.shelfNames()
        if (all.any { it.id == shelf && it.kind == ShelfKind.PLACES } && note(sql, id)?.isPlace() == true) for (other in all) if (other.kind == ShelfKind.PLACES) sql.run("DELETE FROM shelved WHERE note = ? AND shelf = ?", id, other.id)
        sql.shelve(id, shelf, byJarvis = false)
    }

    /** Jarvis doesn't put it there again. */
    suspend fun takeOff(note: String, shelf: String) = use { sql ->
        sql.transaction { sql.takeOff(note, shelf) }
        tendPlaces(sql)
        Unit
    }

    /** Does what another AI did to the categories because the owner asked it to. Returns those that could be done. */
    internal suspend fun arrange(orders: List<LayerOrder>): List<LayerOrder> = use { sql ->
        val notes = everything(sql)
        val here = notes.mapTo(HashSet()) { it.id }
        val done = orders.map { order -> order.copy(ids = order.ids.filter { it in here }) }.filter { order ->
            sql.transaction {
                val due = order.due?.takeIf { day -> runCatching { LocalDate.parse(day) }.isSuccess }
                sql.carryOut(order, notes, { plan(sql, it.shelf, it.goal, it.step, due) }) { note, shelf -> placeOn(sql, note, shelf) }
            }
        }
        if (done.isNotEmpty()) tendPlaces(sql)
        done
    }

    /** Makes the categories the same as the server's. Nothing happens, and it returns false, when they aren't [before] any more. */
    internal suspend fun takeShelves(before: List<Shelf>, wanted: List<Shelf>): Boolean = use { sql ->
        val ids = everything(sql).mapTo(HashSet()) { it.id }
        if (!factsRead || sql.shelves(ids).map { it.plain() } != before.map { it.plain() }) return@use false
        sql.transaction { sql.takeShelves(wanted, ids) }
        tendPlaces(sql)
        true
    }

    /** The same on a phone that has only just been connected, see [Sql.adoptShelves]. */
    internal suspend fun adoptShelves(wanted: List<Shelf>, known: Set<String>) = use { sql ->
        val ids = everything(sql).mapTo(HashSet()) { it.id }
        if (!factsRead) throw PartFailure("Saraswati couldn’t use its memory just now.")
        sql.transaction { sql.adoptShelves(wanted, ids, known) }
        Unit
    }

    /** Adds the categories of a backup, with what was in them. What is here now stays. Call it after [restore]. */
    suspend fun restoreShelves(old: List<Shelf>, sameAs: Map<String, String> = emptyMap(), exactly: Boolean = false) = use { sql ->
        val ids = everything(sql).mapTo(HashSet()) { it.id }
        sql.transaction {
            val here = HashMap<String, String>()
            for (shelf in old) {
                val parent = shelf.parent?.let { here[it] ?: return@let null }
                if (shelf.parent != null && parent == null) continue
                val all = sql.shelfNames()
                val known = all.find { it.id == shelf.id } ?: all.find { it.parent == parent && (shelfKey(it.name) == shelfKey(shelf.name) || parent == null && shelf.kind != ShelfKind.PLAIN && it.kind == shelf.kind) }
                val id = try {
                    known?.id ?: sql.addShelf(shelf.name, parent, shelf.byJarvis, shelf.kind, shelf.id).id
                } catch (_: PartFailure) {
                    continue
                }
                here[shelf.id] = id
                // Jarvis's own name for it only stands there because this phone was set up anew.
                if (known != null && known.name in BUILT_IN && shelfKey(known.name) != shelfKey(shelf.name)) sql.run("UPDATE shelves SET name = ? WHERE id = ?", shelf.name, id)
                if (exactly) {
                    val members = shelf.members.mapTo(HashSet()) { sameAs[it] ?: it }
                    for (one in all.find { it.id == id }?.let { sql.read("SELECT note FROM shelved WHERE shelf = ?", id) { row -> row.text(0) } }.orEmpty()) if (one in ids && one !in members) sql.run("DELETE FROM shelved WHERE note = ? AND shelf = ?", one, id)
                }
                sql.run("UPDATE shelves SET goal = coalesce(goal, ?), step = coalesce(step, ?), due = coalesce(due, ?) WHERE id = ?", shelf.goal, shelf.nextStep, shelf.due, id)
                for (member in shelf.members) (sameAs[member] ?: member).let { if (it in ids) sql.shelve(it, id, byJarvis = member !in shelf.byHand) }
            }
        }
    }

    /**
     * Something that Jarvis hasn't put anywhere yet.
     *
     * @property shelves Where it may go. People and places are left out, because names say enough.
     * @property group What the group of linked notes that it belongs to is called, or null.
     */
    internal data class Unfiled(val note: Note, val shelves: List<Shelf>, val group: String?)

    /** The newest that has not been sorted into the categories as they are now. Null when nothing is left. */
    internal suspend fun unfiled(): Unfiled? = use { sql ->
        val map = linked(sql)
        val open = map.fillable().ifEmpty { return@use null }
        val places = open.placesMark()
        val seen = sql.read("SELECT id, mark FROM filed") { it.text(0) to it.long(1) }.toMap()
        val byHand = open.flatMapTo(HashSet()) { it.byHand }
        val waiting = map.notes.asReversed().filter { seen[it.id] != filedMark(it, places) && !it.isPlace() }
        val (settled, left) = waiting.partition { it.id in byHand }
        // The owner has put these somewhere, so there is nothing to find out.
        if (settled.isNotEmpty()) sql.transaction { for (note in settled) sql.run("INSERT OR REPLACE INTO filed VALUES(?, ?)", note.id, filedMark(note, places)) }
        val next = left.firstOrNull() ?: return@use null
        val off = sql.read("SELECT shelf FROM unshelved WHERE note = ?", next.id) { it.text(0) }.toSet()
        val closed = open.filter { it.id in off }.mapTo(HashSet()) { open.categoryOf(it).id }
        Unfiled(next, open.filter { open.categoryOf(it).id !in closed }, map.topics.firstOrNull { next.id in it.members && it.name != UNNAMED }?.name)
    }

    /** Where the language model puts notes. */
    private fun NoteMap.fillable() = shelves.filter { it.parent == null && it.kind != ShelfKind.PEOPLE && it.kind != ShelfKind.PLACES }.flatMap { shelves.withInside(it) }

    private fun filedMark(note: Note, places: Long): Long = note.text.hashCode() * 31L + places

    /**
     * Puts [note] on [shelf], or on a new topic in it, or on one in that. Null means that it fits nowhere.
     *
     * @param offered What there was to choose from. Nothing happens when that has changed meanwhile.
     * @param between Several shelves that it could go on just as well, so the owner is asked.
     */
    internal suspend fun file(note: Note, offered: List<Shelf>, shelf: Shelf?, topics: List<String> = emptyList(), between: List<Shelf> = emptyList()) = use { sql ->
        val map = linked(sql)
        val open = map.fillable()
        if (map.notes.none { it.id == note.id && it.text == note.text } || shelf != null && open.none { it.id == shelf.id && it.name == shelf.name } || offered.any { now -> open.none { it.id == now.id } }) return@use
        sql.transaction {
            for (one in open) sql.run("DELETE FROM shelved WHERE note = ? AND shelf = ? AND made = 1", note.id, one.id)
            if (shelf != null) {
                val unwanted = sql.read("SELECT parent, name FROM unwanted") { it.text(0) to it.text(1) }.toSet()
                var into: Shelf = shelf
                for (topic in topics) {
                    if (into.id to shelfKey(topic) in unwanted || shelfName(topic).isEmpty()) break
                    into = sql.shelfNames().find { it.parent == into.id && shelfKey(it.name) == shelfKey(topic) } ?: sql.addShelf(topic, into.id, byJarvis = true)
                }
                sql.shelve(note.id, into.id, byJarvis = true)
            }
            // Who a note is about is another question, and it stays.
            val aboutPeople = sql.read("SELECT 1 FROM doubts WHERE note = ? AND shelf IN (SELECT id FROM shelves WHERE kind = '${ShelfKind.PEOPLE.name}')", note.id) { it.long(0) }.isNotEmpty()
            if (between.size > 1 || !aboutPeople) sql.doubt(note, between)
            sql.run("INSERT OR REPLACE INTO filed VALUES(?, ?)", note.id, filedMark(note, open.placesMark()))
        }
    }

    // ---- What the owner has to decide ----

    /** The owner says where a note goes that could go in several places. With nothing in [shelves] it stays where it is. */
    suspend fun decide(note: Note, shelves: List<Shelf>) = use { sql -> decide(sql, note, shelves) }

    private fun decide(sql: Sql, note: Note, shelves: List<Shelf>) {
        val all = sql.shelfNames()
        // Until now it lay in the category around them.
        for (around in shelves.mapNotNull { shelf -> all.find { it.id == shelf.id } }.map(all::categoryOf).flatMap(all::withInside)) sql.run("DELETE FROM shelved WHERE note = ? AND shelf = ? AND made = 1", note.id, around.id)
        for (shelf in shelves) putOn(sql, note.id, shelf.id)
        if (shelves.isEmpty()) sql.run("UPDATE doubts SET told = $LEFT WHERE note = ?", note.id) else sql.run("DELETE FROM doubts WHERE note = ?", note.id)
    }

    /** What to ask the owner in the chat, about the newest that they haven't been asked about there. Null when there is nothing. */
    suspend fun doubt(): String? = use { sql ->
        val map = linked(sql)
        if (map.undecided.isEmpty() || question != null) return@use null
        val told = sql.read("SELECT DISTINCT note FROM doubts WHERE told = 1") { it.text(0) }.toSet()
        map.doubts().firstOrNull { it.note.id !in told }?.let { ask(sql, map, it) }
    }

    private fun ask(sql: Sql, map: NoteMap, doubt: Doubt): String {
        sql.run("UPDATE doubts SET told = 1 WHERE note = ?", doubt.note.id)
        question = Question.Placing(doubt.note.id, clock.millis())
        return "Where should ${doubt.note.quoted()} go: ${either(map.shelves.namesOf(doubt.between))}? You can also say ${if (doubt.between.size == 2) "both or neither" else "all or none"}."
    }

    /** Sorts what needs no language model, and returns whether there was any. */
    internal suspend fun settle(): Boolean = use { sql ->
        val map = linked(sql)
        if (!factsRead) return@use false
        if (tendPlaces(sql)) return@use true
        sql.transaction { sql.settleShelves(map).also { sql.pruneShelves(map.notes.mapTo(HashSet()) { it.id }) } }
    }

    /** Someone who may be a person that the owner knows, and the newest note that names them. Null when nobody is left to judge. */
    internal suspend fun unjudged(): Pair<String, Note>? = use { sql ->
        val map = linked(sql)
        if (map.shelves.none { it.parent == null && it.kind == ShelfKind.PEOPLE }) return@use null
        val judged = sql.read("SELECT mark FROM persons") { it.text(0) }.toSet()
        LastPeople.all(map).all.firstOrNull { !it.sure && placeMark(it.name) !in judged }?.let { it.name to it.notes.last() }
    }

    internal suspend fun judged(name: String, known: Boolean) = use { sql -> sql.run("INSERT OR REPLACE INTO persons VALUES(?, ?)", placeMark(name), if (known) 1 else 0) }

    // ---- Places ----

    /** The newest that nobody has looked for places in, with the countries that the owner has places in. Null when nothing is left. */
    internal suspend fun unspotted(): Pair<Note, Set<String>>? = use { sql ->
        val map = linked(sql)
        val home = map.shelves.places() ?: return@use null
        val seen = sql.read("SELECT id, mark FROM spotted") { it.text(0) to it.long(1) }.toMap()
        // What a lecture says about Paris has nothing to do with where the owner went.
        val studied = map.shelves.filter { it.kind == ShelfKind.EDUCATION }.flatMapTo(HashSet()) { it.members }
        val waiting = map.notes.asReversed().filter { it.file == null && !it.isPlace() && seen[it.id] != it.text.hashCode().toLong() && (it.id !in studied || firstPerson.containsMatchIn(it.text)) }
        val next = waiting.firstOrNull() ?: return@use null
        next to map.shelves.inside(home).mapNotNullTo(HashSet()) { Atlas.country(it.name) }
    }

    /** Keeps the places that matter in [note]. */
    internal suspend fun spotted(note: Note, found: List<PlaceFound>) = use { sql ->
        if (everything(sql).none { it.id == note.id && it.text == note.text }) return@use
        val home = sql.shelfNames().places() ?: return@use
        val made = ArrayList<Pair<PlaceFound, Note>>()
        for (spot in found) {
            if (spot.itself && spot.where != null) continue
            if (sql.read("SELECT 1 FROM unwanted WHERE parent = ? AND name = ?", DELETED_PLACE, placeMark(spot.name)) { it.long(0) }.isNotEmpty()) continue
            val now = clock.millis()
            made += spot to Note(UUID.randomUUID().toString(), placeText(spot.name, spot.where), now, now, byJarvis = true, title = spot.name)
        }
        val here = notes(sql).filter { it.isPlace() }.associateBy { Atlas.key(it.title.orEmpty()) }
        sql.transaction {
            for (shelf in sql.shelfNames()) if (shelf.kind == ShelfKind.PLACES) sql.run("DELETE FROM shelved WHERE note = ? AND shelf = ? AND made = 1", note.id, shelf.id)
            for (spot in found) if (spot.itself && spot.where != null) sql.shelfAt(spot.where)?.let { sql.shelve(note.id, it.id, byJarvis = true) }
            for ((spot, new) in made) {
                val old = here[Atlas.key(spot.name)]
                val lost = old == null || old.text == placeText(old.title.orEmpty(), null)
                // The owner removed that country, so they want nothing from it.
                val shelf = if (spot.where == null) home else sql.shelfAt(spot.where) ?: continue
                if (old == null) insert(sql, new)
                val id = old?.id ?: new.id
                if (lost) {
                    sql.run("DELETE FROM shelved WHERE note = ? AND shelf = ?", id, home.id)
                    sql.shelve(id, shelf.id, byJarvis = true)
                }
                joinPlace(sql, note.id, id)
            }
            sql.run("INSERT OR REPLACE INTO spotted VALUES(?, ?)", note.id, note.text.hashCode().toLong())
        }
        tendPlaces(sql)
    }

    /** Links them, unless the owner took that link away. */
    private fun joinPlace(sql: Sql, note: String, place: String): Boolean {
        val (first, second) = minOf(note, place) to maxOf(note, place)
        if (sql.read("SELECT 1 FROM apart WHERE first = ? AND second = ? AND owner = 1", first, second) { it.long(0) }.isNotEmpty()) return false
        sql.run("INSERT OR IGNORE INTO links(first, second, created, made) VALUES(?, ?, ?, 1)", first, second, clock.millis())
        return true
    }

    /**
     * Keeps the notes of places as they should be: linked to whatever names them, saying where they are kept now, and gone
     * when nothing names them any more or the owner took them away. Returns whether anything changed.
     */
    private suspend fun tendPlaces(sql: Sql): Boolean {
        val everything = everything(sql)
        val places = everything.filter { it.isPlace() }
        if (places.isEmpty() || !factsRead) return false
        val shelves = sql.shelfNames()
        val home = shelves.places()
        val on = sql.read("SELECT note, shelf, made FROM shelved") { Triple(it.text(0), it.text(1), it.long(2) == 0L) }.groupBy { it.first }
        val beside = HashMap<String, HashSet<String>>()
        for ((first, second) in links(sql)) {
            beside.getOrPut(first, ::HashSet) += second
            beside.getOrPut(second, ::HashSet) += first
        }
        val made = sql.read("SELECT first, second FROM links WHERE made = 1") { it.text(0) to it.text(1) }.toSet()
        val others = everything.filter { it.file == null && !it.isPlace() }
        // Files and pages, which are linked by hand.
        val kept = everything.filter { it.file != null }.mapTo(HashSet()) { it.id }
        var changed = false
        val taken = ArrayList<String>()
        val gone = ArrayList<String>()
        for (place in places) {
            val name = place.title.orEmpty()
            val here = on[place.id].orEmpty().mapNotNull { (_, id, byHand) -> shelves.find { it.id == id }?.let { it to byHand } }
            val shelf = here.filter { it.first.kind == ShelfKind.PLACES }.maxByOrNull { shelves.depthOf(it.first) }?.first
            if (home == null || shelf == null) {
                if (here.none { it.second }) if (home == null) gone += place.id else taken += place.id
                continue
            }
            var held = false
            sql.transaction {
                for (note in others) {
                    val linked = note.id in beside[place.id].orEmpty()
                    if (names(note, name)) {
                        if (linked) held = true else if (joinPlace(sql, note.id, place.id)) { held = true; changed = true }
                    } else if (linked) {
                        if (minOf(note.id, place.id) to maxOf(note.id, place.id) in made) {
                            sql.run("DELETE FROM links WHERE first = ? AND second = ?", minOf(note.id, place.id), maxOf(note.id, place.id))
                            changed = true
                        } else held = true
                    }
                }
            }
            if (!held && beside[place.id].orEmpty().none { it in kept } && here.none { it.second }) {
                gone += place.id
                continue
            }
            val text = placeText(name, shelves.whereIs(shelf))
            if (text != place.text) {
                sql.run("UPDATE notes SET text = ?, updated = ? WHERE id = ?", text, clock.millis(), place.id)
                reworded(sql, place.id)
                changed = true
            }
        }
        if (taken.isNotEmpty()) erase(sql, taken)
        if (gone.isNotEmpty()) erase(sql, gone, byOwner = false)
        return changed || taken.isNotEmpty() || gone.isNotEmpty()
    }

    /** The owner says where a place is, such as "London", "Cambridge, UK" or "Japan". Throws [PartFailure] when that isn't clear. */
    suspend fun placeIn(id: String, said: String) = use { sql ->
        val place = note(sql, id)?.takeIf { it.isPlace() } ?: throw PartFailure("That place no longer exists.")
        val known = knownCountries(sql)
        when (val found = Atlas.locate(whole(place, said), known, trusted = true)) {
            is Located.In -> settlePlace(sql, place, found.where)
            is Located.Several -> throw PartFailure(which(found))
            Located.Nowhere -> throw PartFailure("I don’t know a city called “${brief(said.trim(), SHORT)}”. Add its country, such as “Hallstatt, Austria”.")
        }
    }

    /** "The UK" says enough about Cambridge. */
    private fun whole(place: Note, said: String): String {
        val name = place.title.orEmpty()
        val country = Atlas.country(said)
        return if (country != null && Atlas.isCity(name, country)) "$name, $country" else said
    }

    private fun which(found: Located.Several) = found.countries.take(3).map { if (it.startsWith("United")) "the $it" else it }.let { some ->
        "There is a ${found.city} in ${some.dropLast(1).joinToString(", ")} and ${some.last()}. Say which country too, such as “${found.city}, ${found.countries[0]}”."
    }

    private fun knownCountries(sql: Sql) = sql.shelfNames().let { all -> all.places()?.let(all::inside).orEmpty().mapNotNullTo(HashSet()) { Atlas.country(it.name) } }

    private suspend fun settlePlace(sql: Sql, place: Note, where: Where) {
        val name = place.title.orEmpty()
        // The owner says so, even if they once removed that country or city.
        val shelf = sql.transaction {
            val home = sql.shelfNames().places() ?: throw PartFailure("You have no category for places. Say “make a category called Places” first.")
            sql.run("DELETE FROM unwanted WHERE parent = ? AND name = ?", home.id, shelfKey(where.country))
            val country = checkNotNull(sql.shelfAt(Where(where.country)))
            where.city?.let { sql.run("DELETE FROM unwanted WHERE parent = ? AND name = ?", country.id, shelfKey(it)) }
            checkNotNull(sql.shelfAt(where))
        }
        if (where.city != null && Atlas.key(where.city) == Atlas.key(name)) {
            // It is the city itself, so what names it goes straight there.
            sql.transaction { for ((first, second) in links(sql)) if (first == place.id || second == place.id) sql.shelve(if (first == place.id) second else first, shelf.id, byJarvis = true) }
            erase(sql, listOf(place.id), byOwner = false)
        } else sql.transaction {
            for (one in sql.shelfNames()) if (one.kind == ShelfKind.PLACES) sql.run("DELETE FROM shelved WHERE note = ? AND shelf = ?", place.id, one.id)
            sql.run("DELETE FROM unshelved WHERE note = ?", place.id)
            sql.run("INSERT OR IGNORE INTO shelved VALUES(?, ?, 1)", place.id, shelf.id)
        }
        tendPlaces(sql)
    }

    /** "Dishoom is in London", about a place that is kept here. Null for anything else. */
    private suspend fun onPlacement(sql: Sql, name: String, said: String): Outcome? {
        val place = notes(sql, "WHERE by_jarvis = 1 AND title IS NOT NULL").firstOrNull { it.isPlace() && Atlas.key(it.title.orEmpty()) == Atlas.key(name) } ?: return null
        return when (val found = Atlas.locate(whole(place, said), knownCountries(sql), trusted = true)) {
            Located.Nowhere -> null
            is Located.Several -> Outcome.NeedsClarification(which(found))
            is Located.In -> {
                if (place.text == placeText(place.title.orEmpty(), found.where)) return null
                try {
                    settlePlace(sql, place, found.where)
                    Outcome.Succeeded("Thanks. ${place.title} is now under ${listOfNotNull(PLACES, found.where.country, found.where.city).joinToString(" › ")}.")
                } catch (failure: PartFailure) {
                    Outcome.Failed(failure.message.orEmpty())
                }
            }
        }
    }

    /** Whether [Organiser] works on this device. */
    @Volatile var sortsHere = false

    /** The owner asked for everything to be sorted, and is waiting for it. */
    @Volatile var sortAsked = false
        private set

    /** The same, after what was asked for before Jarvis was closed has been read. */
    suspend fun sortWanted(): Boolean = use { sortAsked }

    private var sortedAt = 0L

    /** How much of the sorting is done, in hundredths. Each note is linked first and then put somewhere. */
    suspend fun sortedSoFar(): Int = use { sql -> sortedSoFar(sql) }

    private suspend fun sortedSoFar(sql: Sql): Int {
        val map = linked(sql)
        val all = map.notes.filterNot { it.isPlace() }
        val open = map.fillable()
        val (linked, filed) = listOf("SELECT id, words FROM sorted", "SELECT id, mark FROM filed").map { ask -> sql.read(ask) { it.text(0) to it.long(1) }.toMap() }
        val places = open.placesMark()
        val byHand = open.flatMapTo(HashSet()) { it.byHand }
        val done = all.count { linked[it.id] == sortedMark(it) } + if (open.isEmpty()) all.size else all.count { it.id in byHand || filed[it.id] == filedMark(it, places) }
        // Naming groups and finding places comes after that.
        return if (all.isEmpty()) 99 else (done * 100 / (all.size * 2)).coerceAtMost(99)
    }

    /** Everything is sorted. Returns what to tell the owner if they asked for it, or null. */
    suspend fun sortedAll(): String? {
        if (!sortAsked) return null
        val map = map()
        use { sql -> sql.run("DELETE FROM wanted WHERE what = '$SORT'") }
        sortAsked = false
        sortedAt = now().toInstant().toEpochMilli()
        val left = map.unsorted().size
        val all = map.notes.count { !it.isPlace() }
        val lost = map.lostPlaces().take(MOST_ASKED).joinToString("") { " ${askWhere(it)}" }
        val ask = use { sql -> map.doubts().firstOrNull()?.let { "\n\nI wasn’t sure about ${if (map.undecided.size == 1) "one" else map.undecided.size}. ${ask(sql, map, it)}" } }.orEmpty()
        return "Your notes are sorted. " + (if (left == 0) "Everything has a place." else "${all - left} of $all have a place, and ${if (left == 1) "one has" else "$left have"} none yet.") + lost + ask
    }

    private suspend fun onShelves(sql: Sql, asked: ShelfCommand, held: Held): Outcome? = try {
        shelves(sql, asked, held)
    } catch (failure: PartFailure) {
        Outcome.Failed(failure.message.orEmpty())
    }

    private suspend fun shelves(sql: Sql, asked: ShelfCommand, held: Held): Outcome? {
        val map = linked(sql)
        val all = sql.shelfNames().let { names -> names.map { bare -> map.shelves.find { it.id == bare.id } ?: bare } }
        fun nowhere(name: String) = if (asked.sure) Outcome.Answered("I couldn’t find a category or topic called “$name”.") else null
        /** The note that the owner means, or a list to say why there is none. */
        suspend fun noteFor(what: String?): Note? = if (what == null) lastSaved?.let { note(sql, it) } else words.inOpenings(map.notes).about(what, 1).firstOrNull()?.let { found -> map.notes.find { it.id == found.id } }
        when (asked) {
            ShelfCommand.ShowAll -> {
                val lines = all.inside(null).map { category ->
                    val inside = all.inside(category).map { it.name }
                    val count = map.on(category).size
                    "- **${category.name}** (${if (count == 1) "1 note" else "$count notes"})" + if (inside.isEmpty()) "" else ": ${inside.take(MOST_LINES).joinToString(", ")}${if (inside.size > MOST_LINES) " and ${inside.size - MOST_LINES} more" else ""}"
                }
                val left = map.unsorted().size
                if (lines.isEmpty()) return Outcome.Answered("You have no categories. Say “make a category called Recipes”, and I’ll sort your notes into it.")
                return Outcome.Answered("Your categories:\n\n${lines.joinToString("\n")}" + if (left == 0) "" else "\n\n${if (left == 1) "1 note is" else "$left notes are"} not sorted.")
            }
            ShelfCommand.ShowUnsorted -> {
                val left = map.unsorted().asReversed()
                return Outcome.Answered(if (left.isEmpty()) "Everything is sorted." else "${if (left.size == 1) "One is" else "${left.size} are"} not sorted.\n\n${lines(left.take(MOST_LINES))}")
            }
            ShelfCommand.ShowDoubts -> {
                val waiting = map.doubts()
                val lost = map.lostPlaces().take(MOST_ASKED).joinToString(" ") { askWhere(it) }
                if (waiting.isEmpty()) return Outcome.Answered(lost.ifEmpty { "There is nothing that I’m unsure about." })
                return Outcome.NeedsClarification((if (waiting.size == 1) "" else "There are ${waiting.size} notes that could go in several places. ") + ask(sql, map, waiting[0]))
            }
            ShelfCommand.SortAll -> {
                if (!sortsHere) return Outcome.Answered("Your notes are sorted on your phone. Ask me there.")
                if (all.none { it.parent == null }) return Outcome.Answered("You have no categories. Say “make a category called Recipes”, and I’ll sort your notes into it.")
                if (sortAsked) return Outcome.Succeeded("I’m still sorting: about ${sortedSoFar(sql)}% is done. I’ll go on now, and tell you when I’m done.")
                // What fitted nowhere gets another chance, but nobody is asked the same twice.
                val left = map.unsorted().filter { it.id !in map.undecided }
                sql.transaction { 
                    for (note in left) sql.run("DELETE FROM filed WHERE id = ?", note.id)
                    // Closing Jarvis doesn't end it.
                    sql.run("INSERT OR IGNORE INTO wanted VALUES('$SORT')")
                }
                sortAsked = true
                return Outcome.Succeeded("I’ll sort your notes now. " + (if (left.isEmpty()) "All of them have a place already, so I’ll only check for changes." else "${if (left.size == 1) "One has" else "${left.size} have"} no place yet.") + " Keep me open, because it can take a few minutes. I’ll tell you when I’m done.")
            }
            is ShelfCommand.SortProgress -> {
                if (sortAsked) return Outcome.Answered("Not yet. I’ve done about ${sortedSoFar(sql)}% of the sorting. I go on whenever I’m open and you’re not talking to me, and I’ll tell you when I’m done.")
                if (!asked.sure && now().toInstant().toEpochMilli() - sortedAt > SORT_FRESH_MS) return null
                val left = map.unsorted().size
                return Outcome.Answered(if (left == 0) "Yes, everything has a place." else "${if (left == 1) "One note has" else "$left notes have"} no place yet. Say “sort my notes”, and I’ll go through ${if (left == 1) "it" else "them"}.")
            }
            is ShelfCommand.Make -> {
                val inside = asked.inside?.let { name -> all.called(name) ?: return Outcome.Answered("I couldn’t find a category or topic called “$name”.") }
                val parent = inside ?: if (asked.word == "module") all.firstOrNull { it.parent == null && it.kind == ShelfKind.EDUCATION } ?: sql.addShelf(EDUCATION, null, byJarvis = false, ShelfKind.EDUCATION)
                else if (asked.word == "project") all.firstOrNull { it.parent == null && it.kind == ShelfKind.PROJECTS } ?: sql.addShelf(PROJECTS, null, byJarvis = false, ShelfKind.PROJECTS)
                else if (asked.word != "category") return Outcome.NeedsClarification("In which category should that ${asked.word} be? Say, for example, “make a ${asked.word} called ${shelfName(asked.name)} in Projects”.") else null
                val made = sql.transaction { sql.addShelf(asked.name.replaceFirstChar(Char::uppercase), parent?.id, byJarvis = false) }
                return Outcome.Succeeded(if (parent == null) "I made the category “${made.name}”, and I’ll sort your notes into it." else "I made “${made.name}” in ${parent.name}.")
            }
            is ShelfCommand.Rename -> {
                val shelf = all.called(asked.name) ?: return nowhere(asked.name)
                sql.transaction { sql.renameShelf(shelf.id, asked.to.replaceFirstChar(Char::uppercase)) }
                tendPlaces(sql)
                return Outcome.Succeeded("“${shelf.name}” is now called “${shelfName(asked.to).replaceFirstChar(Char::uppercase)}”.")
            }
            is ShelfCommand.Remove -> {
                val shelf = all.called(asked.name) ?: return nowhere(asked.name)
                sql.transaction { sql.removeShelf(shelf.id) }
                tendPlaces(sql)
                return Outcome.Succeeded("I removed the ${wordFor(all.depthOf(shelf), shelf.kind)} “${shelf.name}”. Its notes are all still here.")
            }
            is ShelfCommand.Save -> {
                val shelf = all.called(asked.on) ?: return null
                return save(sql, New(asked.text, on = shelf.id), held)
            }
            is ShelfCommand.Put -> {
                val shelf = all.called(asked.on) ?: return if (asked.sure && asked.what == null) nowhere(asked.on) else null
                // Moving a topic takes everything in it along.
                asked.what?.let { what -> all.find { shelfKey(it.name) == shelfKey(what.replace(Regex(" (?:topic|subtopic|category|project)$", RegexOption.IGNORE_CASE), "")) } }?.takeIf { it.id != shelf.id }?.let { moved ->
                    sql.transaction { sql.moveShelf(moved.id, shelf.id) }
                    tendPlaces(sql)
                    return Outcome.Succeeded("“${moved.name}” is now in ${shelf.name}.")
                }
                val inPlace = shelf.kind == ShelfKind.PLACES && all.depthOf(shelf) > 0
                val place = asked.what?.takeIf { inPlace }?.let { what -> map.notes.find { it.isPlace() && Atlas.key(it.title.orEmpty()) == Atlas.key(what) } }
                // "Move the meeting to London" is about no note.
                if (inPlace && place == null && !asked.sure && asked.what != null) return null
                val note = place ?: noteFor(asked.what) ?: return if (asked.what == null) Outcome.NeedsClarification("Which note should I put there?") else if (asked.sure) none(asked.what) else null
                if (asked.only) sql.transaction { for (old in all) if (note.id in old.members) sql.takeOff(note.id, old.id) }
                putOn(sql, note.id, shelf.id)
                tendPlaces(sql)
                return Outcome.Succeeded("${note.quoted()} is now in ${all.pathOf(shelf)}.")
            }
            is ShelfCommand.TakeOff -> {
                val shelf = all.called(asked.from) ?: return null
                // "Take the train from London" is about no note.
                if (shelf.kind == ShelfKind.PLACES && all.depthOf(shelf) > 0 && !asked.sure) return null
                val note = (if (asked.what == null) noteFor(null) else words.inOpenings(map.notes).about(asked.what).firstOrNull { found -> all.withInside(shelf).any { found.id in it.members } }?.let { found -> map.notes.find { it.id == found.id } })
                    ?: return if (asked.what == null) Outcome.NeedsClarification("Which note do you mean?") else Outcome.Answered("I couldn’t find a note about “${asked.what}” in ${shelf.name}.")
                sql.transaction { for (one in all.withInside(shelf)) if (note.id in one.members) sql.takeOff(note.id, one.id) }
                tendPlaces(sql)
                return Outcome.Succeeded("${note.quoted()} is no longer in ${shelf.name}.")
            }
            is ShelfCommand.Show -> {
                val shelf = all.called(asked.name) ?: return nowhere(asked.name)
                // "Show me Priya" may want a picture, and "what's in Paris" the world.
                if (!asked.sure && all.depthOf(shelf) > 0 && (shelf.kind == ShelfKind.PLACES || shelfKey(shelf.name) != shelfKey(asked.name))) return null
                return shown(map, all, shelf)
            }
        }
    }

    private fun shown(map: NoteMap, all: List<Shelf>, shelf: Shelf): Outcome {
        val inside = all.inside(shelf)
        val lost = if (shelf.kind == ShelfKind.PLACES) map.lostPlaces().filter { it.id in shelf.members } else emptyList()
        val own = map.notes.filter { it.id in shelf.members && it !in lost }.asReversed()
        val asking = if (lost.isEmpty()) "" else "I don’t know yet where these are:\n${lost.take(MOST_LINES).joinToString("\n") { "- ${askWhere(it)}" }}\n\nSay, for example, “${lost[0].title} is in ${if (Atlas.isCity(lost[0].title.orEmpty())) "the UK" else "London"}”."
        if (asking.isEmpty() && inside.isEmpty() && own.isEmpty()) return Outcome.Answered("There is nothing in ${shelf.name} yet.")
        val topics = inside.take(MOST_LINES).joinToString("\n") { topic -> map.on(topic).size.let { "- **${topic.name}** (${if (it == 1) "1 note" else "$it notes"})" } } +
            if (inside.size > MOST_LINES) "\n- and ${inside.size - MOST_LINES} more" else ""
        val notes = lines(own.take(MOST_LINES)) + if (own.size > MOST_LINES) "\n\nThere are ${own.size - MOST_LINES} more in Memories." else ""
        return Outcome.Answered("In ${all.pathOf(shelf)}:\n\n" + listOf(listOf(topics, notes).filter { it.isNotEmpty() }.joinToString("\n"), asking).filter { it.isNotEmpty() }.joinToString("\n\n"))
    }

    private fun askForWords(): Outcome {
        question = Question.Words(clock.millis())
        return Outcome.NeedsClarification("What should I note?")
    }

    private suspend fun answer(sql: Sql, asked: Question, reply: String, held: Held): Outcome? = when (asked) {
        is Question.Disagreeing -> decided(sql, asked, reply, held)
        is Question.Rewording -> when {
            choiceFrom(reply, emptyList()) == Choice.None -> Outcome.Cancelled("OK, I haven’t saved it.")
            turnsElsewhere(reply) -> null
            else -> save(sql, asked.new.copy(words = instead(asked.new.words, reply)), held)
        }
        is Question.Words -> when {
            choiceFrom(reply, emptyList()) == Choice.None -> Outcome.Cancelled("OK, I haven’t noted anything.")
            noteCommand(reply, loose = true) != null || turnsElsewhere(reply) || withoutDontSave(reply) != null -> null
            else -> save(sql, New(written(reply)), held)
        }
        is Question.Editing -> chosen(sql, asked, reply)
        is Question.Placing -> {
            val map = linked(sql)
            map.doubts().find { it.note.id == asked.note }?.let { doubt ->
                chosenShelves(reply, doubt.between, map.fillable())?.let { chosen ->
                    decide(sql, doubt.note, chosen)
                    val now = linked(sql)
                    val where = if (chosen.isEmpty()) now.shelves.filter { doubt.note.id in it.members && it.kind != ShelfKind.PEOPLE } else chosen
                    val done = "${doubt.note.quoted()} is ${if (where.isEmpty()) "not sorted" else "in ${either(where.map { now.shelves.pathOf(it) }, "and")}"}${if (chosen.isEmpty()) ", and I’ll leave it there" else " now"}."
                    Outcome.Succeeded(listOfNotNull(done, now.doubts().firstOrNull()?.let { ask(sql, now, it) }).joinToString("\n\n"))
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
            when (val choice = if (options.isEmpty()) null else choiceFrom(reply, if (asked.sure) listOf("") else options.map { it.text })) {
                null -> null
                Choice.None -> Outcome.Cancelled("OK, I’ve kept ${if (options.size == 1) "it" else "them"}.")
                else -> {
                    val picked = if (choice is Choice.At && !asked.sure) listOf(options[choice.index]) else options
                    if (picked.size >= MANY_DELETED && !asked.sure) {
                        question = Question.Deleting(asked.notes, clock.millis(), sure = true)
                        Outcome.NeedsClarification("That deletes ${picked.size} notes for good. Shall I go ahead?")
                    } else {
                        erase(sql, picked.map { it.id })
                        Outcome.Succeeded("Deleted ${listed(picked)}.")
                    }
                }
            }
        }
    }

    private suspend fun find(sql: Sql, asked: NoteCommand.Find): Outcome? {
        val found = about(sql, asked.topic, facts = false)
        if (found.isEmpty()) return if (asked.mine) none(asked.topic) else null
        if (found.size == 1) return Outcome.Answered(readOut(sql, found[0]))
        val more = if (found.size > SPOKEN) " The rest are in Notes, in the menu." else ""
        return Outcome.Answered("You have ${found.size} notes about that: ${numbered(found.take(SPOKEN))}.$more")
    }

    private fun none(topic: String) = Outcome.Answered("I couldn’t find a note about “$topic”.")

    private suspend fun readOut(sql: Sql, note: Note): String {
        val others = linkedTo(sql, note)
        val source = if (note.from != null) "${note.from} added this: " else if (note.byJarvis) "You kept this from one of my replies: " else ""
        val words = if (note.text.length <= READ_OUT) "“${note.text}”" else "${note.quoted(READ_OUT)} The whole of it is in Notes, in the menu."
        return "$source$words" + if (others.isEmpty()) "" else "\n\nIt’s linked to ${listed(others)}."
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
        val note = words.inOpenings(everything(sql)).about(topic, 1).firstOrNull() ?: return none(topic)
        val others = linkedTo(sql, note)
        return Outcome.Answered(if (others.isEmpty()) "${note.quoted()} isn’t linked to anything yet." else "${note.quoted()} is linked to ${listed(others)}.")
    }

    private suspend fun link(sql: Sql, asked: NoteCommand.Link): Outcome {
        val everything = words.inOpenings(everything(sql))
        val first = if (asked.first == null) lastSaved?.let { note(sql, it) } ?: return Outcome.NeedsClarification("Which note should I link?")
        else everything.about(asked.first, 1).firstOrNull() ?: return none(asked.first)
        val second = everything.about(asked.second, 2).firstOrNull { it.id != first.id } ?: return none(asked.second)
        join(sql, first.id, second.id)
        return Outcome.Succeeded("Linked ${first.quoted()} to ${second.quoted()}.")
    }

    private suspend fun unlink(sql: Sql, asked: NoteCommand.Unlink): Outcome {
        val everything = everything(sql)
        val firsts = words.inOpenings(everything).about(asked.first).map { it.id }
        val seconds = words.inOpenings(everything).about(asked.second).map { it.id }
        val pair = links(sql).firstOrNull { (a, b) -> a in firsts && b in seconds || b in firsts && a in seconds }
            ?: return Outcome.Answered("I couldn’t find a link between those.")
        part(sql, pair.first, pair.second)
        val (one, other) = everything.filter { it.id == pair.first || it.id == pair.second }
        return Outcome.Succeeded("${one.quoted()} and ${other.quoted()} are no longer linked.")
    }

    /** Each answers from the owner's own words, so the language model has nothing to add or to get wrong. */
    private suspend fun looked(sql: Sql) = linked(sql).let { map ->
        val model = embedder
        map.copy(related = related(map.notes, model, if (model == null) emptyMap() else firstPlaces(sql, model), sql)).lookBack(now(), seen(), sparks, people = false)
    }

    internal fun now(): ZonedDateTime = ZonedDateTime.now(clock)
    private fun Note.dated() = "${ago(createdAtMs, now())}, ${quoted(LONG)}"
    private fun lines(notes: List<Note>) = notes.joinToString("\n") { "- ${it.dated().replaceFirstChar(Char::uppercase)}" }

    private suspend fun lookBack(sql: Sql): Outcome {
        val back = looked(sql)
        val parts = buildList {
            if (back.week.isNotEmpty()) add("You kept ${if (back.week.size == 1) "one thing" else "${back.week.size} things"} in the last seven days, the newest being ${back.week[0].quoted()}.")
            back.earlier.firstOrNull()?.let { (words, note) -> add("$words you kept ${note.quoted(LONG)}.") }
            back.decisions.firstOrNull()?.let { add("How did this turn out: ${it.quoted(LONG)}?") }
            back.disagreeing.firstOrNull()?.let { (one, other) -> add("These two may not agree: ${one.quoted(LONG)} and ${other.quoted(LONG)}.") }
            back.questions.firstOrNull()?.let { (asked, _) -> add("You still have this question open: ${asked.quoted(LONG)}.") }
            back.ageing.firstOrNull()?.let { add("Is this still true: ${it.quoted(LONG)}?") }
        }
        if (parts.isEmpty()) return Outcome.Answered("There is nothing to look back on yet. It comes with the days, as you keep more.")
        return Outcome.Answered(parts.take(3).joinToString("\n\n") + if (parts.size > 3) "\n\nThere is more under “Look back” in Memories." else "")
    }

    private suspend fun spark(sql: Sql): Outcome {
        sparks++
        val (one, other) = looked(sql).spark ?: return Outcome.Answered("I need a few more notes that have nothing to do with each other yet.")
        return Outcome.Answered("Here are two that you never connected.\n\n- ${one.quoted(LONG)}\n- ${other.quoted(LONG)}\n\nWhat could one have to do with the other?")
    }

    private suspend fun questions(sql: Sql): Outcome {
        val open = looked(sql).questions
        if (open.isEmpty()) return Outcome.Answered("You have no open questions. Note one, such as “note this: why do I sleep badly on Sundays?”, and I’ll gather what belongs to it.")
        return Outcome.Answered("You have ${if (open.size == 1) "one open question" else "${open.size} open questions"}.\n\n" + open.take(SPOKEN).joinToString("\n") { (asked, near) ->
            "- ${asked.quoted(LONG)}" + if (near.isEmpty()) "" else " Near it: ${listed(near)}."
        })
    }

    private fun decisions(sql: Sql): Outcome {
        val made = notes(sql).asReversed().filter { it.isDecision() }
        if (made.isEmpty()) return Outcome.Answered("You have noted no decisions yet. Say “note this decision”, and I’ll ask you after a month how it turned out.")
        return Outcome.Answered(lines(made.take(SPOKEN)) + if (made.size > SPOKEN) "\n\nThere are ${made.size - SPOKEN} more in Memories." else "")
    }

    private suspend fun disagreeing(sql: Sql): Outcome {
        val pairs = looked(sql).disagreeing
        if (pairs.isEmpty()) return Outcome.Answered("I found no two that seem to contradict each other.")
        return Outcome.Answered("These may not agree with each other. I only compared their words, so you decide.\n\n" + pairs.take(3).joinToString("\n") { (one, other) -> "- ${one.quoted(LONG)} and ${other.quoted(LONG)}" })
    }

    private suspend fun during(sql: Sql, whenever: String): Outcome {
        val days = daysOf(whenever, now().toLocalDate())
        val kept = everything(sql).filter { Instant.ofEpochMilli(it.createdAtMs).atZone(clock.zone).toLocalDate() in days }.sortedByDescending { it.createdAtMs }
        if (kept.isEmpty()) return Outcome.Answered("I kept nothing for you then.")
        return Outcome.Answered(lines(kept.take(MOST_LINES)) + if (kept.size > MOST_LINES) "\n\nThere are ${kept.size - MOST_LINES} more from then in Memories." else "")
    }

    private suspend fun thinking(sql: Sql, topic: String): Outcome {
        val found = about(sql, topic, facts = true).sortedBy { it.createdAtMs }
        if (found.isEmpty()) return none(topic)
        if (found.size == 1) return Outcome.Answered("You have only written about that once so far.\n\n${lines(found)}")
        // The first and the last say the most about a change.
        val shown = if (found.size <= MOST_LINES) found else found.take(MOST_LINES / 2) + found.takeLast(MOST_LINES / 2)
        return Outcome.Answered("From the oldest to the newest:\n\n${lines(shown)}")
    }

    /** Null when nobody of that name is known, because "brief me on inflation" is a question about the world. */
    private suspend fun person(sql: Sql, name: String): Outcome? {
        val asked = Regex("^(?:my|our) (?:\\w+ )?(?=\\p{Lu})").replace(name.trim(), "")
        val everything = everything(sql)
        val proper = asked.split(' ').joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
        val found = naming(proper, everything.filter { it.file == null }).ifEmpty { if (Regex("^(?:my|our) ", RegexOption.IGNORE_CASE).containsMatchIn(name)) words.inOpenings(everything).about(name) else emptyList() }
        if (found.isEmpty()) return null
        val ids = found.mapTo(HashSet()) { it.id }
        val beside = links(sql).mapNotNull { (one, other) -> if (one in ids && other !in ids) other else one.takeIf { other in ids && one !in ids } }.toSet()
        val more = everything.filter { it.id in beside }.take(3)
        return Outcome.Answered("${lines(found.takeLast(MOST_LINES).asReversed())}${if (more.isEmpty()) "" else "\n\nLinked to that: ${listed(more)}."}")
    }

    private suspend fun complete(sql: Sql, topic: String, what: String, fits: (Note) -> Boolean, change: (String) -> String): Outcome {
        val open = notes(sql).filter(fits)
        val note = words.inOpenings(open).about(topic, 1).firstOrNull()?.let { found -> open.single { it.id == found.id } } ?: return Outcome.Answered("I couldn’t find $what about “$topic” in your notes.")
        val words = change(note.text)
        problem(words, note.file)?.let { return Outcome.Failed(it) }
        reword(sql, note.id, words)
        return Outcome.Succeeded("I wrote that under ${note.quoted()}.")
    }

    /** The owner wants something kept to say something else, as in "change my note about the party to…". */
    private suspend fun onEdit(sql: Sql, asked: EditCommand): Outcome {
        if (asked.which == null) return lastSaved?.let { note(sql, it) }?.let { edit(sql, it, asked.edit) } ?: Outcome.NeedsClarification("Which note do you mean? Say, for example, “change my note about the party to…”.")
        val found = about(sql, asked.which, facts = true).filter { it.file == null }
        if (found.isEmpty()) return none(asked.which)
        val wanted = terms(asked.which).toSet()
        // Only what has all of the owner's words, if there is any, and of those only what has the words that should change.
        val whole = found.filter { terms("${it.title.orEmpty()} ${it.text}").toSet().containsAll(wanted) }.ifEmpty { found }
        val fitting = if (asked.edit is Edit.Swap || asked.edit is Edit.Cut) whole.filter { edited(it.text, asked.edit) != null }.ifEmpty { whole } else whole
        fitting.singleOrNull()?.let { return edit(sql, it, asked.edit) }
        val options = fitting.take(OFFERED)
        question = Question.Editing(options.map { it.id }, asked.edit, clock.millis())
        return Outcome.NeedsClarification("I found ${numbered(options)}. Which one should I change?")
    }

    private suspend fun edit(sql: Sql, note: Note, edit: Edit): Outcome {
        if (edit == Edit.Ask) {
            question = Question.Editing(listOf(note.id), Edit.Ask, clock.millis())
            return Outcome.NeedsClarification("It says “${brief(if (note.fact) spokenBack(note.text) else note.text, LONG)}”. What should it say instead?")
        }
        val words = edited(note.text, edit) ?: return Outcome.Answered("${note.quoted(LONG)} doesn’t have “${(edit as? Edit.Cut)?.words ?: (edit as Edit.Swap).splits.first().first}” in it, so I left it as it was.")
        if (words.isBlank()) return Outcome.Answered("Nothing would be left of it, so I left it as it was. To get rid of it, ask me to delete it.")
        if (words == note.text) return Outcome.Answered("It says that already.")
        problem(words)?.let { return Outcome.Failed(it) }
        try {
            if (note.fact) (changeFact ?: return Outcome.Failed("I couldn’t change that just now."))(note.id, words) else reword(sql, note.id, words)
        } catch (failure: PartFailure) {
            return Outcome.Failed(failure.message.orEmpty())
        }
        if (!note.fact) lastSaved = note.id
        return Outcome.Succeeded("Changed. It now says “${brief(if (note.fact) spokenBack(words) else words, LONG)}”.")
    }

    private suspend fun chosen(sql: Sql, asked: Question.Editing, reply: String): Outcome? {
        val here = everything(sql).associateBy { it.id }
        val options = asked.notes.mapNotNull { here[it] }.ifEmpty { return null }
        if (choiceFrom(reply, emptyList()) == Choice.None) return Outcome.Cancelled("OK, I’ve left ${if (options.size == 1) "it" else "them"} as ${if (options.size == 1) "it was" else "they were"}.")
        if (options.size == 1 && asked.edit == Edit.Ask) return if (turnsElsewhere(reply) || withoutDontSave(reply) != null || noteCommand(reply, loose = true) != null) null else edit(sql, options[0], Edit.Rewrite(written(reply)))
        return (choiceFrom(reply, options.map { it.text }) as? Choice.At)?.let { edit(sql, options[it.index], asked.edit) }
    }

    private suspend fun askToDelete(sql: Sql, topic: String?): Outcome {
        val found = if (topic == null) listOfNotNull(lastSaved?.let { note(sql, it) }) else about(sql, topic, facts = false)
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

    /** A bank letter is worth keeping without the card number in it. */
    private fun withoutSecrets(text: String) = text.lines().joinToString("\n") { if (noteHoldsSecret(it)) "[left out]" else it }

    companion object {
        /** The most words of a file that a note can hold, in characters: about fifty pages. */
        const val MAX_FILE = 150_000

        private const val MAX_LENGTH = 20_000
        private const val TITLE = 100
        private const val OFFERED = 3

        /** So many are compared with something new before it is saved, for at most so long. */
        private const val AGAINST = 3
        private const val JUDGED_MS = 6_000L
        private const val MOST_CHECKED = 1_500
        private const val PASSAGE = 300
        private const val PLAN = 300

        /** A note with so many links needs no more of them to stay in its group. */
        private const val HELD = 3

        /** How close two must be when nothing is nearer. */
        private const val FAINT = 0.1
        private const val NAMED_IN = 2_000

        /** Stands before the members of a topic that needs a new summary. An older version of the app then takes the topic for an outdated one. */
        private const val STALE = "?"
        private const val RECALLED = 4
        private const val WIDE = 30
        private const val WIDE_LETTERS = 4_000

        private const val PLACED_AT_ONCE = 32
        private const val READ_AT_ONCE = 50
        private const val SWEEP_AFTER_MS = 400L

        /** So many notes can be read while the owner waits. */
        private const val FEW_MISSING = 20
        private const val CLOSENESS = 1e12
        private const val MOST_COMPARED = 6_000
        private const val READ_OUT = 700
        private const val SPOKEN = 4
        private const val MOST_LINES = 8
        private const val SHORT = 60
        private const val MOST_ASKED = 3
        private const val LONG = 160
        private const val QUESTION_LASTS_MS = 2 * 60 * 1000L
        private const val SORT = "sort"

        /** For so long after a sort, "are you done?" is about it. */
        private const val SORT_FRESH_MS = 30 * 60 * 1000L
        private const val PLACING_LASTS_MS = 30 * 60 * 1000L
        private val aboutNotes = Regex("\\b(?:my|our|the) notes?\\b|\\bnoted\\b", RegexOption.IGNORE_CASE)

        private fun Note.quoted(most: Int = SHORT) = "“${brief(title ?: if (fact) spokenBack(text) else text, most)}”"
        private fun numbered(notes: List<Note>) = notes.mapIndexed { index, note -> "${index + 1}, ${note.quoted()}" }.joinToString("; ")
        private fun listed(notes: List<Note>) = notes.map { it.quoted() }.let { if (it.size < 2) it.joinToString() else it.dropLast(1).joinToString(", ") + " and " + it.last() }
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
