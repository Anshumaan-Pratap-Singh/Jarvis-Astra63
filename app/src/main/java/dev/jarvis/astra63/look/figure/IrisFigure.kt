package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.core.looks.Look
import dev.jarvis.astra63.core.looks.Part
import dev.jarvis.astra63.core.looks.Pattern
import dev.jarvis.astra63.core.looks.Spot as WornOn
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Iris: an eye made of thousands of fibres round a glass pupil. */
internal class IrisFigure(private val gl: Gl, files: Files) : Figure {
    override val size = 1.72f
    override val shrinks = true
    private val dials = Dials()
    private val fibre = Shader(gl, files, "iris-fibres", "position", "a", "h", "dye", "dye2")
    private val glass = Shader(gl, files, "iris-lens", "position")
    private val rod = Shader(gl, files, "iris-rods", "end", "a", "dye")
    private val bead = Shader(gl, files, "iris-beads", "end", "a", "dye")
    private val dark = Shader(gl, files, "iris-shadow", "position")
    private val fibres: Int
    private val roots: Int
    private var many = FIBRES
    private val lens: Int
    private val lensCorners: Int
    private val pins: Int
    private val beads: Int
    private val shadow: Int
    private val fibrePaint = Paint(gl, FIBRES, each = 2)
    override val outfit: Outfit

    private val body = Place()
    private val all = Place()
    private val part = Place()
    private val whole = Place()
    private val ball = Place()
    private val tints = Tints(0xe89c14, 0x078c86, 0x7a4dff, 0x2a7fff, 0xff5233)
    private var open = 0.42f
    private var spin = 0f
    private var scan = 0f
    private var lid = 1f
    private var next = 3f
    private var glance = 0f
    private var time = 0f
    private var there = 1f
    private var detail = 1f
    private val look = FloatArray(2)
    private val sees = FloatArray(2)
    private val goal = FloatArray(2)

    init {
        val strip = FloatArray((STEPS + 1) * 4) { if (it % 2 == 0) (if (it % 4 == 0) -1f else 1f) else (it / 4).toFloat() / STEPS }
        val order = IntArray(STEPS * 6) { it / 6 * 2 + intArrayOf(0, 1, 2, 1, 3, 2)[it % 6] }
        val each = gl.floatSource(seeds(FIBRES), "a" to 1, "h" to 4, each = true)
        roots = each.buffer
        fibres = gl.layout(listOf(gl.floatSource(strip, "position" to 2), each, fibrePaint.source(copies = true)), gl.buffer(shorts(order), corners = true))

        // The part of a ball that shows from the front.
        val points = FloatArray((ROUND + 1) * (DEEP + 1) * 3)
        for (y in 0..DEEP) for (x in 0..ROUND) {
            val a = 2 * PI * x / ROUND
            val b = 1.25 * y / DEEP
            val i = (y * (ROUND + 1) + x) * 3
            points[i] = (-cos(a) * sin(b)).toFloat()
            points[i + 1] = cos(b).toFloat()
            points[i + 2] = (sin(a) * sin(b)).toFloat()
        }
        val faces = IntArray(ROUND * DEEP * 6) {
            val at = it / 6 / ROUND * (ROUND + 1) + it / 6 % ROUND
            at + intArrayOf(1, 0, ROUND + 2, 0, ROUND + 1, ROUND + 2)[it % 6]
        }
        lens = gl.layout(listOf(gl.floatSource(points, "position" to 3)), gl.buffer(shorts(faces), corners = true))
        lensCorners = faces.size

        val pinPaint = Paint(gl, PINS * 2)
        pins = gl.layout(listOf(gl.floatSource(FloatArray(PINS * 4) { if (it % 2 == 0) (it / 2 % 2).toFloat() else it / 4 * 6.28318f / PINS }, "end" to 1, "a" to 1), pinPaint.source()))
        val beadPaint = Paint(gl, PINS)
        beads = gl.layout(listOf(gl.floatSource(FloatArray(PINS * 2) { if (it % 2 == 0) 1f else it / 2 * 6.28318f / PINS }, "end" to 1, "a" to 1), beadPaint.source()))
        outfit = Outfit(gl, files, BODY, listOf(fibrePaint, pinPaint, beadPaint))
        shadow = gl.layout(listOf(gl.floatSource(floatArrayOf(-3f, -3f, 3f, -3f, -3f, 3f, 3f, 3f), "position" to 2)))
    }

    /** Which way from the middle fibre [i] grows. */
    private fun turn(i: Int) = (i * 2.399963 % 6.283185).toFloat()

    override fun coat(look: Look, ground: Int): Coat {
        fun Dab.set(turn: Float, far: Float) {
            x = cos(turn) * far
            y = sin(turn) * far
        }
        // Each fibre has one colour at its root and one at its tip. With rings the whole of it has that of its tip, because
        // the steep ones end nearer to the middle and lie over the flat ones there.
        val rings = look.dyes[Part.All]?.pattern == Pattern.Rings
        val fibres = Colours.of(look, FIBRES, ground, each = 2) { i, dab -> dab.set(turn(i / 2), if (i % 2 == 0 && !rings) 0.28f else 0.86f - 0.40f * (i / 2f / FIBRES)) }
        val pins = List(2) { which -> Colours.of(look, PINS * (2 - which), ground, like = fibres) { i, dab -> dab.set((if (which == 0) i / 2 else i) * 6.28318f / PINS, 0.92f) } }
        return Coat(look, ground, listOf(fibres) + pins, look.wears.map { sewn(it, BODY) }) { it / size }
    }

    /** Where [many] fibres grow, from the flattest to the steepest, and what makes each of them a little different. There is always room for all. */
    private fun seeds(many: Int) = FloatArray(FIBRES * 5).also {
        for (i in 0 until many) {
            it[i * 5] = turn(i)
            it[i * 5 + 1] = (i + 0.5f) / many
            for ((k, step) in doubleArrayOf(STEP_A, STEP_B, STEP_C).withIndex()) it[i * 5 + 2 + k] = scattered(i, step, 0.137)
        }
    }

    override fun move(dt: Float, now: Float, feel: Feel, fresh: Boolean) {
        val act = feel.acting
        val wanted = (FIBRES * feel.detail).toInt()
        if (wanted != many) {
            many = wanted
            gl.change(roots, floats(seeds(many)))
        }
        outfit.tell(dials)
        feel.behind.copyInto(dials.of("behind", 3))
        time = now
        dials.set("fill", wider(feel.detail) * outfit.fill)
        dials.set("t", now)
        dials.set("level", feel.level)
        dials.set("w", feel.hear, feel.think, feel.search, feel.speak)
        spin += dt * (feel.think * 0.55f + feel.search * 0.06f)
        scan = (scan + dt * 2.3f * feel.search) % 6.28318f
        dials.set("spin", spin)
        dials.set("scan", scan)

        // It blinks: the fibres close over the lens and open again.
        next -= dt
        if (next < 0) {
            next = 2.5f + abs(sin(now * 12.9f)) * 4
            lid = 0f
        }
        lid = min(1f, lid + dt * 4.4f)
        val shut = 1 - sin(PI.toFloat() * lid) * 0.86f * (1 - feel.think * 0.5f) * (1 - act.wide)
        val say = feel.mouth
        val wide = 0.42f + feel.hear * (0.12f + feel.level * 0.05f) - feel.think * 0.13f - feel.search * 0.05f +
            feel.speak * (say[0] * 0.13f - say[2] * 0.07f - say[3] * 0.10f) + feel.wow * 0.10f + feel.happy * 0.03f -
            feel.grave * 0.05f - feel.asleep * 0.16f - feel.sad * 0.05f + sin(now * 0.9f) * 0.008f
        val asked = max(act.shut, abs(act.wink))
        dials.set("happy", feel.happy * 0.6f + act.smile * 0.4f)
        dials.set("low", (feel.sad + feel.grave * 0.6f + act.frown * 0.4f).coerceAtMost(1f))
        open += ((wide + act.wide * 0.16f) * shut * (1 - asked * 0.9f) - open) * min(1f, dt * 22)
        dials.set("open", open)

        // When it searches it looks about. Only the lens looks at a finger, and nothing else of it turns.
        glance -= dt
        if (glance < 0) {
            val seeks = feel.search > 0.5f
            glance = if (seeks) 0.45f else 2.2f
            goal[0] = if (seeks) sin(now * 7.3f) * 0.5f else if (feel.think > 0.5f) 0.22f else sin(now * 3.1f) * 0.07f
            goal[1] = if (seeks) cos(now * 5.1f) * 0.32f else if (feel.think > 0.5f) 0.34f else cos(now * 2.3f) * 0.05f
        }
        for (i in 0..1) {
            look[i] += (act.look(i, goal[i]) - look[i]) * min(1f, dt * 7)
            sees[i] += (feel.gaze[i] * feel.poke[2] - sees[i]) * min(1f, dt * 7)
        }
        body.set(
            0f, 0f, 0f, -look[1] * 0.62f + feel.stress * 0.10f + feel.sad * 0.16f - feel.wow * 0.08f + act.pitch,
            look[0] * 0.62f + feel.curious * 0.16f + act.yaw, act.roll,
        )
        dials.set("poke", feel.poke[0], feel.poke[1], feel.poke[2])
        tints.mix(feel.does, dials.of("tint", 3))
        dials.set("amount", 1 - feel.idle)
        there = feel.whole
        detail = feel.detail
    }

    override fun draw(eye: Eye, at: Place, pixel: Float, ratio: Float) {
        dials.set("pixel", pixel)
        whole.set(at, body)
        // Everything else lies over his shadow, so it comes first and needn't be compared with anything.
        gl.blend(true)
        gl.depth(test = false, write = false)
        dark.use(dials, eye, all.set(whole, part.set(0.30f, -0.36f, -0.42f)))
        gl.draw(Gl.Shape.Strip, shadow, 0, 4)

        gl.blend(false)
        gl.depth(test = true, write = true)
        val r = max(0.02f, open * 1.06f)
        // The lens points up as it is made, and is turned to the front.
        all.set(whole, part.set(look[0] * 0.05f + sees[0] * 0.09f, look[1] * 0.05f + sees[1] * 0.09f, -r * 0.20f, wide = r, deep = r * 0.62f))
        glass.use(dials, eye, ball.set(all, part.set(0f, 0f, 0f, PI.toFloat() / 2)))
        gl.corners(lens, lensCorners)
        fibre.use(dials, eye, whole)
        gl.corners(fibres, STEPS * 6, many)
        outfit.draw(eye, whole, there, time, detail, 0f, 0f, pixel, ratio)

        gl.blend(true)
        gl.depth(test = true, write = false)
        rod.use(dials, eye, whole)
        gl.draw(Gl.Shape.Lines, pins, 0, PINS * 2)
        bead.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, beads, 0, PINS)
    }

    override fun dots(many: Int) = FloatArray(many * Shape.SPOT).also { out ->
        val spot = FloatArray(3)
        for (i in 0 until many) {
            val a = (i * 2.399963 % 6.283185).toFloat()
            val s = sqrt(scattered(i, STEP_A, 0.137))
            val r = (0.42f + 1.05f * s) / size
            val k = scattered(i, STEP_B, 0.137)
            val to = i * Shape.SPOT
            out[to] = cos(a) * r
            out[to + 1] = sin(a) * r
            out[to + 2] = 0.55f * k * s
            out[to + 3] = 0.55f + 0.45f * s
            out[to + 4] = 0.2f + 0.5f * s + 0.1f * k
            out[to + 5] = 0.04f + 0.3f * s * k
            spot[0] = out[to + 3]
            spot[1] = out[to + 4]
            spot[2] = out[to + 5]
            fibrePaint.over(i % FIBRES, spot, 0.45f + 0.6f * s)
            spot.copyInto(out, to + 3)
        }
    }

    private companion object {
        /** A hat sits on her upper edge, a bow tie hangs below her, and a monocle lies round her pupil. */
        val BODY = Body(
            mapOf(
                WornOn.Head to Fit(0f, 1.1f, 0f, 1f, 1f, 0.8f), WornOn.Eyes to Fit(-0.78f, 0f, 0.5f, 0.78f), WornOn.Nose to Fit(0f, 0f, 0.6f, 0.2f),
                WornOn.Mouth to Fit(0f, -1f, 0.5f, 0.4f), WornOn.Ears to Fit(0f, 0f, 0f, 1.2f), WornOn.Neck to Fit(0f, -1.6f, 0.3f, 0.35f),
            ),
            ears = 2.0, reach = 1.7f, skull = Fit(0f, 0f, 0f, 0.8f, 0.8f, 0.3f),
        )
        const val FIBRES = 6200
        const val STEPS = 6
        const val PINS = 96
        const val ROUND = 48
        const val DEEP = 20
    }
}
