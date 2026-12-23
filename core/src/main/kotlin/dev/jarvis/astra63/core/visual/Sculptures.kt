package dev.jarvis.astra63.core.visual

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * A solid thing made of triangles, two units from its middle to its farthest place. [ways] is where the surface faces
 * at each point, and [tones] picks its colour, from 0 to 1. A [closed] one has an inside that nobody sees.
 */
internal class Shell(val points: FloatArray, val ways: FloatArray, val tones: FloatArray, val corners: IntArray, val closed: Boolean) {
    val low = FloatArray(3) { k -> (k until points.size step 3).minOf { points[it] } }
    val high = FloatArray(3) { k -> (k until points.size step 3).maxOf { points[it] } }
}

/** Shapes that mathematicians know well, each worked out from its own formula. */
internal enum class Sculpture(names: String, val title: String, val say: String, private val make: () -> Shell) {
    KleinBottle("klein bottle|klein's bottle|cline bottle|kline bottle", "A Klein bottle", "This is a Klein bottle. Its neck passes through its own side, so it has no inside and no outside. In four dimensions it wouldn’t need to cut itself.", { sheet(72, 40, false) { u, v ->
        val a = u * 2 * PI; val b = v * 2 * PI; val r = 4 * (1 - cos(a) / 2)
        if (a < PI) Spot3(6 * cos(a) * (1 + sin(a)) + r * cos(a) * cos(b), r * sin(b), 16 * sin(a) + r * sin(a) * cos(b)) else Spot3(6 * cos(a) * (1 + sin(a)) + r * cos(b + PI), r * sin(b), 16 * sin(a))
    } }),
    Trefoil("trefoil knot|trefoil|knot|torus knot|overhand knot", "A trefoil knot", "This is a trefoil, the simplest real knot. However you pull at it, it never comes undone without cutting.", { tube(200, 18, 0.62) { t -> Spot3(sin(t) + 2 * sin(2 * t), cos(t) - 2 * cos(2 * t), -sin(3 * t)) } }),
    FigureEight("figure eight knot|figure of eight knot|figure 8 knot", "A figure-eight knot", "This is the figure-eight knot. It has four crossings, and it is the same as its own mirror image.", { tube(220, 16, 0.42) { t -> Spot3((2 + cos(2 * t)) * cos(3 * t), (2 + cos(2 * t)) * sin(3 * t), sin(4 * t)) } }),
    Cinquefoil("cinquefoil knot|cinquefoil|five pointed knot|pentafoil knot", "A cinquefoil knot", "This knot winds twice one way and five times the other round a ring.", { tube(230, 16, 0.42) { t -> Spot3((2.4 + cos(5 * t)) * cos(2 * t), (2.4 + cos(5 * t)) * sin(2 * t), sin(5 * t)) } }),
    Mobius("mobius strip|möbius strip|mobius band|möbius band|mobius|möbius|moebius strip|moebius", "A Möbius strip", "This is a Möbius strip. It has only one side and one edge, because it is joined after half a twist.", { sheet(160, 12, false) { u, v ->
        val a = u * 2 * PI; val w = (v - 0.5) * 1.5; Spot3((1.6 + w / 2 * cos(a / 2)) * cos(a), (1.6 + w / 2 * cos(a / 2)) * sin(a), w / 2 * sin(a / 2) * 1.6)
    } }),
    Boy("boy's surface|boys surface|boy surface", "Boy’s surface", "This is Boy’s surface. It has one side and three-fold symmetry, and it passes through itself without a single sharp point.", { sheet(34, 100, false) { u, v -> boy(u, v * 2 * PI) } }),
    Roman("roman surface|steiner surface|steiner's surface", "The Roman surface", "Jakob Steiner found this surface in Rome. It has one side and crosses itself along three lines.", { sheet(56, 56, false) { u, v ->
        val a = u * PI; val b = (v - 0.5) * PI; Spot3(sin(2 * a) * cos(b) * cos(b), sin(a) * sin(2 * b), cos(a) * sin(2 * b))
    } }),
    Enneper("enneper surface|enneper's surface|enneper", "Enneper’s surface", "This is Enneper’s surface. It is minimal, like a soap film: at every point it bends equally both ways.", { sheet(50, 50, false) { s, w ->
        val u = (s - 0.5) * 3.6; val v = (w - 0.5) * 3.6; Spot3(u - u * u * u / 3 + u * v * v, v - v * v * v / 3 + v * u * u, u * u - v * v)
    } }),
    Catenoid("catenoid", "A catenoid", "This is a catenoid, the shape of a soap film between two rings.", { sheet(80, 36, false) { u, v -> val z = (v - 0.5) * 2.6; Spot3(cosh(z) * cos(u * 2 * PI), cosh(z) * sin(u * 2 * PI), z * 1.2) } }),
    Helicoid("helicoid|spiral staircase|spiral ramp", "A helicoid", "This is a helicoid, the shape of a spiral ramp. It is made only of straight lines.", { sheet(150, 16, false) { u, v -> val a = (u - 0.5) * 5 * PI; val r = (v - 0.5) * 2.6; Spot3(r * cos(a), r * sin(a), a * 0.22) } }),
    Hyperboloid("hyperboloid|cooling tower shape", "A hyperboloid", "This is a hyperboloid of one sheet, the shape of a cooling tower. It curves, and yet straight lines lie all over it.", { sheet(80, 32, false) { u, v -> val z = (v - 0.5) * 2.8; val r = sqrt(1 + z * z) * 0.8; Spot3(r * cos(u * 2 * PI), r * sin(u * 2 * PI), z * 1.15) } }),
    Seashell("seashell|sea shell|spiral shell|nautilus|nautilus shell|conch|conch shell|3d spiral shell", "A seashell", "A seashell grows by the same share with every turn, so its shape stays the same while it gets larger.", { sheet(190, 20, false) { u, v ->
        val turns = 3.4; val a = u * turns * 2 * PI; val grow = exp((u - 1) * 3.3); val b = v * 2 * PI; val rib = 1 + 0.035 * sin(a * 9)
        Spot3(grow * (1.25 + rib * cos(b)) * cos(a), grow * (1.25 + rib * cos(b)) * sin(a), -grow * (2.9 - 1.05 * rib * sin(b)))
    } }),
    Dini("dini's surface|dinis surface|dini surface|twisted pseudosphere", "Dini’s surface", "This is Dini’s surface. It bends inwards by the same amount everywhere, the opposite of a ball.", { sheet(130, 26, false) { u, v ->
        val a = u * 4 * PI; val b = 0.06 + v * 1.45; Spot3(cos(a) * sin(b), sin(a) * sin(b), cos(b) + ln(tan(b / 2)) + 0.18 * a)
    } }),
    TwistedTorus("umbilic torus|twisted torus|twisted ring", "An umbilic torus", "This ring has a triangle for its cross-section, which turns by a third on the way round, so all three edges are one line.", { sheet(130, 26, false) { s, w ->
        val u = (s * 2 - 1) * PI; val v = (w * 2 - 1) * PI; val r = 7 + cos(u / 3 - 2 * v) + 2 * cos(u / 3 + v); Spot3(sin(u) * r, cos(u) * r, sin(u / 3 - 2 * v) + 2 * sin(u / 3 + v))
    } }),
    Heart("3d heart|heart in 3d|three d heart|heart in three dimensions|solid heart", "A heart", "A heart with real depth, worked out from one formula.", { sheet(72, 40, false) { u, v ->
        val t = u * 2 * PI; val s = sin(v * PI); Spot3(16 * sin(t).pow(3) * s, 9 * cos(v * PI), (13 * cos(t) - 5 * cos(2 * t) - 2 * cos(3 * t) - cos(4 * t)) * s)
    } }),
    Dodecahedron("dodecahedron", "A dodecahedron", "A dodecahedron has 12 pentagons, 30 edges and 20 corners. Plato matched it with the whole universe.", { faceted(cube() + turned(1 / GOLD, GOLD)) }),
    Football("truncated icosahedron|buckyball|bucky ball|football shape|soccer ball shape|fullerene", "A truncated icosahedron", "12 pentagons and 20 hexagons make the shape of a football, and of the carbon molecule C₆₀.", { faceted(
        turned(1.0, 3 * GOLD) + signed(2.0, 1 + 2 * GOLD, GOLD) + signed(1.0, 2 + GOLD, 2 * GOLD),
    ) }),
    Cuboctahedron("cuboctahedron", "A cuboctahedron", "A cuboctahedron has 8 triangles and 6 squares. All its corners are exactly as far from the middle as from each other.", { faceted(turned(1.0, 1.0)) }),
    StarSolid("stellated dodecahedron|small stellated dodecahedron|3d star|star in 3d|spiky ball|star polyhedron|stellated icosahedron", "A stellated dodecahedron", "Put a five-sided spike on each face of a dodecahedron, and you get this star with 12 points. Kepler described it in 1619.", { spiked(cube() + turned(1 / GOLD, GOLD), 2.236) }),
    StellaOctangula("stella octangula|stellated octahedron|merkaba|star tetrahedron", "A stella octangula", "Two tetrahedra pass through each other and make a star with 8 points.", { spiked(axes(1.0), 3.0) }),
    Tesseract("tesseract|hypercube|4d cube|four dimensional cube|four d cube", "A tesseract", "This is the shadow of a tesseract, a cube in four dimensions. It has 16 corners, 32 edges and 8 cubes, of which the inner one only looks smaller because it is farther away.", ::tesseract),
    Menger("menger sponge|menger's sponge|menger cube|monger sponge|manger sponge|3d fractal|fractal cube|fractal in 3d|three d fractal", "A Menger sponge", "This is a Menger sponge. Take the middle out of every face and out of the centre, and do it again to each small cube. Its surface grows without end while its volume shrinks to nothing.", ::menger),
    SierpinskiPyramid("sierpinski pyramid|sierpinski tetrahedron|sierpinsky pyramid|fractal pyramid|tetrix", "A Sierpiński pyramid", "Four half-size copies of a pyramid make the next one. After every step it has the same surface and half the volume.", ::tetrix),
    Mandelbulb("mandelbulb|mandel bulb|mandle bulb|mandelbrot bulb|mandelbulb fractal", "The Mandelbulb", "This is the Mandelbulb, the Mandelbrot set taken into three dimensions. Each point in space is turned and stretched by the same rule again and again, and the ones that never run away make this shape.", ::bulb),
    MandelbrotMountain("mandelbrot mountain|mandelbrot landscape|mandelbrot with height", "The Mandelbrot mountain", "This is the Mandelbrot set with height. The flat top is the set itself, and the slopes show how soon each point outside it runs away.", ::mountain);

    val names = names.split('|')
    val shell by lazy(make)

    companion object {
        /** The longest name counts, so that a figure-eight knot isn't taken for any knot. */
        fun of(text: String): Sculpture? = text.lowercase().replace('’', '\'').replace('ń', 'n').let { said ->
            entries.flatMap { one -> one.names.map { it to one } }.filter { (name, _) -> Regex("(?<![\\p{L}\\d])${Regex.escape(name)}(?![\\p{L}\\d])").containsMatchIn(said) }.maxByOrNull { it.first.length }?.second
        }
    }
}

private val GOLD = (1 + sqrt(5.0)) / 2
private val SIGNS = listOf(-1.0, 1.0)

private fun cube() = SIGNS.flatMap { x -> SIGNS.flatMap { y -> SIGNS.map { z -> Spot3(x, y, z) } } }
private fun axes(size: Double) = SIGNS.flatMap { listOf(Spot3(it * size, 0.0, 0.0), Spot3(0.0, it * size, 0.0), Spot3(0.0, 0.0, it * size)) }
private fun turned(a: Double, b: Double) = SIGNS.flatMap { s -> SIGNS.flatMap { t -> listOf(Spot3(0.0, s * a, t * b), Spot3(s * a, t * b, 0.0), Spot3(t * b, 0.0, s * a)) } }
private fun signed(a: Double, b: Double, c: Double) = SIGNS.flatMap { p -> SIGNS.flatMap { q -> SIGNS.flatMap { r -> listOf(Spot3(p * a, q * b, r * c), Spot3(q * b, r * c, p * a), Spot3(r * c, p * a, q * b)) } } }

/** Bryant and Kusner's way to write Boy's surface, for a place [far] from the middle of a disc. */
private fun boy(far: Double, turn: Double): Spot3 {
    fun times(a: Pair<Double, Double>, b: Pair<Double, Double>) = a.first * b.first - a.second * b.second to a.first * b.second + a.second * b.first
    fun power(n: Int) = far.pow(n).let { it * cos(n * turn) to it * sin(n * turn) }
    val w3 = power(3); val w6 = power(6); val w = power(1); val w2 = power(2); val w4 = power(4)
    val under = (w6.first + sqrt(5.0) * w3.first - 1) to (w6.second + sqrt(5.0) * w3.second)
    val size = under.first * under.first + under.second * under.second
    if (size < 1e-9) return Spot3(0.0, 0.0, Double.NaN)
    val over = under.first / size to -under.second / size
    val a = times(times(w, 1 - w4.first to -w4.second), over)
    val b = times(times(w, 1 + w4.first to w4.second), over)
    val c = times(1 + w6.first to w6.second, over)
    val g1 = -1.5 * a.second; val g2 = -1.5 * b.first; val g3 = c.second - 0.5
    val g = g1 * g1 + g2 * g2 + g3 * g3
    check(w2.first.isFinite())
    return Spot3(g1 / g, g2 / g, g3 / g)
}

/** Moves a thing to the middle and makes it two units large. */
private fun shell(points: List<Spot3>, ways: List<Spot3>?, tones: FloatArray, corners: IntArray, closed: Boolean): Shell {
    fun middle(of: (Spot3) -> Double) = (points.minOf(of) + points.maxOf(of)) / 2
    val centre = Spot3(middle { it.x }, middle { it.y }, middle { it.z })
    val scale = 2 / points.maxOf { (it - centre).size }
    val at = points.map { (it - centre) * scale }
    val facing = ways ?: run {
        val sums = Array(points.size) { Spot3(0.0, 0.0, 0.0) }
        for (t in corners.indices step 3) {
            val (a, b, c) = listOf(corners[t], corners[t + 1], corners[t + 2])
            val way = (at[b] - at[a]) cross (at[c] - at[a])
            sums[a] += way; sums[b] += way; sums[c] += way
        }
        sums.map { it.unit }
    }
    fun flat(of: List<Spot3>) = FloatArray(of.size * 3) { val p = of[it / 3]; (if (it % 3 == 0) p.x else if (it % 3 == 1) p.y else p.z).toFloat() }
    return Shell(flat(at), flat(facing), tones, corners, closed)
}

/** A sheet that bends through space: [at] gives its place for two numbers from 0 to 1. */
private fun sheet(across: Int, along: Int, closed: Boolean, at: (Double, Double) -> Spot3): Shell {
    val points = ArrayList<Spot3>(); val ways = ArrayList<Spot3>(); val tones = ArrayList<Float>()
    for (i in 0..across) for (j in 0..along) {
        val u = i.toDouble() / across; val v = j.toDouble() / along
        points += at(u, v)
        // Where the sheet comes to a point, the place beside it says which way it faces.
        fun way(u: Double, v: Double, by: Double) = (at(min(1.0, u + by), v) - at(max(0.0, u - by), v)) cross (at(u, min(1.0, v + by)) - at(u, max(0.0, v - by)))
        val way = way(u, v, 1e-4)
        ways += (if (way.size > 1e-9 && way.real) way else way((u * 0.96 + 0.02), (v * 0.96 + 0.02), 1e-3)).unit
        tones += (1 - abs(2 * u - 1)).toFloat()
    }
    val corners = ArrayList<Int>()
    for (i in 0 until across) for (j in 0 until along) {
        val a = i * (along + 1) + j; val b = a + along + 1
        corners += listOf(a, b, b + 1, a, b + 1, a + 1)
    }
    return shell(points, ways, tones.toFloatArray(), corners.toIntArray(), closed)
}

/** A tube round a closed line. */
private fun tube(along: Int, round: Int, radius: Double, at: (Double) -> Spot3): Shell {
    val points = ArrayList<Spot3>(); val ways = ArrayList<Spot3>(); val tones = ArrayList<Float>()
    for (i in 0..along) {
        val t = 2 * PI * i / along
        val here = at(t)
        val ahead = (at(t + 1e-4) - at(t - 1e-4)).unit
        val bend = at(t + 1e-3) + at(t - 1e-3) - here * 2.0
        val side = (bend - ahead * (bend dot ahead)).unit
        val other = ahead cross side
        for (j in 0..round) {
            val a = 2 * PI * j / round
            val way = side * cos(a) + other * sin(a)
            points += here + way * radius; ways += way; tones += (1 - abs(2.0 * i / along - 1)).toFloat()
        }
    }
    val corners = ArrayList<Int>()
    for (i in 0 until along) for (j in 0 until round) {
        val a = i * (round + 1) + j; val b = a + round + 1
        corners += listOf(a, b + 1, b, a, a + 1, b + 1)
    }
    return shell(points, ways, tones.toFloatArray(), corners.toIntArray(), closed = true)
}

/** Flat faces, each with corners against the clock as seen from outside. */
private class Faces {
    val points = ArrayList<Spot3>(); val ways = ArrayList<Spot3>(); val tones = ArrayList<Float>(); val corners = ArrayList<Int>()
    fun add(face: List<Spot3>, tone: Float) {
        val way = ((face[1] - face[0]) cross (face[2] - face[0])).unit
        val from = points.size
        points += face; repeat(face.size) { ways += way; tones += tone }
        for (i in 1 until face.size - 1) corners += listOf(from, from + i, from + i + 1)
    }
    fun shell() = shell(points, ways, tones.toFloatArray(), corners.toIntArray(), closed = true)
}

/** The faces of the body that [corners] span, without any inside. */
private fun hull(corners: List<Spot3>): List<List<Spot3>> {
    val found = ArrayList<Set<Int>>(); val out = ArrayList<List<Spot3>>()
    for (a in corners.indices) for (b in a + 1 until corners.size) for (c in b + 1 until corners.size) {
        if (found.any { a in it && b in it && c in it }) continue
        var way = (corners[b] - corners[a]) cross (corners[c] - corners[a])
        if (way.size < 1e-9) continue
        way = way.unit
        if (way dot corners[a] < 0) way = way * -1.0
        val far = way dot corners[a]
        if (corners.any { it dot way > far + 1e-6 }) continue
        val on = corners.indices.filter { abs((corners[it] dot way) - far) < 1e-6 }
        found += on.toSet()
        val middle = on.fold(Spot3(0.0, 0.0, 0.0)) { sum, i -> sum + corners[i] } * (1.0 / on.size)
        val side = (corners[on[0]] - middle).unit; val other = way cross side
        out += on.map { corners[it] }.sortedBy { kotlin.math.atan2((it - middle) dot other, (it - middle) dot side) }
    }
    return out
}

private fun toneOf(face: List<Spot3>, most: Double) = ((face.sumOf { it.z } / face.size / most + 1) / 2).toFloat().coerceIn(0f, 1f)

private fun faceted(corners: List<Spot3>): Shell = Faces().also { all ->
    val most = corners.maxOf { it.size }
    // Faces of different kinds get different colours.
    val kinds = hull(corners).let { faces -> faces.groupBy { it.size }.keys.sorted() to faces }
    for (face in kinds.second) all.add(face, if (kinds.first.size > 1) kinds.first.indexOf(face.size) * 0.72f + 0.08f else toneOf(face, most))
}.shell()

/** Every face gets a spike whose tip is [far] times as far out as the face. */
private fun spiked(corners: List<Spot3>, far: Double): Shell = Faces().also { all ->
    for (face in hull(corners)) {
        val tip = face.reduce { a, b -> a + b } * (far / face.size)
        for (i in face.indices) all.add(listOf(face[i], face[(i + 1) % face.size], tip), (0.5 + 0.5 * tip.unit.z).toFloat())
    }
}.shell()

private fun tesseract(): Shell {
    val corners = (0..15).map { n -> val far = if (n and 8 == 0) 1.0 else 0.5; Spot3(if (n and 1 == 0) -far else far, if (n and 2 == 0) -far else far, if (n and 4 == 0) -far else far) }
    val all = Faces()
    for (a in 0..15) for (bit in listOf(1, 2, 4, 8)) if (a and bit == 0) {
        val from = corners[a]; val to = corners[a or bit]
        val ahead = (to - from).unit
        val side = (if (abs(ahead.z) < 0.9) ahead cross Spot3(0.0, 0.0, 1.0) else ahead cross Spot3(1.0, 0.0, 0.0)).unit; val other = ahead cross side
        fun rim(at: Spot3, k: Int) = at + (side * cos(k * PI / 4) + other * sin(k * PI / 4)) * 0.035
        val tone = if (bit == 8) 0.45f else if (a and 8 == 0) 0.05f else 0.85f
        // In short pieces, so that each passes before and behind the others rightly.
        for (p in 0..5) for (k in 0..7) {
            val low = from + (to - from) * (p / 6.0); val high = from + (to - from) * ((p + 1) / 6.0)
            all.add(listOf(rim(low, k), rim(low, k + 1), rim(high, k + 1), rim(high, k)), tone)
        }
    }
    return all.shell()
}

private fun menger(): Shell {
    val size = 9
    fun full(x: Int, y: Int, z: Int): Boolean {
        if (x !in 0 until size || y !in 0 until size || z !in 0 until size) return false
        var a = x; var b = y; var c = z
        while (a > 0 || b > 0 || c > 0) { if (listOf(a, b, c).count { it % 3 == 1 } >= 2) return false; a /= 3; b /= 3; c /= 3 }
        return true
    }
    val all = Faces()
    for (x in 0 until size) for (y in 0 until size) for (z in 0 until size) if (full(x, y, z)) {
        fun at(dx: Int, dy: Int, dz: Int) = Spot3((x + dx).toDouble(), (y + dy).toDouble(), (z + dz).toDouble())
        val tone = (z + 0.5f) / size
        if (!full(x, y, z + 1)) all.add(listOf(at(0, 0, 1), at(1, 0, 1), at(1, 1, 1), at(0, 1, 1)), tone)
        if (!full(x, y, z - 1)) all.add(listOf(at(0, 1, 0), at(1, 1, 0), at(1, 0, 0), at(0, 0, 0)), tone)
        if (!full(x, y - 1, z)) all.add(listOf(at(0, 0, 0), at(1, 0, 0), at(1, 0, 1), at(0, 0, 1)), tone)
        if (!full(x, y + 1, z)) all.add(listOf(at(1, 1, 0), at(0, 1, 0), at(0, 1, 1), at(1, 1, 1)), tone)
        if (!full(x + 1, y, z)) all.add(listOf(at(1, 0, 0), at(1, 1, 0), at(1, 1, 1), at(1, 0, 1)), tone)
        if (!full(x - 1, y, z)) all.add(listOf(at(0, 1, 0), at(0, 0, 0), at(0, 0, 1), at(0, 1, 1)), tone)
    }
    return all.shell()
}

private fun tetrix(): Shell {
    val all = Faces()
    fun part(corners: List<Spot3>, level: Int) {
        if (level == 0) {
            val middle = corners.reduce { a, b -> a + b } * 0.25
            for (skip in 0..3) {
                val face = corners.filterIndexed { i, _ -> i != skip }
                val out = ((face[1] - face[0]) cross (face[2] - face[0])) dot (face[0] - middle) > 0
                all.add(if (out) face else face.reversed(), ((middle.z + 0.6) / 1.5).toFloat().coerceIn(0f, 1f))
            }
        } else for (one in corners) part(corners.map { (it + one) * 0.5 }, level - 1)
    }
    part((0..2).map { (it * 2 * PI / 3).let { a -> Spot3(cos(a), sin(a), -0.5) } } + Spot3(0.0, 0.0, sqrt(2.0) - 0.5), 5)
    return all.shell()
}

private fun mountain(): Shell {
    val wide = 72; val deep = 58
    val points = ArrayList<Spot3>(); val tones = ArrayList<Float>(); val corners = ArrayList<Int>()
    for (j in 0..deep) for (i in 0..wide) {
        val cx = -2.1 + 2.8 * i / wide; val cy = -1.2 + 2.4 * j / deep
        var x = 0.0; var y = 0.0; var steps = 0
        while (steps < 60 && x * x + y * y < 64) { val next = x * x - y * y + cx; y = 2 * x * y + cy; x = next; steps++ }
        val smooth = if (steps == 60) 60.0 else steps + 1 - ln(ln(x * x + y * y) / 2 / ln(2.0)) / ln(2.0)
        val height = 1 - 1 / (1 + max(0.0, smooth - 1) * 0.16)
        points += Spot3(cx, cy, height * 0.95); tones += height.toFloat()
        if (i < wide && j < deep) { val a = j * (wide + 1) + i; corners += listOf(a, a + 1, a + wide + 2, a, a + wide + 2, a + wide + 1) }
    }
    return shell(points, null, tones.toFloatArray(), corners.toIntArray(), closed = false)
}

/** How far the point [p] is, at most, from the Mandelbulb. Zero or less inside it. */
private fun toBulb(p: Spot3): Double {
    var x = p.x; var y = p.y; var z = p.z
    var grown = 1.0; var r = p.size
    for (step in 0 until 9) {
        if (r > 2) return 0.5 * ln(r) * r / grown
        val down = acos((z / max(r, 1e-12)).coerceIn(-1.0, 1.0)) * 8; val round = atan2(y, x) * 8; val far = r.pow(8)
        grown = r.pow(7) * 8 * grown + 1
        x = far * sin(down) * cos(round) + p.x; y = far * sin(down) * sin(round) + p.y; z = far * cos(down) + p.z
        r = sqrt(x * x + y * y + z * z)
    }
    return 0.0
}

/** The Mandelbulb as it is seen from all round: the first point of it on the way in from every side. */
private fun bulb(): Shell {
    val round = 220; val down = 120
    val points = ArrayList<Spot3>(); val tones = ArrayList<Float>(); val corners = ArrayList<Int>()
    for (i in 0..round) for (j in 0..down) {
        val a = 2 * PI * i / round; val b = PI * j / down
        val way = Spot3(sin(b) * cos(a), sin(b) * sin(a), cos(b))
        var far = 1.3
        for (step in 0 until 60) { val left = toBulb(way * far); if (left < 0.0025) break; far -= left }
        points += way * far; tones += ((far - 0.75) / 0.5).coerceIn(0.0, 1.0).toFloat()
    }
    for (i in 0 until round) for (j in 0 until down) { val a = i * (down + 1) + j; val b = a + down + 1; corners += listOf(a, b + 1, b, a, a + 1, b + 1) }
    return shell(points, null, tones.toFloatArray(), corners.toIntArray(), closed = true)
}

// ---- Requests ----

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)
private val talk = pattern("""\b(?:how|why|who|whom|when|where|explain|history|timeline|compare|compared|versus|vs|difference|steps|diagram|graph|chart|equation|formula|define|meaning|(?<!show me )what(?! .*looks? like))\b""")
internal val saidDeep = pattern("""\b(?:3|three)[- ]?d\b|\bthree[- ]dimension""")

/** "Show me a complex 3D shape" leaves the choice to Jarvis. */
private val anyShape = pattern(
    """^(?:draw|sketch|show|show me|give me|make|make me|create|visuali[sz]e|see|generate|build)\s+(?:me\s+)?(?:a|an|any|some|another|one|the most)\s+(?:(?:really|very|super|more|other|new|random|different|complex|complicated|intricate|cool|interesting|fancy|crazy|weird|strange|beautiful|advanced|amazing|impossible|unusual|mathematical|geometric|geometrical|detailed|(?:3|three)[- ]?d|three[- ]dimensional)[\s,]+)+""" +
        """(?:geometric(?:al)?\s+|mathematical\s+)?(?:shape|object|solid|figure|model|form|surface|structure|thing|sculpture|polyhedron)s?(?:\s+in\s+(?:3-?d|three dimensions))?$""",
)
private val harder = pattern("""\b(?:complex|complicated|intricate|cool|interesting|fancy|crazy|weird|strange|beautiful|advanced|amazing|impossible|unusual|mathematical|(?:3|three)[- ]?d|three[- ]dimensional)\b""")
private val favourites = listOf(Sculpture.Trefoil, Sculpture.KleinBottle, Sculpture.StarSolid, Sculpture.Seashell, Sculpture.Menger, Sculpture.Boy, Sculpture.TwistedTorus, Sculpture.Football)

/** The next favourite, so that asking again shows something else. */
private val turn = java.util.concurrent.atomic.AtomicInteger()

/** A shape or a fractal that has a name and an exact form. */
internal fun namedShape(asked: String): String? {
    if (asked.length > 120) return null
    if (anyShape.matches(asked) && harder.containsMatchIn(asked)) return favourites[turn.getAndIncrement().mod(favourites.size)].source()
    if (talk.containsMatchIn(asked)) return null
    val flat = FractalKind.of(asked)
    val solid = Sculpture.of(asked)
    return when {
        solid == Sculpture.MandelbrotMountain -> solid.source()
        flat == FractalKind.Mandelbrot && saidDeep.containsMatchIn(asked) -> Sculpture.Mandelbulb.source()
        flat == FractalKind.Triangle && saidDeep.containsMatchIn(asked) -> Sculpture.SierpinskiPyramid.source()
        solid != null && (flat == null || solid.names.any { it in asked.lowercase().replace('ń', 'n') && it.length >= flat.names.filter { name -> name in asked.lowercase().replace('ń', 'n') }.maxOf { name -> name.length } }) -> solid.source()
        flat != null -> flat.source()
        aFractal.matches(asked) -> FractalKind.Mandelbrot.source()
        else -> null
    }
}

private val aFractal = pattern("""^(?:draw|sketch|show|show me|give me|make|make me|create|visuali[sz]e|see|generate)\s+(?:me\s+)?(?:a|an|some|the)?\s*(?:[\w-]+\s+){0,2}fractals?(?:\s+(?:art|pattern|image|picture))?$""")

private fun FractalKind.source() = "say $say Use two fingers to go deeper.\ntitle $title\nfractal ${names[0]}"
private fun Sculpture.source() = "say $say\ntitle $title\nspace${when (this) { Sculpture.MandelbrotMountain -> " tilt 42"; Sculpture.Trefoil, Sculpture.FigureEight, Sculpture.Cinquefoil, Sculpture.Enneper -> " tilt 62"; else -> "" }}\nsculpture ${names[0]}"
