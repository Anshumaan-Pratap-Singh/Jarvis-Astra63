package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.visual.Moment
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.Raster
import dev.jarvis.astra63.core.visual.SWING
import dev.jarvis.astra63.core.visual.Stroke
import dev.jarvis.astra63.core.visual.ZOOM
import dev.jarvis.astra63.core.visual.readPicture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawnTest {
    private fun picture(source: String) = readPicture(source)!!
    private fun Picture.at(values: Map<String, Double>, seconds: Double = 0.0) = frame(Moment(400f, 400f, values, seconds, deep = true) { text, size, _ -> text.length * size * 0.5f })
    private fun course(source: String, telling: Float = 0f, asked: Int? = null) = picture(source).let { Course(it, it.at(emptyMap()).stops, telling, asked) }

    @Test fun whatIsSolidGoesRoundOnce() {
        val cube = picture("cube 0, 0, 0, 2 blue")
        val first = cube.at(cube.tour(0.0)).marks.size
        assertEquals(0.0, cube.tour(0.0).getValue(SWING), 1e-9)
        // It ends as it began, and shows other sides on the way.
        fun outline(share: Double) = cube.at(cube.tour(share)).marks.map { mark -> (mark as? dev.jarvis.astra63.core.visual.Fill)?.points?.toList().orEmpty().map { Math.round(it) } }
        assertEquals(outline(0.0), outline(1.0))
        assertFalse(outline(0.0) == outline(0.4))
        assertTrue(first > 0)
        // What turns by itself is left alone.
        assertTrue(picture("space spin\ncube 0, 0, 0, 2 blue").tour(0.5).isEmpty())
    }

    @Test fun theFilmComesCloserToAFractal() {
        for (name in listOf("mandelbrot", "julia", "burning ship", "newton fractal", "sierpinski carpet", "sierpinski triangle", "barnsley fern", "koch snowflake", "dragon curve", "hilbert curve", "fractal tree")) {
            val fractal = picture("fractal $name")
            assertTrue(name, fractal.tour(1.0).getValue(ZOOM) > fractal.tour(0.0).getValue(ZOOM) + 0.2)
            // There is still something to see at the end, and not one colour alone.
            val end = fractal.at(fractal.tour(1.0)).marks
            val image = end.filterIsInstance<Raster>().singleOrNull()
            if (image != null) assertTrue(name, image.colours.toSet().size > 3 && image.colours.groupBy { it }.values.maxOf { it.size } < image.colours.size * 0.9)
            else assertTrue(name, end.filterIsInstance<Stroke>().sumOf { it.points.size } > 80)
        }
    }

    @Test fun slidersGoToBothEndsAndBack() {
        val wave = picture("slider a 0 to 4 start 1 \"Height\"\nplot a * sin(x)")
        val all = (0..100).map { wave.tour(it / 100.0).getValue("a") }
        assertEquals(1.0, all.first(), 1e-9)
        assertEquals(1.0, all.last(), 1e-9)
        assertTrue(all.max() > 3.99 && all.min() < 0.01)
        assertTrue(all.zipWithNext().all { (a, b) -> kotlin.math.abs(a - b) < 0.3 })
        // What moves by itself has enough to show.
        assertTrue(picture("slider a 0 to 4 start 1 \"Height\"\nplot a * sin(x + t)").tour(0.4).isEmpty())
    }

    @Test fun aFingerPointsAtOneThingAfterAnother() {
        val bars = picture("bars \"Tea\" 3, \"Coffee\" 5, \"Milk\" 1")
        val frame = bars.at(emptyMap())
        assertEquals(3, frame.stops)
        val said = (0..29).map { bars.at(frame.point(it / 30.0)).readout }.distinct()
        assertEquals(3, said.size)
        assertTrue(said.toString(), listOf("Tea", "Coffee", "Milk").withIndex().all { (i, name) -> name in said[i]!! })

        val graph = picture("plot x^2")
        val along = (0..10).map { graph.at(graph.at(emptyMap()).point(it / 10.0)).readout }
        assertTrue(along.toString(), along.all { it != null } && along.distinct().size > 6)
        assertEquals(0, picture("title Nothing\ntext 0, 0 \"Hello\"").at(emptyMap()).let { if (it.stops > 1) it.stops else 0 })
    }

    @Test fun thereIsTimeForEverything() {
        val bars = "bars \"Tea\" 3, \"Coffee\" 5, \"Milk\" 1"
        val quiet = course(bars)
        assertTrue("${quiet.seconds}", quiet.seconds in 8f..14f && !quiet.tells)
        assertNull(quiet.pointing(1f))
        assertNotNull(quiet.pointing(5f))
        assertNull(quiet.pointing(quiet.seconds - 0.5f))
        val told = course(bars, telling = 6f)
        assertTrue(told.tells && told.seconds > quiet.seconds + 3)
        assertNull("not while somebody speaks", told.pointing(6f))
        // Who wants a short one gets it without words.
        val short = course(bars, telling = 6f, asked = 5)
        assertTrue(!short.tells && short.seconds == 5f)
        assertNotNull(short.pointing(3f))
        assertEquals(12f, course("cube 0, 0, 0, 2 blue").seconds)
        assertTrue(course("fractal mandelbrot").seconds > 15)
        assertEquals(60f, course(bars, telling = 80f).seconds)
        assertEquals(1f, quiet.drawn(4f))
    }
}
