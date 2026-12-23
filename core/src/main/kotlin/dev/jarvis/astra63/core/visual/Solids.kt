package dev.jarvis.astra63.core.visual

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

// Turns solid things into marks: where the owner looks from, how the light falls, and what lies in front of what.

/** The names under which [Frame.touch] keeps how the owner turned a picture. A formula cannot use them. */
internal const val TURNED = "#turn"
internal const val TILTED = "#tilt"
internal const val HOLD = "#hold"
internal const val HOLD_X = "#holdx"
internal const val HOLD_Y = "#holdy"
internal const val HOLD_TURN = "#holdturn"
internal const val HOLD_TILT = "#holdtilt"
internal const val PIN_X = "#pinx"
internal const val PIN_Y = "#piny"

/** How many times closer the owner has come with two fingers. For [Moment.values]. */
const val ZOOM = "#zoom"

/** What [ZOOM] may be. */
val ZOOMS = 0.6..5.0

/** A place or a direction: to the right, away from the owner, and up. */
internal class Spot3(val x: Double, val y: Double, val z: Double) {
    operator fun plus(o: Spot3) = Spot3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Spot3) = Spot3(x - o.x, y - o.y, z - o.z)
    operator fun times(by: Double) = Spot3(x * by, y * by, z * by)
    infix fun dot(o: Spot3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Spot3) = Spot3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    val size get() = sqrt(x * x + y * y + z * z)
    val unit get() = size.let { if (it < 1e-12) Spot3(0.0, 0.0, 1.0) else this * (1 / it) }
    val real get() = x.isFinite() && y.isFinite() && z.isFinite()
}

/**
 * Where the owner looks from.
 *
 * @param turn How far the scene is turned about its upright, in radians.
 * @param tilt How high the owner looks from: 0 is level with it, and a quarter turn is from straight above.
 * @param middle The place that stays in the middle, which is drawn at [atX], [atY].
 * @param scale How many dp one unit is, in the middle.
 * @param reach How far the scene goes from its middle, which sets how much nearer things are larger.
 */
internal class Camera(turn: Double, tilt: Double, private val middle: Spot3, val atX: Double, val atY: Double, val scale: Double, reach: Double) {
    private val ct = cos(turn); private val st = sin(turn)
    private val ci = cos(tilt); private val si = sin(tilt)
    private val far = 5.5 * max(reach, 1e-9)

    /** A direction as the owner sees it: right, up, and towards them. */
    fun seen(of: Spot3): Spot3 {
        val x = of.x * ct - of.y * st
        val y = of.x * st + of.y * ct
        return Spot3(x, of.z * ci + y * si, of.z * si - y * ci)
    }

    fun place(of: Spot3): Seen {
        val at = seen(of - middle)
        val near = far / max(far - at.z, far * 0.15)
        return Seen((atX + at.x * scale * near).toFloat(), (atY - at.y * scale * near).toFloat(), at.z, near.toFloat())
    }
}

/** A place on the screen, how near it is, and how much larger that makes things there. */
internal class Seen(val x: Float, val y: Float, val near: Double, val grows: Float)

/** From the upper left, and from the owner's side. */
private val LIGHT = Spot3(-0.42, 0.66, 0.62).unit

/** How bright a surface is that faces [way], as the owner sees it. */
internal fun lit(way: Spot3): Float {
    val straight = max(0.0, way dot LIGHT)
    val shine = straight * straight
    return (-0.52 + 0.86 * straight + 0.24 * shine * shine * shine * shine).toFloat()
}

/** Collects solid things and draws the farthest first. */
internal class Pile(private val camera: Camera, private val sheet: Sheet) {
    private var corners = FloatArray(6 * 512)
    private var light = FloatArray(3 * 512)
    private var from = ByteArray(3 * 512)
    private var to = ByteArray(3 * 512)
    private var mix = FloatArray(3 * 512)
    private var alphas = FloatArray(512)
    private var parts = IntArray(512)
    private var triangles = 0

    private val others = ArrayList<Mark>()
    private var order = LongArray(1024)
    private var count = 0

    val full get() = triangles >= MOST_TRIANGLES

    private fun put(near: Double, index: Int) {
        if (count == order.size) order = order.copyOf(count * 2)
        // Farthest first. The number keeps things of the same depth in the order they came.
        order[count++] = ((near / RANGE).coerceIn(-1.0, 1.0) * 1_000_000_000).toLong() * (1L shl 32) + index
    }

    /** How deep the scene is, for sorting. */
    private val RANGE = 1e6 / camera.scale

    fun mark(near: Double, mark: Mark) { others += mark; put(near, OTHER + others.size - 1) }

    /** One corner of a surface. */
    class Corner(val at: Seen, val light: Float, val ink: Ink, val next: Ink = ink, val mix: Float = 0f)

    fun triangle(part: Int, alpha: Float, a: Corner, b: Corner, c: Corner, lift: Double = 0.0, near: Double = (a.at.near + b.at.near + c.at.near) / 3) {
        if (full) return
        val t = triangles++
        if (t == parts.size) {
            val size = t * 2
            corners = corners.copyOf(6 * size); light = light.copyOf(3 * size); mix = mix.copyOf(3 * size)
            from = from.copyOf(3 * size); to = to.copyOf(3 * size); alphas = alphas.copyOf(size); parts = parts.copyOf(size)
        }
        parts[t] = part
        alphas[t] = alpha
        fun corner(i: Int, of: Corner) {
            corners[6 * t + 2 * i] = of.at.x; corners[6 * t + 2 * i + 1] = of.at.y
            light[3 * t + i] = of.light; mix[3 * t + i] = of.mix
            from[3 * t + i] = of.ink.ordinal.toByte(); to[3 * t + i] = of.next.ordinal.toByte()
        }
        corner(0, a); corner(1, b); corner(2, c)
        put(near + lift, t)
    }

    /** Whether the corners go round against the clock on the screen, so that the owner sees the front. */
    fun faces(a: Seen, b: Seen, c: Seen) = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x) < 0

    fun draw() {
        java.util.Arrays.sort(order, 0, count)
        var i = 0
        while (i < count) {
            val index = order[i].toInt()
            if (index >= OTHER) { sheet.add(others[index - OTHER]); i++; continue }
            var end = i
            while (end < count) {
                val next = order[end].toInt()
                if (next >= OTHER || alphas[next] != alphas[index]) break
                end++
            }
            val run = end - i
            val points = FloatArray(6 * run)
            val bright = FloatArray(3 * run); val share = FloatArray(3 * run)
            val one = ByteArray(3 * run); val two = ByteArray(3 * run)
            for (k in 0 until run) {
                val t = order[i + k].toInt()
                System.arraycopy(corners, 6 * t, points, 6 * k, 6)
                System.arraycopy(light, 3 * t, bright, 3 * k, 3)
                System.arraycopy(mix, 3 * t, share, 3 * k, 3)
                System.arraycopy(from, 3 * t, one, 3 * k, 3)
                System.arraycopy(to, 3 * t, two, 3 * k, 3)
            }
            sheet.add(Mesh(parts[index], points, one, two, share, bright, alphas[index]))
            i = end
        }
    }

    private companion object {
        const val OTHER = 1 shl 28
        const val MOST_TRIANGLES = 9_000
    }
}

/** Builds solid shapes out of triangles. [part], [ink] and [alpha] are the same for a whole shape. */
internal class Builder(private val pile: Pile, private val camera: Camera, private val part: Int, private val ink: Ink, private val alpha: Float) {
    private fun corner(at: Spot3, way: Spot3) = Pile.Corner(camera.place(at), lit(camera.seen(way)), ink)

    fun ball(at: Spot3, radius: Double) {
        val seen = camera.place(at)
        val r = (radius * camera.scale * seen.grows).toFloat()
        if (r > 0.3f && r.isFinite() && at.real) pile.mark(seen.near, Disc(part, ink, seen.x, seen.y, r, ball = true, alpha = alpha))
    }

    /** A flat face with its corners against the clock, seen from outside. */
    fun face(points: List<Spot3>, twoSided: Boolean = false, lift: Double = 0.0) {
        if (points.size < 3 || points.any { !it.real }) return
        val way = ((points[1] - points[0]) cross (points[2] - points[0])).unit
        val seen = points.map(camera::place)
        val front = pile.faces(seen[0], seen[1], seen[2])
        if (!front && !twoSided) return
        val light = lit(camera.seen(if (front) way else way * -1.0))
        val all = seen.map { Pile.Corner(it, light, ink) }
        // A face is in front or behind as a whole.
        val near = seen.sumOf { it.near } / seen.size
        for (i in 1 until all.size - 1) pile.triangle(part, alpha, all[0], all[i], all[i + 1], lift, near)
    }

    /** A patch bent round a shape. [at] gives a place and the way it faces for u and v from 0 to 1. */
    private inline fun bent(across: Int, along: Int, lift: Double = 0.0, at: (Double, Double) -> Pair<Spot3, Spot3>) {
        var last: List<Pile.Corner>? = null
        for (j in 0..along) {
            val row = List(across + 1) { i -> at(i.toDouble() / across, j.toDouble() / along).let { (place, way) -> corner(place, way) } }
            last?.let { low ->
                for (i in 0 until across) {
                    if (pile.faces(low[i].at, low[i + 1].at, row[i + 1].at)) pile.triangle(part, alpha, low[i], low[i + 1], row[i + 1], lift)
                    if (pile.faces(low[i].at, row[i + 1].at, row[i].at)) pile.triangle(part, alpha, low[i], row[i + 1], row[i], lift)
                }
            }
            last = row
        }
    }

    /**
     * A round body along a line, such as a cylinder, a cone or a rod. [low] and [high] are its radius at both ends.
     */
    fun round(from: Spot3, to: Spot3, low: Double, high: Double, sides: Int = 28, caps: Boolean = true) {
        if (!from.real || !to.real || !(max(low, high) > 0)) return
        val way = to - from
        val long = way.size
        if (long < 1e-12) return
        val up = way * (1 / long)
        val side = (if (abs(up.z) < 0.9) up cross Spot3(0.0, 0.0, 1.0) else up cross Spot3(1.0, 0.0, 0.0)).unit
        val other = up cross side
        fun rim(u: Double) = side * cos(2 * PI * u) + other * sin(2 * PI * u)
        val slope = (low - high) / long
        val pieces = if (sides > 12) 5 else 1
        bent(sides, pieces) { u, v -> rim(u).let { (from + it * (low + (high - low) * v) + way * v) to (it + up * slope).unit } }
        if (!caps) return
        if (low > 1e-9) face(List(sides) { from + rim(-it.toDouble() / sides) * low })
        if (high > 1e-9) face(List(sides) { to + rim(it.toDouble() / sides) * high })
    }

    fun torus(at: Spot3, lean: Double, radius: Double, tube: Double) {
        fun leaned(of: Spot3) = Spot3(of.x * cos(lean) - of.z * sin(lean), of.y, of.x * sin(lean) + of.z * cos(lean))
        bent(40, 14) { u, v ->
            val a = 2 * PI * u; val b = 2 * PI * v
            val way = Spot3(cos(b) * cos(a), cos(b) * sin(a), sin(b))
            (at + leaned(Spot3(radius * cos(a), radius * sin(a), 0.0) + way * tube)) to leaned(way)
        }
    }

    fun block(at: Spot3, wide: Double, deep: Double, high: Double, by: Double) {
        val c = cos(by); val s = sin(by)
        fun corner(x: Int, y: Int, z: Int): Spot3 { val px = x * wide / 2; val py = y * deep / 2; return at + Spot3(px * c - py * s, px * s + py * c, z * high / 2) }
        face(listOf(corner(-1, -1, 1), corner(1, -1, 1), corner(1, 1, 1), corner(-1, 1, 1)))
        face(listOf(corner(-1, 1, -1), corner(1, 1, -1), corner(1, -1, -1), corner(-1, -1, -1)))
        face(listOf(corner(-1, -1, -1), corner(1, -1, -1), corner(1, -1, 1), corner(-1, -1, 1)))
        face(listOf(corner(1, -1, -1), corner(1, 1, -1), corner(1, 1, 1), corner(1, -1, 1)))
        face(listOf(corner(1, 1, -1), corner(-1, 1, -1), corner(-1, 1, 1), corner(1, 1, 1)))
        face(listOf(corner(-1, 1, -1), corner(-1, -1, -1), corner(-1, -1, 1), corner(-1, 1, 1)))
    }

    fun pyramid(at: Spot3, wide: Double, high: Double, by: Double) {
        val foot = List(4) { i -> (PI / 4 + i * PI / 2 + by).let { at + Spot3(cos(it), sin(it), 0.0) * (wide / sqrt(2.0)) } }
        val top = at + Spot3(0.0, 0.0, high)
        face(foot.reversed())
        for (i in 0..3) face(listOf(foot[i], foot[(i + 1) % 4], top))
    }

    /** A tube through [points]. A gap is a place that is not real. */
    fun tube(points: List<Spot3>, radius: Double, sides: Int, dashed: Boolean = false) {
        var i = 0
        while (i < points.size) {
            while (i < points.size && !points[i].real) i++
            var end = i
            while (end < points.size && points[end].real) end++
            if (end - i >= 2) piece(points.subList(i, end), radius, sides, dashed)
            i = end
        }
    }

    private fun piece(points: List<Spot3>, radius: Double, sides: Int, dashed: Boolean) {
        var side: Spot3? = null
        var last: List<Pile.Corner>? = null
        for (i in points.indices) {
            val way = (points[min(i + 1, points.size - 1)] - points[max(i - 1, 0)]).unit
            val before = side
            // The side of the piece before, made square to this piece, so that the tube never twists.
            val next = if (before == null) (if (abs(way.z) < 0.9) way cross Spot3(0.0, 0.0, 1.0) else way cross Spot3(1.0, 0.0, 0.0)).unit else (before - way * (before dot way)).unit
            side = next
            val other = way cross next
            val row = List(sides) { k -> (2 * PI * k / sides).let { next * cos(it) + other * sin(it) }.let { corner(points[i] + it * radius, it) } }
            last?.let { low ->
                if (!dashed || i % 4 < 2) for (k in 0 until sides) {
                    val n = (k + 1) % sides
                    if (pile.faces(low[k].at, low[n].at, row[n].at)) pile.triangle(part, alpha, low[k], low[n], row[n])
                    if (pile.faces(low[k].at, row[n].at, row[k].at)) pile.triangle(part, alpha, low[k], row[n], row[k])
                }
            }
            last = row
        }
        if (!dashed) for (end in listOf(points.first(), points.last())) ball(end, radius)
    }

    /** A thin line that is always equally thin, in short pieces so that it can pass behind things. */
    fun line(points: List<Spot3>, width: Float, dashed: Boolean = false, strength: Float = 1f, lift: Double = 0.0) {
        val step = max(1, points.size / 40)
        var i = 0
        while (i < points.size - 1) {
            val end = min(points.size - 1, i + step)
            if ((i..end).all { points[it].real } && (!dashed || i / step % 2 == 0)) {
                val seen = (i..end).map { camera.place(points[it]) }
                val flat = FloatArray(2 * seen.size) { k -> if (k % 2 == 0) seen[k / 2].x else seen[k / 2].y }
                if ((2 until flat.size step 2).any { hypot(flat[it] - flat[it - 2], flat[it + 1] - flat[it - 1]) > 0.05f }) {
                    pile.mark(seen.sumOf { it.near } / seen.size + lift, Stroke(part, ink, flat, width, alpha = alpha * strength))
                }
            }
            i = end
        }
    }

    /** z over a square of ground, with a colour for its height. */
    fun surface(heights: Array<DoubleArray>, at: (Int, Int, Double) -> Spot3, tone: (Double) -> Triple<Ink, Ink, Float>) {
        val rows = heights.size; val columns = heights[0].size
        val places = Array(rows) { j -> Array(columns) { i -> heights[j][i].takeIf { it.isFinite() }?.let { at(i, j, it) } } }
        fun way(i: Int, j: Int): Spot3 {
            val here = places[j][i]!!
            val left = places[j].getOrNull(i - 1) ?: here; val right = places[j].getOrNull(i + 1) ?: here
            val low = places.getOrNull(j - 1)?.get(i) ?: here; val high = places.getOrNull(j + 1)?.get(i) ?: here
            return ((right - left) cross (high - low)).unit
        }
        val corners = Array(rows) { j -> Array(columns) { i ->
            places[j][i]?.let { place ->
                val seen = camera.seen(way(i, j))
                val (one, two, share) = tone(heights[j][i])
                // The owner sees the underside as clearly as the top.
                Pile.Corner(camera.place(place), lit(if (seen.z < 0) seen * -1.0 else seen) * 0.8f + if (i % 4 == 0 || j % 4 == 0) -0.09f else 0.04f, one, two, share)
            }
        } }
        for (j in 0 until rows - 1) for (i in 0 until columns - 1) {
            val a = corners[j][i]; val b = corners[j][i + 1]; val c = corners[j + 1][i + 1]; val d = corners[j + 1][i]
            if (a != null && b != null && c != null) pile.triangle(part, alpha, a, b, c)
            if (a != null && c != null && d != null) pile.triangle(part, alpha, a, c, d)
        }
    }
}
