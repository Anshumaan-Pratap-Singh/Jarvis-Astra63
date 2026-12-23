package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.look.figure.Input.Kind
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Brahma: one living old face under a gold crown, before a halo, in as many dots as Plato. While he thinks, his
 * halo becomes a lotus that turns and breathes. Units are centimetres, and his eyes are near 0.
 */
internal class BrahmaFigure(private val gl: Gl, private val files: Files) : Figure {
    override val size = 23.6f
    private val dials = Dials()
    private val face = Shader(gl, files, "brahma-dots", "at", "kind", "depth", "shade", "id", "nor", "col", "g0", "g1", "g2", "g3", "g4")
    private val inside = Shader(gl, files, "brahma-inside", "at", "drop", "draw", "purse")
    private val eyes = Shader(gl, files, "brahma-eyes", "position")
    private val mouth = Shader(gl, files, "brahma-mouth", "position")
    private val halo = Shader(gl, files, "brahma-halo", "position")
    private val sun = Shader(gl, files, "brahma-sun", "position")
    private val dust = Shader(gl, files, "brahma-dust", "position")
    private val air = Shader(gl, files, "brahma-air", "position")
    private val faceDots: Int
    private val faceMany: Int
    private val block: Int
    private val blockCorners: Int
    private val haloDots: Int
    private val dustDots: Int
    private val airDots: Int
    private val plane: Int
    private val eyeDots: Int

    private val figure = Place()
    private val head = Place()
    private val turned = Place()
    private val ring = Place()
    private val glow = Place()
    private val whole = Place()
    private val part = Place()
    private val blink = Blink(1f, 2f, 4f, 5f)
    private var yaw = 0f
    private var near = 1f
    private var high = 2.5f
    private var made = 0f
    private var share = 1f

    private val jaw = Limb(40f)
    private val pout = Limb(40f)
    private val press = Limb(40f)
    private val bite = Limb(40f)
    private val tongue = Limb(40f)
    private val smile = Limb(40f)
    private val brow = Limb(5f)
    private val lid = Limb(5f, 0.1f)
    private val own = Limb(5f)
    private val gazeX = Limb(8f)
    private val gazeY = Limb(8f)

    init {
        val bytes = files("brahma.dots")
        faceMany = bytes.remaining() / STRIDE
        val moves = List(5) { Input("g$it", if (it < 4) 4 else 2, Kind.Byte, 20 + it * 4, true) }
        faceDots = gl.layout(
            listOf(
                Source(
                    gl.buffer(bytes), STRIDE,
                    listOf(
                        Input("at", 3, Kind.Short, 0), Input("kind", 1, Kind.UByte, 6), Input("depth", 1, Kind.UByte, 7, true), Input("shade", 1, Kind.UByte, 11, true), Input("id", 1, Kind.UShort, 16, true),
                        Input("nor", 3, Kind.Byte, 8, true), Input("col", 3, Kind.UByte, 12, true),
                    ) + moves,
                )
            )
        )
        val solid = files("brahma.block").order(ByteOrder.LITTLE_ENDIAN)
        val points = solid.getInt(0)
        blockCorners = solid.getInt(4)
        fun piece(from: Int, many: Int) = solid.duplicate().apply { position(from); limit(from + many) }.slice()
        block = gl.layout(
            listOf(
                Source(
                    gl.buffer(piece(8, points * 20)), 20,
                    listOf(Input("at", 3, Kind.Short, 0)) + listOf("drop", "draw", "purse").mapIndexed { i, name -> Input(name, 3, Kind.Byte, 8 + i * 4, true) },
                )
            ),
            gl.buffer(piece(8 + points * 20, blockCorners * 2), corners = true),
        )
        fun loose(many: Int) = FloatArray(many * 3) { scattered(it / 3, STEPS[it % 3]) }
        haloDots = gl.layout(listOf(gl.floatSource(loose(HALO).also { for (i in 0 until HALO) it[i * 3 + 1] = (i * 2.399963 % 6.283185).toFloat() }, "position" to 3)))
        dustDots = gl.layout(listOf(gl.floatSource(loose(DUST), "position" to 3)))
        airDots = gl.layout(listOf(gl.floatSource(loose(AIR), "position" to 3)))
        plane = gl.layout(listOf(gl.floatSource(floatArrayOf(-34f, -34f, 34f, -34f, -34f, 34f, 34f, 34f), "position" to 2)))
        // Dots spread evenly over the mouth and both eyes. The shaders fit them to the lids and lips.
        eyeDots = gl.layout(listOf(gl.floatSource(FloatArray((MOUTH + 2 * EYE) * 3) { i ->
            val dot = i / 3
            val many = if (dot < MOUTH) MOUTH else EYE
            val one = if (dot < MOUTH) dot else (dot - MOUTH) % EYE
            when (i % 3) {
                0 -> ((one + 0.5f) / many * 2 - 1) * if (dot < MOUTH) 0.995f else 1.74f
                1 -> (one * 0.6180339887 % 1.0).toFloat()
                else -> if (dot < MOUTH) 0f else if (dot < MOUTH + EYE) -1f else 1f
            }
        }, "position" to 3)))
    }

    override fun move(dt: Float, now: Float, feel: Feel, fresh: Boolean) {
        val (idle, hear, think, search, speak) = feel.does
        val chant = feel.chant
        val level = feel.level
        val held = feel.poke[2]
        val act = feel.acting
        if (fresh) made = 0f
        made = min(1f, made + dt * 0.5f)
        dials.set("gather", made * feel.whole)
        dials.set("t", now)
        dials.set("level", level)
        dials.set("w", hear, think, search, speak)
        dials.set("chant", chant)
        dials.set("floor_", feel.floor)

        yaw += (feel.turn[0] + sin(now * 0.33f) * 0.13f * idle + sin(now * 0.5f) * 0.06f * (1 - idle) - yaw) * (1 - kotlin.math.exp(-dt * 9))
        val soft = 1 - kotlin.math.exp(-dt * 2.6f)
        near += (1 + hear * 0.10f + speak * 0.12f + chant * 0.04f + think * 0.02f + search * 0.02f - near) * soft
        high += (2.5f - (hear + speak) * 1.2f - chant * 0.8f - high) * soft
        figure.set(0f, -high * near, 0f, feel.turn[1] * 0.7f + 0.01f, yaw, 0f, near)
        ring.set(0f, -high * near, 0f, wide = near)

        // Each sound shapes the lips, jaw and tongue.
        val talks = max(speak, chant)
        val said = feel.mouth
        fun lips(i: Int) = said[i] * talks
        dials.set("jaw", jaw.go(max(lips(0) * 0.60f, act.jaw * 0.55f), dt))
        dials.set("pout", pout.go(max(lips(2) * 0.80f, act.pout), dt))
        dials.set("press", press.go(lips(3), dt))
        dials.set("bite", bite.go(lips(4), dt))
        dials.set("tongue", tongue.go(lips(5), dt))
        dials.set("smile", smile.go(lips(1) * 0.95f + (1 - talks) * 0.06f + think * 0.10f + hear * 0.20f + feel.happy * 0.75f + feel.curious * 0.12f - feel.sad * 0.25f + act.smile * 0.35f, dt))
        dials.set("brow", brow.go(hear * 0.8f + speak * 0.05f + search * 0.45f + chant * 0.3f + feel.wow + feel.curious * 0.5f + feel.sad * 0.35f + feel.stress * 0.5f - feel.grave * 0.45f + act.brow - act.frown * 0.5f, dt))
        val rest = lid.go(
            think * (0.80f + 0.05f * sin(now * 1.5f)) + chant * 0.72f + idle * 0.22f + speak * 0.17f + hear * 0.06f + search * 0.10f + feel.asleep * 0.55f +
                feel.sad * 0.22f + feel.grave * 0.08f + feel.happy * 0.10f - feel.wow * 0.16f - act.wide * 0.45f, dt,
        )
        val shut = max(blink.go(dt, now) * (1 - act.wide), act.shut)
        dials.set("wink", act.wink)
        dials.set("lid", (rest + shut * (1 - rest)).coerceIn(0f, 1f))
        dials.set("own", own.go(min(1f, speak * level + chant * (0.4f + 0.6f * level)), dt))
        dials.set(
            "gaze",
            gazeX.go(act.look(0, search * sin(now * 1.1f) + (1 - search) * (held * feel.gaze[0] + (1 - held) * sin(now * 0.6f) * 0.10f)), dt),
            gazeY.go(act.look(1, search * kotlin.math.cos(now * 0.9f) * 0.6f + held * feel.gaze[1]), dt),
        )
        dials.set("strength", own.at * (0.35f + 0.65f * min(1f, jaw.at * 3.4f)))

        val nods = talks
        head.set(
            0f, sin(now * 1.15f) * 0.12f, DEEP,
            sin(now * 0.7f) * 0.012f + think * (0.05f + 0.02f * sin(now * 1.5f)) + nods * (sin(now * 2.3f) * 0.025f + level * 0.03f) + hear * 0.05f - held * feel.gaze[1] * 0.10f +
                feel.stress * 0.055f + feel.sad * 0.08f - feel.wow * 0.04f + act.pitch,
            search * sin(now * 0.8f) * 0.30f + held * feel.gaze[0] * 0.22f + speak * sin(now * 0.9f) * 0.09f + hear * 0.05f + act.yaw,
            hear * -0.05f + speak * sin(now * 1.1f) * 0.02f - feel.curious * 0.09f + act.roll,
        )
        turned.set(figure, head)
        share = 0.1f + 0.9f * feel.share
        // Fewer dots are larger ones, so that his skin stays whole.
        dials.set("fill", min(2.6f, (faceMany / 176000f * share).pow(-0.46f)))
        dials.set("near", 1 / sqrt(share))
        dials.set("fine", 1f)
        dials.set("veda", 1f, 0.827f, 0.302f)
        dials.set("beam", if (search > 0.03f) 28 - now * 34 % 78 else 9999f)
        dials.set("poke", feel.poke[0] / near, feel.poke[1] / near + high, held * idle * 0.8f)
    }

    override fun draw(eye: Eye, at: Place, pixel: Float, ratio: Float) {
        dials.set("pixel", pixel)
        dials.set("ratio", ratio)
        gl.blend(true)
        // His head keeps what is behind it from showing between the dots of his face. It has no colour of its own.
        gl.depth(test = true, write = true)
        inside.use(dials, eye, part.set(at, turned))
        gl.corners(block, blockCorners)
        gl.depth(test = true, write = false)
        whole.set(at, ring)
        sun.use(dials, eye, part.set(whole, glow.set(0f, 6f, -15.6f)))
        gl.draw(Gl.Shape.Strip, plane, 0, 4)
        halo.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, haloDots, 0, (HALO * share).toInt())

        whole.set(at, turned)
        gl.depth(test = false, write = false)
        mouth.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, eyeDots, 0, MOUTH)
        eyes.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, eyeDots, MOUTH, 2 * EYE)
        gl.depth(test = true, write = false)
        dust.use(dials, eye, part.set(at, figure))
        gl.draw(Gl.Shape.Points, dustDots, 0, (DUST * share).toInt())
        gl.depth(test = true, write = true)
        face.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, faceDots, 0, (faceMany * share).toInt())
        gl.depth(test = true, write = false)
        air.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, airDots, 0, AIR)
    }

    override fun dots(many: Int): FloatArray {
        val bytes = files("brahma.dots").order(ByteOrder.LITTLE_ENDIAN)
        return front(many, faceMany, turned, size) { i, spot ->
            val from = i * STRIDE
            for (k in 0..2) {
                spot.at[k] = bytes.getShort(from + k * 2) / 100f
                spot.way[k] = bytes.get(from + 8 + k) / 127f
                spot.colour[k] = (bytes.get(from + 12 + k).toInt() and 255) / 255f
            }
        }
    }

    private companion object {
        const val STRIDE = 40
        const val HALO = 4_500
        const val DUST = 1_200
        const val AIR = 480

        /** The dots of each eye and of the open mouth. Together they are as many as those of the file that stay hidden. */
        const val EYE = 600
        const val MOUTH = 2_228

        /** How far before his neck his face is. */
        const val DEEP = 6f
        val STEPS = doubleArrayOf(STEP_A, STEP_B, STEP_C)
    }
}
