package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note

/*
 * Notes are plain text with the marks of Markdown, as in Obsidian, so any app and any other AI can read them. This turns
 * the marks into something to draw. What only looks like a mark, such as the stars in 2*3*4, stays as it was written.
 */

/**
 * Some words that look the same all through.
 *
 * @property link The name of the note that they lead to, or null.
 */
data class Run(
    val text: String, val bold: Boolean = false, val italic: Boolean = false, val struck: Boolean = false, val code: Boolean = false, val link: String? = null,
)

/** One thing in a note, from top to bottom. */
sealed interface Shape {
    /** @property level 1 for the largest, 3 for the smallest. */
    data class Heading(val level: Int, val words: List<Run>) : Shape

    data class Words(val words: List<Run>) : Shape

    /** @property mark What stands before it, such as "3.", or null for a dot. */
    data class Item(val depth: Int, val mark: String?, val words: List<Run>) : Shape

    /** @property line The line of the note that it is on, for [ticked]. */
    data class Tick(val depth: Int, val done: Boolean, val line: Int, val words: List<Run>, val doing: Boolean = false) : Shape

    data class Quote(val words: List<Run>) : Shape
    data class Code(val text: String) : Shape

    /** A table that is made from the other notes whenever it is looked at. @property words What it asks for. */
    data class Live(val words: String) : Shape

    /** Something that the owner drew. @property words What is written in it. */
    data class Drawing(val id: String, val words: String) : Shape

    /** The first row names the columns. Every row is as long as the first. */
    data class Table(val rows: List<List<List<Run>>>) : Shape

    data object Rule : Shape
}

private val heading = Regex("^ {0,3}(#{1,6})\\s+(.+?)(?:\\s+#+)?\\s*$")
internal val tick = Regex("^(\\s*)([-*+])\\s+\\[([ xX/])]\\s*(.*)$")
internal val bullet = Regex("^(\\s*)([-*+•])\\s+(.*)$")
internal val numbered = Regex("^(\\s*)(\\d{1,3})([.)])\\s+(.*)$")
private val quote = Regex("^\\s*>\\s?(.*)$")
private val rule = Regex("^\\s*([-*_])(?:\\s*\\1){2,}\\s*$")
/** A backslash before a mark says that it is none. */
private val escaped = Regex("^\\\\(?:#{1,6} |> |[-*+] |\\|)")
private val live = Regex("^\\s*```\\s*(?:table|dataview)\\s*$")
private val fence = Regex("^\\s*```.*$")
private val columns = Regex("^\\s*\\|?\\s*:?-{1,}:?\\s*(?:\\|\\s*:?-{1,}:?\\s*)*\\|?\\s*$")

/** What is in [text], from top to bottom. An empty line only separates. */
fun shapesOf(text: String): List<Shape> = buildList {
    val lines = text.lines()
    val words = mutableListOf<String>()
    val quoted = mutableListOf<String>()
    fun finish() {
        if (words.isNotEmpty()) add(Shape.Words(runs(words.joinToString("\n"))))
        if (quoted.isNotEmpty()) add(Shape.Quote(runs(quoted.joinToString("\n"))))
        words.clear()
        quoted.clear()
    }
    var at = 0
    while (at < lines.size) {
        val line = lines[at]
        val asQuote = quote.matchEntire(line)
        if (asQuote == null && quoted.isNotEmpty() || asQuote != null && words.isNotEmpty()) finish()
        val end = if (fence.matches(line)) (at + 1 until lines.size).firstOrNull { fence.matches(lines[it]) } else null
        val table = if ('|' in line && lines.getOrNull(at + 1)?.let { '|' in it && columns.matches(it) } == true) at + 2 else null
        when {
            end != null -> {
                finish()
                val inside = lines.subList(at + 1, end).joinToString("\n")
                add(if (live.matches(line) && inside.isNotBlank()) Shape.Live(inside.trim()) else Shape.Code(inside))
                at = end
            }
            table != null -> {
                finish()
                val below = lines.drop(table).takeWhile { '|' in it && it.isNotBlank() }
                val first = cells(line)
                add(Shape.Table((listOf(first) + below.map(::cells)).map { row -> List(first.size) { runs(row.getOrElse(it) { "" }) } }))
                at = table + below.size - 1
            }
            asQuote != null -> quoted += asQuote.groupValues[1]
            line.isBlank() -> finish()
            else -> {
                val shape = one(line, at)
                if (shape == null) words += line.trim().let { if (escaped.containsMatchIn(it)) it.drop(1) else it } else {
                    finish()
                    add(shape)
                }
            }
        }
        at++
    }
    finish()
}

private fun one(line: String, at: Int): Shape? {
    heading.matchEntire(line)?.let { return Shape.Heading(it.groupValues[1].length.coerceAtMost(3), runs(it.groupValues[2])) }
    if (rule.matches(line)) return Shape.Rule
    if ("(sketch:" in line) sketchLine.matchEntire(line)?.let { return Shape.Drawing(it.groupValues[2], it.groupValues[1]) }
    tick.matchEntire(line)?.let { return Shape.Tick(depth(it.groupValues[1]), it.groupValues[3] in "xX", at, runs(readableTask(it.groupValues[4])), it.groupValues[3] == "/") }
    bullet.matchEntire(line)?.let { return Shape.Item(depth(it.groupValues[1]), null, runs(it.groupValues[3])) }
    numbered.matchEntire(line)?.let { return Shape.Item(depth(it.groupValues[1]), it.groupValues[2] + it.groupValues[3], runs(it.groupValues[4])) }
    return null
}

/** Two or four spaces, or a tab, for each step in. */
private fun depth(space: String) = (space.replace("\t", "  ").length + 1).div(2).coerceAtMost(4)

private fun cells(line: String) = line.trim().removePrefix("|").removeSuffix("|").split(Regex("(?<!\\\\)\\|")).map { it.trim().replace("\\|", "|") }

/** @property on How the words in the first group look, and what they lead to. */
private class Mark(val pattern: Regex, val on: Run.(MatchResult) -> Run)

// A mark has to touch the words inside it, and stand free outside, so that sums and names_like_this stay whole.
private fun around(mark: String) = Regex("(?<![\\p{L}\\p{N}\\\\*_~])$mark(?=\\S)(.+?)(?<=\\S)$mark(?![\\p{L}\\p{N}*_~])")
private val marks = listOf(
    Mark(Regex("(?<!`)`([^`\\n]+)`(?!`)")) { copy(code = true) },
    Mark(around("\\*\\*\\*")) { copy(bold = true, italic = true) },
    Mark(around("\\*\\*")) { copy(bold = true) },
    Mark(around("__")) { copy(bold = true) },
    Mark(around("~~")) { copy(struck = true) },
    Mark(around("\\*")) { copy(italic = true) },
    Mark(around("_")) { copy(italic = true) },
    Mark(innerLink) { copy(link = it.groupValues[1].trim()) },
)

/** The words of [text], each with how it looks. */
internal fun runs(text: String): List<Run> = runs(text, Run(""), 0).ifEmpty { listOf(Run("")) }

private fun runs(text: String, look: Run, from: Int): List<Run> {
    if (text.isEmpty()) return emptyList()
    for (number in from until marks.size) {
        val mark = marks[number]
        val found = mark.pattern.find(text) ?: continue
        val inside = mark.on(look, found)
        val within = when {
            inside.code -> listOf(inside.copy(text = found.groupValues[1]))
            inside.link != null -> listOf(inside.copy(text = found.groupValues[2].ifEmpty { found.groupValues[1] }.trim()))
            else -> runs(found.groupValues[1], inside, number + 1)
        }
        return runs(text.substring(0, found.range.first), look, number + 1) + within + runs(text.substring(found.range.last + 1), look, number)
    }
    return listOf(look.copy(text = text))
}

/** [text] as it reads without its marks, for titles, lists and the voice. */
fun withoutMarks(text: String): String = shapesOf(text).joinToString("\n") { shape ->
    when (shape) {
        is Shape.Drawing -> shape.words.ifEmpty { "Sketch" }
        is Shape.Live -> "Table: ${shape.words}"
        is Shape.Heading -> shape.words.plain()
        is Shape.Words -> shape.words.plain()
        is Shape.Item -> listOfNotNull(shape.mark, shape.words.plain()).joinToString(" ")
        is Shape.Tick -> shape.words.plain()
        is Shape.Quote -> shape.words.plain()
        is Shape.Code -> shape.text
        is Shape.Table -> shape.rows.joinToString("\n") { row -> row.joinToString(", ") { it.plain() } }
        Shape.Rule -> ""
    }
}

/** What [note] is called: its title, the heading that it begins with, or else its words. */
fun nameOf(note: Note): String {
    note.title?.let { return it }
    if (note.fact) return note.text
    // A list shows hundreds of these, and none of them shows more than its beginning.
    val start = note.text.take(NAMED_BY)
    val first = start.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
    return (shapesOf(first).singleOrNull() as? Shape.Heading)?.words?.plain() ?: withoutMarks(start)
}

private const val NAMED_BY = 400

fun List<Run>.plain() = joinToString("") { it.text }

/** [text] with the box on [line] ticked, or empty again. */
fun ticked(text: String, line: Int): String {
    val lines = text.lines().toMutableList()
    val found = lines.getOrNull(line)?.let(tick::matchEntire) ?: return text
    val box = found.groups[3]!!.range.first
    lines[line] = lines[line].replaceRange(box, box + 1, if (found.groupValues[3] in "xX") " " else "x")
    return lines.joinToString("\n")
}
