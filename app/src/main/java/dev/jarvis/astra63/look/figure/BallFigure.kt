package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.core.looks.Look
import dev.jarvis.astra63.core.looks.Part
import dev.jarvis.astra63.core.looks.Spot as WornOn
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How one of them is as a ball.
 *
 * @property up Its colours in the light from the top down, and [low] the same in the shade.
 * @property tone The colour of its nerves.
 * @property swell How high its waves are at rest, [quick] how fast they run, and [fine] how close together they are.
 */
internal class Temper(up: List<Int>, low: List<Int>, val tone: Int, val swell: Float, val quick: Float, val fine: Float) {
    val colours = (up + low).map(::parts)

    companion object {
        val PLATO = Temper(listOf(0xf2fbff, 0x9fe4ff, 0x3cc0ff), listOf(0x2f86d8, 0x1f5fb4, 0x173f86), 0x3cc0ff, 0.034f, 0.8f, 1f)
        val IRIS = Temper(listOf(0xfff1f7, 0xffa3c9, 0xff5c9f), listOf(0xc43f8a, 0x83307c, 0x4a2262), 0xff5c9f, 0.022f, 1.5f, 1.45f)
        val BRAHMA = Temper(listOf(0xfff6e4, 0xffce85, 0xffa233), listOf(0xd8702c, 0x983f30, 0x5a2640), 0xffa233, 0.052f, 0.5f, 0.72f)

        fun of(name: String) = when (name) {
            "Plato" -> PLATO
            "Iris" -> IRIS
            "Brahma" -> BRAHMA
            else -> null
        }
    }
}

/** Red, green and blue from 0 to 1. */
internal fun parts(rgb: Int) = FloatArray(3) { (rgb shr (16 - 8 * it) and 255) / 255f }

/** What each of the characters is: a ball of dots that waves, turns and beats with what it does. */
internal class BallFigure(private val gl: Gl, files: Files, private val temper: Temper) : Figure {
    override val size = 1.42f
    private val dials = Dials()
    private val shader = Shader(gl, files, "ball", "at", "id", "dye")
    private val paint = Paint(gl, DOTS)
    private val layout = gl.layout(listOf(gl.floatSource(ball(), "at" to 3, "id" to 3), paint.source()))
    override val outfit = Outfit(gl, files, BODY, listOf(paint))

    private val body = Place()
    private val whole = Place()
    private var spin = 0f
    private var clock = 0f
    private var time = 0f
    private var there = 1f
    private var detail = 1f
    private var gather = 0f

    /** Each goes softly to where it should be: what turns and moves all of it, and how it is squashed. */
    private val tilts = List(3) { Limb(9f) }
    private val shifts = List(3) { Limb(11f) }
    private val wide = Limb(11f, 1f)
    private val tall = Limb(11f, 1f)
    private val twist = Limb(7f)
    private val sags = Limb(4f)
    private val bristles = Limb(7f)

    /** What has just startled it, so that it bursts and comes together again. */
    private val startled = Limb(2.6f)

    override fun coat(look: Look, ground: Int): Coat {
        val dots = Colours.of(look, DOTS, ground) { i, dab ->
            at(i, dab)
            dab.part = Part.All
        }
        return Coat(look, ground, listOf(dots), look.wears.map { sewn(it, BODY) }) { it / size }
    }

    private fun at(i: Int, dab: Dab) {
        val y = height(i)
        dab.x = (cos(turn(i)) * sqrt(1 - y * y)).toFloat()
        dab.y = y.toFloat()
    }

    override fun move(dt: Float, now: Float, feel: Feel, fresh: Boolean) {
        val act = feel.acting
        if (fresh) gather = 0f
        gather = (gather + dt / 1.1f).coerceAtMost(1f)
        val sleeps = max(act.shut, feel.asleep)
        clock += dt * (1 - 0.7f * sleeps)
        time = clock
        // Its slabs come together again in the place that they had.
        spin = if (feel.think < 0.004f) 0f else spin + dt * (0.10f + feel.think * 1.05f) * temper.quick * 1.3f

        val joy = max(max(act.smile, 0f), feel.happy * 0.45f)
        val low = max(act.sad, feel.sad * 0.8f)
        val cross = max(act.frown, feel.grave * 0.18f)
        val asks = max(act.curious, feel.curious * 0.5f)
        val wow = max(act.surprised, feel.wow * 0.35f)
        val beat = clock * 2 * PI.toFloat()
        val hop = abs(sin(beat * 0.9f))
        val bounce = joy * 0.11f * hop + act.jump * 0.40f * abs(sin(beat * 0.62f)) + act.dance * 0.15f * abs(sin(beat * 1.05f))
        val land = joy * (0.5f - hop) * 0.16f + act.jump * (0.35f - abs(sin(beat * 0.62f))) * 0.22f + act.dance * (0.5f - abs(sin(beat * 1.05f))) * 0.22f
        val breath = sin(clock * 1.15f) * sleeps
        // A wink is one quick lean to the side.
        val wink = act.wink
        val turns = floatArrayOf(
            act.pitch * 1.7f - act.look(1, 0f) * 0.32f + low * 0.12f + feel.stress * 0.05f,
            act.yaw * 1.6f + act.look(0, 0f) * 0.35f + sin(clock * 0.55f) * 0.16f + act.dance * 0.5f * sin(beat * 0.52f),
            act.roll * 1.5f - feel.think * 0.42f + asks * 0.34f * sin(clock * 1.6f) - act.dance * 0.24f * sin(beat * 1.05f) - wink * 0.42f + sleeps * 0.10f + joy * 0.10f * sin(clock * 9f),
        )
        for (i in 0..2) tilts[i].go(turns[i], dt)
        turned = if (act.spin > 0.02f) (turned + dt * 6.2f * act.spin) % (2 * PI.toFloat()) else turned + (if (turned > PI) 2 * PI.toFloat() - turned else -turned) * (1 - exp(-dt * 6))
        shifts[0].go(act.dance * 0.24f * sin(beat * 1.05f) + act.yaw * 0.35f + wink * 0.10f + cross * 0.02f * sin(clock * 60), dt)
        shifts[1].go(bounce - low * 0.14f - sleeps * 0.22f + 0.012f * sin(clock * 0.9f) - max(act.pitch, 0f) * 0.5f, dt)
        shifts[2].go(act.pout * 0.35f, dt)
        wide.go(1 - land * 0.6f + sleeps * 0.10f - breath * 0.02f - act.jaw * 0.07f - act.pout * 0.12f + act.wide * 0.05f + act.brow * -0.05f, dt)
        tall.go(1 + land - sleeps * 0.28f + breath * 0.045f + act.jaw * 0.18f + act.wide * 0.05f + act.brow * 0.12f - abs(wink) * 0.14f + feel.hear * 0.02f, dt)
        twist.go(asks * 0.9f * sin(clock * 2.1f) + act.dance * 0.8f * sin(beat * 0.5f), dt)
        sags.go(low, dt)
        bristles.go(cross, dt)
        startled.go(wow, dt)

        dials.set("t", clock)
        dials.set("level", feel.level)
        dials.set("gather", gather)
        dials.set("beam", sin(now * 2.1f) * 1.05f)
        dials.set("w", feel.hear, feel.think, feel.search, feel.speak)
        dials.set("poke", feel.poke[0], feel.poke[1], feel.poke[2] * (1 - feel.think * 0.6f))
        dials.set("act", ((wow - startled.at) * 1.5f).coerceIn(0f, 1f), twist.at, bristles.at, sags.at)
        dials.set("moves", temper.swell * (1 + joy * 0.4f) * (1 - sleeps * 0.6f), temper.quick, temper.fine)
        dials.set("spin", spin)
        dials.set("load", feel.load)
        dials.set("chant", feel.chant)
        dials.set("dimmed", max(low * 0.5f, sleeps * 0.75f))
        feel.heard.copyInto(dials.of("heard", HEARD))
        for ((n, name) in COLOURS.withIndex()) temper.colours[n].copyInto(dials.of(name, 3))
        dials.set("hot", 1f, 1f, 1f)
        dials.set("see", ramp(feel.whole, 0.05f, 1f))
        outfit.tell(dials)
        there = feel.whole
        detail = feel.detail
        body.set(shifts[0].at, shifts[1].at, shifts[2].at, tilts[0].at, tilts[1].at + turned, tilts[2].at, wide = wide.at, tall = tall.at)
    }

    /** How far it has turned round itself because it was asked to spin. */
    private var turned = 0f

    override fun draw(eye: Eye, at: Place, pixel: Float, ratio: Float) {
        whole.set(at, body)
        val many = (DOTS * detail).toInt()
        dials.set("pixel", pixel)
        dials.set("ratio", ratio)
        dials.set("fill", APART * wider(detail) * outfit.fill)
        gl.blend(true)
        // It is behind its dots, but where it is nearly on edge it would come through between them.
        gl.depth(test = true, write = false)
        // A ghost has no inside.
        if (outfit.clearer < 0.05f) {
            dials.set("solid", 1f)
            shader.use(dials, eye, whole)
            gl.draw(Gl.Shape.Points, layout, 0, many / 4)
        }
        gl.depth(test = true, write = true)
        dials.set("solid", 0f)
        shader.use(dials, eye, whole)
        gl.draw(Gl.Shape.Points, layout, 0, many)
        outfit.draw(eye, whole, there * ramp(gather, 0.5f, 1f), time, detail, 0f, 0f, pixel, ratio)
    }

    override fun dots(many: Int) = FloatArray(many * Shape.SPOT).also { out ->
        val spot = FloatArray(3)
        val dab = Dab()
        for (n in 0 until many) {
            // Only those of its front half, because nobody sees the others.
            val i = n % DOTS
            at(i, dab)
            val to = n * Shape.SPOT
            out[to] = dab.x / size
            out[to + 1] = -dab.y / size
            out[to + 2] = sqrt((1 - dab.x * dab.x - dab.y * dab.y).coerceAtLeast(0f)) / size
            val light = (0.55f - dab.x * 0.3f + dab.y * 0.4f).coerceIn(0f, 1f)
            val high = (dab.y + 1).coerceIn(0f, 2f)
            for (k in 0..2) {
                fun along(first: Int) = if (high > 1) mix(temper.colours[first + 1][k], temper.colours[first][k], high - 1) else mix(temper.colours[first + 2][k], temper.colours[first + 1][k], high)
                spot[k] = mix(along(3), along(0), light)
            }
            paint.over(i, spot, 0.42f + 0.72f * light)
            spot.copyInto(out, to + 3)
        }
    }

    companion object {
        private const val DOTS = 20_000
        const val HEARD = 48
        private val COLOURS = listOf("up0", "up1", "up2", "low0", "low1", "low2")

        /** How far it is from one dot to the next. */
        private val APART = sqrt(4 * PI / DOTS).toFloat()
        private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k

        /** The dots stand on a spiral, in such an order that also the first few of them lie evenly. */
        private val ORDER = IntArray(DOTS).also { order ->
            val keys = LongArray(DOTS) { ((it * 0.7548776662 % 1) * (1L shl 40)).toLong() shl 16 or it.toLong() }
            keys.sort()
            for (i in order.indices) order[i] = (keys[i] and 0xffff).toInt()
        }

        private fun height(i: Int) = 1 - 2 * (ORDER[i] + 0.5) / DOTS
        private fun turn(i: Int) = ORDER[i] * 2.399963 % (2 * PI)

        private fun ball() = FloatArray(DOTS * 6).also {
            for (i in 0 until DOTS) {
                val y = height(i)
                val r = sqrt(1 - y * y)
                it[i * 6] = (cos(turn(i)) * r).toFloat()
                it[i * 6 + 1] = y.toFloat()
                it[i * 6 + 2] = (sin(turn(i)) * r).toFloat()
                for ((k, step) in doubleArrayOf(STEP_A, STEP_B, STEP_C).withIndex()) it[i * 6 + 3 + k] = scattered(i, step)
            }
        }

        /** Where it wears what it is asked to put on, though it has neither a nose nor ears. */
        val BODY = Body(
            mapOf(
                WornOn.Head to Fit(0f, 0.56f, 0f, 0.87f), WornOn.Eyes to Fit(0f, 0.16f, 0.93f, 0.32f), WornOn.Nose to Fit(0f, -0.04f, 1.0f, 0.15f),
                WornOn.Mouth to Fit(0f, -0.30f, 0.98f, 0.20f), WornOn.Ears to Fit(0f, 0.1f, 0f, 0.99f), WornOn.Neck to Fit(0f, -1.08f, 0.30f, 0.42f),
            ),
            ears = 3.1, reach = 1.42f, skull = Fit(0f, 0f, 0f, 0.92f),
        )
    }
}
