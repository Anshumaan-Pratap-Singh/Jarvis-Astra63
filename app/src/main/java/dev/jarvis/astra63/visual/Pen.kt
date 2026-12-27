package dev.jarvis.astra63.visual

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.CornerPathEffect
import android.graphics.DashPathEffect
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.RadialGradient
import android.graphics.Shader
import android.os.Build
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
import dev.jarvis.astra63.core.visual.BALL
import dev.jarvis.astra63.core.visual.Disc
import dev.jarvis.astra63.core.visual.Fill
import dev.jarvis.astra63.core.visual.Ink
import dev.jarvis.astra63.core.visual.Mark
import dev.jarvis.astra63.core.visual.Mesh
import dev.jarvis.astra63.core.visual.Raster
import dev.jarvis.astra63.core.visual.Stroke
import dev.jarvis.astra63.core.visual.Words
import dev.jarvis.astra63.core.visual.lit
import dev.jarvis.astra63.core.visual.shade
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** For things that arrive or respond. It starts at once and settles gently. */
internal val EaseOut: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

/** For things that move from place to place. */
internal val EaseInOut: Easing = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

/** A line drawing itself. Quick at first, then it slows down like a hand. */
private val EaseLine: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

/**
 * Draws marks in one style. It keeps its path, paint and measured words, so that a frame needs almost no new memory.
 *
 * @param ground The colour behind the picture.
 */
internal class Pen(
    private val measurer: TextMeasurer, private val style: TextStyle, private val density: Density,
    private val ground: Color, line: Color, quiet: Color,
) {
    private val dp = density.density
    val textScale = density.fontScale
    private val inks = (ground.luminance() < 0.4f).let { dark ->
        IntArray(Ink.entries.size) {
            when (val ink = Ink.entries[it]) {
                Ink.Line -> line.toArgb()
                Ink.Quiet -> quiet.toArgb()
                Ink.Ground -> ground.toArgb()
                else -> ink.shade(dark) or 0xFF000000.toInt()
            }
        }
    }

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

    /** The light on a ball of each ink, for a ball of size 1 at 0, 0. */
    private val balls = arrayOfNulls<Shader>(Ink.entries.size)
    private var shades = IntArray(0)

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
                        is Disc -> disc(canvas, mark, shift, glideShare, EaseOut.transform(drawn), if (i == held) grip else 0f, mark.handle && liesAmongDots(marks))
                        is Mesh -> mesh(canvas, mark, EaseOut.transform(drawn))
                        is Raster -> raster(canvas, mark, EaseOut.transform(drawn))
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
        colour(mark.ink, mark.alpha, mark.light)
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
        colour(mark.ink, mark.alpha * drawn, mark.light)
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

    private fun disc(canvas: Canvas, mark: Disc, shift: FloatArray?, share: Float, drawn: Float, grip: Float, open: Boolean) {
        val x = (mark.x + (shift?.get(0) ?: 0f) * share) * dp
        val y = (mark.y + (shift?.get(1) ?: 0f) * share) * dp
        var radius = (mark.radius + (shift?.get(2) ?: 0f) * share) * dp * (0.9f + 0.1f * drawn)
        if (!x.isFinite() || !y.isFinite() || !radius.isFinite() || radius <= 0) return
        if (mark.ball) return ball(canvas, mark.ink, x, y, radius, mark.alpha * drawn)
        var ring = mark.ring * dp
        if (mark.handle) {
            radius = max(radius, HANDLE * dp) * (1 + 0.22f * grip)
            if (open) {
                ring = 5 * dp
                radius -= ring / 2
            }
            // A clear gap of ground around the handle keeps it apart from the line it sits on.
            paint.color = ground.toArgb()
            paint.alpha = (255 * drawn).toInt()
            paint.style = if (open) Paint.Style.STROKE else Paint.Style.FILL
            paint.strokeWidth = ring + 6 * dp
            canvas.drawCircle(x, y, if (open) radius else radius + 5 * dp, paint)
        }
        colour(mark.ink, mark.alpha * drawn)
        paint.style = if (ring > 0) Paint.Style.STROKE else Paint.Style.FILL
        paint.strokeWidth = ring
        canvas.drawCircle(x, y, radius, paint)
    }

    private fun ball(canvas: Canvas, ink: Ink, x: Float, y: Float, radius: Float, alpha: Float) {
        paint.color = ground.toArgb()
        paint.alpha = (255 * alpha.coerceIn(0f, 1f)).toInt()
        paint.style = Paint.Style.FILL
        paint.shader = balls[ink.ordinal] ?: RadialGradient(
            -0.34f, -0.44f, 1.64f, IntArray(BALL.size) { lit(inks[ink.ordinal], BALL[it].second) }, FloatArray(BALL.size) { BALL[it].first }, Shader.TileMode.CLAMP,
        ).also { balls[ink.ordinal] = it }
        canvas.save()
        canvas.translate(x, y)
        canvas.scale(radius, radius)
        canvas.drawCircle(0f, 0f, 1f, paint)
        canvas.restore()
        paint.shader = null
    }

    /** A surface whose places and colours are ready for the screen. */
    private class Baked {
        var of: Mesh? = null
        var places = FloatArray(0)
        var colours = IntArray(0)
    }

    private var ready = ArrayList<Baked>()
    private var next = ArrayList<Baked>()

    /** Works out the colours of every surface in [marks], on any one thread, while the main thread draws the ones before. */
    fun prepare(marks: List<Mark>) {
        var i = 0
        for (mark in marks) {
            if (mark !is Mesh) continue
            if (i == next.size) next += Baked()
            val baked = next[i++]
            // The screen takes as many as the array holds, or at least that many.
            if (baked.places.size < mark.points.size) baked.places = FloatArray(mark.points.size + mark.points.size / 4)
            if (baked.colours.size < mark.corners) baked.colours = IntArray(mark.corners + mark.corners / 4)
            for (k in mark.points.indices) baked.places[k] = mark.points[k] * dp
            mark.colours(inks, baked.colours)
            baked.of = mark
        }
        while (i < next.size) next[i++].of = null
    }

    /** From now on [marks] are drawn. Call on the main thread, and not while [prepare] works. */
    fun turnPage(marks: List<Mark>) {
        val first = marks.firstOrNull { it is Mesh } ?: return
        if (next.none { it.of === first }) return
        val old = ready
        ready = next
        next = old
    }

    private fun mesh(canvas: Canvas, mark: Mesh, drawn: Float) {
        val baked = if (drawn == 1f) ready.firstOrNull { it.of === mark } else null
        if (baked != null) {
            paint.color = -0x1000000
            paint.style = Paint.Style.FILL
            canvas.drawVertices(Canvas.VertexMode.TRIANGLES, mark.points.size, baked.places, 0, null, 0, baked.colours, 0, null, 0, 0, paint)
            return
        }
        val size = mark.points.size
        if (places.size < size) places = FloatArray(size * 2)
        for (i in 0 until size) places[i] = mark.points[i] * dp
        if (shades.size < mark.corners) shades = IntArray(mark.corners * 2)
        mark.colours(inks, shades, drawn)
        paint.color = -0x1000000
        paint.style = Paint.Style.FILL
        canvas.drawVertices(Canvas.VertexMode.TRIANGLES, size, places, 0, null, 0, shades, 0, null, 0, 0, paint)
    }

    /** The image that was drawn last, because most frames show the same one again. */
    private var image: Bitmap? = null
    private var imageOf: IntArray? = null
    private var imageShader: BitmapShader? = null
    private val onto = Matrix()

    private fun raster(canvas: Canvas, mark: Raster, drawn: Float) {
        if (mark.columns <= 0 || mark.rows <= 0 || !mark.width.isFinite() || !mark.height.isFinite()) return
        if (imageOf !== mark.colours) {
            // A new one each time, because the screen may still be reading the last.
            val made = Bitmap.createBitmap(mark.colours, mark.columns, mark.rows, Bitmap.Config.ARGB_8888)
            image = made
            imageShader = BitmapShader(made, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { if (Build.VERSION.SDK_INT >= 33) it.filterMode = BitmapShader.FILTER_MODE_LINEAR }
            imageOf = mark.colours
        }
        val across = mark.width * dp / (mark.columns * mark.share)
        val down = mark.height * dp / (mark.rows * mark.share)
        onto.setScale(across, down)
        onto.postTranslate(mark.left * dp - mark.fromX * across, mark.top * dp - mark.fromY * down)
        paint.color = -0x1000000
        paint.alpha = (255 * drawn).toInt()
        paint.style = Paint.Style.FILL
        paint.isFilterBitmap = true
        paint.shader = imageShader?.also { it.setLocalMatrix(onto) }
        val round = 14 * dp
        canvas.drawRoundRect(mark.left * dp, mark.top * dp, (mark.left + mark.width) * dp, (mark.top + mark.height) * dp, round, round, paint)
        paint.shader = null
    }

    /**
     * [count] places spread evenly over everything that is drawn, each with its colour there: x and y in tenths of a
     * dp, then red, green, blue and nothing, in eight bytes.
     */
    fun dots(marks: List<Mark>, count: Int): ByteArray {
        class Bit(val area: Float, val at: (Float, Float) -> Triple<Float, Float, Int>)
        val bits = ArrayList<Bit>()
        for (mark in marks) when (mark) {
            is Mesh -> {
                val shades = IntArray(mark.corners)
                mark.colours(inks, shades)
                val p = mark.points
                for (t in 0 until mark.corners / 3) {
                    val i = 6 * t
                    val colour = shades[3 * t]
                    val area = abs((p[i + 2] - p[i]) * (p[i + 5] - p[i + 1]) - (p[i + 4] - p[i]) * (p[i + 3] - p[i + 1])) / 2
                    if (area > 0 && area.isFinite()) bits += Bit(area) { u, v ->
                        val a = if (u + v > 1) 1 - u else u
                        val b = if (u + v > 1) 1 - v else v
                        Triple(p[i] + (p[i + 2] - p[i]) * a + (p[i + 4] - p[i]) * b, p[i + 1] + (p[i + 3] - p[i + 1]) * a + (p[i + 5] - p[i + 1]) * b, colour)
                    }
                }
            }
            is Disc -> {
                val colour = inks[mark.ink.ordinal]
                if (mark.ink != Ink.Ground && mark.radius > 0 && mark.radius.isFinite()) bits += Bit(PI.toFloat() * mark.radius * mark.radius * if (mark.ring > 0) 0.2f else 1f) { u, v ->
                    val r = mark.radius * if (mark.ring > 0) 1f else sqrt(u)
                    val x = cos(v * 2 * PI.toFloat())
                    val y = sin(v * 2 * PI.toFloat())
                    // A ball is brighter towards the upper left.
                    Triple(mark.x + r * x, mark.y + r * y, if (mark.ball) lit(colour, -(x + y) * r / mark.radius * 0.28f) else colour)
                }
            }
            is Stroke, is Fill -> {
                val p = if (mark is Stroke) mark.points else (mark as Fill).points
                val wide = if (mark is Stroke) mark.width else 3f
                val colour = inks[mark.ink.ordinal]
                if (mark.ink != Ink.Ground) for (i in 0..p.size - 4 step 2) {
                    val long = hypot(p[i + 2] - p[i], p[i + 3] - p[i + 1])
                    if (long > 0 && long.isFinite()) bits += Bit(long * wide) { u, _ -> Triple(p[i] + (p[i + 2] - p[i]) * u, p[i + 1] + (p[i + 3] - p[i + 1]) * u, colour) }
                }
            }
            is Raster -> {
                val cells = 24
                val area = mark.width * mark.height / (cells * cells)
                if (area > 0 && area.isFinite()) for (row in 0 until cells) for (column in 0 until cells) {
                    fun colour(across: Float, down: Float) = mark.colours[
                        (mark.fromY + down / cells * mark.rows * mark.share).toInt().coerceIn(0, mark.rows - 1) * mark.columns +
                            (mark.fromX + across / cells * mark.columns * mark.share).toInt().coerceIn(0, mark.columns - 1),
                    ]
                    if (colour(column + 0.5f, row + 0.5f) ushr 24 > 60) bits += Bit(area) { u, v ->
                        Triple(mark.left + (column + u) * mark.width / cells, mark.top + (row + v) * mark.height / cells, colour(column + u, row + v))
                    }
                }
            }
            is Words -> {}
        }
        val total = bits.sumOf { it.area.toDouble() }
        if (total <= 0) return ByteArray(0)
        val out = ByteBuffer.allocate(count * 8).order(ByteOrder.LITTLE_ENDIAN)
        var next = 0
        var before = 0.0
        for (n in 0 until count) {
            val place = (n + 0.5) / count * total
            while (next < bits.lastIndex && before + bits[next].area < place) before += bits[next++].area
            val (x, y, colour) = bits[next].at((n * 0.754877f) % 1, (n * 0.56984f) % 1)
            out.putShort((x * 10).toInt().coerceIn(-32_000, 32_000).toShort()).putShort((y * 10).toInt().coerceIn(-32_000, 32_000).toShort())
            out.put((colour shr 16).toByte()).put((colour shr 8).toByte()).put(colour.toByte()).put(0)
        }
        return out.array()
    }

    /** Whether the picture has several small dots. A handle among them is a ring, so that it hides none. */
    private fun liesAmongDots(marks: List<Mark>): Boolean {
        var dots = 0
        for (i in marks.indices) {
            val mark = marks[i]
            if (mark is Disc && !mark.handle && mark.ring == 0f && mark.radius < 10) dots++
        }
        return dots >= 4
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
            is Disc -> if (mark.ring == 0f && (!mark.ball || mark.part == words.part) && hypot(mark.x - words.x, mark.y - words.y) < mark.radius) return true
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

    /** Measured words are shared with the thread that works out the next frame. */
    @Synchronized private fun letter(text: String, size: Float, bold: Boolean): TextLayoutResult = lettering.getOrPut(Lettering(text, size, bold)) {
        measurer.measure(
            text,
            style.copy(
                fontSize = size.coerceIn(1f, 200f).sp,
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
                letterSpacing = if (size >= 24) (-0.02).em else 0.em,
                lineHeight = TextUnit.Unspecified,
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

    private fun colour(ink: Ink, alpha: Float, light: Float = 0f) {
        val colour = lit(inks[ink.ordinal], light)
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

    companion object {
        /** The smallest handle, in dp. */
        const val HANDLE = 15f
        private const val EDGE = 24f
        private val ARM_COS = cos(0.62f)
        private val ARM_SIN = sin(0.62f)
    }
}
