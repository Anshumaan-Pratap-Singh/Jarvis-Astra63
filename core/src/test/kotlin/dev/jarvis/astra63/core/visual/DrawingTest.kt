package dev.jarvis.astra63.core.visual

import kotlin.math.abs
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingTest {
    private fun draw(text: String) = readPicture(text)!!

    /** Where words are, as the test's own font measures them. */
    private fun place(words: Words, scale: Float): Rect {
        val w = Figtree.width(words.text, words.size, words.bold) * scale
        val left = words.x - w * (words.align + 1) / 2
        val high = words.size * scale
        return Rect(left, words.y - high / 2, left + w, words.y + high / 2)
    }

    @Test
    fun `words keep off the edges and off each other`() {
        for (file in examples()) for (width in listOf(320f, 393f, 640f)) for (scale in listOf(1f, 1.3f, 2f)) {
            val picture = draw(file.readText())
            val height = picture.height(width, scale)
            for (seconds in if (picture.moves) listOf(0.0, 1.3, 4.7) else listOf(0.0)) {
                val words = picture.frame(moment(width, height, seconds = seconds, scale = scale)).marks.filterIsInstance<Words>().filter { it.alpha > 0.5f }
                val edge = if (width < 340) 16f else 24f
                val where = "${file.name} at $width × $scale, $seconds s"
                val places = words.map { it to place(it, scale) }
                for ((word, at) in places) {
                    assertTrue("$where: “${word.text}” from ${at.left} to ${at.right}", at.left > edge - 2 && at.right < width - edge + 2)
                    assertTrue("$where: “${word.text}” from ${at.top} to ${at.bottom} of $height", at.top > -4 && at.bottom < height + 4)
                }
                if (scale == 1f && !picture.moves) for (i in places.indices) for (j in 0 until i) {
                    assertTrue("$where: “${places[i].first.text}” on “${places[j].first.text}”", places[i].second.overlap(places[j].second) < 12)
                }
            }
        }
    }

    @Test
    fun `a pole breaks the line`() {
        for (graph in listOf("plot 1/x from -5 to 5", "plot tan(x) from -5 to 5", "plot floor(x) from 0 to 5")) {
            val strokes = draw(graph).frame(moment(height = 330f)).marks.filterIsInstance<Stroke>().filter { it.width > 2.2f }
            assertTrue(graph, strokes.size >= 2)
            for (stroke in strokes) for (i in 0 until stroke.points.size / 2 - 1) {
                assertTrue(graph, abs(stroke.points[2 * i + 3] - stroke.points[2 * i + 1]) < 250)
            }
        }
    }

    @Test
    fun `a finger follows a graph`() {
        val picture = draw("plot x^3 - 3x from -2.3 to 2.3")
        val height = picture.height(393f)
        val frame = picture.frame(moment(height = height))
        val handle = frame.marks.filterIsInstance<Disc>().single { it.handle }
        val touched = frame.touch(handle.x + 60, handle.y + 10, true)
        assertTrue(touched.isNotEmpty())
        val next = picture.frame(moment(height = height, values = touched))
        assertTrue(next.readout!!, Regex("At x = −?[\\d.]+, y is −?[\\d.]+ and the slope is −?[\\d.]+\\.").matches(next.readout!!))
        // It keeps the curve when the finger strays, and does nothing when nothing changes.
        assertTrue(next.touch(handle.x + 90, 0f, false).isNotEmpty())
        assertEquals(emptyMap<String, Double>(), next.touch(handle.x + 60, handle.y + 10, false))
        assertEquals("At x = 1, y is −2. The curve is flat here, so it turns.", picture.frame(moment(height = height, values = touched + (TRACE_AT to 1.0))).readout)
    }

    @Test
    fun `a finger chooses a bar, and empty space lets go`() {
        val picture = draw("circle 0, 0, 1 \"Sun\"\nbars \"Mon\" 3, \"Tue\" 5, \"Wed\" 4 mm")
        val height = picture.height(393f)
        val frame = picture.frame(moment(height = height))
        assertEquals(emptyMap<String, Double>(), frame.touch(30f, 60f, true))
        val chosen = frame.touch(196f, height - 60, true)
        val next = picture.frame(moment(height = height, values = chosen))
        assertEquals("Tue: 5\u00a0mm.", next.readout)
        assertEquals(1, next.marks.filterIsInstance<Fill>().count { it.alpha == 1f })
        val free = next.touch(30f, 60f, true)
        assertEquals(null, picture.frame(moment(height = height, values = chosen + free)).readout)
    }

    @Test
    fun `charts and lists can be chosen from`() {
        for ((text, count) in listOf("steps \"A\" \"x\" -> \"B\" \"y\"" to 2, "cycle \"A\" -> \"B\" -> \"C\"" to 3, "pie \"A\" 3, \"B\" 5" to 2, "timeline 1 \"A\", 2 \"B\"" to 2, "link \"A\" -> \"B\"" to 2, "trend \"A\" 1, \"B\" 2" to 2)) {
            val picture = draw(text)
            val height = picture.height(393f)
            val frame = picture.frame(moment(height = height))
            val said = HashSet<String>()
            for (x in 0..39) for (y in 0..(height / 10).toInt()) {
                val change = frame.touch(x * 10f, y * 10f, true)
                if (change.isNotEmpty()) said += picture.frame(moment(height = height, values = change)).readout!!
            }
            assertEquals(text, count, said.size)
        }
    }

    @Test
    fun `bars start at nought and sliders move them`() {
        val picture = draw("slider n 1 to 9 start 3\nbars \"A\" n, \"B\" 6")
        val height = picture.height(393f)
        fun high(n: Double) = picture.frame(moment(height = height, values = mapOf("n" to n))).marks.filterIsInstance<Fill>().map { fill -> bounds(fill.points).height }
        assertEquals(0.5f, high(3.0).let { it[0] / it[1] }, 0.01f)
        assertEquals(1.5f, high(9.0).let { it[0] / it[1] }, 0.01f)
    }

    @Test
    fun `something that flies away comes back`() {
        val picture = draw("circle 8*t, 12*t - 4.9*t^2, 0.6 red\nline 0, 0, 20, 0")
        val height = picture.height(393f)
        for (i in 0..200) assertTrue("$i", picture.frame(moment(height = height, seconds = i * 0.37)).marks.any { it is Disc })
    }

    @Test
    fun `nothing a model can write breaks it`() {
        val random = Random(63)
        val lines = examples().flatMap { it.readLines() }
        val odd = listOf("", "\"", "(", ")", ",", "->", "-", "1e999", "1e308", "-1e300", "0", "/0", "NaN", "🌍", "“", "x", "t", "sin", "from", "to", "^", "{", "}", "{x}", "repeat i from 1 to 10000:", "=", "#", "w".repeat(900), "\u0000", "%", ";", " / ", "|")
        val began = System.nanoTime()
        repeat(2_500) { round ->
            val text = List(random.nextInt(1, 9)) {
                val line = StringBuilder(lines.random(random))
                repeat(random.nextInt(0, 4)) {
                    val at = random.nextInt(0, line.length + 1)
                    when (random.nextInt(4)) {
                        0 -> line.insert(at, odd.random(random))
                        1 -> line.delete(at, minOf(line.length, at + random.nextInt(1, 8)))
                        2 -> line.insert(at, random.nextDouble(-1e6, 1e6).toString())
                        else -> line.setLength(at)
                    }
                }
                line
            }.joinToString("\n")
            try {
                val reader = pictureReader(if (round % 7 == 0) lines.random(random) else null)
                text.chunked(11).forEach { reader.add(it) }
                reader.finish()
                reader.problems
                val picture = reader.picture ?: return@repeat
                picture.describe()
                val height = picture.height(360f, 1.3f)
                assertTrue(height in 1f..20_000f)
                for (seconds in listOf(0.0, 2.0, 1e9)) for (deep in listOf(false, true)) {
                    val frame = picture.frame(moment(360f, height, picture.sliders.associate { it.name to it.to }, seconds, 1.3f, deep))
                    assertTrue(frame.marks.size <= 8_000)
                    for (mark in frame.marks) when (mark) {
                        is Stroke -> assertTrue(mark.points.all { it.isFinite() })
                        is Fill -> assertTrue(mark.points.all { it.isFinite() })
                        is Disc -> assertTrue(mark.x.isFinite() && mark.y.isFinite() && mark.radius.isFinite())
                        is Mesh -> assertTrue(mark.points.all { it.isFinite() })
                        is Raster -> assertEquals(mark.columns * mark.rows, mark.colours.size)
                        is Words -> assertTrue(mark.x.isFinite() && mark.y.isFinite())
                    }
                    frame.touch(100f, 100f, true)
                }
            } catch (e: Throwable) { throw AssertionError("${e.stackTrace.firstOrNull { "Test" !in it.className && "visual" in it.className }} $e on:\n$text", e) }
        }
        println("Fuzzing took ${(System.nanoTime() - began) / 1_000_000} ms")
    }

    @Test
    fun `very long pictures stay bounded`() {
        val many = List(400) { "circle ${it % 20}, ${it / 20}, 0.4 \"Thing $it\"" }.joinToString("\n")
        val reader = pictureReader()
        val began = System.nanoTime()
        reader.add(many)
        reader.finish()
        assertTrue(reader.problems.any { "at most 200 lines" in it } && reader.problems.size <= 50)
        reader.picture!!.frame(moment(height = 400f))
        val deep = readPicture((1..190).joinToString("\n") { "let a$it = a${it + 1} + a${it + 1}*x" } + "\nlet a191 = x\nplot a1")
        assertTrue(deep == null || deep.frame(moment(height = 300f)).marks.isNotEmpty())
        assertTrue("${(System.nanoTime() - began) / 1e6} ms", System.nanoTime() - began < 20e9)
    }

    @Test
    fun `a frame is quick`() {
        val heavy = "repeat i from 1 to 400: circle 5*cos(i + t), 5*sin(i*1.3 + t), 0.1 + 0.05*sin(t + i)\nplot sum(k, 1, 25, sin((2k - 1)*(x - t))/(2k - 1)) from -6 to 6"
        for ((name, text) in examples().map { it.name to it.readText() } + ("heavy" to heavy)) {
            val picture = draw(text)
            val height = picture.height(393f)
            repeat(150) { picture.frame(moment(height = height, seconds = it / 60.0)) }
            val times = LongArray(60) { i -> val began = System.nanoTime(); picture.frame(moment(height = height, seconds = 3 + i / 60.0)); System.nanoTime() - began }.sorted()
            if (times[30] > 400_000) println("$name: ${times[30] / 1000} µs")
            // Generous, because other work shares the machine that runs the tests.
            assertTrue("$name took ${times[30] / 1e6} ms", times[30] < 12_000_000)
        }
    }
}
