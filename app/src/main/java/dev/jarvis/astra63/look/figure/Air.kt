package dev.jarvis.astra63.look.figure

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * The lines that stream past behind a character and part round him, as air parts round a wing. The voice runs along them,
 * and a finger pushes them aside. A few of them part round the button to talk in the same way.
 */
internal class Air(private val gl: Gl, files: Files) {
    private val shader = Shader(gl, files, "air", "place")
    private val dials = Dials()
    private val strip = gl.layout(
        listOf(gl.floatSource(FloatArray((POINTS + 1) * 4) { if (it % 2 == 0) (it / 4).toFloat() / POINTS else if (it % 4 == 1) -1f else 1f }, "place" to 2)),
        gl.buffer(shorts(IntArray(POINTS * 6) { it / 6 * 2 + intArrayOf(0, 1, 2, 2, 1, 3)[it % 6] }), corners = true),
    )

    private val heard = dials.of("heard", 48)
    private val drops = dials.of("drops", 24)
    private var next = 0
    private var beat = 0f
    private var soft = 0f
    private var flow = 0f

    /** How wide and how tall they part for whoever is there, as shares of his reach. */
    private var wide = 0f
    private var high = 0f

    private val push = FloatArray(2)
    private var travelled = 0f

    /** The background tells which colours they have. */
    fun dyes(colours: FloatArray, ease: Float) {
        for ((n, name) in DYES.withIndex()) {
            val to = dials.of(name, 3)
            for (k in 0..2) to[k] += (colours[n * 3 + k] - to[k]) * ease
        }
    }

    /** A finger comes down at [x], [y] in dp from the middle of the screen, and a wave runs away from there. */
    fun drop(x: Float, y: Float, much: Float = 1f) {
        val i = next++ % 6 * 4
        drops[i] = x
        drops[i + 1] = y
        drops[i + 2] = 0f
        drops[i + 3] = much
    }

    fun stroke(x: Float, y: Float, across: Float, up: Float) {
        push[1] = (push[1] + up * 1.6f).coerceIn(-150f, 150f)
        travelled += abs(across) + abs(up)
        if (travelled > 34) {
            travelled = 0f
            drop(x, y, 0.45f)
        }
    }

    /** [level] is how loud the voice is, and [busy] how much he has to do. */
    fun move(dt: Float, level: Float, busy: Float, still: Boolean, who: String) =
        if (who == "Plato") move(dt, level, busy, still, 0.80f, 1.05f) else if (who == "Brahma") move(dt, level, busy, still, 0.86f, 1.10f) else move(dt, level, busy, still, 1.02f, 1.02f)

    /** They part as wide as [across] and as high as [up], as shares of his reach. */
    fun move(dt: Float, level: Float, busy: Float, still: Boolean, across: Float, up: Float) {
        val first = wide == 0f
        val ease = if (first || still) 1f else 1 - exp(-dt * 4)
        wide += (across - wide) * ease
        high += (up - high) * ease
        soft += (level - soft) * (1 - exp(-dt * 9))
        if (!still) flow += dt * (1 + busy * 3 + level * 3)
        // What was said in the last second and a half, the newest first.
        beat += dt
        while (beat > BEAT) {
            beat -= BEAT
            heard.copyInto(heard, 1, 0, heard.size - 1)
            heard[0] = soft
        }
        for (i in drops.indices step 4) {
            drops[i + 2] += dt
            if (drops[i + 2] > 2.4f) drops[i + 3] = 0f
        }
        push[1] *= exp(-dt * 3.5f)
    }

    /** Where they are in a room of [across] by [tall] dp. [finger] has its place from the middle of the screen, and how much it touches. */
    fun begin(across: Float, tall: Float, ratio: Float, finger: FloatArray) {
        dials.set("room", across, tall)
        dials.set("ratio", ratio)
        dials.set("touch", finger[0], finger[1], finger[2])
        dials.set("gust", 0f, push[1])
        gl.blend(true)
        gl.depth(test = false, write = false)
    }

    /** All of them behind him. Below [calm] and above [roof], from the middle of the screen up, there are words. */
    fun behind(eye: Eye, at: Place, x: Float, y: Float, reach: Float, across: Float, close: Float, calm: Float, roof: Float, power: Float, now: Float, hears: Float) {
        val big = 1 + 0.05f * soft + 0.02f * sin(now * 0.9f)
        dials.set("body", x, y, reach * wide * big + 7, reach * high * big + 4)
        dials.set("stream", flow, MANY.toFloat(), reach * (1.62f - 0.32f * close), across / 2)
        dials.set("quiet", calm, roof, power, 0f)
        dials.set("voice", 1 + hears * 0.2f, 1f)
        draw(eye, at, MANY)
    }

    /** Some of them round the button to talk, which is [wide] by [high] from its middle. */
    fun round(eye: Eye, at: Place, x: Float, y: Float, wide: Float, high: Float, across: Float, power: Float) {
        dials.set("body", x, y, wide + soft * 6, high + soft * 3)
        dials.set("stream", flow, FEW.toFloat(), 46f, across / 2)
        dials.set("quiet", -LONG, LONG, power * 0.7f, 0f)
        dials.set("voice", 1f, 0.8f)
        draw(eye, at, FEW)
    }

    private fun draw(eye: Eye, at: Place, many: Int) {
        shader.use(dials, eye, at)
        gl.corners(strip, POINTS * 6, min(many, MANY))
    }

    companion object {
        val DYES = listOf("ink", "tone", "pale", "hot")
        private const val POINTS = 96
        private const val MANY = 128
        private const val FEW = 34
        private const val BEAT = 1 / 34f
        private const val LONG = 100_000f
    }
}
