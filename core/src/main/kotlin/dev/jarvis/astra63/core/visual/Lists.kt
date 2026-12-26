package dev.jarvis.astra63.core.visual

/** Events down one line, further apart when more time lies between them. */
internal class Timeline(private val part: Int, private val events: List<Event>, private val texts: List<Wording>, private val start: () -> DoubleArray) : Block() {
    private val dot = 7f
    private val left = 32f

    private class Row(val time: List<String>, val text: List<String>, val height: Float)

    private fun rows(slots: DoubleArray, width: Float, type: Lettering) = events.mapIndexed { i, event ->
        val room = width - left
        val time = if (event.time.isEmpty()) emptyList() else type.wrap(event.time, LARGE, true, room, 2)
        val text = type.wrap(texts[i].at(slots), NORMAL + 1, false, room, 6)
        Row(time, text, time.size * type.high(LARGE) + text.size * type.high(NORMAL + 1))
    }

    /** Space after each event: more after a long time, but never a hole in the page. */
    private val gaps: List<Float> by lazy {
        val spans = events.zipWithNext { a, b -> if (a.at == null || b.at == null) 0.0 else maxOf(0.0, b.at - a.at) }
        val shortest = spans.minOrNull() ?: 0.0
        val longest = maxOf(spans.maxOrNull() ?: 0.0, 1e-9)
        spans.map { 18f + 34f * Math.sqrt((it - shortest) / longest).toFloat() }
    }

    override fun height(width: Float, type: Lettering) = rows(start(), width, type).sumOf { it.height.toDouble() }.toFloat() + gaps.sum()

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val type = sheet.type
        val rows = rows(sheet.slots, sheet.width, type)
        val first = type.high(LARGE) / 2
        var y = top
        val tops = rows.mapIndexed { i, row -> y.also { y += row.height + gaps.getOrElse(i) { 0f } } }
        sheet.stroke(part, Ink.Line, floatArrayOf(dot + 2, tops.first() + first, dot + 2, tops.last() + first), LINK_LINE)
        rows.forEachIndexed { i, row ->
            val strong = sheet.strength(part, i)
            val ink = events[i].ink ?: Ink.Line
            sheet.disc(part, Ink.Ground, dot + 2, tops[i] + first, dot + 6)
            sheet.disc(part, ink, dot + 2, tops[i] + first, if (sheet.chose(part, i)) dot + 2 else dot)
            val high = row.time.size * type.high(LARGE)
            sheet.lines(part, readable(ink), left, tops[i] + high / 2, row.time, LARGE, align = -1, bold = true, alpha = if (strong < 1) 0.5f else 1f)
            sheet.lines(part, Ink.Line, left, tops[i] + high + row.text.size * type.high(NORMAL + 1) / 2, row.text, NORMAL + 1, align = -1, alpha = if (strong < 1) 0.45f else 1f)
            sheet.spot(part, i, Rect(0f, tops[i] - 6, sheet.width, tops[i] + row.height + 6))
            if (sheet.chose(part, i)) sheet.readout = said(i, sheet.slots)
        }
    }

    private fun said(i: Int, slots: DoubleArray) = (if (events[i].time.isEmpty()) "" else events[i].time + ": ") + texts[i].at(slots).trimEnd('.') + "."

    override fun describe(slots: DoubleArray) = "A timeline. " + events.indices.joinToString(" ") { said(it, slots) }
}

/** Things side by side, with what is compared above each pair, so that long words have room. */
internal class Comparison(private val part: Int, private val columns: List<String>, private val rows: List<Row>, private val start: () -> DoubleArray) : Block() {
    class Row(val part: Int, val name: Wording, val cells: List<Wording>)

    private class Laid(val row: Row, val name: List<String>, val cells: List<List<String>>, val height: Float)

    private val size = if (columns.size > 2) NORMAL else LARGE
    private val head = if (columns.size > 3) NORMAL else if (columns.size > 2) LARGE else 20f
    private fun wide(width: Float) = (width - 18f * (columns.size - 1)) / columns.size

    private fun head(width: Float, type: Lettering) = columns.map { type.wrap(it, head, true, wide(width), 3) }

    private fun laid(slots: DoubleArray, width: Float, type: Lettering) = rows.map { row ->
        val name = row.name.at(slots).let { if (it.isBlank()) emptyList() else type.wrap(it, SMALL, false, width, 2) }
        val cells = columns.indices.map { i -> type.wrap(row.cells.getOrNull(i)?.at(slots).orEmpty().ifBlank { "–" }, size, false, wide(width), 6) }
        Laid(row, name, cells, name.size * type.high(SMALL) + cells.maxOf { it.size } * type.high(size) + 24)
    }

    override fun height(width: Float, type: Lettering) =
        head(width, type).maxOf { it.size } * type.high(head) + 12 + laid(start(), width, type).sumOf { it.height.toDouble() }.toFloat()

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val type = sheet.type
        val wide = wide(sheet.width)
        fun x(i: Int) = i * (wide + 18f)
        val heads = head(sheet.width, type)
        val tall = heads.maxOf { it.size } * type.high(head)
        heads.forEachIndexed { i, lines -> sheet.lines(part, Ink.Line, x(i), top + tall - lines.size * type.high(head) / 2, lines, head, align = -1, bold = true) }
        var y = top + tall + 12
        for ((i, laid) in laid(sheet.slots, sheet.width, type).withIndex()) {
            val row = laid.row.part
            val strong = if (sheet.chosenItem < 0 || rows.none { it.part == sheet.chosenPart } || sheet.chose(row, i)) 1f else 0.4f
            // One strong line under the heads, as thin ones between the rows.
            sheet.stroke(if (i == 0) part else row, Ink.Line, floatArrayOf(2f, y, sheet.width - 2, y), if (i == 0) LINK_LINE else GRID_LINE, alpha = if (i == 0) 1f else GRID_ALPHA + 0.06f)
            val names = laid.name.size * type.high(SMALL)
            sheet.lines(row, Ink.Quiet, 0f, y + 12 + names / 2, laid.name, SMALL, align = -1, alpha = strong)
            laid.cells.forEachIndexed { c, lines -> sheet.lines(row, Ink.Line, x(c), y + 12 + names + lines.size * type.high(size) / 2, lines, size, align = -1, alpha = strong) }
            sheet.spot(row, i, Rect(0f, y, sheet.width, y + laid.height))
            if (sheet.chose(row, i)) sheet.readout = said(laid.row, sheet.slots)
            y += laid.height
        }
    }

    private fun said(row: Row, slots: DoubleArray): String {
        val name = row.name.at(slots)
        return (if (name.isBlank()) "" else "$name: ") + columns.indices.joinToString(", ") { i -> columns[i].let { if (it.isBlank()) "" else "$it " } + row.cells.getOrNull(i)?.at(slots).orEmpty().ifBlank { "unknown" } } + "."
    }

    override fun describe(slots: DoubleArray) = "${listed(columns.filter { it.isNotBlank() })} side by side. " + rows.joinToString(" ") { said(it, slots) }
}

/** Live numbers, large, with what they are underneath. */
internal class Readouts(private val all: List<One>, private val start: DoubleArray, private val extremes: List<DoubleArray>) : Block() {
    class One(val part: Int, val label: Wording, val value: Formula, val unit: String)

    /** Enough decimal places for the largest value that the sliders allow. */
    private val places = all.map { one ->
        val values = extremes.map { one.value.at(it) }.filter { it.isFinite() }
        val most = values.maxOfOrNull { Math.abs(it) } ?: 1.0
        if (values.all { it == Math.rint(it) } && !one.value.moves) 0 else if (most >= 1000) 0 else if (most >= 10) 1 else 2
    }

    private fun figure(i: Int, slots: DoubleArray): String {
        val value = all[i].value.at(slots)
        val size = Math.abs(value)
        // A number much smaller than usual keeps two figures that say something.
        val exact = size > 0 && size < 0.5 * Math.pow(10.0, -places[i].toDouble()) || size >= 1e12
        return if (exact) withUnit(written(value), all[i].unit) else amount(value, places[i], all[i].unit, keep = all[i].value.moves)
    }

    private fun perRow(width: Float, type: Lettering): Int {
        for (n in minOf(3, all.size) downTo 2) {
            val room = width / n - 14
            if (all.indices.all { i -> extremes.all { type.width(figure(i, it), FIGURE, true) <= room } && type.width(all[i].label.at(start), NORMAL) <= room }) return n
        }
        return 1
    }

    private fun high(type: Lettering) = type.high(FIGURE) + type.high(NORMAL)

    override fun height(width: Float, type: Lettering) = ((all.size - 1) / perRow(width, type) + 1).let { it * high(type) + (it - 1) * 14 }

    override fun draw(sheet: Sheet, top: Float, height: Float) {
        val type = sheet.type
        val n = perRow(sheet.width, type)
        all.forEachIndexed { i, one ->
            val x = i % n * sheet.width / n
            val y = top + i / n * (high(type) + 14)
            val text = figure(i, sheet.slots)
            val size = listOf(FIGURE, 20f, LARGE).firstOrNull { type.width(text, it, true) <= sheet.width / n - 8 } ?: SMALL
            sheet.words(one.part, Ink.Line, x, y + type.high(FIGURE) / 2, text, size, align = -1, bold = true)
            sheet.words(one.part, Ink.Quiet, x, y + type.high(FIGURE) + type.high(NORMAL) / 2, type.shorten(one.label.at(sheet.slots), NORMAL, false, sheet.width / n - 8), NORMAL, align = -1)
        }
    }

    override fun describe(slots: DoubleArray) = all.indices.joinToString(" ") { "${all[it].label.at(slots)}: ${figure(it, slots)}." }
}
