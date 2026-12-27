package dev.jarvis.astra63.desktop

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class HomeTest {
    private val all = Files.createTempDirectory("home").toFile()
    private val old = File(all, "Jarvis")
    private val new = File(all, "Jarvis Data")

    private fun put(name: String) = File(old, name).run { parentFile.mkdirs(); writeText(name) }

    @Test fun `what is his moves out of the app's folder, and the app stays`() {
        listOf("Jarvis.exe", "app/Jarvis.cfg", "runtime/release", "settings.json", "models/one", "chat/history.json", "memory.db").forEach(::put)
        moveOut(old, new)
        assertEquals(setOf("settings.json", "models", "chat", "memory.db"), new.list()!!.toSet())
        assertEquals("models/one", File(new, "models/one").readText())
        assertEquals(setOf("Jarvis.exe", "app", "runtime"), old.list()!!.toSet())
    }

    @Test fun `a fresh app has nothing to move`() {
        put("app/Saraswati.cfg")
        moveOut(old, new)
        assertFalse(new.exists())
    }
}
