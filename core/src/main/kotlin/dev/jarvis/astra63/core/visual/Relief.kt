package dev.jarvis.astra63.core.visual

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

// Gives a drawing made of flat shapes a thickness, light and a view that can be turned. What was drawn later stands
// further out, so nothing that was in front is ever hidden.

private const val TURN = -0.3
private const val TILT = 0.13
private val TURNS = -0.95..0.95
private val TILTS = -0.6..0.75

/** With more marks than this, each frame would take too long. */
private const val MOST_RAISED = 700
private const val HIGHEST = 34f

/** Draws what [draw] draws, standing out from its ground. */
internal fun raised(sheet: Sheet, top: Float, height: Float, draw: (Sheet) -> Unit) {
    // It begins as the flat drawing that it is made of, and its depth shows as it turns.
    val rest = 1 - (sheet.values[SWING] ?: 0.0)
    val turn = (sheet.values[TURNED] ?: (TURN * rest)).coerceIn(TURNS)
    val tilt = (sheet.values[TILTED] ?: (TILT * rest)).coerceIn(TILTS)
    val flat = Sheet(sheet.width, sheet.bleed, sheet.type, sheet.slots, sheet.values, sheet.seconds)
    draw(flat)
    val relief = Relief(sheet, sheet.width / 2, top + height / 2, max(sheet.width, height) / 2, turn, tilt, sheet.values[ZOOM] ?: 1.0)
    relief.raise(flat.marks, flat.marks.size <= MOST_RAISED)
    // A finger touches what it sees, so its place goes back to where that was drawn.
    for (spot in flat.spots) sheet.spots += Spot(spot.part, spot.item) { x, y -> relief.back(x, y).let { (px, py) -> spot.away(px, py) } }
    sheet.tracks += flat.tracks
    flat.readout?.let { sheet.readout = it }
    sheet.grabs += Grab(Rect(0f, top, sheet.width, top + height), turn, tilt, TILTS, TURNS)
}

/** For a film: it turns to one side and to the other, and is flat again at the end. */
internal fun swayed(share: Double) = mapOf(TURNED to -0.45 * sin(2 * PI * share), TILTED to TILT * (1 - cos(2 * PI * share)))

private class Relief(private val sheet: Sheet, private val midX: Float, private val midY: Float, reach: Float, turn: Double, tilt: Double, zoom: Double) {
    private val camera = Camera(turn, tilt, Spot3(0.0, 0.0, 0.0), midX.toDouble(), midY.toDouble(), zoom, reach.toDouble() * 0.8)

    /** The drawing stands upright: x to the right, y down, and [out] towards the owner. */
    private fun at(x: Float, y: Float, out: Float) = camera.place(Spot3((x - midX).toDouble(), -out.toDouble(), (midY - y).toDouble()))
    private fun way(x: Float, y: Float, out: Float) = lit(camera.seen(Spot3(x.toDouble(), -out.toDouble(), -y.toDouble()).unit))

    /** Where the finger would be if the drawing were flat. */
    fun back(x: Float, y: Float): Pair<Float, Float> {
        var px = x; var py = y
        repeat(8) { val seen = at(px, py, 6f); px += x - seen.x; py += y - seen.y }
        return px to py
    }

    /** A thing that stands out from the ground, and how far its front is. */
    private class Raised(val box: Rect, val front: Float)
    private val stands = ArrayList<Raised>()

    /** Whether the last disc was a plate. */
    private var carried = false

    private fun floor(box: Rect): Float {
        var most = 0f
        for (one in stands) if (one.front > most && one.box.meets(box)) most = one.front
        // A tall stack is pressed together, because things far out would seem to float beside where they were drawn.
        return HIGHEST * (1 - exp(-most / HIGHEST))
    }

    fun raise(marks: List<Mark>, solid: Boolean) {
        for ((i, mark) in marks.withIndex()) when (mark) {
            is Disc -> disc(mark, solid, marks, i)
            is Fill -> fill(mark, solid)
            is Stroke -> stroke(mark, solid)
            is Words -> {
                val wide = sheet.type.width(mark.text, mark.size, mark.bold)
                val left = mark.x - wide * (mark.align + 1) / 2
                val seen = at(mark.x, mark.y, floor(Rect(left + 1, mark.y - mark.size / 3, left + wide - 1, mark.y + mark.size / 3)) + 1)
                sheet.add(Words(mark.part, mark.ink, seen.x, seen.y, mark.text, mark.size, mark.align, mark.bold, mark.alpha))
            }
            is Mesh, is Raster -> sheet.add(mark)
        }
    }

    private fun disc(mark: Disc, solid: Boolean, marks: List<Mark>, index: Int) {
        val box = Rect.around(mark.x, mark.y, 2 * mark.radius, 2 * mark.radius)
        val low = if (solid) floor(box) else 0f
        // A ball needs no outline, because its light shows where it ends.
        if (mark.ring > 0 && (marks.getOrNull(index - 1) as? Disc)?.let { it.ring == 0f && it.x == mark.x && it.y == mark.y && it.radius == mark.radius && !carried } == true) return
        // An outline or a hole.
        if (mark.ring > 0 || mark.ink == Ink.Ground || mark.handle) {
            val seen = at(mark.x, mark.y, low + 1)
            if (mark.handle) sheet.add(Disc(mark.part, mark.ink, seen.x, seen.y, mark.radius * seen.grows, mark.ring, true, mark.alpha))
            else {
                val round = around(mark.x, mark.y, mark.radius, low + 1)
                if (mark.ring > 0) rod(mark.part, mark.ink, round, mark.ring, mark.alpha, closed = true) else sheet.add(Fill(mark.part, mark.ink, round, alpha = mark.alpha))
            }
            return
        }
        // Something is drawn on it, such as the hands of a clock, so it is a plate. Otherwise it is a ball.
        val carries = solid && (index + 1 until marks.size).any { k ->
            when (val on = marks[k]) {
                is Disc -> on.part != mark.part && on.radius < mark.radius && hypot(on.x - mark.x, on.y - mark.y) < mark.radius * 0.9f
                is Stroke -> on.part != mark.part && on.points.size >= 4 && (0 until on.points.size / 2).any { hypot(on.points[2 * it] - mark.x, on.points[2 * it + 1] - mark.y) < mark.radius * 0.8f }
                is Fill -> on.part != mark.part && on.ink != Ink.Ground && bounds(on.points).let { hypot(it.middleX - mark.x, it.middleY - mark.y) < mark.radius }
                else -> false
            }
        }
        carried = carries && mark.radius > 7
        if (carried) return slab(mark.part, mark.ink, circle(mark.x, mark.y, mark.radius), box, low, min(26f, mark.radius * 0.3f), mark.alpha)
        val out = low + min(mark.radius * 0.25f, 10f)
        val seen = at(mark.x, mark.y, out)
        sheet.add(Disc(mark.part, mark.ink, seen.x, seen.y, mark.radius * seen.grows, alpha = mark.alpha, ball = true))
        if (mark.alpha > 0.5f) stands += Raised(box.grown(-mark.radius * 0.2f), out)
    }

    private fun circle(x: Float, y: Float, radius: Float) = arc(x, y, radius, radius, 0.0, 2 * PI).let { it.copyOf(it.size - 2) }
    private fun around(x: Float, y: Float, radius: Float, out: Float) = placed(circle(x, y, radius), out)
    private fun placed(points: FloatArray, out: Float) = FloatArray(points.size).also { for (i in 0 until points.size / 2) { val seen = at(points[2 * i], points[2 * i + 1], out); it[2 * i] = seen.x; it[2 * i + 1] = seen.y } }

    private fun fill(mark: Fill, solid: Boolean) {
        val box = bounds(mark.points)
        val low = if (solid) floor(box.grown(-1f)) else 0f
        if (!solid || mark.ink == Ink.Ground || mark.alpha < 0.5f) {
            sheet.add(Fill(mark.part, mark.ink, placed(mark.points, low + 1), mark.round, mark.alpha))
            return
        }
        // Grass, sky and other grounds are thin, so that what lies on them does not float.
        val thick = (min(box.width, box.height) * 0.22f).coerceIn(3f, if (box.width > 0.85f * sheet.width) 10f else 28f)
        slab(mark.part, mark.ink, if (mark.round > 0) softened(mark.points, mark.round) else mark.points, box, low, thick, mark.alpha)
    }

    /** A plate with sides. Its edge is a little brighter, as if it were cut at a slant. */
    private fun slab(part: Int, ink: Ink, points: FloatArray, box: Rect, low: Float, thick: Float, alpha: Float) {
        val count = points.size / 2
        val front = Array(count) { at(points[2 * it], points[2 * it + 1], low + thick) }
        val foot = Array(count) { at(points[2 * it], points[2 * it + 1], low) }
        val area = (0 until count).sumOf { i -> val j = (i + 1) % count; (points[2 * i] * points[2 * j + 1] - points[2 * j] * points[2 * i + 1]).toDouble() }
        val out = if (area > 0) 1f else -1f
        val ways = Array(count) { i -> val j = (i + 1) % count
            val dx = points[2 * j] - points[2 * i]; val dy = points[2 * j + 1] - points[2 * i + 1]
            val long = hypot(dx, dy).coerceAtLeast(1e-6f)
            floatArrayOf(out * dy / long, -out * dx / long)
        }
        val sides = ArrayList<Pile.Corner>()
        for (i in 0 until count) {
            val j = (i + 1) % count
            val towards = camera.seen(Spot3(ways[i][0].toDouble(), 0.0, -ways[i][1].toDouble()))
            if (towards.z <= 0) continue
            // Gentle turns share their light, and sharp corners do not.
            fun light(other: Int): Float {
                val here = ways[i]; val there = ways[other]
                return if (here[0] * there[0] + here[1] * there[1] > 0.7f) way(here[0] + there[0], here[1] + there[1], 0f) else way(here[0], here[1], 0f)
            }
            val a = light((i + count - 1) % count) * 0.9f - 0.12f; val b = light(j) * 0.9f - 0.12f
            sides += Pile.Corner(foot[i], a, ink); sides += Pile.Corner(foot[j], b, ink); sides += Pile.Corner(front[j], b, ink)
            sides += Pile.Corner(foot[i], a, ink); sides += Pile.Corner(front[j], b, ink); sides += Pile.Corner(front[i], a, ink)
        }
        if (sides.isNotEmpty()) sheet.add(mesh(part, sides, alpha))
        val face = FloatArray(points.size) { if (it % 2 == 0) front[it / 2].x else front[it / 2].y }
        val light = way(0f, 0f, 1f)
        sheet.add(Fill(part, ink, face, alpha = alpha, light = light * 0.5f + 0.02f))
        if (min(box.width, box.height) > 12) sheet.add(Stroke(part, ink, face, 1.4f, closed = true, alpha = 0.8f * alpha, light = 0.42f))
        stands += Raised(box.grown(-1.5f), low + thick)
    }

    private fun mesh(part: Int, corners: List<Pile.Corner>, alpha: Float) = Mesh(
        part, FloatArray(corners.size * 2) { if (it % 2 == 0) corners[it / 2].at.x else corners[it / 2].at.y }, ByteArray(corners.size) { corners[it].ink.ordinal.toByte() },
        ByteArray(corners.size) { corners[it].next.ordinal.toByte() }, FloatArray(corners.size), FloatArray(corners.size) { corners[it].light }, alpha,
    )

    private fun stroke(mark: Stroke, solid: Boolean) {
        val box = bounds(mark.points)
        // A line passes in front of everything it crosses, all along.
        val low = if (solid) floor(box.grown(1f)) else 0f
        val points = placed(mark.points, low + mark.width / 2)
        if (!solid || mark.dashed || mark.alpha < 0.5f || mark.width < 2.6f || mark.ink == Ink.Ground) {
            sheet.add(Stroke(mark.part, mark.ink, points, mark.width, mark.dashed, mark.arrow, mark.closed, mark.alpha))
            return
        }
        rod(mark.part, mark.ink, points, mark.width, mark.alpha, mark.closed, mark.arrow)
    }

    /** A line that is round like a rod: dark at its edges and bright along its upper side. */
    private fun rod(part: Int, ink: Ink, points: FloatArray, width: Float, alpha: Float, closed: Boolean = false, arrow: Boolean = false) {
        sheet.add(Stroke(part, ink, points, width * 1.12f, arrow = arrow, closed = closed, alpha = alpha, light = -0.22f))
        if (alpha < 0.95f) return
        fun shifted(by: Float) = FloatArray(points.size) { points[it] - by }
        sheet.add(Stroke(part, ink, shifted(width * 0.08f), width * 0.66f, closed = closed, alpha = alpha, light = 0.06f))
        sheet.add(Stroke(part, ink, shifted(width * 0.17f), width * 0.24f, closed = closed, alpha = alpha * 0.9f, light = 0.5f))
    }
}

/** [points] with every sharp corner made round by [by], as real places instead of a hint to the app. */
internal fun softened(points: FloatArray, by: Float): FloatArray {
    val count = points.size / 2
    if (count > 40) return points
    val out = ArrayList<Float>()
    for (i in 0 until count) {
        val x = points[2 * i]; val y = points[2 * i + 1]
        val a = (i + count - 1) % count; val b = (i + 1) % count
        val ax = points[2 * a] - x; val ay = points[2 * a + 1] - y; val bx = points[2 * b] - x; val by2 = points[2 * b + 1] - y
        val la = hypot(ax, ay); val lb = hypot(bx, by2)
        val cut = min(by, min(la, lb) / 2)
        if (la < 1e-3f || lb < 1e-3f || abs(ax * by2 - ay * bx) < 0.02f * la * lb) { out += x; out += y; continue }
        val x0 = x + ax / la * cut; val y0 = y + ay / la * cut; val x1 = x + bx / lb * cut; val y1 = y + by2 / lb * cut
        for (k in 0..4) { val t = k / 4f; val s = 1 - t; out += s * s * x0 + 2 * s * t * x + t * t * x1; out += s * s * y0 + 2 * s * t * y + t * t * y1 }
    }
    return out.toFloatArray()
}
