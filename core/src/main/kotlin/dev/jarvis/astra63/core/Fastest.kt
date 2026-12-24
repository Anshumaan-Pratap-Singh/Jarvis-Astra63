package dev.jarvis.astra63.core

import kotlin.math.min

/**
 * How one way of sharing out the work did for a few seconds.
 *
 * @property drawsOnChip The graphics chip drew the character, and not the processor.
 * @property thinksOnChip The same for the language model.
 * @property pictures How many the character showed in a second.
 * @property late The share of them that came later than they should have.
 * @property words How fast the language model wrote, in words a second. Null when there was none.
 * @property waits How many seconds its first word took.
 * @property eased The character moved half as often, to leave more of the phone to the language model.
 */
data class Trial(
    val drawsOnChip: Boolean, val thinksOnChip: Boolean, val pictures: Double, val late: Double, val words: Double?,
    val waits: Double = 0.0, val eased: Boolean = false,
) {
    /** From 0 to 1. */
    val smooth get() = min(pictures / WISHED, 1.0) * (1 - late)

    /** How many seconds it takes until there is something to listen to: the first word and a sentence or two after it. */
    val answers get() = words?.let { waits + SENTENCE / it.coerceAtLeast(0.01) }

    companion object {
        /** More pictures than this in a second look no smoother. */
        const val WISHED = 57.0
        private const val SENTENCE = 20
    }
}

/** Below this the character jerks. An even 30 pictures a second are well above it. */
private const val JERKS = 0.4

/** Nobody notices that an answer takes this much longer. */
private const val AS_QUICK = 1.12

/**
 * The way that is best on this phone. The owner waits for the answers, so they count most (24 December 2026): of those
 * that are about as quick, the smoothest one wins. One in which the character jerks only wins when he always does. Null
 * when nothing could be tried.
 */
fun fastest(trials: List<Trial>): Trial? {
    val even = trials.filter { it.smooth >= JERKS }.ifEmpty { return trials.maxByOrNull { it.smooth } }
    val quickest = even.mapNotNull { it.answers }.minOrNull() ?: return even.maxByOrNull { it.smooth }
    return even.filter { one -> one.answers.let { it != null && it <= quickest * AS_QUICK } }.maxByOrNull { it.smooth }
}
