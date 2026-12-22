package dev.jarvis.astra63.core.memory

/**
 * One SQLite connection with FTS5. Android and the tests each supply their own, so both run the same
 * schema and queries. Only one thread uses it at a time.
 *
 * Arguments are String, Long, Int, ByteArray or null.
 */
interface Sql : AutoCloseable {
    fun run(statement: String, vararg arguments: Any?)
    fun <T> read(query: String, vararg arguments: Any?, row: (SqlRow) -> T): List<T>
}

/** The current row. Columns count from 0. */
interface SqlRow {
    fun text(column: Int): String
    fun textOrNull(column: Int): String?
    fun long(column: Int): Long
    fun bytes(column: Int): ByteArray
}

internal fun <T> Sql.transaction(work: () -> T): T {
    run("BEGIN IMMEDIATE")
    try {
        return work().also { run("COMMIT") }
    } catch (error: Throwable) {
        try {
            run("ROLLBACK")
        } catch (rollback: Exception) {
            error.addSuppressed(rollback)
        }
        throw error
    }
}

/** Bump with a migration in [prepareSchema]. Exports carry it too, so a desktop app can read them. */
const val MEMORY_SCHEMA = 1

/** Returns false when a newer Jarvis wrote this database. */
internal fun Sql.prepareSchema(): Boolean {
    // Deleted text is overwritten, and never copied to temporary files on disk.
    run("PRAGMA secure_delete=ON")
    run("PRAGMA temp_store=MEMORY")
    run("PRAGMA foreign_keys=ON")
    val version = read("PRAGMA user_version") { it.long(0) }.single()
    if (version > MEMORY_SCHEMA) return false
    if (version == 0L) transaction {
        run(
            "CREATE TABLE memories(row INTEGER PRIMARY KEY, id TEXT NOT NULL UNIQUE, text TEXT NOT NULL, " +
                "slot TEXT, rank INTEGER NOT NULL, created INTEGER NOT NULL, updated INTEGER NOT NULL)",
        )
        run("CREATE INDEX memories_text ON memories(text COLLATE NOCASE)")
        run("CREATE INDEX memories_slot ON memories(slot)")
        run("CREATE INDEX memories_rank ON memories(rank, updated)")
        run("CREATE INDEX memories_updated ON memories(updated)")
        // Facts derived from a memory: who it names, and how they relate to the owner.
        run(
            "CREATE TABLE people(memory INTEGER NOT NULL REFERENCES memories(row) ON DELETE CASCADE, " +
                "name TEXT NOT NULL, term TEXT NOT NULL, relation TEXT, relation_term TEXT, sound TEXT NOT NULL)",
        )
        run("CREATE INDEX people_memory ON people(memory)")
        run("CREATE INDEX people_term ON people(term)")
        run("CREATE INDEX people_relation ON people(relation_term)")
        run("CREATE INDEX people_sound ON people(sound)")
        run(
            "CREATE TABLE vectors(memory INTEGER PRIMARY KEY REFERENCES memories(row) ON DELETE CASCADE, " +
                "model TEXT NOT NULL, vector BLOB NOT NULL)",
        )
        run("CREATE TABLE settings(name TEXT PRIMARY KEY, value TEXT NOT NULL)")
        run("CREATE VIRTUAL TABLE memory_index USING fts5(words, topics, sounds, tokenize='unicode61')")
        run("INSERT INTO memory_index(memory_index, rank) VALUES('secure-delete', 1)")
        // Every indexed word once. Scanning index_terms instead would read the whole index.
        run("CREATE TABLE lexicon(term TEXT PRIMARY KEY) WITHOUT ROWID")
        run("CREATE VIRTUAL TABLE index_terms USING fts5vocab(memory_index, col)")
        run("PRAGMA user_version=$MEMORY_SCHEMA")
    }
    return true
}
