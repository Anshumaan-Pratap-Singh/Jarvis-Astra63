package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.Topic
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.memory.Embedder
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.memory.testClock
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Places each text by the subjects it mentions, so "banker" and "money" are close and share no word. */
private object BySubject : Embedder {
    override val id = "subjects"
    private val subjects = listOf("money|inflation|bank|prices|deposit", "drums|band|concert|cymbals", "cat|vet|kitten", "sail|boat|sea")
    override suspend fun embed(text: String, isQuestion: Boolean): FloatArray {
        val found = FloatArray(subjects.size + 1) { if (it < subjects.size && Regex(subjects[it]).containsMatchIn(text.lowercase())) 1f else 0f }
        if (!isQuestion && found.all { it == 0f }) found[subjects.size] = 1f
        return found
    }
}

class OrganiserTest {
    private val file = File.createTempFile("organiser", ".notes").also { it.delete() }
    private val facts = File.createTempFile("organiser", ".facts").also { it.delete() }
    private val memory = LongTermMemory({ JdbcSql(facts) }, testClock).also { it.embedder = BySubject }
    private var notes = open()
    private fun open() = LinkedNotes({ JdbcSql(file) }, { memory.search("", Int.MAX_VALUE) }, testClock, factPlaces = memory::places).also { it.embedder = BySubject }

    /** Joins what mentions the same subject, and rambles on after its first line, like LFM3. */
    private val brain = object : Brain {
        val asked = mutableListOf<Prompt>()
        override suspend fun awaitReady() = Unit
        override suspend fun prepare(system: String, history: List<Exchange>) = Unit
        override fun reply(prompt: Prompt): Flow<String> = flow {
            asked += prompt
            val lines = prompt.message.lines()
            emit(
                when {
                    "belong together" in prompt.system -> if (runBlocking { BySubject.embed(lines[0], false).contentEquals(BySubject.embed(lines[1], false)) }) "Shared things" else "None"
                    "title" in prompt.system -> "\"Drums and money\"."
                    else -> "You keep things about this. The total is 987654."
                } + "\nWait, let me reconsider.",
            )
        }
    }
    private val organiser = Organiser(brain, memory, notes)

    private suspend fun links() = notes.map().let { map -> map.links.map { (a, b) -> setOf(map.notes.single { it.id == a }.text, map.notes.single { it.id == b }.text) }.toSet() }

    @After fun tidyUp() = runBlocking {
        notes.close()
        memory.close()
        file.delete()
        facts.delete()
        Unit
    }

    @Test fun linksAndGroupsByItselfAndNeverRemakesALinkThatWasUndone() = runBlocking {
        notes.add("The band plays on Friday")
        notes.add("New cymbals cost too much")
        notes.add("Owen's concert is in June")
        memory.command("Remember that I play the drums")
        notes.add("The cat hates the vet")
        assertTrue(organiser.work() > 5)
        val map = notes.map()
        assertEquals(6, map.links.size)
        assertEquals(map.links.toSet(), map.made)
        val topic = map.topics.single()
        assertEquals("Drums and money", topic.name)
        assertEquals("A made-up number takes its sentence along", "You keep things about this.", topic.summary)
        assertEquals(4, topic.members.size)
        assertTrue("A summary is no node", map.notes.none { it.text == topic.summary })
        val calls = brain.asked.size
        assertEquals(0, organiser.work())
        assertEquals("Nothing is asked twice", calls, brain.asked.size)

        val (first, second) = map.links.first()
        notes.unlink(first, second)
        notes.edit(map.notes.first { it.id in setOf(first, second) && !it.fact }.id, "The band plays on Saturday")
        organiser.work()
        assertFalse(notes.map().links.any { it.toList().toSet() == setOf(first, second) })
        notes.link(first, second)
        assertTrue(notes.map().links.any { it.toList().toSet() == setOf(first, second) })
        assertEquals("The owner's own link", 5, notes.map().made.size)
    }

    @Test fun aSummaryGoesWithWhatItWasWrittenFrom() = runBlocking {
        for (text in listOf("The band plays on Friday", "New cymbals cost too much", "Owen's concert is in June")) notes.add(text)
        memory.command("Remember that Quentin lent me the drums")
        organiser.work()
        assertEquals(1, notes.map().topics.size)
        memory.delete(memory.search("Quentin").single().id)
        val left = notes.map().topics.single()
        assertEquals("The topic stays with the rest", 3, left.members.size)
        assertEquals("", left.summary)
        assertEquals("Nothing that is left mentions money", "Related notes", left.name)
        notes.tidyUp()
        assertEquals(left, notes.map().topics.single())
        organiser.work()
        val again = notes.map().topics.single()
        assertEquals(left.id to 3, again.id to again.members.size)
        assertEquals("Drums and money", again.name)
        assertTrue(again.summary.isNotEmpty())
        assertEquals("And then it is settled", 0, organiser.work())
        notes.edit(notes.map().notes.first().id, "The band broke up")
        assertEquals("", notes.map().topics.single().summary)
        organiser.work()
        notes.add("Drums need tuning")
        organiser.work()
        assertEquals(4, notes.map().topics.single().members.size)
        notes.close()
        val saved = file.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("Friday" in saved)
    }

    @Test fun aTopicKeepsItsNameWhileTheRestStillHasItsWordsAndGoesWhenTooLittleIsLeft() = runBlocking {
        val ids = listOf("The drums need money", "The band plays on Friday", "Owen's concert is in June", "New cymbals cost too much").map { notes.add(it) }
        notes.group(listOf(Topic("t", "Drums and money", "The band plays on Friday.", ids)))
        notes.delete(ids[1])
        assertEquals(Topic("t", "Drums and money", "", ids - ids[1]), notes.map().topics.single())
        notes.delete(ids[2])
        assertTrue(notes.map().topics.isEmpty())
    }

    @Test fun findsNotesByMeaningAndOnlyTheRightPartOfAFile() = runBlocking {
        val filler = "Clouds drift over quiet hills while people walk home. ".repeat(12)
        val id = notes.add("$filler\n\nInflation is a rise in what things cost.\n\n$filler\n\nCard 4111 1111 1111 1111\n\n$filler", "Economics lecture 3", NoteFile.PDF)
        notes.add("Sailing lessons start in May")
        memory.catchUp()
        notes.catchUp()
        val found = notes.recall("Why is my money worth less?", emptyList()).single()
        assertEquals(id, found.id)
        assertTrue(found.text, "Inflation is a rise" in found.text && found.text.length <= 450)
        assertTrue(notes.recall("What's the capital of Peru?", emptyList()).isEmpty())
        val kept = notes.map().notes.single { it.id == id }
        assertEquals(NoteFile.PDF, kept.file)
        assertFalse("4111" in kept.text)
        assertTrue(notes.recall("Summarise my notes on money", emptyList(), wide = true).single { it.id == id }.text.length > 1_500)
        assertTrue("“Economics lecture 3" in notes.command("Find my notes about inflation")!!.text)
        notes.delete(id)
        assertTrue(notes.recall("Why is my money worth less?", emptyList()).isEmpty())
    }

    @Test fun opensNotesFromBeforeThisRelease() = runBlocking {
        val old = JdbcSql(file)
        old.run("CREATE TABLE notes(row INTEGER PRIMARY KEY, id TEXT NOT NULL UNIQUE, text TEXT NOT NULL, by_jarvis INTEGER NOT NULL, created INTEGER NOT NULL, updated INTEGER NOT NULL, source TEXT)")
        old.run("CREATE TABLE links(first TEXT NOT NULL, second TEXT NOT NULL, created INTEGER NOT NULL, PRIMARY KEY(first, second), CHECK(first < second)) WITHOUT ROWID")
        old.run("INSERT INTO notes VALUES(1, 'a', 'The band plays on Friday', 0, 1, 1, NULL), (2, 'b', 'New cymbals', 0, 2, 2, 'Claude')")
        old.run("INSERT INTO links VALUES('a', 'b', 3)")
        old.run("PRAGMA user_version=2")
        old.close()
        val map = notes.map()
        assertEquals(listOf(null, "Claude"), map.notes.map { it.from })
        assertEquals(listOf("a" to "b"), map.links)
        assertTrue("The owner made it", map.made.isEmpty())
    }

    @Test fun splitsWhatOneLinkHoldsTogether() {
        fun ring(name: String) = (0 until 9).map { "$name$it" }
        fun full(ids: List<String>) = ids.flatMapIndexed { i, a -> ids.drop(i + 1).map { a to it } }
        val groups = groupsIn(ring("a") + ring("b") + listOf("c", "d"), full(ring("a")) + full(ring("b")) + listOf("a0" to "b0", "c" to "d"))
        assertEquals(listOf(ring("a"), ring("b")), groups)
        assertNotNull(groupsIn(emptyList(), emptyList()))
    }

    @Test fun readsTagsButNotFromFiles() = runBlocking {
        notes.add("Read chapter four #Revision #a-level, not C# or page#2")
        notes.add("#include <stdio.h>", "Code", NoteFile.TEXT)
        assertEquals(listOf(listOf("revision", "a-level"), emptyList()), notes.map().notes.map(::tagsOf))
    }
}
