package dev.jarvis.astra63.core.visual

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** A box with words, in a step, a ring or a free diagram. */
internal class Stage(val part: Int, val item: Int, val text: Wording, val more: Wording?, val ink: Ink?)

private const val PAD_X = 14f
private const val PAD_Y = 10f
private const val ROUND = 14f

/** The words of a box, broken to fit it. [broken] is whether a word had to be cut. */
private class Boxed(val stage: Stage, val lines: List<String>, val size: Float, val width: Float, val height: Float, val broken: Boolean)

private fun boxed(stage: Stage, slots: DoubleArray, type: Lettering, room: Float, size: Float = NORMAL): Boxed {
    val text = stage.text.at(slots)
    val lines = type.wrap(text, size, true, maxOf(24f, room - 2 * PAD_X), 5)
    return Boxed(stage, lines, size, lines.maxOf { type.width(it, size, true) } + 2 * PAD_X, lines.size * type.high(size) + 2 * PAD_Y, lines.any { type.isBroken(it, text) })
}

/** Sizes to try for the words in boxes, so that large text does not cut words in two. */
private val SIZES = listOf(NORMAL, 13f, 11.5f, 10f)

private fun drawBox(sheet: Sheet, box: Boxed, x: Float, y: Float, alpha: Float) {
    val at = Rect.around(x, y, box.width, box.height)
    val part = box.stage.part
    val ink = box.stage.ink ?: Ink.Line
    // A quiet surface carries the words, and the chosen one is filled, so that a finger has something to turn over.
    val chosen = sheet.chose(part, box.stage.item)
    val corners = floatArrayOf(at.left, at.top, at.right, at.top, at.right, at.bottom, at.left, at.bottom)
    // The line behind a box must not show through it.
    sheet.add(Fill(part, Ink.Ground, corners, ROUND))
    sheet.add(Fill(part, ink, corners, ROUND, if (chosen) 1f else alpha * if (box.stage.ink == null || ink == Ink.Line) 0.13f else 0.3f))
    sheet.lines(part, if (chosen) readable(Ink.Ground, ink) else Ink.Line, x, y, box.lines, box.size, bold = true, alpha = if (alpha < 1) 0.6f else 1f)
    sheet.spot(part, box.stage.item, at)
}

/** Things that happen one after another: across when they fit, otherwise down one line. */
internal class Steps(private val stages: List<Stage>, private val start: DoubleArray, private val round: Boolean = false) : Block() {
    private fun across(width: Float, type: Lettering): List<Boxed>? {
        if (round || stages.size > 5 || stages.any { it.more != null }) return null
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
                if (i > 0) sheet.stroke(part, Ink.Line, floatArrayOf(x - space + 5, y, x - 5, y), LINK_LINE, arrow = true)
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
        sheet.stroke(part, Ink.Line, floatArrayOf(dot, middles.first(), dot, middles.last()), LINK_LINE)
        if (round) {
            // The way back to the first one, in the margin.
            val out = 9f - sheet.bleed
            val corner = minOf(10f, dot - out)
            val points = ArrayList<Float>()
            for (k in 0..6) { val a = PI / 2 * k / 6; points += out + corner * (1 - sin(a)).toFloat(); points += middles.last() - corner * (1 - cos(a)).toFloat() }
            val back = listOf(dot, middles.last()) + points + points.chunked(2).reversed().flatMap { (x, y) -> listOf(x, middles.first() + middles.last() - y) } + listOf(1f, middles.first())
            sheet.stroke(part, Ink.Line, back.toFloatArray(), LINK_LINE, arrow = true)
        }
        y = top
        rows.forEachIndexed { i, row ->
            val strong = sheet.strength(part, row.stage.item)
            val ink = row.stage.ink ?: Ink.Line
            val chosen = sheet.chose(part, row.stage.item)
            sheet.disc(part, Ink.Ground, dot, middles[i], dot + 3)
            sheet.add(Disc(part, ink, dot, middles[i], dot, alpha = if (chosen) 1f else strong * if (ink == Ink.Line) 0.16f else 0.34f))
            sheet.words(part, if (chosen) readable(Ink.Ground, ink) else Ink.Line, dot, middles[i], "${i + 1}", if (rows.size > 9) SMALL else NORMAL, bold = true)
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
    private inner class Ring(val boxes: List<Boxed>, val rx: Float, val ry: Float, val width: Float, val height: Float) {
        fun x(i: Int) = width / 2 + rx * sin(2 * PI * i / boxes.size).toFloat()
        fun y(i: Int) = -ry * cos(2 * PI * i / boxes.size).toFloat()

        /** Whether two boxes touch, or two neighbours leave no room for the arrow between them. */
        fun overlaps(): Boolean {
            val n = boxes.size
            for (i in 0 until n) for (j in i + 1 until n) {
                if (Rect.around(x(i), y(i), boxes[i].width, boxes[i].height).grown(8f).meets(Rect.around(x(j), y(j), boxes[j].width, boxes[j].height).grown(8f))) return true
            }
            return n > 1 && (0 until n).any { i -> length(between(this, i, (i + 1) % n, 0f)) < 32 }
        }
    }
    /** The part of the ring that shows between two boxes, with an arrow at its end. */
    private fun between(ring: Ring, i: Int, j: Int, y: Float): FloatArray {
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
        return points.toFloatArray()
    }

    private fun length(points: FloatArray): Float {
        var all = 0f
        for (i in 0 until points.size / 2 - 1) all += hypot(points[2 * i + 2] - points[2 * i], points[2 * i + 3] - points[2 * i + 1])
        return all
    }

    @Volatile private var ring: Pair<Float, Ring>? = null

    private fun ring(width: Float, type: Lettering): Ring {
        ring?.let { if (it.first == type.scale && it.second.width == width) return it.second }
        var best: Ring? = null
        for (size in SIZES) {
            val now = ring(width, type, size)
            if (best == null || best.boxes.count { it.broken } >= now.boxes.count { it.broken } && best.boxes.any { it.broken }) best = now
            if (now.boxes.none { it.broken } && now.height < 1.5f * width + 40 * maxOf(0, stages.size - 5)) { best = now; break }
        }
        return best!!.also { ring = type.scale to it }
    }

    private fun ring(width: Float, type: Lettering, size: Float): Ring {
        val n = stages.size
        var room = minOf(width * if (n <= 3 || type.scale > 1.3f) 0.45f else 0.37f, 190f * maxOf(1f, type.scale))
        var found: Ring
        while (true) {
            val boxes = stages.map { boxed(it, start, type, room, size) }
            val side = boxes.withIndex().filter { (i, _) -> i != 0 && i * 2 != n }.maxOfOrNull { it.value.width } ?: 0f
            val rx = ((width - side) / 2 - 1).coerceIn(30f, 190f)
            var ry = rx * 0.92f
            fun touching() = Ring(boxes, rx, ry, width, 0f).overlaps()
            while (touching() && ry < rx * (if (room > 110 * type.scale) 1.25f else 3.2f) + if (room > 110 * type.scale) 0f else 60 * n * type.scale) ry += 6
            val high = boxes.indices.maxOf { ry * abs(cos(2 * PI * it / n)).toFloat() + boxes[it].height / 2 }
            found = Ring(boxes, rx, ry, width, 2 * high)
            if (!touching() || room < 60) break
            room *= 0.85f
        }
        return found
    }

    /** For text that is too large for a ring. */
    private val down = Steps(stages, start, round = true)
    private fun fits(ring: Ring) = ring.boxes.none { it.broken } && ring.height < 2.1f * ring.width + 60 && !ring.overlaps()

    override fun height(width: Float, type: Lettering) = ring(width, type).let { if (fits(it)) it.height else down.height(width, type) }

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val ring = ring(sheet.width, sheet.type)
        if (!fits(ring)) return down.draw(sheet, top, height)
        val n = stages.size
        val part = stages[0].part
        // Boxes above and below the middle are not the same height, so centre what is drawn.
        val high = stages.indices.minOf { ring.y(it) - ring.boxes[it].height / 2 }
        val low = stages.indices.maxOf { ring.y(it) + ring.boxes[it].height / 2 }
        val y = top + (height - (low - high)) / 2 - high
        for (i in 0 until n) if (n > 1) sheet.stroke(part, Ink.Line, between(ring, i, (i + 1) % n, y), LINK_LINE, arrow = true)
        for (i in 0 until n) {
            val stage = stages[i]
            drawBox(sheet, ring.boxes[i], ring.x(i), y + ring.y(i), sheet.strength(part, stage.item))
            if (sheet.chose(part, stage.item)) sheet.readout = sentence(stage, sheet.slots) + " Next comes ${stages[(i + 1) % n].text.at(sheet.slots)}."
        }
    }

    override fun describe(slots: DoubleArray) = "A cycle of ${stages.size} stages. " + stages.joinToString(", then ") { sentence(it, slots).trimEnd('.') } + ", and round again."
}

/** One arrow of a free diagram. */
internal class Bond(val part: Int, val from: Int, val to: Int, val label: Wording?, val both: Boolean)

/** Boxes joined by arrows, in rows that follow the arrows. */
internal class Diagram(private val stages: List<Stage>, private val bonds: List<Bond>, private val start: DoubleArray) : Block() {
    private class Spotted(val box: Boxed, val x: Float, val y: Float)
    private class Route(val bond: Bond, val points: FloatArray, val label: List<String>, var x: Float, var y: Float)
    private class Layout(val boxes: List<Spotted>, val routes: List<Route>, val width: Float, val height: Float, val scale: Float, val listed: Boolean = false)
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
        // A few long rows are often better on their side.
        val wide = ranks.rows.maxOf { row -> row.count { it < stages.size } }
        var best: Layout? = null
        for (size in SIZES) {
            val down = place(width, type, false, size)
            val aside = if (wide > 2 && ranks.rows.size <= 4 && (crowded(down, width) || wide > 3)) place(width, type, true, size) else null
            val now = if (aside != null && !(crowded(aside, width) && !crowded(down, width))) aside else down
            if (best == null || crowded(best, width)) best = now
            if (!crowded(now, width)) break
        }
        if (crowded(best!!, width)) best = Layout(emptyList(), emptyList(), width, listed(null, 0f, width, type), type.scale, listed = true)
        return best.also { layout = it }
    }

    private fun crowded(layout: Layout, width: Float) = layout.boxes.any { box -> box.x - box.box.width / 2 < -1 || box.x + box.box.width / 2 > width + 1 } ||
        layout.boxes.any { it.box.broken }

    /** @param aside Whether the rows run from left to right as columns. */
    private fun place(width: Float, type: Lettering, aside: Boolean, size: Float): Layout {
        val rows = ranks.rows
        val n = stages.size
        val words = bonds.map { it.label?.let { label -> type.wrap(label.at(start), SMALL, false, if (aside) 76f * type.scale else minOf(104f * type.scale, width / 3 - 8), 3) }.orEmpty() }
        val gap = 14f
        // Arrows spread out at the end where they do not share a box, so that is where there is room for their words.
        val leaving = IntArray(ranks.count)
        val coming = IntArray(ranks.count)
        for (chain in ranks.chains) if (chain.size > 1) { leaving[chain.first()]++; coming[chain.last()]++ }
        val ends = ranks.chains.map { chain -> if (chain.size < 2) 0 else if (coming[chain.last()] > 1 && leaving[chain.first()] == 1) -1 else if (leaving[chain.first()] > 1 && coming[chain.last()] == 1) 1 else 0 }
        val besides = FloatArray(ranks.count)
        ranks.chains.forEachIndexed { i, chain ->
            val node = if (ends[i] < 0) chain.first() else if (ends[i] > 0) chain.last() else return@forEachIndexed
            if (words[i].isNotEmpty()) besides[node] = maxOf(besides[node], words[i].maxOf { type.width(it, SMALL) } + 6)
        }
        val x = FloatArray(ranks.count)
        val y = FloatArray(ranks.count)
        val boxes: List<Boxed>
        val height: Float
        if (aside) {
            val between = maxOf(34f, words.maxOfOrNull { lines -> lines.maxOfOrNull { type.width(it, SMALL) } ?: 0f }?.plus(16) ?: 0f)
            val room = (width - between * (rows.size - 1)) / rows.size
            boxes = stages.map { boxed(it, start, type, maxOf(room, 60f), size) }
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
                val box = boxed(stages[i], start, type, minOf(200f * type.scale, (width - gap * (row.size - 1) - 10f * (row.size - real)) / maxOf(1, real)), size)
                // A box that many arrows meet is wide enough for them.
                Boxed(box.stage, box.lines, size, maxOf(box.width, 26f * maxOf(leaving[i], coming[i]).coerceAtMost(6) + 10), box.height, box.broken)
            }
            fun wide(node: Int) = if (node < n) maxOf(boxes[node].width, besides[node]) else 10f
            var top = 0f
            rows.forEachIndexed { r, row ->
                val high = row.maxOf { if (it < n) boxes[it].height else 0f }
                val total = row.sumOf { wide(it).toDouble() }.toFloat()
                val open = minOf(40f, (width - total) / row.size)
                var left = (width - total - open * (row.size - 1)) / 2
                for (node in row) { x[node] = left + wide(node) / 2; y[node] = top + high / 2; left += wide(node) + open }
                val named = ranks.chains.withIndex().filter { (i, chain) -> words[i].isNotEmpty() && chain.zipWithNext().any { (a, _) -> a in row } }.maxOfOrNull { words[it.index].size } ?: 0
                top += high + if (r == rows.size - 1) 0f else if (named == 0) 40f else named * type.high(SMALL) + 56f
            }
            height = top
            relax(rows, x, ::wide, 0f, width, gap)
        }
        // Arrows that share a side of a box each get their own place on it, in the order that keeps them from crossing.
        val out = FloatArray(bonds.size)
        val into = FloatArray(bonds.size)
        val across = if (aside) y else x
        for (node in 0 until n) for (first in listOf(true, false)) {
            val here = ranks.chains.indices.filter { i -> ranks.chains[i].let { it.size > 1 && (if (first) it.first() else it.last()) == node } }
                .sortedBy { i -> ranks.chains[i].let { across[if (first) it[1] else it[it.size - 2]] } }
            val room = (if (aside) boxes[node].height - 18 else boxes[node].width - 34).coerceAtLeast(0f)
            val open = if (here.size < 2) 0f else minOf(if (aside) 9f else 40f, room / (here.size - 1))
            here.forEachIndexed { at, i -> (if (first) out else into)[i] = (at - (here.size - 1) / 2f) * open }
        }
        val routes = bonds.mapIndexed { i, bond -> route(i, bond, x, y, boxes, words[i], aside, width, ends[i], type, out[i], into[i]) }
        settleWords(routes, stages.indices.map { Rect.around(x[it], y[it], boxes[it].width, boxes[it].height) }, type, width)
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
                val least = from - (placed.first() - size(row.first()) / 2)
                val most = to - (placed.last() + size(row.last()) / 2)
                row.forEachIndexed { i, node -> at[node] = placed[i] + if (least <= most) shift.coerceIn(least, most) else 0f }
            }
        }
    }

    /** Moves words along their arrows until they keep clear of the boxes and of each other. */
    private fun settleWords(routes: List<Route>, boxes: List<Rect>, type: Lettering, width: Float) {
        val taken = ArrayList<Rect>()
        for (route in routes) if (route.label.isNotEmpty()) {
            val wide = route.label.maxOf { type.width(it, SMALL) }
            val high = route.label.size * type.high(SMALL)
            fun at(x: Float, y: Float) = Rect.around(x.coerceIn(wide / 2, maxOf(wide / 2, width - wide / 2)), y, wide, high)
            val others = routes.filter { it !== route }
            fun cost(rect: Rect) = others.sumOf { other -> (0 until other.points.size / 2).count { rect.holds(other.points[2 * it], other.points[2 * it + 1]) } * 25.0 } + taken.sumOf { rect.overlap(it.grown(3f)).toDouble() } + boxes.sumOf { rect.overlap(it.grown(2f)).toDouble() }
            var least = cost(at(route.x, route.y))
            if (least > 0) for (share in listOf(0.5f, 0.4f, 0.6f, 0.3f, 0.7f, 0.2f, 0.8f, 0.12f, 0.88f)) {
                val k = ((route.points.size / 2 - 1) * share).toInt()
                val now = cost(at(route.points[2 * k], route.points[2 * k + 1]))
                if (now < least - 1) { least = now; route.x = route.points[2 * k]; route.y = route.points[2 * k + 1] }
            }
            taken += at(route.x, route.y)
        }
    }

    private fun route(i: Int, bond: Bond, x: FloatArray, y: FloatArray, boxes: List<Boxed>, label: List<String>, aside: Boolean, width: Float, end: Int, type: Lettering, out: Float, into: Float): Route {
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
        val side = if (ranks.turned[i]) -end else end
        val room = if (label.isEmpty()) 0f else if (aside) label.maxOf { type.width(it, SMALL) } / 2 + 8 else label.size * type.high(SMALL) / 2 + 6
        val from = edge(corners[0], corners[1], boxes[a], aside, 4f, if (ranks.turned[i]) into else out)
        val to = edge(corners[corners.size - 1], corners[corners.size - 2], boxes[b], aside, 6f, if (ranks.turned[i]) out else into)
        // An arrow with words is straight where they are.
        val path = ArrayList<Pair<Float, Float>>()
        path += from
        if (side < 0 && room > 0 && !aside) path += from.first to from.second + (if (to.second > from.second) 2 else -2) * room
        path += corners.subList(1, corners.size - 1)
        if (side > 0 && room > 0 && !aside) path += to.first to to.second - (if (to.second > from.second) 1 else -1) * (2 * room + 12)
        path += to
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
        // Where along the arrow its words go: next to the end where it is on its own, or in the middle.
        val long = if (aside) abs(all[all.size - 2] - all[0]) else abs(all[all.size - 1] - all[1])
        if (side != 0 && !aside && label.isNotEmpty()) {
            val down = if (to.second > from.second) 1 else -1
            return if (side < 0) Route(bond, all, label, from.first, from.second + down * room) else Route(bond, all, label, to.first, to.second - down * (room + 12))
        }
        val part = if (side == 0 || long < 1) 0.5f else if (side < 0) minOf(0.5f, room / long) else maxOf(0.5f, 1 - (room + 10) / long)
        val at = part * (all.size / 2 - 1)
        val k = at.toInt().coerceIn(0, all.size / 2 - 2)
        return Route(bond, all, label, all[2 * k] + (all[2 * k + 2] - all[2 * k]) * (at - k), all[2 * k + 1] + (all[2 * k + 3] - all[2 * k + 1]) * (at - k))
    }

    private fun edge(from: Pair<Float, Float>, towards: Pair<Float, Float>, box: Boxed, aside: Boolean, gap: Float, along: Float): Pair<Float, Float> =
        if (aside) {
            val sign = if (towards.first > from.first) 1 else -1
            from.first + sign * (box.width / 2 + gap) to from.second + along
        } else {
            val sign = if (towards.second > from.second) 1 else -1
            from.first + along to from.second + sign * (box.height / 2 + gap)
        }

    override fun height(width: Float, type: Lettering) = layout(width, type).height

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val layout = layout(sheet.width, sheet.type)
        val type = sheet.type
        val y = top + (height - layout.height) / 2
        val chosen = stages.firstOrNull { sheet.chose(it.part, it.item) }
        if (layout.listed) {
            listed(sheet, y, sheet.width, type)
            if (chosen != null) sheet.readout = about(chosen, sheet.slots)
            return
        }
        for (route in layout.routes) {
            val points = FloatArray(route.points.size) { i -> route.points[i] + if (i % 2 == 1) y else 0f }
            val near = chosen == null || route.bond.from == chosen.item || route.bond.to == chosen.item
            sheet.stroke(route.bond.part, Ink.Line, points, LINK_LINE, arrow = true, alpha = if (near) 1f else 0.25f)
            if (route.bond.both) sheet.stroke(route.bond.part, Ink.Line, floatArrayOf(points[2], points[3], points[0], points[1]), LINK_LINE, arrow = true, alpha = if (near) 1f else 0.25f)
        }
        val named = layout.routes.filter { it.label.isNotEmpty() }
        for (words in listOf(false, true)) for (route in named) {
            val wide = route.label.maxOf { type.width(it, SMALL) }
            val x = route.x.coerceIn(wide / 2, maxOf(wide / 2, sheet.width - wide / 2))
            if (words) sheet.lines(route.bond.part, Ink.Quiet, x, y + route.y, route.label, SMALL)
            else sheet.box(route.bond.part, Ink.Ground, Rect.around(x, y + route.y, wide + 8, route.label.size * type.high(SMALL) + 2), 4f)
        }
        for (one in layout.boxes) {
            val stage = one.box.stage
            val near = chosen == null || chosen === stage || bonds.any { it.from == chosen.item && it.to == stage.item || it.to == chosen.item && it.from == stage.item }
            drawBox(sheet, one.box, one.x, y + one.y, if (chosen == null || chosen === stage) 1f else if (near) 0.55f else 0.25f)
        }
        if (chosen != null) sheet.readout = about(chosen, sheet.slots)
    }

    /** Every box with what it leads to under it, for text too large for a diagram. Returns the height. */
    private fun listed(sheet: Sheet?, top: Float, width: Float, type: Lettering): Float {
        val slots = sheet?.slots ?: start
        var y = top
        for (stage in stages) {
            val leads = bonds.filter { it.from == stage.item }
            if (leads.isEmpty()) continue
            val strong = sheet?.strength(stage.part, stage.item) ?: 1f
            val from = y
            val name = type.wrap(stage.text.at(slots), LARGE, true, width, 3)
            sheet?.lines(stage.part, readable(stage.ink ?: Ink.Line), 0f, y + name.size * type.high(LARGE) / 2, name, LARGE, align = -1, bold = true, alpha = strong)
            y += name.size * type.high(LARGE) + 2
            for (bond in leads) {
                val words = type.wrap(target(bond, slots), NORMAL, false, width - 34, 4)
                val high = words.size * type.high(NORMAL)
                val middle = y + type.high(NORMAL) / 2
                sheet?.stroke(bond.part, Ink.Line, floatArrayOf(4f, y + 2, 4f, middle, 24f, middle), LINK_LINE, arrow = true, alpha = strong)
                sheet?.lines(bond.part, Ink.Line, 34f, y + high / 2, words, NORMAL, align = -1, alpha = strong)
                y += high + 4
            }
            sheet?.spot(stage.part, stage.item, Rect(0f, from, width, y))
            y += 14
        }
        return y - top - 14
    }

    private fun about(stage: Stage, slots: DoubleArray): String {
        val name = stage.text.at(slots)
        val out = bonds.filter { it.from == stage.item }.map { target(it, slots) }
        val back = bonds.filter { it.to == stage.item && it.from != stage.item }.map { stages[it.from].text.at(slots) }
        return when {
            out.isNotEmpty() -> "$name leads to ${listed(out)}."
            back.isNotEmpty() -> "$name comes from ${listed(back.distinct())}."
            else -> "$name."
        }
    }

    /** Sea (heats) */
    private fun target(bond: Bond, slots: DoubleArray) = stages[bond.to].text.at(slots) + (bond.label?.at(slots)?.ifBlank { null }?.let { " ($it)" } ?: "")

    override fun describe(slots: DoubleArray) = "A diagram of ${stages.size} boxes. " + bonds.joinToString(" ") { "${stages[it.from].text.at(slots)} leads to ${target(it, slots)}." }
}
