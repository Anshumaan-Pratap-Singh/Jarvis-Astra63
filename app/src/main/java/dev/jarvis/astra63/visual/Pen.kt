package dev.jarvis.astra63.visual

import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.util.SparseArray
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill as DrawFill
import androidx.compose.ui.graphics.drawscope.Stroke as LineStyle
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.jarvis.astra63.core.visual.Disc
import dev.jarvis.astra63.core.visual.Fill
import dev.jarvis.astra63.core.visual.Ink
import dev.jarvis.astra63.core.visual.Mark
import dev.jarvis.astra63.core.visual.Stroke
import dev.jarvis.astra63.core.visual.Words
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** For things that arrive or respond. It starts at once and settles gently. */
internal val EaseOut: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** For things that move from place to place. */
internal val EaseInOut: Easing = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

/** A line drawing itself. Quick at first, then it slows down like a hand. */
private val EaseLine: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/**
 * Draws marks in one style. It keeps its path, paint and measured words, so that a frame needs almost no new memory.
 *
 * @property ground The colour behind the picture.
 */
internal class Pen(
    private val measurer: TextMeasurer, private val style: TextStyle, private val density: Density,
    val ground: Color, val line: Color, val quiet: Color,
) {
    private val dp = density.density
    val textScale = density.fontScale
    private val inks = ground.luminance().let { light -> IntArray(Ink.entries.size) { shade(Ink.entries[it], light < 0.4f) } }

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val path = Path()
    private val piece = Path()
    private val measure = PathMeasure()
    private val tip = FloatArray(2)
    private val back = FloatArray(2)
    private var places = FloatArray(512)
    private val gap = LineStyle(6 * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
    private val dots = SparseArray<DashPathEffect>()
    private val corners = SparseArray<CornerPathEffect>()

    private data class Lettering(val text: String, val size: Float, val bold: Boolean)

    private val lettering = object : LinkedHashMap<Lettering, TextLayoutResult>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<Lettering, TextLayoutResult>) = size > 600
    }

    /** For [dev.jarvis.astra63.core.visual.Moment.textWidth]. */
    val textWidth: (String, Float, Boolean) -> Float = { text, size, bold -> letter(text, size, bold).size.width / dp }

    /**
     * @param glideShare How much of [glide] is left.
     * @param held Which handle a finger is on, or -1.
     * @param grip How firmly, from 0 to 1.
     */
    fun draw(
        scope: DrawScope, marks: List<Mark>, arrivals: Arrivals, glide: Glide, now: Long, glideShare: Float, held: Int, grip: Float,
    ) = with(scope) {
        // A thick line may touch the edge, but nothing wanders over the words above and below.
        clipRect(-EDGE * dp, -8 * dp, size.width + EDGE * dp, size.height + 8 * dp) {
            drawIntoCanvas {
                val canvas = it.nativeCanvas
                for (i in marks.indices) {
                    val mark = marks[i]
                    val drawn = arrivals.drawn(mark, now)
                    val shift = glide.shift(mark)
                    if (drawn <= 0f) continue
                    when (mark) {
                        is Stroke -> stroke(canvas, mark, shift, glideShare, EaseLine.transform(drawn))
                        is Fill -> fill(canvas, mark, shift, glideShare, EaseOut.transform(drawn))
                        is Disc -> disc(canvas, mark, shift, glideShare, EaseOut.transform(drawn), if (i == held) grip else 0f)
                        is Words -> words(mark, shift, glideShare, EaseOut.transform(drawn), halo = !liesOnShape(marks, i, mark))
                    }
                }
            }
        }
    }

    private fun stroke(canvas: Canvas, mark: Stroke, shift: FloatArray?, share: Float, drawn: Float) {
        val count = place(mark.points, shift, share)
        if (count == 0 || mark.width <= 0) return
        val width = mark.width * dp
        lay(count, mark.closed)
        colour(mark.ink, mark.alpha)
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = width
        paint.pathEffect = if (mark.dashed) dots(mark.width) else null
        var shown = path
        if (drawn < 1f || mark.arrow) {
            measure.setPath(path, false)
            val length = measure.length * drawn
            if (drawn < 1f) {
                piece.rewind()
                measure.getSegment(0f, length, piece, true)
                shown = piece
            }
            if (mark.arrow) {
                // One path for the line and its head, so that a faint arrow is equally faint where they meet.
                if (mark.dashed) {
                    canvas.drawPath(shown, paint)
                    paint.pathEffect = null
                    piece.rewind()
                    shown = piece
                }
                head(shown, length, min((1.8f * mark.width + 6) * dp, length / 2))
            }
        }
        canvas.drawPath(shown, paint)
        paint.pathEffect = null
    }

    /** Two short lines back from the tip, even about the end of the line, which may be curved. */
    private fun head(to: Path, length: Float, arm: Float) {
        if (arm <= 0f || !measure.getPosTan(length, tip, null) || !measure.getPosTan(length - arm, back, null)) return
        val x = tip[0] - back[0]
        val y = tip[1] - back[1]
        val away = hypot(x, y)
        if (away == 0f) return
        val cos = arm / away * ARM_COS
        val sin = arm / away * ARM_SIN
        to.moveTo(tip[0] - x * cos + y * sin, tip[1] - y * cos - x * sin)
        to.lineTo(tip[0], tip[1])
        to.lineTo(tip[0] - x * cos - y * sin, tip[1] - y * cos + x * sin)
    }

    private fun fill(canvas: Canvas, mark: Fill, shift: FloatArray?, share: Float, drawn: Float) {
        val count = place(mark.points, shift, share)
        if (count < 3) return
        colour(mark.ink, mark.alpha * drawn)
        paint.style = Paint.Style.FILL
        if (mark.round > 0 && count == 4 && isUpright()) {
            val left = min(places[0], places[4])
            val top = min(places[1], places[5])
            val right = max(places[0], places[4])
            val bottom = max(places[1], places[5])
            val round = min(mark.round * dp, min(right - left, bottom - top) / 2)
            canvas.drawRoundRect(left, top, right, bottom, round, round, paint)
            return
        }
        lay(count, closed = true)
        paint.pathEffect = if (mark.round > 0) corners(mark.round) else null
        canvas.drawPath(path, paint)
        paint.pathEffect = null
    }

    private fun isUpright() =
        places[0] == places[6] && places[2] == places[4] && places[1] == places[3] && places[5] == places[7] ||
            places[0] == places[2] && places[4] == places[6] && places[1] == places[7] && places[3] == places[5]

    private fun disc(canvas: Canvas, mark: Disc, shift: FloatArray?, share: Float, drawn: Float, grip: Float) {
        val x = (mark.x + (shift?.get(0) ?: 0f) * share) * dp
        val y = (mark.y + (shift?.get(1) ?: 0f) * share) * dp
        var radius = (mark.radius + (shift?.get(2) ?: 0f) * share) * dp * (0.9f + 0.1f * drawn)
        if (!x.isFinite() || !y.isFinite() || !radius.isFinite() || radius <= 0) return
        if (mark.handle) {
            // A clear gap of ground around the handle keeps it apart from the line it sits on.
            radius = max(radius, HANDLE * dp) * (1 + 0.22f * grip)
            paint.color = ground.toArgb()
            paint.alpha = (255 * drawn).toInt()
            paint.style = Paint.Style.FILL
            canvas.drawCircle(x, y, radius + 5 * dp, paint)
        }
        colour(mark.ink, mark.alpha * drawn)
        paint.style = if (mark.ring > 0) Paint.Style.STROKE else Paint.Style.FILL
        paint.strokeWidth = mark.ring * dp
        canvas.drawCircle(x, y, radius, paint)
    }

    private fun DrawScope.words(mark: Words, shift: FloatArray?, share: Float, drawn: Float, halo: Boolean) {
        val x = (mark.x + (shift?.get(0) ?: 0f) * share) * dp
        val y = (mark.y + (shift?.get(1) ?: 0f) * share) * dp
        if (mark.text.isEmpty() || !x.isFinite() || !y.isFinite()) return
        val letters = letter(mark.text, mark.size, mark.bold)
        val at = Offset(x - letters.size.width * (mark.align + 1) / 2f, y - letters.size.height / 2f)
        val alpha = (mark.alpha * drawn).coerceIn(0f, 1f)
        // A line that passes behind words stops just short of them, as it does at a handle.
        if (halo) drawText(letters, ground, at, alpha, drawStyle = gap)
        drawText(letters, Color(inks[mark.ink.ordinal]), at, alpha, drawStyle = DrawFill)
    }

    /** Whether words lie on a filled shape, where a gap in the ground's colour would show. */
    private fun liesOnShape(marks: List<Mark>, index: Int, words: Words): Boolean {
        for (i in 0 until index) when (val mark = marks[i]) {
            is Disc -> if (mark.ring == 0f && hypot(mark.x - words.x, mark.y - words.y) < mark.radius) return true
            is Fill -> if (spans(mark.points, 0, words.x) && spans(mark.points, 1, words.y)) return true
            else -> {}
        }
        return false
    }

    private fun spans(points: FloatArray, from: Int, place: Float): Boolean {
        var less = false
        var more = false
        for (i in from until points.size step 2) if (points[i] < place) less = true else more = true
        return less && more
    }

    private fun letter(text: String, size: Float, bold: Boolean): TextLayoutResult = lettering.getOrPut(Lettering(text, size, bold)) {
        measurer.measure(
            text,
            style.copy(
                fontSize = size.coerceIn(1f, 200f).sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
                letterSpacing = if (size >= 24) (-0.02).em else 0.em,
                lineHeight = TextUnit.Unspecified,
                fontFeatureSettings = "tnum",
            ),
            softWrap = false,
            density = density,
        )
    }

    /** Works out where the points go on the screen, without any that aren't numbers. Returns how many there are. */
    private fun place(points: FloatArray, shift: FloatArray?, share: Float): Int {
        if (places.size < points.size) places = FloatArray(points.size * 2)
        var count = 0
        for (i in 0..points.size - 2 step 2) {
            val x = (points[i] + (shift?.get(i) ?: 0f) * share) * dp
            val y = (points[i + 1] + (shift?.get(i + 1) ?: 0f) * share) * dp
            if (!x.isFinite() || !y.isFinite()) continue
            places[2 * count] = x
            places[2 * count + 1] = y
            count++
        }
        return count
    }

    /**
     * Joins the first [count] places. A shape with many points is a curve that was measured here and there, so its
     * gentle turns become smooth, and its sharp turns stay corners.
     */
    private fun lay(count: Int, closed: Boolean) {
        val at = places
        path.rewind()
        path.moveTo(at[0], at[1])
        if (count == 1) {
            // Skia draws a line that goes nowhere as a dot, because its ends are round.
            path.lineTo(at[0], at[1])
            return
        }
        val smooth = count >= 24
        if (smooth && closed) path.moveTo((at[2 * count - 2] + at[0]) / 2, (at[2 * count - 1] + at[1]) / 2)
        for (i in (if (smooth && closed) 0 else 1) until count) {
            val x = at[2 * i]
            val y = at[2 * i + 1]
            val next = if (i + 1 < count) i + 1 else if (closed) 0 else -1
            val last = if (i > 0) i - 1 else count - 1
            if (smooth && next >= 0 && isGentle(x - at[2 * last], y - at[2 * last + 1], at[2 * next] - x, at[2 * next + 1] - y)) {
                path.quadTo(x, y, (x + at[2 * next]) / 2, (y + at[2 * next + 1]) / 2)
            } else {
                path.lineTo(x, y)
            }
        }
        if (closed) path.close()
    }

    /** Whether the line turns by less than about 35°. */
    private fun isGentle(x: Float, y: Float, nextX: Float, nextY: Float): Boolean {
        val dot = x * nextX + y * nextY
        return dot > 0 && dot * dot > 0.67f * (x * x + y * y) * (nextX * nextX + nextY * nextY)
    }

    private fun colour(ink: Ink, alpha: Float) {
        val colour = inks[ink.ordinal]
        paint.color = colour
        paint.alpha = ((colour ushr 24) * alpha.coerceIn(0f, 1f)).toInt()
    }

    /** Round caps turn short dashes into dots, as in the design. */
    private fun dots(width: Float): DashPathEffect {
        val key = (width * 10).toInt()
        return dots[key] ?: DashPathEffect(floatArrayOf(0.4f * width * dp, (2 * width + 3) * dp), 0f).also { dots.put(key, it) }
    }

    private fun corners(round: Float): CornerPathEffect {
        val key = (round * 10).toInt()
        return corners[key] ?: CornerPathEffect(round * dp).also { corners.put(key, it) }
    }

    private fun shade(ink: Ink, dark: Boolean): Int = when (ink) {
        Ink.Line -> line.toArgb()
        Ink.Quiet -> quiet.toArgb()
        else -> if (dark) DARK.getValue(ink) else LIGHT.getValue(ink)
    }

    companion object {
        /** The smallest handle, in dp. */
        const val HANDLE = 15f
        private const val EDGE = 24f
        private val ARM_COS = cos(0.62f)
        private val ARM_SIN = sin(0.62f)

        private val LIGHT = mapOf(
            Ink.Red to 0xFFC81E32, Ink.Orange to 0xFFB24A00, Ink.Yellow to 0xFF8A6100, Ink.Green to 0xFF1F7A3D,
            Ink.Teal to 0xFF00736E, Ink.Blue to 0xFF1F5FBF, Ink.Purple to 0xFF6B3FA0, Ink.Pink to 0xFFB8206F,
            Ink.Brown to 0xFF6E4322, Ink.Grey to 0xFF6F5E60, Ink.White to 0xFFFFF8F6, Ink.Black to 0xFF1F060B,
        ).mapValues { it.value.toInt() }
        private val DARK = mapOf(
            Ink.Red to 0xFFFF6B6B, Ink.Orange to 0xFFFF9A3D, Ink.Yellow to 0xFFFFD25A, Ink.Green to 0xFF7FD08A,
            Ink.Teal to 0xFF5FD0C5, Ink.Blue to 0xFF8DB8FF, Ink.Purple to 0xFFC9A2FF, Ink.Pink to 0xFFFF8CC6,
            Ink.Brown to 0xFFC99A6B, Ink.Grey to 0xFFB9A5A7, Ink.White to 0xFFFFF8F6, Ink.Black to 0xFF120306,
        ).mapValues { it.value.toInt() }
    }
}
