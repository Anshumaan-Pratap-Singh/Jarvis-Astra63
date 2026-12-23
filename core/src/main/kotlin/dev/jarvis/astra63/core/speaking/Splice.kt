package dev.jarvis.astra63.core.speaking

import kotlin.math.min
import kotlin.math.sqrt

private val SPACE = Regex("\\S+")

/** How far from where a word seems to begin or end the best place to cut is looked for, on its far side and on its near side. */
private const val FAR_MS = 60
private const val NEAR_MS = 30
private const val STEP_MS = 5
private const val FADE_MS = 10

/**
 * An [english] sentence with some of its letters said in another language. A voice that reads both in one go takes the
 * accent of the one along into the other. So the sentence is made in English from the first word to the last, and then
 * each part in [others], which is made on its own in its own language, takes the place of the same letters of [text].
 * Null when the place of one can't be heard.
 */
fun spliced(english: ShortArray, rate: Int, text: String, others: List<Pair<IntRange, ShortArray>>): ShortArray? {
    if (others.isEmpty()) return english
    val words = SPACE.findAll(text).toList()
    val said = align(words.map { it.value }, english, rate).filter { it.phone != Phone.Rest }.groupBy { it.word }
    var out = ShortArray(0)
    var done = 0
    for ((letters, other) in others.sortedBy { it.first.first }) {
        val first = words.indexOfFirst { letters.first in it.range }
        val last = words.indexOfFirst { letters.last in it.range }
        val begins = said[first] ?: return null
        val ends = said[last] ?: return null
        val before = soundsOf(words[first].value.substring(0, letters.first - words[first].range.first)).size
        val upTo = soundsOf(words[last].value.substring(0, letters.last + 1 - words[last].range.first)).size
        val from = quietest(english, rate, begins.getOrNull(before)?.from ?: return null, FAR_MS, NEAR_MS).coerceAtLeast(done)
        val to = quietest(english, rate, ends[min(upTo, ends.size).coerceAtLeast(1) - 1].to, NEAR_MS, FAR_MS).coerceAtLeast(from)
        val louder = (strength(english, rate, from, to) / strength(other, rate, 0, other.size).coerceAtLeast(1f)).coerceIn(0.5f, 1.6f)
        out = joined(out, english.copyOfRange(done, from), rate)
        out = joined(out, ShortArray(other.size) { (other[it] * louder).toInt().coerceIn(-32_767, 32_767).toShort() }, rate)
        done = to
    }
    return joined(out, english.copyOfRange(done, english.size), rate)
}

/** The quietest place near [at], from [before] ms earlier to [after] ms later. Nobody hears a cut there. */
private fun quietest(samples: ShortArray, rate: Int, at: Int, before: Int, after: Int): Int {
    val step = rate * STEP_MS / 1000
    // The first and the last word have nothing beyond them that could stay.
    if (at <= step * 4) return 0
    if (at >= samples.size - step * 4) return samples.size
    return (-before / STEP_MS..after / STEP_MS).map { at + it * step }.filter { it in step..samples.size - step }
        .minByOrNull { strength(samples, rate, it - step, it + step) } ?: at
}

/** The loudness of the louder half from [from] until [to]. */
private fun strength(samples: ShortArray, rate: Int, from: Int, to: Int): Float {
    val step = rate * STEP_MS / 1000
    val all = (from until to step step).map { at ->
        val end = min(at + step, to)
        var sum = 0.0
        for (i in at until end) sum += samples[i].toDouble() * samples[i]
        sqrt(sum / (end - at)).toFloat()
    }.sortedDescending()
    return all.take((all.size + 1) / 2).ifEmpty { return 0f }.average().toFloat()
}

/** One after the other, with the end of the one fading into the beginning of the other. */
private fun joined(one: ShortArray, other: ShortArray, rate: Int): ShortArray {
    val fade = min(rate * FADE_MS / 1000, min(one.size, other.size))
    val all = one.copyOf(one.size + other.size - fade)
    other.copyInto(all, one.size, fade)
    for (i in 0 until fade) all[one.size - fade + i] = ((one[one.size - fade + i] * (fade - i) + other[i] * i) / fade.toFloat()).toInt().toShort()
    return all
}
