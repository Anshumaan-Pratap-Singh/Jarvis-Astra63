package dev.jarvis.astra63.core.speaking

import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

private val SPACE = Regex("\\S+")

/** How long before and after the place where a word begins or ends the best place to cut is looked for. */
private const val EARLIER_MS = 30
private const val LATER_MS = 10
private const val STEP_MS = 5
private const val FADE_MS = 10
private const val LONG_FADE_MS = 25

/** How far around a word its pitch is looked for, and how much faster a word may be said that was made on its own. */
private const val AROUND_MS = 120
private const val SHORTEST = 0.8f

/**
 * An [english] sentence with some of its letters said in another language. A voice that reads both in one go takes the
 * accent of the one along into the other. So the sentence is made in English from the first word to the last, and then
 * each part in [others], which is made on its own in its own language, takes the place of the same letters of [text].
 * Null when the place of one can't be heard.
 */
fun spliced(english: ShortArray, rate: Int, text: String, others: List<Pair<IntRange, ShortArray>>): ShortArray? {
    if (others.isEmpty()) return english
    val words = SPACE.findAll(text).toList()
    val parts = others.sortedBy { it.first.first }
    // How many sounds of each word come before a part, and how many belong to it.
    val before = IntArray(words.size)
    val inside = IntArray(words.size)
    val sounds = words.mapIndexed { i, word ->
        val part = parts.firstOrNull { it.first.first <= word.range.last && it.first.last >= word.range.first }?.first ?: return@mapIndexed soundsOf(word.value)
        val from = (part.first - word.range.first).coerceAtLeast(0)
        val to = (part.last + 1 - word.range.first).coerceAtMost(word.value.length)
        val own = readInEnglish(word.value.substring(from, to))
        val first = soundsOf(word.value.substring(0, from))
        before[i] = first.size
        inside[i] = own.size
        first + own + soundsOf(word.value.substring(to))
    }
    val said = alignEnglish(words.map { it.value }, sounds, english, rate, inside.indices.filter { inside[it] > 0 }.associateWith { before[it] + inside[it] - 1 }).filter { it.phone != Phone.Rest }.groupBy { it.word }
    var out = ShortArray(0)
    var done = 0
    for ((letters, other) in parts) {
        val first = words.indexOfFirst { letters.first in it.range }
        val last = words.indexOfFirst { letters.last in it.range }
        val begin = said[first]?.getOrNull(before[first]) ?: return null
        val end = said[last]?.getOrNull(before[last] + inside[last] - 1) ?: return null
        val from = quietest(english, rate, begin.from).coerceAtLeast(done)
        val to = quietest(english, rate, end.to).coerceAtLeast(from)
        val word = fitted(other, english, rate, from, to)
        out = joined(out, english.copyOfRange(done, from), rate)
        out = joined(out, word, rate)
        done = to
    }
    return joined(out, english.copyOfRange(done, english.size), rate)
}

/**
 * [word] as if the voice had said it in the middle of the [english] sentence, instead of what is there between [from] and
 * [to]: as high as the voice is there, rising or falling with it, about as loud, and nearly as fast.
 */
private fun fitted(word: ShortArray, english: ShortArray, rate: Int, from: Int, to: Int): ShortArray {
    val around = rate * AROUND_MS / 1000
    // On its own a word swells and dies away. Between others there is no time for that.
    val body = bodyOf(word, rate, hushed(english, rate, from), hushed(english, rate, to))
    val meant = Tune(english, rate, (from - around).coerceAtLeast(0), (to + around).coerceAtMost(english.size)).line(from, to)
    val own = Tune(body, rate).line(0, body.size)
    val longer = ((to - from) / body.size.toFloat()).pow(0.5f).coerceIn(SHORTEST, 1f)
    val sung = sung(body, rate, longer) { if (meant == null || own == null) 1f else (meant(it) / own(it)).coerceIn(0.74f, 1.35f) }
    val louder = (strength(english, rate, from, to) / strength(sung, rate, 0, sung.size).coerceAtLeast(1f)).coerceIn(0.5f, 1.6f)
    return ShortArray(sung.size) { (sung[it] * louder).toInt().coerceIn(-32_767, 32_767).toShort() }
}

/** Whether the voice rests at [at], as at a comma. */
private fun hushed(english: ShortArray, rate: Int, at: Int): Boolean {
    val near = rate * 30 / 1000
    return strength(english, rate, (at - near).coerceAtLeast(0), (at + near).coerceAtMost(english.size)) < strength(english, rate, 0, english.size) * 0.12f
}

/** [word] without the soft edges that a word on its own has, but with those next to a rest. */
private fun bodyOf(word: ShortArray, rate: Int, restBefore: Boolean, restAfter: Boolean): ShortArray {
    val step = rate * STEP_MS / 1000
    val loud = strength(word, rate, 0, word.size)
    val steps = (0 until word.size / step).map { strength(word, rate, it * step, (it + 1) * step) }
    val first = if (restBefore) 0 else steps.indexOfFirst { it > loud * 0.1f }.coerceAtLeast(0)
    val last = if (restAfter) steps.size else steps.indexOfLast { it > loud * 0.1f } + 1
    return if (last - first < 10) word else word.copyOfRange(first * step, if (last == steps.size) word.size else last * step)
}

/** The quietest place near [at], where nobody hears a cut. Of two that are alike the nearer one is better. */
private fun quietest(samples: ShortArray, rate: Int, at: Int): Int {
    val step = rate * STEP_MS / 1000
    // The first and the last word have nothing beyond them that could stay.
    if (at <= step * 4) return 0
    if (at >= samples.size - step * 4) return samples.size
    val usual = strength(samples, rate, 0, samples.size)
    return (-EARLIER_MS / STEP_MS..LATER_MS / STEP_MS).filter { at + it * step in step..samples.size - step }
        .minByOrNull { strength(samples, rate, at + (it - 1) * step, at + (it + 1) * step) + usual * 0.02f * abs(it) }?.let { at + it * step } ?: at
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

/**
 * One after the other, with the end of the one fading into the beginning of the other. Where the voice sounds on both
 * sides it fades for longer, from one swing into the same place of another, so that it sounds like one breath.
 */
private fun joined(one: ShortArray, other: ShortArray, rate: Int): ShortArray {
    val long = rate * LONG_FADE_MS / 1000
    var skip = 0
    var fade = min(rate * FADE_MS / 1000, min(one.size, other.size))
    val swing = rate / 70
    if (one.size > long && other.size > long + swing) {
        val (at, alike) = (0..swing step 3).map { it to likeness(one, one.size - long, other, it, long) }.maxBy { it.second }
        if (alike > 0.5f) {
            skip = at
            fade = long
        }
    }
    val all = one.copyOf(one.size + other.size - skip - fade)
    other.copyInto(all, one.size, skip + fade)
    for (i in 0 until fade) all[one.size - fade + i] = ((one[one.size - fade + i] * (fade - i) + other[skip + i] * i) / fade.toFloat()).toInt().toShort()
    return all
}

/** How alike [many] samples are, from -1 to 1. */
private fun likeness(one: ShortArray, from: Int, other: ShortArray, begin: Int, many: Int): Float {
    var both = 0.0; var a = 1.0; var b = 1.0
    for (i in 0 until many step 2) {
        val x = one[from + i].toDouble(); val y = other[begin + i].toDouble()
        both += x * y
        a += x * x
        b += y * y
    }
    return (both / sqrt(a * b)).toFloat()
}
