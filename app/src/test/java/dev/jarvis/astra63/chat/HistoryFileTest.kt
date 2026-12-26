package dev.jarvis.astra63.chat

import dev.jarvis.astra63.core.Source
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HistoryFileTest {
    @get:Rule val storage = TemporaryFolder()
    private val file get() = File(storage.root, "chat/history.json")
    private fun entry(id: Long, request: String = "Q$id", reply: String = "A$id “quoted”") =
        ChatEntry(id, request, reply, "Gemma", id, listOf(Source("Tea", "2026-11")))
    private fun open(limit: Int = 500) = HistoryFile(file, limit).also { it.load() }

    @Test fun keepsTheNewestEntriesAcrossRestarts() {
        val history = open(limit = 2)
        assertTrue(history.entries.value.isEmpty())
        for (id in 1L..3) history.add(entry(id))
        history.save()
        assertEquals(listOf(entry(2), entry(3)), open().entries.value)
    }

    @Test fun picturesAreSavedAndOldChatsStillLoad() {
        file.parentFile!!.mkdirs()
        file.writeText("""[{"id":1,"request":"Hi","reply":"Hello.","model":"Gemma","atMs":1,"sources":[],"usable":true}]""")
        val history = open()
        assertEquals(null, history.entries.value.single().picture)
        val drawn = entry(2).copy(picture = "title Sun\ncircle 0, 0, 2 yellow \"Sun\"")
        history.add(drawn)
        history.save()
        assertEquals(drawn, open().entries.value.last())
    }

    @Test fun forgettingReachesPictures() {
        val history = open()
        history.add(entry(1, "Draw my family", "Here it is.").copy(picture = "link \"My sister is called Priya\" -> \"Me\""))
        history.forget(listOf("My sister is called Priya"))
        assertTrue(open().entries.value.isEmpty())
    }

    @Test fun savingBeforeLoadingLosesNothing() {
        open().run { add(entry(1)); save() }
        HistoryFile(file).run { add(entry(2)); save() }
        assertEquals(listOf(entry(1), entry(2)), open().entries.value)
    }

    @Test fun damageStartsAfreshAndClearRemovesEveryCopy() {
        file.parentFile!!.mkdirs()
        file.writeText("{not json")
        val history = open()
        assertTrue(history.entries.value.isEmpty())
        history.add(entry(1))
        history.save()
        history.clear()
        assertEquals(0, file.parentFile!!.listFiles()!!.size)
    }

    @Test fun forgettingReachesTheChatAndTheModels() {
        file.parentFile!!.mkdirs()
        File("${file.path}.damaged").writeText("My sister is called Priya")
        val history = open()
        history.add(entry(1, "My sister is called Priya", "Lovely name."))
        history.add(entry(2, "What’s my sister’s name?", "Your sister is Priya."))
        history.add(entry(3, "Is Priya a common name?", "Quite common."))
        history.add(entry(4, "How tall is Everest?", "8,849 metres."))
        // Also before anything was read, as when the owner deletes a memory straight after opening the app.
        history.save()
        HistoryFile(file).forget(listOf("My sister is called Priya"))
        val left = open().entries.value
        assertEquals(listOf(3L, 4L), left.map { it.id })
        assertFalse(left.any { it.usable })
        assertFalse(file.parentFile!!.walk().any { it.isFile && "sister" in it.readText() })
    }

    @Test fun forgettingEverythingClearsTheChat() {
        val history = open()
        history.add(entry(1))
        history.save()
        history.forget(null)
        assertTrue(history.entries.value.isEmpty())
        assertEquals(1, history.timesForgotten)
        assertTrue(open().entries.value.isEmpty())
    }

    @Test fun tellsWhatIsLeftSoThatImagesGoWithTheChat() {
        val left = ArrayList<List<Long>>()
        val history = HistoryFile(file, limit = 2) { entries -> left += entries.map { it.id } }
        history.load()
        // Nothing is known before the chat was read, and then nothing may be deleted either.
        assertTrue(left.isEmpty())
        for (id in 1L..3) history.add(entry(id))
        history.save()
        history.forget(listOf("Q2"))
        history.clear()
        assertEquals(listOf(listOf(2L, 3L), left[1], emptyList()), left)
        assertFalse(2L in left[1])
    }
}
