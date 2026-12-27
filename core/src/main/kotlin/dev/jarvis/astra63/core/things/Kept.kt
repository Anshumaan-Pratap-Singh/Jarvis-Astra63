package dev.jarvis.astra63.core.things

import java.io.InputStream
import java.nio.ByteBuffer
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Real things. Each was made or scanned by somebody who lets others use it, was looked at by hand, and is kept as the small
// boxes that its surface goes through. How they are made is in tools/things.

/**
 * One of them. [names] are the words for it, the first of them its own. [written] is there for what has a name of its own, such
 * as "the Colosseum" or "Mars", and for what is never one of many, such as "bamboo".
 */
internal class Kept(val names: List<String>, val written: String?, private val file: String) {
    fun cloud(many: Int) = checkNotNull(opened(file)).use(::KeptBoxes).cloud(many)
}

/** Those that can be found by name. Each line of the list is a file, how it is written behind a "=" if that isn't plain, and the names. */
internal val KEPT: Map<String, Kept> by lazy {
    buildMap {
        val lines = opened("names.txt")?.bufferedReader()?.use { it.readLines() }.orEmpty()
        for (line in lines) {
            val (file, names) = line.split('|', limit = 2).takeIf { it.size == 2 } ?: continue
            val (written, words) = names.split('|').partition { it.startsWith("=") }
            val kept = Kept(words, written.firstOrNull()?.drop(1), "$file.thing")
            for (name in kept.names) putIfAbsent(name, kept)
        }
    }
}

/**
 * Who made each of them, in the order of their names. Reads a file, so don't call it where the app draws. Most licences ask
 * for the maker's name, what it is called there, the licence and that it was changed.
 */
fun makersOfThings(): List<String> = opened("credits.txt")?.bufferedReader()?.use { it.readLines() }.orEmpty().filter(String::isNotBlank)

private fun opened(file: String): InputStream? = Kept::class.java.getResourceAsStream("/things/$file")

/**
 * The boxes of one file. It begins with "T1", how many boxes there are along each side, how many colours, and how many boxes
 * the surface goes through. After the colours all else is squeezed: which boxes those are, as a tree of eighths, which of
 * them are seen from both sides, and for each which way the surface faces, its colour, and how far it is from the middle.
 */
private class KeptBoxes(from: InputStream) {
    private val along: Int
    private val colours: IntArray
    private val where: IntArray
    private val both: ByteArray
    private val facing: ByteArray
    private val colour: ByteArray
    private val off: ByteArray

    init {
        val head = ByteBuffer.wrap(from.exactly(8))
        require(head.get() == 'T'.code.toByte() && head.get() == '1'.code.toByte())
        along = head.get().toInt() and 255
        val many = head.get().toInt() and 255
        val count = head.int
        val paint = from.exactly(many * 3)
        colours = IntArray(many) { (paint[it * 3].toInt() and 255 shl 16) or (paint[it * 3 + 1].toInt() and 255 shl 8) or (paint[it * 3 + 2].toInt() and 255) }
        val rest = InflaterInputStream(from, Inflater(true))
        var level = IntArray(1)
        repeat(LEVELS) {
            val parts = rest.exactly(level.size)
            val next = IntArray(parts.sumOf { Integer.bitCount(it.toInt() and 255) })
            var n = 0
            for (i in level.indices) for (k in 0..7) if (parts[i].toInt() shr k and 1 == 1) next[n++] = level[i] shl 3 or k
            level = next
        }
        require(level.size == count)
        where = level
        both = rest.exactly((count + 7) / 8)
        facing = rest.exactly(count)
        colour = rest.exactly(count)
        off = rest.exactly((count + 1) / 2)
    }

    private fun both(i: Int) = both[i shr 3].toInt() shr (7 - (i and 7)) and 1 == 1

    /** About [many] dots, as evenly as the boxes allow. Several share a box, each on its own part of the surface there. */
    fun cloud(many: Int): Cloud {
        val sides = where.indices.count { both(it) } + where.size
        val each = (many + sides / 2) / sides.coerceAtLeast(1)
        val per = each.coerceAtLeast(1)
        // With fewer dots than boxes some boxes go, spread over all of it.
        val step = if (each >= 1) 1.0 else sides / many.toDouble()
        val at = FloatArray(sides * per * 3); val ways = FloatArray(at.size); val shown = IntArray(sides * per)
        val box = 2f / along
        var n = 0; var side = 0; var next = 0.0
        val way = FloatArray(3)
        for (i in where.indices) {
            face(facing[i].toInt() and 255, way)
            val (nx, ny, nz) = way
            val out = ((off[i shr 1].toInt() shr (if (i and 1 == 0) 4 else 0) and 15) - 8) / 7f * 0.866f * box
            val x = (part(where[i], 2) + 0.5f) * box - 1 + nx * out
            val y = (part(where[i], 1) + 0.5f) * box - 1 + ny * out
            val z = (part(where[i], 0) + 0.5f) * box - 1 + nz * out
            // Two directions along the surface.
            var ax = if (abs(ny) < 0.9f) nz else 0f; var ay = if (abs(ny) < 0.9f) 0f else -nz; var az = if (abs(ny) < 0.9f) -nx else ny
            val size = 1 / sqrt(ax * ax + ay * ay + az * az); ax *= size; ay *= size; az *= size
            val bx = ny * az - nz * ay; val by = nz * ax - nx * az; val bz = nx * ay - ny * ax
            for (s in 0..if (both(i)) 1 else 0) {
                if (side++ < next) continue
                next += step
                val sign = 1 - 2 * s
                for (k in 0 until per) {
                    val angle = 6.2831855f * (k / per.toFloat() + (i * 0.618034f) % 1f)
                    val far = if (per == 1) 0f else box * SPREAD * (0.8f + 0.4f * ((i * 7 + k) * 0.7548777f % 1f))
                    val a = cos(angle) * far; val b = sin(angle) * far
                    at[n * 3] = x + ax * a + bx * b; at[n * 3 + 1] = y + ay * a + by * b; at[n * 3 + 2] = z + az * a + bz * b
                    ways[n * 3] = nx * sign; ways[n * 3 + 1] = ny * sign; ways[n * 3 + 2] = nz * sign
                    shown[n++] = colours[colour[i].toInt() and 255]
                }
            }
        }
        // They are drawn from the first to the last, and sometimes not to the end, so none of its parts may come last.
        val order = IntArray(n) { ((it * STRIDE) % n).toInt() }.takeIf { STRIDE % n != 0L && gcd(STRIDE, n.toLong()) == 1L } ?: IntArray(n) { it }
        return Cloud(
            FloatArray(n * 3) { at[order[it / 3] * 3 + it % 3] }, FloatArray(n * 3) { ways[order[it / 3] * 3 + it % 3] }, IntArray(n) { shown[order[it]] },
            box * sqrt(min(1f, sides.toFloat() / n)) * (if (step > 1) sqrt(step).toFloat() else 1f),
        )
    }

    private companion object {
        /** There are at most 256 boxes along each side. */
        const val LEVELS = 8

        /** How far from the middle of a box its dots lie, as a share of its width. */
        const val SPREAD = 0.42f
        const val STRIDE = 7_919L

        /** Every third binary digit of [spot], beginning with [first]. */
        fun part(spot: Int, first: Int): Int {
            var value = 0
            for (k in 0 until LEVELS) value = value or (spot shr (3 * k + first) and 1 shl k)
            return value
        }

        /** Unfolds one of 256 directions. */
        fun face(packed: Int, into: FloatArray) {
            var x = (packed shr 4) / 7.5f - 1; var y = (packed and 15) / 7.5f - 1
            val z = 1 - abs(x) - abs(y); val over = maxOf(-z, 0f)
            x -= if (x >= 0) over else -over; y -= if (y >= 0) over else -over
            val size = 1 / sqrt(x * x + y * y + z * z)
            into[0] = x * size; into[1] = y * size; into[2] = z * size
        }

        tailrec fun gcd(a: Long, b: Long): Long = if (b == 0L) a else gcd(b, a % b)
    }
}

private fun InputStream.exactly(many: Int): ByteArray {
    val bytes = ByteArray(many)
    var n = 0
    while (n < many) { val more = read(bytes, n, many - n); check(more > 0) { "It ends too soon" }; n += more }
    return bytes
}
