package dev.jarvis.astra63.desktop

import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StartTest {
    private val folder = Files.createTempDirectory("start").toFile()
    private fun start(version: String = "1") = Start(folder, version)

    @Test fun `each start that dies does without one more thing`() {
        assertEquals(0, start().careful)
        assertEquals(1, start().careful)
        assertEquals(2, start().careful)
        assertEquals(2, start().careful)
    }

    @Test fun `what worked is kept, and a new version tries everything again`() {
        start()
        start().opened()
        val next = start()
        assertEquals(1, next.careful)
        assertFalse(next.died)
        assertEquals(0, start("2").careful)
        assertTrue(start("2").died)
    }

    @Test fun `a good start stays as it is`() {
        start().opened()
        val next = start()
        assertEquals(0, next.careful)
        assertFalse(next.died)
    }

    @Test fun `Java's own report is found while it is new`() {
        assertNull(crashReport(listOf(folder)))
        File(folder, "hs_err_pid1.log").writeText("# A fatal error\n\n# Problematic frame:\n# C  [some.dll]\n")
        assertEquals("# A fatal error\n# Problematic frame:\n# C  [some.dll]", crashReport(listOf(folder, folder)))
        assertNull(crashReport(listOf(folder), now = System.currentTimeMillis() + 2 * 24 * 60 * 60 * 1000L))
    }
}
