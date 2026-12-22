package dev.jarvis.astra63.core.memory

import java.io.File
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet

/** The app's schema and queries on the JVM's SQLite. */
internal class JdbcSql(file: File) : Sql {
    private val connection = DriverManager.getConnection("jdbc:sqlite:${file.path}")

    override fun run(statement: String, vararg arguments: Any?) {
        connection.prepareStatement(statement).use {
            it.bind(arguments)
            it.execute()
        }
    }

    override fun <T> read(query: String, vararg arguments: Any?, row: (SqlRow) -> T): List<T> =
        connection.prepareStatement(query).use { statement ->
            statement.bind(arguments)
            statement.executeQuery().use { results ->
                val current = Row(results)
                buildList { while (results.next()) add(row(current)) }
            }
        }

    override fun close() = connection.close()

    private fun PreparedStatement.bind(arguments: Array<out Any?>) = arguments.forEachIndexed { index, value ->
        when (value) {
            null -> setNull(index + 1, java.sql.Types.NULL)
            is String -> setString(index + 1, value)
            is Long -> setLong(index + 1, value)
            is Int -> setInt(index + 1, value)
            is ByteArray -> setBytes(index + 1, value)
            else -> error("Unsupported argument")
        }
    }

    private class Row(private val results: ResultSet) : SqlRow {
        override fun text(column: Int): String = results.getString(column + 1)
        override fun textOrNull(column: Int): String? = results.getString(column + 1)
        override fun long(column: Int) = results.getLong(column + 1)
        override fun bytes(column: Int): ByteArray = results.getBytes(column + 1)
    }
}
