package dev.jarvis.astra63.core.visual

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

private const val LONGEST_LOOP = 20.0
private const val REST = 0.8

/** The place of a label that is left out. */
private const val HIDDEN = -1

/** The part of the plane that shows, in the picture's own units. */
internal class World(val x: Range, val y: Range)

/** The name of an axis and its unit, from words such as "time (s)". */
internal class AxisName(words: String) {
    private val match = Regex("^(.*?)\\s*(?:\\(([^)]*)\\)|\\[([^]]*)])?\\s*$").find(words.trim())
    val name = match?.groupValues?.get(1)?.trim().orEmpty()
    val unit = match?.let { it.groupValues[2].ifEmpty { it.groupValues[3] } }.orEmpty()
    val whole = words.trim()

    /** A value on it, in words: 2.5 hours, or height 11 m. */
    fun said(figure: String, otherwise: String): String {
        val low = name.replaceFirstChar { if (name.length > 1 && name[1].isLowerCase()) it.lowercaseChar() else it }
        return if (unit.isEmpty() && low.endsWith("s") && low.length > 2) "$figure $low" else low.ifEmpty { otherwise } + " " + withUnit(figure, unit)
    }
}

/** Shapes and graphs, which share one plane. */
internal class Plane(
    private val things: List<Thing>, private val view: ((DoubleArray) -> World)?, axes: AxesItem?, private val sliders: List<Slider>,
    private val moves: Boolean, private val solid: Boolean, private val setting: Setting,
) : Block() {
    override val bends get() = true
    private val shapes = things.filterIsInstance<ShapeThing>()
    private val plots = things.filterIsInstance<PlotThing>()
    private val curves = plots.filter { !it.shade }
    private val parts = things.mapTo(HashSet()) { it.part }
    private val graph = axes != null || plots.isNotEmpty() || things.any { it is PointsThing }
    override val turns get() = solid && !graph && things.all { it is ShapeThing || it is CurveThing }
    override fun tour(share: Double) = if (turns) swayed(share) else emptyMap()
    private val across = AxisName(axes?.x.orEmpty())
    private val up = AxisName(axes?.y.orEmpty())
    private val start = setting.at(emptyMap(), 0.0)

    /** Marks that go away and never come back, so that the picture starts again when they are gone. */
    private val leaving: List<ShapeThing> by lazy {
        if (!moves) emptyList() else shapes.filter { thing ->
            if (!thing.moves) return@filter false
            val early = Extent()
            val late = Extent()
            for (i in 0..16) early.add(thing, setting.at(emptyMap(), i * 0.5))
            for (i in 1..16) late.add(thing, setting.at(emptyMap(), 8 + i * 0.5))
            val size = maxOf(early.x.size, early.y.size)
            late.x.some && early.x.some && maxOf(early.x.low - late.x.low, late.x.high - early.x.high, early.y.low - late.y.low, late.y.high - early.y.high) > 0.3 * size
        }
    }

    private class Extent {
        val x = Range()
        val y = Range()

        fun add(thing: ShapeThing, slots: DoubleArray) = everyTurn(thing.loops, slots) {
            val of = numbers(thing, slots)
            if (of != null && thing.style.isShown(slots)) reach(thing, of) { px, py -> x.add(px); y.add(py) }
        }
    }

    /** How long the picture lasts before it starts again, or infinity. */
    fun lasts(values: Map<String, Double>): Double {
        if (leaving.isEmpty()) return Double.POSITIVE_INFINITY
        val key = sliders.map { values[it.name] ?: it.start }
        life?.let { if (it.first == key) return it.second }
        return (lifeFor(values, still) + REST).also { life = key to it }
    }

    @Volatile private var life: Pair<List<Double>, Double>? = null

    /** When the leaving marks are last inside [within], or fall below where they started. */
    private fun lifeFor(values: Map<String, Double>, within: Extent): Double {
        var longest = 1.0
        for (thing in leaving) {
            var lowest = Double.NaN
            var rose = false
            var time = 0.0
            while (time < LONGEST_LOOP) {
                val now = Extent().also { it.add(thing, setting.at(values, time)) }
                if (!now.x.some) break
                val x = (now.x.low + now.x.high) / 2
                val y = (now.y.low + now.y.high) / 2
                if (lowest.isNaN()) lowest = if (within.y.some) minOf(y, maxOf(within.y.low, y - (now.y.size))) else y
                if (y > lowest + 1e-6) rose = true
                val gone = within.x.size > 0 && (x < within.x.low - 0.05 * within.x.size || x > within.x.high + 0.05 * within.x.size) ||
                    within.y.size > 0.15 * within.x.size && (y > within.y.high + 0.05 * within.y.size || y < within.y.low - 0.05 * within.y.size) || rose && y < lowest - 1e-9
                if (gone) break
                time += 0.05
            }
            longest = maxOf(longest, if (time >= LONGEST_LOOP && within.x.size <= 0) 6.0 else time)
        }
        return longest
    }

    /** What stays: everything but the marks that leave. */
    private val still: Extent by lazy {
        val all = Extent()
        if (view != null) view.invoke(start).let { all.x.add(it.x); all.y.add(it.y); return@lazy all }
        for (thing in things) if (thing !in leaving) gather(thing, start, all)
        all
    }

    private fun gather(thing: Thing, slots: DoubleArray, into: Extent) {
        when (thing) {
            is ShapeThing -> into.add(thing, slots)
            is CurveThing -> everyTurn(thing.loops, slots) {
                val from = thing.from.at(slots)
                val to = thing.to.at(slots)
                val all = Extent()
                for (i in 0..90) {
                    slots[thing.slot] = from + (to - from) * i / 90
                    val x = thing.x.at(slots)
                    val y = thing.y.at(slots)
                    if (abs(x) < 1e9 && abs(y) < 1e9) { all.x.add(x); all.y.add(y) }
                }
                into.x.add(all.x)
                into.y.add(all.y)
            }
            is PointsThing -> everyTurn(thing.loops, slots) {
                for (point in thing.points) { into.x.add(point.x.at(slots)); into.y.add(point.y.at(slots)) }
            }
            is PlotThing -> {}
        }
    }

    private fun gatherPlots(slots: DoubleArray, into: Extent, wide: Range?) {
        if (plots.isEmpty()) return
        // A plot without its own range takes the widest one there is.
        for (plot in plots) if (plot.from != null && plot.to != null) everyTurn(plot.loops, slots) { into.x.add(plot.from.at(slots)); into.x.add(plot.to.at(slots)) }
        if (wide != null) into.x.add(wide)
        if (!into.x.some || into.x.size <= 0) { into.x.add(if (plots.any { it.rootLike(slots) }) 0.0 else -5.0); into.x.add(if (into.x.low == 0.0) 10.0 else 5.0) }
        for (plot in plots) everyTurn(plot.loops, slots) {
            val from = plot.from?.at(slots) ?: into.x.low
            val to = plot.to?.at(slots) ?: into.x.high
            val heights = DoubleArray(161) { i ->
                slots[plot.slot] = from + (to - from) * i / 160
                plot.y.at(slots)
            }
            val other = plot.other?.let { sum -> DoubleArray(41) { i -> slots[plot.slot] = from + (to - from) * i / 40; sum.at(slots) } }
            into.y.add(sensible(heights))
            if (other != null) into.y.add(sensible(other)) else if (plot.shade) into.y.add(0.0)
        }
    }

    /** Whether it only exists on the right, as √x and ln x do. */
    private fun PlotThing.rootLike(slots: DoubleArray): Boolean {
        slots[slot] = -3.0
        if (y.at(slots).isFinite()) return false
        slots[slot] = 3.0
        return y.at(slots).isFinite()
    }

    /** The range of a graph's heights without the ends of its poles. */
    private fun sensible(heights: DoubleArray): Range {
        val sorted = heights.filter { it.isFinite() && abs(it) < 1e12 }.sorted()
        if (sorted.isEmpty()) return Range()
        val all = Range(sorted.first(), sorted.last())
        fun middle(share: Double) = Range(sorted[(sorted.size * share).toInt()], sorted[(sorted.size * (1 - share)).toInt().coerceAtMost(sorted.size - 1)])
        val usual = middle(0.06)
        val leaps = sorted.let { heights.filter { it.isFinite() && abs(it) < 1e12 } }.zipWithNext().any { (a, b) -> a * b < 0 && abs(a - b) > usual.size }
        if (all.size <= (if (leaps) 2 else 5) * usual.size || usual.size <= 0) return all
        val most = middle(0.13)
        return Range(maxOf(all.low, most.low - 0.5 * most.size), minOf(all.high, most.high + 0.5 * most.size))
    }

    /** What to show, for every time and near every slider's ends, so that nothing jumps while it moves. */
    private val base: World by lazy { window(emptyMap(), 33, near = true) }

    /** The same, or a little more when the sliders have taken something out of it. */
    private fun world(values: Map<String, Double>): World {
        if (sliders.isEmpty() || view != null) return base
        val key = sliders.map { values[it.name] ?: it.start }
        seen?.let { if (it.first == key) return it.second }
        val now = window(values, 9, near = false)
        fun grown(base: Range, now: Range) = if (now.low >= base.low && now.high <= base.high) base else base.copy().also { it.add(now) }
        return World(grown(base.x, now.x), grown(base.y, now.y)).also { seen = key to it }
    }

    @Volatile private var seen: Pair<List<Double>, World>? = null

    /** @param near Whether to leave room for what the sliders can do. */
    private fun window(set: Map<String, Double>, moments: Int, near: Boolean): World {
        val wide = Range()
        val now = Extent()
        val fixed = view?.invoke(start)
        if (fixed != null) wide.add(fixed.x)
        fun all(values: Map<String, Double>, into: Extent, moments: Int) {
            val times = if (moves) (0 until moments).map { it * 16.0 / moments } else listOf(0.0)
            for (time in times) {
                val slots = setting.at(values, time)
                for (thing in things) if (thing !in leaving) gather(thing, slots, into)
            }
            val gone = leaving.isNotEmpty()
            if (gone) {
                val end = lifeFor(values, still)
                for (i in 0..24) { val slots = setting.at(values, end * i / 24); for (thing in leaving) gather(thing, slots, into) }
            }
            for (time in times.filterIndexed { i, _ -> i % 4 == 0 }) gatherPlots(setting.at(values, time), into, if (wide.some) wide else null)
        }
        all(set, now, moments)
        val full = Extent().also { it.x.add(now.x); it.y.add(now.y) }
        if (near) for (slider in sliders.take(8)) for (end in listOf(slider.from, slider.to)) all(mapOf(slider.name to end), full, 8)
        val x = now.x.towards(full.x)
        val y = now.y.towards(full.y)
        if (!x.some) { x.add(-5.0); x.add(5.0) }
        if (!y.some) { y.add(if (graph) 0.0 else x.low); y.add(if (graph) 1.0 else x.high) }
        roomy(x, y)
        if (graph && fixed?.y == null) {
            // A graph that nearly reaches nought should show it.
            if (y.low > 0 && y.low < 0.4 * y.high) y.low = 0.0
            if (y.high < 0 && y.high > 0.4 * y.low) y.high = 0.0
            val floor = y.low == 0.0
            val pad = y.size * 0.08
            if (!floor || shapes.any { it.sized }) y.low -= if (floor) 0.0 else pad
            y.high += pad
            if (plots.isEmpty()) { val side = x.size * 0.05; if (x.low < 0 || x.low > side) x.low -= side else x.low = 0.0; x.high += side }
        }
        return World(fixed?.x?.takeIf { it.size > 0 } ?: x, fixed?.y?.takeIf { it.some && it.size > 0 } ?: y)
    }

    /** Gives a flat or thin picture some height or width. */
    private fun roomy(x: Range, y: Range) {
        if (x.size <= 0 && y.size <= 0) { x.low -= 1; x.high += 1; y.low -= 1; y.high += 1 }
        val least = if (graph && !stretches()) 1e-9 else 0.12
        fun widen(range: Range, other: Range) {
            if (range.size > other.size * least && range.size > 0) return
            val by = maxOf(other.size * 0.12, abs(range.high) * 0.2, if (graph) 0.5 else 0.0).let { if (graph) it else other.size * 0.12 } / 2
            range.low -= by
            range.high += by
        }
        widen(x, y)
        widen(y, x)
    }

    private fun stretches() = shapes.any { it.sized } || things.any { it is CurveThing }

    /** Whether one unit is as long up as across. */
    private val equal: Boolean by lazy { !graph || stretches() && base.y.size / base.x.size in 0.22..2.5 }

    // Arranging

    private class Margins(val left: Float, val top: Float, val right: Float, val bottom: Float)
    private class Plan(val width: Float, val height: Float, val scale: Float, val margins: Margins, val places: Map<Long, Int>, val still: Map<Long, Place>)
    @Volatile private var plan: Plan? = null
    @Volatile private var tall: Triple<Float, Float, Float>? = null

    override fun height(width: Float, type: Lettering): Float {
        tall?.let { if (it.first == width && it.second == type.scale) return it.third }
        val shape = (base.y.size / base.x.size).toFloat()
        val height = when {
            !graph -> {
                val plan = plan(width, width * shape.coerceIn(0.1f, 1.2f) + 30, type)
                val room = width - plan.margins.left - plan.margins.right
                (room * shape).coerceIn(56f, minOf(1.15f * width, 480f)) + plan.margins.top + plan.margins.bottom
            }
            equal -> { val side = margins(type, width, base); ((width - side.left - side.right) * shape).coerceIn(110f, minOf(1.1f * width, 440f)) + side.top + side.bottom }
            else -> { val side = margins(type, width, base); (width * 0.72f).coerceIn(200f, 330f) + side.top + side.bottom }
        }
        return height.also { tall = Triple(width, type.scale, it) }
    }

    /** Room for the numbers and names of the axes. */
    private fun margins(type: Lettering, width: Float, world: World): Margins {
        if (!graph) return Margins(4f, 4f, 4f, 4f)
        val marks = ticks(world.y.low, world.y.high, if (type.scale > 1.4) 4 else 5)
        val places = placesFor(if (marks.size > 1) marks[1] - marks[0] else 1.0)
        val left = marks.maxOfOrNull { type.width(axisNumber(it, places), SMALL) } ?: 0f
        val line = type.high(SMALL)
        return Margins(
            minOf(left + 8, width * 0.42f), if (up.whole.isEmpty()) line / 2 + 2 else line + 10, 4f, line + 6 + if (across.whole.isEmpty()) 0f else line,
        )
    }

    private fun axisNumber(value: Double, places: Int) = written(value, if (abs(value) >= 1e12 || places > 6) null else places)

    /** Decides once where labels go, so that they do not jump from side to side while things move. */
    private fun plan(width: Float, height: Float, type: Lettering): Plan {
        plan?.let { if (it.width == width && it.height == height && it.scale == type.scale) return it }
        var margins = margins(type, width, base)
        val end = if (moves) minOf(12.0, lasts(emptyMap()) - REST) else 0.0
        // Uneven moments, so that they do not keep step with something that goes round.
        val times = if (moves) (0..11).map { it * 0.618034 % 1 * end } else listOf(0.0)
        var places = emptyMap<Long, Int>()
        val still = HashMap<Long, Place>()
        repeat(2) { round ->
            val lens = lens(base, margins, width, 0f, height)
            var scenes = times.map { scene(Sheet(width, 0f, type, setting.at(emptyMap(), it), emptyMap()), lens, null) }
            if (scenes[0].tags.size * scenes[0].lines.size > 400) scenes = scenes.take(1)
            still.clear()
            places = arrange(scenes, still)
            if (round == 1 || graph) return@repeat
            // Labels outside the shapes need room round them.
            var left = 0f; var top = 0f; var right = 0f; var bottom = 0f
            for (scene in scenes) for (tag in scene.tags) {
                val at = tag.places[places[tag.key]?.coerceIn(0, tag.places.size - 1) ?: 0].rect
                left = maxOf(left, -at.left); right = maxOf(right, at.right - width)
                top = maxOf(top, -at.top); bottom = maxOf(bottom, at.bottom - height)
            }
            val side = width * if (type.scale > 1.4f) 0.12f else 0.22f
            margins = Margins(margins.left + minOf(left, side), margins.top + minOf(top, 90f), margins.right + minOf(right, side), margins.bottom + minOf(bottom, 90f))
            if (left + top + right + bottom < 1f) return@repeat
        }
        return Plan(width, height, type.scale, margins, places, still).also { plan = it }
    }

    private fun lens(world: World, margins: Margins, width: Float, top: Float, height: Float) =
        Lens(world, Rect(margins.left, top + margins.top, width - margins.right, maxOf(top + margins.top + 20, top + height - margins.bottom)), equal, graph)

    /** Turns the picture's units into places on the screen. */
    private class Lens(world: World, room: Rect, equal: Boolean, graph: Boolean) {
        val sx: Double
        val sy: Double
        val area: Rect
        private val left: Double
        private val low: Double
        val x: Range
        val y: Range

        init {
            // Lines at the very edge keep their full width.
            val pad = if (graph) 0f else 4f
            val w = (room.width - 2 * pad).toDouble()
            val h = (room.height - 2 * pad).toDouble()
            if (equal) {
                val scale = minOf(w / world.x.size, h / world.y.size)
                sx = scale
                sy = scale
                // A graph fills its room; anything else keeps to its own edges.
                val extraX = (w / scale - world.x.size) / 2
                val extraY = (h / scale - world.y.size) / 2
                x = Range(world.x.low - extraX, world.x.high + extraX)
                y = Range(world.y.low - extraY, world.y.high + extraY)
            } else {
                sx = w / world.x.size
                sy = h / world.y.size
                x = world.x
                y = world.y
            }
            area = room
            left = room.left + pad - x.low * sx
            low = room.bottom - pad + y.low * sy
        }

        fun px(x: Double) = (left + x * sx).toFloat()
        fun py(y: Double) = (low - y * sy).toFloat()
        fun x(px: Float) = (px - left) / sx
        val unit get() = minOf(sx, sy)
    }

    // Labels

    /** One place a label could go, and how it is broken into lines there. */
    private class Place(val x: Float, val y: Float, val lines: List<String>, val size: Float, val rect: Rect, val inside: Boolean, val cost: Float) {
        fun moved(dx: Float, dy: Float) = Place(x + dx, y + dy, lines, size, rect.moved(dx, dy), inside, cost)
    }

    /** @property still Whether it stays where it is while the curve under it moves. */
    private class Tag(
        val key: Long, val part: Int, val ink: Ink, val bold: Boolean, val alpha: Float, val places: List<Place>, val still: Boolean,
        /** Its own line, which may lie on something without the label having to keep off that too. */
        val on: FloatArray?,
    )
    private class Solid(val ink: Ink, val strong: Boolean, val box: Rect, val covers: (Float, Float) -> Boolean)

    private inner class Scene(val sheet: Sheet, val lens: Lens) {
        val solids = ArrayList<Solid>()
        val lines = ArrayList<FloatArray>()
        val tags = ArrayList<Tag>()
        private val type = sheet.type

        fun place(x: Float, y: Float, lines: List<String>, size: Float, bold: Boolean, inside: Boolean = false, cost: Float = 0f): Place {
            val w = lines.maxOf { type.width(it, size, bold) }
            return Place(x, y, lines, size, Rect.around(x, y, w, lines.size * type.high(size)), inside, cost)
        }

        /** Beside a point, in the direction (dx, dy). */
        fun beside(x: Float, y: Float, dx: Float, dy: Float, gap: Float, lines: List<String>, size: Float, bold: Boolean, cost: Float = 0f): Place {
            val w = lines.maxOf { type.width(it, size, bold) }
            val h = lines.size * type.high(size)
            return place(x + dx * (gap + w / 2), y + dy * (gap + h * 0.42f), lines, size, bold, cost = cost)
        }

        fun tag(part: Int, turn: Int, asked: Ink, bold: Boolean, alpha: Float, places: List<Place>, still: Boolean = false, on: FloatArray? = null) {
            if (tags.size < 150 && places.isNotEmpty()) tags += Tag(part * 1000L + turn, part, asked, bold, alpha, places, still, on)
        }
    }

    private fun arrange(scenes: List<Scene>, still: MutableMap<Long, Place>): Map<Long, Int> {
        val found = HashMap<Long, Int>()
        val taken = scenes.map { ArrayList<Rect>() }
        for (first in scenes.flatMap { it.tags }.distinctBy { it.key }) {
            var best = 0
            var least = Float.MAX_VALUE
            val same = scenes.map { scene -> scene.tags.firstOrNull { it.key == first.key } }
            for (choice in first.places.indices) {
                var cost = 0f
                val settled = if (first.still) clearOfAll(same, choice) else null
                scenes.forEachIndexed { i, scene ->
                    val place = settled ?: same[i]?.places?.getOrNull(choice) ?: return@forEachIndexed
                    cost += place.cost + cost(place, scene, taken[i], same[i]?.on)
                }
                if (cost < least - 0.5f) { least = cost; best = choice }
            }
            // A label that would lie on another one is left out. Tapping the shape still says its name.
            if (least > 60f * scenes.size && !first.still && scenes.indices.count { i -> same[i]?.places?.getOrNull(best)?.let { place -> taken[i].any { it.overlap(place.rect) > 0.2f * place.rect.width * place.rect.height } } == true } * 4 > scenes.size) {
                found[first.key] = HIDDEN
                continue
            }
            found[first.key] = best
            val settled = if (first.still) clearOfAll(same, best) else null
            if (settled != null) still[first.key] = settled
            scenes.indices.forEach { i -> (settled ?: same[i]?.places?.getOrNull(best))?.let { taken[i] += it.rect } }
        }
        return found
    }

    /** Above the highest or below the lowest that a moving curve gets. */
    private fun clearOfAll(same: List<Tag?>, choice: Int): Place? {
        val all = same.mapNotNull { it?.places?.getOrNull(choice) }
        // Every other place is above the curve.
        return if (choice % 2 == 0) all.minByOrNull { it.y } else all.maxByOrNull { it.y }
    }

    /** How many times [line] passes through [at], counted about every 8 dp. */
    private fun touches(line: FloatArray, at: Rect): Int {
        var count = 0
        val step = maxOf(1, line.size / 2 / 120)
        for (i in 0 until line.size / 2 - 1 step step) {
            val x = line[2 * i]; val y = line[2 * i + 1]
            val j = minOf(line.size / 2 - 1, i + step)
            val dx = line[2 * j] - x; val dy = line[2 * j + 1] - y
            if (maxOf(x, x + dx) < at.left || minOf(x, x + dx) > at.right || maxOf(y, y + dy) < at.top || minOf(y, y + dy) > at.bottom) continue
            val pieces = (hypot(dx, dy) / 8).toInt().coerceIn(1, 60)
            for (k in 0..pieces) if (at.holds(x + dx * k / pieces, y + dy * k / pieces)) count++
        }
        return count
    }

    private fun cost(place: Place, scene: Scene, taken: List<Rect>, on: FloatArray?): Float {
        val at = place.rect
        val width = scene.sheet.width
        val area = scene.lens.area
        val slack = if (graph) 0 else 60
        val dear = if (graph) 8 else 3
        var cost = 3 * maxOf(0f, (if (graph) area.left else 0f) - at.left, at.right - width) + dear * maxOf(0f, area.top - slack - at.top - if (graph) 12 else 0, at.bottom - area.bottom - slack)
        for (other in taken) if (at.meets(other)) cost += 90 + at.overlap(other) / 8
        val near = at.grown(2f)
        for (line in scene.lines) cost += touches(line, near) * if (place.inside) 1f else if (graph) 7f else 4f
        if (!place.inside) for (solid in scene.solids) if (at.meets(solid.box)) {
            if (on != null && solid.covers((on[0] + on[on.size - 2]) / 2, (on[1] + on[on.size - 1]) / 2)) continue
            for (i in 0..4) for (j in 0..1) if (solid.covers(at.left + at.width * i / 4, at.top + at.height * j)) cost += 14f
        }
        return cost
    }

    // Drawing

    override fun draw(sheet: Sheet, top: Float, height: Float) = if (sheet.deep && turns) raised(sheet, top, height) { drawFlat(it, top, height) } else drawFlat(sheet, top, height)

    private fun drawFlat(sheet: Sheet, top: Float, height: Float) {
        val plan = plan(sheet.width, height, sheet.type)
        val world = world(sheet.values)
        val lens = lens(world, if (graph) margins(sheet.type, sheet.width, world) else plan.margins, sheet.width, top, height)
        val scene = scene(sheet, lens, plan)
        val unmoved = sliders.all { slider -> sheet.values[slider.name].let { it == null || it == slider.start } }
        val behindWords = sheet.marks.size
        val covered = ArrayList<Mark>()
        val written = ArrayList<Rect>()
        for (tag in scene.tags) {
            if (plan.places[tag.key] == HIDDEN) continue
            val place = (if (tag.still && unmoved) plan.still[tag.key]?.moved(0f, top) else null)
                ?: tag.places[(plan.places[tag.key] ?: tag.places.indices.minBy { tag.places[it].cost + cost(tag.places[it], scene, emptyList(), tag.on) }).coerceIn(tag.places.indices)]
            // Never over the edge.
            val dx = if (place.rect.left < 0) -place.rect.left else if (place.rect.right > sheet.width) sheet.width - place.rect.right else 0f
            val low = top + height - place.rect.bottom
            val dy = if (place.rect.top < top) top - place.rect.top else if (low < 0) low else 0f
            val x = place.x + if (place.rect.width > sheet.width) 0f else dx
            val at = place.rect.moved(x - place.x, dy)
            val under = (0..4).map { i -> (if (place.inside) x else at.left + at.width * i / 4).let { px -> scene.solids.lastOrNull { it.strong && it.covers(px, place.y + dy) } } }
            // Words that are only partly on a shape get their own ground, because no colour suits both.
            val partly = under.toSet().size > 1
            val behind = if (partly) null else under[0]
            val ink = if (behind == null) readable(tag.ink) else if (tag.ink == Ink.Line || tag.ink == behind.ink) readable(Ink.Ground, behind.ink) else readable(tag.ink, behind.ink)
            // Lines behind a label stop short of it, so that it can be read.
            if (partly || !place.inside && behind == null && scene.tags.size <= 40 && scene.solids.none { it.strong && it.box.meets(at.grown(3f)) } && scene.lines.any { touches(it, at) > 0 }) {
                covered += Fill(tag.part, Ink.Ground, at.grown(2f).let { floatArrayOf(it.left, it.top, it.right, it.top, it.right, it.bottom, it.left, it.bottom) }, 4f, 0.9f)
            }
            // Things that move past each other let one name fade under the other.
            val hidden = if (moves) written.maxOfOrNull { it.overlap(at) }?.let { it / (at.width * at.height) } ?: 0f else 0f
            written += at
            sheet.lines(tag.part, ink, x, place.y + dy, place.lines, place.size, bold = tag.bold, alpha = tag.alpha * (1 - 1.6f * hidden).coerceAtLeast(0f))
        }
        // Under every label, so that no label covers another.
        sheet.marks.addAll(behindWords, covered)
        handle(sheet, lens)
    }

    private fun strength(sheet: Sheet, part: Int, turn: Int) =
        if (sheet.chosenPart !in parts || sheet.chosenItem < 0 || sheet.chose(part, turn)) 1f else 0.3f

    private fun scene(sheet: Sheet, lens: Lens, plan: Plan?): Scene {
        val scene = Scene(sheet, lens)
        if (graph && plan != null) axes(sheet, lens)
        for (plot in plots) if (plot.shade) shade(scene, plot)
        for (thing in things) when (thing) {
            is ShapeThing -> {
                val many = thing.loops.isNotEmpty() && everyCount(thing, sheet.slots) > 24
                everyTurn(thing.loops, sheet.slots) { turn -> if (thing.style.isShown(sheet.slots)) shape(scene, thing, turn, many) }
            }
            is CurveThing -> everyTurn(thing.loops, sheet.slots) { turn -> if (thing.style.isShown(sheet.slots)) curve(scene, thing, turn) }
            is PlotThing -> if (!thing.shade) plot(scene, thing)
            is PointsThing -> {}
        }
        // Points lie on top of the lines through them.
        for (thing in things) if (thing is PointsThing) points(scene, thing)
        return scene
    }

    private fun everyCount(thing: Thing, slots: DoubleArray): Int { var count = 0; everyTurn(thing.loops, slots) { count++ }; return count }

    private fun axes(sheet: Sheet, lens: Lens) {
        val part = things.first().part
        val area = lens.area
        val type = sheet.type
        val line = type.high(SMALL)
        val most = ((area.height) / (line + 22)).toInt().coerceIn(2, 5)
        val marks = ticks(lens.y.low, lens.y.high, if (type.scale > 1.4) minOf(4, most) else most)
        val places = placesFor(if (marks.size > 1) marks[1] - marks[0] else 1.0)
        for (value in marks) {
            val y = lens.py(value)
            if (y < area.top - 1 || y > area.bottom + 1) continue
            val nought = value == 0.0
            sheet.add(Stroke(part, Ink.Line, floatArrayOf(area.left, y, sheet.width + sheet.bleed, y), GRID_LINE, alpha = if (nought) NOUGHT_ALPHA else GRID_ALPHA))
            sheet.words(part, Ink.Quiet, area.left - 8, y, axisNumber(value, places), SMALL, align = 1)
        }
        if (lens.x.low < 0 && lens.x.high > 0) lens.px(0.0).let { sheet.add(Stroke(part, Ink.Line, floatArrayOf(it, area.top, it, area.bottom), GRID_LINE, alpha = NOUGHT_ALPHA)) }
        val y = area.bottom + 6 + line / 2
        var last = -100f
        val labels = columns(lens, type)
        for ((value, text) in labels) {
            val w = type.width(text, SMALL)
            val x = lens.px(value).coerceIn(w / 2, maxOf(w / 2, sheet.width - w / 2))
            if (x - w / 2 < last + 8) continue
            last = x + w / 2
            sheet.words(part, Ink.Quiet, x, y, text, SMALL)
        }
        if (across.whole.isNotEmpty()) sheet.words(part, Ink.Quiet, area.right, y + line, type.shorten(across.whole, SMALL, false, sheet.width), SMALL, align = 1)
        if (up.whole.isNotEmpty()) sheet.words(part, Ink.Quiet, 0f, area.top - 10 - line / 2 + 2, type.shorten(up.whole, SMALL, false, sheet.width), SMALL, align = -1)
    }

    private fun columns(lens: Lens, type: Lettering): List<Pair<Double, String>> {
        if (plots.any { it.inPi }) {
            val step = listOf(PI / 6, PI / 4, PI / 2, PI, 2 * PI, 4 * PI, 10 * PI).firstOrNull { it * lens.sx > 44 * type.scale } ?: (20 * PI)
            val first = Math.ceil(lens.x.low / step - 1e-6)
            val last = Math.floor(lens.x.high / step + 1e-6)
            return (0..(last - first).coerceIn(0.0, 30.0).toInt()).mapNotNull { i -> ((first + i) * step).let { at -> inPi(at)?.let { at to it } } }
        }
        var most = 8
        while (true) {
            val marks = ticks(lens.x.low, lens.x.high, most)
            val places = placesFor(if (marks.size > 1) marks[1] - marks[0] else 1.0)
            // From 1900 to 2020 are years.
            val years = marks.isNotEmpty() && marks.all { it in 1000.0..2999.0 }
            val labels = marks.map { it to if (years) written(it, places, commas = false) else axisNumber(it, places) }
            val widest = labels.maxOfOrNull { type.width(it.second, SMALL) } ?: 0f
            if (most <= 2 || marks.size < 2 || (marks[1] - marks[0]) * lens.sx > widest + 18) return labels
            most--
        }
    }

    // Shapes

    private fun shape(scene: Scene, thing: ShapeThing, turn: Int, many: Boolean) {
        val sheet = scene.sheet
        val lens = scene.lens
        val slots = sheet.slots
        val of = numbers(thing, slots) ?: return
        val style = thing.style
        val part = thing.part
        val ink = style.ink ?: Ink.Line
        val alpha = strength(sheet, part, turn) * if (style.faint) 0.28f else 1f
        // Quiet lines are there to help, not to be looked at.
        val thread = alpha * if (style.ink == Ink.Quiet && !style.dashed) 0.45f else 1f
        val x = lens.px(of[0])
        val y = lens.py(of[1])
        val width = (if (many) 1.8f else 3f) * style.weight
        val text = style.label?.at(slots).orEmpty().trim()
        val by = style.turn?.at(slots) ?: 0.0
        val type = sheet.type
        val size = ((style.size?.at(slots)?.toFloat() ?: if (thing.shape == Shape.Text) 16f else NORMAL).takeIf { it.isFinite() } ?: NORMAL).coerceIn(9f, 44f)

        fun spot(away: (Float, Float) -> Float) {
            if (text.isEmpty() || thing.shape == Shape.Text) return
            sheet.spots += Spot(part, turn, away)
            if (sheet.chose(part, turn)) sheet.readout = "$text."
        }
        /** A filled or empty outline in screen units, with a label inside it or beside it. */
        fun outline(points: FloatArray, closed: Boolean = true, round: Float = 0f) {
            val box = bounds(points)
            if (!box.meets(lens.area.grown(40f))) return
            val whole = lens.area.grown(3f).let { it.holds(box.left, box.top) && it.holds(box.right, box.bottom) }
            if (style.hollow || !closed) {
                val path = if (closed) points + points.copyOf(2) else points
                scene.lines += path
                if (whole && closed) sheet.stroke(part, ink, points, width, style.dashed, closed = true, alpha = thread)
                else for (piece in clipLine(path, lens.area.grown(2f))) sheet.stroke(part, ink, piece, width, style.dashed, alpha = thread)
            } else {
                val seen = if (whole) points else clipFill(points, lens.area.grown(2f))
                sheet.fill(part, ink, seen, if (whole) round else 0f, alpha)
                scene.solids += Solid(ink, alpha > 0.5f, box) { px, py -> covers(points, px, py) }
            }
            spot { px, py -> if (covers(points, px, py)) 0f else box.away(px, py) + 1 }
            if (text.isEmpty()) return
            val square = thing.shape == Shape.Box && by == 0.0
            val places = ArrayList<Place>()
            within(type, text, size, !style.hollow, box.width * if (square) 0.92f else 0.62f, box.height * if (thing.shape == Shape.Box) 0.96f else 0.55f)?.let { (lines, fitting) ->
                places += scene.place(centreX(points, box), centreY(points, box), lines, fitting, !style.hollow, inside = true)
            }
            val fits = places.isNotEmpty()
            around(scene, text, size, box, places)
            scene.tag(part, turn, style.words, fits && !style.hollow, alpha, places)
        }

        when (thing.shape) {
            Shape.Circle, Shape.Ring -> {
                val hollow = style.hollow || thing.shape == Shape.Ring
                val radius = if (of.size < 3) if (many) 3f else 6f else (abs(of[2]) * lens.unit).toFloat().coerceAtLeast(if (many) 1.5f else if (graph) 5f else 2.5f)
                val box = Rect.around(x, y, 2 * radius, 2 * radius)
                if (!box.meets(lens.area) || radius > 4000) return
                val whole = lens.area.grown(4f).let { it.holds(box.left, box.top) && it.holds(box.right, box.bottom) }
                if (hollow) {
                    val path = arc(x, y, radius, radius, 0.0, 2 * PI)
                    scene.lines += path
                    if (whole && !style.dashed) sheet.disc(part, ink, x, y, radius, width, thread)
                    else for (piece in clipLine(path, lens.area.grown(3f))) sheet.stroke(part, ink, piece, width, style.dashed, alpha = thread)
                    if (text.isNotEmpty()) spot { px, py -> abs(hypot(px - x, py - y) - radius) }
                } else {
                    if (whole) sheet.disc(part, ink, x, y, radius, alpha = alpha) else sheet.fill(part, ink, clipFill(arc(x, y, radius, radius, 0.0, 2 * PI), lens.area.grown(3f)), alpha = alpha)
                    scene.solids += Solid(ink, alpha > 0.5f, box) { px, py -> hypot(px - x, py - y) <= radius }
                    spot { px, py -> maxOf(0f, hypot(px - x, py - y) - radius) }
                }
                if (text.isEmpty()) return
                val places = ArrayList<Place>()
                within(type, text, size, !hollow, radius * 1.62f, radius * 1.5f)?.let { (lines, fitting) -> places += scene.place(x, y, lines, fitting, !hollow, inside = !hollow, cost = if (hollow) 3f else 0f) }
                around(scene, text, size, box, places, round = true)
                if (thing.moves) {
                    // Away from the middle of the picture, so that the names of things that go round stay apart.
                    val dx = x - lens.area.middleX
                    val dy = y - lens.area.middleY
                    val far = hypot(dx, dy)
                    if (far > 1) places += scene.beside(x + dx / far * radius, y + dy / far * radius, dx / far, dy / far, 4f, listOf(text), size, false, if (far < 14) 40f else 0f)
                }
                scene.tag(part, turn, style.words, !hollow && places.first().inside, alpha, places)
            }
            Shape.Ellipse -> {
                val rx = (abs(of[2]) * lens.sx).toFloat()
                val ry = (abs(of.getOrElse(3) { of[2] }) * lens.sy).toFloat()
                outline(turned(arc(x, y, rx, ry, 0.0, 2 * PI).let { it.copyOf(it.size - 2) }, x, y, by))
            }
            Shape.Box -> {
                val w = (abs(of[2]) * lens.sx / 2).toFloat()
                val h = (abs(of.getOrElse(3) { of[2] }) * lens.sy / 2).toFloat()
                outline(turned(floatArrayOf(x - w, y - h, x + w, y - h, x + w, y + h, x - w, y + h), x, y, by), round = minOf(5f, w * 0.25f, h * 0.25f))
            }
            Shape.Polygon -> outline(turnedInPlace(path(lens, of), by))
            Shape.Sides, Shape.Star, Shape.Heart, Shape.Gear -> {
                val radius = (abs(of[2]) * lens.unit).toFloat()
                val count = of.getOrNull(3)?.let { if (it in 3.0..80.0) Math.rint(it).toInt() else null }
                outline(turned(figure(thing.shape, thing.sides, count, x, y, radius), x, y, by))
                if (thing.shape == Shape.Gear && !style.hollow && radius > 12) {
                    sheet.disc(part, Ink.Ground, x, y, radius * if (text.isEmpty()) 0.2f else 0f, alpha = alpha)
                }
            }
            Shape.Arc, Shape.Wedge -> {
                val radius = (abs(of[2]) * lens.unit).toFloat()
                val points = arc(x, y, radius, radius, of[3] + by, of[4] + by, close = thing.shape == Shape.Wedge)
                if (thing.shape == Shape.Wedge) outline(points) else {
                    for (piece in clipLine(points, lens.area.grown(3f))) sheet.stroke(part, ink, piece, width, style.dashed, alpha = thread)
                    scene.lines += points
                    val middle = (of[3] + of[4]) / 2 + by
                    if (text.isNotEmpty()) {
                        val dx = cos(middle).toFloat(); val dy = -sin(middle).toFloat()
                        scene.tag(part, turn, style.ink ?: Ink.Line, false, alpha, listOf(
                            scene.beside(x + dx * radius, y + dy * radius, dx, dy, 5f, listOf(text), size, false),
                            scene.beside(x + dx * radius, y + dy * radius, -dx, -dy, 5f, listOf(text), size, false, 2f),
                        ))
                        spot { px, py -> hypot(px - x - dx * radius, py - y - dy * radius) }
                    }
                }
            }
            Shape.Line, Shape.Arrow, Shape.Spring -> {
                val points = if (thing.shape == Shape.Spring) coil(lens, of) else turnedInPlace(path(lens, of), by)
                scene.lines += points
                val pieces = clipLine(points, lens.area.grown(3f))
                val covered = ink in PALE && listOf(0.06f, 0.5f, 0.94f).all { share ->
                    val px = points[0] + (points[points.size - 2] - points[0]) * share
                    val py = points[1] + (points[points.size - 1] - points[1]) * share
                    scene.solids.any { it.strong && it.covers(px, py) }
                }
                for ((i, piece) in pieces.withIndex()) {
                    sheet.stroke(part, ink, piece, if (thing.shape == Shape.Spring) minOf(width, 3f) else width, style.dashed, thing.shape == Shape.Arrow && i == pieces.size - 1, alpha = if (thing.shape == Shape.Line) thread else alpha, cased = !covered)
                }
                if (text.isEmpty() || pieces.isEmpty()) return
                spot { px, py -> away(points, px, py) }
                beside(scene, thing, turn, points, text, size, alpha)
            }
            Shape.Text -> {
                val lines = type.wrap(text, size, style.weight > 1, sheet.width * 0.96f, 6)
                val bold = style.weight > 1 || size >= 22
                val high = lines.size * type.high(size)
                // Words in the very same place move apart.
                scene.tag(part, turn, style.ink ?: Ink.Line, bold, alpha, listOf(0, 1, -1, 2, -2).map { scene.place(x, y + it * high, lines, size, bold, inside = true, cost = 25f * abs(it)) })
            }
        }
    }

    /** [text] broken into lines that fit inside a shape, a little smaller if it must be, or null. */
    private fun within(type: Lettering, text: String, size: Float, bold: Boolean, wide: Float, high: Float): Pair<List<String>, Float>? {
        for (share in listOf(1f, 0.86f, 0.74f)) {
            if (size * share < 10) return null
            val lines = type.wrap(text, size * share, bold, maxOf(8f, wide), 4)
            if (lines.none { type.isBroken(it, text) } && lines.size * type.high(size * share) <= high) return lines to size * share
        }
        return null
    }

    /** Places for a label outside a shape: below, above, then to its sides. */
    private fun around(scene: Scene, text: String, size: Float, box: Rect, places: MutableList<Place>, round: Boolean = false) {
        val lines = scene.sheet.type.wrap(text, size, false, maxOf(110f * scene.sheet.type.scale, box.width), 3)
        places += scene.beside(box.middleX, box.bottom, 0f, 1f, 4f, lines, size, false)
        places += scene.beside(box.middleX, box.top, 0f, -1f, 4f, lines, size, false, 1f)
        places += scene.beside(box.right, box.middleY, 1f, 0f, 7f, lines, size, false, 2f)
        places += scene.beside(box.left, box.middleY, -1f, 0f, 7f, lines, size, false, 2f)
        if (!round) return
        val slant = box.width / 2 * 0.72f
        for ((dx, dy) in listOf(1f to -1f, -1f to -1f, 1f to 1f, -1f to 1f)) places += scene.beside(box.middleX + dx * slant, box.middleY + dy * slant, dx, dy, 3f, lines, size, false, 3f)
    }

    /** Places for a label along a line, on both sides of it, or past an arrow's tip. */
    private fun beside(scene: Scene, thing: ShapeThing, turn: Int, points: FloatArray, text: String, size: Float, alpha: Float) {
        val lines = scene.sheet.type.wrap(text, size, false, 130f * scene.sheet.type.scale, 3)
        val places = ArrayList<Place>()
        val count = points.size / 2
        val reach = hypot(points[points.size - 2] - points[0], points[points.size - 1] - points[1])
        for (share in listOf(0.5f, 0.3f, 0.7f)) {
            val i = ((count - 1) * share).toInt().coerceIn(0, count - 2)
            val part = (count - 1) * share - i
            val x = points[2 * i] + (points[2 * i + 2] - points[2 * i]) * part
            val y = points[2 * i + 1] + (points[2 * i + 3] - points[2 * i + 1]) * part
            val dx = points[2 * i + 2] - points[2 * i]
            val dy = points[2 * i + 3] - points[2 * i + 1]
            val long = hypot(dx, dy).coerceAtLeast(0.01f)
            // Above first, or to the right of an upright line.
            val side = if (dx < 0 || dx == 0f && dy > 0) -1 else 1
            val gap = if (thing.shape == Shape.Spring) 14f else if (thing.shape == Shape.Arrow && (share > 0.6f || reach < 60)) 14f else 10f
            places += scene.beside(x, y, side * dy / long, -side * dx / long, gap, lines, size, false, if (share == 0.5f) 0f else 2f)
            places += scene.beside(x, y, -side * dy / long, side * dx / long, gap, lines, size, false, if (share == 0.5f) 1f else 3f)
        }
        val n = points.size
        val dx = points[n - 2] - points[n - 4]
        val dy = points[n - 1] - points[n - 3]
        val long = hypot(dx, dy).coerceAtLeast(0.01f)
        // Past the tip of an arrow, or behind its tail.
        places += scene.beside(points[n - 2], points[n - 1], dx / long, dy / long, 8f, lines, size, false, if (thing.shape == Shape.Arrow) 1.5f else 3f)
        if (thing.shape == Shape.Arrow) places += scene.beside(points[0], points[1], (points[0] - points[2]) / long, (points[1] - points[3]) / long, 6f, lines, size, false, 2.5f)
        scene.tag(thing.part, turn, thing.style.ink ?: Ink.Line, false, alpha, places, on = points)
    }

    private fun path(lens: Lens, of: DoubleArray) = FloatArray(of.size) { i -> if (i % 2 == 0) lens.px(of[i]) else lens.py(of[i]) }

    private fun coil(lens: Lens, of: DoubleArray): FloatArray {
        val x0 = lens.px(of[0]); val y0 = lens.py(of[1])
        val dx = lens.px(of[2]) - x0; val dy = lens.py(of[3]) - y0
        val long = hypot(dx, dy).coerceAtLeast(0.01f)
        val count = 161
        return FloatArray(count * 2) { i ->
            val part = (i / 2) / (count - 1f)
            val inner = ((part - 0.1f) / 0.8f).coerceIn(0f, 1f)
            val swing = 10 * sin(inner * 9 * 2 * PI).toFloat()
            if (i % 2 == 0) x0 + dx * part - dy / long * swing else y0 + dy * part + dx / long * swing
        }
    }

    private fun curve(scene: Scene, thing: CurveThing, turn: Int) {
        val sheet = scene.sheet
        val lens = scene.lens
        val slots = sheet.slots
        val from = thing.from.at(slots)
        val to = thing.to.at(slots)
        if (!from.isFinite() || !to.isFinite()) return
        val count = (240_000 / maxOf(1, thing.x.cost + thing.y.cost)).coerceIn(40, 360)
        val points = FloatArray(count * 2 + 2)
        var size = 0
        val alpha = strength(sheet, thing.part, turn) * if (thing.style.faint) 0.28f else 1f
        val ink = thing.style.ink ?: Ink.Line
        val width = (if (thing.loops.isEmpty()) 3f else 1.8f) * thing.style.weight
        var last: FloatArray? = null
        fun end() {
            if (size >= 4) for (piece in clipLine(points.copyOf(size), lens.area.grown(3f))) { sheet.stroke(thing.part, ink, piece, width, thing.style.dashed, alpha = alpha); scene.lines += piece; last = piece }
            size = 0
        }
        for (i in 0..count) {
            slots[thing.slot] = from + (to - from) * i / count
            val x = thing.x.at(slots)
            val y = thing.y.at(slots)
            if (!(abs(x) < 1e9 && abs(y) < 1e9)) { end(); continue }
            points[size++] = lens.px(x)
            points[size++] = lens.py(y)
        }
        end()
        val text = thing.style.label?.at(slots).orEmpty()
        val path = last
        if (text.isEmpty() || path == null) return
        along(scene, thing.part, turn, thing.style.ink ?: Ink.Line, path, text, alpha)
        sheet.spots += Spot(thing.part, turn) { px, py -> away(path, px, py) }
        if (sheet.chose(thing.part, turn)) sheet.readout = "$text."
    }

    /** Places for the name of a curve: just above or below it, near its right end first. */
    private fun along(scene: Scene, part: Int, turn: Int, ink: Ink, path: FloatArray, text: String, alpha: Float) {
        val type = scene.sheet.type
        val area = scene.lens.area
        val lines = listOf(type.shorten(text, NORMAL, true, scene.sheet.width * 0.6f))
        val half = type.width(lines[0], NORMAL, true) / 2
        val high = type.high(NORMAL)
        val places = ArrayList<Place>()
        for ((i, share) in listOf(0.96f, 0.84f, 0.72f, 0.55f, 0.4f, 0.25f, 0.05f).withIndex()) {
            val at = ((path.size / 2 - 1) * share).toInt()
            val x = path[2 * at].coerceIn(area.left + half, maxOf(area.left + half, area.right + 4 - half))
            // Clear of the curve all along the words, which matters where it is steep.
            var top = path[2 * at + 1]
            var bottom = top
            for (k in 0 until path.size / 2) if (path[2 * k] in x - half - 3..x + half + 3) { top = minOf(top, path[2 * k + 1]); bottom = maxOf(bottom, path[2 * k + 1]) }
            fun kept(y: Float) = if (graph) y.coerceIn(area.top - high * 0.3f, maxOf(area.top, area.bottom - high * 0.5f)) else y
            places += scene.place(x, kept(top - high * 0.5f - 6), lines, NORMAL, true, cost = i * 1.5f)
            places += scene.place(x, kept(bottom + high * 0.5f + 6), lines, NORMAL, true, cost = i * 1.5f + 0.6f)
        }
        scene.tag(part, turn, ink, true, alpha, places, still = moves)
    }

    // Graphs

    private fun rangeOf(plot: PlotThing, lens: Lens, slots: DoubleArray): Pair<Double, Double> {
        val from = plot.from?.at(slots) ?: lens.x.low
        val to = plot.to?.at(slots) ?: lens.x.high
        return maxOf(minOf(from, to), lens.x.low) to minOf(maxOf(from, to), lens.x.high)
    }

    private fun plot(scene: Scene, plot: PlotThing) {
        val sheet = scene.sheet
        val lens = scene.lens
        val slots = sheet.slots
        val family = plot.loops.isNotEmpty()
        everyTurn(plot.loops, slots) { turn ->
            if (turn > 60 || !plot.style.isShown(slots)) return@everyTurn
            val (from, to) = rangeOf(plot, lens, slots)
            if (!(to > from)) return@everyTurn
            val own = slots.copyOf()
            val ink = inks.getValue(plot)
            val width = (if (family) 1.6f else if (curves.size > 1) DATA_LINE else 3f) * plot.style.weight
            val alpha = strength(sheet, plot.part, plot.item + turn) * if (plot.style.faint) 0.35f else 1f
            var longest: FloatArray? = null
            for (run in runs(plot.y, plot.slot, from, to, own, lens)) for (piece in clipLine(run, lens.area.grown(2f))) {
                sheet.stroke(plot.part, ink, piece, if (family) width else minOf(width, busy(piece, lens)), plot.style.dashed, alpha = alpha)
                scene.lines += piece
                if (piece.size >= (longest?.size ?: 0)) longest = piece
            }
            val text = plot.style.label?.at(slots).orEmpty()
            longest?.let { if (text.isNotEmpty()) along(scene, plot.part, plot.item + turn, ink, it, text, alpha) }
            sheet.tracks += Track(plot.part, plot.item + turn, lens.area, { px -> settle(plot, own, lens, px, from, to) }) { px ->
                own[plot.slot] = lens.x(px)
                if (own[plot.slot] in from - 6 / lens.sx..to + 6 / lens.sx) plot.y.at(own).let { if (it.isFinite()) lens.py(it).coerceIn(lens.area.top, lens.area.bottom) else null } else null
            }
        }
    }

    /** A line that goes up and down a lot is thinner, so that its turns can be seen. */
    private fun busy(points: FloatArray, lens: Lens): Float {
        var long = 0f
        for (i in 0 until points.size / 2 - 1) long += abs(points[2 * i + 3] - points[2 * i + 1])
        return (3f - (long / lens.area.height - 6) * 0.12f).coerceIn(1.6f, 9f)
    }

    /** Every graph's colour. The first one without a colour takes the line's own. */
    private val inks: Map<PlotThing, Ink> by lazy {
        val free = (SERIES_INKS - curves.mapNotNull { it.style.ink }.toSet()).iterator()
        plots.associateWith { plot -> plot.style.ink ?: if (plot.shade) Ink.Line else if (free.hasNext()) free.next() else Ink.Line }
    }

    /**
     * The graph as lines on the screen. A line ends where the formula has no value, and where it jumps, so that
     * a pole does not draw an upright spike.
     */
    private fun runs(y: Formula, slot: Int, from: Double, to: Double, slots: DoubleArray, lens: Lens): List<FloatArray> {
        val room = ((to - from) * lens.sx).toInt()
        val count = minOf((room / 1.5).toInt().coerceIn(40, 420), maxOf(40, 300_000 / maxOf(1, y.cost)))
        val found = ArrayList<FloatArray>()
        var points = FloatArray(count * 2 + 8)
        var size = 0
        fun value(x: Double): Double { slots[slot] = x; return y.at(slots) }
        fun put(x: Double, y: Double) {
            if (size + 2 > points.size) points = points.copyOf(points.size * 2)
            points[size++] = lens.px(x)
            points[size++] = lens.py(y).coerceIn(-20_000f, 20_000f)
        }
        fun end() { if (size >= 4) found += points.copyOf(size); size = 0 }
        val leap = 0.05 * lens.area.height / lens.sy
        var lastX = from
        var lastY = value(from)
        if (lastY.isFinite()) put(from, lastY)
        for (i in 1..count) {
            val x = from + (to - from) * i / count
            val here = value(x)
            if (here.isFinite() != lastY.isFinite()) {
                // Follow the curve right up to where it ends, as √x does at 0.
                var known = if (here.isFinite()) x else lastX
                var other = if (here.isFinite()) lastX else x
                repeat(24) { val middle = (known + other) / 2; if (value(middle).isFinite()) known = middle else other = middle }
                val edge = value(known)
                if (here.isFinite()) { size = 0; put(known, edge); put(x, here) } else { put(known, edge); end() }
            } else if (here.isFinite()) {
                if (abs(here - lastY) > leap) {
                    var low = lastX
                    var high = x
                    var lowY = lastY
                    var highY = here
                    var steps = 0
                    while (steps++ < 26 && abs(highY - lowY) > leap * 0.5) {
                        val middle = (low + high) / 2
                        val value = value(middle)
                        if (!value.isFinite()) { lowY = Double.NaN; break }
                        if (abs(value - lowY) > abs(highY - value)) { high = middle; highY = value } else { low = middle; lowY = value }
                    }
                    if (lowY.isNaN() || abs(highY - lowY) > leap * 0.5) {
                        if (lowY.isFinite()) put(low, lowY)
                        end()
                        if (highY.isFinite()) put(high, highY)
                    }
                }
                put(x, here)
            }
            lastX = x
            lastY = here
        }
        end()
        return found
    }

    private fun shade(scene: Scene, plot: PlotThing) {
        val sheet = scene.sheet
        val lens = scene.lens
        val slots = sheet.slots
        everyTurn(plot.loops, slots) { turn ->
            if (!plot.style.isShown(slots)) return@everyTurn
            val (from, to) = rangeOf(plot, lens, slots)
            if (!(to > from)) return@everyTurn
            val count = (((to - from) * lens.sx / 2.5).toInt()).coerceIn(8, 240)
            val upper = ArrayList<Float>(count * 2 + 2)
            val lower = ArrayList<Float>(count * 2 + 2)
            for (i in 0..count) {
                slots[plot.slot] = from + (to - from) * i / count
                val a = plot.y.at(slots)
                val b = plot.other?.at(slots) ?: 0.0
                if (!a.isFinite() || !b.isFinite()) continue
                val x = lens.px(slots[plot.slot])
                upper += x; upper += lens.py(a).coerceIn(lens.area.top, lens.area.bottom)
                lower += x; lower += lens.py(b).coerceIn(lens.area.top, lens.area.bottom)
            }
            if (upper.size < 4) return@everyTurn
            val points = FloatArray(upper.size * 2)
            for (i in upper.indices) points[i] = upper[i]
            for (i in 0 until lower.size / 2) { points[upper.size + 2 * i] = lower[lower.size - 2 - 2 * i]; points[upper.size + 2 * i + 1] = lower[lower.size - 1 - 2 * i] }
            val item = plot.item + turn
            sheet.fill(plot.part, plot.style.ink ?: Ink.Line, points, alpha = 0.26f * strength(sheet, plot.part, item).coerceAtLeast(0.5f))
            sheet.spots += Spot(plot.part, item) { x, y -> if (covers(points, x, y)) 0f else 99f }
            if (sheet.chose(plot.part, item)) sheet.readout = "The shaded area is ${written(area(plot, slots, from, to))}."
            val text = plot.style.label?.at(slots).orEmpty()
            if (text.isNotEmpty()) {
                val box = bounds(points)
                val lines = sheet.type.wrap(text, NORMAL, false, maxOf(60f, box.width * 0.8f), 3)
                val i = count / 2
                val y = if (upper.size / 2 > i) (upper[2 * i + 1] + lower[2 * i + 1]) / 2 else box.middleY
                scene.tag(plot.part, item, Ink.Line, false, 1f, listOf(scene.place(box.middleX, y, lines, NORMAL, false, inside = true)))
            }
        }
    }

    private fun area(plot: PlotThing, slots: DoubleArray, from: Double, to: Double): Double {
        var all = 0.0
        val n = 400
        for (i in 0..n) {
            slots[plot.slot] = from + (to - from) * i / n
            all += (plot.y.at(slots) - (plot.other?.at(slots) ?: 0.0)) * if (i == 0 || i == n) 1 else if (i % 2 == 1) 4 else 2
        }
        val sum = all * (to - from) / n / 3
        return if (abs(sum) < 1e-9 * (to - from)) 0.0 else sum
    }

    // Following a graph

    private fun slope(plot: PlotThing, slots: DoubleArray, x: Double, lens: Lens): Double {
        val h = lens.x.size * 1e-5
        slots[plot.slot] = x + h
        val after = plot.y.at(slots)
        slots[plot.slot] = x - h
        val before = plot.y.at(slots)
        slots[plot.slot] = x
        val slope = (after - before) / (2 * h)
        return if (abs(slope) * lens.x.size < 1e-5 * lens.y.size) 0.0 else slope
    }

    /** The x under a finger: a round number, or the turning point close to it. */
    private fun settle(plot: PlotThing, slots: DoubleArray, lens: Lens, px: Float, from: Double, to: Double): Double {
        val x = lens.x(px).coerceIn(from, to)
        val near = 6 / lens.sx
        var low = maxOf(from, x - near)
        var high = minOf(to, x + near)
        val first = slope(plot, slots, low, lens)
        val last = slope(plot, slots, high, lens)
        if (first * last < 0 && abs(first - last) * lens.sy / lens.sx < 4) {
            repeat(40) { val middle = (low + high) / 2; if (slope(plot, slots, middle, lens) * first > 0) low = middle else high = middle }
            val flat = (low + high) / 2
            val round = niceStep(lens.x.size / 1e4)
            return Math.rint(flat / round) * round + 0.0
        }
        val step = niceStep(lens.x.size / 110)
        return (Math.rint(x / step) * step + 0.0).coerceIn(from, to)
    }

    private fun handle(sheet: Sheet, lens: Lens) {
        val lines = curves
        if (lines.isEmpty()) return
        val slots = sheet.slots
        val followed = lines.firstOrNull { sheet.trace >= 0 && sheet.trace / 100 == it.part && sheet.trace % 100 >= it.item && (it.loops.isNotEmpty() || sheet.trace % 100 == it.item) }
        // At first the dot waits near the left, to invite a finger.
        val waiting = followed == null && sheet.trace < 0
        val plot = followed ?: lines[0]
        if (waiting && (sheet.chosenPart in parts && sheet.chosenItem >= 0 || moves || shapes.any { it.sized } || lines.any { it.loops.isNotEmpty() })) return
        if (plot.loops.isNotEmpty()) {
            val wanted = sheet.trace % 100 - plot.item
            var found = false
            everyTurn(plot.loops, slots) { turn -> if (turn == wanted) found = true; if (found) return@everyTurn }
            if (!found) return
            // Set the loop's own names again for the curve that is followed.
            var count = 0
            run { everyTurn(plot.loops, slots) { if (count++ == wanted) return@run } }
        }
        val (from, to) = rangeOf(plot, lens, slots)
        if (!(to > from)) return
        val x = if (followed != null) sheet.traceAt.coerceIn(from, to) else settle(plot, slots, lens, lens.px(from + (to - from) * 0.27), from, to)
        slots[plot.slot] = x
        val y = plot.y.at(slots)
        if (!y.isFinite()) { if (followed != null) sheet.readout = "At ${plot.name} = ${written(x, 2)} there is no value."; return }
        val px = lens.px(x)
        val py = lens.py(y)
        val ink = inks.getValue(plot)
        val slope = slope(plot, slots, x, lens)
        val alone = lines.size == 1 && shapes.isEmpty() && sliders.isEmpty()
        val named = across.name.isNotEmpty() || up.name.isNotEmpty()
        val flat = slope == 0.0
        if (py in lens.area.top - 1..lens.area.bottom + 1) {
            if (slope.isFinite() && !(waiting && !alone) && !named) {
                val lean = (slope * lens.sy / lens.sx).toFloat()
                val run = 74 / sqrt(1 + lean * lean)
                for (piece in clipLine(floatArrayOf(px - run, py + lean * run, px + run, py - lean * run), lens.area)) sheet.add(Stroke(plot.part, Ink.Line, piece, LINK_LINE, dashed = true))
            }
            sheet.disc(plot.part, ink, px, py, 11f, handle = true)
        }
        if (waiting && !alone) return
        val step = niceStep(lens.x.size / 110)
        val at = written(x, commas = !(lens.x.low >= 1000 && lens.x.high < 3000), places = maxOf(placesFor(step), if (Math.rint(x / step) * step - x < 1e-9 && x - Math.rint(x / step) * step < 1e-9) 0 else 3))
        val high = written(y, placesFor(niceStep(lens.y.size / 200)))
        val label = plot.style.label?.at(slots).orEmpty()
        sheet.readout = if (named) {
            across.said(at, plot.name) + ": " + (if (lines.size > 1 && label.isNotEmpty()) label.lowercaseFirst() + " " + withUnit(high, up.unit) else up.said(high, "y")) + "."
        } else {
            val name = if (lines.size > 1 && label.isNotEmpty()) label.lowercaseFirst() else "y"
            val lean = written(slope, placesFor(niceStep(lens.y.size / lens.x.size / 400)).coerceIn(2, 6))
            "At ${plot.name} = $at, $name is $high" + when {
                !slope.isFinite() -> "."
                flat && turns(plot, slots, x, lens) -> ". The curve is flat here, so it turns."
                else -> " and the slope is $lean."
            }
        }
    }

    private fun turns(plot: PlotThing, slots: DoubleArray, x: Double, lens: Lens): Boolean {
        val near = 4 / lens.sx
        return slope(plot, slots, x - near, lens) * slope(plot, slots, x + near, lens) < 0
    }

    private fun String.lowercaseFirst() = if (length > 1 && this[1].isLowerCase()) replaceFirstChar { it.lowercaseChar() } else this

    // Points

    private fun points(scene: Scene, thing: PointsThing) {
        val sheet = scene.sheet
        val lens = scene.lens
        val slots = sheet.slots
        val many = everyCount(thing, slots) * thing.points.size > 30
        everyTurn(thing.loops, slots) { turn ->
            thing.points.forEachIndexed { i, point ->
                val item = turn * thing.points.size + i
                val x = point.x.at(slots)
                val y = point.y.at(slots)
                if (!x.isFinite() || !y.isFinite()) return@forEachIndexed
                val px = lens.px(x)
                val py = lens.py(y)
                if (!lens.area.grown(4f).holds(px, py)) return@forEachIndexed
                val alpha = strength(sheet, thing.part, item)
                val radius = (if (many) 4.5f else 6f) + if (sheet.chose(thing.part, item)) 2.5f else 0f
                sheet.disc(thing.part, point.ink ?: thing.style.ink ?: Ink.Line, px, py, radius, alpha = alpha * if (many) 0.85f else 1f)
                val box = Rect.around(px, py, 2 * radius, 2 * radius)
                scene.solids += Solid(Ink.Line, false, box) { a, b -> box.holds(a, b) }
                val label = point.label?.at(slots).orEmpty()
                if (label.isNotEmpty()) {
                    val places = ArrayList<Place>()
                    around(scene, label, NORMAL, box, places)
                    scene.tag(thing.part, item, Ink.Line, false, alpha, places.sortedBy { if (it === places[2]) 0 else 1 })
                }
                sheet.spots += Spot(thing.part, item) { a, b -> maxOf(0f, hypot(a - px, b - py) - radius) }
                if (sheet.chose(thing.part, item)) {
                    val named = if (across.name.isEmpty() && up.name.isEmpty()) "${written(x)} across and ${written(y)} up" else across.said(written(x), "x") + ": " + up.said(written(y), "y")
                    sheet.readout = if (label.isNotEmpty()) "$label: $named." else named.replaceFirstChar { it.uppercaseChar() } + "."
                }
            }
        }
    }

    // Words

    override fun describe(slots: DoubleArray): String {
        val said = ArrayList<String>()
        for (plot in plots) if (!plot.shade) {
            val now = slots.copyOf()
            everyTurn(plot.loops, now) { turn ->
                if (turn >= 6) return@everyTurn
                val from = plot.from?.at(now) ?: base.x.low
                val to = plot.to?.at(now) ?: base.x.high
                val heights = (0..200).map { now[plot.slot] = from + (to - from) * it / 200; plot.y.at(now) }
                fun at(i: Int) = heights[i].let { if (it.isFinite()) written(it) else "no value" }
                val name = plot.style.label?.at(now).orEmpty()
                val finite = heights.withIndex().filter { it.value.isFinite() }
                val text = StringBuilder(if (name.isEmpty()) "A graph" else "A graph of $name")
                if (up.name.isNotEmpty() || across.name.isNotEmpty()) text.append(" of ${up.name.ifEmpty { "y" }.lowercaseFirst()} against ${across.name.ifEmpty { plot.name }.lowercaseFirst()}")
                text.append(", with ${plot.name} from ${written(from)} to ${written(to)}. It starts at ${at(0)} and ends at ${at(200)}")
                val top = finite.maxByOrNull { it.value }
                val low = finite.minByOrNull { it.value }
                fun where(i: Int) = written(from + (to - from) * i / 200, 2)
                if (top != null && low != null && top.value - low.value > 1e-12) text.append(", with its highest point ${written(top.value)} at ${where(top.index)} and its lowest ${written(low.value)} at ${where(low.index)}")
                said += "$text."
            }
        } else {
            val now = slots.copyOf()
            val from = plot.from?.at(now) ?: base.x.low
            val to = plot.to?.at(now) ?: base.x.high
            said += "The area from ${written(from)} to ${written(to)} is shaded. It is ${written(area(plot, now, from, to))}."
        }
        for (thing in things) if (thing is PointsThing) {
            val now = slots.copyOf()
            val all = ArrayList<String>()
            everyTurn(thing.loops, now) { for (point in thing.points) if (all.size < 60) all += (point.label?.at(now)?.let { "$it at " } ?: "") + "${written(point.x.at(now))}, ${written(point.y.at(now))}" }
            said += "${all.size} points: ${all.take(12).joinToString("; ")}${if (all.size > 12) " and more" else ""}."
        }
        said += shapesInWords(slots.copyOf())
        return said.filter { it.isNotEmpty() }.joinToString(" ")
    }

    private fun shapesInWords(slots: DoubleArray): List<String> {
        val texts = ArrayList<String>()
        val named = ArrayList<String>()
        val counts = LinkedHashMap<String, Int>()
        for (thing in things) {
            if (thing !is ShapeThing && thing !is CurveThing) continue
            val word = when { thing is CurveThing -> "curve"; thing is ShapeThing && thing.shape == Shape.Sides -> "shape"; thing is ShapeThing && thing.isDot -> "dot"; else -> (thing as ShapeThing).shape.name.lowercase() }
            val colour = thing.style.ink?.takeIf { it != Ink.Line && it != Ink.Quiet }?.let { it.name.lowercase() + " " }.orEmpty()
            everyTurn(thing.loops, slots) {
                if (!thing.style.isShown(slots)) return@everyTurn
                val label = thing.style.label?.at(slots).orEmpty().trim()
                when {
                    word == "text" -> if (label.isNotEmpty()) texts += label
                    label.isNotEmpty() -> named += "a $colour$word called $label"
                    else -> counts.merge(colour + word, 1, Int::plus)
                }
            }
        }
        val plain = counts.map { (word, count) -> if (count == 1) (if (word[0] in "aeio") "an " else "a ") + word else "$count ${if (word.endsWith("box")) word + "es" else word + "s"}" }
        val all = named.take(16) + plain.take(8)
        return listOf(
            if (all.isEmpty()) "" else "It shows ${listed(all)}.",
            if (texts.isEmpty()) "" else "It says: ${texts.take(24).joinToString(", ")}.",
        )
    }
}

/** The order in which graphs that share a plane take their colours. */
private val SERIES_INKS = listOf(Ink.Line, Ink.Blue, Ink.Green, Ink.Orange, Ink.Purple, Ink.Teal)

private fun numbers(thing: ShapeThing, slots: DoubleArray): DoubleArray? {
    val of = DoubleArray(thing.of.size)
    for (i in of.indices) { of[i] = thing.of[i].at(slots); if (!(abs(of[i]) < 1e9)) return null }
    return of
}

/** Every corner that a shape's size depends on. */
private fun reach(thing: ShapeThing, of: DoubleArray, add: (Double, Double) -> Unit) {
    fun half(i: Int) = abs(of.getOrElse(i) { of.getOrElse(2) { 0.0 } })
    when (thing.shape) {
        Shape.Circle, Shape.Ring, Shape.Star, Shape.Heart, Shape.Sides, Shape.Gear -> {
            val r = half(2) * if (thing.shape == Shape.Gear) 1.12 else 1.0
            add(of[0] - r, of[1] - r)
            add(of[0] + r, of[1] + r)
        }
        Shape.Ellipse, Shape.Box -> {
            var w = half(2)
            var h = half(3)
            if (thing.shape == Shape.Box) { w /= 2; h /= 2 }
            if (thing.style.turn != null) { w = hypot(w, h); h = w }
            add(of[0] - w, of[1] - h)
            add(of[0] + w, of[1] + h)
        }
        Shape.Arc, Shape.Wedge -> {
            if (thing.shape == Shape.Wedge) add(of[0], of[1])
            for (i in 0..12) (of[3] + (of[4] - of[3]) * i / 12).let { add(of[0] + of[2] * cos(it), of[1] + of[2] * sin(it)) }
        }
        else -> for (i in 0 until of.size / 2) add(of[2 * i], of[2 * i + 1])
    }
}

internal fun bounds(points: FloatArray): Rect {
    var left = Float.MAX_VALUE; var top = Float.MAX_VALUE; var right = -Float.MAX_VALUE; var bottom = -Float.MAX_VALUE
    for (i in points.indices) if (i % 2 == 0) { left = minOf(left, points[i]); right = maxOf(right, points[i]) } else { top = minOf(top, points[i]); bottom = maxOf(bottom, points[i]) }
    return Rect(left, top, right, bottom)
}

/** The middle of the corners is a better place for words than the middle of the box, as in a triangle. */
private fun centreX(points: FloatArray, box: Rect) = if (points.size > 12) box.middleX else (0 until points.size / 2).sumOf { points[2 * it].toDouble() }.toFloat() / (points.size / 2)
private fun centreY(points: FloatArray, box: Rect) = if (points.size > 12) box.middleY else (0 until points.size / 2).sumOf { points[2 * it + 1].toDouble() }.toFloat() / (points.size / 2)

/** Turns points anticlockwise about (x, y). */
private fun turned(points: FloatArray, x: Float, y: Float, by: Double): FloatArray {
    if (by == 0.0 || !by.isFinite()) return points
    val c = cos(by).toFloat()
    val s = sin(by).toFloat()
    return FloatArray(points.size) { i ->
        val dx = points[i / 2 * 2] - x
        val dy = points[i / 2 * 2 + 1] - y
        if (i % 2 == 0) x + dx * c + dy * s else y - dx * s + dy * c
    }
}

private fun turnedInPlace(points: FloatArray, by: Double): FloatArray = if (by == 0.0) points else bounds(points).let { turned(points, it.middleX, it.middleY, by) }

/** How far a point is from a line through [points]. */
internal fun away(points: FloatArray, x: Float, y: Float): Float {
    var best = Float.MAX_VALUE
    for (i in 0 until points.size / 2 - 1) {
        val dx = points[2 * i + 2] - points[2 * i]
        val dy = points[2 * i + 3] - points[2 * i + 1]
        val long = dx * dx + dy * dy
        val part = if (long == 0f) 0f else (((x - points[2 * i]) * dx + (y - points[2 * i + 1]) * dy) / long).coerceIn(0f, 1f)
        best = minOf(best, hypot(x - points[2 * i] - part * dx, y - points[2 * i + 1] - part * dy))
    }
    return best
}

private fun figure(shape: Shape, sides: Int, count: Int?, x: Float, y: Float, r: Float): FloatArray {
    fun around(n: Int, radius: (Int) -> Float, angle: (Int) -> Double) = FloatArray(2 * n) { i ->
        val k = i / 2
        if (i % 2 == 0) x + radius(k) * cos(angle(k)).toFloat() else y - radius(k) * sin(angle(k)).toFloat()
    }
    return when (shape) {
        Shape.Star -> (count ?: 5).coerceIn(3, 24).let { n -> around(2 * n, { if (it % 2 == 0) r else r * 0.44f }) { PI / 2 + it * PI / n } }
        Shape.Gear -> {
            val n = count ?: 12
            // The same tooth size for every gear whose teeth suit its radius, so that they mesh.
            val tooth = 2 * r / n
            around(4 * n, { if (it % 4 == 1 || it % 4 == 2) r + 0.85f * tooth else r - 1.05f * tooth }) { (it / 4 + doubleArrayOf(-0.32, -0.17, 0.17, 0.32)[it % 4]) * 2 * PI / n }
        }
        Shape.Heart -> FloatArray(120) { i ->
            val a = (i / 2) * 2 * PI / 60
            if (i % 2 == 0) x + r * (sin(a).pow(3)).toFloat() else y - r * ((13 * cos(a) - 5 * cos(2 * a) - 2 * cos(3 * a) - cos(4 * a)) / 16 + 0.1).toFloat()
        }
        else -> maxOf(3, sides).let { n -> around(n, { r }) { PI / 2 + it * 2 * PI / n } }
    }
}
