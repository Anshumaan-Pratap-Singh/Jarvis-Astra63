package dev.jarvis.astra63.core.memory

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.MemoryStore
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

/**
 * What Jarvis remembers about the owner, kept in one SQLite file.
 *
 * Safe to call from any thread. Opens the database on first use.
 *
 * @param open Opens the database. Called at most once unless it fails or [close] is called.
 */
class LongTermMemory(
    private val open: () -> Sql,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /**
     * Called with the words just forgotten, or null for everything, before the call that forgot them returns.
     * Other places that hold the owner's words, such as the chat, must drop them too.
     */
    private val onForgotten: (List<String>?) -> Unit = {},
) : MemoryStore {
    /** Adds search by meaning. Without it, or when it fails, keyword search works alone. */
    @Volatile
    var embedder: Embedder? = null

    private val lock = Mutex()
    private val meaningLock = Mutex()
    private var database: Sql? = null

    // SQLite counts the changes from nothing each time that a file is opened.
    private var opened = 0L

    private val asking = Asking()

    // What the last few turns were about. Never written to storage.
    private var question: Question? = null
    private var lastSaved = emptyList<String>()
    private var lastStatement: String? = null
    private var skipNextTurn = false

    /** @property ids What "yes" or "the second one" refers to. Empty means everything. @property all Only yes or no is left to say, about all of them. */
    private class Question(val ids: List<String>, val askedAt: Long, val all: Boolean = false)

    override suspend fun profile(): String = use { sql ->
        sql.read("SELECT text FROM memories WHERE rank < ${Rank.OTHER} ORDER BY rank, updated DESC LIMIT 25") { toldToOwner(it.text(0)) }
            .filter(::namesOwner).take(MOST_NAMES).joinToString("\n", transform = ::aboutOwner)
    }

    override suspend fun recall(request: String, wide: Boolean): List<Memory> {
        val need = use { sql -> needFor(request) { word, misheard -> knows(sql, word, misheard) } }
        val most = if (wide) WIDE_ITEMS else MAX_ITEMS
        val byWord = if (need == Need.NOTHING) emptyList() else use { sql -> KeywordSearch(sql).find(request, if (need == Need.FACT) FACT_FLOOR else PERSONAL_FLOOR, most) }
        // Meaning search costs far more than keywords, so it runs only when they leave doubt.
        val doubt = wide || (byWord.firstOrNull()?.score ?: 0.0) < SURE
        val own = need == Need.PERSONAL || mayBeOwn(request)
        val byMeaning = if (doubt && (own || need != Need.NOTHING || !needsNothingToldBefore(request))) nearest(request, most, wide, own) else emptyList()
        val both = byWord.map { it.id }.filter { it in byMeaning }
        val careful = if (needsCare(request)) use { sql -> sql.read("SELECT id, text FROM memories WHERE rank < ${Rank.OTHER} ORDER BY rank, updated DESC") { it.text(0) to it.text(1) } }.filter { mustKnow(request, it.second) }.map { it.first }.take(MOST_CAREFUL) else emptyList()
        val ids = (careful + both + byWord.map { it.id } + byMeaning).distinct().take(most)
        var used = 0
        return use { sql -> ids.mapNotNull { byId(sql, it) } }.takeWhile { memory ->
            used += estimateTokens(memory.text)
            used <= if (wide) WIDE_TOKENS else RECALL_TOKENS
        }
    }

    /** Where every memory lies in meaning, by id, for the ones already placed by [embedder]. */
    suspend fun places(): Map<String, ByteArray> {
        val model = embedder?.id ?: return emptyMap()
        return use { sql -> sql.read("SELECT id, vector FROM vectors JOIN memories ON row = memory WHERE model = ?", model) { it.text(0) to it.bytes(1) } }.toMap()
    }

    override suspend fun learn(ownerText: String) {
        use { sql ->
            if (withoutDontSave(ownerText) != null || memoryCommand(ownerText) != null) return@use
            lastSaved = emptyList()
            lastStatement = ownerText.takeIf { !holdsSecret(it) && it.length <= MAX_LENGTH && !it.trimEnd().endsWith("?") && !isGreeting(it) }
            if (skipNextTurn) {
                skipNextTurn = false
                lastStatement = null
                return@use
            }
            lastSaved = facts(sql).find(ownerText).filterNot { fact -> fact.text?.let(::isAboutJarvis) == true }.mapNotNull { save(sql, it).saved?.id }
        }
        catchUp()
    }

    /** Saves facts that [Personal] noticed, unless they are here already, and returns the new ones. "Yesterday" is the day before [saidAtMs]. */
    internal suspend fun keep(facts: List<String>, saidAtMs: Long = clock.millis()): List<String> {
        val day = Instant.ofEpochMilli(saidAtMs).atZone(clock.zone).toLocalDate()
        if (facts.isEmpty()) return emptyList()
        val kept = use { sql ->
            facts.flatMap { facts(sql, day).told(it) }.mapNotNull { fact ->
                val text = fact.text ?: return@mapNotNull null
                val words = terms(text).toSet()
                if (words.isEmpty() || holdsSecret(text) || known(sql).any { (_, known) -> known.containsAll(words) }) return@mapNotNull null
                // Something shorter about the same thing says less, so the fuller one takes its place.
                val lesser = known(sql).filter { (_, known) -> known.size > 1 && words.containsAll(known) }.map { it.first }
                save(sql, fact).saved?.let { new ->
                    val gone = lesser.filter { old -> old != new.id && byId(sql, old) != null }
                    if (gone.isNotEmpty()) {
                        sql.transaction { for (old in gone) remove(sql, old) }
                        scrub(sql)
                    }
                    new.text
                }
            }
        }
        catchUp()
        return kept
    }

    /** The words of every memory by its id, as the index has them. Working them out again would take many times longer. */
    private fun known(sql: Sql): List<Pair<String, Set<String>>> =
        sql.read("SELECT id, words FROM memories JOIN memory_index ON memory_index.rowid = memories.row") { it.text(0) to it.text(1).split(' ').toSet() }

    override suspend fun command(ownerText: String): Outcome? = use { sql ->
        question?.let { asked ->
            question = null
            if (clock.millis() - asked.askedAt <= QUESTION_LASTS_MS) answer(sql, asked, ownerText)?.let { return@use it }
        }
        when (val command = memoryCommand(ownerText)) {
            null -> null
            MemoryCommand.DontSave -> dontSave(sql)
            is MemoryCommand.Remember -> remember(sql, command.statement)
            MemoryCommand.RememberLast -> lastStatement?.let { remember(sql, it) }
                ?: Outcome.NeedsClarification("What should I remember?")
            is MemoryCommand.Forget -> forget(sql, command.topic)
            MemoryCommand.ForgetLast -> forgetLast(sql)
            MemoryCommand.ForgetEverything -> askToForgetEverything(sql)
            MemoryCommand.AboutMe -> aboutMe(sql)
            is MemoryCommand.About -> about(sql, command)
        }
    }

    /** For the memory screen. A blank query lists the newest first. */
    override suspend fun search(query: String, limit: Int): List<Memory> = use { sql ->
        val typed = query.trim()
        if (typed.isEmpty()) return@use sql.read("$SELECT ORDER BY updated DESC, row DESC LIMIT ?", limit, row = ::memory)
        val literal = "%" + typed.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        val exact = sql.read("$SELECT WHERE text LIKE ? ESCAPE '\\' ORDER BY updated DESC, row DESC LIMIT ?", literal, limit, row = ::memory)
        val related = KeywordSearch(sql).find(typed, SCREEN_FLOOR, limit).mapNotNull { byId(sql, it.id) }
        (exact + related).distinctBy { it.id }.take(limit)
    }

    override suspend fun edit(id: String, text: String) {
        use { sql ->
            val plain = tidy(text)
            if (plain.isEmpty()) throw PartFailure("Write something to remember, or delete this memory instead.")
            if (holdsSecret(plain)) throw PartFailure("Saraswati never keeps passwords, PINs or card numbers.")
            if (plain.length > MAX_LENGTH) throw PartFailure("Shorten this to $MAX_LENGTH characters or fewer.")
            val row = sql.read("SELECT row FROM memories WHERE id = ?", id) { it.long(0) }.singleOrNull()
                ?: throw PartFailure("That memory no longer exists.")
            // One memory stays one memory, whatever the new words say.
            val fact = facts(sql).told(plain).singleOrNull()
            sql.transaction {
                sql.run("UPDATE memories SET text = ?, slot = ?, rank = ?, updated = ? WHERE row = ?", plain, fact?.slots?.firstOrNull(), fact?.rank ?: Rank.OTHER, clock.millis(), row)
                sql.run("DELETE FROM people WHERE memory = ?", row)
                sql.run("DELETE FROM vectors WHERE memory = ?", row)
                sql.run("DELETE FROM memory_index WHERE rowid = ?", row)
                index(sql, row, plain, fact?.people ?: namesIn(plain))
            }
            scrub(sql)
        }
        catchUp()
    }

    override suspend fun delete(id: String) = use { sql -> erase(sql, listOf(id)) }

    override suspend fun deleteAll() = use(::eraseAll)

    override suspend fun exportJson(): String = use { sql ->
        val memories = sql.read("$SELECT ORDER BY created, row", row = ::memory)
        memories.joinToString(",\n", "{\"schema\":$MEMORY_SCHEMA,\"exportedAtMs\":${clock.millis()},\"memories\":[\n", "\n]}\n") {
            "{\"id\":${json(it.id)},\"text\":${json(it.text)},\"createdAtMs\":${it.createdAtMs},\"updatedAtMs\":${it.updatedAtMs}}"
        }
    }

    /**
     * Adds memories from a backup, with their own dates, and returns how many were new. What is remembered now stays,
     * unless the backup holds something newer about the same thing.
     */
    suspend fun restore(memories: List<Memory>): Int {
        val added = use { sql ->
            var added = 0
            sql.transaction {
                for (old in memories.sortedBy { it.updatedAtMs }) {
                    val plain = tidy(old.text)
                    if (plain.isEmpty() || plain.length > MAX_LENGTH || holdsSecret(plain) || byId(sql, old.id) != null) continue
                    if (sql.read("SELECT 1 FROM memories WHERE text = ? COLLATE NOCASE", plain) { it.long(0) }.isNotEmpty()) continue
                    val fact = facts(sql).told(plain).singleOrNull()
                    val slot = fact?.slots?.firstOrNull()
                    val same = if (slot == null) emptyList() else sql.read("$SELECT WHERE slot = ?", slot, row = ::memory)
                    if (same.any { it.updatedAtMs >= old.updatedAtMs }) continue
                    for (outdated in same) remove(sql, outdated.id)
                    insert(sql, old.copy(text = plain), slot, fact)
                    added++
                }
            }
            if (added > 0) scrub(sql)
            added
        }
        catchUp()
        return added
    }

    // ---- For the owner's other device ----

    /** What was forgotten here, by id. */
    internal suspend fun gone(): Set<String> = use { it.gone() }

    /** Remembers that these are not wanted here. */
    internal suspend fun turnDown(ids: List<String>) = use { sql -> ids.forEach { sql.run("INSERT OR IGNORE INTO gone VALUES(?)", it) } }

    /**
     * Puts each of these in the place of the one beside it, or adds it when that is null. Nothing happens to one that has
     * changed here meanwhile.
     *
     * @param asIs The other device has decided already, so its word counts even where this one knows something newer.
     */
    internal suspend fun place(memories: List<Pair<Memory, Memory?>>, asIs: Boolean): List<Placed> {
        val placed = use { sql ->
            var removed = false
            val placed = sql.transaction {
                memories.map { (memory, instead) ->
                    if (byId(sql, memory.id) != instead) return@map Placed.Changed
                    if (memory.text.isBlank() || holdsSecret(memory.text)) return@map Placed.Refused
                    val fact = facts(sql).told(memory.text).singleOrNull()
                    val slot = fact?.slots?.firstOrNull()
                    if (!asIs) {
                        sql.read("SELECT id FROM memories WHERE text = ? COLLATE NOCASE AND id <> ?", memory.text, memory.id) { it.text(0) }.firstOrNull()?.let { return@map Placed.Same(it) }
                        val rivals = if (slot == null) emptyList() else sql.read("$SELECT WHERE slot = ? AND id <> ?", slot, memory.id, row = ::memory)
                        if (rivals.any { it.updatedAtMs >= memory.updatedAtMs }) return@map Placed.Refused
                        for (rival in rivals) remove(sql, rival.id)
                        removed = removed || rivals.isNotEmpty()
                    }
                    if (instead != null) remove(sql, memory.id)
                    removed = removed || instead != null
                    insert(sql, memory, slot, fact)
                    Placed.Kept
                }
            }
            if (removed) scrub(sql)
            placed
        }
        catchUp()
        return placed
    }

    /** Forgets these, except what has changed meanwhile. */
    internal suspend fun drop(memories: List<Memory>) = use { sql -> memories.filter { byId(sql, it.id) == it }.map { it.id }.let { if (it.isNotEmpty()) erase(sql, it) } }

    private fun insert(sql: Sql, memory: Memory, slot: String?, fact: Fact?) {
        sql.run(
            "INSERT INTO memories(id, text, slot, rank, created, updated) VALUES(?, ?, ?, ?, ?, ?)",
            memory.id, memory.text, slot, fact?.rank ?: Rank.OTHER, memory.createdAtMs, memory.updatedAtMs,
        )
        index(sql, sql.read("SELECT last_insert_rowid()") { it.long(0) }.single(), memory.text, fact?.people ?: namesIn(memory.text))
        sql.run("DELETE FROM gone WHERE id = ?", memory.id)
    }

    /**
     * Gives meaning search every memory it has not seen yet. Runs after [learn]. Also call it in the
     * background when the app opens with the meaning model installed, and after setting [embedder].
     */
    suspend fun catchUp() {
        val embedder = embedder ?: return
        meaningLock.withLock {
            try {
                while (true) {
                    val waiting = use { sql ->
                        sql.run("DELETE FROM vectors WHERE model <> ?", embedder.id)
                        sql.read("$SELECT WHERE row NOT IN (SELECT memory FROM vectors) LIMIT 16", row = ::memory)
                    }
                    if (waiting.isEmpty()) break
                    for (memory in waiting) {
                        val vector = pack(embedder.embed(memory.text, isQuestion = false))
                        // The memory may have changed or gone while the model was working.
                        use { sql ->
                            sql.run(
                                "INSERT OR REPLACE INTO vectors SELECT row, ?, ? FROM memories WHERE id = ? AND text = ?",
                                embedder.id, vector, memory.id, memory.text,
                            )
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Keyword search still works, and the next call tries again.
            }
        }
    }

    /** Goes up with every change, so that others can tell cheaply whether there is anything new to pass on. */
    suspend fun changes(): Long = use { sql -> (opened shl 40) + sql.read("SELECT total_changes()") { it.long(0) }.single() }

    /** Lets go of the database. The next call opens it again. */
    suspend fun close() = withContext(io) {
        lock.withLock {
            database?.close()
            database = null
            opened++
        }
    }

    private suspend fun <T> use(work: (Sql) -> T): T = withContext(io) {
        lock.withLock {
            try {
                work(database ?: connect())
            } catch (error: CancellationException) {
                throw error
            } catch (error: PartFailure) {
                throw error
            } catch (_: Exception) {
                // SQLite's own message could quote what the owner said.
                throw PartFailure("Saraswati couldn’t use its memory just now.")
            }
        }
    }

    private fun connect(): Sql {
        val sql = open()
        var ready = false
        try {
            if (!sql.prepareSchema()) throw PartFailure("These memories were saved by a newer version of Saraswati. Update the app to use them.")
            ready = true
            return sql.also { database = it }
        } finally {
            if (!ready) sql.close()
        }
    }

    private fun facts(sql: Sql, today: LocalDate = LocalDate.now(clock)) = FactFinder(
        object : KnownPeople {
            override fun named(relation: String) = sql.read("SELECT name FROM people WHERE relation_term = ? GROUP BY term LIMIT 5", relation) { it.text(0) }
            override fun relationOf(name: String) =
                sql.read("SELECT relation FROM people WHERE term = ? AND relation IS NOT NULL LIMIT 1", term(name.lowercase())) { it.text(0) }.firstOrNull()
            override fun knows(name: String) = relationOf(name) != null
        },
        today,
    )

    /** Whether [word] is, or sounds like, the name of someone in memory. */
    private fun knows(sql: Sql, word: String, misheard: Boolean): Boolean {
        val term = term(word)
        if (sql.read("SELECT 1 FROM people WHERE term = ? LIMIT 1", term) { it.long(0) }.isNotEmpty()) return true
        if (!misheard || word.length < 4) return false
        return sql.read("SELECT DISTINCT name FROM people WHERE sound = ? LIMIT 40", sound(word)) { it.text(0) }.any { soundAlike(it, word) }
    }

    private class Saved(val saved: Memory?, val replaced: List<Memory>, val alreadyKnown: Boolean = false)

    private fun save(sql: Sql, fact: Fact): Saved {
        val same = fact.text?.let { sql.read("$SELECT WHERE text = ? COLLATE NOCASE", it, row = ::memory).firstOrNull() }
        if (same != null) return Saved(same, emptyList(), alreadyKnown = true)
        val outdated = if (fact.slots.isEmpty()) emptyList() else {
            sql.read("$SELECT WHERE slot IN (${fact.slots.joinToString { "?" }})", *fact.slots.toTypedArray(), row = ::memory)
                .filter { old -> fact.retracts == null || terms(old.text).containsAll(fact.retracts) }
        }
        val now = clock.millis()
        val id = UUID.randomUUID().toString()
        sql.transaction {
            for (old in outdated) remove(sql, old.id)
            if (fact.text != null) {
                sql.run(
                    "INSERT INTO memories(id, text, slot, rank, created, updated) VALUES(?, ?, ?, ?, ?, ?)",
                    id, fact.text, fact.slots.firstOrNull(), fact.rank, now, now,
                )
                index(sql, sql.read("SELECT last_insert_rowid()") { it.long(0) }.single(), fact.text, fact.people)
            }
        }
        if (outdated.isNotEmpty()) scrub(sql)
        return Saved(fact.text?.let { Memory(id, it, now, now) }, outdated)
    }

    private fun index(sql: Sql, row: Long, text: String, people: List<Person>) {
        for (person in people) {
            val term = terms(person.name).firstOrNull() ?: continue
            sql.run(
                "INSERT INTO people VALUES(?, ?, ?, ?, ?, ?)",
                row, person.name, term, person.relation, person.relation?.let(::term), sound(plainWords(person.name).first()),
            )
        }
        val entry = IndexEntry(text, people)
        sql.run("INSERT INTO memory_index(rowid, words, topics, sounds) VALUES(?, ?, ?, ?)", row, entry.words, entry.topics, entry.sounds)
        for (word in entry.words.split(' ')) sql.run("INSERT OR IGNORE INTO lexicon VALUES(?)", word)
    }

    /** Names and vectors go with the memory, by foreign key. */
    private fun remove(sql: Sql, id: String) {
        sql.run("DELETE FROM memory_index WHERE rowid IN (SELECT row FROM memories WHERE id = ?)", id)
        sql.run("DELETE FROM memories WHERE id = ?", id)
        sql.run("INSERT OR IGNORE INTO gone VALUES(?)", id)
    }

    private fun erase(sql: Sql, ids: List<String>) {
        val words = ids.mapNotNull { byId(sql, it)?.text }
        sql.transaction { ids.forEach { remove(sql, it) } }
        lastSaved = lastSaved - ids.toSet()
        lastStatement = null
        scrub(sql)
        if (words.isNotEmpty()) onForgotten(words)
    }

    private fun eraseAll(sql: Sql) {
        sql.transaction {
            sql.run("INSERT OR IGNORE INTO gone SELECT id FROM memories")
            sql.run("DELETE FROM memory_index")
            sql.run("DELETE FROM memories")
        }
        lastSaved = emptyList()
        lastStatement = null
        scrub(sql)
        onForgotten(null)
    }

    /** Rebuilds the index and the file from what is left, so no copy of deleted text survives in either. */
    private fun scrub(sql: Sql) {
        sql.run("INSERT INTO memory_index(memory_index) VALUES('rebuild')")
        sql.run("DELETE FROM lexicon WHERE term NOT IN (SELECT term FROM index_terms WHERE col = 'words')")
        sql.run("VACUUM")
    }

    private fun remember(sql: Sql, statement: String): Outcome {
        if (holdsSecret(statement)) return Outcome.Failed("I never keep passwords, PINs or card numbers, so I haven’t saved that.")
        if (statement.length > MAX_LENGTH) return Outcome.NeedsClarification("That’s a lot to remember in one go. What’s the main point?")
        val saved = facts(sql).told(statement).map { save(sql, it) }
        lastSaved = saved.filter { !it.alreadyKnown }.mapNotNull { it.saved?.id }
        val known = saved.mapNotNull { it.saved }.map { spokenBack(it.text) }
        if (saved.all { it.alreadyKnown }) return Outcome.Succeeded("I already remember that ${listed(known)}.")
        val replaced = saved.flatMap { it.replaced }.map { spokenBack(it.text) }
        val instead = if (replaced.isEmpty()) "" else " That replaces: ${listed(replaced)}."
        return Outcome.Succeeded("I’ll remember that ${listed(known)}.$instead")
    }

    private fun dontSave(sql: Sql): Outcome {
        val saved = lastSaved.mapNotNull { byId(sql, it) }
        if (saved.isEmpty()) {
            // "Don't save this" may also introduce what comes next, after a pause.
            skipNextTurn = true
            lastStatement = null
            return Outcome.Succeeded("Nothing from that was saved, and I won’t save the next thing you say.")
        }
        return forgotten(sql, saved)
    }

    private fun forgetLast(sql: Sql): Outcome {
        val saved = lastSaved.mapNotNull { byId(sql, it) }
        if (saved.isEmpty()) return Outcome.NeedsClarification("I didn’t save anything from that. What should I forget?")
        return forgotten(sql, saved)
    }

    private fun forget(sql: Sql, topic: String): Outcome {
        val about = spokenBack(topic)
        val near = KeywordSearch(sql).find(topic, MAYBE, MANY)
        if (near.isEmpty()) return Outcome.Failed("I couldn’t find anything about “$about” in my memory, so I haven’t removed anything.")
        val sure = near.filter { it.score >= CERTAIN }
        if (sure.size == 1) return forgotten(sql, listOfNotNull(byId(sql, sure[0].id)))
        // Those that fit as well as the best one belong with it, or "all of them" would leave some behind.
        val options = sure.ifEmpty { near.filterIndexed { index, one -> index < CHOICES || one.score >= near[0].score - AS_NEAR } }
        question = Question(options.map { it.id }, clock.millis())
        val spoken = options.map { spokenBack(it.text) }
        if (options.size == 1) return Outcome.NeedsClarification("The closest thing I remember is that ${spoken[0]}. Should I forget that?")
        val choices = spoken.take(CHOICES).mapIndexed { index, text -> "${index + 1}, $text" }.joinToString("; ")
        val count = if (options.size == MANY) "at least $MANY" else "${options.size}"
        val more = if (options.size > CHOICES) " The rest are on the memory screen." else ""
        return Outcome.NeedsClarification("I found $count memories about that: $choices.$more Which one should I forget, or all of them?")
    }

    private fun askToForgetEverything(sql: Sql): Outcome {
        val count = count(sql)
        if (count == 0L) return Outcome.Succeeded("I don’t have any memories to forget.")
        question = Question(emptyList(), clock.millis())
        return Outcome.NeedsClarification("That deletes ${if (count == 1L) "my only memory" else "all $count memories"} and this chat for good. Shall I go ahead?")
    }

    private fun answer(sql: Sql, asked: Question, reply: String): Outcome? {
        if (asked.ids.isEmpty()) return when (choiceFrom(reply, listOf(""))) {
            Choice.None -> Outcome.Cancelled("OK, I’ve kept everything.")
            is Choice.At, Choice.All -> {
                eraseAll(sql)
                Outcome.Succeeded("I’ve deleted every memory and cleared the chat. Any notes you saved are still in your notes.")
            }
            null -> null
        }
        val options = asked.ids.mapNotNull { byId(sql, it) }
        if (options.isEmpty()) return null
        if (asked.all) return when (choiceFrom(reply, listOf(""))) {
            Choice.None -> Outcome.Cancelled("OK, I’ve kept them.")
            null -> null
            else -> forgotten(sql, options, sure = true)
        }
        return when (val choice = choiceFrom(reply, options.map { it.text })) {
            Choice.None -> Outcome.Cancelled("OK, I’ve kept ${if (options.size == 1) "it" else "them"}.")
            Choice.All -> forgotten(sql, options)
            is Choice.At -> forgotten(sql, listOf(options[choice.index]))
            null -> null
        }
    }

    private fun forgotten(sql: Sql, memories: List<Memory>, sure: Boolean = false): Outcome {
        if (memories.size >= MANY_DELETED && !sure) {
            question = Question(memories.map { it.id }, clock.millis(), all = true)
            return Outcome.NeedsClarification("That deletes ${memories.size} memories for good:\n\n${memories.joinToString("\n") { "- ${it.text}" }}\n\nShall I go ahead?")
        }
        erase(sql, memories.map { it.id })
        val spoken = memories.map { spokenBack(it.text) }
        if (spoken.size <= CHOICES) return Outcome.Succeeded("I’ve forgotten that ${listed(spoken)}.")
        return Outcome.Succeeded("I’ve forgotten ${spoken.size} things: ${spoken.joinToString("; ")}.")
    }

    private fun aboutMe(sql: Sql): Outcome {
        val total = count(sql)
        if (total == 0L) return Outcome.Answered("I don’t remember anything about you yet. Tell me something, or say “remember that”.")
        val top = sql.read("$SELECT ORDER BY rank, updated DESC LIMIT $SPOKEN_ITEMS", row = ::memory)
        val more = total - top.size
        val rest = if (more > 0) " There ${if (more == 1L) "is 1 more" else "are $more more"} on the memory screen." else ""
        return Outcome.Answered("You told me that ${listed(top.map { spokenBack(it.text) })}.$rest")
    }

    private fun about(sql: Sql, asked: MemoryCommand.About): Outcome? {
        val hits = KeywordSearch(sql).find(asked.topic, FACT_FLOOR, SPOKEN_ITEMS)
        if (hits.isEmpty()) {
            // "What do you know about France?" is a question for the language model.
            if (!asked.onlyMemory && !Regex("\\b(?:my|our)\\b", RegexOption.IGNORE_CASE).containsMatchIn(asked.topic)) return null
            return Outcome.Answered("I don’t remember anything about ${spokenBack(asked.topic)}.")
        }
        return Outcome.Answered("You told me that ${listed(hits.map { spokenBack(it.text) })}.")
    }

    private suspend fun nearest(request: String, most: Int, wide: Boolean, own: Boolean): List<String> {
        val embedder = embedder ?: return emptyList()
        val wanted = asking.place(embedder, request) ?: return emptyList()
        val asked = Place(wanted)
        val near = places().mapValues { asked.closeness(Place(it.value)) }
        ahead = clearWinner(embedder, near)?.let { request to it }
        val enough = if (wide) embedder.near else if (own) embedder.likely else minOf(embedder.certain, farAhead(embedder, near.values))
        return near.entries.filter { it.value >= enough }.sortedByDescending { it.value }.take(most).map { it.key }
    }

    override suspend fun standsOut(request: String): String? = ahead?.takeIf { it.first == request }?.second

    /** The last request that one memory was by far the nearest to, and that memory. */
    @Volatile private var ahead: Pair<String, String>? = null

    private fun count(sql: Sql) = sql.read("SELECT count(*) FROM memories") { it.long(0) }.single()
    private fun byId(sql: Sql, id: String) = sql.read("$SELECT WHERE id = ?", id, row = ::memory).firstOrNull()
    private fun memory(row: SqlRow) = Memory(row.text(0), row.text(1), row.long(2), row.long(3))

    private companion object {
        const val SELECT = "SELECT id, text, created, updated FROM memories"

        /** What the owner can't have comes before anything else, and leaves room for one more. */
        const val MOST_CAREFUL = 4

        /** Such as the owner's name and a short form of it. */
        const val MOST_NAMES = 3
        const val RECALL_TOKENS = 400
        const val MAX_ITEMS = 5

        /** For "what do you know about my studies?", which one or two memories can't answer. */
        const val WIDE_ITEMS = 40
        const val WIDE_TOKENS = 1_500
        const val MAX_LENGTH = 300

        /** How much of a request a memory must account for. Tuned on the practice questions in the tests. */
        const val PERSONAL_FLOOR = 0.64
        const val FACT_FLOOR = 0.75

        /** For "forget": enough to delete without asking, and enough to ask about. */
        const val CERTAIN = 0.85
        const val MAYBE = 0.5
        const val SCREEN_FLOOR = 0.3
        const val SURE = 0.9

        const val CHOICES = 3
        const val AS_NEAR = 0.02
        const val MANY = 20
        const val SPOKEN_ITEMS = 5
        const val QUESTION_LASTS_MS = 2 * 60 * 1000L
    }
}

/** Whether [text] repeats a forgotten [memory]: two of its telling words, or its only one. */
fun repeats(text: String, memory: String): Boolean {
    val telling = terms(memory).toSet()
    val shared = terms(text).toSet().count { it in telling }
    return telling.isNotEmpty() && shared >= minOf(2, telling.size)
}

private fun listed(items: List<String>) = when (items.size) {
    0, 1 -> items.joinToString()
    2 -> if (items.any { " and " in it }) items.joinToString("; ") else items.joinToString(" and ")
    else -> items.dropLast(1).joinToString("; ") + "; and " + items.last()
}

internal fun json(text: String) = buildString {
    append('"')
    for (letter in text) when {
        letter == '"' || letter == '\\' -> append('\\').append(letter)
        letter == '\n' -> append("\\n")
        letter < ' ' -> append("\\u%04x".format(letter.code))
        else -> append(letter)
    }
    append('"')
}
