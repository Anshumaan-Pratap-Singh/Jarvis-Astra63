package dev.jarvis.astra63.core.visual

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** Sizes of words, in sp. */
internal const val SMALL = 13f
internal const val NORMAL = 15f
internal const val LARGE = 17f
internal const val FIGURE = 26f

/** How thick lines are, in dp: what is measured, what joins things, and what only helps to read. */
internal const val DATA_LINE = 2.5f
internal const val LINK_LINE = 2f
internal const val GRID_LINE = 1f

/** How strongly a line of the grid shows, and the line of nought. */
internal const val GRID_ALPHA = 0.16f
internal const val NOUGHT_ALPHA = 0.5f

/** The names under which [Frame.touch] keeps what the owner points at. A formula cannot use them. */
internal const val CHOSEN_PART = "#part"
internal const val CHOSEN_ITEM = "#item"
internal const val TRACE = "#trace"
internal const val TRACE_AT = "#at"

/** How close a finger must come, in dp. */
private const val REACH = 14f
private const val MOST_MARKS = 6_000

/** A film follows no more graphs than this, each for as long as it points at so many other things, and points at no more things than that. */
private const val MOST_TRACKS = 3
private const val TRACK_STOPS = 3
private const val MOST_STOPS = 14

internal class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width get() = right - left
    val height get() = bottom - top
    val middleX get() = (left + right) / 2
    val middleY get() = (top + bottom) / 2
    fun holds(x: Float, y: Float) = x in left..right && y in top..bottom
    fun meets(other: Rect) = left < other.right && other.left < right && top < other.bottom && other.top < bottom
    fun overlap(other: Rect) = maxOf(0f, minOf(right, other.right) - maxOf(left, other.left)) * maxOf(0f, minOf(bottom, other.bottom) - maxOf(top, other.top))
    fun moved(dx: Float, dy: Float) = Rect(left + dx, top + dy, right + dx, bottom + dy)
    fun grown(by: Float) = Rect(left - by, top - by, right + by, bottom + by)

    /** How far a point is from it, or 0 inside. */
    fun away(x: Float, y: Float) = hypot(maxOf(left - x, 0f, x - right), maxOf(top - y, 0f, y - bottom))

    companion object {
        fun around(x: Float, y: Float, width: Float, height: Float) = Rect(x - width / 2, y - height / 2, x + width / 2, y + height / 2)
    }
}

/** Something a finger can choose. */
internal class Spot(val part: Int, val item: Int, val away: (x: Float, y: Float) -> Float)

/** A graph that a finger can follow. [at] turns a place on the screen into x, and [lift] gives the curve's height there. */
internal class Track(val part: Int, item: Int, val area: Rect, val at: (x: Float) -> Double, val lift: (x: Float) -> Float?) {
    val id = part * 100 + item
}

/** Room where a finger turns the picture, how it is turned now, and how far it may go. With a [slide], the finger moves it instead, by that much for each dp. */
internal class Grab(val area: Rect, val turn: Double, val tilt: Double, val tilts: ClosedFloatingPointRange<Double>, val turns: ClosedFloatingPointRange<Double>?, val slide: Double = 0.0)

/**
 * Collects the marks of one frame.
 *
 * @property seconds The time since the picture began to move.
 * @property deep Drawn shapes get a thickness, light and a view that can be turned.
 * @property bleed How far lines may go beyond both sides, to the edge of the screen.
 */
internal class Sheet(
    val width: Float, val bleed: Float, val type: Lettering, val slots: DoubleArray, val values: Map<String, Double>, val seconds: Double = 0.0, val deep: Boolean = false,
) {
    val marks = ArrayList<Mark>()
    val spots = ArrayList<Spot>()
    val tracks = ArrayList<Track>()
    val grabs = ArrayList<Grab>()

    /** The numbers of the axes in space, until the labels know where they are. */
    val numbers = ArrayList<Words>()
    var readout: String? = null

    val chosenPart = values[CHOSEN_PART]?.toInt() ?: -1
    val chosenItem = values[CHOSEN_ITEM]?.toInt() ?: -1
    val trace = values[TRACE]?.toInt() ?: -1
    val traceAt = values[TRACE_AT] ?: Double.NaN

    fun chose(part: Int, item: Int) = part == chosenPart && item == chosenItem

    /** Everything but the chosen one of [part] steps back. */
    fun strength(part: Int, item: Int) = if (chosenPart != part || chosenItem < 0 || chosenItem == item) 1f else 0.28f

    fun add(mark: Mark) { if (marks.size < MOST_MARKS) marks += mark }

    fun stroke(part: Int, ink: Ink, points: FloatArray, width: Float, dashed: Boolean = false, arrow: Boolean = false, closed: Boolean = false, alpha: Float = 1f, cased: Boolean = true) {
        if (points.size < 4 || points.any { !it.isFinite() }) return
        if (ink in PALE && cased) add(Stroke(part, Ink.Line, points, width + 3, dashed, arrow, closed, alpha))
        add(Stroke(part, ink, points, width, dashed, arrow, closed, alpha))
    }

    fun fill(part: Int, ink: Ink, points: FloatArray, round: Float = 0f, alpha: Float = 1f) {
        if (points.size < 6 || points.any { !it.isFinite() }) return
        add(Fill(part, ink, points, if (ink in PALE) minOf(round, 2f) else round, alpha))
        if (ink in PALE && round < 6f) add(Stroke(part, Ink.Line, points, 2f, closed = true, alpha = alpha))
    }

    fun box(part: Int, ink: Ink, at: Rect, round: Float = 0f, alpha: Float = 1f) {
        val points = floatArrayOf(at.left, at.top, at.right, at.top, at.right, at.bottom, at.left, at.bottom)
        if (ink in PALE && round > 0) add(Fill(part, Ink.Line, floatArrayOf(at.left - 2, at.top - 2, at.right + 2, at.top - 2, at.right + 2, at.bottom + 2, at.left - 2, at.bottom + 2), round + 2, alpha))
        fill(part, ink, points, minOf(round, at.width / 2, at.height / 2).coerceAtLeast(0f), alpha)
    }

    fun disc(part: Int, ink: Ink, x: Float, y: Float, radius: Float, ring: Float = 0f, alpha: Float = 1f, handle: Boolean = false) {
        if (!x.isFinite() || !y.isFinite() || !(radius > 0) || !radius.isFinite()) return
        if (ink in PALE && ring > 0) add(Disc(part, Ink.Line, x, y, radius, ring + 3, alpha = alpha))
        add(Disc(part, ink, x, y, radius, ring, handle, alpha))
        if (ink in PALE && ring == 0f) add(Disc(part, Ink.Line, x, y, radius, 2f, alpha = alpha))
    }

    fun words(part: Int, ink: Ink, x: Float, y: Float, text: String, size: Float, align: Int = 0, bold: Boolean = false, alpha: Float = 1f) {
        if (text.isBlank() || !x.isFinite() || !y.isFinite()) return
        add(Words(part, ink, x, y, text, size, align, bold, alpha))
    }

    /** Several lines of words around the height [middle]. */
    fun lines(part: Int, ink: Ink, x: Float, middle: Float, lines: List<String>, size: Float, align: Int = 0, bold: Boolean = false, alpha: Float = 1f) {
        val high = type.high(size)
        lines.forEachIndexed { i, line -> words(part, ink, x, middle + (i - (lines.size - 1) / 2f) * high, line, size, align, bold, alpha) }
    }

    fun spot(part: Int, item: Int, at: Rect) { spots += Spot(part, item, at::away) }

    /** See [Frame.stops]. */
    val stops get() = if (tracks.isNotEmpty()) tracks.distinctBy { it.id }.size.coerceAtMost(MOST_TRACKS) * TRACK_STOPS else spots.distinctBy { it.part to it.item }.size.takeIf { it <= MOST_STOPS } ?: 0

    /** See [Frame.point]. */
    fun point(share: Double): Map<String, Double> {
        if (stops == 0) return emptyMap()
        if (tracks.isEmpty()) return spots.distinctBy { it.part to it.item }.let { all -> all[(share * all.size).toInt().coerceIn(all.indices)] }
            .let { mapOf(CHOSEN_PART to it.part.toDouble(), CHOSEN_ITEM to it.item.toDouble(), TRACE to -1.0) }
        val lines = tracks.distinctBy { it.id }.take(MOST_TRACKS)
        val along = share.coerceIn(0.0, 1.0) * lines.size
        val line = along.toInt().coerceAtMost(lines.size - 1)
        val area = lines[line].area
        return trace(lines[line], area.left + area.width * gently(along - line).toFloat())
    }

    /** What a finger changes. Empty when there is nothing under it. */
    fun touch(x: Float, y: Float, down: Boolean): Map<String, Double> {
        if (!x.isFinite() || !y.isFinite()) return emptyMap()
        // A finger that is already following a curve keeps it, wherever it goes.
        if (!down) tracks.firstOrNull { it.id == trace }?.let { return changed(trace(it, x)) }
        val held = values[HOLD]?.toInt() ?: -1
        if (!down) grabs.getOrNull(held)?.let { return changed(turned(it, x, y)) }

        val found = under(x, y, down)
        if (!down || found[TRACE].let { it != null && it >= 0 }) return changed(if (held < 0) found else found + (HOLD to -1.0))
        val grab = grabs.indexOfFirst { it.area.holds(x, y) }
        if (grab < 0) return changed(if (held < 0) found else found + (HOLD to -1.0))
        // A finger here may be about to turn the picture, so it remembers where it began.
        val at = grabs[grab]
        return changed(found + mapOf(
            HOLD to grab.toDouble(), HOLD_X to x.toDouble(), HOLD_Y to y.toDouble(), HOLD_TURN to at.turn, HOLD_TILT to at.tilt, TURNED to at.turn, TILTED to at.tilt,
            PIN_X to x.toDouble(), PIN_Y to y.toDouble(),
        ))
    }

    /** A finger that goes right across turns the picture by half a turn, and it goes with the finger. */
    private fun turned(grab: Grab, x: Float, y: Float): Map<String, Double> {
        val by = Math.PI / maxOf(200f, minOf(width, 420f))
        val turn = (values[HOLD_TURN] ?: 0.0) + (x - (values[HOLD_X] ?: x.toDouble())) * if (grab.slide > 0) -grab.slide else by
        val tilt = (values[HOLD_TILT] ?: 0.0) + (y - (values[HOLD_Y] ?: y.toDouble())) * if (grab.slide > 0) grab.slide else by
        return mapOf(TURNED to (grab.turns?.let { turn.coerceIn(it) } ?: turn), TILTED to tilt.coerceIn(grab.tilts))
    }

    /** Nothing at all when everything would stay as it is. */
    private fun changed(to: Map<String, Double>) = if (to.all { (name, value) -> values[name] == value }) emptyMap() else to

    private fun under(x: Float, y: Float, down: Boolean): Map<String, Double> {
        val spot = spots.minByOrNull { it.away(x, y) }?.takeIf { it.away(x, y) <= REACH }
        val track = tracks.filter { it.area.grown(8f).holds(x, y) }.nearest(x, y)
        val gap = track?.lift?.invoke(x)?.let { abs(it - y) } ?: Float.MAX_VALUE
        if (track != null && gap < 44 && (spot == null || spot.away(x, y) > 0)) return trace(track, x)
        if (spot != null) return mapOf(CHOSEN_PART to spot.part.toDouble(), CHOSEN_ITEM to spot.item.toDouble(), TRACE to -1.0)
        if (chosenPart < 0 && trace < 0 || !down) return emptyMap()
        return mapOf(CHOSEN_PART to -1.0, CHOSEN_ITEM to -1.0, TRACE to -1.0)
    }

    private fun List<Track>.nearest(x: Float, y: Float) = minByOrNull { track -> track.lift(x)?.let { abs(it - y) } ?: Float.MAX_VALUE }

    private fun trace(track: Track, x: Float) = mapOf(
        CHOSEN_PART to -1.0, CHOSEN_ITEM to -1.0, TRACE to track.id.toDouble(), TRACE_AT to track.at(x),
    )
}

/** The points of an arc, with angles in radians anticlockwise from the right. */
internal fun arc(x: Float, y: Float, rx: Float, ry: Float, from: Double, to: Double, close: Boolean = false): FloatArray {
    val turn = (to - from).coerceIn(-2 * PI, 2 * PI)
    val count = (abs(turn) * maxOf(rx, ry) / 5).toInt().coerceIn(8, 90)
    return FloatArray((count + 1) * 2 + if (close) 2 else 0) { i ->
        when {
            i >= (count + 1) * 2 -> if (i % 2 == 0) x else y
            i % 2 == 0 -> x + rx * cos(from + turn * (i / 2) / count).toFloat()
            else -> y - ry * sin(from + turn * (i / 2) / count).toFloat()
        }
    }
}

/** The parts of a line that lie inside [area]. */
internal fun clipLine(points: FloatArray, area: Rect): List<FloatArray> {
    if (points.indices.all { i -> if (i % 2 == 0) points[i] in area.left..area.right else points[i] in area.top..area.bottom }) return listOf(points)
    val found = ArrayList<FloatArray>()
    var now = FloatArray(points.size + 4)
    var size = 0
    fun put(x: Float, y: Float) { if (size + 2 > now.size) now = now.copyOf(now.size * 2); now[size++] = x; now[size++] = y }
    fun end() { if (size >= 4) found += now.copyOf(size); size = 0 }
    for (i in 0 until points.size / 2 - 1) {
        val x0 = points[2 * i].toDouble(); val y0 = points[2 * i + 1].toDouble()
        val dx = points[2 * i + 2] - x0; val dy = points[2 * i + 3] - y0
        var from = 0.0
        var to = 1.0
        fun edge(p: Double, q: Double) {
            if (p == 0.0) { if (q < 0) to = -1.0 } else if (p < 0) from = maxOf(from, q / p) else to = minOf(to, q / p)
        }
        edge(-dx, x0 - area.left); edge(dx, area.right - x0); edge(-dy, y0 - area.top); edge(dy, area.bottom - y0)
        if (from > to || !(dx + dy).isFinite()) { end(); continue }
        if (size == 0 || from > 0) { end(); put((x0 + from * dx).toFloat(), (y0 + from * dy).toFloat()) }
        put((x0 + to * dx).toFloat(), (y0 + to * dy).toFloat())
        if (to < 1) end()
    }
    end()
    return found
}

/** The part of a filled shape that lies inside [area]. */
internal fun clipFill(points: FloatArray, area: Rect): FloatArray {
    var now = points
    for (side in 0..3) {
        if (now.size < 6) return FloatArray(0)
        fun inside(x: Float, y: Float) = when (side) { 0 -> x >= area.left; 1 -> x <= area.right; 2 -> y >= area.top; else -> y <= area.bottom }
        val next = ArrayList<Float>(now.size + 8)
        val count = now.size / 2
        for (i in 0 until count) {
            val x0 = now[2 * i]; val y0 = now[2 * i + 1]
            val x1 = now[2 * ((i + 1) % count)]; val y1 = now[2 * ((i + 1) % count) + 1]
            val first = inside(x0, y0)
            if (first) { next += x0; next += y0 }
            if (first != inside(x1, y1)) {
                val limit = when (side) { 0 -> area.left; 1 -> area.right; 2 -> area.top; else -> area.bottom }
                if (side < 2) { next += limit; next += y0 + (y1 - y0) * (limit - x0) / (x1 - x0) } else { next += x0 + (x1 - x0) * (limit - y0) / (y1 - y0); next += limit }
            }
        }
        now = next.toFloatArray()
    }
    return now
}

/** Whether a shape covers a point. */
internal fun covers(points: FloatArray, x: Float, y: Float): Boolean {
    var inside = false
    var j = points.size / 2 - 1
    for (i in 0 until points.size / 2) {
        val yi = points[2 * i + 1]; val yj = points[2 * j + 1]
        if ((yi > y) != (yj > y) && x < (points[2 * j] - points[2 * i]) * (y - yi) / (yj - yi) + points[2 * i]) inside = !inside
        j = i
    }
    return inside
}
