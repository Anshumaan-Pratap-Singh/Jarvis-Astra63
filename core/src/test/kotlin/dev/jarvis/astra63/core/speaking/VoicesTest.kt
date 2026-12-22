package dev.jarvis.astra63.core.speaking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoicesTest {
    @Test fun `every file is pinned`() {
        assertEquals(145_295_768L, VoiceModels.totalBytes)
        assertEquals(VoiceModels.files.size, VoiceModels.files.map { it.sha256 }.toSet().size)
        for (file in VoiceModels.files) {
            assertTrue(file.name, Regex("/[0-9a-f]{40}/").containsMatchIn(file.url))
            assertTrue(file.name, file.url.endsWith("/" + file.name))
        }
    }

    @Test fun `only Jarvis needs no download, and stands in for a voice that is gone`() {
        assertEquals(listOf(Speaker.Jarvis), Speaker.entries.filter { it.id == null })
        assertEquals(Speaker.entries.size, Speaker.entries.map { it.id }.toSet().size)
        assertEquals(Speaker.Clara, Speaker.named("Clara"))
        assertEquals(Speaker.Jarvis, Speaker.named("George"))
        assertEquals(Speaker.Jarvis, Speaker.named(null))
    }
}
