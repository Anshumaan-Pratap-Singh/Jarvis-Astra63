package dev.jarvis.astra63.core.visual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderTest {
    private fun read(text: String, source: String? = null) = pictureReader(source).apply { add(text); finish() }

    private fun marks(text: String): List<Mark> {
        val reader = read(text)
        assertEquals(text, emptyList<String>(), reader.problems)
        return reader.picture!!.frame(moment()).marks
    }

    private fun describe(text: String) = read(text).let { assertEquals(text, emptyList<String>(), it.problems); it.picture!!.describe() }

    @Test
    fun `words arrive while they are written`() {
        val reader = pictureReader()
        assertTrue(reader.add("say The Mo"))
        assertEquals("The Mo", reader.say)
        reader.add("on.\ntitle Orbit\ncirc")
        assertEquals("The Moon.", reader.say)
        assertNull(reader.picture)
        assertTrue(reader.add("le 0, 0, 2\n"))
        assertNotNull(reader.picture)
        assertEquals("Orbit", reader.picture!!.title)
        assertFalse(reader.add("ring 0"))
        reader.finish()
        assertEquals(1, reader.problems.size)
        assertTrue(reader.problems[0], "ring needs x, y" in reader.problems[0] || reader.problems[0].contains("ring 0, 0, 5"))
    }

    @Test
    fun `a circle can be written in many ways`() {
        for (line in listOf(
            "circle 0, 0, 2 blue \"Sun\"", "circle(0, 0, 2) blue \"Sun\"", "circle 0 0 2 blue “Sun”", "- circle 0,0,2, blue, 'Sun'", "1. **circle** 0, 0, 2 blue \"Sun\".",
            "circle x=0, y=0, r=2, colour=blue, label=\"Sun\"", "circle at (0, 0) radius 2 color: blue \"Sun\"", "Circle: 0, 0, 2 #0000ff \"Sun\"", "draw a circle 0, 0, 2 blue \"Sun\"",
            "`circle 0, 0, 2 blue \"Sun\"`", "circle \"Sun\" 0, 0, 2 blue", "circle 0, 0, 2 blue Sun", "circle (0,0), 2, blue, \"Sun\" # the middle",
        )) {
            assertEquals(line, "It shows a blue circle called Sun.", describe(line))
        }
    }

    @Test
    fun `lists can be written in many ways`() {
        for (text in listOf(
            "bars \"Mon\" 3, \"Tue\" 5 mm", "bars Mon 3, Tue 5 mm", "bars \"Mon\": 3 mm, \"Tue\": 5 mm", "bars (\"Mon\", 3), (\"Tue\", 5) \"mm\"", "bars \"Mon\", \"Tue\" 3, 5 mm",
            "bars:\n- \"Mon\" 3\n- \"Tue\" 5 mm", "bar chart Mon=3, Tue=5 mm", "bars \"Mon\" 3 \"Tue\" 5 mm", "chart \"Mon\" 3, \"Tue\" 5 mm", "bars \"Mon\" 3,\n\"Tue\" 5 mm",
        )) assertEquals(text, "A bar chart. Mon: 3\u00a0mm, Tue: 5\u00a0mm.", describe(text))
        assertEquals("A bar chart. Rent: £1,200, Food: £300.", describe("bars \"Rent\" £1,200, \"Food\" £300"))
        assertEquals("3 steps. 1: Rain. 2: River. 3: Sea.", describe("steps\n1. Rain\n2. River\n3. Sea"))
        assertEquals("3 steps. 1: Rain. 2: River. 3: Sea.", describe("steps Rain → River → Sea"))
        assertEquals("A timeline. 1914: War begins. 44 BC: Caesar dies.", describe("timeline 1914: War begins, -44 \"Caesar dies\""))
        assertEquals("Tea and Coffee side by side. Caffeine: Tea 40 mg, Coffee 95 mg.", describe("| | Tea | Coffee |\n|---|---|---|\n| Caffeine | 40 mg | 95 mg |"))
        assertEquals("3 points: 1, 2; 2, 3.5; 3, 5.", describe("points (1, 2), (2, 3.5), (3, 5)"))
    }

    @Test
    fun `mistakes that real models make still draw`() {
        assertEquals("2 steps. 1: Sun. 2: Panel.", describe("diagram steps \"Sun\" -> \"Panel\""))
        assertEquals("3 steps. 1: Rain. 2: River. 3: Sea.", describe("diagram Rain -> River -> Sea"))
        assertTrue(read("loop t from 0 to 10:\n  circle 3*cos(t), 3*sin(t), 1\n  ring 0, 0, 3").let { it.problems.isEmpty() && it.picture!!.moves })
        assertEquals("It shows 2 lines.", describe("line -1, 0 1, 0 / line -1, 1 1, 1"))
        assertEquals("It shows a red circle called Pivot.", describe("circle 4,0 1 red \"Pivot\""))
        assertEquals("It shows an arrow and a line.", describe("arrow 1, 1 -> 2, 2\nline 0, 0 to 3, 4"))
        read("slider 0 to 3 start 1 \"Speed\"\ncircle speed, 0, 1").let {
            assertEquals(emptyList<String>(), it.problems)
            assertEquals("Speed" to 1.0, it.picture!!.sliders[0].label to it.picture!!.sliders[0].start)
        }
        assertEquals("It shows a grey circle called Bird.", describe("circle 3, 10, 1, 10 grey \"Bird\""))
        assertTrue(read("plot -5 to 5, 0 to 10 yellow \"Temperature\"").problems.single().contains("view"))
        assertFalse(read("slider t 0 to 10\ncircle t, 0, 1").picture!!.moves)
        read("readout \"Height\" 3*s\ntext 0, 0 \"{s}\"\ncircle 0, 0, 1").let { assertEquals(2, it.problems.size); assertEquals("It shows a circle.", it.picture!!.describe()) }
        assertEquals("A timeline. 1485: Henry VII. 1509: Henry VIII.", describe("timeline 1485 \"Henry VII\" 1509 \"Henry VIII\""))
        assertEquals("It shows a line.", describe("box 1, 0, 3, 0"))
        assertTrue(describe("curve sin(2*pi*x) for x from -1 to 1").startsWith("A graph, with x from −1 to 1."))
        assertTrue(marks("polygon 0, 0, 1, 0, 0, 1" + ", 0, 0".repeat(60)).filterIsInstance<Fill>().single().points.size == 6)
    }

    @Test
    fun `a name may be used before it is explained`() {
        val reader = pictureReader()
        reader.add("circle a, 0, 1\n")
        assertNull(reader.picture)
        assertEquals(emptyList<String>(), reader.problems)
        reader.add("let a = 2*speed\nslider speed 0 to 3\n")
        reader.finish()
        assertEquals(emptyList<String>(), reader.problems)
        assertNotNull(reader.picture)
        val unknown = read("ring 0, 0, 1\ncircle spede, 0, 1")
        assertTrue(unknown.problems.single(), "nothing explains “spede”" in unknown.problems.single())
        assertEquals("ring 0, 0, 1", unknown.picture!!.source)
    }

    @Test
    fun `problems say what to write instead`() {
        for ((line, help) in listOf(
            "circle 0" to "such as circle 0, 0, 2", "cirlce 0, 0, 1" to "Did you mean circle?", "bars \"Mon\", \"Tue\"" to "bars \"Mon\" 3", "slider speed" to "such as slider speed 0 to 3",
            "let a = a + 1" to "worked out from itself", "repeat i from 1 to 10000: circle i, 0, 1" to "repeats 10,000 times. Use at most 500", "row \"a\" \"b\"" to "compare", "plot" to "plot needs a formula",
        )) {
            val problems = read("$line\nring 0, 0, 1").problems
            assertTrue("$line gave $problems", problems.size == 1 && help in problems[0])
        }
    }

    @Test
    fun `a change replaces what it names`() {
        val before = "title The Moon\nslider speed 0 to 3 start 1\ncircle 0, 0, 2 blue \"Earth\"\ncircle 6*cos(t*speed), 0, 1 grey \"Moon\"\nring 0, 0, 6"
        val after = read("circle 6*cos(t*speed), 0, 1 red \"Moon\"\ntitle A red Moon\nremove \"Earth\"\nring 0, 0, 6 green\nstar 0, 0, 1", before)
        assertEquals(emptyList<String>(), after.problems)
        assertEquals("title A red Moon\nslider speed 0 to 3 start 1\ncircle 6*cos(t*speed), 0, 1 red \"Moon\"\nring 0, 0, 6 green\nstar 0, 0, 1", after.picture!!.source)
        assertEquals("circle 1, 1, 1", read("new\ncircle 1, 1, 1", before).picture!!.source)
    }
}
