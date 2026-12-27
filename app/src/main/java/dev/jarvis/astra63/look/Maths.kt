package dev.jarvis.astra63.look

/** What lies between [a] and [b], where 0 is the one and 1 the other. */
internal fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k

/** Goes from 0 to 1 while [x] goes from one of these to the other, gently at both ends. */
internal fun smooth(from: Float, to: Float, x: Float) = ((x - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
