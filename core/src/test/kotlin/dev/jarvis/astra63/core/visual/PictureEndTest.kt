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
        assertEquals(16, kept((1..400).joinToString("\n") { "line 0, -5, 10, -${it * 5}" }).trimEnd().lines().size)
        assertTrue(kept((1..400).joinToString("\n") { "circle $it, 0, 1" }).lines().size < 100)
    }

    @Test fun stopsWhenTheModelTalksAboutThePicture() {
        val picture = "Here is your cat.\nsay A cat.\ntitle A cat\ncat 0, 0, 6\n\"Tail\" -> \"Cat\"\n"
        assertEquals(picture, kept(picture))
        assertEquals("${picture}Wait, that is not right.\n", kept("${picture}Wait, that is not right.\nLet me do it again.\ncircle 0, 0, 2\n", 1))
    }

    @Test fun stopsAfterTheClosingFence() {
        assertEquals("```\nsay Hi.\ncircle 0, 0, 1\n```\n", kept("```\nsay Hi.\ncircle 0, 0, 1\n```\nThis picture shows a circle.\n", 1))
        assertFalse("chat" in kept("Here you are:\n```\ncircle 0, 0, 1\n```\nMore chat."))
    }
}
