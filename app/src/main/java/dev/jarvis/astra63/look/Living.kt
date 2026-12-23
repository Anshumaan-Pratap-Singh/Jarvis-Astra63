package dev.jarvis.astra63.look

import android.content.Context
import android.graphics.Paint
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Small pictures of the places in the app, made of fine lines and dots, that never stand still. */
internal enum class Living(private val draws: Painter.() -> Unit) {
    /** A net of points, with a thought running from one to the next. */
    Memories(Painter::net),

    /** A knot of fine threads that turns. */
    Pictures(Painter::knot),

    /** What was said, one voice behind the other, on its way into the past. */
    Earlier(Painter::voices),

    /** A clock, whose light runs on. */
    Alarms(Painter::clock),

    /** A thousand dots that are one of the three after the other. */
    Characters(Painter::faces),

    /** Layers of a net, and a thought on its way through them. */
    Models(Painter::layers),

    /** Dials, one within the other, each at its own value. */
    Settings(Painter::dials);

    fun draw(painter: Painter) = painter.draws()
}

/** The seconds that have passed in this place, about thirty times in each of them. They stand still where nothing should move. */
@Composable
internal fun rememberLife(): FloatState {
    val time = remember { mutableFloatStateOf((System.nanoTime() / 1_000_000_000.0 % 1000).toFloat()) }
    val still = Look.still
    val here = LocalHere.current
    LaunchedEffect(still, here) {
        if (still || !here) return@LaunchedEffect
        var before = 0L
        while (true) withFrameNanos { now ->
            if (before == 0L) before = now
            // Lines this fine move just as smoothly at half the pace of the screen.
            if (now - before >= 30_000_000L) {
                time.floatValue += ((now - before) / 1e9f).coerceAtMost(0.1f)
                before = now
            }
        }
    }
    return time
}

/**
 * One of these pictures, as large as its place.
 *
 * @param time See [rememberLife]. Several pictures share it, so that they are drawn at the same moments.
 */
@Composable
internal fun LivingPicture(which: Living, time: FloatState, modifier: Modifier = Modifier) {
    val palette = Look.palette
    val painter = remember(palette) { Painter(palette) }
    if (which == Living.Characters) {
        val context = LocalContext.current
        val faces by produceState(Faces.made) { value = value ?: withContext(Dispatchers.IO) { Faces.of(context) } }
        painter.three = faces
    }
    Spacer(modifier.graphicsLayer().drawBehind { painter.draw(this, time.floatValue) { which.draw(this) } })
}

/** Draws in a circle around 0, 0 that is [r] large. */
internal class Painter(private val palette: Palette) {
    private var scope: DrawScope? = null
    private var r = 1f
    private var t = 0f
    private var dp = 1f
    private val path = Path()
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap = Paint.Cap.SQUARE }
    private val turned = FloatArray(MANY * 3)

    var three: Faces? = null

    fun draw(scope: DrawScope, time: Float, picture: Painter.() -> Unit) {
        this.scope = scope
        r = scope.size.minDimension / 2 * 0.98f
        t = time
        dp = scope.density
        picture()
    }

    private val u get() = (r / dp / 60).coerceAtLeast(0.7f)

    private fun line(x0: Float, y0: Float, x1: Float, y1: Float, colour: Color, wide: Float, power: Float) = with(scope!!) {
        drawLine(colour, center + Offset(x0, y0), center + Offset(x1, y1), wide * dp, StrokeCap.Round, alpha = power.coerceIn(0f, 1f))
    }

    private fun dot(x: Float, y: Float, wide: Float, colour: Color, power: Float) = with(scope!!) { drawCircle(colour, wide * dp, center + Offset(x, y), power.coerceIn(0f, 1f)) }

    /** The line through what [at] puts into the path. */
    private inline fun curve(points: Int, colour: Color, wide: Float, power: Float, at: (Int) -> Offset) = with(scope!!) {
        path.rewind()
        for (i in 0..points) at(i).let { if (i == 0) path.moveTo(center.x + it.x, center.y + it.y) else path.lineTo(center.x + it.x, center.y + it.y) }
        drawPath(path, colour, power.coerceIn(0f, 1f), Stroke(wide * dp, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }

    /** Turns points around the upright axis by [a], and leans them by [b]. They land in [turned], as large as the circle. */
    private fun turn(points: FloatArray, a: Float, b: Float) {
        val c = cos(a)
        val s = sin(a)
        val d = cos(b)
        val e = sin(b)
        for (i in points.indices step 3) {
            val x = points[i] * c + points[i + 2] * s
            val z = points[i + 2] * c - points[i] * s
            turned[i] = x * r
            turned[i + 1] = (points[i + 1] * d - z * e) * r
            turned[i + 2] = (z * d + points[i + 1] * e) * r
        }
    }

    fun net() {
        turn(NET, t * 0.28f, 0.35f)
        for (i in LINKS.indices step 2) {
            val a = LINKS[i] * 3
            val b = LINKS[i + 1] * 3
            val n = i / 2
            val z = (turned[a + 2] + turned[b + 2]) / r / 2
            line(turned[a], turned[a + 1], turned[b], turned[b + 1], palette.second, 0.9f, 0.16f + 0.34f * (z * 0.5f + 0.5f))
            val run = (t * (0.35f + 0.25f * luck(n)) + luck(n + 9)) % 2.6f
            if (run >= 1) continue
            val from = max(0f, run - 0.35f)
            line(
                mix(turned[a], turned[b], from), mix(turned[a + 1], turned[b + 1], from), mix(turned[a], turned[b], run), mix(turned[a + 1], turned[b + 1], run),
                if (luck(n + 3) > 0.7f) palette.hot else palette.ink, 1.7f, 0.95f * sin(run * PI.toFloat()),
            )
        }
        for (i in 0 until NET.size / 3) {
            val z = turned[i * 3 + 2] / r
            dot(turned[i * 3], turned[i * 3 + 1], (0.9f + 1.5f * luck(i + 5) + (z + 1) * 0.6f) * u, if (i % 9 == 4) palette.hot else palette.ink, 0.35f + 0.6f * (z * 0.5f + 0.5f))
        }
    }

    fun knot() {
        for ((k, thread) in KNOT.withIndex()) {
            turn(thread, t * 0.5f, 0.5f + 0.25f * sin(t * 0.3f))
            for (i in 0 until TURNS step 6) {
                val z = turned[(i + 3) * 3 + 2] / r
                val glow = 0.5f + 0.5f * sin(i / TURNS.toFloat() * TAU * 2 - t * 1.6f + k * 0.5f)
                val colour = if (k == 2) palette.hot else if (glow > 0.8f) palette.ink else if (glow > 0.4f) palette.second else palette.main
                curve(6, colour, if (k == 2) 1.5f else 1.1f, (0.14f + 0.86f * (z * 0.9f + 0.5f).coerceIn(0f, 1f)) * (0.45f + 0.55f * glow)) { Offset(turned[(i + it) * 3], turned[(i + it) * 3 + 1]) }
            }
        }
    }

    fun voices() = with(scope!!) {
        val go = t * 0.35f % 1
        val since = floor(t * 0.35f).toInt()
        for (i in 0 until VOICES) {
            val k = (i + go) / VOICES
            val id = i - since
            val y = mix(-0.72f, 0.70f, k.pow(1.15f)) * r
            val wide = sqrt(max(0f, 1 - (y / r) * (y / r))) * r * 0.98f
            fun at(j: Int): Offset {
                val x = j / 22f - 1
                var h = 0f
                for (m in 1..4) h += sin(x * (5 + m * 4.3f) + luck(id * 7 + m) * TAU + t * (0.4f + m * 0.2f)) * luck(id * 3 + m)
                return Offset(x * wide, y - abs(h) * exp(-x * x * 5.5f) * r * 0.20f * (0.4f + k))
            }
            // Each hides what is behind it.
            path.rewind()
            for (j in 0..44) at(j).let { if (j == 0) path.moveTo(center.x + it.x, center.y + it.y) else path.lineTo(center.x + it.x, center.y + it.y) }
            val line = Stroke((1 + k * 0.6f) * dp, cap = StrokeCap.Round, join = StrokeJoin.Round)
            val colour = if (id.mod(5) == 0) palette.hot else if (k > 0.72f) palette.ink else palette.second
            val power = smooth(0f, 0.25f, k) * (1 - smooth(0.93f, 1f, k)) * (0.25f + 0.75f * k)
            val behind = Path().apply {
                addPath(path)
                lineTo(center.x + wide, center.y + y + r * 0.10f)
                lineTo(center.x - wide, center.y + y + r * 0.10f)
                close()
            }
            drawPath(behind, palette.sheet, 0.75f * smooth(0f, 0.2f, k))
            drawPath(path, colour, power, line)
        }
    }

    fun clock() {
        val now = LocalTime.now()
        val second = (now.second + now.nano / 1e9f) / 60 * TAU
        val minute = (now.minute + now.second / 60f) / 60 * TAU
        val hour = (now.hour % 12 + now.minute / 60f) / 12 * TAU
        for (i in 0 until 72) {
            val a = i / 72f * TAU
            val glow = exp(-(second - a).mod(TAU) * 2.2f)
            val coming = (a - hour).mod(TAU) < (minute - hour).mod(TAU)
            val inner = (if (i % 6 != 0) 0.86f else 0.80f) - glow * 0.05f
            line(
                sin(a) * r * 0.96f, -cos(a) * r * 0.96f, sin(a) * r * inner, -cos(a) * r * inner,
                if (glow > 0.3f) palette.ink else if (coming) palette.hot else palette.second, if (i % 6 != 0) 1f else 1.6f, (if (coming) 0.5f else 0.28f) + 0.7f * glow,
            )
        }
        line(-sin(hour) * r * 0.10f, cos(hour) * r * 0.10f, sin(hour) * r * 0.46f, -cos(hour) * r * 0.46f, palette.ink, 2.6f, 1f)
        line(-sin(minute) * r * 0.12f, cos(minute) * r * 0.12f, sin(minute) * r * 0.70f, -cos(minute) * r * 0.70f, palette.ink, 1.7f, 1f)
        dot(sin(second) * r * 0.68f, -cos(second) * r * 0.68f, 3.1f * max(1f, u), palette.hot, 1f)
        dot(0f, 0f, 2.6f, palette.ink, 1f)
    }

    /** The dots of so bright a colour are drawn at once, because there are so many of them. */
    private val heaps = Array(COLOURS * LEVELS) { FloatArray(MANY * 2) }
    private val full = IntArray(COLOURS * LEVELS)

    fun faces() {
        val three = three ?: return
        val at = t * 0.28f % three.all.size
        val from = three.all[at.toInt()]
        val to = three.all[(at.toInt() + 1) % three.all.size]
        val along = smooth(0.70f, 1f, at % 1)
        val c = cos(sin(t * 0.5f) * 0.35f)
        val s = sin(sin(t * 0.5f) * 0.35f)
        full.fill(0)
        for (i in 0 until MANY) {
            val e = (along * 1.7f - luck(i) * 0.7f).coerceIn(0f, 1f)
            val k = e * e * (3 - 2 * e)
            val out = sin(k * PI.toFloat()) * 0.35f
            val a = luck(i + 31) * TAU + k * 4
            val x = mix(from[i * 4], to[i * 4], k) + cos(a) * out
            val y = mix(from[i * 4 + 1], to[i * 4 + 1], k) + sin(a) * out
            val z = mix(from[i * 4 + 2], to[i * 4 + 2], k)
            val light = mix(from[i * 4 + 3], to[i * 4 + 3], k)
            val heap = (if (i % 17 == 0) 2 else if (light > 0.6f) 0 else 1) * LEVELS + (light * LEVELS).toInt().coerceIn(0, LEVELS - 1)
            val n = full[heap]
            heaps[heap][n] = (x * c + z * s) * r
            heaps[heap][n + 1] = y * r
            full[heap] = n + 2
        }
        with(scope!!) {
            val canvas = drawContext.canvas.nativeCanvas
            canvas.save()
            canvas.translate(center.x, center.y)
            for (heap in heaps.indices) {
                val light = (heap % LEVELS + 0.5f) / LEVELS
                dot.color = (if (heap / LEVELS == 0) palette.ink else if (heap / LEVELS == 1) palette.second else palette.hot).copy(alpha = 0.25f + 0.75f * light).toArgb()
                dot.strokeWidth = (0.7f + 0.75f * light) * max(0.8f, u) * dp
                canvas.drawPoints(heaps[heap], 0, full[heap], dot)
            }
            canvas.restore()
        }
    }

    fun layers() {
        turn(LAYERS, 0.62f + 0.22f * sin(t * 0.4f), 0.28f)
        val wave = (t * 0.75f % 1.7f) * 4 - 1
        for (l in 0 until SIZES.size - 1) for (i in 0 until SIZES[l]) for (k in 0 until SIZES[l + 1]) {
            if (luck(l * 50 + i * 9 + k) > 0.55f) continue
            val glow = exp(-(l + 0.5f - wave) * (l + 0.5f - wave) * 2.4f)
            val a = (FIRST[l] + i) * 3
            val b = (FIRST[l + 1] + k) * 3
            line(turned[a], turned[a + 1], turned[b], turned[b + 1], if (glow > 0.45f) (if (luck(i * 3 + k) > 0.75f) palette.hot else palette.ink) else palette.second, 0.8f + glow * 0.8f, 0.13f + 0.75f * glow)
        }
        for (l in SIZES.indices) for (i in 0 until SIZES[l]) {
            val at = (FIRST[l] + i) * 3
            val glow = exp(-(l - wave) * (l - wave) * 2.6f)
            dot(turned[at], turned[at + 1], (1.3f + 1.5f * glow + (turned[at + 2] / r + 1) * 0.4f) * max(0.8f, u), if (glow > 0.5f) palette.ink else palette.second, 0.55f + 0.45f * glow)
        }
    }

    fun dials() = with(scope!!) {
        for (i in 0 until 4) {
            val far = r * (0.94f - i * 0.21f)
            val value = 0.5f + 0.42f * sin(t * (0.32f + i * 0.09f) + i * 1.9f)
            val corner = center - Offset(far, far)
            drawArc(palette.second, 135f, 270f, false, corner, Size(far * 2, far * 2), 0.28f, Stroke(1.1f * dp, cap = StrokeCap.Round))
            for (k in 0 until 14) drawArc(
                if (i == 1) palette.hot else if (k > 9) palette.ink else palette.second, 135 + 270 * value * k / 14, 270 * value / 14 + 0.5f, false, corner, Size(far * 2, far * 2),
                0.25f + 0.75f * (k / 14f), Stroke(2.1f * dp, cap = StrokeCap.Round),
            )
            val end = (0.75f + 1.5f * value) * PI.toFloat()
            dot(cos(end) * far, sin(end) * far, 3.6f * max(0.8f, u), palette.ink, 1f)
        }
    }

    private companion object {
        const val COLOURS = 3
        const val LEVELS = 4
        const val VOICES = 11
        const val TURNS = 150
        const val POINTS = 34

        val NET = FloatArray(POINTS * 3).also {
            for (i in 0 until POINTS) {
                val y = 1 - 2 * (i + 0.5f) / POINTS
                val around = sqrt(1 - y * y)
                val k = 0.62f + 0.38f * luck(i)
                it[i * 3] = cos(i * 2.39996f) * around * k
                it[i * 3 + 1] = y * k
                it[i * 3 + 2] = sin(i * 2.39996f) * around * k
            }
        }

        /** Each point with the three that are nearest to it. */
        val LINKS = buildSet {
            fun far(a: Int, b: Int) = (0..2).sumOf { ((NET[a * 3 + it] - NET[b * 3 + it]).toDouble()).pow(2) }
            for (i in 0 until POINTS) for (k in (0 until POINTS).sortedBy { far(i, it) }.subList(1, 4)) add(minOf(i, k) to maxOf(i, k))
        }.flatMap { listOf(it.first, it.second) }.toIntArray()

        val KNOT = List(7) { k ->
            FloatArray((TURNS + 1) * 3).also {
                for (i in 0..TURNS) {
                    val a = i / TURNS.toFloat() * TAU
                    val b = k / 7f * TAU + a * 3
                    val x = sin(a) + 2 * sin(2 * a)
                    val y = cos(a) - 2 * cos(2 * a)
                    val far = hypot(x, y)
                    it[i * 3] = (x + cos(b) * 0.42f * x / far) / 3.45f
                    it[i * 3 + 1] = (y + cos(b) * 0.42f * y / far) / 3.45f
                    it[i * 3 + 2] = (-sin(3 * a) + sin(b) * 0.42f) / 3.45f
                }
            }
        }

        val SIZES = intArrayOf(4, 7, 9, 7, 4)
        val FIRST = IntArray(SIZES.size) { SIZES.take(it).sum() }
        val LAYERS = SIZES.flatMapIndexed { l, many ->
            (0 until many).flatMap { i ->
                val a = i / many.toFloat() * TAU + l * 0.4f
                val k = floatArrayOf(0.42f, 0.66f, 0.84f, 0.66f, 0.42f)[l]
                listOf((l - 2) * 0.44f, cos(a) * k, sin(a) * k)
            }
        }.toFloatArray()
    }
}

/** A thousand dots of each character: where they are, and how light. */
internal class Faces private constructor(val all: List<FloatArray>) {
    companion object {
        @Volatile var made: Faces? = null
            private set

        fun of(context: Context): Faces = made ?: synchronized(this) {
            fun file(name: String) = context.assets.open("figures/$name").use { ByteBuffer.wrap(it.readBytes()).order(ByteOrder.LITTLE_ENDIAN) }
            made ?: Faces(listOf(plato(file("plato.dots")), iris(), brahma(file("brahma.dots")))).also { made = it }
        }

        /** Picks dots that face the front, spread over the whole figure. */
        private inline fun pick(many: Int, dot: (Int) -> FloatArray?) = FloatArray(MANY * 4).also { out ->
            var found = 0
            var i = 0
            while (found < MANY && i < many * 3) {
                dot((luck((i * 1.7f).roundToInt() + i * 13) * many).toInt().coerceIn(0, many - 1))?.copyInto(out, found++ * 4)
                i++
            }
        }

        private fun plato(file: ByteBuffer) = pick(file.remaining() / 20) { i ->
            if (file.get(i * 20 + 10) < 15) null
            else floatArrayOf(file.getShort(i * 20) / 20_000f, -file.getShort(i * 20 + 2) / 20_000f, file.getShort(i * 20 + 4) / 20_000f, (file.get(i * 20 + 11).toInt() and 255) / 255f)
        }

        private fun brahma(file: ByteBuffer) = pick(file.remaining() / 40) { i ->
            val y = file.getShort(i * 40 + 2) / 100f
            if (file.get(i * 40 + 10) < 15 || y < -24) null
            else floatArrayOf(
                file.getShort(i * 40) / 2_400f, -(y - 1.5f) / 24, file.getShort(i * 40 + 4) / 2_400f,
                ((file.get(i * 40 + 11).toInt() and 255) / 255f * (0.35f + 0.65f * (file.get(i * 40 + 10) / 127f))).coerceIn(0.1f, 1f),
            )
        }

        private fun iris() = FloatArray(MANY * 4).also {
            for (i in 0 until MANY) {
                val far = 0.30f + 0.62f * sqrt(luck(i + 2))
                it[i * 4] = cos(i * 2.39996f) * far
                it[i * 4 + 1] = sin(i * 2.39996f) * far
                it[i * 4 + 2] = 0.25f * (1 - far)
                it[i * 4 + 3] = 0.45f + 0.55f * luck(i + 8)
            }
        }
    }
}

/** So many dots each of the faces has in its small picture. */
private const val MANY = 1100
private const val TAU = 2 * PI.toFloat()

/** A number from 0 to 1 that looks random and is always the same for [n]. */
private fun luck(n: Int): Float {
    val v = sin(n * 127.1 + 3.7) * 43758.5453
    return (v - floor(v)).toFloat()
}
