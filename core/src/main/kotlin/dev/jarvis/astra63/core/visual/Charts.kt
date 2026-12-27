package dev.jarvis.astra63.core.visual

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** One bar, slice or point of a chart. */
internal class Datum(val label: Wording, val value: Formula, val ink: Ink?)

/** A chart of names and values. */
internal abstract class DataChart(val part: Int, private val fixed: List<Datum>, private val loop: Turns?, val unit: String, val ink: Ink?, private val extremes: List<DoubleArray>) : Block() {
    class Bar(val label: String, val value: Double, val ink: Ink?)

    override val bends get() = true

    /** Whether the names are numbers that a formula counted, so that a few of them are enough. */
    val counted get() = loop != null

    fun data(slots: DoubleArray): List<Bar> {
        if (loop == null) return fixed.map { Bar(it.label.at(slots), it.value.at(slots), it.ink) }
        val all = ArrayList<Bar>()
        everyTurn(listOf(loop), slots) { if (all.size < MOST_ENTRIES * 2) all += Bar(fixed[0].label.at(slots), fixed[0].value.at(slots), null) }
        return all
    }

    /** The range of the values wherever the sliders are, so that the chart keeps its scale while they move. */
    val reach: Range by lazy {
        val now = Range()
        val all = Range()
        if (this is Bars) { now.add(0.0); all.add(0.0) }
        extremes.forEachIndexed { i, slots -> for (bar in data(slots)) if (abs(bar.value) < 1e15) { if (i == 0) now.add(bar.value); all.add(bar.value) } }
        if (!now.some) Range(0.0, 1.0) else now.towards(all)
    }

    /** The same, or more when the sliders have taken a value further. */
    fun reach(bars: List<Bar>) = reach.copy().also { for (bar in bars) if (abs(bar.value) < 1e15) it.add(bar.value) }

    val places: Int by lazy {
        val whole = extremes.all { slots -> data(slots).all { !it.value.isFinite() || it.value == Math.rint(it.value) } }
        if (whole) 0 else placesFor(niceStep(maxOf(abs(reach.low), abs(reach.high)) / 200)).coerceAtLeast(1)
    }

    fun figure(value: Double) = amount(value, places, unit)
    fun spoken(bar: Bar) = "${bar.label.ifEmpty { "One" }}: ${figure(bar.value)}"
}

internal class Bars(part: Int, data: List<Datum>, loop: Turns?, unit: String, ink: Ink?, extremes: List<DoubleArray>) : DataChart(part, data, loop, unit, ink, extremes) {
    private val first by lazy { data(extremes[0]) }

    /** Upright bars need room for their names. */
    private fun upright(width: Float, type: Lettering): Boolean {
        if (counted) return true
        val slot = width / first.size
        return first.size <= 14 && first.all { bar ->
            type.width(figure(bar.value), NORMAL, true) <= slot - 2 && type.wrap(bar.label, SMALL + 1, false, slot - 6, 2).let { lines -> lines.none { type.isBroken(it, bar.label) } }
        }
    }

    private fun beside(width: Float, type: Lettering) = first.maxOf { type.width(it.label, NORMAL) } <= width * 0.3f

    override fun height(width: Float, type: Lettering): Float = when {
        upright(width, type) -> (width * 0.62f).coerceIn(190f, 300f) + 2 * type.high(SMALL)
        beside(width, type) -> first.size * (type.high(NORMAL) + 20)
        else -> first.size * (type.high(NORMAL) + 36)
    }

    private val inks get() = ink ?: Ink.Line

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val bars = data(sheet.slots)
        if (bars.isEmpty()) return
        bars.forEachIndexed { i, bar -> if (sheet.chose(part, i)) sheet.readout = (if (counted) "At ${bar.label}: ${figure(bar.value)}" else spoken(bar)) + "." }
        if (upright(sheet.width, sheet.type)) uprightBars(sheet, bars, top, height) else levelBars(sheet, bars, top, height, beside(sheet.width, sheet.type))
    }

    private fun uprightBars(sheet: Sheet, bars: List<Bar>, top: Float, height: Float) {
        val type = sheet.type
        val slot = sheet.width / bars.size
        val size = SMALL + 1
        val names = bars.map { type.wrap(it.label, size, false, maxOf(slot - 6, 24f), 2) }
        val foot = (if (counted) 1 else names.maxOf { it.size }) * type.high(size) + 8
        val head = type.high(NORMAL) + 6
        val reach = reach(bars)
        val low = minOf(0.0, reach.low)
        val high = maxOf(0.0, reach.high).let { if (it == low) low + 1 else it }
        val floor = top + height - foot - if (low < 0) head else 0f
        val scale = (floor - top - head) / (high - low)
        val nought = (floor + low * scale).toFloat()
        val wide = if (counted) maxOf(1f, slot - (slot * 0.2f).coerceIn(1f, 4f)) else minOf(slot * 0.56f, 40f)
        val showAll = bars.all { type.width(figure(it.value), NORMAL, true) <= slot - 2 }
        val best = bars.indices.maxByOrNull { bars[it].value.let { value -> if (value.isFinite()) value else Double.NEGATIVE_INFINITY } }
        sheet.add(Stroke(part, Ink.Line, floatArrayOf(-sheet.bleed, nought, sheet.width + sheet.bleed, nought), GRID_LINE, alpha = NOUGHT_ALPHA))
        var last = -100f
        bars.forEachIndexed { i, bar ->
            val x = slot * (i + 0.5f)
            val strong = sheet.strength(part, i)
            if (bar.value.isFinite()) {
                val y = (nought - bar.value * scale).toFloat().coerceIn(top, top + height)
                val box = Rect(x - wide / 2, minOf(y, nought), x + wide / 2, maxOf(y, nought))
                if (box.height > 0.5f) bar(sheet, bar.ink ?: inks, box, if (bar.value < 0) Side.Bottom else Side.Top, strong)
                if (showAll || i == best && sheet.chosenPart != part || sheet.chose(part, i)) {
                    val text = figure(bar.value)
                    val half = type.width(text, NORMAL, true) / 2
                    sheet.words(part, Ink.Line, x.coerceIn(half, maxOf(half, sheet.width - half)), if (bar.value < 0) y + head / 2 else y - head / 2, text, NORMAL, bold = true, alpha = strong)
                }
            }
            sheet.spot(part, i, Rect(x - slot / 2, top, x + slot / 2, top + height))
            if (counted) {
                val half = type.width(bar.label, size) / 2
                if (x - half < last + 10) return@forEachIndexed
                last = x + half
            }
            val y = top + height - foot + 8 + names[i].size * type.high(size) / 2
            val side = minOf(sheet.width / 2, names[i].maxOf { type.width(it, size) } / 2)
            sheet.lines(part, Ink.Quiet, x.coerceIn(side, sheet.width - side), y, names[i], size, alpha = if (strong < 1) 0.6f else 1f)
        }
    }

    private enum class Side { Top, Bottom, Left, Right }

    /** A bar with a flat foot on the line of nought, and soft corners only at its [end], where its value is. */
    private fun bar(sheet: Sheet, ink: Ink, at: Rect, end: Side, alpha: Float) {
        val level = end == Side.Left || end == Side.Right
        val long = if (level) at.width else at.height
        val wide = if (level) at.height else at.width
        val r = minOf(5f, wide / 3, long)
        val points = ArrayList<Float>(28)
        // Written for a bar that goes up from its foot, and then laid the way it goes.
        fun add(across: Float, up: Float) = when (end) {
            Side.Top -> { points += at.left + across; points += at.bottom - up }
            Side.Bottom -> { points += at.left + across; points += at.top + up }
            Side.Left -> { points += at.right - up; points += at.top + across }
            Side.Right -> { points += at.left + up; points += at.top + across }
        }
        add(0f, 0f)
        for (k in 0..5) (PI / 2 * k / 5).let { add(r * (1 - cos(it)).toFloat(), long - r * (1 - sin(it)).toFloat()) }
        for (k in 5 downTo 0) (PI / 2 * k / 5).let { add(wide - r * (1 - cos(it)).toFloat(), long - r * (1 - sin(it)).toFloat()) }
        add(wide, 0f)
        sheet.fill(part, ink, points.toFloatArray(), alpha = alpha)
    }

    private fun levelBars(sheet: Sheet, bars: List<Bar>, top: Float, height: Float, beside: Boolean) {
        val type = sheet.type
        val row = height / bars.size
        val thick = if (beside) minOf(row * 0.5f, 22f) else (row - type.high(NORMAL) - 20).coerceIn(8f, 16f)
        val names = if (beside) bars.maxOf { type.width(it.label, NORMAL) } + 12 else 0f
        val figures = bars.maxOf { type.width(figure(it.value), NORMAL, true) } + 10
        val reach = reach(bars)
        val low = minOf(0.0, reach.low)
        val high = maxOf(0.0, reach.high).let { if (it == low) low + 1 else it }
        val left = names + if (low < 0) figures else 0f
        val scale = (sheet.width - left - figures).coerceAtLeast(20f) / (high - low)
        val nought = (left - low * scale).toFloat()
        bars.forEachIndexed { i, bar ->
            val strong = sheet.strength(part, i)
            val from = top + i * row
            val y = if (beside) from + row / 2 else from + type.high(NORMAL) + 2 + thick / 2
            if (beside) sheet.words(part, Ink.Line, names - 12, y, bar.label, NORMAL, align = 1, alpha = strong)
            else sheet.words(part, Ink.Line, 0f, from + type.high(NORMAL) / 2, type.shorten(bar.label, NORMAL, false, sheet.width), NORMAL, align = -1, alpha = strong)
            sheet.spot(part, i, Rect(0f, from, sheet.width, from + row))
            if (!bar.value.isFinite()) return@forEachIndexed
            val x = (nought + bar.value * scale).toFloat().coerceIn(0f, sheet.width)
            bar(sheet, bar.ink ?: inks, Rect(minOf(x, nought), y - thick / 2, maxOf(x, nought, minOf(x, nought) + GRID_LINE), y + thick / 2), if (bar.value < 0) Side.Left else Side.Right, strong)
            sheet.words(part, Ink.Line, if (bar.value < 0) x - 8 else x + 8, y, figure(bar.value), NORMAL, align = if (bar.value < 0) 1 else -1, bold = true, alpha = strong)
        }
    }

    override fun describe(slots: DoubleArray) = "A bar chart. " + data(slots).take(MOST_ENTRIES).joinToString(", ") { spoken(it) } + "."
}

internal class Trend(part: Int, data: List<Datum>, loop: Turns?, unit: String, ink: Ink?, extremes: List<DoubleArray>) : DataChart(part, data, loop, unit, ink, extremes) {
    override fun height(width: Float, type: Lettering) = (width * 0.6f).coerceIn(190f, 300f) + 2 * type.high(SMALL)

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val points = data(sheet.slots)
        if (points.isEmpty()) return
        val type = sheet.type
        val line = type.high(SMALL)
        val reach = reach(points)
        val pad = reach.size.let { if (it > 0) it * 0.1 else maxOf(1.0, abs(reach.high) * 0.1) }
        val low = if (reach.low >= 0 && reach.low < 0.45 * reach.high) 0.0 else reach.low - pad
        val high = reach.high + pad
        val head = type.high(NORMAL) + 8
        val area0 = Rect(0f, top + head, sheet.width, top + height - line - 8)
        val marks = ticks(low, high, (area0.height / (line + 26)).toInt().coerceIn(2, 4))
        val places = placesFor(if (marks.size > 1) marks[1] - marks[0] else 1.0)
        val left = marks.maxOfOrNull { type.width(written(it, places), SMALL) }?.plus(12) ?: 0f
        // Years lie as far apart as they are in time.
        val years = points.map { it.label.trim().toDoubleOrNull() }
        val spread = years.all { it != null } && years.zipWithNext().all { (a, b) -> b!! > a!! }
        val last = points.size - 1
        val from = left + 8
        val to = sheet.width - 8
        fun x(i: Int) = when {
            last == 0 -> (from + to) / 2
            spread -> from + (to - from) * ((years[i]!! - years[0]!!) / (years[last]!! - years[0]!!)).toFloat()
            else -> from + (to - from) * i / last
        }
        fun y(value: Double) = (area0.bottom - (value - low) / (high - low) * area0.height).toFloat()
        for (mark in marks) {
            sheet.add(Stroke(part, Ink.Line, floatArrayOf(left, y(mark), sheet.width + sheet.bleed, y(mark)), GRID_LINE, alpha = if (mark == 0.0) NOUGHT_ALPHA else GRID_ALPHA))
            sheet.words(part, Ink.Quiet, left - 12, y(mark), written(mark, places), SMALL, align = 1)
        }
        val run = ArrayList<Float>()
        val runs = ArrayList<FloatArray>()
        points.forEachIndexed { i, point ->
            if (point.value.isFinite()) { run += x(i); run += y(point.value).coerceIn(area0.top - head, area0.bottom) } else { runs += run.toFloatArray(); run.clear() }
        }
        runs += run.toFloatArray()
        val quiet = sheet.chosenPart == part && sheet.chosenItem >= 0
        // A wash under the line shows an amount, so only where the chart begins at nought.
        if (low == 0.0) for (one in runs) if (one.size >= 4) sheet.add(Fill(part, ink ?: Ink.Line, one + floatArrayOf(one[one.size - 2], area0.bottom, one[0], area0.bottom), alpha = if (quiet) 0.05f else 0.1f))
        for (one in runs) sheet.stroke(part, ink ?: Ink.Line, one, DATA_LINE, alpha = if (quiet) 0.45f else 1f)

        // Names under as many points as there is room for, always with the first and the last.
        val widest = points.maxOf { type.width(it.label, SMALL) }
        val every = (1..points.size).first { step -> last == 0 || (0..last step step).zipWithNext().all { (a, b) -> x(b) - x(a) >= widest + 12 } || step == points.size }
        points.forEachIndexed { i, point ->
            val shown = i == last || i % every == 0 && x(last) - x(i) >= widest + 12
            val half = type.width(point.label, SMALL) / 2
            if (shown || sheet.chose(part, i)) sheet.words(part, Ink.Quiet, x(i).coerceIn(half, maxOf(half, sheet.width - half)), area0.bottom + 8 + line / 2, point.label, SMALL, alpha = if (quiet && !sheet.chose(part, i)) 0.35f else 1f)
            if (point.value.isFinite()) {
                val chosen = sheet.chose(part, i)
                if (chosen || !quiet && i == last) {
                    marker(sheet, x(i), y(point.value), 6f, 1f)
                    val text = figure(point.value)
                    val w = type.width(text, NORMAL, true) / 2
                    // On the side where the line does not go.
                    val around = listOfNotNull(points.getOrNull(i - 1)?.value, points.getOrNull(i + 1)?.value).filter { it.isFinite() }
                    val below = around.isNotEmpty() && around.average() > point.value && y(point.value) + head < area0.bottom + 6
                    sheet.words(part, Ink.Line, x(i).coerceIn(w, maxOf(w, sheet.width - w)), if (below) y(point.value) + head - 4 else y(point.value) - head + 6, text, NORMAL, bold = true)
                } else if (points.size <= 16) marker(sheet, x(i), y(point.value), 4f, if (quiet) 0.45f else 1f)
                if (chosen) sheet.readout = spoken(point) + "."
            }
            val before = if (i == 0) 0f else (x(i - 1) + x(i)) / 2
            val after = if (i == last) sheet.width else (x(i) + x(i + 1)) / 2
            sheet.spot(part, i, Rect(before, top, after, top + height))
        }
    }

    /** A point with a ring of ground round it, so that it stands apart from its line. */
    private fun marker(sheet: Sheet, x: Float, y: Float, radius: Float, alpha: Float) {
        sheet.add(Disc(part, Ink.Ground, x, y, radius + 2))
        sheet.disc(part, ink ?: Ink.Line, x, y, radius, alpha = alpha)
    }

    override fun describe(slots: DoubleArray) = data(slots).let { all ->
        if (all.size <= 14) "A line chart. " + all.joinToString(", ") { spoken(it) } + "."
        else {
            val finite = all.filter { it.value.isFinite() }
            "A line chart from ${spoken(all.first())} to ${spoken(all.last())}." + if (finite.isEmpty()) "" else " The highest is ${spoken(finite.maxBy { it.value })} and the lowest is ${spoken(finite.minBy { it.value })}."
        }
    }
}

/** A ring cut into slices, with the names beside it. */
internal class Pie(part: Int, data: List<Datum>, unit: String, extremes: List<DoubleArray>) : DataChart(part, data, null, unit, null, extremes) {
    override val bends get() = false

    private class Slice(val item: Int, val label: String, val value: Double, val ink: Ink?, val share: Double)

    /** At most seven slices: the smallest ones become Other. */
    private fun slices(slots: DoubleArray): List<Slice> {
        val all = data(slots).withIndex().filter { it.value.value > 0 && it.value.value.isFinite() }
        val total = all.sumOf { it.value.value }
        val kept = if (all.size <= 7) all else all.sortedByDescending { it.value.value }.take(6).sortedBy { it.index }
        val slices = kept.map { (i, bar) -> Slice(i, bar.label, bar.value, bar.ink, bar.value / total) }
        val rest = total - slices.sumOf { it.value }
        return if (kept.size == all.size) slices else slices + Slice(99, "Other", rest, null, rest / total)
    }

    private fun percent(share: Double) = (share * 100).let { if (it > 0 && it < 1) "under 1%" else written(it, 0) + "%" }

    private fun radius(width: Float, type: Lettering) = (width * if (type.scale > 1.15) 0.185f else 0.21f).coerceAtMost(120f)

    /** Whether every name fits beside the ring. If not, the names go under it. */
    private fun fits(width: Float, type: Lettering): Boolean {
        val room = width / 2 - radius(width, type) - 17
        return slices(start).all { slice -> type.wrap(slice.label, NORMAL, true, room, 2).none { type.isBroken(it, slice.label) } && type.width(figure(slice.value), NORMAL) <= room }
    }

    private class Listed(val name: List<String>, val amount: String, val high: Float)

    private fun list(slices: List<Slice>, width: Float, type: Lettering): List<Listed> {
        val amounts = slices.map { amount(it).let { text -> if (type.width(text, NORMAL) < width * 0.5f) text else figure(it.value) } }
        val room = width - 30 - amounts.maxOf { type.width(it, NORMAL) } - 12
        return slices.mapIndexed { i, slice -> type.wrap(slice.label, NORMAL, true, maxOf(60f, room), 3).let { Listed(it, amounts[i], it.size * type.high(NORMAL) + 10) } }
    }

    override fun height(width: Float, type: Lettering): Float {
        val slices = slices(start)
        if (slices.isEmpty()) return 40f
        if (!fits(width, type)) return 2 * width * 0.27f + 24 + list(slices, width, type).sumOf { it.high.toDouble() }.toFloat()
        val radius = radius(width, type)
        val room = width / 2 - radius - 17
        // Every label needs room beside its slice, and those on one side need room above each other.
        val sides = floatArrayOf(0f, 0f)
        var half = radius + 8
        var from = PI / 2
        for (slice in slices) {
            val middle = from - slice.share * PI
            from -= slice.share * 2 * PI
            val high = (type.wrap(slice.label, NORMAL, true, room, 2).size + 1) * type.high(NORMAL)
            sides[if (cos(middle) >= 0) 0 else 1] += high + 6
            half = maxOf(half, abs((radius + 14) * sin(middle)).toFloat() + high / 2)
        }
        return maxOf(2 * half, sides.max())
    }

    private val start = extremes[0]

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val slices = slices(sheet.slots)
        if (slices.isEmpty()) return
        val type = sheet.type
        val beside = fits(sheet.width, type)
        val radius = if (beside) minOf(radius(sheet.width, type), height / 2 - 4) else sheet.width * 0.27f
        val hole = radius * 0.66f
        val x = sheet.width / 2
        val y = if (beside) top + height / 2 else top + radius + 4
        val given = slices.any { it.ink != null }
        var from = PI / 2

        class Beside(val slice: Slice, val angle: Double, val alpha: Float, val lines: List<String>, val share: String, var y: Float) { val high get() = (lines.size + 1) * type.high(NORMAL) }
        val labels = ArrayList<Beside>()
        val room = x - radius - 17
        slices.forEachIndexed { i, slice ->
            val to = from - slice.share * 2 * PI
            val chosen = sheet.chose(part, slice.item)
            val tint = if (given) 1f else TINTS[minOf(i, TINTS.size - 1)]
            val alpha = tint * sheet.strength(part, slice.item)
            val outer = if (chosen) radius + 5 else radius
            // The gap is as wide at the hole as at the edge.
            val gap = if (slices.size > 1) 1.6 else 0.0
            val points = piece(x, y, outer, hole, from - gap / outer, to + gap / outer, from - gap / hole, to + gap / hole)
            sheet.fill(part, slice.ink ?: Ink.Line, points, alpha = alpha)
            val middle = (from + to) / 2
            val start = from
            sheet.spots += Spot(part, slice.item) { px, py ->
                val far = hypot(px - x, py - y)
                val turn = ((start - kotlin.math.atan2(y - py, px - x)) % (2 * PI) + 2 * PI) % (2 * PI)
                if (far <= radius + 12 && far >= hole - 16 && turn <= start - to) 0f else 99f
            }
            labels += Beside(slice, middle, sheet.strength(part, slice.item), type.wrap(slice.label, NORMAL, true, room, 2), amount(slice).let { if (type.width(it, NORMAL) <= room) it else figure(slice.value) }, (y - (radius + 14) * sin(middle)).toFloat())
            if (chosen) sheet.readout = "${slice.label}: ${if (unit == "%") figure(slice.value) else "${figure(slice.value)}, ${percent(slice.share)} of it"}."
            from = to
        }
        if (!beside) under(sheet, slices, y + radius + 20, given) else for (right in listOf(true, false)) {
            val side = labels.filter { (cos(it.angle) >= 0) == right }.sortedBy { it.y }
            settle(side.map { it.high }, side.map { it.y }, top, top + height, 6f).forEachIndexed { i, at -> side[i].y = at }
            for (label in side) {
                val sign = if (right) 1 else -1
                val edge = if (right) x + radius + 17 else x - radius - 17
                val px = x + (radius + 5) * cos(label.angle).toFloat()
                val py = y - (radius + 5) * sin(label.angle).toFloat()
                sheet.stroke(part, Ink.Line, floatArrayOf(px, py, x + (radius + 14) * cos(label.angle).toFloat(), label.y.coerceIn(minOf(py, y - (radius + 14) * sin(label.angle).toFloat()), maxOf(py, y - (radius + 14) * sin(label.angle).toFloat())), edge - 5 * sign, label.y), GRID_LINE, alpha = 0.4f * label.alpha)
                val line = type.high(NORMAL)
                sheet.lines(part, Ink.Line, edge, label.y - line / 2, label.lines, NORMAL, align = -sign, bold = true, alpha = label.alpha)
                sheet.words(part, Ink.Quiet, edge, label.y + label.lines.size * line / 2, type.shorten(label.share, NORMAL, false, room), NORMAL, align = -sign, alpha = label.alpha)
                val w = maxOf(label.lines.maxOf { type.width(it, NORMAL, true) }, type.width(label.share, NORMAL))
                sheet.spot(part, label.slice.item, Rect(if (right) edge else edge - w, label.y - label.high / 2, if (right) edge + w else edge, label.y + label.high / 2))
            }
        }
        middle(sheet, slices, x, y, hole)
    }

    private fun under(sheet: Sheet, slices: List<Slice>, top: Float, given: Boolean) {
        val type = sheet.type
        var y = top
        list(slices, sheet.width, type).forEachIndexed { i, row ->
            val slice = slices[i]
            val strong = sheet.strength(part, slice.item)
            val first = y + 5 + type.high(NORMAL) / 2
            sheet.disc(part, slice.ink ?: Ink.Line, 7f, first, 6f, alpha = (if (given) 1f else TINTS[minOf(i, TINTS.size - 1)]) * strong)
            sheet.lines(part, Ink.Line, 30f, y + row.high / 2, row.name, NORMAL, align = -1, bold = true, alpha = strong)
            sheet.words(part, Ink.Quiet, sheet.width, first, row.amount, NORMAL, align = 1, alpha = strong)
            sheet.spot(part, slice.item, Rect(0f, y, sheet.width, y + row.high))
            y += row.high
        }
    }

    private fun amount(slice: Slice) = when {
        unit == "%" -> figure(slice.value)
        else -> figure(slice.value) + " · " + percent(slice.share)
    }

    /** The whole, or the chosen slice. */
    private fun middle(sheet: Sheet, slices: List<Slice>, x: Float, y: Float, hole: Float) {
        val chosen = slices.firstOrNull { sheet.chose(part, it.item) }
        val total = slices.sumOf { it.value }
        val text = chosen?.let { percent(it.share) } ?: if (unit == "%" || unit.isEmpty() && abs(total - 100) < 1.5) return else figure(total)
        val size = listOf(22f, 19f, 16f, 13f).firstOrNull { sheet.type.width(text, it, true) < hole * 1.7f } ?: return
        sheet.words(part, Ink.Line, x, y, text, size, bold = true)
    }

    private fun piece(x: Float, y: Float, outer: Float, hole: Float, from: Double, to: Double, innerFrom: Double, innerTo: Double): FloatArray {
        val a = arc(x, y, outer, outer, from, minOf(from, to))
        val b = arc(x, y, hole, hole, minOf(innerFrom, innerTo), innerFrom)
        return a + b
    }

    override fun describe(slots: DoubleArray) = "A pie chart. " + slices(slots).joinToString(", ") { "${it.label}: ${if (unit == "%") figure(it.value) else "${figure(it.value)}, ${percent(it.share)}"}" } + "."
}

/** How strong each slice is when they share one colour. */
private val TINTS = floatArrayOf(1f, 0.72f, 0.52f, 0.38f, 0.27f, 0.19f, 0.13f)

/**
 * Moves things of some [heights] as little as possible from where they [want] to be, so that they fit between [top]
 * and [bottom] without touching.
 */
internal fun settle(heights: List<Float>, want: List<Float>, top: Float, bottom: Float, gap: Float): List<Float> {
    val n = heights.size
    if (n == 0) return emptyList()
    val space = minOf(gap, maxOf(0f, (bottom - top - heights.sum()) / maxOf(1, n - 1)))
    // How far below the first one each would be if they all touched.
    val under = FloatArray(n)
    for (i in 1 until n) under[i] = under[i - 1] + (heights[i - 1] + heights[i]) / 2 + space
    // Things that would overlap become one group, which goes to the middle of what its members want.
    val sums = ArrayList<FloatArray>()
    for (i in 0 until n) {
        sums += floatArrayOf(want[i] - under[i], 1f)
        while (sums.size > 1 && sums[sums.size - 2].let { it[0] / it[1] } > sums.last().let { it[0] / it[1] }) {
            val last = sums.removeAt(sums.size - 1)
            sums.last()[0] += last[0]
            sums.last()[1] += last[1]
        }
    }
    val low = top + heights[0] / 2
    val high = maxOf(low, bottom - heights[n - 1] / 2 - under[n - 1])
    return sums.flatMap { group -> List(group[1].toInt()) { (group[0] / group[1]).coerceIn(low, high) } }.mapIndexed { i, at -> at + under[i] }
}
