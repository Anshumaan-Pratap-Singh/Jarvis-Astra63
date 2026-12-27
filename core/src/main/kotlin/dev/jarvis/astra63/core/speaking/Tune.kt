package dev.jarvis.astra63.core.speaking

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

private const val LOOK_MS = 10
private const val HISS_MS = 5
private const val WINDOW_MS = 25
private const val LOWEST = 65
private const val HIGHEST = 400

/** Pitch is looked for in every fourth sample, which is plenty for a voice. */
private const val THIN = 4

/** How alike two swings of a voice are at least. Less alike is a consonant or a breath. */
private const val ALIKE = 0.6f

/**
 * How high a voice is between [from] and [to] of [samples]: the length of one swing in samples, every ten milliseconds,
 * and 0 where it has no pitch.
 */
internal class Tune(samples: ShortArray, private val rate: Int, val from: Int = 0, to: Int = samples.size) {
    val step = rate * LOOK_MS / 1000
    val swings: FloatArray

    init {
        val thin = FloatArray((to - from).coerceAtLeast(0) / THIN) { i -> (0 until THIN).sumOf { samples[from + i * THIN + it].toInt() } / THIN.toFloat() }
        val window = rate / THIN * WINDOW_MS / 1000
        val shortest = rate / THIN / HIGHEST
        val longest = rate / THIN / LOWEST
        val alike = Array((to - from).coerceAtLeast(0) / step) { look ->
            // Around the place itself, not after it.
            val at = (look * step / THIN - (window + longest) / 2).coerceAtLeast(0)
            FloatArray(longest + 1) { lag -> if (lag < shortest - 1 || at + window + lag > thin.size) 0f else likeness(thin, at, at + lag, window) }
        }
        fun best(row: FloatArray, low: Int, high: Int): Int {
            val most = (low..high).maxOf { row[it] }
            // A voice is as much like itself after two swings as after one, so the first good one counts.
            return if (most < ALIKE) 0 else (low..high).first { row[it] > most * 0.9f && row[it] >= row[it - 1] && (it == longest || row[it] >= row[it + 1]) || row[it] == most }
        }
        val usual = alike.map { best(it, shortest, longest) }.filter { it > 0 }.sorted().let { if (it.isEmpty()) 0 else it[it.size / 2] }
        swings = FloatArray(alike.size) { look ->
            val row = alike[look]
            val lag = if (usual == 0) 0 else best(row, max(shortest, usual * 5 / 8), min(longest, usual * 8 / 5))
            if (lag == 0) 0f else {
                val a = row[lag - 1]; val b = row[lag]; val c = if (lag < longest) row[lag + 1] else 0f
                val bend = a - 2 * b + c
                (lag + if (bend < 0) ((a - c) / (2 * bend)).coerceIn(-0.5f, 0.5f) else 0f) * THIN
            }
        }
    }

    private fun likeness(x: FloatArray, a: Int, b: Int, many: Int): Float {
        var both = 0.0; var one = 1.0; var other = 1.0
        for (i in 0 until many) {
            both += x[a + i] * x[b + i]
            one += x[a + i] * x[a + i]
            other += x[b + i] * x[b + i]
        }
        // Too quiet to have a pitch.
        return if (one < many * 40.0 * 40.0) 0f else (both / sqrt(one * other)).toFloat()
    }

    /** The swing at [sample], or 0. */
    fun at(sample: Int): Float = swings.getOrElse(((sample - from) / step).coerceIn(0, max(0, swings.size - 1))) { 0f }

    /** A straight line through the logarithm of all swings, as a function of the place between [begin] (0) and [end] (1). Null with too few of them. */
    fun line(begin: Int, end: Int): ((Float) -> Float)? {
        val seen = swings.indices.filter { swings[it] > 0 }.map { (from + it * step - begin) / (end - begin).toDouble() to ln(swings[it].toDouble()) }
        if (seen.size < 4) return null
        // Anything that bends goes astray where the voice has no pitch.
        val x = seen.sumOf { it.first } / seen.size
        val y = seen.sumOf { it.second } / seen.size
        val slope = seen.sumOf { (it.first - x) * (it.second - y) } / (seen.sumOf { (it.first - x) * (it.first - x) } + 0.02 * seen.size)
        return { place -> exp(y + slope * (place - x)).toFloat() }
    }
}

/**
 * [samples] said with other swings and in another time, without changing the voice itself: every swing is cut out and
 * laid down again closer to the next one or farther from it.
 *
 * @param longer How many times as long it gets.
 * @param swing How many times as long each swing gets at a place from 0 to 1.
 */
internal fun sung(samples: ShortArray, rate: Int, longer: Float, swing: (Float) -> Float): ShortArray {
    if (samples.isEmpty()) return samples
    val tune = Tune(samples, rate)
    val still = rate * HISS_MS / 1000f
    // Where each swing has its peak, and how long it is there.
    val marks = ArrayList<Int>()
    val voiced = ArrayList<Boolean>()
    val sign = if (samples.sumOf { it.toDouble() * it * it } < 0) -1 else 1
    var at = 0f
    while (at < samples.size) {
        val long = tune.at(at.toInt())
        if (long > 0) {
            val room = (long * if (voiced.lastOrNull() == true) 0.2f else 0.5f).toInt()
            at = ((at.toInt() - room).coerceAtLeast((marks.lastOrNull() ?: -1) + 1)..(at.toInt() + room).coerceAtMost(samples.size - 1)).maxByOrNull { smooth(samples, it) * sign }?.toFloat() ?: at
        }
        marks += at.toInt()
        voiced += long > 0
        at += if (long > 0) long else still
    }
    val size = (samples.size * longer).toInt()
    val out = FloatArray(size)
    val weight = FloatArray(size)
    var to = marks[0] * longer
    var near = 0
    while (to < size) {
        val source = to / longer
        while (near < marks.lastIndex && abs(marks[near + 1] - source) <= abs(marks[near] - source)) near++
        val long = tune.at(marks[near]).takeIf { voiced[near] && it > 0 }
        val half = (long ?: still).toInt()
        for (i in -half..half) {
            val from = marks[near] + i
            val into = to.toInt() + i
            if (from !in samples.indices || into !in 0 until size) continue
            val w = (0.5 + 0.5 * cos(PI * i / (half + 1))).toFloat()
            out[into] += samples[from] * w
            weight[into] += w
        }
        to += if (long == null) still else long * swing((source / samples.size).coerceIn(0f, 1f))
    }
    // Swings that lie closer together add up, and ones that lie apart leave dips.
    return ShortArray(size) { (out[it] / max(weight[it], 0.35f)).toInt().coerceIn(-32_767, 32_767).toShort() }
}

/** The samples around [at] together, so that a hiss doesn't hide the peak of a swing. */
private fun smooth(samples: ShortArray, at: Int): Int {
    var sum = 0
    for (i in max(0, at - 8)..min(samples.size - 1, at + 8)) sum += samples[i]
    return sum
}
