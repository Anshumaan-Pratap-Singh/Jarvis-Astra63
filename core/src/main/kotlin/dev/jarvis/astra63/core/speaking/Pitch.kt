package dev.jarvis.astra63.core.speaking

/** Plays sound at another [pitch], from 0.5 to 2. It then lasts that many times shorter, so ask the engine for slower or faster speech. */
fun pitched(samples: ShortArray, pitch: Float): ShortArray {
    if (pitch == 1f || samples.isEmpty()) return samples
    return ShortArray((samples.size / pitch).toInt().coerceAtLeast(1)) { i ->
        val at = i * pitch.toDouble()
        val from = at.toInt().coerceAtMost(samples.lastIndex)
        fun sample(index: Int) = samples[index.coerceIn(0, samples.lastIndex)].toDouble()
        val t = at - from
        val a = sample(from - 1); val b = sample(from); val c = sample(from + 1); val d = sample(from + 2)
        // A smooth curve through four samples, because straight lines between them would sound dull and gritty.
        (b + 0.5 * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)))).toInt().coerceIn(-32_768, 32_767).toShort()
    }
}
