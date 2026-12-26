package dev.jarvis.astra63.core.speaking

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

// Hears which sound an English sentence of the downloaded voices is at, a hundred times a second. Three bands and a table
// (see SOUNDING) are enough for lips, but put four names out of ten at a wrong place.

/** How many bands a sound is split into, and the lowest and the highest note of them. */
private const val EAR_BANDS = 20
private const val EAR_LOWEST = 90.0
private const val EAR_HIGHEST = 7_500.0

/** A sound is known by what comes before and after it as well, so many hundredths of a second away. */
private val AROUND = intArrayOf(-9, -6, -4, -2, -1, 0, 1, 2, 4, 6, 9)

/** How loud every band is, every ten milliseconds, in decibels next to the loudest parts. */
internal fun bandsOf(samples: ShortArray, rate: Int): Array<FloatArray> {
    val step = rate / 100
    val window = rate / 50
    val size = if (window <= 1_024) 1_024 else 2_048
    fun mel(hz: Double) = 2_595 * log10(1 + hz / 700)
    val edges = DoubleArray(EAR_BANDS + 2) { 700 * (10.0.pow((mel(EAR_LOWEST) + (mel(EAR_HIGHEST) - mel(EAR_LOWEST)) * it / (EAR_BANDS + 1)) / 2_595) - 1) }
    val bell = DoubleArray(window) { 0.5 - 0.5 * cos(2 * PI * it / (window - 1)) }
    val cosines = DoubleArray(size / 2) { cos(-2 * PI * it / size) }
    val sines = DoubleArray(size / 2) { sin(-2 * PI * it / size) }
    val re = DoubleArray(size)
    val im = DoubleArray(size)
    val voice = FloatArray(samples.size / step)
    val all = Array(samples.size / step) { frame ->
        re.fill(0.0); im.fill(0.0)
        val from = frame * step + step / 2 - window / 2
        for (i in 0 until window) if (from + i in samples.indices) re[i] = samples[from + i] / 32_768.0 * bell[i]
        transform(re, im, cosines, sines)
        val bands = DoubleArray(EAR_BANDS)
        var band = 0
        for (note in 0..size / 2) {
            val hz = note.toDouble() * rate / size
            while (band < EAR_BANDS && hz >= edges[band + 1]) band++
            val power = re[note] * re[note] + im[note] * im[note]
            // Every note counts for the two bands that it lies between, more for the nearer one.
            if (band < EAR_BANDS && hz > edges[band]) bands[band] += power * (hz - edges[band]) / (edges[band + 1] - edges[band])
            if (band in 1..EAR_BANDS && hz < edges[band + 1]) bands[band - 1] += power * (edges[band + 1] - hz) / (edges[band + 1] - edges[band])
        }
        voice[frame] = decibels(bands[0] + bands[1] + bands[2] + bands[3] + bands[4])
        FloatArray(EAR_BANDS) { decibels(bands[it]) }
    }
    if (all.isEmpty()) return all
    val loud = voice.sorted()[(all.size * 0.95).toInt().coerceAtMost(all.size - 1)]
    for (frame in all) for (i in frame.indices) frame[i] = (frame[i] - loud).coerceIn(-65f, 10f)
    return all
}

private fun decibels(power: Double) = (10 * log10(power + 1e-7)).toFloat()

/** Splits a sound into its notes, in place. The size is a power of two, and half of a turn in as many steps comes along. */
private fun transform(re: DoubleArray, im: DoubleArray, cosines: DoubleArray, sines: DoubleArray) {
    val size = re.size
    var j = 0
    for (i in 1 until size) {
        var bit = size shr 1
        while (j and bit != 0) { j = j xor bit; bit = bit shr 1 }
        j = j xor bit
        if (i < j) {
            re[i] = re[j].also { re[j] = re[i] }
            im[i] = im[j].also { im[j] = im[i] }
        }
    }
    var length = 2
    while (length <= size) {
        for (k in 0 until length / 2) {
            val c = cosines[k * (size / length)]
            val s = sines[k * (size / length)]
            for (a in k until size step length) {
                val b = a + length / 2
                val x = re[b] * c - im[b] * s
                val y = re[b] * s + im[b] * c
                re[b] = re[a] - x; im[b] = im[a] - y
                re[a] += x; im[a] += y
            }
        }
        length *= 2
    }
}

/**
 * How badly each [Phone] fits each hundredth of a second of what is in [bands]. Only differences within one moment mean
 * something. It was learned from 638 English sentences in all five voices, made at several speeds, whose sounds a much larger
 * recogniser had named: a small network with one layer in between.
 */
internal fun misfits(bands: Array<FloatArray>): Array<FloatArray> = Array(bands.size) { at ->
    val between = FloatArray(Learned.between) { Learned.first.from[it] }
    AROUND.forEachIndexed { n, off ->
        val frame = bands[(at + off).coerceIn(0, bands.size - 1)]
        for (i in 0 until EAR_BANDS) {
            val x = frame[i] / 20 + 1
            for (h in between.indices) between[h] += x * Learned.first.shares[h][n * EAR_BANDS + i]
        }
    }
    FloatArray(PHONES) { phone ->
        var sum = Learned.second.from[phone]
        val shares = Learned.second.shares[phone]
        for (h in between.indices) if (between[h] > 0) sum += between[h] * shares[h]
        -sum * TRUST
    }
}

/** How much the ear counts next to how long a sound usually lasts. */
private const val TRUST = 0.4f
private val PHONES = Phone.entries.size

private class Layer(val from: FloatArray, val shares: Array<FloatArray>)

private object Learned {
    const val between = 24
    val first: Layer
    val second: Layer

    init {
        val bytes = ByteBuffer.wrap(Base64.getDecoder().decode(NUMBERS)).order(ByteOrder.LITTLE_ENDIAN)
        fun layer(inputs: Int, outputs: Int): Layer {
            val scales = FloatArray(outputs) { bytes.float }
            return Layer(FloatArray(outputs) { bytes.float }, Array(outputs) { out -> FloatArray(inputs) { bytes.get() * scales[out] } })
        }
        first = layer(AROUND.size * EAR_BANDS, between)
        second = layer(between, PHONES)
    }
}

/** For each layer the scale and the start of every output, and then its share of every input in one byte. */
private const val NUMBERS =
        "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"
