package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.core.looks.Dye
import dev.jarvis.astra63.core.looks.Look
import dev.jarvis.astra63.core.looks.Part
import dev.jarvis.astra63.look.figure.Input.Kind
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A head that was carved: that of somebody whom a character has become. Its forty thousand dots lie on
 * the portrait, and those of the jaw, lips, lids and brows move, so it talks. It is 750 high, x to its left, y up, z
 * towards you, and the bridge of the nose is near 0, 0.
 */
internal class HeadFigure(private val gl: Gl, private val files: Files, private val made: Head) : Figure {
    override val size = 4.15f
    private val dials = Dials()
    private val stone = Shader(gl, files, "plato-stone", "position", "nor", "tone", "id", "dye")
    private val inner = Shader(gl, files, "plato-inner", "position", "q", "dye")
    private val eyes = Shader(gl, files, "plato-eyes", "position", "e", "dye")
    private val air = Shader(gl, files, "plato-air", "id", "dye")
    private val stoneDots: Int
    private val stoneMany: Int
    private var stones = 0
    private val innerDots: Int
    private val eyeDots: Int
    private val airDots: Int
    private val stonePaint: Paint
    override val outfit: Outfit

    private val head = Place()
    private val whole = Place()
    private val tints = Tints(0xffd9c0, 0x58f2d4, 0xc9a2ff, 0xffe066, 0xffa36f)
    private val blink = Blink(2.4f, 1.9f, 3.4f, 5.4f)
    private var grown = 0f
    private var time = 0f
    private var detail = 1f

    private val jaw = Limb(42f)
    private val wide = Limb(42f)
    private val pout = Limb(42f)
    private val press = Limb(42f)
    private val bite = Limb(42f)
    private val tongue = Limb(42f)
    private val smile = Limb(5f)
    private val brow = Limb(5f)
    private val frown = Limb(5f)
    private val lid = Limb(5f)
    private val yaw = Limb(5f)
    private val pitch = Limb(5f)
    private val roll = Limb(5f)
    private val gazeX = Limb(10f)
    private val gazeY = Limb(10f)

    init {
        val bytes = files("${made.file}.dots")
        stoneMany = bytes.remaining() / STRIDE
        stonePaint = Paint(gl, stoneMany)
        stoneDots = gl.layout(
            listOf(
                Source(
                    gl.buffer(bytes), STRIDE,
                    listOf(
                        Input("position", 3, Kind.Short, 0), Input("nor", 3, Kind.Byte, 8, true),
                        Input("tone", 1, Kind.UByte, 11, true), Input("id", 3, Kind.UShort, 12, true),
                    ),
                ),
                stonePaint.source(),
            )
        )
        val innerPaint = Paint(gl, INNER)
        innerDots = gl.layout(listOf(gl.floatSource(mouth(), "position" to 3, "q" to 2), innerPaint.source()))
        val eyePaint = Paint(gl, EYES)
        eyeDots = gl.layout(listOf(gl.floatSource(lights(), "position" to 3, "e" to 2), eyePaint.source()))
        val steps = doubleArrayOf(STEP_A, STEP_B, STEP_C)
        val airPaint = Paint(gl, DUST)
        airDots = gl.layout(listOf(gl.floatSource(FloatArray(DUST * 3) { scattered(it, steps[it % 3]) }, "id" to 3), airPaint.source()))
        outfit = Outfit(gl, files, made.body, listOf(stonePaint, innerPaint, eyePaint, airPaint))
    }

    override fun coat(look: Look, ground: Int): Coat {
        // Stone as white as his can't be seen before something as light.
        val seen = if (Part.All in look.dyes || contrast(light(STONE), light(ground)) > LEAST) look else look.copy(dyes = mapOf(Part.All to Dye(SHADE)) + look.dyes)
        val bytes = files("${made.file}.dots").order(ByteOrder.LITTLE_ENDIAN)
        val under = Under(look.wears, made.body)
        val stone = Colours.of(seen, stoneMany, ground) { i, dab ->
            val (x, y, z) = List(3) { bytes.getShort(i * STRIDE + it * 2) / 50f }
            dab.x = x / FAR
            dab.y = y / FAR
            dab.part = Part.entries[bytes.get(i * STRIDE + 6).toInt()]
            dab.there = !under.hides(x, y, z)
        }
        val mouth = mouth()
        val lights = lights()
        val others = listOf(
            Colours.of(seen, INNER, ground, like = stone) { i, dab ->
                dab.x = mouth[i * 5] / FAR
                dab.y = -72 / FAR
                dab.part = if (mouth[i * 5 + 3] == 0f) Part.Teeth else null
            },
            Colours.of(seen, EYES, ground, like = stone) { i, dab ->
                dab.x = lights[i * 5] / FAR
                dab.y = lights[i * 5 + 1] / FAR
                dab.part = Part.Eyes
            },
            // It falls from the lower end of his beard.
            Colours.of(seen, DUST, ground, like = stone) { _, dab ->
                dab.x = 0f
                dab.y = -0.8f
            },
        )
        return Coat(look, ground, listOf(stone) + others, look.wears.map { sewn(it, made.body) }) { it / FAR }
    }

    /** A row of teeth and a tongue. They show only between the lips, so the shader cuts them to the gap. */
    private fun mouth(): FloatArray {
        // From the middle to each side: where a tooth ends, and how long it is. The third is the pointed one.
        val ends = floatArrayOf(0f, 14.5f, 26f, 36f, 43.5f, 49f)
        val long = floatArrayOf(14f, 12.6f, 13.6f, 11.6f, 10.4f)
        val out = FloatArray(INNER * 5)
        var at = 0
        fun put(vararg dot: Float) = dot.copyInto(out, at).also { at += 5 }
        for (tooth in 0..4) for (side in intArrayOf(-1, 1)) {
            val half = (ends[tooth + 1] - ends[tooth]) / 2
            for ((a, b) in spread(TEETH[tooth], half * 2, long[tooth])) {
                val off = a * 2 - 1
                val x = ends[tooth] + half + off * (half - 1f)
                val corner = if (tooth == 2) 0.20f * abs(off).pow(1.5f) else 0.13f * off * off * off * off
                val far = x / ends.last()
                val turn = off * side - 0.25f
                // Rounded, with the light from the left, as on the stone.
                val light = (1 - 0.22f * turn * turn) * (1 - 0.72f * far * far)
                put(-2 + side * x, 8 - b * long[tooth] * (1 - corner), made.lip - 20 - far * far * 34, 0f, light)
            }
        }
        for ((a, b) in spread(TONGUE, 68f, 15f)) put(-2 + (a * 2 - 1) * 34 * sqrt(1 - 0.55f * b * b), 0f, made.lip - 56 + b * 38, 1f, b)
        return out
    }

    /** [many] places from 0 to 1 in a field of [wide] by [tall], spread as unevenly as the dots of the stone but never close together: each is the farthest from the others of a few tries. */
    private fun spread(many: Int, wide: Float, tall: Float): List<Pair<Float, Float>> {
        val luck = Random(many)
        val out = ArrayList<Pair<Float, Float>>(many)
        repeat(many) {
            out += List(TRIES) { luck.nextFloat() to luck.nextFloat() }.maxBy { (a, b) ->
                out.minOfOrNull { (c, d) -> ((a - c) * wide).pow(2) + ((b - d) * tall).pow(2) } ?: 0f
            }
        }
        return out
    }

    /** His gaze: a ring of light in each eye, just before the stone. */
    private fun lights() = FloatArray(EYES * 5).also { out ->
        for (n in 0 until EYES) {
            val left = n < 120
            val i = n % 120
            val a = (i * 2.399963 % 6.283185).toFloat()
            val r = if (i < 78) 9.2f + scattered(i, 0.7548) * 3.2f else if (i < 100) 4.8f else sqrt(scattered(i, 0.57)) * 2.6f
            out[n * 5] = (if (left) -72 else 76) + cos(a) * r
            out[n * 5 + 1] = (if (left) 86 else 90) + sin(a) * r
            out[n * 5 + 2] = if (left) made.eyes.first else made.eyes.second
            out[n * 5 + 3] = if (left) 0f else 1f
            out[n * 5 + 4] = if (i < 78) 1f else if (i < 100) 0.35f else 1.2f
        }
    }

    override fun move(dt: Float, now: Float, feel: Feel, fresh: Boolean) {
        if (fresh) grown = 0f
        grown = min(1f, grown + dt * 0.55f)
        time = now
        detail = feel.detail
        stones = (stoneMany * feel.detail).toInt()
        outfit.tell(dials)
        dials.set("mold", made.broad, made.curl, made.mouth)
        dials.set("fill", wider(feel.detail) * outfit.fill)
        dials.set("gather", grown * feel.whole)
        dials.set("t", now)
        dials.set("level", feel.level)
        dials.set("w", feel.hear, feel.think, feel.search, feel.speak)
        val act = feel.acting
        val shut = max(blink.go(dt, now) * (1 - act.wide), act.shut)
        dials.set("wink", act.wink)
        val say = feel.mouth
        val held = feel.poke[2]
        val (idle, hear, think, search, speak) = feel.does
        dials.set("jaw", jaw.go(max(speak * say[0] * 0.92f + hear * 0.03f, act.jaw * 0.85f), dt))
        dials.set("wide", wide.go(speak * say[1], dt))
        dials.set("pout", pout.go(max(speak * say[2] + think * 0.18f, act.pout), dt))
        dials.set("press", press.go(speak * say[3], dt))
        dials.set("bite", bite.go(speak * say[4], dt))
        dials.set("tongue", tongue.go(speak * say[5], dt))
        dials.set("smile", smile.go(idle * 0.10f + hear * 0.42f + speak * 0.06f - think * 0.25f + feel.happy * 0.75f - feel.sad * 0.6f - feel.grave * 0.2f + feel.curious * 0.15f + act.smile * 0.35f, dt))
        dials.set(
            "brow",
            brow.go(
                hear * (0.85f + 0.2f * sin(now * 1.1f)) + speak * 0.12f + search * 0.5f - think * 0.15f + feel.wow * 1.1f + feel.curious * 0.6f +
                    feel.sad * 0.45f + feel.stress * 0.55f - feel.grave * 0.3f + act.brow, dt,
            ),
        )
        dials.set("frown", frown.go(think + search * 0.3f + feel.grave * 0.8f + feel.sad * 0.45f - feel.happy * 0.2f + act.frown * 0.6f, dt))
        val rest = lid.go(think * 0.52f + idle * 0.05f - hear * 0.05f + feel.asleep * 0.55f + feel.sad * 0.22f + feel.happy * 0.14f - feel.wow * 0.12f - act.wide * 0.3f, dt)
        dials.set("lid", rest.coerceAtLeast(-0.35f).let { it + shut * (1 - it) })
        dials.set(
            "gaze",
            gazeX.go(act.look(0, held * feel.gaze[0] + (1 - held) * (think * 0.7f + search * sin(now * 1.25f + 0.8f) + idle * sin(now * 0.7f) * 0.35f)), dt),
            gazeY.go(act.look(1, held * feel.gaze[1] + (1 - held) * think * 0.9f), dt),
        )
        yaw.go(
            sin(now * 0.43f) * 0.16f * idle + hear * 0.14f - think * 0.30f + search * sin(now * 1.25f) * 0.50f + speak * sin(now * 0.9f) * 0.17f, dt,
        )
        pitch.go(
            -sin(now * 0.6f) * 0.025f + hear * 0.07f + think * 0.12f + speak * (sin(now * 2.3f) * 0.045f + feel.level * 0.055f) +
                feel.stress * 0.06f + feel.sad * 0.10f + feel.asleep * 0.10f - feel.wow * 0.05f, dt,
        )
        roll.go(hear * -0.13f + think * 0.08f + speak * sin(now * 1.1f) * 0.035f - feel.curious * 0.13f + feel.sad * 0.06f, dt)
        head.set(0f, sin(now * 0.8f) * 0.05f, 0f, pitch.at + act.pitch, yaw.at + act.yaw, roll.at + act.roll, 0.01f)
        dials.set("poke", feel.poke[0] * 100, feel.poke[1] * 100, held * 0.9f)
        dials.set("beam", if (search > 0.03f) 430 - now * 330 % 1050 else 9999f)
        tints.mix(feel.does, dials.of("tint", 3))
        dials.set("amount", 1 - idle)
    }

    override fun draw(eye: Eye, at: Place, pixel: Float, ratio: Float) {
        dials.set("pixel", pixel)
        dials.set("ratio", ratio)
        whole.set(at, head)
        gl.blend(true)
        // Every dot is a little transparent at its edge, and nothing here hides anything else, unless he wears something.
        gl.depth(test = false, write = false)
        if (outfit.dressed) gl.depth(test = true, write = true)
        stone.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, stoneDots, 0, stones)
        gl.depth(test = false, write = false)
        inner.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, innerDots, 0, INNER)
        eyes.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, eyeDots, 0, EYES)
        outfit.draw(eye, whole, dials.of("gather", 1)[0], time, detail, dials.of("jaw", 1)[0] * 45, -66f, pixel, ratio)
        gl.depth(test = false, write = false)
        air.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, airDots, 0, DUST)
    }

    override fun dots(many: Int): FloatArray {
        val bytes = files("${made.file}.dots").order(ByteOrder.LITTLE_ENDIAN)
        return front(many, stoneMany, whole = head, size) { i, spot ->
            for (k in 0..2) spot.at[k] = bytes.getShort(i * STRIDE + k * 2) / 50f
            for (k in 0..2) spot.way[k] = if (stonePaint.gone(i)) 0f else bytes.get(i * STRIDE + 8 + k) / 127f
            val b = 0.55f + 0.5f * ((bytes.get(i * STRIDE + 11).toInt() and 255) / 255f)
            spot.colour[0] = b * 0.8f
            spot.colour[1] = b * 0.88f
            spot.colour[2] = b
            stonePaint.over(i, spot.colour, b)
        }
    }

    private companion object {
        const val STRIDE = 20
        const val TONGUE = 240

        /** The dots of each tooth, from the middle to the side. */
        val TEETH = intArrayOf(84, 62, 56, 38, 26)
        val INNER = 2 * TEETH.sum() + TONGUE
        const val TRIES = 12
        const val DUST = 1500
        const val EYES = 240

        /** So far from his middle his head ends. */
        const val FAR = 415f

        /** What his stone looks like, and what it becomes when it is as light behind him. */
        const val STONE = 0xDCE6FF
        const val SHADE = 0x3C4866
    }
}

/** One dot of a figure: where it is, where its surface faces, and its colour. */
internal class Spot {
    val at = FloatArray(3)
    val way = FloatArray(3)
    val colour = FloatArray(3)
}

/** Picks up to [many] of [all] dots that face us, as [Figure.dots] wants them. [whole] is how the figure stands now. */
internal fun front(many: Int, all: Int, whole: Place, size: Float, read: (Int, Spot) -> Unit): FloatArray {
    val out = FloatArray(many * Shape.SPOT)
    val spot = Spot()
    val m = whole.m
    var n = 0
    var tries = 0
    while (n < many && tries < many * 6) {
        read((scattered(tries++, STEP_A, 0.1) * all).toInt().coerceAtMost(all - 1), spot)
        val (x, y, z) = spot.way
        if (m[2] * x + m[6] * y + m[10] * z <= 0) continue
        val at = spot.at
        val to = n++ * Shape.SPOT
        out[to] = (m[0] * at[0] + m[4] * at[1] + m[8] * at[2] + m[12]) / size
        out[to + 1] = -(m[1] * at[0] + m[5] * at[1] + m[9] * at[2] + m[13]) / size
        out[to + 2] = (m[2] * at[0] + m[6] * at[1] + m[10] * at[2] + m[14]) / size
        spot.colour.copyInto(out, to + 3)
    }
    return out.copyOf(n * Shape.SPOT)
}
