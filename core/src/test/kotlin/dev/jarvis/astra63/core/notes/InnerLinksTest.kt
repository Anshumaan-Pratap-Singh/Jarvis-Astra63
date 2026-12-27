package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.testClock
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class InnerLinksTest {
    private val file = File.createTempFile("inner", ".notes").also { it.delete() }
    private var facts = listOf(Memory("fact", "My sister is called Priya", 1, 1))
    private val notes = LinkedNotes({ JdbcSql(file) }, { facts }, testClock)
    private suspend fun links() = notes.map().links.map { (a, b) -> setOf(a, b) }.toSet()
    private suspend fun text(id: String) = notes.map().notes.single { it.id == id }.text

    @After fun tidyUp() = runBlocking {
        notes.close()
        file.delete()
        Unit
    }

    private fun note(text: String, id: String = text, fact: Boolean = false, at: Long = 0) = Note(id, text, at, at, fact = fact)

    @Test fun readsLinksAsWordsThatLeadSomewhere() {
        assertEquals(listOf(Run("see "), Run("Trip", link = "Trip"), Run(" and "), Run("her", bold = true, link = "My sister")), runs("see [[Trip]] and **[[My sister|her]]**"))
        for (text in listOf("a[1][2]", "[[ ]", "[[a\nb]]", "`[[code]]`".trim('`') + "]")) assertTrue(text, runs(text).all { it.link == null } || "code" in text)
        assertEquals("See Trip and her", withoutMarks("See [[Trip]] and [[Priya|her]]"))
        assertEquals("[[code]]", runs("`[[code]]`").single().text)
        assertNull(runs("`[[code]]`").single().link)
    }

    @Test fun namesNotesByTheirFirstLine() {
        assertEquals("Trip to Rome", linkName(note("# Trip to **Rome**\nPack")))
        assertEquals("a b c", linkName(note("a [[b]] #c\nmore")))
        assertTrue(linkName(note("word ".repeat(40))).length <= 80)
        val names = NoteNames(listOf(note("Trip", "old", at = 1), note("# trip.\nLater", "new", at = 2), note("Trip", "fact", fact = true)))
        assertEquals("old", names.find("TRIP#Packing")!!.id)
        assertEquals(listOf("Rome trip", "My Rome", "Jerome"), NoteNames(listOf(note("Jerome"), note("My Rome"), note("Rome trip"), note("Paris"))).like("rome"))
    }

    @Test fun aNameInBracketsIsALinkAndLeavesWithTheWords() = runBlocking {
        val rome = notes.add("# Rome\nIn May")
        val plan = notes.add("Plan for [[rome]] with [[My sister is called Priya|Priya]] and [[Oslo]]")
        assertEquals(setOf(setOf(rome, plan), setOf("fact", plan)), links())
        assertTrue("The owner made them", notes.map().made.isEmpty())
        val oslo = notes.add("# Oslo\nLater")
        assertTrue("A note that comes later is linked as well", setOf(oslo, plan) in links())
        notes.edit(plan, "Plan for [[Oslo]]")
        assertEquals(setOf(setOf(oslo, plan)), links())
        notes.unlink(oslo, plan)
        notes.edit(plan, "The plan for [[Oslo]]")
        assertTrue("What the owner undid stays undone", links().isEmpty())
        notes.link(rome, plan)
        notes.edit(plan, "The plan for [[Oslo]] and [[Rome]]")
        notes.edit(plan, "The plan for [[Oslo]]")
        assertEquals("Named back by nothing, but linked by hand", 1, links().size)
    }

    @Test fun aNewNameGoesIntoTheLinks() = runBlocking {
        val rome = notes.add("# Rome\nIn May")
        val plan = notes.add("[[Rome]] and [[rome#Food|eat]]")
        notes.edit(rome, "# Rome in May\nPack light")
        assertEquals("[[Rome in May]] and [[Rome in May#Food|eat]]", text(plan))
        assertEquals(setOf(setOf(rome, plan)), links())
        val asked = notes.add("Ask [[My sister is called Priya]]")
        val old = notes.map().notes.single { it.id == "fact" }
        facts = listOf(Memory("fact", "My sister is called Pia", 1, 2))
        notes.reworded(old, old.copy(text = "My sister is called Pia"))
        assertEquals("Ask [[My sister is called Pia]]", text(asked))
    }

    @Test fun filesHaveNoLinksAndALinkIsNoPassword() = runBlocking {
        notes.add("# Rome")
        notes.add("if [[ Rome ]] and [[Rome]]", "Script", NoteFile.TEXT)
        assertTrue(links().isEmpty())
        val exam = notes.add("[[Exam2026]]")
        assertEquals("[[Exam2026]]", text(exam))
        assertTrue(runCatching { notes.add("[[Tr0ub4dor&3xy]]") }.isFailure)
    }

    @Test fun findsWhereANameStandsWithoutALink() {
        val rome = note("# Rome\nIn May", "rome")
        val map = NoteMap(
            listOf(rome, note("Fly to rome in May", "a"), note("Romeo and Juliet", "b"), note("Only `Rome` and [[Rome]]", "c"), note("Rome again", "d")), listOf("rome" to "d"),
        )
        val found = map.mentionsOf(rome).single()
        assertEquals("a" to "Fly to rome in May", found.note.id to found.words)
        assertEquals("Fly to [[Rome|rome]] in May", linkedMention(found.note.text, "Rome"))
        assertEquals("[[Rome]] and Rome [[Rome]]", linkedMention("Rome and Rome", "Rome") + " [[Rome]]")
        assertTrue(map.mentionsOf(note("In")).isEmpty())
    }

    @Test fun offersNamesWhileALinkIsTyped() {
        assertEquals("Ro", Draft("Go to [[Ro").linking())
        assertEquals("", Draft("[[").linking())
        assertNull(Draft("[[Rome]] is").linking())
        assertNull(Draft("[").linking())
        assertEquals(Draft("Go to [[Rome]]", 14), Draft("Go to [[Ro").linkedTo("Rome"))
        assertEquals(Draft("[[Rome]] x", 8), Draft("[[Ro]] x", 4).linkedTo("Rome"))
        assertEquals(Draft("a [[", 4), Draft("a ").with(Format.Link))
        assertEquals(Draft("a [[b]]", 7), Draft("a b", 2, 3).with(Format.Link))
    }
}
