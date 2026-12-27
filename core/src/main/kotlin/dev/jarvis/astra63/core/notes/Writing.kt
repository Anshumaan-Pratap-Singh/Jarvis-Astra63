package dev.jarvis.astra63.core.notes

/** A note while it is written, and what is selected in it. Without a selection, [start] and [end] are both the cursor. */
data class Draft(val text: String, val start: Int = text.length, val end: Int = start)

/** The marks that a tap puts in, so that the owner never has to know them. */
enum class Format(val words: String) { Heading("Heading"), Bold("Bold"), List("List"), Checklist("Checklist"), Numbers("Numbers"), Table("Table"), Quote("Quote"), Link("Link a note") }

/** [this] with [format] added to the lines or words that are selected, or taken away when they have it already. */
fun Draft.with(format: Format): Draft = when (format) {
    Format.Bold -> bold()
    Format.Table -> table()
    Format.Link -> link()
    Format.Heading -> lines { lines ->
        // Large, smaller, and back to plain words.
        val now = lines.firstOrNull { it.isNotBlank() }.orEmpty()
        val next = if (now.startsWith("## ")) "" else if (now.startsWith("# ")) "## " else "# "
        lines.map { next + bare(it) }
    }
    Format.List -> marked({ bullet.matches(it) && !tick.matches(it) }) { "- " }
    Format.Checklist -> marked(tick::matches) { "- [ ] " }
    Format.Numbers -> marked(numbered::matches) { "${it + 1}. " }
    Format.Quote -> marked({ it.startsWith("> ") }) { "> " }
}

private val anyMark = Regex("^\\s*(?:#{1,6}\\s+|>\\s?|[-*+•]\\s+\\[[ xX/]]\\s*|[-*+•]\\s+|\\d{1,3}[.)]\\s+)")
private fun bare(line: String) = line.replaceFirst(anyMark, "")

private fun Draft.marked(has: (String) -> Boolean, mark: (Int) -> String) = lines { lines ->
    val off = lines.filter { it.isNotBlank() }.let { it.isNotEmpty() && it.all(has) }
    var count = 0
    lines.map { if (off) bare(it) else if (it.isBlank() && lines.size > 1) it else mark(count++) + bare(it) }
}

/** Changes every line that is selected, and keeps the cursor at the same words. */
private fun Draft.lines(change: (List<String>) -> List<String>): Draft {
    val from = text.lastIndexOf('\n', start - 1) + 1
    val to = text.indexOf('\n', end).let { if (it < 0) text.length else it }
    val old = text.substring(from, to).split('\n')
    val new = change(old)
    val changed = text.replaceRange(from, to, new.joinToString("\n"))
    val first = (start + new[0].length - old[0].length).coerceAtLeast(from)
    val last = (end + changed.length - text.length).coerceAtLeast(first)
    return Draft(changed, first, last)
}

private const val STARS = "**"

private fun Draft.bold(): Draft {
    // A mark must touch the words, so spaces at the edges stay outside.
    val chosen = text.substring(start, end)
    val from = start + (chosen.length - chosen.trimStart().length)
    val to = maxOf(from, end - (chosen.length - chosen.trimEnd().length))
    val inside = text.substring(from, to)
    if (inside.length > 4 && inside.startsWith(STARS) && inside.endsWith(STARS)) return Draft(text.replaceRange(from, to, inside.drop(2).dropLast(2)), from, to - 4)
    if (text.startsWith(STARS, to) && from >= 2 && text.startsWith(STARS, from - 2)) return Draft(text.removeRange(to, to + 2).removeRange(from - 2, from), from - 2, to - 2)
    if ('\n' in inside) return Draft(text.replaceRange(from, to, inside.lines().joinToString("\n") { line -> anyMark.find(line)?.value.orEmpty().let { mark -> if (line.length == mark.length) line else "$mark$STARS${line.drop(mark.length).trim()}$STARS" } }), from)
    return Draft(text.replaceRange(from, to, "$STARS$inside$STARS"), from + 2, to + 2)
}

/** Begins a link, or makes what is selected into one. */
private fun Draft.link(): Draft {
    val inside = text.substring(start, end).trim()
    if (inside.isEmpty() || inside.any { it in "[]|\n" }) return Draft(text.replaceRange(end, end, "[["), end + 2)
    return Draft(text.replaceRange(start, end, "[[$inside]]"), start + inside.length + 4)
}

/** A new table, or one more row when the cursor is in one. */
private fun Draft.table(): Draft {
    val from = text.lastIndexOf('\n', start - 1) + 1
    val to = text.indexOf('\n', end).let { if (it < 0) text.length else it }
    val line = text.substring(from, to)
    if (line.trimStart().startsWith("|")) {
        val row = "\n|" + "  |".repeat(line.count { it == '|' } - 1)
        // Below the line with the dashes, or it would stop being a table.
        val next = text.substring(to).removePrefix("\n").substringBefore('\n')
        val at = if (next.startsWith("|-") || next.startsWith("| -")) to + 1 + next.length else to
        return Draft(text.replaceRange(at, at, row), at + 3)
    }
    val before = if (text.substring(0, to).isBlank()) "" else if (line.isBlank()) "\n" else "\n\n"
    val rest = text.substring(to)
    val new = text.substring(0, to) + before + "| Name | Notes |\n| --- | --- |\n|  |  |" + (if (rest.isEmpty()) "\n" else "\n$rest")
    val name = to + before.length + 2
    return Draft(new, name, name + 4)
}

/**
 * What the return key does in a list: the next line begins with the same mark, and a second return ends the list.
 *
 * @param before The note just before [this], or [this] unchanged when something else was typed.
 */
fun Draft.afterReturn(before: String): Draft {
    if (text.length != before.length + 1 || start != end || start == 0 || text[start - 1] != '\n' || text.removeRange(start - 1, start) != before) return this
    val from = text.lastIndexOf('\n', start - 2) + 1
    val line = text.substring(from, start - 1)
    val (mark, words) = tick.matchEntire(line)?.let { "${it.groupValues[1]}${it.groupValues[2]} [ ] " to it.groupValues[4] }
        ?: bullet.matchEntire(line)?.let { "${it.groupValues[1]}${it.groupValues[2]} " to it.groupValues[3] }
        ?: numbered.matchEntire(line)?.let { "${it.groupValues[1]}${it.groupValues[2].toInt() + 1}${it.groupValues[3]} " to it.groupValues[4] }
        ?: return this
    if (words.isBlank()) return Draft(text.removeRange(from, start), from)
    return Draft(text.replaceRange(start, start, mark), start + mark.length)
}
