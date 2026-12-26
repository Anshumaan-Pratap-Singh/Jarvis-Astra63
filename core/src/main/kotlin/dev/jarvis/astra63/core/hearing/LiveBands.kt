package dev.jarvis.astra63.core.hearing

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow

/**
 * What the listener for calls reads instead of sound: how loud each of [BANDS] bands is, every 10 ms, while the sound still
 * comes in. It follows Kaldi, which that listener learned from. Not thread-safe.
 */
class LiveBands {
    private val fourier = Fourier(SIZE)
    private val frame = FloatArray(SIZE)
    private val power = FloatArray(SIZE / 2)

    /** The sound from the beginning of the next frame on. */
    private var sound = FloatArray(0)

    /** Takes more sound and returns the frames that are complete with it. */
    fun accept(samples: FloatArray): List<FloatArray> {
        // The first frame begins before the sound does, and sees its beginning mirrored there.
        sound = if (sound.isEmpty() && samples.isNotEmpty()) FloatArray(BEFORE) { samples[(BEFORE - 1 - it).coerceAtMost(samples.size - 1)] } + samples else sound + samples
        val out = ArrayList<FloatArray>()
        var at = 0
        while (at + WINDOW <= sound.size) {
            out += bands(at)
            at += HOP
        }
        sound = sound.copyOfRange(at, sound.size)
        return out
    }

    private fun bands(from: Int): FloatArray {
        var sum = 0.0
        for (i in 0 until WINDOW) sum += sound[from + i]
        val middle = (sum / WINDOW).toFloat()
        var before = sound[from] - middle
        for (i in 0 until WINDOW) {
            val now = sound[from + i] - middle
            frame[i] = (now - 0.97f * before) * window[i]
            before = now
        }
        fourier.power(frame, power)
        return FloatArray(BANDS) { band ->
            val (first, share) = shares[band]
            var loud = 0f
            for (i in share.indices) loud += share[i] * power[first + i]
            ln(loud.coerceAtLeast(QUIETEST))
        }
    }

    companion object {
        const val BANDS = 80
        private const val SIZE = 512
        private const val HOP = 160
        private const val WINDOW = 400
        private const val BEFORE = (WINDOW - HOP) / 2
        private const val LOWEST = 20.0
        private const val HIGHEST = 7_600.0
        private const val QUIETEST = 1.1920929e-7f

        private val window = FloatArray(WINDOW) { (0.5 - 0.5 * cos(2 * PI * it / (WINDOW - 1))).pow(0.85).toFloat() }

        /** For each band the first bin that it hears, and how much it takes of that one and those after it. */
        private val shares: List<Pair<Int, FloatArray>> = run {
            val edges = DoubleArray(BANDS + 2) { mel(LOWEST) + (mel(HIGHEST) - mel(LOWEST)) * it / (BANDS + 1) }
            List(BANDS) { band ->
                val (low, middle, high) = Triple(edges[band], edges[band + 1], edges[band + 2])
                val share = FloatArray(SIZE / 2) { bin ->
                    val at = mel(bin * SAMPLE_RATE.toDouble() / SIZE)
                    minOf((at - low) / (middle - low), (high - at) / (high - middle)).coerceAtLeast(0.0).toFloat()
                }
                val first = share.indexOfFirst { it > 0 }.coerceAtLeast(0)
                first to share.copyOfRange(first, share.indexOfLast { it > 0 }.coerceAtLeast(first) + 1)
            }
        }

        private fun mel(hertz: Double) = 1_127 * ln(1 + hertz / 700)
    }
}
