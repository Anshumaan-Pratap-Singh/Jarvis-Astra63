package dev.jarvis.astra63.settings

import dev.jarvis.astra63.chat.ChatEntry
import dev.jarvis.astra63.chat.HistoryFile
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Source
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class BackupTest {
    @get:Rule val folder = TemporaryFolder()

    private class Phone(file: File, vararg remembered: Memory) {
        val history = HistoryFile(file)
        val memories = remembered.toMutableList()
        var notes = NoteMap()
        val backup = Backup(
            history, { memories }, { new -> new.count { memory -> memories.none { it.id == memory.id } && memories.add(memory) } },
            { notes }, { new, links, made -> new.count { it !in notes.notes }.also { notes = NoteMap(new, links, made = made) } },
        )
    }

    private val tea = Memory("a", "Likes tea", 1, 2)
    private fun entry(id: Long) = ChatEntry(id, "Question $id", "Answer $id", "Gemma", id, listOf(Source("Moon", "Wikipedia")), picture = "circle 0, 0, 1")

    @Test fun movesEverythingToANewPhone() = runBlocking {
        val old = Phone(folder.newFile("old").also { it.delete() }, tea)
        old.history.add(entry(1))
        old.history.add(entry(3))
        val note = Note("n", "Buy tea", 3, 4, title = "Shopping", file = NoteFile.PICTURE)
        old.notes = NoteMap(listOf(note, Note("a", "Likes tea", 1, 2, fact = true)), listOf("a" to "n"), made = setOf("a" to "n"))
        val file = old.backup.text()

        val saved = File(folder.root, "new")
        val new = Phone(saved)
        new.history.add(entry(2))
        assertEquals("Restored 1 memory, 1 note and 2 messages from the chat.", new.backup.restore(file))
        assertEquals(listOf(entry(1), entry(2), entry(3)), new.history.entries.value)
        assertEquals(listOf(tea), new.memories.toList())
        assertEquals(NoteMap(listOf(note), listOf("a" to "n"), made = setOf("a" to "n")), new.notes)
        // It is on the disk, not only on the screen.
        assertEquals(3, HistoryFile(saved).also { it.load() }.entries.value.size)
        assertEquals("Everything in that backup is already here.", new.backup.restore(file))
    }

    @Test fun refusesOtherFilesAndSkipsBrokenEntries() {
        val phone = Phone(File(folder.root, "chat"))
        fun why(text: String) = assertThrows(PartFailure::class.java) { runBlocking { phone.backup.restore(text) } }.message.orEmpty()
        for (other in listOf("", "hello", "[1]", "{\"memories\":[]}", "null", "\u0000\u0001")) assertTrue(other, "isn’t a Saraswati backup" in why(other))
        assertTrue("newer version" in why("""{"kind":"jarvis-backup","schema":9}"""))
        val broken = """{"kind":"jarvis-backup","schema":1,"notes":[{"x":1}],"chat":[null,{"id":4},{"id":5,"request":"Hi","reply":"Hello"}],"memories":[{"text":"x"},null]}"""
        assertEquals("Restored 0 memories and 1 message from the chat.", runBlocking { phone.backup.restore(broken) })
        assertEquals(emptyList<Source>(), phone.history.entries.value.single().sources)
    }
}
