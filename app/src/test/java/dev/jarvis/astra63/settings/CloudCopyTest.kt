package dev.jarvis.astra63.settings

import dev.jarvis.astra63.chat.ChatEntry
import dev.jarvis.astra63.chat.HistoryFile
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.PartFailure
import java.io.File
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CloudCopyTest {
    @get:Rule val folder = TemporaryFolder()

    /** One installation, with a folder that Android backs up and one that it doesn't. */
    private inner class Phone(name: String) {
        val root: File = folder.newFolder(name)
        val place = File(root, "files/cloud")
        val pictures = File(root, "files/notes").also { it.mkdirs() }
        val history = HistoryFile(File(root, "chat"))
        val memories = ArrayList<Memory>()
        var notes = NoteMap()
        var server: String? = null
        var fails = false
        private val backup = Backup(
            history, { memories.toList() }, { new -> new.count { memory -> memories.none { it.id == memory.id } && memories.add(memory) } },
            { notes }, { new, links, made -> new.count { it !in notes.notes }.also { notes = NoteMap(new, links, made = made) } },
        )
        val cloud = open()

        fun open() = CloudCopy(
            place, File(root, "own/mine"), backup, { pictures.listFiles().orEmpty().toList() }, { name, content -> File(pictures, name).outputStream().use { content.copyTo(it) } },
            { server }, { if (fails) throw PartFailure("No") else server = it }, { listOf(memories.toList(), notes, server, pictures.list().orEmpty().toList()) }, mostBytes = 5_000,
        )

        /** What Android does: only this folder goes to the next phone. */
        fun restoredFrom(old: Phone) = apply { if (old.place.exists()) old.place.copyRecursively(place) }
    }

    private val tea = Memory("a", "Likes tea", 1, 2)
    private val milk = Note("n", "Buy milk", 3, 4)

    @Test fun comesBackInANewInstallation() = runBlocking {
        val old = Phone("old")
        old.history.add(ChatEntry(1, "A private question", "Answer", "Gemma", 1))
        old.memories += tea
        old.notes = NoteMap(listOf(milk))
        old.server = "the key"
        File(old.pictures, "n.jpg").writeText("picture")
        old.cloud.keep()
        assertNull("Nothing came back here", old.cloud.news())
        assertFalse("private question" in ZipFile(File(old.place, "memories.jarvis")).use { zip -> zip.getInputStream(zip.entries().nextElement()).reader().readText() })

        val new = Phone("new").restoredFrom(old)
        assertTrue("are back" in new.cloud.news().orEmpty())
        assertNull(new.cloud.news())
        assertEquals(listOf(tea), new.memories.toList())
        assertEquals(listOf(milk), new.notes.notes)
        assertEquals("the key", new.server)
        assertEquals("picture", File(new.pictures, "n.jpg").readText())

        // What is forgotten afterwards leaves the copy, and doesn't come back when Jarvis starts again.
        new.memories.clear()
        new.cloud.keep()
        assertNull(new.open().news())
        assertEquals(emptyList<Memory>(), new.memories.toList())
        val third = Phone("third").restoredFrom(new).also { it.cloud.comeBack() }
        assertEquals(emptyList<Memory>(), third.memories.toList())
    }

    @Test fun anEmptyInstallationKeepsNothing() = runBlocking {
        val phone = Phone("empty")
        phone.cloud.keep()
        assertFalse(phone.place.exists())
        phone.memories += tea
        phone.cloud.keep()
        assertTrue(phone.place.exists())
        phone.memories.clear()
        phone.cloud.keep()
        assertEquals(emptyList<Memory>(), Phone("next").restoredFrom(phone).also { it.cloud.comeBack() }.memories.toList())
    }

    @Test fun triesAgainUntilTheServersKeyIsStored() = runBlocking {
        val old = Phone("before").also { it.memories += tea; it.server = "the key" }
        old.cloud.keep()
        val new = Phone("after").restoredFrom(old)
        new.fails = true
        repeat(2) {
            try {
                new.cloud.keep()
                throw AssertionError("It must not replace the copy yet")
            } catch (_: PartFailure) {
            }
        }
        assertEquals("the key", File(new.place, "server.json").readText())
        new.fails = false
        new.cloud.keep()
        assertEquals("the key", new.server)
        assertEquals(1, new.memories.size)
    }

    @Test fun aBrokenCopyDoesNotStopAnything() = runBlocking {
        val phone = Phone("broken")
        phone.place.mkdirs()
        File(phone.place, "memories.jarvis").writeText("PK nonsense")
        File(phone.place, "server.json").writeText("the key")
        assertTrue("fetching" in phone.cloud.news().orEmpty())
        assertEquals("the key", phone.server)
        phone.memories += tea
        phone.cloud.keep()
        assertEquals(listOf(tea), Phone("mended").restoredFrom(phone).also { it.cloud.comeBack() }.memories.toList())
    }

    @Test fun keepsTheNewestFilesThatFit() = runBlocking {
        val phone = Phone("full").also { it.memories += tea }
        for ((i, name) in listOf("old", "middle", "new").withIndex()) File(phone.pictures, "$name.pdf").apply { writeText("x".repeat(2_000)); setLastModified(1_000_000L * (i + 1)) }
        phone.cloud.keep()
        assertEquals(setOf("middle.pdf", "new.pdf"), File(phone.place, "files").list().orEmpty().toSet())
        File(phone.pictures, "new.pdf").delete()
        phone.cloud.keep()
        assertEquals(setOf("middle.pdf", "old.pdf"), File(phone.place, "files").list().orEmpty().toSet())
    }
}
