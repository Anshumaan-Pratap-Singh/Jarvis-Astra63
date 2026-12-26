package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.testClock
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HighlightsTest {
    /** Lines of four words. */
    private val words = "Series are only limits of their partial sums, and so then con- vergence matters.".split(' ').mapIndexed { at, text ->
        val x = 0.1f + 0.2f * (at % 4); val y = 0.2f + 0.1f * (at / 4)
        PageWord(text, Spot(x, y, x + 0.15f, y + 0.04f))
    }

    @Test fun marksFromWordToWord() {
        assertEquals("limits of their", passageOf(marked(words, 0.75f, 0.22f, 0.4f, 0.32f)))
        assertEquals("Backwards is the same", "limits of their", passageOf(marked(words, 0.4f, 0.32f, 0.75f, 0.22f)))
        assertEquals("then convergence matters.", passageOf(marked(words, 0.51f, 0.41f, 0.9f, 0.52f)))
        assertEquals(emptyList<PageWord>(), marked(words, 0.5f, 0.8f, 0.6f, 0.85f))
        assertEquals(emptyList<PageWord>(), marked(emptyList(), 0.5f, 0.8f, 0.6f, 0.85f))
        assertEquals(2, linesOf(marked(words, 0.75f, 0.22f, 0.4f, 0.32f)).size)
        assertEquals(Spot(0.1f, 0.3f, 0.45f, 0.34f), linesOf(marked(words, 0.75f, 0.22f, 0.4f, 0.32f))[1].let { Spot(it.left, it.top, it.right, it.bottom) })
        assertEquals(listOf("are", "their"), within(words, Spot.between(0.5f, 0.36f, 0.28f, 0.19f)).map { it.text })
    }

    @Test fun aLinkLeadsBackToThePlace() {
        val place = PdfPlace(12, listOf(Spot(0.1f, 0.2f, 0.82f, 0.248f), Spot(0.1f, 0.3f, 0.4f, 0.34f)))
        assertEquals("page=12&rect=100,200,820,248;100,300,400,340", place.toString())
        assertEquals(place, PdfPlace.of("The paper#$place"))
        assertEquals(PdfPlace(3), PdfPlace.of("x#page=3"))
        assertNull(PdfPlace.of("The paper#Methods"))
        assertEquals("> a b\n\nMine\n\n[[Paper#page=3|Page 3]] of [[Paper]]", highlight(Note("p", "words", 1, 1, title = "Paper", file = NoteFile.PDF), PdfPlace(3), "a\n b", " Mine "))
    }

    @Test fun highlightsStayWithTheirPdf() = runBlocking {
        val file = File.createTempFile("marks", ".notes").also { it.delete() }
        val notes = LinkedNotes({ JdbcSql(file) }, clock = testClock)
        try {
            val id = notes.add("All of its words", "Paper", NoteFile.PDF)
            val pdf = notes.map().notes.single()
            notes.add(highlight(pdf, PdfPlace(12), "Later")); notes.add(highlight(pdf, PdfPlace(2, listOf(Spot(0f, 0f, 1f, 0.5f))), "Sooner"))
            val map = notes.map()
            assertEquals(listOf(2, 12), map.highlights(pdf).map { it.place.page })
            assertTrue(map.links.count { id in listOf(it.first, it.second) } == 2)
            assertEquals("Sooner", linkName(map.highlights(pdf).first().note))
        } finally {
            notes.close(); file.delete()
        }
    }
}
