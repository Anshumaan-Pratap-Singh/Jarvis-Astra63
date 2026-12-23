package dev.jarvis.astra63.core.visual

// Items whose names have been looked up, ready to be drawn.

/** Words that may have live numbers in them. */
internal class Wording(private val parts: List<Any>) {
    val moves = parts.any { it is Formula && it.moves }
    val fixed = parts.all { it is String }
    private val whole = if (fixed) parts.joinToString("") else null

    fun at(slots: DoubleArray): String = whole ?: buildString {
        for (part in parts) append(if (part is Formula) written(part.at(slots), keep = part.moves && !isWhole(part, slots), commas = false) else part)
    }.take(300)

    private fun isWhole(part: Formula, slots: DoubleArray) = part.at(slots).let { it == Math.rint(it) }
}

internal class Style(
    val ink: Ink?, val label: Wording?, val size: Formula?, val weight: Float, val dashed: Boolean, val hollow: Boolean, val faint: Boolean,
    val shown: Formula?, val turn: Formula?,
) {
    fun isShown(slots: DoubleArray) = shown == null || shown.at(slots).let { it != 0.0 && !it.isNaN() }

    /** The colour of a name beside something that is filled with [ink], which needs no second hint of what it belongs to. */
    val words get() = if (ink == Ink.Quiet || hollow && ink != null) ink else Ink.Line
}

/** The most times one line can be repeated. */
internal const val MOST_TURNS = 500

internal class Turns(private val slot: Int, private val from: Formula, private val to: Formula, private val step: Formula?) {
    /** How many times it goes round, before any limit. */
    fun count(slots: DoubleArray): Double {
        val by = step(slots)
        val count = Math.floor((to.at(slots) - from.at(slots)) / by + 1e-6) + 1
        return if (count.isNaN() || by == 0.0) 0.0 else maxOf(0.0, count)
    }

    private fun step(slots: DoubleArray): Double {
        val by = step?.at(slots) ?: return if (to.at(slots) < from.at(slots) && to.fixed) -1.0 else 1.0
        // from 10 to 0 step 2 goes down.
        return if (by > 0 && to.at(slots) < from.at(slots)) -by else by
    }

    fun set(slots: DoubleArray, turn: Int) { slots[slot] = from.at(slots) + turn * step(slots) }
}

/** Does [act] for every turn of [loops], with the number of the turn. */
internal inline fun everyTurn(loops: List<Turns>, slots: DoubleArray, act: (Int) -> Unit) {
    if (loops.isEmpty()) { act(0); return }
    val outer = loops[0].count(slots).coerceAtMost(MOST_TURNS.toDouble()).toInt()
    var done = 0
    for (i in 0 until outer) {
        loops[0].set(slots, i)
        if (loops.size == 1) { act(done++); continue }
        val inner = loops[1].count(slots).coerceAtMost(MOST_TURNS.toDouble()).toInt()
        for (j in 0 until inner) {
            if (done >= MOST_TURNS) return
            loops[1].set(slots, j)
            act(done++)
        }
    }
}

/** Something in the plane. */
internal sealed class Thing(val part: Int, val style: Style, val loops: List<Turns>)

internal class ShapeThing(part: Int, style: Style, loops: List<Turns>, val shape: Shape, val of: List<Formula>, val sides: Int) : Thing(part, style, loops) {
    val moves = of.any { it.moves } || style.turn?.moves == true || style.shown?.moves == true

    /** Whether its size means something, so that the plane should not be stretched. */
    val sized = shape !in setOf(Shape.Line, Shape.Arrow, Shape.Text, Shape.Spring) && !isDot
    val isDot get() = shape == Shape.Circle && of.size == 2
}

internal class CurveThing(part: Int, style: Style, loops: List<Turns>, val x: Formula, val y: Formula, val slot: Int, val from: Formula, val to: Formula) : Thing(part, style, loops)

/** @property name What the graph is a graph of, usually x. */
internal class PlotThing(
    part: Int, style: Style, loops: List<Turns>, val item: Int, val y: Formula, val other: Formula?, val shade: Boolean, val slot: Int, val name: String,
    val from: Formula?, val to: Formula?, val inPi: Boolean,
) : Thing(part, style, loops)

internal class PointsThing(part: Int, style: Style, loops: List<Turns>, val points: List<Point>) : Thing(part, style, loops) {
    class Point(val x: Formula, val y: Formula, val label: Wording?, val ink: Ink?)
}
