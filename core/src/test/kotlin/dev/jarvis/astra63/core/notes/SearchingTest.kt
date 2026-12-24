package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.memory.Embedder
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.LongTermMemory
import java.io.File
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Eighty made-up notes, 65 questions in other words, 15 typed searches and 40 questions that no note answers. Where they
 * lie in meaning was worked out once by the real model, EmbeddingGemma 2, and is kept in the last column.
 */
class SearchingTest {
    private class Line(val kind: String, val wanted: String?, val text: String, val place: FloatArray)

    private val lines = checkNotNull(javaClass.getResource("/searching.tsv")).readText().trim().lines().map { line ->
        val parts = line.split('\t')
        Line(parts[0], parts[1].takeIf { parts.size == 4 }, parts[parts.size - 2], Base64.getDecoder().decode(parts.last()).map { it.toFloat() }.toFloatArray())
    }
    private val places = lines.associate { it.text to it.place }

    private val embedder = object : Embedder {
        override val id = "kept"
        override suspend fun embed(text: String, isQuestion: Boolean) = checkNotNull(places[text]) { text }
    }

    @Test fun findsNotesInOtherWords() = runBlocking {
        val notes = LinkedNotes({ JdbcSql(File.createTempFile("searching", ".db").also { it.deleteOnExit() }) })
        notes.restore(lines.filter { it.kind[0] == 'n' }.map { Note(it.kind, it.text, 0, 0) }, emptyList())
        notes.embedder = embedder
        notes.catchUp()
        suspend fun ask(kind: String, search: suspend (String) -> List<Note>) = lines.filter { it.kind == kind }.map { asked -> asked to search(asked.text).map { it.id } }
        fun report(name: String, results: List<Pair<Line, List<String>>>, right: (Line, List<String>) -> Boolean): Double {
            val wrong = results.filterNot { (asked, found) -> right(asked, found) }
            println("$name ${results.size - wrong.size} of ${results.size}, ${results.sumOf { it.second.size }} read" + wrong.joinToString("") { "\n    ${it.first.text} ${it.second}" })
            return 1 - wrong.size.toDouble() / results.size
        }
        val answers = report("answers", ask("q") { notes.recall(it, emptyList()) }) { asked, found -> asked.wanted in found }
        val first = report("first", ask("q") { notes.recall(it, emptyList()) }) { asked, found -> asked.wanted == found.firstOrNull() }
        val typed = report("typed", ask("k") { notes.search(it) }) { asked, found -> asked.wanted == found.firstOrNull() }
        val typedQuestion = report("typed questions", ask("q") { notes.search(it) }) { asked, found -> asked.wanted == found.firstOrNull() }
        val none = report("none", ask("x") { notes.recall(it, emptyList()) }) { _, found -> found.isEmpty() }
        val later = report("answers later", ask("r") { notes.recall(it, emptyList()) }) { asked, found -> asked.wanted in found }
        val laterTyped = report("typed later", ask("r") { notes.search(it) }) { asked, found -> asked.wanted == found.firstOrNull() }
        val noneLater = report("none later", ask("y") { notes.recall(it, emptyList()) }) { _, found -> found.isEmpty() }
        assertTrue("$answers, $first", answers >= 0.95 && first >= 0.9)
        assertTrue("$typed, $typedQuestion, $laterTyped", typed == 1.0 && typedQuestion >= 0.9 && laterTyped >= 0.9)
        // The limits were set before these were asked for the first time.
        assertTrue("$later", later >= 0.7)
        assertTrue("$none, $noneLater", none >= 0.95 && noneLater == 1.0)
        notes.close()
    }

    /** The same as things that Jarvis was told to remember. */
    @Test fun findsMemoriesInOtherWords(): Unit = runBlocking {
        val memory = LongTermMemory({ JdbcSql(File.createTempFile("searching", ".db").also { it.deleteOnExit() }) })
        memory.restore(lines.filter { it.kind[0] == 'n' }.map { Memory(it.kind, it.text, 0, 0) })
        memory.embedder = embedder
        memory.catchUp()
        for (kind in listOf("q", "r", "x", "y")) {
            val results = lines.filter { it.kind == kind }.map { asked -> asked to memory.recall(asked.text).map { it.id } }
            println("$kind found ${results.count { it.first.wanted in it.second }} of ${results.size}, with something ${results.count { it.second.isNotEmpty() }}, read ${results.sumOf { it.second.size }}")
            println(results.filter { (asked, found) -> if (asked.wanted == null) found.isNotEmpty() else asked.wanted !in found }.joinToString("\n") { "    ${it.first.text} ${it.second}" })
            if (kind in "qr") assertTrue(kind, results.count { it.first.wanted in it.second } >= if (kind == "q") 43 else 14)
            else assertTrue(kind, results.count { it.second.isNotEmpty() } <= 1)
        }
        memory.close()
    }
}
