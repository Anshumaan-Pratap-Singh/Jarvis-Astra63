package dev.jarvis.astra63.core.visual

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** A box with words, in a step, a ring or a free diagram. */
internal class Stage(val part: Int, val item: Int, val text: Wording, val more: Wording?, val ink: Ink?)

private const val PAD_X = 13f
private const val PAD_Y = 9f

/** The words of a box, broken to fit it. */
private class Boxed(val stage: Stage, val lines: List<String>, val width: Float, val height: Float)

private fun boxed(stage: Stage, slots: DoubleArray, type: Lettering, room: Float): Boxed {
    val lines = type.wrap(stage.text.at(slots), NORMAL, true, maxOf(24f, room - 2 * PAD_X), 5)
    return Boxed(stage, lines, lines.maxOf { type.width(it, NORMAL, true) } + 2 * PAD_X, lines.size * type.high(NORMAL) + 2 * PAD_Y)
}

private fun drawBox(sheet: Sheet, box: Boxed, x: Float, y: Float, alpha: Float) {
    val at = Rect.around(x, y, box.width, box.height)
    val ink = box.stage.ink ?: Ink.Line
    // The line behind a box must not show through it when it steps back.
    if (alpha < 1) sheet.box(box.stage.part, Ink.Ground, at, 12f)
    sheet.box(box.stage.part, ink, at, 12f, alpha)
    sheet.lines(box.stage.part, if (alpha < 1) Ink.Line else readable(Ink.Ground, ink), x, y, box.lines, NORMAL, bold = true, alpha = if (alpha < 1) 0.75f else 1f)
    sheet.spot(box.stage.part, box.stage.item, at)
}

/** Things that happen one after another: across when they fit, otherwise down one line. */
internal class Steps(private val stages: List<Stage>, private val start: DoubleArray) : Block() {
    private fun across(width: Float, type: Lettering): List<Boxed>? {
        if (stages.size > 5 || stages.any { it.more != null }) return null
        val boxes = stages.map { boxed(it, start, type, width) }
        return boxes.takeIf { all -> all.all { it.lines.size == 1 } && all.sumOf { it.width.toDouble() } + (all.size - 1) * 30 <= width }
    }

    private class Row(val stage: Stage, val lines: List<String>, val more: List<String>, val height: Float)

    private fun dot(type: Lettering) = 15f * type.scale.coerceIn(1f, 1.6f)

    private fun down(slots: DoubleArray, width: Float, type: Lettering): List<Row> {
        val room = width - 2 * dot(type) - 16
        return stages.map { stage ->
            val lines = type.wrap(stage.text.at(slots), LARGE, stage.more != null, room, 6)
            val more = stage.more?.let { type.wrap(it.at(slots), NORMAL, false, room, 6) }.orEmpty()
            Row(stage, lines, more, maxOf(2 * dot(type), lines.size * type.high(LARGE) + more.size * type.high(NORMAL)))
        }
    }

    override fun height(width: Float, type: Lettering): Float =
        across(width, type)?.let { all -> all.maxOf { it.height } } ?: down(start, width, type).let { rows -> rows.sumOf { it.height.toDouble() }.toFloat() + (rows.size - 1) * 20f }

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val type = sheet.type
        val part = stages[0].part
        stages.forEachIndexed { i, stage -> if (sheet.chose(part, stage.item)) sheet.readout = "Step ${i + 1}: ${sentence(stage, sheet.slots)}" }
        val boxes = across(sheet.width, type)
        if (boxes != null) {
            val space = if (boxes.size < 2) 0f else minOf(64f, (sheet.width - boxes.sumOf { it.width.toDouble() }.toFloat()) / (boxes.size - 1))
            var x = (sheet.width - boxes.sumOf { it.width.toDouble() }.toFloat() - space * (boxes.size - 1)) / 2
            val y = top + height / 2
            boxes.forEachIndexed { i, box ->
                if (i > 0) sheet.stroke(part, Ink.Line, floatArrayOf(x - space + 5, y, x - 5, y), 3f, arrow = true)
                drawBox(sheet, box, x + box.width / 2, y, sheet.strength(part, box.stage.item))
                x += box.width + space
            }
            return
        }
        val rows = down(sheet.slots, sheet.width, type)
        val dot = dot(type)
        val gap = if (rows.size < 2) 0f else (height - rows.sumOf { it.height.toDouble() }.toFloat()) / (rows.size - 1)
        var y = top
        val middles = rows.map { row ->
            val first = row.lines.size * type.high(LARGE)
            (y + if (row.more.isEmpty()) row.height / 2 else minOf(first / 2, row.height / 2).coerceAtLeast(dot)).also { y += row.height + gap }
        }
        sheet.stroke(part, Ink.Line, floatArrayOf(dot, middles.first(), dot, middles.last()), 5f)
        y = top
        rows.forEachIndexed { i, row ->
            val strong = sheet.strength(part, row.stage.item)
            val ink = row.stage.ink ?: Ink.Line
            sheet.disc(part, ink, dot, middles[i], dot)
            if (strong < 1) sheet.disc(part, Ink.Ground, dot, middles[i], dot - 4)
            sheet.words(part, if (strong < 1) Ink.Line else readable(Ink.Ground, ink), dot, middles[i], "${i + 1}", if (rows.size > 9) SMALL else NORMAL, bold = true)
            val x = 2 * dot + 16
            val words = row.lines.size * type.high(LARGE)
            val at = if (row.more.isEmpty()) y + (row.height - words) / 2 else maxOf(y, middles[i] - words / 2)
            sheet.lines(part, Ink.Line, x, at + words / 2, row.lines, LARGE, align = -1, bold = row.stage.more != null, alpha = if (strong < 1) 0.5f else 1f)
            if (row.more.isNotEmpty()) sheet.lines(part, Ink.Quiet, x, at + words + row.more.size * type.high(NORMAL) / 2, row.more, NORMAL, align = -1, alpha = if (strong < 1) 0.5f else 1f)
            sheet.spot(part, row.stage.item, Rect(0f, y - gap / 2 + 1, sheet.width, y + row.height + gap / 2 - 1))
            y += row.height + gap
        }
    }

    override fun describe(slots: DoubleArray) = "${stages.size} steps. " + stages.withIndex().joinToString(" ") { (i, stage) -> "${i + 1}: ${sentence(stage, slots)}" }
}

private fun sentence(stage: Stage, slots: DoubleArray): String {
    val text = stage.text.at(slots).trimEnd('.')
    return if (stage.more == null) "$text." else "$text. ${stage.more.at(slots).trimEnd('.')}."
}

/** Things that lead back to the first one, round a ring. */
internal class Cycle(private val stages: List<Stage>, private val start: DoubleArray) : Block() {
    private class Ring(val boxes: List<Boxed>, val rx: Float, val ry: Float, val width: Float, val height: Float) {
        fun x(i: Int) = width / 2 + rx * sin(2 * PI * i / boxes.size).toFloat()
        val top get() = height / 2
        fun y(i: Int) = -ry * cos(2 * PI * i / boxes.size).toFloat()
    }
    @Volatile private var ring: Pair<Float, Ring>? = null

    private fun ring(width: Float, type: Lettering): Ring {
        ring?.let { if (it.first == type.scale && it.second.width == width) return it.second }
        val n = stages.size
        var room = minOf(width * if (n <= 3) 0.42f else 0.37f, 190f)
        var found: Ring
        while (true) {
            val boxes = stages.map { boxed(it, start, type, room) }
            val side = boxes.withIndex().filter { (i, _) -> i != 0 && i * 2 != n }.maxOfOrNull { it.value.width } ?: 0f
            val rx = ((width - side) / 2 - 1).coerceIn(30f, 190f)
            var ry = rx * 0.92f
            fun touching(): Boolean {
                val now = Ring(boxes, rx, ry, width, 0f)
                for (i in 0 until n) for (j in i + 1 until n) {
                    val a = Rect.around(now.x(i), now.y(i), boxes[i].width, boxes[i].height)
                    val b = Rect.around(now.x(j), now.y(j), boxes[j].width, boxes[j].height)
                    if (a.grown(9f).meets(b.grown(9f))) return true
                }
                return false
            }
            while (touching() && ry < rx * 3.2f + 60 * n * type.scale) ry += 6
            val high = boxes.indices.maxOf { ry * abs(cos(2 * PI * it / n)).toFloat() + boxes[it].height / 2 }
            found = Ring(boxes, rx, ry, width, 2 * high)
            if (!touching() || room < 60) break
            room *= 0.85f
        }
        return found.also { ring = type.scale to it }
    }

    override fun height(width: Float, type: Lettering) = ring(width, type).height

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val ring = ring(sheet.width, sheet.type)
        val n = stages.size
        val part = stages[0].part
        // Boxes above and below the middle are not the same height, so centre what is drawn.
        val high = stages.indices.minOf { ring.y(it) - ring.boxes[it].height / 2 }
        val low = stages.indices.maxOf { ring.y(it) + ring.boxes[it].height / 2 }
        val y = top + (height - (low - high)) / 2 - high
        for (i in 0 until n) if (n > 1) arcBetween(sheet, ring, part, i, (i + 1) % n, y)
        for (i in 0 until n) {
            val stage = stages[i]
            drawBox(sheet, Boxed(stage, ring.boxes[i].lines, ring.boxes[i].width, ring.boxes[i].height), ring.x(i), y + ring.y(i), sheet.strength(part, stage.item))
            if (sheet.chose(part, stage.item)) sheet.readout = sentence(stage, sheet.slots) + " Next comes ${stages[(i + 1) % n].text.at(sheet.slots)}."
        }
    }

    /** The part of the ring that shows between two boxes, with an arrow at its end. */
    private fun arcBetween(sheet: Sheet, ring: Ring, part: Int, i: Int, j: Int, y: Float) {
        val a = Rect.around(ring.x(i), y + ring.y(i), ring.boxes[i].width, ring.boxes[i].height).grown(4f)
        val b = Rect.around(ring.x(j), y + ring.y(j), ring.boxes[j].width, ring.boxes[j].height).grown(6f)
        val n = ring.boxes.size
        val points = ArrayList<Float>()
        for (k in 0..80) {
            val angle = 2 * PI * (i + k / 80.0) / n
            val px = ring.width / 2 + ring.rx * sin(angle).toFloat()
            val py = y - ring.ry * cos(angle).toFloat()
            if (a.holds(px, py)) points.clear() else if (b.holds(px, py)) break else { points += px; points += py }
        }
        if (points.size >= 6) sheet.stroke(part, Ink.Line, points.toFloatArray(), 4f, arrow = true)
    }

    override fun describe(slots: DoubleArray) = "A cycle of ${stages.size} stages. " + stages.joinToString(", then ") { sentence(it, slots).trimEnd('.') } + ", and round again."
}

/** One arrow of a free diagram. */
internal class Bond(val part: Int, val from: Int, val to: Int, val label: Wording?, val both: Boolean)

/** Boxes joined by arrows, in rows that follow the arrows. */
internal class Diagram(private val stages: List<Stage>, private val bonds: List<Bond>, private val start: DoubleArray) : Block() {
    private class Spotted(val box: Boxed, val x: Float, val y: Float)
    private class Route(val bond: Bond, val points: FloatArray, val label: List<String>, val x: Float, val y: Float)
    private class Layout(val boxes: List<Spotted>, val routes: List<Route>, val width: Float, val height: Float, val scale: Float)
    @Volatile private var layout: Layout? = null

    /** Which row each box is in, and in what order, counting the empty places that long arrows pass through. */
    private class Ranks(val rows: List<List<Int>>, val chains: List<List<Int>>, val turned: List<Boolean>, val count: Int)

    private val ranks: Ranks by lazy {
        val n = stages.size
        // Arrows that would close a loop are drawn the other way round while the rows are worked out.
        val state = IntArray(n)
        val turned = BooleanArray(bonds.size)
        val out = bonds.indices.groupBy { bonds[it].from }
        for (root in 0 until n) if (state[root] == 0) {
            val stack = ArrayList<IntArray>()
            stack += intArrayOf(root, 0)
            state[root] = 1
            while (stack.isNotEmpty()) {
                val top = stack.last()
                val next = out[top[0]]?.getOrNull(top[1]++)
                if (next == null) { state[top[0]] = 2; stack.removeAt(stack.size - 1); continue }
                val to = bonds[next].to
                if (state[to] == 1) turned[next] = true else if (state[to] == 0) { state[to] = 1; stack += intArrayOf(to, 0) }
            }
        }
        val rank = IntArray(n)
        repeat(n) {
            var changed = false
            bonds.forEachIndexed { i, bond ->
                val (a, b) = if (turned[i]) bond.to to bond.from else bond.from to bond.to
                if (a != b && rank[b] < rank[a] + 1) { rank[b] = rank[a] + 1; changed = true }
            }
            if (!changed) return@repeat
        }
        // Pull a box down next to what it leads to, so that its arrow is short.
        for (i in 0 until n) if (bonds.none { !it.isLoop && ends(it, turned).second == i }) {
            val least = bonds.filter { !it.isLoop && ends(it, turned).first == i }.minOfOrNull { rank[ends(it, turned).second] } ?: continue
            rank[i] = maxOf(rank[i], least - 1)
        }
        val rows = List((rank.maxOrNull() ?: 0) + 1) { ArrayList<Int>() }
        for (i in 0 until n) rows[rank[i]] += i
        var count = n
        val chains = bonds.mapIndexed { i, bond ->
            val (a, b) = if (turned[i]) bond.to to bond.from else bond.from to bond.to
            val chain = arrayListOf(a)
            for (row in rank[a] + 1 until rank[b]) { rows[row] += count; chain += count++ }
            if (a != b) chain += b
            chain
        }
        Ranks(ordered(rows, chains, count), chains, turned.toList(), count)
    }

    private val Bond.isLoop get() = from == to
    private fun ends(bond: Bond, turned: BooleanArray) = if (turned[bonds.indexOf(bond)]) bond.to to bond.from else bond.from to bond.to

    /** Sorts every row so that few arrows cross. */
    private fun ordered(rows: List<List<Int>>, chains: List<List<Int>>, count: Int): List<List<Int>> {
        val up = Array(count) { ArrayList<Int>() }
        val down = Array(count) { ArrayList<Int>() }
        for (chain in chains) for ((a, b) in chain.zipWithNext()) { down[a] += b; up[b] += a }
        fun crossings(all: List<List<Int>>): Int {
            var crossed = 0
            for (r in 0 until all.size - 1) {
                val at = all[r + 1].withIndex().associate { it.value to it.index }
                val links = all[r].flatMap { a -> down[a].map { at.getValue(it) }.sorted() }
                for (i in links.indices) for (j in i + 1 until links.size) if (links[i] > links[j]) crossed++
            }
            return crossed
        }
        var best = rows
        var least = crossings(rows)
        var now = rows
        repeat(12) { round ->
            if (least == 0) return best
            val next = now.toMutableList()
            val order = if (round % 2 == 0) 1 until next.size else (next.size - 2 downTo 0)
            for (r in order) {
                val beside = next[if (round % 2 == 0) r - 1 else r + 1].withIndex().associate { it.value to it.index }
                val near = if (round % 2 == 0) up else down
                next[r] = next[r].withIndex().sortedBy { (i, node) -> near[node].mapNotNull { beside[it] }.let { if (it.isEmpty()) i.toDouble() else it.average() } }.map { it.value }
            }
            now = next
            val crossed = crossings(next)
            if (crossed < least) { least = crossed; best = next }
        }
        return best
    }

    private fun layout(width: Float, type: Lettering): Layout {
        layout?.let { if (it.width == width && it.scale == type.scale) return it }
        val down = place(width, type, false)
        // A few long rows are often better on their side.
        val wide = ranks.rows.maxOf { row -> row.count { it < stages.size } }
        val best = if (wide > 2 && ranks.rows.size <= 4 && (crowded(down, width) || wide > 3)) place(width, type, true).let { if (crowded(it, width) && !crowded(down, width)) down else it } else down
        return best.also { layout = it }
    }

    private fun crowded(layout: Layout, width: Float) = layout.boxes.any { box -> box.x - box.box.width / 2 < -1 || box.x + box.box.width / 2 > width + 1 } ||
        layout.boxes.any { box -> box.box.lines.any { it.endsWith("-") } }

    /** @param aside Whether the rows run from left to right as columns. */
    private fun place(width: Float, type: Lettering, aside: Boolean): Layout {
        val rows = ranks.rows
        val n = stages.size
        val words = bonds.map { it.label?.let { label -> type.wrap(label.at(start), SMALL, false, if (aside) 76f * type.scale else 104f * type.scale, 3) }.orEmpty() }
        val gap = 14f
        val x = FloatArray(ranks.count)
        val y = FloatArray(ranks.count)
        val boxes: List<Boxed>
        val height: Float
        if (aside) {
            val between = maxOf(34f, words.maxOfOrNull { lines -> lines.maxOfOrNull { type.width(it, SMALL) } ?: 0f }?.plus(16) ?: 0f)
            val room = (width - between * (rows.size - 1)) / rows.size
            boxes = stages.map { boxed(it, start, type, maxOf(room, 60f)) }
            height = rows.maxOf { row -> row.sumOf { (if (it < n) boxes[it].height else 8f).toDouble() + gap }.toFloat() - gap }
            val spare = width - rows.sumOf { row -> row.maxOf { if (it < n) boxes[it].width else 0f }.toDouble() }.toFloat()
            val space = if (rows.size < 2) 0f else minOf(spare / (rows.size - 1), 110f)
            var left = (width - (width - spare) - space * (rows.size - 1)) / 2
            for (row in rows) {
                val wide = row.maxOf { if (it < n) boxes[it].width else 0f }
                val heights = row.map { if (it < n) boxes[it].height else 8f }
                val total = heights.sum() + gap * (row.size - 1)
                val open = if (row.size > 1) minOf(gap + 22, gap + (height - total) / (row.size - 1)) else gap
                var at = (height - heights.sum() - open * (row.size - 1)) / 2
                row.forEachIndexed { i, node -> x[node] = left + wide / 2; y[node] = at + heights[i] / 2; at += heights[i] + open }
                left += wide + space
            }
            relax(rows, y, { if (it < n) boxes[it].height else 8f }, 0f, height, gap)
        } else {
            boxes = stages.indices.map { i ->
                val row = rows.first { i in it }
                val real = row.count { it < n }
                boxed(stages[i], start, type, minOf(200f * type.scale, (width - gap * (row.size - 1) - 10f * (row.size - real)) / maxOf(1, real)))
            }
            fun wide(node: Int) = if (node < n) boxes[node].width else 10f
            var top = 0f
            rows.forEachIndexed { r, row ->
                val high = row.maxOf { if (it < n) boxes[it].height else 0f }
                val total = row.sumOf { wide(it).toDouble() }.toFloat()
                val open = minOf(40f, (width - total) / row.size)
                var left = (width - total - open * (row.size - 1)) / 2
                for (node in row) { x[node] = left + wide(node) / 2; y[node] = top + high / 2; left += wide(node) + open }
                val named = ranks.chains.withIndex().filter { (i, chain) -> words[i].isNotEmpty() && chain.zipWithNext().any { (a, _) -> a in row } }.maxOfOrNull { words[it.index].size } ?: 0
                top += high + if (r == rows.size - 1) 0f else maxOf(38f, named * type.high(SMALL) + 30f)
            }
            height = top
            relax(rows, x, ::wide, 0f, width, gap)
        }
        val routes = bonds.mapIndexed { i, bond -> route(i, bond, x, y, boxes, words[i], aside, width) }
        return Layout(stages.indices.map { Spotted(boxes[it], x[it], y[it]) }, routes, width, height, type.scale)
    }

    /** Pulls every box towards the middle of what it is joined to, and keeps the boxes of a row apart. */
    private fun relax(rows: List<List<Int>>, at: FloatArray, size: (Int) -> Float, from: Float, to: Float, gap: Float) {
        val near = Array(at.size) { ArrayList<Int>() }
        for (chain in ranks.chains) for ((a, b) in chain.zipWithNext()) { near[a] += b; near[b] += a }
        repeat(10) { round ->
            for (row in if (round % 2 == 0) rows else rows.asReversed()) {
                val want = row.map { node -> if (near[node].isEmpty()) at[node] else (near[node].map { at[it] }.average().toFloat() + at[node]) / 2 }
                // Spread around where they want to be, without pushing everything to one side.
                val placed = settle(row.map(size), want, from, to, gap)
                val shift = (want.average() - placed.average()).toFloat()
                val room = shift.coerceIn(from - (placed.first() - size(row.first()) / 2), to - (placed.last() + size(row.last()) / 2))
                row.forEachIndexed { i, node -> at[node] = placed[i] + if (placed.first() - size(row.first()) / 2 + room >= from - 0.1f) room else 0f }
            }
        }
    }

    private fun route(i: Int, bond: Bond, x: FloatArray, y: FloatArray, boxes: List<Boxed>, label: List<String>, aside: Boolean, width: Float): Route {
        val chain = if (ranks.turned[i]) ranks.chains[i].reversed() else ranks.chains[i]
        val a = chain.first()
        val b = chain.last()
        if (a == b) {
            // An arrow back to the same box, over its corner.
            val cx = (x[a] + boxes[a].width / 2 - 6).coerceAtMost(width - 16)
            val cy = y[a] - boxes[a].height / 2 - 2
            return Route(bond, arc(cx, cy, 13f, 13f, PI, -PI / 3), label, cx, cy - 26)
        }
        val corners = chain.map { x[it] to y[it] }
        val from = edge(corners[0], corners[1], boxes[a], aside, 4f)
        val to = edge(corners[corners.size - 1], corners[corners.size - 2], boxes[b], aside, 6f)
        val path = listOf(from) + corners.subList(1, corners.size - 1) + to
        val points = ArrayList<Float>()
        for ((p, q) in path.zipWithNext()) {
            // An S between two rows, so that arrows leave and arrive straight.
            val steps = if (abs(if (aside) p.second - q.second else p.first - q.first) < 3) 1 else 14
            for (k in (if (points.isEmpty()) 0 else 1)..steps) {
                val part = k / steps.toFloat()
                val ease = part * part * (3 - 2 * part)
                points += p.first + (q.first - p.first) * if (aside) part else ease
                points += p.second + (q.second - p.second) * if (aside) ease else part
            }
        }
        val all = points.toFloatArray()
        val middle = all.size / 4 * 2
        val (mx, my) = if (all.size == 4) (all[0] + all[2]) / 2 to (all[1] + all[3]) / 2 else all[middle] to all[middle + 1]
        return Route(bond, all, label, mx, my)
    }

    private fun edge(from: Pair<Float, Float>, towards: Pair<Float, Float>, box: Boxed, aside: Boolean, gap: Float): Pair<Float, Float> =
        if (aside) {
            val sign = if (towards.first > from.first) 1 else -1
            from.first + sign * (box.width / 2 + gap) to from.second
        } else {
            val sign = if (towards.second > from.second) 1 else -1
            // Arrows to far sides leave from nearer to that side.
            val lean = (towards.first - from.first).coerceIn(-(box.width / 2 - 16).coerceAtLeast(0f), (box.width / 2 - 16).coerceAtLeast(0f)) * 0.5f
            from.first + lean to from.second + sign * (box.height / 2 + gap)
        }

    override fun height(width: Float, type: Lettering) = layout(width, type).height

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val layout = layout(sheet.width, sheet.type)
        val type = sheet.type
        val y = top + (height - layout.height) / 2
        val chosen = stages.firstOrNull { sheet.chose(it.part, it.item) }
        for (route in layout.routes) {
            val points = FloatArray(route.points.size) { i -> route.points[i] + if (i % 2 == 1) y else 0f }
            val near = chosen == null || route.bond.from == chosen.item || route.bond.to == chosen.item
            sheet.stroke(route.bond.part, Ink.Line, points, 3f, arrow = true, alpha = if (near) 1f else 0.25f)
            if (route.bond.both) sheet.stroke(route.bond.part, Ink.Line, floatArrayOf(points[2], points[3], points[0], points[1]), 3f, arrow = true, alpha = if (near) 1f else 0.25f)
        }
        for (route in layout.routes) if (route.label.isNotEmpty()) {
            val wide = route.label.maxOf { type.width(it, SMALL) }
            val high = route.label.size * type.high(SMALL)
            val x = route.x.coerceIn(wide / 2 + 4, maxOf(wide / 2 + 4, sheet.width - wide / 2 - 4))
            sheet.box(route.bond.part, Ink.Ground, Rect.around(x, y + route.y, wide + 10, high + 2), 4f)
            sheet.lines(route.bond.part, Ink.Quiet, x, y + route.y, route.label, SMALL)
        }
        for (one in layout.boxes) {
            val stage = one.box.stage
            val near = chosen == null || chosen === stage || bonds.any { it.from == chosen.item && it.to == stage.item || it.to == chosen.item && it.from == stage.item }
            drawBox(sheet, one.box, one.x, y + one.y, if (chosen == null || chosen === stage) 1f else if (near) 0.55f else 0.25f)
        }
        if (chosen != null) sheet.readout = about(chosen, sheet.slots)
    }

    private fun about(stage: Stage, slots: DoubleArray): String {
        val name = stage.text.at(slots)
        val out = bonds.filter { it.from == stage.item }.map { verb(it, slots) + " " + stages[it.to].text.at(slots) }
        val back = bonds.filter { it.to == stage.item && it.from != stage.item }.map { stages[it.from].text.at(slots) }
        return when {
            out.isNotEmpty() -> "$name ${listed(out)}."
            back.isNotEmpty() -> "$name comes from ${listed(back.distinct())}."
            else -> "$name."
        }
    }

    private fun verb(bond: Bond, slots: DoubleArray) = bond.label?.at(slots)?.ifBlank { null } ?: "leads to"

    override fun describe(slots: DoubleArray) = "A diagram of ${stages.size} boxes. " + bonds.joinToString(" ") { "${stages[it.from].text.at(slots)} ${verb(it, slots)} ${stages[it.to].text.at(slots)}." }
}
