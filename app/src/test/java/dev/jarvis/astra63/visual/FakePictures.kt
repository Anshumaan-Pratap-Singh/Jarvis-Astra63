package dev.jarvis.astra63.visual

import dev.jarvis.astra63.core.visual.Disc
import dev.jarvis.astra63.core.visual.Fill
import dev.jarvis.astra63.core.visual.Frame
import dev.jarvis.astra63.core.visual.Ink
import dev.jarvis.astra63.core.visual.Mark
import dev.jarvis.astra63.core.visual.Moment
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.Slider
import dev.jarvis.astra63.core.visual.Stroke
import dev.jarvis.astra63.core.visual.Words
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt

/** A picture made by hand, which remembers what it was asked. */
internal class FakePicture(
    override val source: String,
    override val sliders: List<Slider> = emptyList(),
    override val moves: Boolean = false,
    private val tall: (Float) -> Float = { it },
    private val readout: (Moment) -> String? = { null },
    private val touch: (Moment, Float, Float, Boolean) -> Map<String, Double> = { _, _, _, _ -> emptyMap() },
    private val marks: MutableList<Mark>.(Moment) -> Unit,
) : Picture {
    val frames = ArrayList<Double>()
    var measured = 0

    override val title get() = source.lineSequence().first()
    override fun height(width: Float) = tall(width).also { measured++ }
    override fun describe(values: Map<String, Double>) = "$title, $values"

    override fun frame(moment: Moment): Frame {
        frames += moment.seconds
        val drawn = buildList { marks(moment) }
        return object : Frame {
            override val marks = drawn
            override val readout = readout(moment)
            override fun touch(x: Float, y: Float, down: Boolean) = this@FakePicture.touch(moment, x, y, down)
        }
    }
}

internal fun Moment.value(slider: Slider) = values[slider.name] ?: slider.start

internal fun say(value: Double, places: Int = 2) = Slider("", "", 0.0, 0.0, 0.0, if (places == 2) 0.01 else 0.1).say(value)

private fun curve(from: Int, to: Int, at: (Int) -> Pair<Double, Double>) =
    (from..to).flatMap { at(it).toList() }.map { it.toFloat() }.toFloatArray()

/** The Moon going round the Earth, with one slider. */
internal fun orbit(vararg more: Slider): FakePicture {
    val speed = Slider("speed", "Speed", 0.0, 3.0, 1.0, 0.1, "×")
    return FakePicture("The Moon’s orbit", listOf(speed) + more, moves = true, tall = { it * 0.92f }) { m ->
        val x = m.width / 2
        val y = m.height / 2
        val far = m.width * 0.36f
        val a = m.seconds * m.value(speed) - 0.9
        val moonX = x + far * cos(a).toFloat()
        val moonY = y - far * sin(a).toFloat()
        add(Stroke(1, Ink.Quiet, curve(0, 72) { x + far * cos(it * PI / 36) to y + far * sin(it * PI / 36) }, 2.5f, dashed = true, closed = true))
        add(Disc(2, Ink.Blue, x, y, m.width * 0.13f))
        add(Words(2, Ink.White, x, y, "Earth", 17f, bold = true))
        add(Disc(3, Ink.Line, moonX, moonY, m.width * 0.055f))
        add(Words(3, Ink.Line, moonX, moonY + m.width * 0.055f + 14, "Moon", 17f))
        add(Stroke(4, Ink.Line, floatArrayOf(moonX, moonY, moonX - 62 * sin(a).toFloat(), moonY - 62 * cos(a).toFloat()), 5f, arrow = true))
    }
}

/** The curve in the design, which a finger traces. */
internal fun cubic() = FakePicture(
    "x³ − 3x",
    tall = { it * 420 / 390 },
    readout = { m ->
        m.values["x"]?.let { x ->
            val slope = 3 * x * x - 3
            if (abs(slope) < 0.05) "At x = ${say(x)} the curve is flat, so it turns." else "At x = ${say(x)} the slope is ${say(slope)}."
        }
    },
    touch = { m, x, _, _ -> mapOf("x" to (round((x - m.width / 2) / (m.width * 0.21) * 20) / 20).coerceIn(-2.2, 2.2)) },
) { m ->
    val u = m.width * 0.21
    val v = m.height * 0.081
    fun left(x: Double) = (m.width / 2 + x * u).toFloat()
    fun up(y: Double) = (m.height / 2 - y * v).toFloat()
    fun f(x: Double) = x * x * x - 3 * x
    add(Stroke(1, Ink.Line, floatArrayOf(0f, up(0.0), m.width, up(0.0)), 1.5f, alpha = 0.28f))
    add(Stroke(1, Ink.Line, floatArrayOf(left(0.0), 0f, left(0.0), m.height), 1.5f, alpha = 0.28f))
    for (x in listOf(-2, -1, 1, 2)) add(Words(1, Ink.Quiet, left(x.toDouble()), up(0.0) + 14, say(x.toDouble()), 14f))
    add(Stroke(2, Ink.Line, curve(0, 160) { i -> (-2.42 + 4.84 * i / 160).let { left(it).toDouble() to up(f(it)).toDouble() } }, 9f))
    val x = m.values["x"] ?: -1.5
    val slope = 3 * x * x - 3
    val run = 1.15 / sqrt(1 + (slope * v / u) * (slope * v / u))
    add(Stroke(2, Ink.Line, floatArrayOf(left(x - run), up(f(x) - slope * run), left(x + run), up(f(x) + slope * run)), 2.5f, dashed = true))
    add(Disc(2, Ink.Line, left(x), up(f(x)), 16f, handle = true))
}

/** Hours of study. The chosen bar stands out. */
internal fun bars(): FakePicture {
    val days = listOf("Mon" to 3.0, "Tue" to 5.0, "Wed" to 4.0, "Thu" to 6.5, "Fri" to 2.0)
    fun chosen(m: Moment, x: Float) = ((x - 24) / (m.width - 48) * days.size).toInt().coerceIn(0, days.lastIndex)
    return FakePicture(
        "Hours of study",
        tall = { it * 0.8f },
        readout = { m -> m.values["bar"]?.let { days[it.toInt()] }?.let { "${it.first}: ${say(it.second)} hours." } },
        touch = { m, x, _, _ -> mapOf("bar" to chosen(m, x).toDouble()) },
    ) { m ->
        val room = (m.width - 48) / days.size
        val floor = m.height - 34
        val pick = m.values["bar"]?.toInt()
        days.forEachIndexed { i, (day, hours) ->
            val left = 24 + room * i + 5
            val right = left + room - 10
            val top = floor - (hours / 6.5).toFloat() * (floor - 34)
            val faint = if (pick == null || pick == i) 1f else 0.35f
            add(Fill(1, Ink.Line, floatArrayOf(left, top, right, top, right, floor, left, floor), 10f, faint))
            add(Words(1, Ink.Line, (left + right) / 2, top - 14, say(hours), 17f, bold = true, alpha = faint))
            add(Words(1, Ink.Quiet, (left + right) / 2, floor + 18, day, 17f))
        }
    }
}

/** The water cycle: words in a ring with arrows between them. */
internal fun water() = FakePicture("The water cycle", tall = { it }) { m ->
    val names = listOf("Rain", "River", "Sea", "Cloud")
    val r = m.width * 0.33
    fun at(turn: Double) = m.width / 2 - r * cos(turn) to m.height / 2 - r * sin(turn)
    names.forEachIndexed { i, name ->
        val turn = i * PI / 2 + PI / 2
        val (x, y) = at(turn)
        add(Words(i + 1, Ink.Line, x.toFloat(), y.toFloat(), name, 21f, bold = true))
        add(Stroke(i + 1, Ink.Line, curve(0, 24) { at(turn + PI / 2 * (0.26 + 0.48 * it / 24)) }, 9f, arrow = true))
    }
}

/** A wave with three sliders and an area under it. */
internal fun wave(): FakePicture {
    val height = Slider("a", "Height", 0.0, 2.0, 1.2, 0.05, "m")
    val waves = Slider("b", "Waves", 1.0, 6.0, 2.0, 1.0)
    val shift = Slider("c", "Shift", -180.0, 180.0, -45.0, 5.0, "°")
    return FakePicture(
        "A wave", listOf(height, waves, shift), tall = { it * 0.6f },
        readout = { m -> "It rises ${say(m.value(height))} m, ${say(m.value(waves))} times." },
    ) { m ->
        val points = curve(0, 200) { i ->
            val s = i / 200.0
            m.width * s to m.height / 2 - m.height * 0.22 * m.value(height) * sin(2 * PI * m.value(waves) * s + m.value(shift) * PI / 180)
        }
        add(Stroke(1, Ink.Line, floatArrayOf(0f, m.height / 2, m.width, m.height / 2), 1.5f, alpha = 0.28f))
        add(Fill(2, Ink.Line, points + floatArrayOf(m.width, m.height / 2, 0f, m.height / 2), alpha = 0.16f))
        add(Stroke(3, Ink.Line, points, 9f))
    }
}

/** Every colour, with its name, on its own and on a shape. */
internal fun colours() = FakePicture("Every colour", tall = { Ink.entries.size * 44f }) { m ->
    Ink.entries.forEachIndexed { i, ink ->
        val y = 22 + 44f * i
        add(Disc(i, ink, 44f, y, 16f))
        add(Stroke(i, ink, floatArrayOf(80f, y, 150f, y), 6f, arrow = true))
        add(Words(i, ink, 170f, y, ink.name, 19f, align = -1, bold = true))
        add(Fill(i, ink, floatArrayOf(270f, y - 16, m.width - 20, y - 16, m.width - 20, y + 16, 270f, y + 16), 8f))
        add(Words(i, if (ink == Ink.White) Ink.Black else Ink.White, (250 + m.width) / 2, y, "words", 16f, bold = true))
    }
}

/** Far more than anyone would ask for. */
internal fun crowd(count: Int = 500) = FakePicture("A crowd", moves = true) { m ->
    for (i in 0 until count) {
        val x = m.width * ((i * 37 % 100) / 100f)
        val y = m.height * ((i * 61 % 97) / 97f) + 4 * sin(m.seconds + i).toFloat()
        when (i % 4) {
            0 -> add(Disc(i, Ink.Line, x, y, 5f))
            1 -> add(Stroke(i, Ink.Teal, floatArrayOf(x, y, x + 14, y + 6, x + 20, y - 8), 2.5f))
            2 -> add(Fill(i, Ink.Orange, floatArrayOf(x, y, x + 10, y, x + 10, y + 10, x, y + 10), 3f))
            else -> add(Words(i, Ink.Quiet, x, y, "$i", 12f))
        }
    }
}

/** What a reader makes while the model writes: one more line each time, in a view that fits them all. */
internal fun growing(lines: Int) = FakePicture((1..lines).joinToString("") { "line $it\n" }, tall = { it * 0.7f }) { m ->
    val wide = m.width / (lines + 1)
    for (i in 1..lines) {
        add(Disc(i, if (i % 2 == 0) Ink.Teal else Ink.Line, wide * i, m.height * 0.45f, wide * 0.3f))
        add(Words(i, Ink.Line, wide * i, m.height * 0.8f, "$i", 21f, bold = true))
        if (i > 1) add(Stroke(i, Ink.Line, floatArrayOf(wide * (i - 0.7f), m.height * 0.45f, wide * (i - 0.4f), m.height * 0.45f), 5f, arrow = true))
    }
}
