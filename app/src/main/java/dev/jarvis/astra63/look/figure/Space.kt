package dev.jarvis.astra63.look.figure

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/** Where something is, how it is turned and how large it is, as a square of 16 numbers, column by column. */
internal class Place {
    val m = FloatArray(16).also { for (i in 0..3) it[i * 5] = 1f }

    /** Turned round z first, then y, then x. */
    fun set(x: Float, y: Float, z: Float, turnX: Float = 0f, turnY: Float = 0f, turnZ: Float = 0f, wide: Float = 1f, tall: Float = wide, deep: Float = wide): Place {
        val a = cos(turnX)
        val b = sin(turnX)
        val c = cos(turnY)
        val d = sin(turnY)
        val e = cos(turnZ)
        val f = sin(turnZ)
        m[0] = c * e * wide
        m[1] = (a * f + b * e * d) * wide
        m[2] = (b * f - a * e * d) * wide
        m[4] = -c * f * tall
        m[5] = (a * e - b * f * d) * tall
        m[6] = (b * e + a * f * d) * tall
        m[8] = d * deep
        m[9] = -b * c * deep
        m[10] = a * c * deep
        m[12] = x
        m[13] = y
        m[14] = z
        return this
    }

    /** What lies [inner] when it is inside [outer]. */
    fun set(outer: Place, inner: Place): Place {
        val a = outer.m
        val b = inner.m
        for (column in 0..3) for (row in 0..3) {
            m[column * 4 + row] = a[row] * b[column * 4] + a[4 + row] * b[column * 4 + 1] + a[8 + row] * b[column * 4 + 2] + a[12 + row] * b[column * 4 + 3]
        }
        return this
    }
}

/** Who looks at the stage: from [FAR] in front of its middle. */
internal class Eye {
    val lens = FloatArray(16)
    val view = Place()
    val normal = FloatArray(9)

    fun shape(aspect: Float) {
        val near = 0.1f
        val far = 60f
        lens[0] = 1f / (HALF * aspect)
        lens[5] = 1f / HALF
        lens[10] = -(far + near) / (far - near)
        lens[11] = -1f
        lens[14] = -2 * far * near / (far - near)
    }

    fun look(at: Place) {
        at.m.copyInto(view.m)
        view.m[14] -= FAR
        // Surfaces that are squashed face another way than their dots move, so this is the inverse and transposed.
        val m = view.m
        for (i in 0..2) {
            val p = (i + 1) % 3 * 4
            val q = (i + 2) % 3 * 4
            for (k in 0..2) normal[i * 3 + k] = m[p + (k + 1) % 3] * m[q + (k + 2) % 3] - m[p + (k + 2) % 3] * m[q + (k + 1) % 3]
        }
        val size = sqrt(normal[0] * normal[0] + normal[1] * normal[1] + normal[2] * normal[2]).coerceAtLeast(1e-9f)
        for (i in normal.indices) normal[i] /= size
    }

    companion object {
        const val FAR = 12f

        /** Half of what it sees from top to bottom, for each unit away. */
        val HALF = tan(13 * PI / 180).toFloat()
    }
}

/** A number from 0 to 1 that looks random and is always the same for [i]. */
internal fun scattered(i: Int, step: Double, from: Double = 0.5371) = ((i * step + from * step) % 1).toFloat()

internal const val STEP_A = 0.754877
internal const val STEP_B = 0.569840
internal const val STEP_C = 0.324718

internal fun ramp(x: Float, from: Float, to: Float): Float {
    val k = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return k * k * (3 - 2 * k)
}
