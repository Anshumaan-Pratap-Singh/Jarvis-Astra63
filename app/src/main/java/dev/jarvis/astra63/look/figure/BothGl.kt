package dev.jarvis.astra63.look.figure

import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicInteger

/**
 * Draws with [hand] or with [chip], whichever is chosen. Everything is made for both, so that the next frame can always
 * come from the other one. Every number that it gives out stands for a pair, and starts at 1.
 *
 * The chip takes long to read a shader, so [later] does that on another thread. Until everything is there, [hand] draws.
 */
internal class BothGl(private val hand: Gl, private val chip: Gl, private val later: (() -> Unit) -> Unit = { it() }) : Gl {
    private class Pair(val hand: Int) {
        @Volatile var chip = 0
        fun on(onChip: Boolean) = if (onChip) chip else hand
    }

    private class Pairs {
        private val all = ArrayList<Pair>()
        val size get() = all.size
        fun add(hand: Int) = Pair(hand).also { all += it }
        fun of(number: Int, onChip: Boolean) = if (number == 0) 0 else all[number - 1].on(onChip)
        fun at(number: Int) = if (number == 0) null else all[number - 1]
    }

    /** What the other thread still has to do, and what went wrong there. */
    private val waiting = AtomicInteger()
    @Volatile private var fault: IllegalStateException? = null

    /** What only the thread that draws can do for the chip, once the rest is there. */
    private val last = ArrayList<() -> Unit>()

    /** The newest bytes of buffers that the chip has old ones of. It may not draw for minutes while they go on changing. */
    private val newer = LinkedHashMap<Int, ByteBuffer>()

    private fun aside(work: () -> Unit) {
        waiting.incrementAndGet()
        later {
            try {
                if (fault == null) work()
            } catch (error: IllegalStateException) {
                fault = error
            } finally {
                waiting.decrementAndGet()
            }
        }
    }

    /** The chip has everything that it needs to draw. Throws [IllegalStateException] when it can't read the shaders. */
    fun ready(): Boolean {
        if (waiting.get() > 0) return false
        fault?.let { throw it }
        for (work in last) work()
        last.clear()
        for ((buffer, bytes) in newer) chip.change(buffers.of(buffer, true), bytes)
        newer.clear()
        return true
    }

    private val programs = Pairs()
    private val places = Pairs()
    private val buffers = Pairs()
    private val layouts = Pairs()

    var onChip = false
    private val now get() = if (onChip) chip else hand
    override val apart get() = !onChip

    override fun program(name: String, vertex: String, fragment: String, inputs: List<String>): Int {
        val pair = programs.add(hand.program(name, vertex, fragment, inputs))
        aside { pair.chip = chip.program(name, vertex, fragment, inputs) }
        return programs.size
    }

    override fun place(program: Int, name: String): Int {
        val pair = places.add(hand.place(programs.of(program, false), name))
        val owner = programs.at(program)
        aside { pair.chip = chip.place(owner?.chip ?: 0, name) }
        return places.size
    }

    override fun use(program: Int) = now.use(programs.of(program, onChip))

    /** One of the two may not need the number at all. */
    override fun set(place: Int, values: FloatArray) {
        val there = places.of(place, onChip)
        if (there >= 0) now.set(there, values)
    }

    override fun buffer(bytes: ByteBuffer, corners: Boolean): Int {
        val pair = buffers.add(hand.buffer(bytes, corners))
        aside { pair.chip = chip.buffer(bytes, corners) }
        return buffers.size
    }

    override fun change(buffer: Int, bytes: ByteBuffer) {
        hand.change(buffers.of(buffer, false), bytes)
        newer[buffer] = bytes
    }

    override fun layout(sources: List<Source>, corners: Int): Int {
        fun theirs(onChip: Boolean) = sources.map { Source(buffers.of(it.buffer, onChip), it.stride, it.inputs, it.each) }
        val pair = layouts.add(hand.layout(theirs(false), buffers.of(corners, false)))
        last += { pair.chip = chip.layout(theirs(true), buffers.of(corners, true)) }
        return layouts.size
    }

    override fun draw(shape: Gl.Shape, layout: Int, first: Int, count: Int) = now.draw(shape, layouts.of(layout, onChip), first, count)
    override fun corners(layout: Int, count: Int, copies: Int) = now.corners(layouts.of(layout, onChip), count, copies)
    override fun blend(on: Boolean) = now.blend(on)
    override fun depth(test: Boolean, write: Boolean) = now.depth(test, write)
    override fun begin(width: Int, height: Int) = now.begin(width, height)
    override fun end() = now.end()
}

/**
 * When the chip draws and when the processor does. The chip has him, also while the language model works on it, and loses
 * him for a while when it turns out to be slow, when his pictures come late, or when it draws nothing. While both are too
 * busy for him, he stays with the one that is late less often, whether the language model works or not.
 */
internal class Turns {
    var onChip = false
        private set
    private var seen = 0
    private var late = 0
    private var spent = 0.0
    private var refused = 0.0
    private var crowded = 0.0
    private var behind = 0.0
    private var blank = 0.0
    private var patience = FIRST_PATIENCE_MS
    private var shared = false

    /** While the language model works on the chip: the share of late pictures when it was last left, and for how long the next try waits. */
    private var chipLate = 0.0

    /** The same share on the processor meanwhile, which holds until [known]. */
    private var handLate = 0.0
    private var known = 0.0
    private var rest = FIRST_REST_MS

    /** The same three while the chip is his alone. */
    private var aloneChip = 0.0
    private var aloneHand = 0.0
    private var aloneKnown = 0.0

    /** Why the chip lost him last, for the speed test. */
    var why = ""
        private set

    /**
     * Before a frame at [ms]. True when the other one draws from now on. With [always] the chip keeps him however long each
     * picture takes it, as long as they come in time. [shared] says that the language model works on it as well.
     */
    fun choose(ms: Double, free: Boolean, always: Boolean = false, shared: Boolean = false): Boolean {
        if (shared != this.shared) {
            this.shared = shared
            begin()
        }
        val chip = free && ms >= blank && (always || ms >= refused) && ms >= behind && !(shared && ms < crowded)
        if (chip == onChip) return false
        onChip = chip
        begin()
        return true
    }

    private fun begin() {
        seen = 0
        late = 0
        spent = 0.0
    }

    /** The last frame took so long, with the wait for the chip, and may have come [late]. The first ones are always slow. */
    fun took(ms: Double, now: Double, late: Boolean = false) {
        // Only a processor that has him because the chip was slow has to show that it does better.
        if (!onChip && !shared && now >= maxOf(refused, behind)) return
        seen++
        if (seen <= WARMING) return
        spent += ms
        if (late) this.late++
        // The processor first has to find out how many points it can draw in time. See [Work].
        val group = if (!onChip && !shared) TRIED_LONG else TRIED
        if (seen < WARMING + group && (this.late < MOST_LATE || !onChip || now < if (shared) known else aloneKnown)) return
        val tooLate = this.late >= MOST_LATE
        val share = this.late.toDouble() / (seen - WARMING)
        when {
            !onChip && !shared -> if (share >= aloneChip) {
                refused = now
                behind = now
                aloneHand = share
                aloneKnown = now + KNOWN_MS
                patience = FIRST_PATIENCE_MS
            }
            // The processor is no better, so he goes back at once, and doesn't come here again for a while.
            !onChip -> if (share >= chipLate) {
                crowded = now
                handLate = share
                known = now + KNOWN_MS
            }
            // How long a picture takes says nothing while it waits behind the steps of the language model.
            shared -> if (tooLate && (now >= known || share > handLate + 0.1)) {
                chipLate = share
                crowded = now + rest
                rest = (rest * 2).coerceAtMost(LONGEST_REST_MS)
                why = "${this.late} of ${seen - WARMING} pictures late beside the model"
            } else if (!tooLate) rest = FIRST_REST_MS
            (tooLate || spent / (seen - WARMING) > MOST_MS) && (now >= aloneKnown || share > aloneHand + 0.1) -> {
                // A chip that was only slow, and not late, still has to be beaten clearly.
                aloneChip = maxOf(share, 0.1)
                why = if (tooLate) "${this.late} of ${seen - WARMING} pictures late" else "${(spent / (seen - WARMING)).toInt()} ms a picture"
                if (tooLate) behind = now + patience else refused = now + patience
                patience *= 4
            }
        }
        begin()
        seen = WARMING
    }

    /** At [now] the chip may not have him, because it was slow, late or drew nothing. */
    fun lost(now: Double) = now < maxOf(refused, behind, blank) || shared && now < crowded

    /** The chip draws in another way from now on, so what is known about it no longer holds. */
    fun again() {
        refused = 0.0
        behind = 0.0
        crowded = 0.0
        blank = 0.0
        patience = FIRST_PATIENCE_MS
    }

    /** The chip has left the whole picture empty, without a word. Then it doesn't get him however much the owner wants it. */
    fun sawNothing(now: Double) {
        why = "it drew nothing"
        blank = now + patience
        patience *= 4
    }

    private companion object {
        const val WARMING = 5
        const val TRIED = 15
        const val TRIED_LONG = 90
        const val MOST_LATE = 4
        const val MOST_MS = 22
        const val FIRST_PATIENCE_MS = 60_000.0
        const val FIRST_REST_MS = 4_000.0
        const val LONGEST_REST_MS = 60_000.0
        const val KNOWN_MS = 60_000.0
    }
}
