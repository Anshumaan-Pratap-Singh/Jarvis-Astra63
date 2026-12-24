package dev.jarvis.astra63.core.visual

/** Works out every name's value for some slider values and a time. */
internal fun interface Setting {
    fun at(values: Map<String, Double>, seconds: Double): DoubleArray
}

/** One of the things a picture stacks from top to bottom, such as a chart. */
internal abstract class Block {
    /** Whether it can be any height, as a graph can and a list cannot. */
    open val bends = false

    /** Whether a finger can turn it, when it is drawn deep. */
    open val turns = false

    /** The height it would like, whatever the time is. */
    abstract fun height(width: Float, type: Lettering): Float

    abstract fun draw(sheet: Sheet, top: Float, height: Float)

    /** See [Picture.tour]. */
    open fun tour(share: Double): Map<String, Double> = emptyMap()

    /** What it shows, in sentences. */
    abstract fun describe(slots: DoubleArray): String
}

/** From 0 to 1 while [share] does the same, but it sets out and arrives gently. */
internal fun gently(share: Double) = share.coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

/** The lowest and highest of some numbers. */
internal class Range(var low: Double = Double.POSITIVE_INFINITY, var high: Double = Double.NEGATIVE_INFINITY) {
    val size get() = high - low
    val some get() = low <= high
    fun add(value: Double) { if (value.isFinite()) { low = minOf(low, value); high = maxOf(high, value) } }
    fun add(other: Range) { if (other.some) { add(other.low); add(other.high) } }
    fun copy() = Range(low, high)

    /** Room for more, but never so much that this looks lost in it. */
    fun towards(all: Range, share: Double = 0.6): Range = if (!some) all else Range(maxOf(all.low, low - size * share), minOf(all.high, high + size * share)).also { it.add(this) }
}

/** [names] as people list them: a, b and c. */
internal fun listed(names: List<String>) = if (names.size < 2) names.joinToString("") else names.dropLast(1).joinToString(", ") + " and " + names.last()
