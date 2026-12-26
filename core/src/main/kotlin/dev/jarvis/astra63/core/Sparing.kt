package dev.jarvis.astra63.core

import java.util.Locale

/**
 * Finds out during ordinary answers whether the language model writes faster while the character moves only half as often.
 * Both need the phone's memory and its power, even when one works on the graphics chip and the other on the processor, and
 * how much that matters is different on each phone. So the first answers take turns, and then whatever was better stays.
 *
 * @param read What was saved under a name, or null.
 * @param save Keeps something under a name.
 * @param drawn How many pictures of him the processor has drawn so far while the model had the chip.
 * @param ease Tells whoever draws him to do it half as often, or not.
 */
class Sparing(private val read: (String) -> String?, private val save: (String, String) -> Unit, private val drawn: () -> Int, private val ease: (Boolean) -> Unit) {
    private var model = ""
    private var full = emptyList<Double>()
    private var eased = emptyList<Double>()
    private var settled: Boolean? = null
    private var eases = false
    private var before = 0
    private var forced = false

    /** [model] starts to write an answer. */
    @Synchronized fun begin(model: String) {
        if (forced) return
        if (model != this.model) open(model)
        eases = settled ?: (eased.size < full.size)
        before = drawn()
        ease(eases)
    }

    /** It wrote [pieces] pieces of words, [rate] of them in a second. */
    @Synchronized fun wrote(pieces: Int, rate: Double) {
        // A short answer says little about the speed, and one that he wasn't on the screen for says nothing about him.
        if (forced || settled != null || model.isEmpty() || pieces < ENOUGH || (drawn() - before) * rate < pieces * SEEN) return
        if (eases) eased = eased + rate else full = full + rate
        if (full.size >= TURNS && eased.size >= TURNS) settled = middle(eased) > middle(full) * WORTH_IT
        keep()
    }

    /** The owner had both compared at once, and [eases] was better or not. */
    @Synchronized fun settle(model: String, eases: Boolean) {
        open(model)
        settled = eases
        keep()
    }

    /** For a comparison: [eases] holds until this is called with null. */
    @Synchronized fun force(eases: Boolean?) {
        forced = eases != null
        ease(eases ?: false)
    }

    /** For the speed report. Null before anything is known. */
    @Synchronized fun describe(): String? {
        if (full.isEmpty() || eased.isEmpty()) return settled?.let { if (it) "I move half as often while I think, because that is quicker here." else null }
        val found = when (settled) {
            null -> "still comparing"
            true -> "so I move half as often while I think"
            false -> "so I keep moving at the full pace"
        }
        return String.format(Locale.UK, "While I move at the full pace I write %.1f pieces of words a second, and %.1f at half of it: %s.", middle(full), middle(eased), found)
    }

    private fun open(model: String) {
        this.model = model
        val (one, two, three) = read(model)?.split(';')?.takeIf { it.size == 3 } ?: listOf("", "", "")
        fun rates(text: String) = text.split(',').mapNotNull { it.toDoubleOrNull() }
        full = rates(one)
        eased = rates(two)
        settled = three.toBooleanStrictOrNull()
    }

    private fun keep() = save(model, listOf(full.joinToString(","), eased.joinToString(","), settled?.toString().orEmpty()).joinToString(";"))

    private fun middle(rates: List<Double>) = rates.sorted().let { (it[(it.size - 1) / 2] + it[it.size / 2]) / 2 }

    private companion object {
        /** Answers of each kind before it is decided. */
        const val TURNS = 4
        const val ENOUGH = 40

        /** So many pictures for each second of writing, or he was hardly there. */
        const val SEEN = 15

        /** Smooth movement is worth more to the owner than a difference that nobody notices. */
        const val WORTH_IT = 1.08
    }
}
