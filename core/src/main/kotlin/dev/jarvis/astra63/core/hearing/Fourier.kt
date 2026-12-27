package dev.jarvis.astra63.core.hearing

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The fast Fourier transform of [size] samples, a power of two. Not thread-safe. */
internal class Fourier(private val size: Int) {
    private val cosines = FloatArray(size / 2) { cos(2 * PI * it / size).toFloat() }
    private val sines = FloatArray(size / 2) { sin(2 * PI * it / size).toFloat() }
    private val swapped = IntArray(size) { Integer.reverse(it) ushr (Integer.numberOfLeadingZeros(size) + 1) }
    private val real = FloatArray(size)
    private val imaginary = FloatArray(size)

    /** How strong each frequency in [samples] is, as many as [out] has room for, from 0 Hz up to half the sample rate. */
    fun power(samples: FloatArray, out: FloatArray) {
        for (i in 0 until size) real[swapped[i]] = samples[i]
        imaginary.fill(0f)
        transform()
        for (bin in out.indices) out[bin] = real[bin] * real[bin] + imaginary[bin] * imaginary[bin]
    }

    private fun transform() {
        var half = 1
        while (half < size) {
            val step = size / 2 / half
            for (start in 0 until size step half * 2) {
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
}
