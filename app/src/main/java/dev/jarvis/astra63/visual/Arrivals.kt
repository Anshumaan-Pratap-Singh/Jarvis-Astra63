package dev.jarvis.astra63.visual

import dev.jarvis.astra63.core.visual.Disc
import dev.jarvis.astra63.core.visual.Fill
import dev.jarvis.astra63.core.visual.Mark
import dev.jarvis.astra63.core.visual.Mesh
import dev.jarvis.astra63.core.visual.Raster
import dev.jarvis.astra63.core.visual.Stroke
import dev.jarvis.astra63.core.visual.Words
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

private const val MS = 1_000_000L

/**
 * Draws in the parts that a new version of a picture brings, in the order they were written. Lines lead, and shapes and
 * words follow while the line is still being drawn. A part that is on screen already never starts again.
 */
internal class Arrivals(shown: Collection<Int> = emptyList()) {
    private class Arrival(val start: Long, val end: Long, val leadMs: Float, val spreadMs: Float, val marks: Int) {
        var met = 0
    }

    private val known = HashSet(shown)
    private val coming = HashMap<Int, Arrival>()
    private var latest = Long.MIN_VALUE

    /** A new version has come, but [begin] has not yet seen it. Its new parts stay hidden until then. */
    var waiting = false
        private set

    val shown: Set<Int> get() = known
    val busy get() = waiting || coming.isNotEmpty()

    /** The next version may bring new parts. Everything in [marks] is on screen now. */
    fun expect(marks: List<Mark>) {
        if (!waiting) know(marks)
        waiting = true
    }

    /** Takes everything as already drawn. */
    fun know(marks: List<Mark>) {
        for (mark in marks) known += mark.part
        waiting = false
    }

    fun begin(marks: List<Mark>, now: Long) {
        waiting = false
        val fresh = marks.filter { it.part !in known }.groupBy { it.part }.toSortedMap()
        var gap = FIRST_GAP_MS
        for ((part, its) in fresh) {
            // Each part follows a little sooner than the one before, and a long picture doesn't keep anyone waiting.
            val start = if (latest == Long.MIN_VALUE) now else min(max(now, latest + (gap * MS).toLong()), now + LONGEST_WAIT_MS * MS)
            gap = max(LEAST_GAP_MS, gap * 0.8f)
            val lead = its.maxOf { if (it is Stroke) strokeMs(it) else 0f }
            val spread = min(45f * (its.size - 1), 260f)
            val length = spread + max(lead, FADE_MS + lead * FOLLOW)
            coming[part] = Arrival(start, start + (length * MS).toLong(), lead, spread, its.size)
            known += part
            latest = start
        }
    }

    /** Forgets the parts that have finished. */
    fun tidy(now: Long) {
        if (coming.isNotEmpty()) coming.values.removeAll { now >= it.end }
        for (arrival in coming.values) arrival.met = 0
    }

    /** How much of a mark is drawn, from 0 to 1. Ask for each mark of a frame once, in order, after [tidy]. */
    fun drawn(mark: Mark, now: Long): Float {
        val arrival = coming[mark.part] ?: return if (waiting && mark.part !in known) 0f else 1f
        val place = if (arrival.marks < 2) 0f else (arrival.met++).toFloat() / (arrival.marks - 1)
        val slot = arrival.spreadMs * min(1f, place) * (2 - min(1f, place))
        val passed = (now - arrival.start) / MS.toFloat() - slot
        return when (mark) {
            is Stroke -> passed / strokeMs(mark)
            is Words -> (passed - arrival.leadMs * FOLLOW) / FADE_MS
            is Fill, is Disc, is Mesh, is Raster -> (passed - arrival.leadMs * FOLLOW / 2) / FADE_MS
        }.coerceIn(0f, 1f)
    }

    private fun strokeMs(stroke: Stroke): Float {
        val points = stroke.points
        var length = 0f
        for (i in 2..points.size - 2 step 2) length += hypot(points[i] - points[i - 2], points[i + 1] - points[i - 1])
        return if (length.isFinite()) (260 + 0.9f * length).coerceIn(320f, 720f) else 320f
    }

    private companion object {
        const val FIRST_GAP_MS = 90f
        const val LEAST_GAP_MS = 24f
        const val LONGEST_WAIT_MS = 480L
        const val FADE_MS = 220f

        /** How far a line has come, as a share of its time, when its words begin to show. */
        const val FOLLOW = 0.4f
    }
}

/**
 * Carries shapes from where they were to where a new version of the picture puts them, for example when a new line
 * makes the view wider. It remembers the difference and lets it fade, so a shape that moves by itself never stalls.
 */
internal class Glide {
    private class Shift(val marks: List<FloatArray>) {
        var met = 0
    }

    private var before: Map<Int, List<Mark>>? = null
    private val shifts = HashMap<Int, Shift>()
    private var start = 0L

    val busy get() = before != null || shifts.isNotEmpty()

    /** The part of the difference that is left, from 1 to 0, before easing. */
    fun left(now: Long) = 1 - ((now - start) / (LENGTH_MS * MS).toFloat()).coerceIn(0f, 1f)

    /** The next version starts from where [marks] are drawn now. [share] is how much of the last glide is left. */
    fun expect(marks: List<Mark>, share: Float) {
        for (shift in shifts.values) shift.met = 0
        before = marks.map { mark ->
            val shift = shift(mark)
            if (shift == null) mark else moved(mark, shift, share)
        }.groupBy { it.part }
        shifts.clear()
    }

    /** Returns whether something has begun to move. */
    fun begin(marks: List<Mark>, now: Long): Boolean {
        val before = before ?: return false
        this.before = null
        start = now
        for ((part, after) in marks.groupBy { it.part }) {
            val old = before[part] ?: continue
            if (old.size != after.size) continue
            val differences = old.zip(after) { a, b -> difference(a, b) ?: return@zip null }
            if (differences.any { it == null }) continue
            if (differences.any { shift -> shift!!.any { abs(it) > 0.5f } }) shifts[part] = Shift(differences.filterNotNull())
        }
        return shifts.isNotEmpty()
    }

    fun tidy(now: Long) {
        if (before == null && left(now) == 0f) shifts.clear()
        for (shift in shifts.values) shift.met = 0
    }

    /** What to add to a mark's places. Ask for each mark of a frame once, in order, after [tidy]. */
    fun shift(mark: Mark): FloatArray? {
        if (shifts.isEmpty()) return null
        val shift = shifts[mark.part] ?: return null
        return shift.marks.getOrNull(shift.met++)?.takeIf { it.size == places(mark).size }
    }

    private fun difference(old: Mark, new: Mark): FloatArray? {
        if (old::class != new::class) return null
        val from = places(old)
        val to = places(new)
        return if (from.size == to.size) FloatArray(to.size) { i -> (from[i] - to[i]).takeIf(Float::isFinite) ?: 0f } else null
    }

    private fun places(mark: Mark) = when (mark) {
        is Stroke -> mark.points
        is Fill -> mark.points
        // The triangles of a surface change their order all the time, so there is nothing to follow.
        is Mesh -> NOWHERE
        is Raster -> NOWHERE
        is Disc -> floatArrayOf(mark.x, mark.y, mark.radius)
        is Words -> floatArrayOf(mark.x, mark.y)
    }

    private fun moved(mark: Mark, shift: FloatArray, share: Float): Mark {
        val at = places(mark).let { places -> FloatArray(places.size) { places[it] + shift[it] * share } }
        return when (mark) {
            is Mesh, is Raster -> mark
            is Stroke -> Stroke(mark.part, mark.ink, at, mark.width)
            is Fill -> Fill(mark.part, mark.ink, at)
            is Disc -> Disc(mark.part, mark.ink, at[0], at[1], at[2])
            is Words -> Words(mark.part, mark.ink, at[0], at[1], mark.text, mark.size)
        }
    }

    private companion object {
        const val LENGTH_MS = 380L
        val NOWHERE = FloatArray(0)
    }
}
