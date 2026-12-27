package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.memory.tidy
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/*
 * A quick sketch in a note. The note has one line for it, such as ![Supply, Demand](sketch:3f9a0c12), with the words that are
 * written in the sketch, so that it is found by them. The drawing itself is a small file beside the notes.
 */

data class Dot(val x: Float, val y: Float)

enum class Form { Line, Arrow, Box, Oval }

/** Something that was drawn. Places and sizes are counted in widths of the sketch, so that it can be shown at any size. */
sealed interface SketchMark {
    /** Which of the [SKETCH_COLOURS] it has. The first one is the colour of writing, whatever that is where it is shown. */
    val colour: Int

    data class Pen(val dots: List<Dot>, override val colour: Int, val thick: Float) : SketchMark
    data class Figure(val form: Form, val from: Dot, val to: Dot, override val colour: Int, val thick: Float) : SketchMark

    /** @property at The top left corner. @property size How high a line of it is. */
    data class Words(val text: String, val at: Dot, val size: Float, override val colour: Int) : SketchMark
}

/** @property tall How high it is, in widths. */
data class Sketch(val marks: List<SketchMark> = emptyList(), val tall: Float = 1f) {
    /** What is written in it, for the search. */
    val words get() = tidy(marks.filterIsInstance<SketchMark.Words>().joinToString(", ") { it.text }.replace(Regex("[\\[\\]()\\n]"), " ")).take(MOST_WORDS)

    /** Without what lies within [near] of [at]. */
    fun erased(at: Dot, near: Float): Sketch = marks.filterNot { it.touches(at, near) }.let { if (it.size == marks.size) this else copy(marks = it) }

    /** As a small text file. */
    fun file(): String = buildString {
        append("sketch 1 ").append(number(tall)).append('\n')
        for (mark in marks) {
            when (mark) {
                is SketchMark.Pen -> append("pen ${mark.colour} ${number(mark.thick)} ").append(mark.dots.joinToString(" ") { "${number(it.x)},${number(it.y)}" })
                is SketchMark.Figure -> append("${mark.form.name.lowercase(Locale.ROOT)} ${mark.colour} ${number(mark.thick)} ${number(mark.from.x)},${number(mark.from.y)} ${number(mark.to.x)},${number(mark.to.y)}")
                is SketchMark.Words -> append("words ${mark.colour} ${number(mark.size)} ${number(mark.at.x)},${number(mark.at.y)} ").append(mark.text.replace("\\", "\\\\").replace("\n", "\\n"))
            }
            append('\n')
        }
    }

    /** As a picture that every browser shows. */
    fun svg(): String = buildString {
        fun at(value: Float) = number(value * 1000)
        append("<svg xmlns=\"http://www.w3.org/2000/svg\" viewBox=\"0 0 1000 ${at(tall)}\"><rect width=\"100%\" height=\"100%\" fill=\"#fff\"/>")
        for (mark in marks) {
            val colour = SKETCH_COLOURS.getOrElse(mark.colour) { SKETCH_COLOURS[0] }
            fun line(thick: Float) = "fill=\"none\" stroke=\"$colour\" stroke-width=\"${at(thick)}\" stroke-linecap=\"round\" stroke-linejoin=\"round\""
            when (mark) {
                is SketchMark.Pen -> append("<polyline points=\"").append((if (mark.dots.size == 1) mark.dots + mark.dots else mark.dots).joinToString(" ") { "${at(it.x)},${at(it.y)}" }).append("\" ${line(mark.thick)}/>")
                is SketchMark.Figure -> when (mark.form) {
                    Form.Box -> append("<rect x=\"${at(minOf(mark.from.x, mark.to.x))}\" y=\"${at(minOf(mark.from.y, mark.to.y))}\" width=\"${at(abs(mark.to.x - mark.from.x))}\" height=\"${at(abs(mark.to.y - mark.from.y))}\" ${line(mark.thick)}/>")
                    Form.Oval -> append("<ellipse cx=\"${at((mark.from.x + mark.to.x) / 2)}\" cy=\"${at((mark.from.y + mark.to.y) / 2)}\" rx=\"${at(abs(mark.to.x - mark.from.x) / 2)}\" ry=\"${at(abs(mark.to.y - mark.from.y) / 2)}\" ${line(mark.thick)}/>")
                    else -> for ((from, to) in mark.lines()) append("<line x1=\"${at(from.x)}\" y1=\"${at(from.y)}\" x2=\"${at(to.x)}\" y2=\"${at(to.y)}\" ${line(mark.thick)}/>")
                }
                is SketchMark.Words -> mark.text.lines().forEachIndexed { index, line ->
                    append("<text x=\"${at(mark.at.x)}\" y=\"${at(mark.at.y + mark.size * (index * 1.25f + 0.95f))}\" font-size=\"${at(mark.size)}\" font-family=\"sans-serif\" fill=\"$colour\">")
                    append(line.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")).append("</text>")
                }
            }
        }
        append("</svg>\n")
    }

    companion object {
        private const val MOST_WORDS = 300

        /** The sketch in a [file], without the lines that can't be read, or null when it is none. */
        fun of(file: String): Sketch? {
            val lines = file.lines()
            val tall = lines.first().split(' ').takeIf { it.size == 3 && it[0] == "sketch" }?.get(2)?.toFloatOrNull()?.takeIf { it in 0.1f..10f } ?: return null
            return Sketch(lines.drop(1).mapNotNull(::mark), tall)
        }

        private fun dot(text: String) = text.split(',').mapNotNull { it.toFloatOrNull()?.takeIf { it.isFinite() } }.takeIf { it.size == 2 }?.let { Dot(it[0], it[1]) }

        private fun mark(line: String): SketchMark? {
            val parts = line.split(' ', limit = 4)
            val colour = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in SKETCH_COLOURS.indices } ?: return null
            val size = parts.getOrNull(2)?.toFloatOrNull()?.takeIf { it > 0 && it < 1 } ?: return null
            val rest = parts.getOrNull(3) ?: return null
            return when (parts[0]) {
                "pen" -> rest.split(' ').mapNotNull(::dot).ifEmpty { null }?.let { SketchMark.Pen(it, colour, size) }
                "words" -> SketchMark.Words(rest.substringAfter(' ', "").replace(Regex("\\\\(.)")) { if (it.groupValues[1] == "n") "\n" else it.groupValues[1] }.ifBlank { return null }, dot(rest.substringBefore(' ')) ?: return null, size, colour)
                else -> Form.entries.find { it.name.equals(parts[0], ignoreCase = true) }?.let { form -> rest.split(' ').mapNotNull(::dot).takeIf { it.size == 2 }?.let { (from, to) -> SketchMark.Figure(form, from, to, colour, size) } }
            }
        }
    }
}

/** The first is for writing. On a dark ground it is shown light instead. */
val SKETCH_COLOURS = listOf("#1c1e26", "#d6453d", "#2b7de0", "#2e9e5b", "#e08a1e")

private fun number(value: Float): String = String.format(Locale.ROOT, "%.4f", value).trimEnd('0').trimEnd('.')

/** The strokes of a line, or of an arrow with its head. */
fun SketchMark.Figure.lines(): List<Pair<Dot, Dot>> {
    if (form != Form.Arrow) return listOf(from to to)
    val long = hypot(to.x - from.x, to.y - from.y)
    if (long == 0f) return listOf(from to to)
    val head = minOf(long * 0.4f, 0.03f + thick * 2)
    val x = (to.x - from.x) / long * head
    val y = (to.y - from.y) / long * head
    // Half a right angle to either side.
    fun side(turn: Int) = Dot(to.x - 0.85f * x + turn * 0.5f * y, to.y - 0.85f * y - turn * 0.5f * x)
    return listOf(from to to, to to side(1), to to side(-1))
}

private fun SketchMark.touches(at: Dot, near: Float): Boolean = when (this) {
    is SketchMark.Pen -> if (dots.size == 1) hypot(dots[0].x - at.x, dots[0].y - at.y) < near + thick else dots.zipWithNext().any { (a, b) -> away(at, a, b) < near + thick / 2 }
    is SketchMark.Words -> text.lines().let { lines -> at.x > this.at.x - near && at.x < this.at.x + lines.maxOf { it.length } * size * 0.55f + near && at.y > this.at.y - near && at.y < this.at.y + lines.size * size * 1.25f + near }
    is SketchMark.Figure -> when (form) {
        Form.Line, Form.Arrow -> lines().any { (a, b) -> away(at, a, b) < near + thick / 2 }
        Form.Box -> listOf(from, Dot(to.x, from.y), to, Dot(from.x, to.y)).let { it + it[0] }.zipWithNext().any { (a, b) -> away(at, a, b) < near + thick / 2 }
        Form.Oval -> {
            val across = abs(to.x - from.x) / 2
            val high = abs(to.y - from.y) / 2
            val ring = (0..36).map { Dot((from.x + to.x) / 2 + across * kotlin.math.cos(it * Math.PI / 18).toFloat(), (from.y + to.y) / 2 + high * kotlin.math.sin(it * Math.PI / 18).toFloat()) }
            ring.zipWithNext().any { (a, b) -> away(at, a, b) < near + thick / 2 }
        }
    }
}

/** How far [at] is from the line between [a] and [b]. */
private fun away(at: Dot, a: Dot, b: Dot): Float {
    val x = b.x - a.x
    val y = b.y - a.y
    val long = x * x + y * y
    val along = if (long == 0f) 0f else (((at.x - a.x) * x + (at.y - a.y) * y) / long).coerceIn(0f, 1f)
    return hypot(at.x - a.x - along * x, at.y - a.y - along * y)
}

/** The same line with fewer dots: those that lie within [near] of a straight line between others are left out. */
fun simpler(dots: List<Dot>, near: Float = 0.0012f): List<Dot> {
    if (dots.size < 3) return dots
    val stays = BooleanArray(dots.size).also { it[0] = true; it[dots.lastIndex] = true }
    val open = ArrayDeque(listOf(0 to dots.lastIndex))
    while (open.isNotEmpty()) {
        val (from, to) = open.removeLast()
        if (to - from < 2) continue
        val farthest = (from + 1 until to).maxBy { away(dots[it], dots[from], dots[to]) }
        if (away(dots[farthest], dots[from], dots[to]) <= near) continue
        stays[farthest] = true
        open += from to farthest
        open += farthest to to
    }
    return dots.filterIndexed { index, _ -> stays[index] }
}

// ---- Its line in the note ----

internal val sketchLine = Regex("^\\s*!\\[([^\\]\\n]*)]\\(sketch:([0-9a-f]{8})\\)\\s*$")
private val sketches = Regex("!\\[([^\\]\\n]*)]\\(sketch:([0-9a-f]{8})\\)")

/** The line for a sketch with this [id]. */
fun sketchMark(id: String, words: String): String = "![$words](sketch:$id)"

fun newSketchId(): String = String.format(Locale.ROOT, "%08x", kotlin.random.Random.nextInt())

/** The ids of the sketches in [text], in their order. */
fun sketchesIn(text: String): List<String> = if ("(sketch:" !in text) emptyList() else sketches.findAll(text).map { it.groupValues[2] }.distinct().toList()

/** [text] with other [words] in the line for the sketch [id]. */
fun withSketchWords(text: String, id: String, words: String): String = sketches.replace(text) { if (it.groupValues[2] == id) sketchMark(id, words) else it.value }

/** [text] without the lines of sketches, whose words stay. */
internal fun withoutSketches(text: String): String = if ("(sketch:" !in text) text else sketches.replace(text) { it.groupValues[1] }

/** What the files of all sketches in the notes are called, without their ending. */
fun NoteMap.sketchFiles(): Set<String> = notes.filter { it.file == null }.flatMapTo(HashSet()) { note -> sketchesIn(note.text).map(::sketchFile) }
fun sketchFile(id: String) = "sketch-$id"
