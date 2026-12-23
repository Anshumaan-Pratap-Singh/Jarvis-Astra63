package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.core.looks.blend
import dev.jarvis.astra63.core.things.Cloud
import dev.jarvis.astra63.look.figure.Input.Kind
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.flow.map

/**
 * His dots as something else in three dimensions. They come off him, swirl to their new places, and stay there, lit and
 * turning, until he takes his own shape again. A finger turns it, and voices run over it in waves.
 */
internal class Shape(private val gl: Gl, files: Files) {
    private val shader = Shader(gl, files, "form", *INPUTS.map { it.name }.toTypedArray())
    private val dials = Dials()
    private var buffer = 0
    private var layout = 0
    private var many = 0
    private var apart = 0f

    /** 1 while it forms or stands, -1 while they go back, and 0 when he is himself. */
    private var way = 0
    private var at = 0f

    private var turn = 0f
    private var tilt = 0f
    private var speed = 0f
    private val place = Place()

    /** What it is made of now, so that something else can be made of the same dots. */
    private var now: Cloud? = null

    val flying get() = way > 0 && at < 1 || way < 0

    /** It is there, or on its way. */
    val there get() = way != 0

    /** How much of him is left. */
    val left get() = if (way == 0) 1f else 1 - ramp(at, 0f, 0.20f)

    /** Makes [cloud] of his dots. [mine] has where each of them is now, as [Figure.dots] gives them. */
    fun become(cloud: Cloud, mine: FloatArray, still: Boolean) {
        val old = now
        val from = if (way != 0 && at > 0.5f && old != null) spots(old) else mine
        val bytes = pack(cloud, from)
        if (layout == 0) {
            buffer = gl.buffer(bytes)
            layout = gl.layout(listOf(Source(buffer, STRIDE, INPUTS)))
        } else gl.change(buffer, bytes)
        now = cloud
        many = cloud.size
        apart = cloud.apart
        turn = 0f
        tilt = TILT
        speed = SLOWLY
        way = 1
        at = if (still) 1f else 0f
    }

    fun comeBack(still: Boolean) {
        if (way == 0) return
        way = -1
        if (still) {
            at = 0f
            way = 0
        }
    }

    /** A finger moves it by [push], and otherwise it turns slowly by itself. */
    fun move(dt: Float, push: FloatArray, held: Boolean, still: Boolean) {
        if (way == 0) return
        at = (at + way * dt / if (way > 0) FORMS else RETURNS).coerceIn(0f, 1f)
        if (way < 0 && at <= 0) {
            way = 0
            now = null
        }
        val pace = 1 - kotlin.math.exp(-dt * 1.6f)
        speed += ((if (held || still) 0f else SLOWLY) - speed) * pace
        turn += speed * dt * ramp(at, 0.6f, 1f) + push[0] * 1.6f
        tilt = (tilt + push[1] * 1.4f).coerceIn(-1.2f, 1.4f)
        if (!held) tilt += (TILT - tilt) * pace * 0.4f
    }

    /** [unit] is how far he reaches, in the units of the stage, and [right] and [high] where the middle of his room is. */
    fun draw(eye: Eye, feel: Feel, time: Float, tint: FloatArray, right: Float, high: Float, unit: Float, pixel: Float, ratio: Float) {
        if (way == 0 || at <= 0) return
        dials.set("t", time)
        dials.set("level", feel.level)
        dials.set("gather", 0.3f * ramp(at, 0f, 0.05f))
        dials.set("pixel", pixel)
        dials.set("ratio", ratio)
        dials.set("beam", if (feel.search > 0.03f) 1.3f - time * 1.1f % 2.8f else 99f)
        dials.set("w", feel.hear, feel.think, feel.search, feel.speak)
        tint.copyInto(dials.of("tint", 3))
        dials.set("be", at)
        dials.set("fill", apart * WIDTH * wider(feel.detail))
        dials.set("pose", cos(turn), sin(turn), cos(tilt), sin(tilt))
        gl.blend(true)
        gl.depth(test = true, write = true)
        shader.use(dials, eye, place.set(right, high, 0f, wide = unit))
        gl.draw(Gl.Shape.Points, layout, 0, (many * feel.detail).toInt())
    }

    /** Where its dots are now, seen by the owner. */
    private fun spots(cloud: Cloud): FloatArray {
        val a = cos(turn)
        val b = sin(turn)
        val c = cos(tilt)
        val d = sin(tilt)
        val out = FloatArray(cloud.size * SPOT)
        for (i in 0 until cloud.size) {
            val x = a * cloud.at[i * 3] + b * cloud.at[i * 3 + 2]
            val y = cloud.at[i * 3 + 1]
            val z = a * cloud.at[i * 3 + 2] - b * cloud.at[i * 3]
            out[i * SPOT] = x
            out[i * SPOT + 1] = -(c * y - d * z)
            out[i * SPOT + 2] = d * y + c * z
            for (k in 0..2) out[i * SPOT + 3 + k] = ((cloud.colours[i] shr (16 - 8 * k)) and 255) / 255f
        }
        return out
    }

    companion object {
        /** Numbers for each dot of [Figure.dots]: x, y and z as shares of his size, then red, green and blue. */
        const val SPOT = 6
        const val STRIDE = 28
        private const val FORMS = 1.7f
        private const val RETURNS = 1.25f
        private const val SLOWLY = 0.32f

        /** The owner looks down on it a little. */
        private const val TILT = 0.20f

        /** How wide a dot is, as a share of the way to the next one. */
        const val WIDTH = 1.08f

        val INPUTS = listOf(
            Input("at", 3, Kind.Short, 0, true), Input("id", 1, Kind.UShort, 6, true), Input("from", 3, Kind.Short, 8, true),
            Input("way", 3, Kind.Byte, 16, true), Input("col", 3, Kind.UByte, 20, true), Input("was", 3, Kind.UByte, 24, true),
        )

        /** Which of [many] places comes when they are read row by row from the top, so that dots fly to where they are nearly already. */
        private fun rows(many: Int, x: (Int) -> Float, down: (Int) -> Float): IntArray {
            val keys = LongArray(many) { i ->
                val row = ((down(i) + 1.5f) * 14).toLong().coerceIn(0, 63)
                (row shl 52) or (((x(i) + 2f) * 1e6f).toLong().coerceIn(0, 1L shl 24) shl 26) or i.toLong()
            }
            keys.sort()
            return IntArray(many) { (keys[it] and 0x3ffffff).toInt() }
        }

        /** Writes dot [i]: where it goes, where it comes from and which way it faces, x, y and z each, and its colour there and before. */
        fun put(out: ByteBuffer, i: Int, at: FloatArray, from: FloatArray, way: FloatArray, colour: Int, was: Int) {
            val to = i * STRIDE
            fun half(x: Float) = (x * 0.5f * 32767).roundToInt().coerceIn(-32767, 32767).toShort()
            for (k in 0..2) {
                out.putShort(to + k * 2, half(at[k]))
                out.putShort(to + 8 + k * 2, half(from[k]))
                out.put(to + 16 + k, (way[k] * 127).roundToInt().coerceIn(-127, 127).toByte())
                out.put(to + 20 + k, (colour shr (16 - 8 * k)).toByte())
                out.put(to + 24 + k, (was shr (16 - 8 * k)).toByte())
            }
            out.putShort(to + 6, (scattered(i, STEP_C, 0.29) * 65535).toInt().toShort())
        }

        fun pack(cloud: Cloud, from: FloatArray): ByteBuffer {
            val many = cloud.size
            val spots = from.size / SPOT
            val out = ByteBuffer.allocateDirect(many * STRIDE).order(ByteOrder.nativeOrder())
            val mine = rows(spots, { from[it * SPOT] }, { from[it * SPOT + 1] })
            val its = rows(many, { cloud.at[it * 3] }, { -cloud.at[it * 3 + 1] })
            val at = FloatArray(3)
            val old = FloatArray(3)
            val way = FloatArray(3)
            for ((n, i) in its.withIndex()) {
                val j = if (spots == 0) -1 else mine[min(spots - 1, (n.toLong() * spots / many).toInt())] * SPOT
                var was = 0
                for (k in 0..2) {
                    at[k] = cloud.at[i * 3 + k]
                    old[k] = if (j < 0) 0f else if (k == 1) -from[j + 1] else from[j + k]
                    way[k] = cloud.ways[i * 3 + k]
                    was = was shl 8 or if (j < 0) 200 else (from[j + 3 + k] * 255).roundToInt().coerceIn(0, 255)
                }
                put(out, i, at, old, way, cloud.colours[i], was)
            }
            return out
        }
    }
}
