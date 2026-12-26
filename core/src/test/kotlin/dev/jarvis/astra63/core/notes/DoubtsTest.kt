package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.testClock
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoubtsTest {
    private val file = File.createTempFile("doubts", ".notes").also { it.delete() }
    private val notes = LinkedNotes({ JdbcSql(file) }, clock = testClock)

    @After fun tidyUp() = runBlocking { notes.close(); file.delete(); Unit }

    private suspend fun shelf(name: String) = notes.map().shelves.single { it.name == name }
    private suspend fun where(id: String) = notes.map().let { map -> map.shelves.filter { id in it.members }.map { map.shelves.pathOf(it) }.toSet() }

    /** Two modules, and a note that Jarvis can't decide about. */
    private suspend fun undecided(text: String): String {
        val id = notes.add(text)
        val map = notes.map()
        notes.file(map.notes.single { it.id == id }, emptyList(), shelf("Education"), between = listOf(shelf("Macroeconomics"), shelf("Economic History")))
        return id
    }

    @Test fun asksOnceAndPutsItWhereTheOwnerSays() = runBlocking {
        for (name in listOf("Macroeconomics", "Economic History", "Statistics")) notes.command("add a module called $name")
        val gold = undecided("The gold standard fixed what money was worth")
        assertEquals(setOf("Education"), where(gold))
        assertEquals("Where should “The gold standard fixed what money was worth” go: Macroeconomics or Economic History? You can also say both or neither.", notes.doubt())
        assertNull("It is asked in the chat only once", notes.doubt())
        assertEquals("“The gold standard fixed what money was worth” is in Education › Economic History now.", notes.command("Economic history, please")!!.text)
        assertEquals(setOf("Education › Economic History"), where(gold))
        assertTrue(notes.map().undecided.isEmpty())
        // Afterwards the same words mean nothing special.
        assertNull(notes.command("Economic history"))

        val rates = undecided("Interest rates rose in 1979")
        val trade = undecided("Trade fell by two thirds after 1929")
        assertTrue(notes.command("Which notes aren't you sure about?")!!.let { it is Outcome.NeedsClarification && it.text.startsWith("There are 2 notes that could go in several places. Where should “Trade fell") })
        assertEquals(
            "“Trade fell by two thirds after 1929” is in Education › Macroeconomics and Education › Economic History now.\n\n" +
                "Where should “Interest rates rose in 1979” go: Macroeconomics or Economic History? You can also say both or neither.", notes.command("both")!!.text,
        )
        assertEquals(setOf("Education › Macroeconomics", "Education › Economic History"), where(trade))
        assertEquals("“Interest rates rose in 1979” is in Education, and I’ll leave it there.", notes.command("Neither")!!.text)
        assertEquals("There is nothing that I’m unsure about.", notes.command("what are you not sure about?")!!.text)
        // A new category has everything sorted again, but this has been answered.
        notes.file(notes.map().notes.single { it.id == rates }, emptyList(), shelf("Education"), between = listOf(shelf("Economic History"), shelf("Macroeconomics")))
        assertTrue(notes.map().undecided.isEmpty())
        notes.edit(rates, "Interest rates rose to 17% in 1979")
        assertTrue(notes.map().undecided.isEmpty())
    }

    @Test fun aDoubtGoesWhenItsReasonDoes() = runBlocking {
        for (name in listOf("Macroeconomics", "Economic History")) notes.command("add a module called $name")
        val gold = undecided("The gold standard fixed what money was worth")
        assertEquals(1, notes.map().doubts().size)
        notes.doubt()
        assertNull("Something else entirely", notes.command("What's the weather like?"))
        notes.putOn(gold, shelf("Economic History").id)
        assertTrue("Put there by hand", notes.map().undecided.isEmpty())
        val rates = undecided("Interest rates rose in 1979")
        notes.removeShelf(shelf("Macroeconomics").id)
        assertTrue("Only one is left", notes.map().undecided.isEmpty())
        notes.delete(rates)
        assertNull(notes.doubt())
    }

    @Test fun understandsTheAnswer() {
        val (micro, macro, history, stats) = listOf("Microeconomics", "Macroeconomics", "The Economic History of Britain", "Statistics").map { Shelf(it, it) }
        val all = listOf(micro, macro, history, stats)
        fun chosen(reply: String) = chosenShelves(reply, listOf(micro, macro, history), all)?.map { it.name }
        for (reply in listOf("Microeconomics", "Put it in microeconomics", "it's for my microeconomics module.", "Micro", "the first one", "It belongs in microeconomics, thanks", "Definitely micro")) assertEquals(reply, listOf("Microeconomics"), chosen(reply))
        assertEquals(listOf("The Economic History of Britain"), chosen("economic history"))
        assertEquals(listOf("The Economic History of Britain"), chosen("the last one"))
        assertEquals("Another one that is there", listOf("Statistics"), chosen("No, put it in Statistics"))
        assertEquals(listOf("Microeconomics", "Macroeconomics"), chosen("micro and macro"))
        assertEquals(3, chosen("all of them")!!.size)
        for (reply in listOf("neither", "None of them", "leave it", "skip it")) assertEquals(reply, emptyList<String>(), chosen(reply))
        for (reply in listOf("What is microeconomics?", "economics", "note that I like tea", "Tell me about statistics", "Who won the cup?")) assertNull(reply, chosen(reply))
    }
}
