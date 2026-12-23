package dev.jarvis.astra63.look.figure

import java.nio.ByteBuffer

/**
 * Draws with [hand] or with [chip], whichever is chosen. Everything is made for both, so that the next frame can always
 * come from the other one. Every number that it gives out stands for a pair, and starts at 1.
 */
internal class BothGl(private val hand: Gl, private val chip: Gl) : Gl {
    private class Pairs {
        private val all = ArrayList<IntArray>()
        fun add(hand: Int, chip: Int): Int {
            all += intArrayOf(hand, chip)
            return all.size
        }
        fun of(number: Int, onChip: Boolean) = if (number == 0) 0 else all[number - 1][if (onChip) 1 else 0]
    }

    private val programs = Pairs()
    private val places = Pairs()
    private val buffers = Pairs()
    private val layouts = Pairs()

    var onChip = false
    private val now get() = if (onChip) chip else hand
    override val apart get() = !onChip

    override fun program(name: String, vertex: String, fragment: String, inputs: List<String>) =
        programs.add(hand.program(name, vertex, fragment, inputs), chip.program(name, vertex, fragment, inputs))

    override fun place(program: Int, name: String): Int {
        val mine = hand.place(programs.of(program, false), name)
        val its = chip.place(programs.of(program, true), name)
        return if (mine < 0 && its < 0) -1 else places.add(mine, its)
    }

    override fun use(program: Int) = now.use(programs.of(program, onChip))

    /** One of the two may not need the number at all. */
    override fun set(place: Int, values: FloatArray) {
        val there = places.of(place, onChip)
        if (there >= 0) now.set(there, values)
    }

    override fun buffer(bytes: ByteBuffer, corners: Boolean) = buffers.add(hand.buffer(bytes, corners), chip.buffer(bytes, corners))

    override fun change(buffer: Int, bytes: ByteBuffer) {
        hand.change(buffers.of(buffer, false), bytes)
        chip.change(buffers.of(buffer, true), bytes)
    }

    override fun layout(sources: List<Source>, corners: Int): Int {
        fun theirs(onChip: Boolean) = sources.map { Source(buffers.of(it.buffer, onChip), it.stride, it.inputs, it.each) }
        return layouts.add(hand.layout(theirs(false), buffers.of(corners, false)), chip.layout(theirs(true), buffers.of(corners, true)))
    }

    override fun draw(shape: Gl.Shape, layout: Int, first: Int, count: Int) = now.draw(shape, layouts.of(layout, onChip), first, count)
    override fun corners(layout: Int, count: Int, copies: Int) = now.corners(layouts.of(layout, onChip), count, copies)
    override fun blend(on: Boolean) = now.blend(on)
    override fun depth(test: Boolean, write: Boolean) = now.depth(test, write)
    override fun begin(width: Int, height: Int) = now.begin(width, height)
    override fun end() = now.end()
}

/**
 * When the chip draws and when the processor does. The chip only gets him while it is free, and loses him for a while
 * when it turns out to be slow.
 */
internal class Turns {
    var onChip = false
        private set
    private var seen = 0
    private var spent = 0.0
    private var refused = 0.0
    private var patience = FIRST_PATIENCE_MS

    /** Before a frame at [ms]. True when the other one draws from now on. */
    fun choose(ms: Double, free: Boolean): Boolean {
        val chip = free && ms >= refused
        if (chip == onChip) return false
        onChip = chip
        seen = 0
        spent = 0.0
        return true
    }

    /** The last frame took so long, with the wait for the chip. The first ones are always slow. */
    fun took(ms: Double, now: Double) {
        if (!onChip) return
        seen++
        if (seen <= WARMING) return
        spent += ms
        if (seen < WARMING + TRIED) return
        if (spent / TRIED > MOST_MS) {
            refused = now + patience
            patience *= 4
        }
        seen = WARMING
        spent = 0.0
    }

    private companion object {
        const val WARMING = 5
        const val TRIED = 15
        const val MOST_MS = 22
        const val FIRST_PATIENCE_MS = 60_000.0
    }
}
