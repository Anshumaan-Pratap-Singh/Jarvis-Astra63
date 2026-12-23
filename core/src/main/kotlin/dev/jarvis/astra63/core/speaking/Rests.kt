package dev.jarvis.astra63.core.speaking

import kotlin.math.abs

/** Quieter than anybody hears. */
internal const val SILENCE = 160

/** Keeps soft consonants at the edges, about 10 milliseconds. */
internal const val EDGE = 240

/**
 * Leaves out the silence before and after what is said, and makes every rest inside it at most [mostMs] long. A voice
 * that waits as long at a comma as others do between sentences sounds as if it had got stuck.
 */
fun rested(samples: ShortArray, rate: Int, mostMs: Int): ShortArray {
    val first = samples.indexOfFirst { abs(it.toInt()) > SILENCE }
    if (first < 0) return ShortArray(0)
    val most = (rate * mostMs / 1000).coerceAtLeast(2 * EDGE)
    val out = ShortArray(samples.size)
    var size = 0
    fun keep(from: Int, to: Int) {
        samples.copyInto(out, size, from, to)
        size += to - from
    }
    var from = (first - EDGE).coerceAtLeast(0)
    var loud = first
    for (i in first + 1 until samples.size) {
        if (abs(samples[i].toInt()) <= SILENCE) continue
        if (i - loud > most) {
            keep(from, loud + most / 2)
            from = i - (most - most / 2)
        }
        loud = i
    }
    keep(from, (loud + 1 + EDGE).coerceAtMost(samples.size))
    return out.copyOf(size)
}
