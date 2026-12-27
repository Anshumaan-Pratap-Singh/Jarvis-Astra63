package dev.jarvis.astra63.core

/** Which processor cores the voice has to itself and which are left for everything else, one bit for each core. */
class Cores(val voice: Long, val others: Long) {
    val all get() = voice or others
}

/** The voice has as many threads as this. */
const val VOICE_CORES = 3

/**
 * Gives the voice the three strongest cores, so that nothing makes it wait. Null when a phone has too few strong ones
 * for that, because then everything is better off where there happens to be room.
 *
 * @param strengths How much each core can do in the same time, in any unit.
 */
fun shareCores(strengths: List<Int>): Cores? {
    if (strengths.size > Long.SIZE_BITS) return null
    val strong = strongCores(strengths)
    if (strong.size <= VOICE_CORES) return null
    val voice = strong.take(VOICE_CORES).fold(0L) { sum, core -> sum or (1L shl core) }
    return Cores(voice, strengths.indices.fold(0L) { sum, core -> sum or (1L shl core) } and voice.inv())
}

/** The cores that can do at least half of what the strongest can, the strongest first. */
fun strongCores(strengths: List<Int>): List<Int> {
    val most = strengths.maxOrNull() ?: return emptyList()
    return strengths.indices.filter { strengths[it] > 0 && strengths[it] * 2L >= most }.sortedByDescending { strengths[it] }
}
