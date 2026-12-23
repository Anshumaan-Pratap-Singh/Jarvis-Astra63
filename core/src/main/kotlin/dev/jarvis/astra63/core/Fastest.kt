package dev.jarvis.astra63.core

import kotlin.math.min
import kotlin.math.sqrt

/**
 * How one way of sharing out the work did for a few seconds.
 *
 * @property drawsOnChip The graphics chip drew the character, and not the processor.
 * @property thinksOnChip The same for the language model.
 * @property pictures How many the character showed in a second.
 * @property late The share of them that came later than they should have.
 * @property words How fast the language model wrote, in pieces of words a second. Null when there was none.
 */
data class Trial(val drawsOnChip: Boolean, val thinksOnChip: Boolean, val pictures: Double, val late: Double, val words: Double?) {
    /** From 0 to 1. */
    val smooth get() = min(pictures / WISHED, 1.0) * (1 - late)

    companion object {
        /** More pictures than this in a second look no smoother. */
        const val WISHED = 57.0
    }
}

/**
 * The way that is best on this phone. How even the character moves counts most, because that is what the owner sees. Of
 * two that are about as smooth, the one with the faster replies wins. Null when nothing could be tried.
 */
fun fastest(trials: List<Trial>): Trial? = trials.maxByOrNull { it.smooth * it.smooth * sqrt(it.words ?: 1.0) }
