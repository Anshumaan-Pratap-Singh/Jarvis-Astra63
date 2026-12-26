package dev.jarvis.astra63.core.things

import dev.jarvis.astra63.core.visual.Spot3
import java.util.stream.IntStream
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

// Solid things that are put together from a few round and flat pieces, like something made of clay. Each piece only knows
// how far any place is from its surface. That is enough to melt pieces into each other, to find places all over the
// surface of the whole, and to know which way it faces there. x goes to the right, y up and z towards the owner.

/**
 * Places on the surface of something solid: where each is, which way the surface faces there, and its colour as 0xRRGGBB.
 *
 * @property apart About how far one is from the next.
 */
class Cloud(val at: FloatArray, val ways: FloatArray, val colours: IntArray, val apart: Float) {
    val size get() = colours.size
}

/** What a piece does to those before it: more of it, less of it, or only another colour where both are. */
internal enum class Job { Adds, Cuts, Stains }

/** One piece. [far] says how far a place is from its surface, below zero inside. */
internal abstract class Piece(val colour: Int, val melt: Double, val job: Job) {
    abstract fun far(x: Double, y: Double, z: Double): Double

    /** A ball around all of it, so that most places needn't ask it. */
    var middleX = 0.0; var middleY = 0.0; var middleZ = 0.0
    var reach = 0.0
}

/** Three numbers in one, for the few places where a new object costs nothing. */
private fun long(x: Double, y: Double, z: Double) = sqrt(x * x + y * y + z * z)

private class Egg(colour: Int, melt: Double, job: Job, private val rx: Double, private val ry: Double, private val rz: Double) : Piece(colour, melt, job) {
    private val round = rx == ry && ry == rz
    override fun far(x: Double, y: Double, z: Double): Double {
        if (round) return long(x, y, z) - rx
        val k = long(x / rx, y / ry, z / rz)
        val slope = long(x / (rx * rx), y / (ry * ry), z / (rz * rz))
        return if (slope < 1e-9) -min(rx, min(ry, rz)) else k * (k - 1) / slope
    }
}

/** A round body between two places, with a radius at each of them. */
private class Limb(colour: Int, melt: Double, job: Job, private val a: Spot3, b: Spot3, private val r1: Double, private val r2: Double) : Piece(colour, melt, job) {
    private val way = b - a
    private val l2 = max(way dot way, 1e-12)
    private val rr = r1 - r2
    private val a2 = l2 - rr * rr
    private val il2 = 1 / l2
    override fun far(x: Double, y: Double, z: Double): Double {
        val px = x - a.x; val py = y - a.y; val pz = z - a.z
        val along = px * way.x + py * way.y + pz * way.z
        val rest = along - l2
        val ox = px * l2 - way.x * along; val oy = py * l2 - way.y * along; val oz = pz * l2 - way.z * along
        val x2 = ox * ox + oy * oy + oz * oz
        val y2 = along * along * l2
        val z2 = rest * rest * l2
        val k = (if (rr < 0) -1 else if (rr > 0) 1 else 0) * rr * rr * x2
        return when {
            (if (rest < 0) -1 else 1) * a2 * z2 > k -> sqrt(x2 + z2) * il2 - r2
            (if (along < 0) -1 else 1) * a2 * y2 < k -> sqrt(x2 + y2) * il2 - r1
            else -> (sqrt(max(0.0, x2 * a2 * il2)) + along * rr) * il2 - r1
        }
    }
}

private class Brick(colour: Int, melt: Double, job: Job, private val hx: Double, private val hy: Double, private val hz: Double, private val round: Double) : Piece(colour, melt, job) {
    override fun far(x: Double, y: Double, z: Double): Double {
        val qx = abs(x) - hx + round; val qy = abs(y) - hy + round; val qz = abs(z) - hz + round
        return long(max(qx, 0.0), max(qy, 0.0), max(qz, 0.0)) + min(max(qx, max(qy, qz)), 0.0) - round
    }
}

private class Hoop(colour: Int, melt: Double, job: Job, private val big: Double, private val small: Double) : Piece(colour, melt, job) {
    override fun far(x: Double, y: Double, z: Double) = hypot(hypot(x, z) - big, y) - small
}

/** An outline of straight lines. How far a place in its plane is from it, below zero inside. Unless it is [closed], the line from its end to its start is no edge. */
private class Outline(private val points: DoubleArray, private val closed: Boolean = true) {
    fun far(x: Double, y: Double): Double {
        var least = Double.MAX_VALUE
        var inside = false
        var j = points.size - 2
        for (i in points.indices step 2) {
            val ax = points[i]; val ay = points[i + 1]; val bx = points[j]; val by = points[j + 1]
            val ex = bx - ax; val ey = by - ay; val wx = x - ax; val wy = y - ay
            if (closed || i > 0) {
                val k = ((wx * ex + wy * ey) / max(ex * ex + ey * ey, 1e-12)).coerceIn(0.0, 1.0)
                val dx = wx - ex * k; val dy = wy - ey * k
                least = min(least, dx * dx + dy * dy)
            }
            if ((ay > y) != (by > y) && x < (bx - ax) * (y - ay) / (by - ay) + ax) inside = !inside
            j = i
        }
        return if (inside) -sqrt(least) else sqrt(least)
    }
}

/** An outline that is turned once about the upright. Its first numbers are how far out a place is, and its second how high. */
private class Turned(colour: Int, melt: Double, job: Job, private val outline: Outline, private val round: Double) : Piece(colour, melt, job) {
    override fun far(x: Double, y: Double, z: Double) = outline.far(hypot(x, z), y) - round
}

/** An outline with some thickness, and an edge that may be thinner than its middle. */
private class Slab(colour: Int, melt: Double, job: Job, private val outline: Outline, private val half: Double, private val round: Double, private val bend: Double) : Piece(colour, melt, job) {
    override fun far(x: Double, y: Double, z: Double): Double {
        val a = outline.far(x, y) + round
        val b = abs(z - bend * x * x) - half + round
        return min(max(a, b), 0.0) + hypot(max(a, 0.0), max(b, 0.0)) - round
    }
}

/** A piece that is turned and has its place somewhere, on one side or on both. */
private class Laid(val of: Piece, private val at: Spot3, private val m: DoubleArray, private val both: Boolean) : Piece(of.colour, of.melt, of.job) {
    override fun far(x: Double, y: Double, z: Double): Double {
        val px = (if (both) abs(x) else x) - at.x; val py = y - at.y; val pz = z - at.z
        return of.far(m[0] * px + m[1] * py + m[2] * pz, m[3] * px + m[4] * py + m[5] * pz, m[6] * px + m[7] * py + m[8] * pz)
    }
}

/** A solid thing. What [build] adds later lies over what came before, where they touch. */
internal class Model(build: Model.() -> Unit) {
    private val pieces = ArrayList<Piece>()
    private var colour = 0xB8C4D6
    private var melt = 0.0
    private var twice = false
    private var job = Job.Adds

    /** Everything that is added from now on has this colour. */
    fun paint(rgb: Int) { colour = rgb }

    /** Pieces that are added from now on flow into the ones before, over about this far. */
    fun melt(over: Double) { melt = over }

    /** Everything inside is there once more on the other side, as in a mirror. */
    inline fun both(add: () -> Unit) { val was = twice; twice = true; add(); twice = was }

    /** Takes away what is inside, instead of adding it. */
    inline fun cut(add: () -> Unit) { val was = job; job = Job.Cuts; add(); job = was }

    /** Only colours what is already there. */
    inline fun stain(add: () -> Unit) { val was = job; job = Job.Stains; add(); job = was }

    /** Turns are in degrees: first about the upright, then up or down, and then to its side. */
    private fun lay(piece: Piece, x: Double, y: Double, z: Double, reach: Double, turn: Double = 0.0, lean: Double = 0.0, roll: Double = 0.0) {
        val a = Math.toRadians(lean); val b = Math.toRadians(turn); val c = Math.toRadians(roll)
        val ca = cos(a); val sa = sin(a); val cb = cos(b); val sb = sin(b); val cc = cos(c); val sc = sin(c)
        // The columns are where its own directions point to, so the rows bring a place back to it.
        val right = Spot3(cb * cc + sb * sa * sc, ca * sc, -sb * cc + cb * sa * sc)
        val up = Spot3(-cb * sc + sb * sa * cc, ca * cc, sb * sc + cb * sa * cc)
        val near = Spot3(sb * ca, -sa, cb * ca)
        pieces += Laid(piece, Spot3(x, y, z), doubleArrayOf(right.x, right.y, right.z, up.x, up.y, up.z, near.x, near.y, near.z), twice).also {
            it.middleX = if (twice) 0.0 else x; it.middleY = y; it.middleZ = z; it.reach = reach + if (twice) abs(x) else 0.0
        }
    }

    fun ball(x: Double, y: Double, z: Double, radius: Double) = lay(Egg(colour, melt, job, radius, radius, radius), x, y, z, radius)

    /** [wide], [tall] and [deep] are from its middle to its surface. */
    fun egg(x: Double, y: Double, z: Double, wide: Double, tall: Double, deep: Double, turn: Double = 0.0, lean: Double = 0.0, roll: Double = 0.0) =
        lay(Egg(colour, melt, job, wide, tall, deep), x, y, z, max(wide, max(tall, deep)), turn, lean, roll)

    /** A round body through places, each with x, y, z and its radius there. */
    fun limb(vararg through: Double) {
        for (i in 0 until through.size - 4 step 4) {
            val a = Spot3(through[i], through[i + 1], through[i + 2]); val b = Spot3(through[i + 4], through[i + 5], through[i + 6])
            val middle = (a + b) * 0.5
            lay(Limb(colour, melt, job, a - middle, b - middle, through[i + 3], through[i + 7]), middle.x, middle.y, middle.z, (b - a).size / 2 + max(through[i + 3], through[i + 7]))
        }
    }

    /** The same, but in a soft curve through all the places. */
    fun tail(vararg through: Double, steps: Int = 6) {
        val n = through.size / 4
        fun at(i: Int, k: Int) = through[i.coerceIn(0, n - 1) * 4 + k]
        val out = ArrayList<Double>()
        for (i in 0 until n - 1) for (s in 0 until steps) {
            val t = s.toDouble() / steps
            for (k in 0..3) out += 0.5 * (2 * at(i, k) + (at(i + 1, k) - at(i - 1, k)) * t + (2 * at(i - 1, k) - 5 * at(i, k) + 4 * at(i + 1, k) - at(i + 2, k)) * t * t + (-at(i - 1, k) + 3 * at(i, k) - 3 * at(i + 1, k) + at(i + 2, k)) * t * t * t)
        }
        for (k in 0..3) out += at(n - 1, k)
        limb(*out.toDoubleArray())
    }

    /** [wide], [tall] and [deep] are the whole of it. */
    fun block(x: Double, y: Double, z: Double, wide: Double, tall: Double, deep: Double, round: Double = 0.02, turn: Double = 0.0, lean: Double = 0.0, roll: Double = 0.0) =
        lay(Brick(colour, melt, job, wide / 2, tall / 2, deep / 2, round), x, y, z, long(wide, tall, deep) / 2, turn, lean, roll)

    /** An upright one lies flat like a plate on a table, until it is turned. */
    fun ring(x: Double, y: Double, z: Double, big: Double, small: Double, turn: Double = 0.0, lean: Double = 0.0, roll: Double = 0.0) =
        lay(Hoop(colour, melt, job, big, small), x, y, z, big + small, turn, lean, roll)

    /** A thing from the potter's wheel: pairs of how far out and how high, all the way round it and back to the middle. */
    fun turned(x: Double, y: Double, z: Double, vararg outline: Double, soft: Boolean = false, round: Double = 0.0, turn: Double = 0.0, lean: Double = 0.0, roll: Double = 0.0) {
        var half = outline.toList().chunked(2)
        // Every corner is cut off twice, and only the ends stay where they are.
        if (soft) repeat(2) { half = listOf(half.first()) + half.zipWithNext { a, b -> listOf(List(2) { a[it] * 0.75 + b[it] * 0.25 }, List(2) { a[it] * 0.25 + b[it] * 0.75 }) }.flatten() + listOf(half.last()) }
        // One that begins and ends in the middle is closed there, and that is no edge.
        val open = half.first()[0] == 0.0 && half.last()[0] == 0.0
        val reach = half.maxOf { hypot(it[0], it[1]) } + round
        lay(Turned(colour, melt, job, Outline(half.flatten().toDoubleArray(), closed = !open), round), x, y, z, reach, turn, lean, roll)
    }

    fun can(x: Double, y: Double, z: Double, radius: Double, tall: Double, top: Double = radius, round: Double = 0.0, turn: Double = 0.0, lean: Double = 0.0, roll: Double = 0.0) =
        turned(x, y, z, 0.0, -tall / 2 + round, radius - round, -tall / 2 + round, max(top - round, 1e-4), tall / 2 - round, 0.0, tall / 2 - round, round = round, turn = turn, lean = lean, roll = roll)

    /** A flat thing: pairs of x and y all the way round. [bend] draws its sides towards the owner. */
    fun slab(x: Double, y: Double, z: Double, thick: Double, vararg outline: Double, turn: Double = 0.0, lean: Double = 0.0, roll: Double = 0.0, bend: Double = 0.0) {
        val reach = outline.toList().chunked(2).maxOf { hypot(it[0], it[1]) } + thick
        lay(Slab(colour, melt, job, Outline(outline), thick / 2, thick * 0.45, bend), x, y, z, reach * (1 + abs(bend) * reach), turn, lean, roll)
    }

    init { build() }

    // ---- The whole of it ----

    /** Where all of it is. */
    private val low = DoubleArray(3) { Double.MAX_VALUE }
    private val high = DoubleArray(3) { -Double.MAX_VALUE }

    init {
        for (piece in pieces) if (piece.job == Job.Adds) for ((k, at) in doubleArrayOf(piece.middleX, piece.middleY, piece.middleZ).withIndex()) {
            low[k] = min(low[k], at - piece.reach); high[k] = max(high[k], at + piece.reach)
        }
    }

    private val all = pieces.toTypedArray()

    /** How far a place is from the surface, below zero inside. */
    fun far(x: Double, y: Double, z: Double) = if (x < low[0] - 1 || x > high[0] + 1 || y < low[1] - 1 || y > high[1] + 1 || z < low[2] - 1 || z > high[2] + 1) 1.0 else far(all, x, y, z)

    /** The same, but only [near] are asked. */
    private fun far(near: Array<Piece>, x: Double, y: Double, z: Double): Double {
        var far = 1e9
        for (piece in near) when (piece.job) {
            // One that is too far away can't change anything.
            Job.Adds -> if (long(x - piece.middleX, y - piece.middleY, z - piece.middleZ) - piece.reach < far + piece.melt) far = joined(far, piece.far(x, y, z), piece.melt)
            Job.Cuts -> far = max(far, -piece.far(x, y, z))
            Job.Stains -> {}
        }
        return far
    }

    private fun joined(a: Double, b: Double, melt: Double): Double {
        if (melt <= 0.0) return min(a, b)
        val h = max(melt - abs(a - b), 0.0) / melt
        return min(a, b) - h * h * melt * 0.25
    }

    /** The colour of a place on the surface, softly between two pieces that melt into each other. */
    private fun colour(near: Array<Piece>, x: Double, y: Double, z: Double): Int {
        var far = 1e9
        val rgb = DoubleArray(3)
        fun mix(colour: Int, share: Double) { for (k in 0..2) rgb[k] += ((colour shr (16 - 8 * k) and 255) - rgb[k]) * share }
        for (piece in near) {
            val d = piece.far(x, y, z)
            when (piece.job) {
                Job.Adds -> {
                    mix(piece.colour, if (piece.melt <= 0.0) (if (d <= far + 1e-3) 1.0 else 0.0) else ((far - d) / piece.melt * 1.6 + 0.5).coerceIn(0.0, 1.0))
                    far = joined(far, d, piece.melt)
                }
                Job.Cuts -> if (-d > far - 1e-3) { far = max(far, -d); mix(piece.colour, 1.0) }
                Job.Stains -> mix(piece.colour, if (piece.melt <= 0.0) (if (d < 0) 1.0 else 0.0) else (0.5 - d / piece.melt).coerceIn(0.0, 1.0))
            }
        }
        return (rgb[0].toInt().coerceIn(0, 255) shl 16) or (rgb[1].toInt().coerceIn(0, 255) shl 8) or rgb[2].toInt().coerceIn(0, 255)
    }

    /** Which way the surface faces, and in [into] 3 how steeply the distance changes there. */
    private fun way(near: Array<Piece>, x: Double, y: Double, z: Double, into: DoubleArray) {
        val a = far(near, x + STEP, y - STEP, z - STEP); val b = far(near, x - STEP, y - STEP, z + STEP); val c = far(near, x - STEP, y + STEP, z - STEP); val d = far(near, x + STEP, y + STEP, z + STEP)
        into[0] = a - b - c + d; into[1] = -a - b + c + d; into[2] = -a + b - c + d
        val size = max(long(into[0], into[1], into[2]), 1e-12)
        for (k in 0..2) into[k] /= size
        into[3] = size / (4 * STEP)
    }

    /** A small box that the surface goes through, and the pieces that can matter in it. */
    private class Cell(val x: Double, val y: Double, val z: Double, val near: Array<Piece>)

    /** [many] places spread evenly over the surface, no two of them close together. The same thing always gives the same ones. */
    fun cloud(many: Int): Cloud {
        val size = DoubleArray(3) { high[it] - low[it] }
        val cell = max(size[0], max(size[1], size[2])) / CELLS
        val cells = cells(size, cell)
        if (cells.isEmpty()) return Cloud(FloatArray(0), FloatArray(0), IntArray(0), 1f)
        // How many tries meet the surface says how large it is, and that says how far apart the places can be.
        val area = tries(cells, cell, 0, 1).sumOf { it.size / 4 }.coerceAtLeast(1) * cells.size * cell * cell * cell / (TRIES * 2 * SHELL * cell)
        val taken = Taken(low, size, 0.70 * sqrt(area / many), many)
        val spots = DoubleArray(many * 3); val from = arrayOfNulls<Cell>(many)
        var n = 0
        var round = 0
        val rounds = many * 60 / (TRIES * 4) + 1
        while (n < many && round < rounds) {
            // In the end the gaps get so rare that anything goes.
            val close = if (round > rounds * 2 / 3) 0.6 else 1.0
            for (found in tries(cells, cell, round++ * 4, 4)) for (i in found.indices step 4) {
                if (n == many || !taken.take(found[i], found[i + 1], found[i + 2], close)) continue
                found.copyInto(spots, n * 3, i, i + 3)
                from[n++] = cells[found[i + 3].toInt()]
            }
        }
        val at = FloatArray(n * 3) { spots[it].toFloat() }; val ways = FloatArray(n * 3); val colours = IntArray(n)
        shared(n / TRIES + 1) { part ->
            val way = DoubleArray(4)
            for (i in part * TRIES until min(n, (part + 1) * TRIES)) {
                val near = from[i]!!.near; val x = spots[i * 3]; val y = spots[i * 3 + 1]; val z = spots[i * 3 + 2]
                way(near, x, y, z, way)
                for (k in 0..2) ways[i * 3 + k] = way[k].toFloat()
                colours[i] = colour(near, x, y, z)
            }
        }
        return Cloud(at, ways, colours, sqrt(area / many).toFloat())
    }

    /** All small boxes with a part of the surface in them, and with the pieces that it can belong to. */
    private fun cells(size: DoubleArray, cell: Double): List<Cell> {
        val corner = cell * sqrt(3.0) / 2
        val count = IntArray(3) { ceil(size[it] / cell).toInt().coerceAtLeast(1) }
        val found = Array(count[0]) { ArrayList<Cell>() }
        shared(count[0]) { i ->
            val apart = DoubleArray(all.size)
            for (j in 0 until count[1]) for (k in 0 until count[2]) {
                val x = low[0] + (i + 0.5) * cell; val y = low[1] + (j + 0.5) * cell; val z = low[2] + (k + 0.5) * cell
                val far = far(all, x, y, z)
                if (abs(far) > corner * 1.6) continue
                for ((n, piece) in all.withIndex()) {
                    val least = long(x - piece.middleX, y - piece.middleY, z - piece.middleZ) - piece.reach
                    apart[n] = if (least > corner * 4 + piece.melt) least else piece.far(x, y, z)
                }
                found[i] += Cell(x - cell / 2, y - cell / 2, z - cell / 2, all.filterIndexed { n, piece -> apart[n] < abs(far) + corner * 2.4 + piece.melt }.toTypedArray())
            }
        }
        return found.flatMap { it }
    }

    /** Tries [TRIES] places for each of [many] parts, one cell after another, and brings them to the surface: x, y, z and the cell of each that is on it. */
    private fun tries(cells: List<Cell>, cell: Double, first: Int, many: Int): List<DoubleArray> {
        val out = Array(many) { DoubleArray(0) }
        shared(many) { part ->
            val luck = Random(first + part + 7)
            val found = DoubleArray(TRIES * 4)
            val way = DoubleArray(4)
            var n = 0
            for (turn in 0 until TRIES) {
                val number = (((first + part).toLong() * TRIES + turn) * STRIDE % cells.size).toInt()
                val from = cells[number]; val near = from.near
                var x = from.x + luck.nextDouble() * cell; var y = from.y + luck.nextDouble() * cell; var z = from.z + luck.nextDouble() * cell
                var far = far(near, x, y, z)
                if (abs(far) > SHELL * cell * 1.5) continue
                way(near, x, y, z, way)
                // A shell that is equally thick everywhere has the same number of places for every part of the surface.
                if (way[3] < 0.05 || abs(far) > SHELL * cell * way[3]) continue
                for (again in 0..2) {
                    val by = far / max(way[3], 0.3)
                    x -= way[0] * by; y -= way[1] * by; z -= way[2] * by
                    far = far(near, x, y, z)
                    if (abs(far) < cell * 0.004) break
                    if (again < 2) way(near, x, y, z, way)
                }
                if (abs(far) > cell * 0.05) continue
                found[n * 4] = x; found[n * 4 + 1] = y; found[n * 4 + 2] = z; found[n++ * 4 + 3] = number.toDouble()
            }
            out[part] = found.copyOf(n * 4)
        }
        return out.asList()
    }

    /** Does [parts] of a work on as many threads as there are. */
    private inline fun shared(parts: Int, crossinline work: (Int) -> Unit) = IntStream.range(0, parts).parallel().forEach { work(it) }

    private companion object {
        const val STEP = 0.0012
        const val CELLS = 26
        const val TRIES = 6000

        /** How thick the shell is to both sides of the surface in which places are looked for, as a share of a cell. */
        const val SHELL = 0.16

        /** Prime, so that it comes to every cell, one far from the other. */
        const val STRIDE = 7919L
    }
}

/** Which places are already taken. Nothing else may come closer to them than [space]. */
private class Taken(private val low: DoubleArray, size: DoubleArray, private val space: Double, many: Int) {
    private val row = (size[0] / space).toLong() + 3
    private val layer = row * ((size[1] / space).toLong() + 3)
    private val first = IntArray(Integer.highestOneBit(many * 2) * 2) { -1 }
    private val next = IntArray(many)
    private val at = DoubleArray(many * 3)
    private var n = 0

    private fun box(i: Long, j: Long, k: Long) = ((i + j * row + k * layer) * 0x9E3779B1L ushr 7).toInt() and first.size - 1

    fun take(x: Double, y: Double, z: Double, close: Double): Boolean {
        val i = ((x - low[0]) / space).toLong(); val j = ((y - low[1]) / space).toLong(); val k = ((z - low[2]) / space).toLong()
        val least = space * space * close * close
        for (a in -1..1) for (b in -1..1) for (c in -1..1) {
            var other = first[box(i + a, j + b, k + c)]
            while (other >= 0) {
                val dx = at[other * 3] - x; val dy = at[other * 3 + 1] - y; val dz = at[other * 3 + 2] - z
                if (dx * dx + dy * dy + dz * dz < least) return false
                other = next[other]
            }
        }
        val box = box(i, j, k)
        next[n] = first[box]; first[box] = n
        at[n * 3] = x; at[n * 3 + 1] = y; at[n * 3 + 2] = z
        n++
        return true
    }
}
