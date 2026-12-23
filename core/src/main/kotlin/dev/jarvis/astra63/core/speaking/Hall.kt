package dev.jarvis.astra63.core.speaking

/** How long the echo goes on after the voice, in seconds. */
private const val TAIL = 0.5f
private const val SHARE = 0.16f

/** The sound as it would be in a stone hall: a quiet echo that fades. Four echoes of different lengths are mixed and then smeared twice. */
fun inHall(samples: ShortArray, rate: Int): ShortArray {
    if (samples.isEmpty()) return samples
    val size = samples.size + (rate * TAIL).toInt()
    val echo = FloatArray(size)
    for (ms in floatArrayOf(29.7f, 37.1f, 41.1f, 43.7f)) {
        val ring = FloatArray((rate * ms / 1000).toInt().coerceAtLeast(1))
        var soft = 0f
        var at = 0
        for (i in 0 until size) {
            val back = ring[at]
            // Stone swallows the high notes first.
            soft = back * 0.55f + soft * 0.45f
            ring[at] = (if (i < samples.size) samples[i].toFloat() else 0f) + soft * 0.74f
            echo[i] += back / 4
            if (++at == ring.size) at = 0
        }
    }
    for (ms in floatArrayOf(5f, 1.7f)) {
        val ring = FloatArray((rate * ms / 1000).toInt().coerceAtLeast(1))
        var at = 0
        for (i in 0 until size) {
            val back = ring[at]
            val now = echo[i] + 0.7f * back
            ring[at] = now
            echo[i] = back - 0.7f * now
            if (++at == ring.size) at = 0
        }
    }
    return ShortArray(size) { i ->
        // The last moment fades to nothing, so that it doesn't end with a click.
        val fade = ((size - i) / (rate * 0.1f)).coerceAtMost(1f)
        ((if (i < samples.size) samples[i].toFloat() else 0f) + echo[i] * SHARE * fade).toInt().coerceIn(-32_768, 32_767).toShort()
    }
}
