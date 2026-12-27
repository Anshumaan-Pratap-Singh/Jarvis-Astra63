package dev.jarvis.astra63.core.visual

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.ceil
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

/** How far a picture still has to turn to come to rest after it appeared, from 1 to 0. For [Moment.values]. A finger that takes hold of it sooner goes on from there. */
const val SWING = "#swing"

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

    /** The light, turned the other way instead of everything that it falls on. */
    private val lightX = LIGHT.x * ct + (LIGHT.y * si - LIGHT.z * ci) * st
    private val lightY = -LIGHT.x * st + (LIGHT.y * si - LIGHT.z * ci) * ct
    private val lightZ = LIGHT.y * ci + LIGHT.z * si

    /** How bright a surface is that faces this way, given as a direction of length 1 in the scene. */
    fun light(x: Double, y: Double, z: Double) = glow(x * lightX + y * lightY + z * lightZ)

    /** The same as [place], into four lists, for the thousands of corners that every frame needs. */
    fun place(x: Double, y: Double, z: Double, i: Int, atX: FloatArray, atY: FloatArray, near: DoubleArray) {
        val dx = x - middle.x; val dy = y - middle.y; val dz = z - middle.z
        val away = dx * st + dy * ct
        val towards = dz * si - away * ci
        val grows = scale * far / max(far - towards, far * 0.15)
        atX[i] = (this.atX + (dx * ct - dy * st) * grows).toFloat()
        atY[i] = (this.atY - (dz * ci + away * si) * grows).toFloat()
        near[i] = towards
    }

    /** How many sides something round needs to look round, when it has this [radius] at a place. */
    fun sides(at: Spot3, radius: Double, most: Int): Int {
        val px = radius * scale * place(at).grows
        if (!(px > 0.5)) return min(4, most)
        // No side strays more than a third of a dp from the circle.
        return ceil(PI / acos(max(-1.0, 1 - 0.33 / px))).toInt().coerceIn(min(4, most), most)
    }

    /** The place that is seen at [right], [up] and [towards] the owner of the middle, when they look from very far away. */
    fun back(right: Double, up: Double, towards: Double): Spot3 {
        val away = up * si - towards * ci
        return Spot3(right * ct + away * st, -right * st + away * ct, up * ci + towards * si)
    }

    /** A direction as the owner sees it: right, up, and towards them. */
    fun seen(of: Spot3): Spot3 {
        val x = of.x * ct - of.y * st
        val y = of.x * st + of.y * ct
        return Spot3(x, of.z * ci + y * si, of.z * si - y * ci)
    }

    /** Whether something that faces this way shows the owner its back. */
    fun away(x: Double, y: Double, z: Double) = z * si - (x * st + y * ct) * ci < 0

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
internal fun lit(way: Spot3): Float = glow(way dot LIGHT)

private fun glow(towardsLight: Double): Float {
    val straight = max(0.0, towardsLight)
    val shine = straight * straight
    return (-0.52 + 0.86 * straight + 0.24 * shine * shine * shine * shine).toFloat()
}

/** Collects solid things and draws the farthest first. A [deep] one also remembers how near each corner is, for [each]. */
internal class Pile(private val camera: Camera, private val sheet: Sheet, private val deep: Boolean = false) {
    private var corners = FloatArray(6 * 512)
    private var light = FloatArray(3 * 512)
    private var from = ByteArray(3 * 512)
    private var to = ByteArray(3 * 512)
    private var mix = FloatArray(3 * 512)
    private var alphas = FloatArray(512)
    private var parts = IntArray(512)
    private var nears = DoubleArray(if (deep) 3 * 512 else 0)
    private var triangles = 0

    private val others = ArrayList<Mark>()
    private val nearOthers = ArrayList<Double>()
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

    fun mark(near: Double, mark: Mark) {
        others += mark
        if (deep) nearOthers += near
        put(near, OTHER + others.size - 1)
    }

    /** Hands over all triangles: the places of the corners and how near each is, then the colour, and how much can be seen through it. */
    fun each(take: (corners: DoubleArray, colour: Triple<Ink, Ink, Float>, alpha: Float) -> Unit) {
        val at = DoubleArray(9)
        for (t in 0 until triangles) {
            for (i in 0..2) { at[3 * i] = corners[6 * t + 2 * i].toDouble(); at[3 * i + 1] = corners[6 * t + 2 * i + 1].toDouble(); at[3 * i + 2] = nears[3 * t + i] }
            take(at, Triple(Ink.entries[from[3 * t].toInt()], Ink.entries[to[3 * t].toInt()], mix[3 * t]), alphas[t])
        }
    }

    fun eachMark(take: (Mark, near: Double) -> Unit) { for (i in others.indices) take(others[i], nearOthers[i]) }

    /** One corner of a surface. */
    class Corner(val at: Seen, val light: Float, val ink: Ink, val next: Ink = ink, val mix: Float = 0f)

    fun triangle(part: Int, alpha: Float, a: Corner, b: Corner, c: Corner, lift: Double = 0.0, near: Double = (a.at.near + b.at.near + c.at.near) / 3) {
        if (full) return
        val t = next(part, alpha)
        fun corner(i: Int, of: Corner) {
            corners[6 * t + 2 * i] = of.at.x; corners[6 * t + 2 * i + 1] = of.at.y
            light[3 * t + i] = of.light; mix[3 * t + i] = of.mix
            from[3 * t + i] = of.ink.ordinal.toByte(); to[3 * t + i] = of.next.ordinal.toByte()
            if (deep) nears[3 * t + i] = of.at.near
        }
        corner(0, a); corner(1, b); corner(2, c)
        put(near + lift, t)
    }

    private fun next(part: Int, alpha: Float): Int {
        val t = triangles++
        if (t == parts.size) {
            val size = t * 2
            corners = corners.copyOf(6 * size); light = light.copyOf(3 * size); mix = mix.copyOf(3 * size)
            from = from.copyOf(3 * size); to = to.copyOf(3 * size); alphas = alphas.copyOf(size); parts = parts.copyOf(size)
            if (deep) nears = nears.copyOf(3 * size)
        }
        parts[t] = part
        alphas[t] = alpha
        return t
    }

    /** One row of corners round something. It is used again and again, because new memory for each corner makes a moving picture stutter. */
    class Row(size: Int) {
        val x = FloatArray(size); val y = FloatArray(size); val near = DoubleArray(size); val light = FloatArray(size)
    }

    private var low = Row(64)
    private var high = Row(64)

    /** The row to fill next, with room for [size] corners. */
    fun row(size: Int): Row {
        if (high.x.size < size) { val old = low; low = Row(2 * size); high = Row(2 * size); old.x.copyInto(low.x); old.y.copyInto(low.y); old.near.copyInto(low.near); old.light.copyInto(low.light) }
        return high
    }

    /** Fills the space between the last row and this one, where the owner sees its front, and then makes this one the last. [closed] joins its ends. */
    fun band(part: Int, alpha: Float, ink: Ink, size: Int, closed: Boolean, shown: Boolean = true, lift: Double = 0.0) {
        if (shown) for (k in 0 until if (closed) size else size - 1) {
            val n = if (k + 1 == size) 0 else k + 1
            side(part, alpha, ink, low, k, low, n, high, n, lift)
            side(part, alpha, ink, low, k, high, n, high, k, lift)
        }
        val old = low
        low = high
        high = old
    }

    private fun side(part: Int, alpha: Float, ink: Ink, a: Row, i: Int, b: Row, j: Int, c: Row, k: Int, lift: Double) {
        if (full || (b.x[j] - a.x[i]) * (c.y[k] - a.y[i]) - (b.y[j] - a.y[i]) * (c.x[k] - a.x[i]) >= 0) return
        val t = next(part, alpha)
        val at = 6 * t
        corners[at] = a.x[i]; corners[at + 1] = a.y[i]; corners[at + 2] = b.x[j]; corners[at + 3] = b.y[j]; corners[at + 4] = c.x[k]; corners[at + 5] = c.y[k]
        light[3 * t] = a.light[i]; light[3 * t + 1] = b.light[j]; light[3 * t + 2] = c.light[k]
        for (corner in 3 * t until 3 * t + 3) { from[corner] = ink.ordinal.toByte(); to[corner] = ink.ordinal.toByte(); mix[corner] = 0f }
        if (deep) { nears[3 * t] = a.near[i]; nears[3 * t + 1] = b.near[j]; nears[3 * t + 2] = c.near[k] }
        put((a.near[i] + b.near[j] + c.near[k]) / 3 + lift, t)
    }

    /** Many triangles that share corners. [inks], [others] and [mix] have the colours of each corner. A [closed] thing hides its own back. */
    fun shell(part: Int, alpha: Float, at: Row, inks: ByteArray, others: ByteArray, mixed: FloatArray, joined: IntArray, closed: Boolean) {
        for (k in joined.indices step 3) {
            val a = joined[k]; val b = joined[k + 1]; val c = joined[k + 2]
            if (full) return
            if (closed && (at.x[b] - at.x[a]) * (at.y[c] - at.y[a]) - (at.y[b] - at.y[a]) * (at.x[c] - at.x[a]) >= 0) continue
            val near = (at.near[a] + at.near[b] + at.near[c]) / 3
            if (!near.isFinite()) continue
            val t = next(part, alpha)
            for (i in 0..2) {
                val from_ = joined[k + i]
                corners[6 * t + 2 * i] = at.x[from_]; corners[6 * t + 2 * i + 1] = at.y[from_]
                light[3 * t + i] = at.light[from_]; mix[3 * t + i] = mixed[from_]
                from[3 * t + i] = inks[from_]; to[3 * t + i] = others[from_]
                if (deep) nears[3 * t + i] = at.near[from_]
            }
            put(near, t)
        }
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
        val sides = camera.sides((from + to) * 0.5, max(low, high), sides)
        val pieces = if (sides > 12) 5 else 1
        val even = 1 / sqrt(1 + slope * slope)
        for (j in 0..pieces) {
            val v = j.toDouble() / pieces
            val radius = low + (high - low) * v
            val row = pile.row(sides)
            for (i in 0 until sides) {
                val c = cos(2 * PI * i / sides); val s = sin(2 * PI * i / sides)
                val x = side.x * c + other.x * s; val y = side.y * c + other.y * s; val z = side.z * c + other.z * s
                camera.place(from.x + x * radius + way.x * v, from.y + y * radius + way.y * v, from.z + z * radius + way.z * v, i, row.x, row.y, row.near)
                row.light[i] = camera.light((x + up.x * slope) * even, (y + up.y * slope) * even, (z + up.z * slope) * even)
            }
            pile.band(part, alpha, ink, sides, closed = true, shown = j > 0)
        }
        if (!caps) return
        if (low > 1e-9) face(List(sides) { from + rim(-it.toDouble() / sides) * low })
        if (high > 1e-9) face(List(sides) { to + rim(it.toDouble() / sides) * high })
    }

    fun torus(at: Spot3, lean: Double, radius: Double, tube: Double) {
        val c = cos(lean); val s = sin(lean)
        val across = max(12, camera.sides(at, radius + tube, 48)); val along = max(6, camera.sides(at, tube, 16))
        for (j in 0..along) {
            val up = sin(2 * PI * j / along); val out = cos(2 * PI * j / along)
            val row = pile.row(across)
            for (i in 0 until across) {
                val wayX = out * cos(2 * PI * i / across); val wayY = out * sin(2 * PI * i / across)
                val x = radius * cos(2 * PI * i / across) + wayX * tube; val y = radius * sin(2 * PI * i / across) + wayY * tube; val z = up * tube
                camera.place(at.x + x * c - z * s, at.y + y, at.z + x * s + z * c, i, row.x, row.y, row.near)
                row.light[i] = camera.light(wayX * c - up * s, wayY, wayX * s + up * c)
            }
            pile.band(part, alpha, ink, across, closed = true, shown = j > 0)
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
        val sides = camera.sides(points[points.size / 2], radius, sides)
        for (i in points.indices) {
            val way = (points[min(i + 1, points.size - 1)] - points[max(i - 1, 0)]).unit
            val before = side
            // The side of the piece before, made square to this piece, so that the tube never twists.
            val next = if (before == null) (if (abs(way.z) < 0.9) way cross Spot3(0.0, 0.0, 1.0) else way cross Spot3(1.0, 0.0, 0.0)).unit else (before - way * (before dot way)).unit
            side = next
            val other = way cross next
            val row = pile.row(sides)
            for (k in 0 until sides) {
                val c = cos(2 * PI * k / sides); val s = sin(2 * PI * k / sides)
                val x = next.x * c + other.x * s; val y = next.y * c + other.y * s; val z = next.z * c + other.z * s
                camera.place(points[i].x + x * radius, points[i].y + y * radius, points[i].z + z * radius, k, row.x, row.y, row.near)
                row.light[k] = camera.light(x, y, z)
            }
            pile.band(part, alpha, ink, sides, closed = true, shown = i > 0 && (!dashed || i % 4 < 2))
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

    /** A thing with a form of its own. [inks] run over its tones, from 0 to 1. */
    fun shell(shell: Shell, inks: List<Ink>) {
        val many = shell.tones.size
        val row = Pile.Row(many)
        val from = ByteArray(many); val to = ByteArray(many); val mix = FloatArray(many)
        for (i in 0 until many) {
            camera.place(shell.points[3 * i].toDouble(), shell.points[3 * i + 1].toDouble(), shell.points[3 * i + 2].toDouble(), i, row.x, row.y, row.near)
            val x = shell.ways[3 * i].toDouble(); val y = shell.ways[3 * i + 1].toDouble(); val z = shell.ways[3 * i + 2].toDouble()
            // The owner sees both sides of a sheet equally well.
            val side = if (!shell.closed && camera.away(x, y, z)) -1 else 1
            row.light[i] = camera.light(x * side, y * side, z * side) * 0.9f + 0.03f
            val share = shell.tones[i].coerceIn(0f, 1f) * (inks.size - 1)
            val step = min(share.toInt(), max(0, inks.size - 2))
            from[i] = inks[step].ordinal.toByte(); to[i] = inks[min(step + 1, inks.size - 1)].ordinal.toByte(); mix[i] = share - step
        }
        pile.shell(part, alpha, row, from, to, mix, shell.corners, shell.closed)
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
