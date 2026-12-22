package dev.jarvis.astra63.chat

import dev.jarvis.astra63.core.Source
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class HistoryFileTest {
    @get:Rule val storage = TemporaryFolder()
    private val file get() = File(storage.root, "chat/history.json")
    private fun entry(id: Long) = ChatEntry(id, "Q$id", "A$id “quoted”", "Gemma", id, listOf(Source("Tea", "2026-11")))

    @Test fun keepsTheNewestEntriesAcrossRestarts() {
        assertTrue(HistoryFile(file).read().isEmpty())
        HistoryFile(file, limit = 2).write(listOf(entry(1), entry(2), entry(3)))
        assertEquals(listOf(entry(2), entry(3)), HistoryFile(file).read())
    }

    @Test fun damageStartsAfreshAndClearRemovesEveryCopy() {
        file.parentFile!!.mkdirs()
        file.writeText("{not json")
        assertTrue(HistoryFile(file).read().isEmpty())
        HistoryFile(file).write(listOf(entry(1)))
        HistoryFile(file).clear()
        assertEquals(0, file.parentFile!!.listFiles()!!.size)
    }
}
