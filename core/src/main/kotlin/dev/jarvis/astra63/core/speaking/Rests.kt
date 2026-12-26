package dev.jarvis.astra63.core.speaking

import kotlin.math.abs

/** Quieter than anybody hears. */
internal const val SILENCE = 160

/** Keeps soft consonants at the edges, about 10 milliseconds. */
internal const val EDGE = 240

/** A sound this short with a long rest between it and everything else is a click. */
private const val CLICK_MS = 20

/**
 * Leaves out the silence before and after what is said, and makes every rest inside it at most [mostMs] long. A voice
 * that waits as long at a comma as others do between sentences sounds as if it had got stuck, and so does one that clicks
 * and then waits before it begins.
 */
fun rested(samples: ShortArray, rate: Int, mostMs: Int): ShortArray {
    val most = (rate * mostMs / 1000).coerceAtLeast(2 * EDGE)
    // What is heard between two long rests, from its first sound to its last.
    val runs = ArrayDeque<IntRange>()
    for (i in samples.indices) {
        if (abs(samples[i].toInt()) <= SILENCE) continue
        val last = runs.lastOrNull()
        if (last == null || i - last.last > most) runs += i..i else runs[runs.lastIndex] = last.first..i
    }
    val click = rate * CLICK_MS / 1000
    while (runs.size > 1 && runs.first().run { last - first } < click) runs.removeFirst()
    while (runs.size > 1 && runs.last().run { last - first } < click) runs.removeLast()
    if (runs.isEmpty()) return ShortArray(0)
    val out = ShortArray(samples.size)
    var size = 0
    runs.forEachIndexed { n, run ->
        val from = if (n == 0) (run.first - EDGE).coerceAtLeast(0) else run.first - (most - most / 2)
        val to = if (n == runs.lastIndex) (run.last + 1 + EDGE).coerceAtMost(samples.size) else run.last + most / 2
        samples.copyInto(out, size, from, to)
        size += to - from
    }
    return out.copyOf(size)
}
