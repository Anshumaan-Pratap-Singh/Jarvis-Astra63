package dev.jarvis.astra63.look

import com.google.gson.JsonParser
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import org.junit.Assert.assertEquals
import org.junit.Test

class MemoryStageTest {
    private val map = NoteMap(
        listOf(Note("a", "Maya lives in Leeds", 1, 1), Note("b", "Maya likes tea", 2, 2), Note("c", "Essay on prices", 3, 3), Note("d", "Loose", 4, 4)),
        links = listOf("a" to "b"), related = listOf("a" to "b", "c" to "d"),
        shelves = listOf(Shelf("m", "Maya", "p", members = listOf("a", "b")), Shelf("p", "People"), Shelf("e", "Empty"), Shelf("j", "Projects", members = listOf("c"))),
    )

    @Test fun givesEachMemoryTheColourOfItsCategory() {
        val sent = JsonParser.parseString(memoryJson(map)).asJsonObject
        assertEquals(listOf("#ff4f98", "#ff4f98", "#33bdff", "#93a5c4"), sent["nodes"].asJsonArray.map { it.asJsonObject["tone"].asString })
        assertEquals("[[\"a\",\"b\"],[\"c\",\"d\"]]", sent["near"].toString())
    }

    @Test fun showsOnlyCategoriesThatHoldSomething() {
        assertEquals(mapOf("People" to setOf("a", "b"), "Projects" to setOf("c")), map.tissues().associate { it.shelf.name to it.members })
    }

    @Test fun endsWhereCategoriesLieInsideEachOther() {
        val round = map.copy(shelves = listOf(Shelf("x", "X", "y", members = listOf("a")), Shelf("y", "Y", "x")))
        assertEquals(emptyMap<String, Any>(), round.tones())
        assertEquals(emptyList<Tissue>(), round.tissues())
    }
}
