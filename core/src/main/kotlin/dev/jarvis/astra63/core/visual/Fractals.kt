package dev.jarvis.astra63.core.visual

import java.util.stream.IntStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Shapes that look alike however close one comes. They are worked out for every point, so two fingers find real detail.

/**
 * @property names What people call it. The first is its name in a picture's source.
 * @property say What to say about it.
 * @property x The middle of the first view, with [y], and how [wide] and [high] it is at least.
 */
internal enum class FractalKind(
    names: String, val title: String, val say: String, val x: Double, val y: Double, val wide: Double, val high: Double,
) {
    Mandelbrot(
        "mandelbrot|mandelbrot set|mandlebrot|mandelbrot fractal|mandel brot|mandel brought|mandelbrought|mandelbrod|mandel broad|mandel brod|mandle brot|mandle brought|mendelbrot|mendel brot|mandelbrat|mandel brat|mandelbrots|mandelbrot's", "The Mandelbrot set",
        "This is the Mandelbrot set. Take a point c, start at zero, and keep squaring and adding c. The black points never run away, and the colours show how soon the others do.", -0.62, 0.0, 3.2, 2.5,
    ),
    Julia("julia|julia set|julia fractal", "A Julia set", "This is a Julia set, a close relative of the Mandelbrot set. Every point is squared again and again with the same number added, and the colours show how soon it runs away.", 0.0, 0.0, 3.3, 2.3),
    BurningShip("burning ship|burning ship fractal", "The burning ship", "This is the burning ship. It is made like the Mandelbrot set, but both parts of the number lose their minus signs at every step.", -0.45, 0.5, 3.4, 2.7),
    Newton("newton fractal|newton's fractal|newton basins", "Newton’s fractal", "Newton’s method looks for the three cube roots of 1 from every point. The colour shows which root it finds, and the brightness how quickly.", 0.0, 0.0, 3.4, 2.8),
    Carpet("sierpinski carpet|sierpinsky carpet", "The Sierpiński carpet", "Cut a square into nine, take out the middle one, and do the same to each that is left, for ever.", 0.5, 0.5, 1.08, 1.08),
    Triangle("sierpinski triangle|sierpinski|sierpinsky triangle|sierpinski gasket|sierpinski's triangle", "The Sierpiński triangle", "Take the middle out of a triangle, and do the same to the three that are left, for ever. What stays has no area at all.", 0.5, 0.433, 1.08, 0.95),
    Fern("barnsley fern|fractal fern|barnsley's fern|fern fractal", "The Barnsley fern", "Four simple rules, picked at random again and again, make this fern. Each leaf is a small copy of the whole.", 0.1, 5.0, 5.4, 10.4),
    Snowflake("koch snowflake|koch curve|koch|snowflake fractal|coke snowflake|cock snowflake", "The Koch snowflake", "Put a smaller triangle on the middle of every side, again and again. The edge grows without end, but the area doesn’t.", 0.5, 0.2887, 1.2, 1.4),
    Dragon("dragon curve|dragon fractal|heighway dragon", "The dragon curve", "Fold a strip of paper in half twelve times, always the same way, and open every fold to a right angle.", 0.42, -0.17, 1.65, 1.15),
    Hilbert("hilbert curve|hilbert's curve|space filling curve", "The Hilbert curve", "One line that never crosses itself and, taken far enough, passes through every point of a square.", 0.5, 0.5, 1.06, 1.06),
    Tree("fractal tree|tree fractal|pythagoras tree", "A fractal tree", "Every branch ends in two smaller ones, turned to each side. The same rule at every size makes a tree.", 0.0, 1.45, 3.7, 3.2);

    val names = names.split('|')

    /** Where a film goes to, and how many times closer it comes. Some of them have nothing more to show after a while. */
    val dive get() = when (this) {
        Mandelbrot -> Dive(-0.743643887037151, 0.131825904205330, 3_000.0)
        Julia -> Dive(-0.045585, -0.775588, 400.0)
        BurningShip -> Dive(-1.7625, 0.0285, 45.0)
        Newton -> Dive(-0.7937005, 0.0, 30.0)
        Carpet -> Dive(0.25, 0.75, 2_187.0)
        Triangle -> Dive(0.375, 0.21650635, 1_024.0)
        Fern -> Dive(1.7, 8.3, 5.0)
        Snowflake -> Dive(1 / 3.0, 0.0, 9.0)
        Dragon -> Dive(0.42, -0.17, 4.0)
        Hilbert -> Dive(0.5, 0.5, 5.0)
        Tree -> Dive(0.0, 2.4, 3.5)
    }

    class Dive(val x: Double, val y: Double, val closer: Double)

    companion object {
        fun of(text: String): FractalKind? = text.lowercase().replace('ń', 'n').let { said -> entries.flatMap { kind -> kind.names.map { it to kind } }.filter { (name, _) -> Regex("\\b${Regex.escape(name)}\\b").containsMatchIn(said) }.maxByOrNull { it.first.length }?.second }
    }
}

/** How many points of the grid there are for each dp. */
private const val FINE = 2f

/** Two fingers come this much closer than they say, because these shapes go on for ever. */
private const val DEPTH = 5.0

internal class Fractal(private val part: Int, private val kind: FractalKind) : Block() {
    override val bends get() = true
    override val turns get() = true

    /** Where it goes to comes to the middle on the way. */
    override fun tour(share: Double): Map<String, Double> {
        val to = kind.dive
        val closer = to.closer.pow((share + gently(share)) / 2)
        val left = (1 - gently(share * 1.6)) / closer
        return mapOf(ZOOM to closer.pow(1 / DEPTH), TURNED to to.x + (kind.x - to.x) * left, TILTED to to.y + (kind.y - to.y) * left)
    }

    override fun height(width: Float, type: Lettering) = min(width * (kind.high / kind.wide).toFloat(), width * 1.15f).coerceAtMost(430f)

    private class View(val x: Double, val y: Double, val unit: Double, val columns: Int, val rows: Int) {
        fun same(o: View) = x == o.x && y == o.y && unit == o.unit && columns == o.columns && rows == o.rows
    }
    private var seen: Pair<View, IntArray>? = null

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val zoom = sheet.values[ZOOM] ?: 1.0
        val closer = if (zoom > 1) zoom.pow(DEPTH) else zoom
        val unit = max(kind.wide / sheet.width, kind.high / height) / closer
        val x = (sheet.values[TURNED] ?: kind.x).coerceIn(kind.x - kind.wide, kind.x + kind.wide)
        val y = (sheet.values[TILTED] ?: kind.y).coerceIn(kind.y - kind.high, kind.y + kind.high)
        val area = Rect(0f, top, sheet.width, top + height)
        when (kind) {
            FractalKind.Snowflake, FractalKind.Dragon, FractalKind.Hilbert -> line(sheet, area, x, y, unit)
            FractalKind.Tree -> tree(sheet, area, x, y, unit)
            else -> {
                val view = View(x, y, unit / FINE, (sheet.width * FINE).toInt().coerceIn(8, 1_600), (height * FINE).toInt().coerceIn(8, 1_600))
                val colours = seen?.takeIf { it.first.same(view) }?.second ?: grid(view, closer).also { seen = view to it }
                sheet.add(Raster(part, 0f, top, sheet.width, height, view.columns, view.rows, colours))
            }
        }
        sheet.grabs += Grab(area, x, y, kind.y - kind.high..kind.y + kind.high, kind.x - kind.wide..kind.x + kind.wide, slide = unit)
        if (closer > 1.05) sheet.readout = "${written(closer, if (closer < 10) 1 else 0)} times closer."
    }

    override fun describe(slots: DoubleArray) = "${kind.title}, a shape that repeats itself at every size."

    // ---- Point by point ----

    private fun grid(view: View, closer: Double): IntArray {
        if (kind == FractalKind.Fern) return fern(view)
        val out = IntArray(view.columns * view.rows)
        // The edge gets longer the closer one comes, so finding it takes more steps.
        val steps = (180 + 95 * ln(max(1.0, closer))).toInt().coerceAtMost(1_100)
        IntStream.range(0, view.rows).parallel().forEach { row ->
            val y = view.y + (view.rows / 2.0 - row - 0.5) * view.unit
            for (column in 0 until view.columns) {
                val x = view.x + (column + 0.5 - view.columns / 2.0) * view.unit
                out[row * view.columns + column] = when (kind) {
                    FractalKind.Mandelbrot -> if (inside(x, y)) DARK else colour(escape(0.0, 0.0, x, y, steps, false))
                    FractalKind.Julia -> colour(escape(x, y, -0.7269, 0.1889, steps, false))
                    FractalKind.BurningShip -> colour(escape(0.0, 0.0, x, -y, steps, true))
                    FractalKind.Newton -> newton(x, y)
                    FractalKind.Carpet -> carpet(x, y, view.unit)
                    else -> triangle(x, y, view.unit)
                }
            }
        }
        return out
    }

    /** The two largest parts of the Mandelbrot set, which would take the longest. */
    private fun inside(x: Double, y: Double): Boolean {
        val q = (x - 0.25) * (x - 0.25) + y * y
        return q * (q + x - 0.25) <= 0.25 * y * y || (x + 1) * (x + 1) + y * y <= 0.0625
    }

    /** After how many steps a point runs away, with a share for how far it went, or -1 when it stays. */
    private fun escape(fromX: Double, fromY: Double, cx: Double, cy: Double, steps: Int, bare: Boolean): Double {
        var x = fromX; var y = fromY
        for (i in 0 until steps) {
            val xx = x * x; val yy = y * y
            if (xx + yy > 256) return i + 1 - ln(ln(xx + yy) / 2 / ln(2.0)) / ln(2.0)
            y = (if (bare) abs(2 * x * y) else 2 * x * y) + cy
            x = xx - yy + cx
        }
        return -1.0
    }

    private fun colour(steps: Double): Int {
        if (steps < 0) return DARK
        val at = sqrt(max(0.0, steps)) * 0.13 % 1.0
        val i = STOPS.indexOfLast { it.first <= at }.coerceIn(0, STOPS.size - 2)
        return blend(STOPS[i].second, STOPS[i + 1].second, ((at - STOPS[i].first) / (STOPS[i + 1].first - STOPS[i].first)).toFloat()) or DARK_ALPHA
    }

    private fun newton(fromX: Double, fromY: Double): Int {
        var x = fromX; var y = fromY
        for (i in 0 until 60) {
            val xx = x * x - y * y; val yy = 2 * x * y
            val size = xx * xx + yy * yy
            if (size < 1e-18) return DARK
            // z - (z³ - 1) / 3z² = 2z/3 + 1/3z²
            val nextX = 2 * x / 3 + xx / (3 * size); val nextY = 2 * y / 3 - yy / (3 * size)
            val moved = abs(nextX - x) + abs(nextY - y)
            x = nextX; y = nextY
            if (moved < 1e-6) {
                val root = if (x > 0) 0 else if (y > 0) 1 else 2
                return blend(NEWTON[root], DARK, min(0.92f, (i / 22f))) or DARK_ALPHA
            }
        }
        return DARK
    }

    private fun carpet(fromX: Double, fromY: Double, unit: Double): Int {
        if (fromX !in 0.0..1.0 || fromY !in 0.0..1.0) return 0
        var x = fromX; var y = fromY; var size = 1.0; var level = 0
        while (size > unit * 1.5) {
            x *= 3; y *= 3; size /= 3
            if (x.toInt() == 1 && y.toInt() == 1) return tone(level) and 0xFFFFFF or 0x38000000
            x -= x.toInt(); y -= y.toInt(); level++
        }
        return tone((fromX * 5).toInt())
    }

    private fun triangle(x: Double, y: Double, unit: Double): Int {
        // In steps along two sides of the triangle: a place is taken out when both halves are past the middle.
        var b = y / (sqrt(3.0) / 2); var a = x - b / 2
        if (a < 0 || b < 0 || a + b > 1) return 0
        var size = 1.0; var level = 0
        val far = a
        while (size > unit * 1.5) {
            a *= 2; b *= 2; size /= 2
            if (a >= 1) a -= 1 else if (b >= 1) b -= 1 else if (a + b > 1) return tone(level) and 0xFFFFFF or 0x30000000
            level++
        }
        return tone((far * 5).toInt())
    }

    private fun tone(level: Int) = TONES[level % TONES.size]

    private fun fern(view: View): IntArray {
        val hits = IntArray(view.columns * view.rows)
        var x = 0.0; var y = 0.0; var seed = 1L
        repeat(700_000) {
            seed = seed * 6364136223846793005L + 1442695040888963407L
            val pick = (seed ushr 33) % 100
            val now = x
            if (pick < 1) { x = 0.0; y *= 0.16 } else if (pick < 86) { x = 0.85 * now + 0.04 * y; y = -0.04 * now + 0.85 * y + 1.6 }
            else if (pick < 93) { x = 0.2 * now - 0.26 * y; y = 0.23 * now + 0.22 * y + 1.6 } else { x = -0.15 * now + 0.28 * y; y = 0.26 * now + 0.24 * y + 0.44 }
            val column = ((x - view.x) / view.unit + view.columns / 2.0).toInt(); val row = (view.rows / 2.0 - (y - view.y) / view.unit).toInt()
            if (column in 0 until view.columns && row in 0 until view.rows) hits[row * view.columns + column]++
        }
        return IntArray(hits.size) { if (hits[it] == 0) 0 else blend(0x1F8A4C, 0xC9F27B, min(1f, hits[it] / 9f)) or DARK_ALPHA }
    }

    // ---- Lines ----

    private fun line(sheet: Sheet, area: Rect, x: Double, y: Double, unit: Double) {
        val line = LINES.getValue(kind)
        val points = FloatArray(line.size) { if (it % 2 == 0) (area.middleX + (line[it] - x) / unit).toFloat() else (area.middleY - (line[it] - y) / unit).toFloat() }
        val filled = if (kind == FractalKind.Snowflake) clipFill(points, area) else FloatArray(0)
        if (filled.size >= 6) sheet.add(Fill(part, Ink.Blue, filled, alpha = 0.28f))
        val step = hypotOf(points)
        // Its colour changes along the way, which shows how the line runs.
        val many = if (kind == FractalKind.Snowflake) 1 else 24
        val count = points.size / 2
        for (k in 0 until many) {
            val from = (count - 1) * k / many; val to = (count - 1) * (k + 1) / many
            val inks = listOf(Ink.Blue, Ink.Teal, Ink.Green, Ink.Yellow, Ink.Orange, Ink.Red)
            for (piece in clipLine(points.copyOfRange(2 * from, 2 * to + 2), area)) sheet.add(Stroke(part, inks[if (many == 1) 0 else k * inks.size / many], piece, (step * 0.42f).coerceIn(1.1f, 5f)))
        }
    }

    private fun hypotOf(points: FloatArray) = kotlin.math.hypot(points[2] - points[0], points[3] - points[1])

    private fun tree(sheet: Sheet, area: Rect, x: Double, y: Double, unit: Double) {
        fun branch(fromX: Double, fromY: Double, way: Double, long: Double, level: Int) {
            val toX = fromX + cos(way) * long; val toY = fromY + sin(way) * long
            val points = floatArrayOf((area.middleX + (fromX - x) / unit).toFloat(), (area.middleY - (fromY - y) / unit).toFloat(), (area.middleX + (toX - x) / unit).toFloat(), (area.middleY - (toY - y) / unit).toFloat())
            val wide = (long * 0.11 / unit).toFloat().coerceIn(1.2f, 60f)
            for (piece in clipLine(points, area)) sheet.add(Stroke(part, if (level < 4) Ink.Brown else if (level < 7) Ink.Green else Ink.Teal, piece, wide))
            if (level == 9) return
            branch(toX, toY, way + 0.42, long * 0.76, level + 1)
            branch(toX, toY, way - 0.50, long * 0.72, level + 1)
        }
        branch(0.0, 0.0, PI / 2, 0.85, 0)
    }

    private companion object {
        const val DARK = 0xFF05060F.toInt()
        const val DARK_ALPHA = 0xFF000000.toInt()
        val STOPS = listOf(0.0 to 0x04126B, 0.16 to 0x206BCB, 0.42 to 0xEDFFFF, 0.6425 to 0xFFAA00, 0.8575 to 0x2A0A12, 1.0 to 0x04126B)
        val NEWTON = intArrayOf(0x4C8DFF, 0xFFB43A, 0xF2557A)
        val TONES = intArrayOf(0xFF4C8DFF.toInt(), 0xFF2BC4B6.toInt(), 0xFF6FD36B.toInt(), 0xFFFFC53D.toInt(), 0xFFFF8A4C.toInt())

        val LINES by lazy { mapOf(FractalKind.Snowflake to snowflake(), FractalKind.Dragon to dragon(), FractalKind.Hilbert to hilbert()) }

        fun snowflake(): DoubleArray {
            var line = listOf(0.0 to 0.0, 0.5 to sqrt(3.0) / 2, 1.0 to 0.0, 0.0 to 0.0)
            repeat(5) {
                line = line.zipWithNext().flatMap { (a, b) ->
                    val dx = (b.first - a.first) / 3; val dy = (b.second - a.second) / 3
                    listOf(a, a.first + dx to a.second + dy, a.first + 1.5 * dx - dy * sqrt(3.0) / 2 to a.second + 1.5 * dy + dx * sqrt(3.0) / 2, a.first + 2 * dx to a.second + 2 * dy)
                } + line.last()
            }
            return line.flatMap { listOf(it.first, it.second) }.toDoubleArray()
        }

        fun dragon(): DoubleArray {
            val folds = 12
            val long = 2.0.pow(-folds / 2.0)
            var way = -PI / 4 * folds; var x = 0.0; var y = 0.0
            val out = DoubleArray(((1 shl folds) + 1) * 2)
            for (i in 1..(1 shl folds)) {
                x += cos(way) * long; y += sin(way) * long
                out[2 * i] = x; out[2 * i + 1] = y
                way += if ((i and -i) shl 1 and i != 0) -PI / 2 else PI / 2
            }
            return out
        }

        fun hilbert(): DoubleArray {
            val size = 64
            return DoubleArray(size * size * 2) { k ->
                var x = 0; var y = 0; var left = k / 2; var s = 1
                while (s < size) {
                    val rx = 1 and (left / 2); val ry = 1 and (left xor rx)
                    if (ry == 0) { if (rx == 1) { x = s - 1 - x; y = s - 1 - y }; val old = x; x = y; y = old }
                    x += s * rx; y += s * ry; left /= 4; s *= 2
                }
                ((if (k % 2 == 0) x else y) + 0.5) / size
            }
        }
    }
}
