package dev.jarvis.astra63.visual

import dev.jarvis.astra63.core.visual.Slider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ValuesTest {
    private fun slider(step: Double, unit: String = "", from: Double = -10.0, to: Double = 10.0, start: Double = 0.0, name: String = "a") =
        Slider(name, "Size", from, to, start, step, unit)

    @Test fun numbersReadAsAPersonWouldWriteThem() {
        assertEquals("−2.5\u00a0cm", slider(0.1, "cm").say(-2.5))
        assertEquals("1.5", slider(0.05).say(1.5))
        assertEquals("0", slider(0.1).say(-0.04))
        assertEquals("30°", slider(1.0, "°").say(30.0))
        assertEquals("2×", slider(0.25, "×").say(2.0))
        assertEquals("£4.50", slider(0.5, "£").say(4.5))
        assertEquals("−£4", slider(0.5, "£").say(-4.0))
        assertEquals("1\u00a0hour", slider(1.0, "hours").say(1.0))
        assertEquals("1.5\u00a0hours", slider(0.5, "hours").say(1.5))
        assertEquals("1200\u00a0km", slider(100.0, "km").say(1200.0))
        assertEquals("384\u2009000\u00a0km", slider(1000.0, "km").say(384_000.0))
        assertEquals("0.33", slider(1 / 3.0 / 10).say(1 / 3.0))
    }

    @Test fun aSliderStopsAtItsSteps() {
        val slider = slider(0.25, from = 0.0, to = 3.0)
        assertEquals(1.25, slider.nearest(1.3), 1e-9)
        assertEquals(3.0, slider.nearest(9.0), 0.0)
        assertEquals(0.0, slider.at(-0.5f), 0.0)
        assertEquals(0.5f, slider.share(1.5), 0f)
        assertEquals(11, slider.stops())
        assertEquals(0, slider(0.01).stops())
        // A slider that a model got wrong must not crash.
        assertEquals(2.0, slider(0.0, from = 2.0, to = 1.0).nearest(5.0), 0.0)
        assertEquals(0f, slider(1.0, from = 2.0, to = 2.0).share(2.0), 0f)
    }

    @Test fun anEditKeepsTheSlidersThatStillExist() {
        fun picture(source: String, vararg sliders: Slider) = FakePicture(source, sliders.asList()) {}
        val speed = slider(1.0, name = "speed")
        val size = slider(1.0, name = "size")
        val old = picture("one\n", speed, size)
        val moved = mapOf("speed" to 3.0, "size" to 4.0, "x" to 1.5)
        assertEquals(moved, kept(moved, old, picture("one\ntwo\n", speed, size)))
        assertEquals(mapOf("speed" to 3.0), kept(moved, old, picture("three\n", speed)))
        // The owner asked for another size, so that wins over the slider.
        assertEquals(mapOf("speed" to 3.0), kept(moved, old, picture("three\n", speed, size.copy(start = 9.0))))
        assertEquals(mapOf("speed" to 2.0), kept(moved, old, picture("three\n", speed.copy(to = 2.0))))
    }

    @Test fun ticksComeAtRoundNumbersAndNotTooOften() {
        val ticks = Ticks(mapOf("x" to 0.0), 0f, 0f)
        val felt = (1..300).count { ticks.due(mapOf("x" to it / 60.0), it.toFloat(), 0f) }
        assertTrue("$felt", felt in 8..12)
    }

    @Test fun eachNewChoiceIsFeltOnce() {
        val ticks = Ticks(mapOf("bar" to 0.0), 0f, 0f)
        assertEquals(4, (1..200).count { ticks.due(mapOf("bar" to (it / 45).toDouble()), it.toFloat(), 0f) })
        assertFalse(ticks.due(mapOf("bar" to 4.0), 200f, 50f))
    }
}
