package dev.jarvis.astra63.look.figure

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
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

    @Test fun `the owner can leave him to a slow chip`() {
        val turns = Turns()
        assertTrue(turns.choose(0.0, free = true, always = true))
        repeat(20) { turns.took(60.0, 1_000.0) }
        assertFalse(turns.choose(1_016.0, free = true, always = true))
        assertTrue(turns.onChip)
        assertTrue("without his wish it is too slow", turns.choose(1_032.0, free = true))
    }

    @Test fun `whoever thinks on the chip too makes him late there, so the processor takes over`() {
        val turns = Turns()
        turns.choose(0.0, free = true, always = true, shared = true)
        repeat(9) { turns.took(8.0, 1_000.0, late = true) }
        assertTrue("even against the owner's wish", turns.choose(1_016.0, free = true, always = true, shared = true))
        assertFalse(turns.onChip)
        assertTrue("nobody thinks any more", turns.choose(2_000.0, free = true, always = true))
        assertTrue("the next thought", turns.choose(60_000.0, free = true, always = true, shared = true))
        assertFalse(turns.onChip)
        assertTrue("another try", turns.choose(902_000.0, free = true, always = true, shared = true))
    }

    @Test fun `a picture that is late now and then doesn't matter`() {
        val turns = Turns()
        turns.choose(0.0, free = true, always = true, shared = true)
        repeat(300) { turns.took(8.0, 1_000.0, late = it % 10 == 0) }
        assertFalse(turns.choose(1_016.0, free = true, always = true, shared = true))
    }

    @Test fun `a chip on which he is always late loses him for a while`() {
        val turns = Turns()
        turns.choose(0.0, free = true, always = true)
        repeat(9) { turns.took(8.0, 1_000.0, late = true) }
        assertTrue(turns.choose(1_016.0, free = true, always = true))
        assertFalse("not yet", turns.choose(30_000.0, free = true, always = true))
        assertTrue("another try", turns.choose(62_000.0, free = true, always = true))
    }

    @Test fun `a chip that draws nothing loses him even against the owner's wish`() {
        val turns = Turns()
        turns.choose(0.0, free = true, always = true)
        turns.sawNothing(1_000.0)
        assertTrue(turns.choose(1_016.0, free = true, always = true))
        assertFalse(turns.onChip)
        assertFalse("not yet", turns.choose(30_000.0, free = true, always = true))
        assertTrue("another try", turns.choose(62_000.0, free = true, always = true))
    }

    @Test fun `he moves on while the chip gets ready`() {
        val work = ArrayDeque<() -> Unit>()
        val hand = Fake(0)
        val chip = Fake(100)
        val both = BothGl(hand, chip) { work += it }
        val program = both.program("a", "", "", emptyList())
        val buffer = both.buffer(ByteBuffer.allocate(4))
        val layout = both.layout(listOf(Source(buffer, 4, emptyList())))
        both.change(buffer, ByteBuffer.allocate(4))
        both.use(program)
        both.draw(Gl.Shape.Points, layout, 0, 1)
        assertEquals("the processor has it all", listOf("layout [1] 0", "change 1", "use 0", "draw 2"), hand.asked)
        while (work.isNotEmpty()) {
            assertFalse(both.ready())
            work.removeFirst()()
        }
        assertEquals(emptyList<String>(), chip.asked)
        assertTrue(both.ready())
        assertTrue("only once", both.ready())
        assertEquals(listOf("layout [101] 0", "change 101"), chip.asked)
    }

    @Test fun `the chip gets only the newest of what has changed while it didn't draw`() {
        val hand = Fake(0)
        val chip = Fake(100)
        val both = BothGl(hand, chip)
        val dyes = both.buffer(ByteBuffer.allocate(4))
        val hats = both.buffer(ByteBuffer.allocate(4))
        repeat(1_000) { both.change(dyes, ByteBuffer.allocate(4)) }
        both.change(hats, ByteBuffer.allocate(4))
        assertTrue(both.ready())
        assertEquals(1_001, hand.asked.size)
        assertEquals(listOf("change 100", "change 101"), chip.asked)
    }

    @Test fun `what the chip can't read is told where he is drawn`() {
        val chip = object : Gl by Fake(100) {
            override fun program(name: String, vertex: String, fragment: String, inputs: List<String>): Int = throw IllegalStateException("No")
        }
        val both = BothGl(Fake(0), chip)
        both.program("a", "", "", emptyList())
        assertThrows(IllegalStateException::class.java) { both.ready() }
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
        assertTrue(both.ready())
        for (onChip in listOf(false, true)) {
            both.onChip = onChip
            assertEquals(!onChip, both.apart)
            both.use(program)
            both.set(jaw, FloatArray(1))
            both.draw(Gl.Shape.Points, layout, 0, 1)
        }
        both.change(buffer, ByteBuffer.allocate(4))
        assertTrue(both.ready())
        assertEquals(listOf("layout [2] 0", "use 0", "set 1", "draw 3", "change 2"), hand.asked)
        assertEquals(listOf("layout [101] 0", "use 100", "draw 102", "change 101"), chip.asked)
    }
}
