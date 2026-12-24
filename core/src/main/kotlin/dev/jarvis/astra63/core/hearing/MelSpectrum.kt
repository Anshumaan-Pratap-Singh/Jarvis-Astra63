package dev.jarvis.astra63.core.hearing

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * What the careful hearing models read instead of sound: how loud each of [BANDS] bands is, every 10 ms. It follows
 * NVIDIA's NeMo, which both Parakeet and Cohere's models learned from: 25 ms at a time, each band evened out over the turn.
 */
object MelSpectrum {
    const val BANDS = 128
    private const val SIZE = 512
    private const val HOP = 160
    private const val WINDOW = 400
    private const val BINS = SIZE / 2 + 1

    /** Added to every band, because silence has no logarithm. */
    private const val QUIETEST = 5.9604645e-8f

    /** Above 1,000 Hz the bands grow by this much, as Slaney's scale has it. */
    private val STEP = ln(6.4) / 27

    private val window = FloatArray(SIZE).also { for (i in 0 until WINDOW) it[(SIZE - WINDOW) / 2 + i] = (0.5 - 0.5 * cos(2 * PI * i / (WINDOW - 1))).toFloat() }
    private val cosines = FloatArray(SIZE / 2) { cos(2 * PI * it / SIZE).toFloat() }
    private val sines = FloatArray(SIZE / 2) { sin(2 * PI * it / SIZE).toFloat() }
    private val swapped = IntArray(SIZE) { Integer.reverse(it) ushr (32 - 9) }

    /** For each band the first bin that it hears, and how much it takes of that one and those after it. */
    private val bands: List<Pair<Int, FloatArray>> = run {
        val edges = DoubleArray(BANDS + 2) { hertz(mel(SAMPLE_RATE / 2.0) * it / (BANDS + 1)) }
        List(BANDS) { band ->
            val low = edges[band]
            val middle = edges[band + 1]
            val high = edges[band + 2]
            val share = FloatArray(BINS) { bin ->
                val at = bin * SAMPLE_RATE.toDouble() / SIZE
                val height = minOf((at - low) / (middle - low), (high - at) / (high - middle)).coerceAtLeast(0.0)
                (height * 2 / (high - low)).toFloat()
            }
            val first = share.indexOfFirst { it > 0 }.coerceAtLeast(0)
            first to share.copyOfRange(first, share.indexOfLast { it > 0 }.coerceAtLeast(first) + 1)
        }
    }

    /** How many columns [of] makes of [samples] samples. */
    fun columns(samples: Int) = 1 + samples / HOP

    /** Column after column, each with all [BANDS] bands. */
    fun of(samples: FloatArray): FloatArray {
        val columns = columns(samples.size)
        val out = FloatArray(columns * BANDS)
        val real = FloatArray(SIZE)
        val imaginary = FloatArray(SIZE)
        val power = FloatArray(BINS)
        for (column in 0 until columns) {
            for (i in 0 until SIZE) {
                val at = column * HOP + i - SIZE / 2
                val sample = if (at !in samples.indices) 0f else if (at == 0) samples[0] else samples[at] - 0.97f * samples[at - 1]
                real[swapped[i]] = sample * window[i]
            }
            imaginary.fill(0f)
            transform(real, imaginary)
            for (bin in 0 until BINS) power[bin] = real[bin] * real[bin] + imaginary[bin] * imaginary[bin]
            for (band in 0 until BANDS) {
                val (first, share) = bands[band]
                var sum = 0f
                for (i in share.indices) sum += share[i] * power[first + i]
                out[column * BANDS + band] = ln(sum + QUIETEST)
            }
        }
        return out.also { even(it, columns) }
    }

    /** Gives every band the same average and spread, so that neither loudness nor the microphone matters. */
    private fun even(values: FloatArray, columns: Int) {
        for (band in 0 until BANDS) {
            var sum = 0.0
            for (column in 0 until columns) sum += values[column * BANDS + band]
            val mean = sum / columns
            var squares = 0.0
            for (column in 0 until columns) squares += (values[column * BANDS + band] - mean).pow(2)
            val spread = sqrt(squares / (columns - 1).coerceAtLeast(1)) + 1e-5
            for (column in 0 until columns) values[column * BANDS + band] = ((values[column * BANDS + band] - mean) / spread).toFloat()
        }
    }

    /** The fast Fourier transform in place. The values are in swapped order already. */
    private fun transform(real: FloatArray, imaginary: FloatArray) {
        var half = 1
        while (half < SIZE) {
            val step = SIZE / 2 / half
            for (start in 0 until SIZE step half * 2) {
                for (i in 0 until half) {
                    val a = start + i
                    val b = a + half
                    val c = cosines[i * step]
                    val s = sines[i * step]
                    val turnedReal = real[b] * c + imaginary[b] * s
                    val turnedImaginary = imaginary[b] * c - real[b] * s
                    real[b] = real[a] - turnedReal
                    imaginary[b] = imaginary[a] - turnedImaginary
                    real[a] += turnedReal
                    imaginary[a] += turnedImaginary
                }
            }
            half *= 2
        }
    }

    private fun mel(hertz: Double) = if (hertz < 1_000) hertz * 3 / 200 else 15 + ln(hertz / 1_000) / STEP
    private fun hertz(mel: Double) = if (mel < 15) mel * 200 / 3 else 1_000 * exp(STEP * (mel - 15))
}
