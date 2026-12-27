package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.ZoneOffset
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class SketchTest {
    private val sketch = Sketch(
        listOf(
            SketchMark.Pen(listOf(Dot(0.1f, 0.1f), Dot(0.2f, 0.15f), Dot(0.3f, 0.1f)), 1, 0.006f), SketchMark.Pen(listOf(Dot(0.05f, 0.9f)), 0, 0.01f),
            SketchMark.Figure(Form.Arrow, Dot(0.5f, 0.5f), Dot(0.9f, 0.5f), 2, 0.006f), SketchMark.Figure(Form.Box, Dot(0.8f, 0.9f), Dot(0.6f, 0.7f), 0, 0.006f), SketchMark.Figure(Form.Oval, Dot(0.1f, 0.6f), Dot(0.3f, 0.8f), 3, 0.006f),
            SketchMark.Words("Supply <1>\nC:\\new & old", Dot(0.4f, 0.2f), 0.05f, 4),
        ),
        1.25f,
    )

    @Test fun staysTheSameInItsFile() {
        assertEquals(sketch, Sketch.of(sketch.file()))
        assertNull(Sketch.of("something else"))
        assertEquals("What can't be read is left out", 1, Sketch.of("sketch 1 1\npen 0 0.01 0.1,0.1\npen 99 0.01 0,0\nstar 0 0.01 0,0 1,1\nbox 0 0.01 0,0\nwords 0 0.05 x hello\npen 0 NaN 0,0")!!.marks.size)
    }

    @Test fun erasesWhatIsTouched() {
        fun left(x: Float, y: Float) = sketch.erased(Dot(x, y), 0.01f).marks.size
        assertSame(sketch, sketch.erased(Dot(0.7f, 0.2f + 0.6f), 0.01f))
        assertEquals("The pen", 5, left(0.15f, 0.125f)); assertEquals("A dot", 5, left(0.05f, 0.905f)); assertEquals("The arrow", 5, left(0.7f, 0.505f))
        assertEquals("The side of the box", 5, left(0.6f, 0.8f)); assertEquals("The oval", 5, left(0.2f, 0.6f)); assertEquals("The words", 5, left(0.45f, 0.29f))
        assertEquals("Inside of the oval", 6, left(0.2f, 0.7f))
    }

    @Test fun needsFewDots() {
        val dots = (0..200).map { Dot(it / 200f, if (it < 100) 0f else (it - 100) / 200f) }
        assertEquals(listOf(Dot(0f, 0f), dots[100], dots.last()), simpler(dots).let { listOf(it.first(), it.minBy { dot -> kotlin.math.abs(dot.x - 0.5f) }, it.last()) })
        assertTrue(simpler(dots).size <= 4)
    }

    @Test fun isALineInTheNote() {
        val line = sketchMark("0a1b2c3d", sketch.words)
        assertEquals("![Supply <1> C:\\new & old](sketch:0a1b2c3d)", line)
        val text = "# Prices\n$line\nafter"
        assertEquals(Shape.Drawing("0a1b2c3d", "Supply <1> C:\\new & old"), shapesOf(text)[1])
        assertEquals(listOf("0a1b2c3d"), sketchesIn(text))
        assertEquals("# Prices\n![](sketch:0a1b2c3d)\nafter", withSketchWords(text, "0a1b2c3d", ""))
        assertEquals("Prices\nSketch\nafter", withoutMarks(withSketchWords(text, "0a1b2c3d", "")))
        assertTrue(Regex("[0-9a-f]{8}").matches(newSketchId()))
        assertEquals(setOf("sketch-0a1b2c3d"), NoteMap(listOf(Note("n", text, 1, 1))).sketchFiles())
    }

    @Test fun goesIntoTheExportWithTheCategories() {
        val map = NoteMap(
            listOf(Note("n", "# Prices\n${sketchMark("0a1b2c3d", "Supply")}\n${sketchMark("ffffffff", "Lost")}", 1, 1)),
            shelves = listOf(Shelf("p", "Projects", goal = null), Shelf("g", "Shop", "p", members = listOf("n"), goal = "Open it", due = "2027-03-01")),
        )
        val out = ByteArrayOutputStream()
        map.writeMarkdown(out, ZoneOffset.UTC, { id -> sketch.takeIf { id == "0a1b2c3d" } })
        val files = ZipInputStream(ByteArrayInputStream(out.toByteArray())).use { zip -> generateSequence { zip.nextEntry }.associate { it.name to zip.readBytes().decodeToString() } }
        assertTrue(files.getValue("Notes/Prices.md"), "![Supply](../Files/sketch-0a1b2c3d.svg)\nLost\n" in files.getValue("Notes/Prices.md"))
        assertEquals("# Projects\n\n\n## Shop\n\n**Goal:** Open it\n**Deadline:** 2027-03-01\n- [[Prices]]\n", files.getValue("Categories/Projects.md"))
        val drawn = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(ByteArrayInputStream(files.getValue("Files/sketch-0a1b2c3d.svg").toByteArray()))
        assertEquals(2, drawn.getElementsByTagName("polyline").length); assertEquals(3, drawn.getElementsByTagName("line").length); assertEquals(2, drawn.getElementsByTagName("text").length)
    }
}
