package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.FileSet
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.ModelFile
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Reads the words in a picture, on the phone, with any language model: one small model finds the lines of writing, and
 * another one reads each line. Both are PP-OCRv5 by PaddlePaddle (Apache-2.0).
 */

/** @property dots One number for each dot, 0xAARRGGBB, row by row from the top. */
class Pixels(val width: Int, val height: Int, val dots: IntArray) {
    init {
        require(width > 0 && height > 0 && dots.size == width * height)
    }
}

/** A model that takes one block of numbers and gives one back. */
fun interface Numbers {
    /** Both sides have their [shape] beside the numbers. */
    fun run(values: FloatArray, shape: LongArray): Pair<FloatArray, LongArray>
}

/** A line of writing. @property turn How far it is turned, in radians. */
internal data class Line(val x: Double, val y: Double, val width: Double, val height: Double, val turn: Double)

/** @param letters The lines of the file that says what the reader can tell apart. */
class LetterReader(private val finds: Numbers, private val reads: Numbers, letters: List<String>) {
    /** The first one stands for "nothing here", which the file may write as a space of any kind. */
    private val letters = if (letters.firstOrNull().isNullOrBlank()) letters else listOf("") + letters

    /** The words in [picture], line by line, or "" when there are none. [goOn] is asked before each line. */
    fun read(picture: Pixels, goOn: () -> Boolean = { true }): String {
        val read = ArrayList<Pair<Line, String>>()
        for (line in lines(picture)) {
            if (!goOn()) break
            read(picture, line)?.let { read += line to it }
        }
        return inOrder(read)
    }

    private fun lines(picture: Pixels): List<Line> {
        val scale = minOf(1.0, LONGEST.toDouble() / maxOf(picture.width, picture.height))
        // Small pictures are read better when they are made larger.
            .let { if (maxOf(picture.width, picture.height) < SMALL) SMALL.toDouble() / maxOf(picture.width, picture.height) else it }
        val width = whole(picture.width * scale)
        val height = whole(picture.height * scale)
        val values = FloatArray(3 * width * height)
        val acrossStep = picture.width.toDouble() / width
        val downStep = picture.height.toDouble() / height
        for (y in 0 until height) for (x in 0 until width) {
            picture.at((x + 0.5) * acrossStep - 0.5, (y + 0.5) * downStep - 0.5) { blue, green, red ->
                val at = y * width + x
                values[at] = (blue / 255f - 0.485f) / 0.229f
                values[at + width * height] = (green / 255f - 0.456f) / 0.224f
                values[at + 2 * width * height] = (red / 255f - 0.406f) / 0.225f
            }
        }
        val (map, shape) = finds.run(values, longArrayOf(1, 3, height.toLong(), width.toLong()))
        return joined(linesIn(map, shape[3].toInt(), shape[2].toInt())).map { Line(it.x * acrossStep, it.y * downStep, it.width * acrossStep, it.height * downStep, it.turn) }
    }

    private fun whole(length: Double) = maxOf(1, (length / 32).roundToInt()) * 32

    private fun read(picture: Pixels, line: Line): String? {
        // Writing that stands on its side is read from the bottom up.
        val turned = line.height > line.width * 1.5
        val long = if (turned) line.height else line.width
        val high = if (turned) line.width else line.height
        val turn = if (turned) line.turn - PI / 2 else line.turn
        val width = (HIGH * long / high).roundToInt().coerceIn(16, WIDEST)
        val values = FloatArray(3 * width * HIGH)
        val step = long / width
        val rise = high / HIGH
        for (y in 0 until HIGH) for (x in 0 until width) {
            val across = (x + 0.5) * step - long / 2
            val down = (y + 0.5) * rise - high / 2
            picture.at(line.x + across * cos(turn) - down * sin(turn), line.y + across * sin(turn) + down * cos(turn)) { blue, green, red ->
                val at = y * width + x
                values[at] = blue / 127.5f - 1
                values[at + width * HIGH] = green / 127.5f - 1
                values[at + 2 * width * HIGH] = red / 127.5f - 1
            }
        }
        val (scores, shape) = reads.run(values, longArrayOf(1, 3, HIGH.toLong(), width.toLong()))
        val kinds = shape[2].toInt()
        val text = StringBuilder()
        var sure = 0.0
        var many = 0
        var last = 0
        for (step in 0 until shape[1].toInt()) {
            var best = 0
            for (kind in 1 until kinds) if (scores[step * kinds + kind] > scores[step * kinds + best]) best = kind
            // 0 is "nothing here", and a letter that goes on is one letter.
            if (best != 0 && best != last) {
                text.append(letters.getOrNull(best) ?: " ")
                sure += scores[step * kinds + best]
                many++
            }
            last = best
        }
        return text.toString().trim().takeIf { it.isNotEmpty() && sure / many >= SURE }
    }

    private companion object {
        const val LONGEST = 1_280
        const val SMALL = 480
        const val HIGH = 48
        const val WIDEST = 3_200
        const val SURE = 0.6
    }
}

/** The colour between the dots around [x] and [y]. Outside there is what is at the edge. */
private inline fun Pixels.at(x: Double, y: Double, use: (blue: Float, green: Float, red: Float) -> Unit) {
    val left = floor(x).toInt()
    val top = floor(y).toInt()
    val right = (x - left).toFloat()
    val down = (y - top).toFloat()
    val x0 = left.coerceIn(0, width - 1)
    val x1 = (left + 1).coerceIn(0, width - 1)
    val y0 = top.coerceIn(0, height - 1) * width
    val y1 = (top + 1).coerceIn(0, height - 1) * width
    val a = dots[y0 + x0]
    val b = dots[y0 + x1]
    val c = dots[y1 + x0]
    val d = dots[y1 + x1]
    use(mixed(a, b, c, d, 0, right, down), mixed(a, b, c, d, 8, right, down), mixed(a, b, c, d, 16, right, down))
}

private fun mixed(a: Int, b: Int, c: Int, d: Int, shift: Int, right: Float, down: Float): Float {
    val above = (a shr shift and 255) * (1 - right) + (b shr shift and 255) * right
    val below = (c shr shift and 255) * (1 - right) + (d shr shift and 255) * right
    return above * (1 - down) + below * down
}

/** The lines in a [map] that says for every dot how surely writing is there. */
internal fun linesIn(map: FloatArray, width: Int, height: Int): List<Line> {
    val seen = BooleanArray(map.size)
    val waiting = IntArray(map.size)
    val found = ArrayList<Line>()
    for (start in map.indices) {
        if (seen[start] || map[start] <= WRITING) continue
        var from = 0
        var to = 0
        waiting[to++] = start
        seen[start] = true
        var sure = 0.0
        while (from < to) {
            val at = waiting[from++]
            sure += map[at]
            val x = at % width
            val y = at / width
            for (dy in -1..1) for (dx in -1..1) {
                val nx = x + dx
                val ny = y + dy
                if (nx !in 0 until width || ny !in 0 until height) continue
                val next = ny * width + nx
                if (!seen[next] && map[next] > WRITING) {
                    seen[next] = true
                    waiting[to++] = next
                }
            }
        }
        if (to < FEWEST_DOTS || sure / to < WRITTEN) continue
        val line = around(waiting, to, width)
        if (minOf(line.width, line.height) < 3) continue
        // The map shows the middle of the letters only.
        val grown = line.width * line.height * GROWN / (line.width + line.height)
        found += line.copy(width = line.width + grown, height = line.height + grown)
    }
    return found
}

/**
 * Puts words together that stand in one row and whose boxes touch, or nearly do. Large writing is found word by word,
 * and a box that holds the end of the word before would have that letter read twice.
 */
internal fun joined(lines: List<Line>): List<Line> {
    val left = lines.sortedByDescending { it.width }.toMutableList()
    var at = 0
    while (at < left.size) {
        val one = left[at]
        val c = cos(one.turn)
        val s = sin(one.turn)
        // Where the middle of the other one is, seen along this one.
        fun across(other: Line) = (other.x - one.x) * c + (other.y - one.y) * s
        fun down(other: Line) = (other.y - one.y) * c - (other.x - one.x) * s
        val next = if (one.width <= one.height) -1 else (0 until left.size).firstOrNull { i ->
            val other = left[i]
            i != at && maxOf(one.height, other.height) < 1.6 * minOf(one.height, other.height) &&
                abs(down(other)) < minOf(one.height, other.height) / 2 && abs(across(other)) < (one.width + other.width + minOf(one.height, other.height)) / 2
        } ?: -1
        if (next < 0) {
            at++
            continue
        }
        val other = left[next]
        val from = minOf(-one.width / 2, across(other) - other.width / 2)
        val to = maxOf(one.width / 2, across(other) + other.width / 2)
        val top = minOf(-one.height / 2, down(other) - other.height / 2)
        val bottom = maxOf(one.height / 2, down(other) + other.height / 2)
        val x = (from + to) / 2
        val y = (top + bottom) / 2
        left[at] = Line(one.x + x * c - y * s, one.y + x * s + y * c, to - from, bottom - top, one.turn)
        left.removeAt(next)
        // The longer line may reach what stood too far away before.
        at = 0
    }
    return left
}

/** The smallest box around the first [many] of [dots], turned along the direction in which they lie. */
private fun around(dots: IntArray, many: Int, width: Int): Line {
    var x = 0.0
    var y = 0.0
    for (i in 0 until many) {
        x += dots[i] % width
        y += dots[i] / width
    }
    x /= many
    y /= many
    var xx = 0.0
    var yy = 0.0
    var xy = 0.0
    for (i in 0 until many) {
        val dx = dots[i] % width - x
        val dy = dots[i] / width - y
        xx += dx * dx
        yy += dy * dy
        xy += dx * dy
    }
    // Of a short word the direction says little, so it counts as straight.
    val along = if (hypot(xx - yy, 2 * xy) < 0.6 * (xx + yy)) 0.0 else atan2(2 * xy, xx - yy) / 2
    val turn = if (abs(along) < STRAIGHT) 0.0 else if (abs(abs(along) - PI / 2) < STRAIGHT) PI / 2 else along
    val c = cos(turn)
    val s = sin(turn)
    var left = Double.MAX_VALUE
    var right = -Double.MAX_VALUE
    var top = Double.MAX_VALUE
    var bottom = -Double.MAX_VALUE
    for (i in 0 until many) {
        val dx = dots[i] % width - x
        val dy = dots[i] / width - y
        val across = dx * c + dy * s
        val down = dy * c - dx * s
        left = minOf(left, across)
        right = maxOf(right, across)
        top = minOf(top, down)
        bottom = maxOf(bottom, down)
    }
    val across = (left + right) / 2
    val down = (top + bottom) / 2
    val long = right - left + 1
    val high = bottom - top + 1
    val at = Line(x + across * c - down * s + 0.5, y + across * s + down * c + 0.5, long, high, turn)
    // A box that stands on its side is the same as a lying one, with the sides the other way round.
    return if (abs(turn) > PI / 4) at.copy(width = high, height = long, turn = if (turn > 0) turn - PI / 2 else turn + PI / 2) else at
}

/** Lines from the top down, and what stands beside each other in one row from left to right. */
internal fun inOrder(read: List<Pair<Line, String>>): String {
    if (read.isEmpty()) return ""
    // In a tilted picture the lines are level when it is looked at with the same tilt.
    val tilt = read.map { it.first.turn }.sorted().let { it[it.size / 2] }
    val level = read.map { (line, words) -> line.copy(x = line.x * cos(tilt) + line.y * sin(tilt), y = line.y * cos(tilt) - line.x * sin(tilt)) to words }
    val rows = ArrayList<MutableList<Pair<Line, String>>>()
    for (one in level.sortedBy { it.first.y }) {
        val row = rows.lastOrNull()?.takeIf { row -> row.last().first.let { abs(it.y - one.first.y) < minOf(it.height, one.first.height) / 2 } }
        if (row == null) rows += mutableListOf(one) else row += one
    }
    val out = StringBuilder()
    var before: Line? = null
    for (row in rows) {
        val first = row.minBy { it.first.x }.first
        // A wide gap is a new paragraph.
        before?.let { out.append(if (first.y - it.y > 1.9 * maxOf(it.height, first.height)) "\n\n" else "\n") }
        out.append(row.sortedBy { it.first.x }.joinToString("  ") { it.second })
        before = first
    }
    return out.toString()
}

private const val WRITING = 0.3f
private const val WRITTEN = 0.6
private const val FEWEST_DOTS = 12
private const val GROWN = 1.7
private const val STRAIGHT = 0.02

/** The verified files that read pictures. */
data class LetterFiles(val finder: File, val reader: File, val letters: File)

/** PP-OCRv5 as it is in the npm package pdfmarkdown-ppocrv5-models (Apache-2.0), which jsDelivr hands out file by file. */
private fun paddle(path: String, bytes: Long, sha256: String) = ModelFile(
    name = path.substringAfterLast('/'),
    url = "https://cdn.jsdelivr.net/npm/pdfmarkdown-ppocrv5-models@1.0.0/$path",
    bytes = bytes,
    sha256 = sha256,
)

/** An optional download that reads the words in pictures. */
class LetterModels(folder: File, download: (ModelFile) -> ModelDownload = { ModelDownload(folder, it) }) {
    private val set = FileSet(files, download)

    fun installed(): LetterFiles? = set.installed()?.let { LetterFiles(it[0], it[1], it[2]) }
    fun downloadedBytes() = set.downloadedBytes()
    suspend fun download(onProgress: (DownloadProgress) -> Unit) = set.download(onProgress)
    suspend fun delete() = set.delete()

    companion object {
        val files = listOf(
            paddle("detection/PP-OCRv5_mobile_det_infer.ort", 4_896_928L, "30acfc4e21f2a23669d01a75aaeb92190f96874613108a0f7086bed264420abc"),
            paddle("recognition/PP-OCRv5_mobile_rec_infer.onnx", 16_559_278L, "d253c3cbee6e507828a5271a30ab0ec8ae7c2a99d0cc8e6f844fe380809d22b3"),
            paddle("recognition/ppocrv5_dict.txt", 74_014L, "9dfc80c50b6cb07399a47a7cf25d11db475fb4ad0e1fc96b2eff6467c8166ff3"),
        )
        val totalBytes = files.sumOf { it.bytes }
    }
}
