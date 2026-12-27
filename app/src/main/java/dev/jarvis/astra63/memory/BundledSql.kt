package dev.jarvis.astra63.memory

import android.content.Context
import androidx.sqlite.SQLiteStatement
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.learning.Library
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.memory.Sql
import dev.jarvis.astra63.core.memory.SqlRow
import dev.jarvis.astra63.core.notes.LinkedNotes
import java.io.File

/** Jarvis's memory in the folder that Android never backs up. The file opens on first use. */
internal fun openMemory(context: Context, onForgotten: (List<String>?) -> Unit) =
    LongTermMemory(open = { database(context, "memories.db") }, onForgotten = onForgotten)

/** The owner's notes, in a file of their own beside the memories. */
internal fun openNotes(context: Context, facts: suspend () -> List<Memory>, factPlaces: suspend () -> Map<String, ByteArray>) =
    LinkedNotes({ database(context, "notes.db") }, facts, factPlaces = factPlaces)

/** What Jarvis learned by itself, apart from anything about the owner. */
internal fun openLibrary(context: Context): Library {
    val folder = File(context.applicationContext.noBackupFilesDir, "learned")
    return Library({ database(context, "library.db", folder) }, { folder.deleteRecursively() })
}

private fun database(context: Context, name: String, folder: File = File(context.applicationContext.noBackupFilesDir, "memory")): Sql {
    check(folder.isDirectory || folder.mkdirs())
    return BundledSql(File(folder, name))
}

/** SQLite from the app itself, because the phone's own copy may lack FTS5. */
private class BundledSql(file: File) : Sql {
    private val connection = BundledSQLiteDriver().open(file.path)

    override fun run(statement: String, vararg arguments: Any?) {
        connection.prepare(statement).use {
            it.bind(arguments)
            while (it.step()) Unit
        }
    }

    override fun <T> read(query: String, vararg arguments: Any?, row: (SqlRow) -> T): List<T> =
        connection.prepare(query).use {
            it.bind(arguments)
            val current = Row(it)
            buildList { while (it.step()) add(row(current)) }
        }

    override fun close() = connection.close()

    private fun SQLiteStatement.bind(arguments: Array<out Any?>) = arguments.forEachIndexed { index, value ->
        when (value) {
            null -> bindNull(index + 1)
            is String -> bindText(index + 1, value)
            is Long -> bindLong(index + 1, value)
            is Int -> bindLong(index + 1, value.toLong())
            is ByteArray -> bindBlob(index + 1, value)
            else -> error("Unsupported argument")
        }
    }

    private class Row(private val statement: SQLiteStatement) : SqlRow {
        override fun text(column: Int) = statement.getText(column)
        override fun long(column: Int) = statement.getLong(column)
        override fun bytes(column: Int) = statement.getBlob(column)
    }
}
