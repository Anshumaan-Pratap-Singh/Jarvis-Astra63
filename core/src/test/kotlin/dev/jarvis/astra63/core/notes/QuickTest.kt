package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.Place
import dev.jarvis.astra63.core.memory.closeness
import dev.jarvis.astra63.core.memory.fold
import dev.jarvis.astra63.core.memory.phrases
import java.io.File
import kotlin.random.Random
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What makes thousands of notes quick must not change what is found. */
class QuickTest {
    private val chance = Random(3)
    private val file: File = File.createTempFile("quick", ".db").also { it.deleteOnExit() }

    @Test fun phrasesNeedWhatTheySay() {
        val tests = File("src/test").walkTopDown().filter { it.extension == "kt" || it.extension == "tsv" }
        val lines = tests.flatMap { it.readLines() }.map { fold(it.replace('"', ' ')) }.distinct().toList()
        // Every word of every pattern beside every other, for what nobody thought of.
        val words = phrases.flatMap { Regex("[a-z']+").findAll(it.pattern.pattern.replace("\\b", " ")).map { word -> word.value } }.distinct()
        val made = List(60_000) { List(4) { words.random(chance) }.joinToString(" ") }
        val rare = listOf("who is my brother into", "what does my sister do?", "the town hall is closed", "my father-in-law fishes", "my father in law fishes")
        val phrased = phrases.flatMap { phrase -> (rare + lines + made).filter { phrase.pattern.containsMatchIn(it) }.take(200).map { phrase to it } }
        assertEquals(emptyList<String>(), phrases.filter { phrase -> phrased.none { it.first === phrase } }.map { it.pattern.pattern })
        for ((phrase, text) in phrased) assertEquals(phrase.pattern.replace(text, phrase.meaning), phrase.replace(text))
    }

    @Test fun nearestStaysRightAsNotesComeAndGo() = runBlocking {
        fun place() = ByteArray(8) { chance.nextInt(-100, 100).toByte() }
        val places = LinkedHashMap((0 until 260).associate { "n$it" to place() })
        var nearest = Nearest(0.3)
        repeat(60) { round ->
            // As after a new start of the app.
            if (round % 5 == 0) nearest = Nearest(0.3, nearest.toKeep())
            when (round % 4) {
                0 -> places["new$round"] = place()
                1 -> places -= places.keys.random(chance)
                2 -> places[places.keys.random(chance)] = place()
            }
            val expected = places.flatMap { (id, own) ->
                places.filterKeys { it != id }.map { it.key to closeness(own, it.value) }.filter { it.second >= 0.3 }.sortedByDescending { it.second }.take(2).map { setOf(id, it.first) }
            }.toSet()
            assertEquals(expected, nearest.pairs(places.mapValues { Place(it.value) }).map { setOf(it.first, it.second) }.toSet())
        }
    }

    @Test fun findsWhatWasMistyped() = runBlocking {
        val said = listOf(
            "Photosynthesis turns light into sugar", "The allotment needs a new fence", "Chlorophyll needs magnesium", "Ideas for the conservatory roof",
            "Marathon training starts in January", "The orchestra plays Sibelius", "Restaurant near the harbour with good mussels", "Sourdough wants a warm kitchen",
        )
        val notes = LinkedNotes({ JdbcSql(file) }, { listOf(Memory("fact", "My brother collects typewriters", 0, 0)) })
        notes.restore(said.mapIndexed { index, text -> Note("$index", text, 0, 0) }, emptyList())
        for ((typed, id) in listOf(
            "photosynthsis" to "0", "alotment" to "1", "chlorophyl" to "2", "conservatroy" to "3", "marahton" to "4", "orchestar" to "5", "restaraunt" to "6", "sourdogh" to "7", "typewritters" to "fact",
        )) assertEquals(typed, listOf(id), notes.search(typed).map { it.id })
        // Nothing here is about these.
        for (typed in listOf("saxophone", "fennel", "marmalade", "house")) assertEquals(typed, emptyList<Any>(), notes.search(typed))
        notes.close()
    }

    @Test fun findsNewWordsAtOnceAndForgetsOldOnes() = runBlocking {
        val notes = LinkedNotes({ JdbcSql(file) })
        val id = notes.add("The saxophone is at the repair shop")
        notes.readAhead()
        assertEquals(1, notes.recall("Where is the saxophone?", emptyList()).size)
        notes.edit(id, "The trumpet is at the repair shop")
        assertEquals(emptyList<Note>(), notes.recall("Where is the saxophone?", emptyList()))
        assertEquals("The trumpet is at the repair shop", notes.recall("Where is the trumpet?", emptyList()).single().text)
        notes.delete(id)
        assertEquals(emptyList<Note>(), notes.recall("Where is the trumpet?", emptyList()))
        // A file that is opened again counts its changes from the start.
        val before = notes.changes()
        notes.close()
        assertTrue(notes.changes() > before)
        notes.close()
    }
}
