package dev.jarvis.astra63.visual

import dev.jarvis.astra63.core.visual.Disc
import dev.jarvis.astra63.core.visual.Ink
import dev.jarvis.astra63.core.visual.Mark
import dev.jarvis.astra63.core.visual.Stroke
import dev.jarvis.astra63.core.visual.Words
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ArrivalsTest {
    private fun line(part: Int, length: Float = 300f, y: Float = 0f) = Stroke(part, Ink.Line, floatArrayOf(0f, y, length, y), 9f)
    private fun word(part: Int, x: Float = 0f) = Words(part, Ink.Line, x, 0f, "word", 17f)
    private fun ms(ms: Int) = ms * 1_000_000L

    private fun Arrivals.at(marks: List<Mark>, ms: Int): List<Float> {
        tidy(ms(ms))
        return marks.map { drawn(it, ms(ms)) }
    }

    @Test fun aNewPartIsHiddenThenDrawnThenDone() {
        val arrivals = Arrivals()
        val marks = listOf(line(1), word(1))
        arrivals.expect(emptyList())
        assertEquals(listOf(0f, 0f), arrivals.at(marks, 0))
        arrivals.begin(marks, ms(0))
        val (line, word) = arrivals.at(marks, 200)
        assertTrue(line > 0.2f && line < 0.8f)
        assertTrue("words follow the line", word < line)
        assertEquals(listOf(1f, 1f), arrivals.at(marks, 1_000))
        assertFalse(arrivals.busy)
    }

    @Test fun partsOverlapAndComeSoonerAndSooner() {
        val arrivals = Arrivals()
        val marks = (1..6).map { line(it) }
        arrivals.expect(emptyList())
        arrivals.begin(marks, ms(0))
        val starts = marks.map { mark -> (0..2_000).first { ms -> arrivals.at(marks, ms); arrivals.drawn(mark, ms(ms)) > 0 } }
        val gaps = starts.zipWithNext { a, b -> b - a }
        assertTrue("$gaps", gaps.all { it in 20..95 } && gaps.zipWithNext().all { (a, b) -> b <= a })
    }

    @Test fun manyPartsAreAllDrawnWithinASecondAndABit() {
        val arrivals = Arrivals()
        val marks = (1..500).map { word(it) }
        arrivals.expect(emptyList())
        arrivals.begin(marks, ms(0))
        assertTrue(arrivals.at(marks, 1_200).all { it == 1f })
    }

    @Test fun whatIsThereNeverStartsAgain() {
        val arrivals = Arrivals()
        val first = listOf(line(1))
        arrivals.expect(emptyList())
        arrivals.begin(first, ms(0))
        val before = arrivals.at(first, 100).single()
        val second = first + line(2)
        arrivals.expect(first)
        assertEquals(listOf(before, 0f), arrivals.at(second, 100))
        arrivals.begin(second, ms(110))
        assertTrue(arrivals.at(second, 116).first() > before)
        assertTrue(arrivals.at(second, 400).last() > 0)
    }

    @Test fun aPartThatASliderBringsIsThereAtOnce() {
        val arrivals = Arrivals()
        arrivals.know(listOf(line(1)))
        assertEquals(listOf(1f, 1f), arrivals.at(listOf(line(1), line(2)), 0))
        // The next version of the picture doesn't draw it in either, because it is on screen.
        arrivals.expect(listOf(line(1), line(2)))
        assertEquals(listOf(1f, 1f), arrivals.at(listOf(line(1), line(2)), 0))
    }

    private fun Glide.at(marks: List<Mark>, ms: Int): List<FloatArray?> {
        tidy(ms(ms))
        return marks.map { shift(it) }
    }

    @Test fun aShapeGlidesFromWhereItWas() {
        val glide = Glide()
        glide.expect(listOf(line(1, y = 10f), word(2)), 0f)
        val now = listOf(line(1, y = 50f), word(2))
        assertTrue(glide.begin(now, ms(0)))
        val (line, word) = glide.at(now, 0)
        assertArrayEquals(floatArrayOf(0f, -40f, 0f, -40f), line, 0f)
        assertNull("the word did not move", word)
        assertEquals(1f, glide.left(ms(0)), 0f)
        glide.at(now, 1_000)
        assertFalse(glide.busy)
    }

    @Test fun aGlideTurnsRoundFromWhereItHasGot() {
        val glide = Glide()
        val low = listOf<Mark>(Disc(1, Ink.Line, 0f, 100f, 10f))
        val high = listOf<Mark>(Disc(1, Ink.Line, 0f, 0f, 10f))
        glide.expect(low, 0f)
        glide.begin(high, ms(0))
        glide.tidy(ms(100))
        // Half way, at 50, it is sent back to 100.
        glide.expect(high, 0.5f)
        glide.begin(low, ms(100))
        assertArrayEquals(floatArrayOf(0f, -50f, 0f), glide.at(low, 100).single(), 0f)
    }

    @Test fun differentShapesSwapWithoutAGlide() {
        val glide = Glide()
        glide.expect(listOf(line(1), word(2)), 0f)
        val now = listOf(word(1), word(2, 5f), word(2, 9f))
        assertFalse(glide.begin(now, ms(0)))
        assertEquals(listOf(null, null, null), glide.at(now, 0))
        assertFalse(glide.busy)
    }
}
