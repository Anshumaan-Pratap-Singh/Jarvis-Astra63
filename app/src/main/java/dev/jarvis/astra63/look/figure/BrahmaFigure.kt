package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.core.looks.Dye
import dev.jarvis.astra63.core.looks.Garment
import dev.jarvis.astra63.core.looks.Look
import dev.jarvis.astra63.core.looks.Part
import dev.jarvis.astra63.core.looks.Spot as WornOn
import dev.jarvis.astra63.core.looks.Wear
import dev.jarvis.astra63.core.looks.brightness
import dev.jarvis.astra63.look.figure.Input.Kind
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Brahma: one living old face under a gold crown, before a halo. His dots are smaller than Plato's, and nearly all of them
 * are where you can see them, because his face is smaller and has more in it. While he thinks, his halo becomes a lotus
 * that turns and breathes. Units are centimetres, and his eyes are near 0.
 */
internal class BrahmaFigure(private val gl: Gl, private val files: Files) : Figure {
    override val size = 23.6f
    private val dials = Dials()
    private val face = Shader(gl, files, "brahma-dots", "at", "kind", "shade", "id", "nor", "col", "g0", "g1", "g2", "g3", "g4", "dye")
    private val eyes = Shader(gl, files, "brahma-eyes", "position", "dye", "dye2")
    private val mouth = Shader(gl, files, "brahma-mouth", "position", "dye")
    private val halo = Shader(gl, files, "brahma-halo", "position", "dye")
    private val dust = Shader(gl, files, "brahma-dust", "position", "dye")
    private val air = Shader(gl, files, "brahma-air", "position")
    private val faceDots: Int
    private val faceMany: Int
    private var shown = 0

    /** His skin under what he can take off. */
    private val underDots: Int
    private val underMany: Int
    private val haloDots: Int
    private val dustDots: Int
    private val airDots: Int
    private val eyeDots: Int
    private val facePaint: Paint
    private val underPaint: Paint
    override val outfit: Outfit

    private val figure = Place()
    private val head = Place()
    private val turned = Place()
    private val ring = Place()
    private val whole = Place()
    private val part = Place()
    private val blink = Blink(1f, 2f, 4f, 5f)
    private var yaw = 0f
    private var near = 1f
    private var high = HIGH
    private var made = 0f
    private var time = 0f
    private var detail = 1f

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
        facePaint = Paint(gl, faceMany)
        val under = files("brahma-under.dots")
        underMany = under.remaining() / STRIDE
        underPaint = Paint(gl, underMany, there = false)
        val moves = List(5) { Input("g$it", if (it < 4) 4 else 2, Kind.Byte, 20 + it * 4, true) }
        val inputs = listOf(
            Input("at", 3, Kind.Short, 0), Input("kind", 1, Kind.UByte, 6), Input("shade", 1, Kind.UByte, 11, true), Input("id", 1, Kind.UShort, 16, true),
            Input("nor", 3, Kind.Byte, 8, true), Input("col", 3, Kind.UByte, 12, true),
        ) + moves
        faceDots = gl.layout(listOf(Source(gl.buffer(bytes), STRIDE, inputs), facePaint.source()))
        underDots = gl.layout(listOf(Source(gl.buffer(under), STRIDE, inputs), underPaint.source()))
        fun loose(many: Int) = FloatArray(many * 3) { scattered(it / 3, STEPS[it % 3]) }
        val haloPaint = Paint(gl, HALO)
        haloDots = gl.layout(listOf(gl.floatSource(loose(HALO).also { for (i in 0 until HALO) it[i * 3 + 1] = turn(i) }, "position" to 3), haloPaint.source()))
        val dustPaint = Paint(gl, DUST)
        dustDots = gl.layout(listOf(gl.floatSource(loose(DUST), "position" to 3), dustPaint.source()))
        airDots = gl.layout(listOf(gl.floatSource(loose(AIR), "position" to 3)))
        val eyePaint = Paint(gl, MOUTH + 2 * EYE, each = 2)
        eyeDots = gl.layout(listOf(gl.floatSource(openings(), "position" to 3), eyePaint.source()))
        outfit = Outfit(gl, files, BODY, listOf(facePaint, eyePaint, haloPaint, dustPaint, underPaint))
    }

    /** Dots spread evenly over the mouth and both eyes. The shaders fit them to the lids and lips. */
    private fun openings() = FloatArray((MOUTH + 2 * EYE) * 3) { i ->
        val dot = i / 3
        val one = (dot - MOUTH) % EYE
        when (i % 3) {
            0 -> if (dot < MOUTH) (scattered(dot, STEP_A) * 2 - 1) * 0.995f else ((one + 0.5f) / EYE * 2 - 1) * 1.74f
            1 -> if (dot < MOUTH) scattered(dot, STEP_B) else (one * 0.6180339887 % 1.0).toFloat()
            else -> if (dot < MOUTH) 0f else if (dot < MOUTH + EYE) -1f else 1f
        }
    }

    override fun coat(look: Look, ground: Int): Coat {
        val bytes = files("brahma.dots").order(ByteOrder.LITTLE_ENDIAN)
        fun kind(i: Int) = bytes.get(i * STRIDE + 6).toInt()
        val skin = files("brahma-under.dots").order(ByteOrder.LITTLE_ENDIAN)
        fun colour(from: ByteBuffer, i: Int) = List(3) { from.get(i * STRIDE + 12 + it).toInt() and 255 }
        fun bright(from: ByteBuffer, i: Int) = colour(from, i).let { (r, g, b) -> brightness((r shl 16) or (g shl 8) or b) }
        // How bright the dots of each kind are, so that another colour keeps their light and shade.
        val sums = FloatArray(KINDS)
        val counts = IntArray(KINDS)
        for (i in 0 until faceMany) if (kind(i) < KINDS) {
            sums[kind(i)] += bright(bytes, i)
            counts[kind(i)]++
        }

        val hats = look.wears.filter { it.garment.spot == WornOn.Head }
        val bareheaded = Part.Crown in look.without || hats.isNotEmpty()
        val under = Under(look.wears.filter { it.garment !== Garment.BALD }, BODY)
        val instead = look.wears.map { it.garment.name }
        val without = look.without + listOfNotNull(Part.Moustache.takeIf { instead.any { "moustache" in it } }, Part.Beard.takeIf { instead.any { "beard" in it } }, Part.Hair.takeIf { hats.any { it.garment === Garment.BALD } })
        val face = Colours.of(look, faceMany, ground) { i, dab ->
            val (x, y, z) = List(3) { bytes.getShort(i * STRIDE + it * 2) / 100f }
            val kind = kind(i)
            val part = when (kind) {
                2 -> Part.Beard
                3 -> Part.Moustache
                4 -> Part.Crown
                5 -> Part.Gems
                6 -> Part.Brows
                7 -> Part.Hair
                // His lips are the only skin that has nearly as much blue as green.
                else -> if (abs(x) < 2.5f && y > -8.8f && y < -6.5f && colour(bytes, i).let { (_, g, b) -> b > 0.8f * g }) Part.Lips else Part.Skin
            }
            dab.x = x / size
            dab.y = (y - HIGH) / size
            dab.shade = if (kind < KINDS) (bright(bytes, i) * counts[kind] / sums[kind]).coerceIn(0.5f, 1.5f) else 1f
            dab.part = part
            dab.there = part !in without && !(Part.Beard in without && bytes.get(i * STRIDE + 7).toInt() == JAW) && !(bareheaded && (kind == 4 || kind == 5) && y > CROWN) && !under.hides(x, y, z)
        }
        val openings = openings()
        val others = listOf(
            Colours.of(look, MOUTH + 2 * EYE, ground, each = 2, like = face) { i, dab ->
                val at = i / 2 * 3
                val eye = i / 2 >= MOUTH
                dab.x = (if (eye) openings[at + 2] * 3.56f + openings[at] else openings[at] * 2.3f) / size
                dab.y = (if (eye) openings[at + 1] - 0.8f - HIGH else -8f - HIGH) / size
                dab.part = if (!eye) Part.Teeth else if (i % 2 == 0) Part.Eyes else Part.Skin
            },
            Colours.of(look, HALO, ground) { i, dab ->
                val far = 0.36f + 0.8f * sqrt(scattered(i, STEPS[0]))
                dab.x = sin(turn(i)) * far
                dab.y = cos(turn(i)) * far + 0.15f
                dab.part = Part.Halo
                dab.there = Part.Halo !in look.without
            },
            Colours.of(look, DUST, ground, like = face) { i, dab ->
                val far = scattered(i, STEPS[1]).let { it * it }
                dab.x = sin(scattered(i, STEPS[0]) * 6.28318f) * 0.8f
                dab.y = -0.6f - 0.4f * far
                dab.part = Part.Skin
            },
            Colours.of(look, underMany, ground, like = face) { i, dab ->
                val (x, y, z) = List(3) { skin.getShort(i * STRIDE + it * 2) / 100f }
                dab.x = x / size
                dab.y = (y - HIGH) / size
                dab.shade = (bright(skin, i) * counts[1] / sums[1]).coerceIn(0.5f, 1.5f)
                dab.part = Part.Skin
                dab.there = !under.hides(x, y, z) && when (skin.get(i * STRIDE + 7).toInt()) {
                    LIP -> Part.Moustache in without
                    JAW -> Part.Beard in without
                    else -> bareheaded
                }
            },
        )
        // Long white hair on the top of his head only shows without his crown.
        val hair = if (bareheaded && Part.Hair !in without) listOf(sewn(Wear(Garment.UNDER_CROWN, look.dyes[Part.Hair] ?: look.dyes[Part.All]), BODY, Under(hats, BODY))) else emptyList()
        val worn = look.wears.filter { it.garment !== Garment.BALD }.map { sewn(it, BODY) } + hair
        return Coat(look, ground, listOf(face) + others, worn) { (it - HIGH) / size }
    }

    override fun move(dt: Float, now: Float, feel: Feel, fresh: Boolean) {
        val (idle, hear, think, search, speak) = feel.does
        val chant = feel.chant
        val level = feel.level
        val held = feel.poke[2]
        val act = feel.acting
        if (fresh) made = 0f
        made = min(1f, made + dt * 0.5f)
        time = now
        detail = feel.detail
        dials.set("gather", made * feel.whole)
        dials.set("t", now)
        dials.set("level", level)
        dials.set("w", hear, think, search, speak)
        dials.set("chant", chant)
        dials.set("floor_", feel.floor)

        yaw += (sin(now * 0.33f) * 0.13f * idle + sin(now * 0.5f) * 0.06f * (1 - idle) - yaw) * (1 - kotlin.math.exp(-dt * 9))
        val soft = 1 - kotlin.math.exp(-dt * 2.6f)
        near += (1 + hear * 0.10f + speak * 0.12f + chant * 0.04f + think * 0.02f + search * 0.02f - near) * soft
        high += (HIGH - (hear + speak) * 1.2f - chant * 0.8f - high) * soft
        figure.set(0f, -high * near, 0f, 0.01f, yaw, 0f, near)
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
            sin(now * 0.7f) * 0.012f + think * (0.05f + 0.02f * sin(now * 1.5f)) + nods * (sin(now * 2.3f) * 0.025f + level * 0.03f) + hear * 0.05f +
                feel.stress * 0.055f + feel.sad * 0.08f - feel.wow * 0.04f + act.pitch,
            search * sin(now * 0.8f) * 0.30f + speak * sin(now * 0.9f) * 0.09f + hear * 0.05f + act.yaw,
            hear * -0.05f + speak * sin(now * 1.1f) * 0.02f - feel.curious * 0.09f + act.roll,
        )
        turned.set(figure, head)
        // Small enough that every dot can be seen on its own, as on Plato. Larger ones ran together into a solid face.
        shown = (faceMany * feel.detail).toInt()
        outfit.tell(dials)
        dials.set("fill", FILL * wider(feel.detail) * outfit.fill * (1 + 0.25f * outfit.pale))
        dials.set("near", 1f)
        dials.set("fine", 0.6f * outfit.fill.coerceAtMost(1.4f) * (1 + 0.6f * outfit.pale))
        dials.set("veda", 1f, 0.827f, 0.302f)
        dials.set("beam", if (search > 0.03f) 28 - now * 34 % 78 else 9999f)
        dials.set("poke", feel.poke[0] / near, feel.poke[1] / near + high, held * idle * 0.8f)
    }

    override fun draw(eye: Eye, at: Place, pixel: Float, ratio: Float) {
        dials.set("pixel", pixel)
        dials.set("ratio", ratio)
        gl.blend(true)
        // He is made of nothing but dots. His halo leaves out the place behind his head, so it never shows between them.
        gl.depth(test = false, write = false)
        whole.set(at, ring)
        halo.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, haloDots, 0, HALO)

        whole.set(at, turned)
        // What he wears must not be seen through his eyes and his mouth.
        if (outfit.dressed) gl.depth(test = true, write = true)
        mouth.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, eyeDots, 0, MOUTH)
        eyes.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, eyeDots, MOUTH, 2 * EYE)
        gl.depth(test = true, write = false)
        dust.use(dials, eye, part.set(at, figure))
        gl.draw(Gl.Shape.Points, dustDots, 0, DUST)
        gl.depth(test = true, write = true)
        face.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, faceDots, 0, shown)
        if (!outfit.look.plain || outfit.busy) gl.draw(Gl.Shape.Points, underDots, 0, (underMany * detail).toInt())
        outfit.draw(eye, whole, dials.of("gather", 1)[0], time, detail, dials.of("jaw", 1)[0] * 3.95f, -7.4f, pixel, ratio)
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
                spot.way[k] = if (facePaint.gone(i)) 0f else bytes.get(from + 8 + k) / 127f
                spot.colour[k] = (bytes.get(from + 12 + k).toInt() and 255) / 255f
            }
            facePaint.over(i, spot.colour)
        }
    }

    private companion object {
        const val STRIDE = 40
        const val FILL = 0.98f
        const val HALO = 4_500
        const val DUST = 1_200
        const val AIR = 480

        /** The dots of each eye and of the open mouth. */
        const val EYE = 600
        const val MOUTH = 2_228

        /** How far before his neck his face is. */
        const val DEEP = 6f
        val STEPS = doubleArrayOf(STEP_A, STEP_B, STEP_C)

        /** So far below his eyes the middle of the picture is. */
        const val HIGH = 2.5f

        /** The kinds of dots in the file go up to here, and those of his crown begin so far up. */
        const val KINDS = 8
        const val CROWN = 0.5f

        /** What says of a dot of his skin that it lies under his moustache or his beard. The others are the top of his head. On his face the beard has whitened some, which go with it. */
        const val LIP = 2
        const val JAW = 3

        val BODY = Body(
            mapOf(
                WornOn.Head to Fit(0f, 6.8f, 0.8f, 9.4f, 9.4f, 10.4f), WornOn.Eyes to Fit(0f, -0.27f, 9.7f, 3.56f), WornOn.Nose to Fit(0f, -4.2f, 11.6f, 1.6f),
                WornOn.Mouth to Fit(0f, -7.4f, 10.4f, 2.3f), WornOn.Ears to Fit(0f, -1f, 0f, 9.8f), WornOn.Neck to Fit(0f, -19f, 10.6f, 4.4f),
            ),
            ears = 2.62, reach = 20f, skull = Fit(0f, 1.5f, 0f, 7.2f, 10f, 8.4f), scalp = Fit(0f, 6.1f, 0.2f, 7.6f, 9.2f, 9.7f),
        )

        /** Which way from his middle dot [i] of his halo is. */
        fun turn(i: Int) = (i * 2.399963 % 6.283185).toFloat()
    }
}
