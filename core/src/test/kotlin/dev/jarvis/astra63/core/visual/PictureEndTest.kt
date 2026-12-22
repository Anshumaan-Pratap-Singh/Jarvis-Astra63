package dev.jarvis.astra63.core.visual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureEndTest {
    private fun kept(text: String, size: Int = 7): String {
        val end = PictureEnd()
        return text.chunked(size).joinToString("") { end.filter(it) }
    }

    @Test fun leavesAPictureAlone() {
        val picture = "say Four dots.\n\ncircle 1, 0, 1\ncircle 2, 0, 1\ncircle 1, 0, 1\ncircle 1, 0, 1\nring 0, 0, 3"
        for (size in listOf(1, 7, 500)) assertEquals(picture, kept(picture, size))
    }

    @Test fun stopsALoop() {
        val line = "circle 1, 0, 1\n"
        assertEquals("say Dots.\n" + line.repeat(3), kept("say Dots.\n" + line.repeat(40)))
        val pair = "circle 1, 0, 1\ncircle 2, 0, 1\n"
        assertEquals(pair.repeat(3), kept(pair.repeat(40), 1))
        assertTrue(kept((1..400).joinToString("\n") { "circle $it, 0, 1" }).lines().size < 100)
    }

    @Test fun stopsAfterTheClosingFence() {
        assertEquals("```\nsay Hi.\ncircle 0, 0, 1\n```\n", kept("```\nsay Hi.\ncircle 0, 0, 1\n```\nThis picture shows a circle.\n", 1))
        assertFalse("chat" in kept("Here you are:\n```\ncircle 0, 0, 1\n```\nMore chat."))
    }
}
