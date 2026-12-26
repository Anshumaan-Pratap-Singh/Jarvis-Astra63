package dev.jarvis.astra63.core.speaking

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

// Finds when each sound of a sentence is said, by listening for it: a hiss is an S, a dip is a P or an M, and so on.
// The voices only hand over the sound, and guessing from the letters alone was up to half a second wrong.

private const val FRAME_MS = 10
private const val BANDS = 3

/** What each sound is like in three bands: low, middle and high, in decibels next to the loudest parts, and how much that varies. */
internal class Sounding(val mean: FloatArray, val spread: FloatArray)

/** Measured over 36 sentences in the voices of Iris, Plato and Brahma, by lining them up, measuring and lining them up again. */
internal val SOUNDING: Map<Phone, Sounding> = mapOf(
    Phone.AA to Sounding(floatArrayOf(-2f, -9f, -29f), floatArrayOf(4f, 4f, 5f)),
    Phone.AE to Sounding(floatArrayOf(-3f, -10f, -28f), floatArrayOf(4f, 4f, 5f)),
    Phone.EH to Sounding(floatArrayOf(-3f, -11f, -28f), floatArrayOf(4f, 5f, 5f)),
    Phone.EE to Sounding(floatArrayOf(-5f, -14f, -30f), floatArrayOf(4f, 4f, 4f)),
    Phone.IH to Sounding(floatArrayOf(-5f, -14f, -30f), floatArrayOf(5f, 5f, 5f)),
    Phone.OH to Sounding(floatArrayOf(-2f, -10f, -32f), floatArrayOf(4f, 4f, 4f)),
    Phone.OO to Sounding(floatArrayOf(-5f, -15f, -33f), floatArrayOf(4f, 4f, 4f)),
    Phone.UH to Sounding(floatArrayOf(-3f, -12f, -30f), floatArrayOf(4f, 4f, 4f)),
    Phone.M to Sounding(floatArrayOf(-8f, -19f, -38f), floatArrayOf(5f, 4f, 4f)),
    Phone.P to Sounding(floatArrayOf(-27f, -35f, -47f), floatArrayOf(12f, 12f, 9f)),
    Phone.F to Sounding(floatArrayOf(-24f, -28f, -35f), floatArrayOf(9f, 6f, 9f)),
    Phone.TH to Sounding(floatArrayOf(-25f, -30f, -37f), floatArrayOf(12f, 9f, 9f)),
    Phone.CH to Sounding(floatArrayOf(-22f, -24f, -34f), floatArrayOf(8f, 11f, 15f)),
    Phone.R to Sounding(floatArrayOf(-9f, -17f, -37f), floatArrayOf(6f, 5f, 6f)),
    Phone.L to Sounding(floatArrayOf(-9f, -19f, -37f), floatArrayOf(7f, 5f, 6f)),
    Phone.N to Sounding(floatArrayOf(-9f, -21f, -39f), floatArrayOf(5f, 5f, 5f)),
    Phone.T to Sounding(floatArrayOf(-24f, -29f, -40f), floatArrayOf(11f, 11f, 13f)),
    Phone.S to Sounding(floatArrayOf(-27f, -22f, -19f), floatArrayOf(7f, 6f, 9f)),
    Phone.K to Sounding(floatArrayOf(-27f, -31f, -43f), floatArrayOf(12f, 13f, 11f)),
    Phone.H to Sounding(floatArrayOf(-19f, -22f, -36f), floatArrayOf(6f, 6f, 7f)),
    Phone.W to Sounding(floatArrayOf(-9f, -20f, -41f), floatArrayOf(6f, 6f, 5f)),
    Phone.Rest to Sounding(floatArrayOf(-47f, -52f, -54f), floatArrayOf(7f, 6f, 4f)),
)

/** Lets through what lies near [hz]. [q] sets how narrowly. */
private class Band(hz: Double, rate: Int, q: Double, high: Boolean = false) {
    private val w = 2 * PI * min(hz, rate * 0.45) / rate
    private val alpha = sin(w) / (2 * q)
    private val a0 = 1 + alpha
    private val b0 = (if (high) (1 + cos(w)) / 2 else alpha) / a0
    private val b1 = (if (high) -(1 + cos(w)) else 0.0) / a0
    private val b2 = (if (high) (1 + cos(w)) / 2 else -alpha) / a0
    private val a1 = -2 * cos(w) / a0
    private val a2 = (1 - alpha) / a0
    private var x1 = 0.0; private var x2 = 0.0; private var y1 = 0.0; private var y2 = 0.0
    fun next(x: Double): Double {
        val y = b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2
        x2 = x1; x1 = x; y2 = y1; y1 = y
        return y
    }
}

/** Three bands for every 10 ms, next to the loudest parts of the low one. */
internal fun listened(samples: ShortArray, rate: Int): Array<FloatArray> {
    val step = rate * FRAME_MS / 1000
    val low = Band(500.0, rate, 0.7); val middle = Band(1_800.0, rate, 0.9); val high = Band(4_500.0, rate, 0.7, high = true)
    val all = Array(samples.size / step) { frame ->
        var a = 0.0; var b = 0.0; var c = 0.0
        for (i in frame * step until (frame + 1) * step) {
            val x = samples[i] / 32_768.0
            low.next(x).let { a += it * it }; middle.next(x).let { b += it * it }; high.next(x).let { c += it * it }
        }
        fun db(sum: Double) = (10 * log10(sum / step + 1e-9)).toFloat()
        floatArrayOf(db(a), db(b), db(c))
    }
    if (all.isEmpty()) return all
    val loud = all.map { it[0] }.sorted()[(all.size * 0.95).toInt().coerceAtMost(all.size - 1)]
    for (frame in all) for (i in 0 until BANDS) frame[i] = (frame[i] - loud).coerceIn(-55f, 12f)
    return all
}

/** One sound and when it begins and ends, in samples. [word] counts the words of the sentence from 0. */
internal class Said(val phone: Phone, val word: Int, val from: Int, val to: Int)

/** When every sound of [words] is said in [samples], which hold all of them and nothing else. Empty when that can't be told. */
internal fun align(words: List<String>, samples: ShortArray, rate: Int, sounding: Map<Phone, Sounding> = SOUNDING): List<Said> {
    val frames = listened(samples, rate)
    val like = Phone.entries.map(sounding::getValue)
    val misfits = Array(frames.size) { t ->
        FloatArray(like.size) { phone ->
            var cost = 0f
            for (i in 0 until BANDS) ((frames[t][i] - like[phone].mean[i]) / like[phone].spread[i]).let { cost += min(it * it, 9f) }
            cost * 0.5f
        }
    }
    return lined(words, words.map(::soundsOf), { _, _ -> misfits }, frames.count { it[0] < -35 && it[1] < -35 }, rate * FRAME_MS / 1000, false)
}

/** The A at the end of a name is any of these. The letters don't tell which one a voice picks, and it differs from voice to voice. */
private val ANY_A = listOf(Phone.UH, Phone.AA, Phone.AE)

/**
 * The same for an English sentence, much more exactly, with the [sounds] of every word. There may be silence before and
 * after it, which belongs to the word before the first one and to the one after the last. [ends] says of each word with a name
 * in it which of its sounds is the last one of the name.
 */
internal fun alignEnglish(words: List<String>, sounds: List<List<Phone>>, samples: ShortArray, rate: Int, ends: Map<Int, Int> = emptyMap()): List<Said> {
    val bands = bandsOf(samples, rate)
    val misfits = misfits(bands)
    val loose = Array(misfits.size) { t ->
        misfits[t].copyOf().also { all ->
            val least = ANY_A.minOf { all[it.ordinal] }
            for (a in ANY_A) all[a.ordinal] = least
        }
    }
    return lined(words, sounds, { word, sound -> if (ends[word] == sound) loose else misfits }, bands.count { it.max() < -33 }, rate * FRAME_MS / 1000, true)
}

/**
 * Lays the [sounds] of [words] over the moments of a recording, so that they fit best. [misfits] says for each sound of each
 * word how badly every [Phone] fits each moment, [quiet] is the number of silent ones, and a moment is [step] samples long.
 */
private fun lined(words: List<String>, sounds: List<List<Phone>>, misfits: (word: Int, sound: Int) -> Array<FloatArray>, quiet: Int, step: Int, silentEdges: Boolean): List<Said> {
    val phones = ArrayList<Phone>(); val owner = ArrayList<Int>(); val place = ArrayList<Int>(); val pauses = ArrayList<Float>()
    // What it costs to rest, and to not rest, at a place.
    fun rest(word: Int, resting: Float, going: Float) { phones += Phone.Rest; owner += word; place += -1; pauses += resting; pauses += going }
    if (silentEdges) rest(-1, 0f, 0f)
    words.forEachIndexed { index, word ->
        sounds[index].forEachIndexed { sound, phone -> phones += phone; owner += index; place += sound; pauses += 0f; pauses += 0f }
        if (index < words.lastIndex) { if (word.last() in ",.;:!?…)—–।。、，！？؟،") rest(index, 0f, 3f) else rest(index, 4f, 0f) }
    }
    if (silentEdges) rest(words.size, 0f, 0f)
    val count = phones.size
    val total = misfits(0, 0).size
    val usual = phones.sumOf { it.ms }.toDouble()
    if (count == 0 || usual == 0.0 || total < count) return emptyList()
    val pace = ((total - quiet).coerceAtLeast(total / 2) * FRAME_MS / usual).coerceIn(0.4, 2.5)

    // cost[n][t]: the least cost of saying the first n sounds in the first t frames.
    val far = 1e9f
    var last = FloatArray(total + 1) { if (it == 0) 0f else far }
    val length = Array(count) { ShortArray(total + 1) }
    val sum = FloatArray(total + 1)
    var expected = 0.0
    val wander = max(120, total / 5)
    for (n in 0 until count) {
        val phone = phones[n]
        val fits = misfits(owner[n], place[n])
        for (t in 0 until total) sum[t + 1] = sum[t] + fits[t][phone.ordinal]
        val rest = phone == Phone.Rest
        val ideal = (phone.ms * pace / FRAME_MS).toFloat()
        expected += phone.ms / usual * total
        val now = FloatArray(total + 1) { far }
        val least = if (rest) 0 else 2
        val most = if (rest) 90 else (ideal * 4 + 10).toInt()
        val low = if (n == count - 1) total else max(0, expected.toInt() - wander)
        val high = min(total, expected.toInt() + wander)
        for (t in low..max(low, high)) for (d in least..min(most, t)) {
            val before = last[t - d]
            if (before >= far) continue
            val odd = if (rest) pauses[if (d == 0) 2 * n + 1 else 2 * n] else ((d - ideal) / (0.42f * ideal + 1.5f)).let { it * it * 0.9f }
            val cost = before + sum[t] - sum[t - d] + odd
            if (cost < now[t]) { now[t] = cost; length[n][t] = d.toShort() }
        }
        last = now
    }
    if (last[total] >= far) return emptyList()
    var end = total
    return List(count) { it }.asReversed().map { n ->
        val from = end - length[n][end]
        Said(phones[n], owner[n], from * step, end * step).also { end = from }
    }.asReversed()
}
