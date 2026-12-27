package dev.jarvis.astra63.core.notes

/** Where a line of a list can go, with everything that is under it. */
enum class Move(val words: String) { In("Move in"), Out("Move out"), Up("Move up"), Down("Move down") }

private fun indent(line: String) = line.takeWhile { it == ' ' || it == '\t' }.replace("\t", STEP).length
private fun listed(line: String) = bullet.matches(line) || numbered.matches(line)
private const val STEP = "  "

/** The line after the last one that is under [at]. */
private fun List<String>.endOf(at: Int): Int {
    var end = at + 1
    while (end < size && this[end].isNotBlank() && indent(this[end]) > indent(this[at])) end++
    return end
}

/** The line before [at] on the same level, with nothing further out between them, or null. */
private fun List<String>.before(at: Int): Int? {
    var above = at - 1
    while (above >= 0 && this[above].isNotBlank() && indent(this[above]) > indent(this[at])) above--
    return above.takeIf { it >= 0 && listed(this[it]) && indent(this[it]) == indent(this[at]) }
}

/** Whether the line with the cursor is in a list. */
fun Draft.inList() = listed(text.lines()[text.substring(0, start).count { it == '\n' }])

/** Moves the line with the cursor and all that is under it. What can't go there stays. */
fun Draft.moved(to: Move): Draft {
    val lines = text.lines()
    val at = text.substring(0, start).count { it == '\n' }
    if (!listed(lines[at])) return this
    val end = lines.endOf(at)
    val block = lines.subList(at, end)
    val column = start - lineStart(lines, at)
    fun with(before: List<String>, block: List<String>, after: List<String>, extra: Int = 0): Draft {
        val all = before + block + after
        val cursor = (lineStart(all, before.size) + column + extra).coerceIn(0, all.joinToString("\n").length)
        return Draft(all.joinToString("\n"), cursor)
    }
    val head = lines.subList(0, at)
    val tail = lines.subList(end, lines.size)
    return when (to) {
        // One step under the line above is the furthest that means something.
        Move.In -> if (lines.before(at) == null) this else with(head, block.map { STEP + it.replace("\t", STEP) }, tail, STEP.length)
        Move.Out -> {
            val own = indent(lines[at])
            if (own == 0) return this
            val less = minOf(own, STEP.length)
            // What came after it on the same level belongs to the line above, so it goes below those.
            var rest = 0
            while (rest < tail.size && tail[rest].isNotBlank() && indent(tail[rest]) >= own) rest++
            with(head + tail.subList(0, rest), block.map { it.replace("\t", STEP).drop(less) }, tail.drop(rest), -less)
        }
        Move.Up -> {
            val above = lines.before(at) ?: return this
            with(lines.subList(0, above), block, lines.subList(above, at) + tail)
        }
        Move.Down -> {
            if (end >= lines.size || !listed(lines[end]) || indent(lines[end]) != indent(lines[at])) return this
            val next = lines.endOf(end)
            with(head + lines.subList(end, next), block, lines.subList(next, lines.size))
        }
    }
}

private fun lineStart(lines: List<String>, at: Int) = lines.take(at).sumOf { it.length + 1 }

/** For each thing in a note that can be folded: a line of a list with others under it, or a heading. The value is how many go away. */
fun List<Shape>.foldable(): Map<Int, Int> = buildMap {
    fun depth(shape: Shape) = when (shape) { is Shape.Item -> shape.depth; is Shape.Tick -> shape.depth; else -> null }
    this@foldable.forEachIndexed { index, shape ->
        val rest = this@foldable.subList(index + 1, this@foldable.size)
        val own = depth(shape)
        val under = when {
            own != null -> rest.takeWhile { (depth(it) ?: -1) > own }.size
            shape is Shape.Heading -> rest.takeWhile { it !is Shape.Heading || it.level > shape.level }.size
            else -> 0
        }
        if (under > 0) put(index, under)
    }
}
