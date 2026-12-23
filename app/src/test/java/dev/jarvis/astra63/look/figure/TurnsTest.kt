package dev.jarvis.astra63.look.figure

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnsTest {
    @Test fun `the chip draws while it is free`() {
        val turns = Turns()
        assertFalse("the processor begins", turns.choose(0.0, free = false))
        assertTrue(turns.choose(16.0, free = true))
        assertTrue(turns.onChip)
        assertFalse("nothing changes until the model starts", turns.choose(32.0, free = true))
        assertTrue(turns.choose(48.0, free = false))
        assertFalse(turns.onChip)
    }

    @Test fun `a slow chip loses him for a while`() {
        val turns = Turns()
        turns.choose(0.0, free = true)
        repeat(20) { turns.took(60.0, 1_000.0) }
        assertTrue(turns.choose(1_016.0, free = true))
        assertFalse(turns.onChip)
        assertFalse("not yet", turns.choose(30_000.0, free = true))
        assertTrue("another try", turns.choose(62_000.0, free = true))
    }

    @Test fun `slow first frames don't count`() {
        val turns = Turns()
        turns.choose(0.0, free = true)
        repeat(5) { turns.took(200.0, 100.0) }
        repeat(100) { turns.took(6.0, 2_000.0) }
        assertFalse(turns.choose(2_016.0, free = true))
        assertTrue(turns.onChip)
    }

    /** Writes down what it is asked, and counts from [first]. */
    private class Fake(private val first: Int, private val misses: String = "") : Gl {
        val asked = ArrayList<String>()
        private var made = first
        override fun program(name: String, vertex: String, fragment: String, inputs: List<String>) = made++
        override fun place(program: Int, name: String) = if (name == misses) -1 else made++
        override fun use(program: Int) { asked += "use $program" }
        override fun set(place: Int, values: FloatArray) { asked += "set $place" }
        override fun buffer(bytes: ByteBuffer, corners: Boolean) = made++
        override fun change(buffer: Int, bytes: ByteBuffer) { asked += "change $buffer" }
        override fun layout(sources: List<Source>, corners: Int): Int { asked += "layout ${sources.map { it.buffer }} $corners"; return made++ }
        override fun draw(shape: Gl.Shape, layout: Int, first: Int, count: Int) { asked += "draw $layout" }
        override fun corners(layout: Int, count: Int, copies: Int) = Unit
        override fun blend(on: Boolean) = Unit
        override fun depth(test: Boolean, write: Boolean) = Unit
        override fun begin(width: Int, height: Int) = Unit
        override fun end() = Unit
    }

    @Test fun `each gets its own numbers`() {
        val hand = Fake(0)
        val chip = Fake(100, misses = "jaw")
        val both = BothGl(hand, chip)
        val program = both.program("a", "", "", emptyList())
        val jaw = both.place(program, "jaw")
        val buffer = both.buffer(ByteBuffer.allocate(4))
        val layout = both.layout(listOf(Source(buffer, 4, emptyList())))
        assertTrue("0 stands for none", listOf(program, jaw, buffer, layout).all { it > 0 })
        for (onChip in listOf(false, true)) {
            both.onChip = onChip
            assertEquals(!onChip, both.apart)
            both.use(program)
            both.set(jaw, FloatArray(1))
            both.draw(Gl.Shape.Points, layout, 0, 1)
        }
        both.change(buffer, ByteBuffer.allocate(4))
        assertEquals(listOf("layout [2] 0", "use 0", "set 1", "draw 3", "change 2"), hand.asked)
        assertEquals(listOf("layout [101] 0", "use 100", "draw 102", "change 101"), chip.asked)
    }
}
