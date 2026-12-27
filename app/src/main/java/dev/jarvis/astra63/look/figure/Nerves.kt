package dev.jarvis.astra63.look.figure

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The living tissue that everything in the app is a part of. Whoever is there is its largest cell. The seven places are
 * cells too, tied to it by nerves, and the voice runs along all of them. Everything is made of dots that touch each other,
 * so that the processor and the graphics chip draw it with the same few steps.
 */
internal class Nerves(private val gl: Gl, files: Files) {
    private val thread = Shader(gl, files, "nerve", "at", "side", "e", "way", "luck", "thick")
    private val axon = Shader(gl, files, "axon", "place")
    private val body = Shader(gl, files, "cell", "at", "kind")
    private val halo = Shader(gl, files, "halo", "at", "kind")
    private val nerveDials = Dials()
    private val axonDials = Dials()
    private val bodyDials = Dials()
    private val haloDials = Dials()

    /** Some dots, and where they lie. */
    private inner class Heap(values: FloatArray, vararg inputs: Pair<String, Int>) {
        val many = values.size / inputs.sumOf { it.second }
        private val layout = gl.layout(listOf(gl.floatSource(values, *inputs)))
        fun draw(count: Int = many) = gl.draw(Gl.Shape.Points, layout, 0, min(count, many))
    }

    private fun arms(seed: Double, count: Int, forks: Int, own: Boolean, grain: Float) =
        Heap(grown(seed, count, forks, own, grain), "at" to 3, "side" to 3, "e" to 1, "way" to 1, "luck" to 1, "thick" to 1)

    private val large = arms(3.7, 11, 6, own = true, grain = 1 / 240f)

    /** The arms of the cell of each place, in as many dots as there are points for them on the screen when it is so large. */
    private val small = List(PLACES) { i -> SIZES.map { r -> lazy(LazyThreadSafetyMode.NONE) { arms((i + 1) * 5.31, 7, 2, own = false, grain = 0.6f / r) } } }
    private val web = Heap(woven(), "at" to 3, "side" to 3, "e" to 1, "way" to 1, "luck" to 1, "thick" to 1)

    /** A nerve in its sheath, in dots that lie so far apart that they fit a short one up to those that fit a long one. */
    private val sheaths = SHEATHS.map { long ->
        // Its edges come first, so that what is drawn last is its middle.
        Heap(listOf(-1f, 1f, -0.5f, 0.5f, 0f).flatMap { e -> (0 until long).flatMap { listOf(it / (long - 1f), e) } }.toFloatArray(), "place" to 2)
    }
    private val discs = Heap(
        floatArrayOf(0f, 0f, 1f, 0f, 0f, 0f, 0.86f, 1f, 0.10f, 0.06f, 0.46f, 2f, 0.15f, 0.10f, 0.17f, 3f),
        "at" to 3, "kind" to 1,
    )
    private val still = Place()

    /** Where each of the places is, how large its cell, how much it is lit up and how much of it there is, and how fast it moves. */
    private val cells = Array(PLACES) { FloatArray(5) }
    private val speeds = Array(PLACES) { FloatArray(2) }
    private var placed = false
    private val goal = FloatArray(5)
    private val tint = FloatArray(3)

    /** What the shaders of all of this know. */
    private fun each(work: (Dials) -> Unit) {
        work(nerveDials)
        work(axonDials)
        work(bodyDials)
        work(haloDials)
    }

    /**
     * @param behind What is behind all of it, which what is far away sinks into.
     * @param calm Between these there is room for it, in dp from the top. Below the second there are words to read, and above the first there are a few.
     */
    fun begin(wide: Float, high: Float, ratio: Float, time: Float, feel: Feel, behind: FloatArray, calm: FloatArray) {
        each {
            it.set("room", wide, high)
            it.set("ratio", ratio)
            it.set("t", time)
            it.set("w", feel.hear, max(feel.think, feel.load * 0.7f), feel.search, feel.speak)
            it.set("quiet", calm[0], calm[1], 0.35f, 0f)
            behind.copyInto(it.of("behind", 3))
            feel.heard.copyInto(it.of("heard", BallFigure.HEARD))
        }
        gl.blend(true)
        gl.depth(test = false, write = false)
    }

    /**
     * Moves the cells to where they belong.
     *
     * @param wanted Five numbers for each of them, as [cells] has them, or null when they are only somewhere round him.
     * @param room Where the part of the screen begins that is his, and how wide it is.
     * @param me His middle and his reach in dp.
     */
    fun move(dt: Float, time: Float, wanted: FloatArray?, room: Pair<Float, Float>, calm: FloatArray, me: FloatArray, still: Boolean) {
        val top = calm[0]
        val bottom = calm[1]
        for ((i, cell) in cells.withIndex()) {
            if (wanted != null) wanted.copyInto(goal, 0, i * 5, i * 5 + 5)
            else {
                goal[0] = room.first + SPOTS[i * 2] * room.second
                goal[1] = top + SPOTS[i * 2 + 1] * (bottom - top)
                goal[2] = if (i % 3 == 1) 11f else 9f
                goal[3] = 0f
                // Where he is there is no room for them.
                goal[4] = 0.60f * ramp(hypot(goal[0] - me[0], goal[1] - me[1]) / me[2].coerceAtLeast(1f), 0.75f, 0.95f) * ramp(bottom - top, 180f, 260f)
            }
            if (!placed || still) goal.copyInto(cell)
            else {
                val steps = ceil(dt / 0.012f).toInt().coerceAtLeast(1)
                val h = dt / steps
                val pull = 46f - i * 3
                for (axis in 0..1) {
                    val to = goal[axis] + if (axis == 0) 4 * sin(time * 0.6f + i * 2.1f) else 3 * cos(time * 0.5f + i * 1.7f)
                    repeat(steps) {
                        speeds[i][axis] += ((to - cell[axis]) * pull - speeds[i][axis] * 2 * sqrt(pull) * 0.86f) * h
                        cell[axis] += speeds[i][axis] * h
                    }
                }
                for (k in 2..4) cell[k] += (goal[k] - cell[k]) * (1 - exp(-dt * if (k == 3) 12 else 5))
            }
        }
        placed = true
    }

    /** The fine web far behind, with [power] of it to be seen. */
    fun web(wide: Float, high: Float, time: Float, own: FloatArray, tone: FloatArray, power: Float) {
        if (power < 0.02f) return
        for (k in 0..2) nerveDials.of("tint", 3)[k] = tone[k] * 0.75f + own[k] * 0.25f
        // It is woven for a screen of a usual shape, and drawn as wide or as high as this one is.
        nerveDials.set("me", 0f, 0f, max(wide / WOVEN_WIDE, high / WOVEN_HIGH))
        nerveDials.set("pose", 1f, 0.006f * sin(time * 0.21f), 1f, 0f)
        nerveDials.set("be", 1f)
        nerveDials.set("sways", 0f)
        nerveDials.set("amount", 0.8f)
        nerveDials.set("see", power)
        thread.use(nerveDials, NOBODY, still)
        web.draw()
    }

    /** The cells of the places and the nerves that tie them to him at [me], whose own colour is [own]. [heard] is his voice, which reaches them one after the other. */
    fun places(time: Float, me: FloatArray, own: FloatArray, feel: Feel, ratio: Float, tied: Float) {
        for ((i, cell) in cells.withIndex()) {
            val see = cell[4]
            if (see < 0.02f) continue
            val lit = lit(i, feel, time)
            tone(i)
            haloDials.set("me", cell[0], cell[1], cell[2] * 3.5f)
            dress(haloDials, lit, see)
            halo.use(haloDials, NOBODY, still)
            discs.draw(1)
        }
        if (tied > 0.02f) for ((i, cell) in cells.withIndex()) {
            if (cell[4] < 0.02f) continue
            val far = hypot(cell[0] - me[0], cell[1] - me[1]).coerceAtLeast(1f)
            val from = me[2] * 0.80f / far
            axonDials.set("body", me[0] + (cell[0] - me[0]) * from, me[1] + (cell[1] - me[1]) * from, cell[0], cell[1])
            val half = if (cell[2] > 12) 2.4f else 1.9f
            axonDials.set("stream", luck(i, 4), half, lit(i, feel, time).coerceAtMost(1f), 0f)
            tone(i)
            own.copyInto(axonDials.of("tint", 3))
            tint.copyInto(axonDials.of("tone", 3))
            axonDials.set("see", min(1f, 0.25f + cell[4] * 0.8f) * tied * ramp(cell[4], 0f, 0.3f))
            axon.use(axonDials, NOBODY, still)
            sheaths.first { it === sheaths.last() || it.many / 5 > far * 1.15f / (half * 0.55f) }.draw()
        }
        nerveDials.set("be", 1f)
        nerveDials.set("sways", 0.045f)
        for ((i, cell) in cells.withIndex()) {
            val see = cell[4]
            if (see < 0.02f || cell[2] < 0.5f) continue
            val lit = lit(i, feel, time)
            tone(i)
            nerveDials.set("me", cell[0], cell[1], cell[2] * (1 + 0.10f * lit))
            val a = 0.16f * sin(time * 0.4f + i)
            nerveDials.set("pose", cos(a), sin(a), cos(a * 1.4f), sin(a * 1.4f))
            dress(nerveDials, lit, see)
            thread.use(nerveDials, NOBODY, still)
            small[i][SIZES.indexOfFirst { cell[2] <= it }.let { if (it < 0) SIZES.lastIndex else it }].value.draw()
            bodyDials.set("me", cell[0], cell[1], cell[2] * (1 + 0.10f * lit))
            dress(bodyDials, lit * 0.6f, see)
            body.use(bodyDials, NOBODY, still)
            discs.draw()
        }
    }

    private fun dress(dials: Dials, lit: Float, see: Float) {
        tint.copyInto(dials.of("tint", 3))
        dials.set("amount", lit)
        dials.set("see", see.coerceAtMost(1f))
    }

    private fun tone(i: Int) {
        for (k in 0..2) tint[k] = (TONES[i] shr (16 - 8 * k) and 255) / 255f
    }

    private fun lit(i: Int, feel: Feel, time: Float) = min(
        1.2f,
        cells[i][3] + 0.9f * (feel.speak * feel.heard[13 + i] + feel.hear * feel.heard[i] + max(feel.think, feel.load) * max(0f, sin(time * 3.1f + i * 2.4f)).pow(6) * 0.8f),
    )

    /** The arms of whoever is at [me], with [be] of them grown and [see] of them to be seen. */
    fun arms(time: Float, me: FloatArray, own: FloatArray, feel: Feel, be: Float, see: Float) {
        if (be < 0.02f || see < 0.02f) return
        nerveDials.set("me", me[0], me[1], me[2])
        nerveDials.set("w", feel.hear, max(feel.think, feel.load * 0.7f), feel.search, feel.speak)
        feel.heard.copyInto(nerveDials.of("heard", BallFigure.HEARD))
        val a = sin(time * 0.27f) * 0.10f + feel.think * sin(time * 1.3f) * 0.08f
        val b = sin(time * 0.4f) * 0.16f
        nerveDials.set("pose", cos(a), sin(a), cos(b), sin(b))
        own.copyInto(nerveDials.of("tint", 3))
        nerveDials.set("amount", 1f)
        nerveDials.set("be", be)
        nerveDials.set("sways", 0.045f)
        nerveDials.set("see", see)
        thread.use(nerveDials, NOBODY, still)
        large.draw()
    }

    companion object {
        const val PLACES = 7

        /** The colours of the places, in the order of [dev.jarvis.astra63.look.Living]: memories, pictures, earlier, alarms, characters, models and settings. */
        val TONES = intArrayOf(0xff4f98, 0xffa233, 0x33bdff, 0x62db84, 0xa77bff, 0xff6f52, 0x3fdcc8)

        /** Where the cells are at home: across the screen, and between the names and the words. */
        private val SPOTS = floatArrayOf(0.10f, 0.12f, 0.93f, 0.19f, 0.05f, 0.62f, 0.95f, 0.70f, 0.17f, 0.95f, 0.80f, 0.97f, 0.05f, 0.36f)
        private val NOBODY = Eye().apply { shape(1f) }

        /** So many dots lie behind each other in a nerve, for short ones up to long ones. */
        private val SHEATHS = intArrayOf(80, 120, 160, 240, 320, 480, 640).toList()

        /** The cells of the places are made for these sizes, in dp: at home, in the menu, and at the top of a place. */
        private val SIZES = listOf(11.5f, 21f, 60f)

        /** So far apart are the dots of an arm, as shares of its thickness, along it and across. */
        private const val ALONG = 0.25
        private const val ACROSS = 0.29
        /** So far from the middle the arms of the largest cell begin. */
        private const val ROOT = 0.42
        private const val WOVEN_WIDE = 411f
        private const val WOVEN_HIGH = 900f

        private fun luck(x: Int, y: Int, z: Int = 0) = luck(x.toDouble(), y.toDouble(), z.toDouble()).toFloat()

        /** A number from 0 to 1 that looks random and is always the same for these. */
        private fun luck(x: Double, y: Double = 0.0, z: Double = 0.0): Double {
            val v = sin(x * 127.1 + y * 311.7 + z * 74.7) * 43758.5453
            return v - floor(v)
        }

        private fun unit(v: DoubleArray): DoubleArray {
            val long = sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]).coerceAtLeast(1e-9)
            return DoubleArray(3) { v[it] / long }
        }

        /** One piece of an arm: from where to where, the way of the piece before it and its own, how thick at both ends, and how far from the cell. */
        private class Piece(val a: DoubleArray, val b: DoubleArray, val was: DoubleArray, val d: DoubleArray, val thick: Double, val thin: Double, val way: Double, val end: Double)

        /** Grows [count] arms that fork, and covers them with dots. The dots of its [own] arms, which are long and bend softly, or of the short ones of a small cell.
         *
         * @param grain How large a point of the screen is beside the cell. Dots any closer than that would only be work.
         */
        private fun grown(seed: Double, count: Int, forks: Int, own: Boolean, grain: Float): FloatArray {
            val arms = List(count) { ArrayList<Piece>() }
            fun add(arm: Int, a: DoubleArray, d: DoubleArray, long: Double, thick: Double, deep: Int, way: Double, s: Double, was: DoubleArray) {
                val b = DoubleArray(3) { a[it] + d[it] * long }
                // The last one runs out to a fine point.
                val end = thick * if (deep == 0) 0.22 else if (own) 0.79 else 0.55
                arms[arm] += Piece(a, b, was, d, thick, end, way, way + long)
                if (deep == 0) return
                val two = if (own) deep % 2 == 1 && luck(s, 5.0, 1.0) > 0.25 else luck(s, 5.0, 1.0) > 0.3
                for (i in 0 until if (two) 2 else 1) {
                    val bend = if (own) (if (two) 1.7 else 0.95) else 1.9
                    val next = unit(DoubleArray(3) { d[it] + (luck(s, i.toDouble(), 2.0 + it) - 0.5) * bend })
                    add(arm, b, next, long * if (own) 0.96 else 0.62 + 0.3 * luck(s, i.toDouble(), 6.0), end * if (own && i > 0) 0.75 else 1.0, deep - 1, way + long, s * 1.7 + i * 3.1 + 1, d)
                }
            }
            for (k in 0 until count) {
                val n = k.toDouble()
                if (own) {
                    val a = (k + 0.5 + (luck(seed, n, 1.0) - 0.5) * 0.5) / count * 2 * PI
                    val d = unit(doubleArrayOf(cos(a), sin(a), (luck(seed, n, 3.0) - 0.6) * 0.5))
                    val thick = 0.10 + 0.04 * luck(seed, n, 8.0)
                    // Its root lies inside, and shows only where the ball sinks in or gets narrow.
                    arms[k] += Piece(DoubleArray(3) { d[it] * ROOT }, DoubleArray(3) { d[it] * 0.84 }, d, d, thick * 0.8, thick, ROOT - 0.84, 0.0)
                    add(k, DoubleArray(3) { d[it] * 0.84 }, d, 0.20 + luck(seed, n, 4.0) * 0.07, thick, forks, 0.0, seed + k * 2.3 + 1, d)
                } else {
                    val y = 1 - 2 * (k + 0.5) / count
                    val a = k * 2.4 + luck(seed, 7.0, 1.0) * 6.3
                    val r = sqrt(1 - y * y)
                    val d = unit(doubleArrayOf(cos(a) * r + (luck(seed, n, 1.0) - 0.5) * 0.5, y + (luck(seed, n, 2.0) - 0.5) * 0.5, sin(a) * r + (luck(seed, n, 3.0) - 0.5) * 0.5))
                    add(k, DoubleArray(3) { d[it] * 0.82 }, d, 0.75 + luck(seed, n, 4.0) * 0.55, 0.25, forks, 0.0, seed + k * 2.3 + 1, d)
                }
            }
            val out = Dots()
            for ((k, arm) in arms.withIndex()) {
                // First its edges and then its middle, so that what is drawn last has no steps in it.
                val rows = sortedMapOf<Double, ArrayList<FloatArray>>(reverseOrder())
                for (piece in arm) {
                    val g = piece.end - piece.way
                    fun at(s: Double): DoubleArray {
                        val s2 = s * s
                        val s3 = s2 * s
                        return DoubleArray(3) { (2 * s3 - 3 * s2 + 1) * piece.a[it] + (s3 - 2 * s2 + s) * g * piece.was[it] + (3 * s2 - 2 * s3) * piece.b[it] + (s3 - s2) * g * piece.d[it] }
                    }
                    val middling = (piece.thick + piece.thin) / 2
                    val half = ceil(middling * 0.86 / max(middling * ACROSS, grain * 1.6)).toInt().coerceAtLeast(1)
                    // Its outline is seen against what is behind it, so the dots there are twice as close.
                    for (edge in listOf(true, false)) {
                        val many = ceil(g / max(middling * if (edge) ALONG / 2 else ALONG, grain.toDouble())).toInt().coerceIn(3, 60)
                        for (j in 0 until many) {
                            val s = j / many.toDouble()
                            val here = at(s)
                            val then = at(s + 0.02)
                            val dx = then[0] - here[0]
                            val dy = then[1] - here[1]
                            val long = hypot(dx, dy).coerceAtLeast(1e-6)
                            // An arm that comes towards the eye is as thick as any other.
                            val thick = piece.thick + (piece.thin - piece.thick) * s
                            for (row in if (edge) listOf(-half, half) else (1 - half until half).toList()) {
                                val e = row / half.toDouble()
                                rows.getOrPut(abs(e)) { ArrayList() } += floatArrayOf(
                                    here[0].toFloat(), here[1].toFloat(), here[2].toFloat(), (-dy / long * thick).toFloat(), (dx / long * thick).toFloat(), 0f,
                                    (e * 0.86).toFloat(), (piece.way + g * s).toFloat(), luck(k.toDouble(), 3.0).toFloat(), (thick * 0.52).toFloat(),
                                )
                            }
                        }
                    }
                }
                for (row in rows.values) for (dot in row) out.add(dot)
            }
            return out.done()
        }

        /** Knots all over the screen, each tied to those that are nearest to it. */
        private fun woven(): FloatArray {
            val knots = List(70) { floatArrayOf(scattered(it, STEP_A) * (WOVEN_WIDE + 60) - 30, scattered(it, STEP_B) * WOVEN_HIGH) }
            val ties = LinkedHashSet<Pair<Int, Int>>()
            for ((i, a) in knots.withIndex()) {
                knots.indices.filter { it != i }.map { it to hypot(a[0] - knots[it][0], a[1] - knots[it][1]) }.filter { it.second < 120 }.sortedBy { it.second }.take(2)
                    .forEach { (j, _) -> ties += min(i, j) to max(i, j) }
            }
            val out = Dots()
            fun dot(x: Float, y: Float, way: Float, luck: Float, thick: Float) = out.add(floatArrayOf(x, -y, 0f, 0f, 0f, 0f, 0f, way, luck, thick))
            for ((n, tie) in ties.withIndex()) {
                val (a, b) = knots[tie.first] to knots[tie.second]
                val long = hypot(b[0] - a[0], b[1] - a[1])
                val bend = (luck(n, 7) - 0.5f) * 0.34f
                val many = (long / 1.05f).toInt()
                for (j in 0..many) {
                    val s = j / many.toFloat()
                    val out_ = bend * sin(s * PI.toFloat())
                    dot(a[0] + (b[0] - a[0]) * s - (b[1] - a[1]) * out_, a[1] + (b[1] - a[1]) * s + (b[0] - a[0]) * out_, s * 1.6f, luck(n, 9), 1.3f)
                }
            }
            for ((i, knot) in knots.withIndex()) dot(knot[0], knot[1], 0.3f, luck(i, 5), 3.6f + 4.2f * luck(i, 4))
            return out.done()
        }

        /** Room for more and more dots. */
        private class Dots {
            private var all = FloatArray(4096)
            private var full = 0
            fun add(dot: FloatArray) {
                if (full + dot.size > all.size) all = all.copyOf(all.size * 2)
                dot.copyInto(all, full)
                full += dot.size
            }

            fun done() = all.copyOf(full)
        }
    }
}
