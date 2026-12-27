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
        assertFalse("it wasn't slow", turns.lost(48.0))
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

    /** Draws for so many seconds, while the language model works on the chip if it is [shared], with these shares of late pictures. Says how much of the time the chip drew, and how often they changed. */
    private fun Turns.share(seconds: Int, chip: Double, hand: Double, from: Double = 0.0, shared: Boolean = true, always: Boolean = false): Pair<Double, Int> {
        var on = 0
        var changes = 0
        var sum = 0.0
        val frames = seconds * 60
        repeat(frames) {
            val ms = from + it * 16.6
            if (choose(ms, free = true, always, shared)) changes++
            if (onChip) on++
            sum += if (onChip) chip else hand
            val late = sum >= 1
            if (late) sum -= 1
            took(if (shared) 30.0 else 8.0, ms, late)
        }
        return on.toDouble() / frames to changes
    }

    @Test fun `the chip keeps him while the language model works too, as long as he comes in time`() {
        val (share, changes) = Turns().share(60, chip = 0.05, hand = 1.0)
        assertEquals(1.0, share, 0.0)
        assertEquals(1, changes)
    }

    @Test fun `the processor takes over from a chip that is too busy`() {
        val (share, _) = Turns().share(120, chip = 0.6, hand = 0.0)
        assertTrue("$share", share < 0.1)
    }

    @Test fun `while both are too busy he stays with the better one, and doesn't go back and forth`() {
        val (share, changes) = Turns().share(120, chip = 0.4, hand = 1.0)
        assertTrue("$share", share > 0.95)
        assertTrue("$changes", changes < 10)
    }

    @Test fun `alone on the chip he doesn't stay with a processor that is slower still`() {
        // The owner's phone with preview 45: 45% late on the processor, and it kept him for the whole test.
        for (always in listOf(false, true)) {
            val turns = Turns()
            val (share, changes) = turns.share(120, chip = 0.35, hand = 0.45, shared = false, always = always)
            assertTrue("$share", share > 0.9)
            assertTrue("$changes", changes < 8)
            assertTrue(turns.why, "late" in turns.why)
        }
    }

    @Test fun `alone on the chip a processor that is better keeps him`() {
        val (share, _) = Turns().share(120, chip = 0.6, hand = 0.0, shared = false)
        assertTrue("$share", share < 0.1)
    }

    @Test fun `when the chip draws in another way it is tried at once`() {
        val turns = Turns()
        turns.share(2, chip = 1.0, hand = 0.0, shared = false)
        assertFalse(turns.onChip)
        assertTrue(turns.lost(2_000.0))
        turns.again()
        assertFalse(turns.lost(2_000.0))
        assertTrue(turns.choose(2_000.0, free = true))
    }

    @Test fun `a chip that was busy for a moment soon has him again`() {
        val turns = Turns()
        turns.share(2, chip = 1.0, hand = 0.0)
        assertFalse(turns.onChip)
        val (share, _) = turns.share(20, chip = 0.0, hand = 0.0, from = 2_000.0)
        assertTrue("$share", share > 0.7)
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
