package dev.jarvis.astra63.core.learning

import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.Source
import dev.jarvis.astra63.core.knowledge.Keywords
import dev.jarvis.astra63.core.knowledge.MAX_LABEL
import dev.jarvis.astra63.core.knowledge.chunks
import dev.jarvis.astra63.core.knowledge.inert
import dev.jarvis.astra63.core.knowledge.normalise
import dev.jarvis.astra63.core.knowledge.stem
import dev.jarvis.astra63.core.memory.Sql
import dev.jarvis.astra63.core.memory.SqlRow
import dev.jarvis.astra63.core.memory.repeats
import dev.jarvis.astra63.core.memory.transaction
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Clock
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/** A page that Jarvis read and saved. [learned] is when, in milliseconds. */
data class LearnedPage(val id: Long, val title: String, val site: String, val url: String, val learned: Long)

/** How much Jarvis has learned. [last] is when it last saved a page, or null if it never has. */
data class Progress(val pages: Int, val bytes: Long, val last: Long?)

/** What the learner should do next. */
internal sealed interface Task {
    /** Looks for pages about [query]. [near] asks for the neighbours of the page with that title instead. */
    data class Topic(val query: String, val depth: Int, val near: Long? = null) : Task

    /** Reads a page again, because it may have changed. */
    data class Refresh(val page: LearnedPage) : Task
}

/**
 * The pages that Jarvis saved from sites it trusts, in one SQLite file that can be searched without a connection, and
 * the topics it still wants to read about.
 *
 * Safe to call from any thread. Opens the file on first use.
 *
 * @param erase Deletes the file. Called only while it is closed.
 */
class Library(
    private val open: () -> Sql,
    private val erase: () -> Unit,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val lock = Mutex()
    private var database: Sql? = null

    /** The two best passages, from pages whose title fits the question. Usually there are none. */
    internal suspend fun find(topic: String): List<Passage> = use { sql ->
        val keywords = Keywords(topic)
        val content = keywords.words.indices.filter { keywords.isContent(it) && keywords.words[it] !in EMPTY }
        // Vague words match most of a large library, so they only help to choose.
        val exact = content.filter { keywords.weight(it) >= 1.0 }.ifEmpty { return@use emptyList() }
        val query = exact.map { keywords.words[it] }.distinct().joinToString(" OR ") { "\"$it\"" }
        val total = content.sumOf(keywords::weight)
        val found = sql.read(
            "SELECT rowid, title, text FROM passages WHERE passages MATCH ? ORDER BY bm25(passages, 4.0, 1.0) LIMIT 60", query,
        ) { Triple(it.long(0), it.text(1), it.text(2)) }
        val best = found.mapNotNull { (row, title, text) ->
            val inTitle = stems(title)
            val inText = stems(text)
            fun said(index: Int, where: Set<String>) = keywords.forms[index].any { it in where }
            if (exact.none { said(it, inTitle) }) return@mapNotNull null
            val covered = content.filter { said(it, inTitle) || said(it, inText) }.sumOf(keywords::weight) / total
            if (covered < COVERED || exact.size <= 2 && !exact.all { said(it, inTitle) || said(it, inText) }) return@mapNotNull null
            // The more of the title that was asked about, the likelier it is the right page.
            val fit = inTitle.count { stem -> content.any { stem in keywords.forms[it] } }.toDouble() / inTitle.size
            val opening = if (row % ROWS == 0L) 0.2 else 0.0
            val number = if (keywords.wantsNumber && text.none(Char::isDigit)) -0.3 else 0.0
            val measure = if (keywords.measure.any { it in inText }) 0.3 else 0.0
            val inPassage = content.filter { said(it, inText) }.sumOf(keywords::weight) / total
            Found(row, text, covered + fit + inPassage / 2 + opening + number + measure)
        }.sortedByDescending { it.score }
        val top = best.firstOrNull()?.score ?: return@use emptyList()
        best.takeWhile { it.score > top - NEARLY }.take(2).map { hit ->
            val page = sql.read("$SELECT WHERE id = ?", hit.row / ROWS, row = ::page).single()
            sql.run("UPDATE pages SET used = ? WHERE id = ?", clock.millis(), page.id)
            Passage(hit.text, Source(page.title, "${page.site}, learned ${date(page.learned)}", page.url))
        }
    }

    private class Found(val row: Long, val text: String, val score: Double)

    suspend fun progress(): Progress = use { sql ->
        val (pages, last) = sql.read("SELECT count(*), coalesce(max(learned), 0) FROM pages") { it.long(0).toInt() to it.long(1) }.single()
        Progress(pages, bytes(sql), last.takeIf { it > 0 })
    }

    /** The newest pages whose title holds [query]. */
    suspend fun pages(query: String, limit: Int): List<LearnedPage> = use { sql ->
        val typed = "%" + query.trim().replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%"
        sql.read("$SELECT WHERE title LIKE ? ESCAPE '\\' ORDER BY learned DESC, id DESC LIMIT ?", typed, limit, row = ::page)
    }

    /** Removes a page and never saves it again, unless everything is removed. */
    suspend fun remove(id: Long): Unit = use { sql ->
        sql.transaction {
            sql.run("INSERT OR IGNORE INTO unwanted(url) SELECT url FROM pages WHERE id = ?", id)
            drop(sql, id)
        }
        shrink(sql)
    }

    /** Removes every page and every topic. */
    suspend fun removeAll() = withContext(io) {
        lock.withLock {
            database?.close()
            database = null
            erase()
        }
    }

    /** Drops the topics that repeat what the owner asked Jarvis to forget, or every topic when [memories] is null. */
    suspend fun forget(memories: List<String>?): Unit = use { sql ->
        if (memories == null) sql.run("DELETE FROM topics WHERE depth = 0")
        else for (topic in sql.read("SELECT query FROM topics WHERE depth = 0") { it.text(0) }) {
            if (memories.any { repeats(topic, it) || repeats(it, topic) }) sql.run("DELETE FROM topics WHERE query = ?", topic)
        }
    }

    /** Adds something to read about. A [depth] of 0 means that the owner asked about it. */
    internal suspend fun want(query: String, depth: Int = 0): Unit = use { sql ->
        sql.run(
            "INSERT INTO topics(query, depth, asked) VALUES(?, ?, ?) " +
                "ON CONFLICT(query) DO UPDATE SET depth = min(depth, excluded.depth), asked = excluded.asked",
            query, depth, clock.millis(),
        )
    }

    /**
     * What the owner asked about comes first, then pages that are due to be read again, then what lies ever further
     * from the owner's topics. When the library is [full] only the first two happen.
     */
    internal suspend fun next(full: Boolean): Task? = use { sql ->
        fun topic(where: String) = sql.read("SELECT query, depth FROM topics WHERE done = 0 $where LIMIT 1") { Task.Topic(it.text(0), it.long(1).toInt()) }.singleOrNull()
        topic("AND depth = 0 ORDER BY asked DESC")?.let { return@use it }
        sql.read("$SELECT WHERE checked < ? ORDER BY checked LIMIT 1", clock.millis() - FRESH_MS, row = ::page).singleOrNull()?.let { return@use Task.Refresh(it) }
        if (full) return@use null
        val wide = sql.read("SELECT title, depth + 1, id FROM pages WHERE widened = 0 ORDER BY depth, used DESC, id LIMIT 1") {
            Task.Topic(it.text(0), it.long(1).toInt(), it.long(2))
        }.singleOrNull()
        val waiting = topic("ORDER BY depth, asked")
        if (waiting != null && (wide == null || waiting.depth <= wide.depth)) waiting else wide
    }

    internal suspend fun done(task: Task): Unit = use { sql ->
        when (task) {
            is Task.Topic -> if (task.near == null) sql.run("UPDATE topics SET done = 1 WHERE query = ?", task.query)
            else sql.run("UPDATE pages SET widened = 1 WHERE id = ?", task.near)
            is Task.Refresh -> sql.run("UPDATE pages SET checked = ? WHERE id = ?", clock.millis(), task.page.id)
        }
    }

    /** Whether the page is here, or was removed by the owner. */
    internal suspend fun knows(url: String): Boolean = use { sql ->
        sql.read("SELECT 1 FROM pages WHERE url = ? UNION ALL SELECT 1 FROM unwanted WHERE url = ?", url, url) { it.long(0) }.isNotEmpty()
    }

    /** Saves a page, or replaces the copy that is here. Returns false when it holds nothing to read. */
    internal suspend fun save(site: String, lead: Lead, paragraphs: List<String>, depth: Int): Boolean {
        val texts = chunks(paragraphs).map { it.text }.filter { it.isNotEmpty() }
        if (texts.isEmpty()) return false
        val title = inert(lead.title, MAX_LABEL)
        return use { sql ->
            val now = clock.millis()
            sql.transaction {
                val old = sql.read("SELECT id FROM pages WHERE url = ?", lead.url) { it.long(0) }.singleOrNull()
                if (old != null) {
                    sql.run("DELETE FROM passages WHERE rowid BETWEEN ? AND ?", old * ROWS, old * ROWS + ROWS - 1)
                    sql.run("UPDATE pages SET title = ?, learned = ?, checked = ? WHERE id = ?", title, now, now, old)
                } else {
                    sql.run("INSERT INTO pages(title, site, url, depth, learned, checked, used, widened) VALUES(?, ?, ?, ?, ?, ?, 0, 0)", title, site, lead.url, depth, now, now)
                }
                val id = old ?: sql.read("SELECT last_insert_rowid()") { it.long(0) }.single()
                texts.forEachIndexed { index, text -> sql.run("INSERT INTO passages(rowid, title, text) VALUES(?, ?, ?)", id * ROWS + index, title, text) }
            }
            true
        }
    }

    /** Whether the library takes more than [limit] bytes. */
    internal suspend fun isFull(limit: Long): Boolean = use { bytes(it) >= limit }

    /** Removes the pages furthest from the owner's topics that were never of use, until the rest fits in [limit] bytes. */
    internal suspend fun fit(limit: Long): Unit = use { sql ->
        while (bytes(sql) > limit) {
            val ids = sql.read("SELECT id FROM pages ORDER BY used > 0, depth DESC, used, learned LIMIT 5") { it.long(0) }.ifEmpty { break }
            sql.transaction { for (id in ids) drop(sql, id) }
            shrink(sql)
        }
    }

    private fun drop(sql: Sql, id: Long) {
        sql.run("DELETE FROM passages WHERE rowid BETWEEN ? AND ?", id * ROWS, id * ROWS + ROWS - 1)
        sql.run("DELETE FROM pages WHERE id = ?", id)
    }

    private fun shrink(sql: Sql) {
        // The index only marks what is deleted, until its parts are joined. This does a bounded piece of that work.
        sql.run("INSERT INTO passages(passages, rank) VALUES('merge', -500)")
        sql.run("PRAGMA incremental_vacuum")
    }

    private fun bytes(sql: Sql): Long {
        fun value(name: String) = sql.read("PRAGMA $name") { it.long(0) }.single()
        return (value("page_count") - value("freelist_count")) * value("page_size")
    }

    private fun stems(text: String) = normalise(text).split(' ').mapTo(HashSet(), ::stem)
    private fun page(row: SqlRow) = LearnedPage(row.long(0), row.text(1), row.text(2), row.text(3), row.long(4))
    private fun date(at: Long) = Instant.ofEpochMilli(at).atZone(clock.zone).format(DATE)

    private suspend fun <T> use(work: (Sql) -> T): T = withContext(io) {
        lock.withLock { work(database ?: open().also(::prepare).also { database = it }) }
    }

    private fun prepare(sql: Sql) {
        // Must come before the first table. It lets the file shrink when pages go.
        sql.run("PRAGMA auto_vacuum=INCREMENTAL")
        sql.run("PRAGMA temp_store=MEMORY")
        if (sql.read("PRAGMA user_version") { it.long(0) }.single() > 0) return
        sql.transaction {
            sql.run(
                "CREATE TABLE pages(id INTEGER PRIMARY KEY, title TEXT NOT NULL, site TEXT NOT NULL, url TEXT NOT NULL UNIQUE, depth INTEGER NOT NULL, " +
                    "learned INTEGER NOT NULL, checked INTEGER NOT NULL, used INTEGER NOT NULL, widened INTEGER NOT NULL)",
            )
            sql.run("CREATE INDEX pages_checked ON pages(checked)")
            sql.run("CREATE INDEX pages_learned ON pages(learned)")
            sql.run("CREATE INDEX pages_widened ON pages(widened, depth)")
            sql.run("CREATE TABLE topics(query TEXT PRIMARY KEY, depth INTEGER NOT NULL, asked INTEGER NOT NULL, done INTEGER NOT NULL DEFAULT 0)")
            sql.run("CREATE TABLE unwanted(url TEXT PRIMARY KEY)")
            sql.run("CREATE VIRTUAL TABLE passages USING fts5(title, text, tokenize='porter unicode61 remove_diacritics 2')")
            sql.run("PRAGMA user_version=1")
        }
    }

    private companion object {
        const val SELECT = "SELECT id, title, site, url, learned FROM pages"

        /** Each page owns this many row numbers, more than the passages that a page can have. */
        const val ROWS = 1_000L
        const val FRESH_MS = 30 * 24 * 60 * 60_000L
        const val COVERED = 0.7

        /** Words of measuring questions, such as "how far away", that no page has to repeat. */
        val EMPTY = setOf("away", "apart", "around", "roughly", "approximately")
        const val NEARLY = 0.5
        val DATE: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)
    }
}
