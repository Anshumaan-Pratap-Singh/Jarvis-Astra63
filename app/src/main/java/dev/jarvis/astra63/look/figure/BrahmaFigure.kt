package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.look.figure.Input.Kind
import java.nio.ByteOrder
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Brahma: one living old face under a gold crown, before a halo, in as many dots as Plato. While he thinks he recites
 * the Rigveda to himself. Units are centimetres, and his eyes are near 0.
 */
internal class BrahmaFigure(private val gl: Gl, private val files: Files) : Figure {
    override val size = 23.6f
    private val dials = Dials()
    private val face = Shader(gl, files, "brahma-dots", "at", "kind", "depth", "shade", "id", "nor", "col", "g0", "g1", "g2", "g3", "g4")
    private val inside = Shader(gl, files, "brahma-inside", "at", "drop", "draw", "purse")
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

    private val figure = Place()
    private val head = Place()
    private val turned = Place()
    private val ring = Place()
    private val glow = Place()
    private val whole = Place()
    private val part = Place()
    private val blink = Blink(1f, 2f, 4f, 5f)
    private val recited = FloatArray(6)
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
    }

    override fun move(dt: Float, now: Float, feel: Feel, fresh: Boolean) {
        val (idle, hear, think, search, speak) = feel.does
        val chant = feel.chant
        val level = feel.level
        val held = feel.poke[2]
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

        // His verse, a hymn, or an answer. Each sound shapes the lips, jaw and tongue.
        Verse.at(now % Verse.END, recited)
        val talks = max(speak, chant)
        val said = feel.mouth
        fun mouth(i: Int) = said[i] * talks + recited[i] * think * 0.9f
        dials.set("jaw", jaw.go(mouth(0) * 0.60f, dt))
        dials.set("pout", pout.go(mouth(2) * 0.80f, dt))
        dials.set("press", press.go(mouth(3), dt))
        dials.set("bite", bite.go(mouth(4), dt))
        dials.set("tongue", tongue.go(mouth(5), dt))
        dials.set("smile", smile.go(mouth(1) * 0.95f + (1 - max(talks, think)) * 0.06f + hear * 0.20f + feel.happy * 0.75f + feel.curious * 0.12f - feel.sad * 0.25f, dt))
        dials.set("brow", brow.go(hear * 0.8f + speak * 0.05f + search * 0.45f + chant * 0.3f + feel.wow + feel.curious * 0.5f + feel.sad * 0.35f + feel.stress * 0.5f - feel.grave * 0.45f, dt))
        val rest = lid.go(
            think * 0.92f + chant * 0.72f + idle * 0.22f + speak * 0.17f + hear * 0.06f + search * 0.10f + feel.asleep * 0.55f +
                feel.sad * 0.22f + feel.grave * 0.08f + feel.happy * 0.10f - feel.wow * 0.16f, dt,
        )
        val shut = blink.go(dt, now)
        dials.set("lid", (rest + shut * (1 - rest)).coerceIn(0f, 1f))
        dials.set("own", own.go(min(1f, speak * level + think * (0.35f + 0.55f * recited[0]) + chant * (0.4f + 0.6f * level)), dt))
        dials.set(
            "gaze",
            gazeX.go(search * sin(now * 1.1f) + (1 - search) * (held * feel.gaze[0] + (1 - held) * sin(now * 0.6f) * 0.10f), dt),
            gazeY.go(search * kotlin.math.cos(now * 0.9f) * 0.6f + held * feel.gaze[1], dt),
        )
        dials.set("strength", own.at * (0.35f + 0.65f * min(1f, jaw.at * 3.4f)))

        val nods = max(talks, think * 0.5f)
        head.set(
            0f, sin(now * 1.15f) * 0.12f, DEEP,
            sin(now * 0.7f) * 0.012f + nods * (sin(now * 2.3f) * 0.025f + level * 0.03f) + hear * 0.05f - held * feel.gaze[1] * 0.10f +
                feel.stress * 0.055f + feel.sad * 0.08f - feel.wow * 0.04f,
            search * sin(now * 0.8f) * 0.30f + held * feel.gaze[0] * 0.22f + speak * sin(now * 0.9f) * 0.09f + hear * 0.05f,
            hear * -0.05f + speak * sin(now * 1.1f) * 0.02f - feel.curious * 0.09f,
        )
        turned.set(figure, head)
        share = 0.1f + 0.9f * feel.share
        // Fewer dots are larger ones, so that his skin stays whole.
        dials.set("fill", min(2.6f, (faceMany / 156000f * share).pow(-0.46f)))
        dials.set("near", 1 / sqrt(share))
        dials.set("veda", 1f, 0.827f, 0.302f)
        dials.set("beam", if (search > 0.03f) 28 - now * 34 % 78 else 9999f)
        dials.set("poke", feel.poke[0] / near, feel.poke[1] / near + high, held * idle * 0.8f)
    }

    override fun draw(eye: Eye, at: Place, pixel: Float, ratio: Float) {
        dials.set("pixel", pixel)
        dials.set("ratio", ratio)
        gl.blend(true)
        gl.depth(test = false, write = false)
        whole.set(at, ring)
        sun.use(dials, eye, part.set(whole, glow.set(0f, 6f, -15.6f)))
        gl.draw(Gl.Shape.Strip, plane, 0, 4)
        halo.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, haloDots, 0, (HALO * share).toInt())

        // Soft colour between the dots. It also hides the far side of his crown and hair.
        gl.depth(test = true, write = true)
        whole.set(at, turned)
        inside.use(dials, eye, whole)
        gl.corners(block, blockCorners)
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

        /** How far before his neck his face is. */
        const val DEEP = 6f
        val STEPS = doubleArrayOf(STEP_A, STEP_B, STEP_C)
    }
}

/** The opening line of the Rigveda, "agnim īḷe purohitaṃ yajñasya devam ṛtvijam", as a mouth forms it. */
private object Verse {
    const val END = 6.405f

    /** For each sound its moment and then six numbers as in [Feel.mouth]. */
    private val CUES = floatArrayOf(
        0f, 0f, 0f, 0f, 0f, 0f, 0f,
        0.131f, 0.42f, 0.1f, 0.1f, 0f, 0f, 0f,
        0.251f, 0.24f, 0.16f, 0f, 0f, 0f, 0f,
        0.353f, 0.24f, 0.34f, 0f, 0f, 0f, 0.92f,
        0.476f, 0.26f, 0.62f, 0f, 0f, 0f, 0.1f,
        0.615f, 0f, 0.02f, 0.04f, 1f, 0f, 0f,
        0.874f, 0.26f, 1f, 0f, 0f, 0f, 0.12f,
        1.084f, 0.48f, 0.28f, 0f, 0f, 0f, 1f,
        1.26f, 0.44f, 0.52f, 0f, 0f, 0f, 0.05f,
        1.474f, 0.26f, 1f, 0f, 0f, 0f, 0.12f,
        1.732f, 0f, 0.02f, 0.04f, 1f, 0f, 0f,
        1.924f, 0.2f, 0f, 1f, 0f, 0f, 0f,
        2.107f, 0.2f, 0f, 0.45f, 0f, 0f, 0.2f,
        2.288f, 0.56f, 0f, 0.7f, 0f, 0f, 0f,
        2.456f, 0.24f, 0.16f, 0f, 0f, 0f, 0f,
        2.576f, 0.26f, 0.62f, 0f, 0f, 0f, 0.1f,
        2.7f, 0.24f, 0.34f, 0f, 0f, 0f, 0.92f,
        2.824f, 0.42f, 0.1f, 0.1f, 0f, 0f, 0f,
        2.962f, 0f, 0.02f, 0.04f, 1f, 0f, 0f,
        3.169f, 0.26f, 0.62f, 0f, 0f, 0f, 0.1f,
        3.311f, 0.42f, 0.1f, 0.1f, 0f, 0f, 0f,
        3.454f, 0.16f, 0f, 0.6f, 0f, 0f, 0.15f,
        3.578f, 0.24f, 0.34f, 0f, 0f, 0f, 0.92f,
        3.701f, 0.42f, 0.1f, 0.1f, 0f, 0f, 0f,
        3.836f, 0.1f, 0.5f, 0f, 0f, 0f, 0.2f,
        3.971f, 0.26f, 0.62f, 0f, 0f, 0f, 0.1f,
        4.114f, 0.42f, 0.1f, 0.1f, 0f, 0f, 0f,
        4.305f, 0.24f, 0.34f, 0f, 0f, 0f, 0.92f,
        4.448f, 0.44f, 0.52f, 0f, 0f, 0f, 0.05f,
        4.661f, 0.26f, 1f, 0f, 0f, 0f, 0.12f,
        4.853f, 0.1f, 0.2f, 0f, 0f, 1f, 0f,
        4.991f, 0.42f, 0.1f, 0.1f, 0f, 0f, 0f,
        5.13f, 0f, 0.02f, 0.04f, 1f, 0f, 0f,
        5.325f, 0.2f, 0f, 0.45f, 0f, 0f, 0.2f,
        5.438f, 0.24f, 0.34f, 0f, 0f, 0f, 0.92f,
        5.558f, 0.1f, 0.2f, 0f, 0f, 1f, 0f,
        5.696f, 0.26f, 0.62f, 0f, 0f, 0f, 0.1f,
        5.839f, 0.16f, 0f, 0.6f, 0f, 0f, 0.15f,
        5.981f, 0.42f, 0.1f, 0.1f, 0f, 0f, 0f,
        6.12f, 0f, 0.02f, 0.04f, 1f, 0f, 0f,
        6.375f, 0f, 0f, 0f, 0f, 0f, 0f,
    )

    fun at(time: Float, to: FloatArray) {
        // Lips start each sound a little early, as real ones do.
        val now = time + 0.035f
        var i = 0
        while (i < CUES.size - 14 && CUES[i + 7] <= now) i += 7
        val k = ((now - CUES[i]) / (CUES[i + 7] - CUES[i])).coerceIn(0f, 1f)
        val soft = k * k * (3 - 2 * k)
        for (n in 0..5) to[n] = CUES[i + 1 + n] + (CUES[i + 8 + n] - CUES[i + 1 + n]) * soft
    }
}
