package dev.jarvis.astra63.visual

import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.Slider
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.round
import kotlin.math.roundToInt

/** A value of this slider as a person would write it, such as "−2.5 cm", "30°" or "£4.50". */
internal fun Slider.say(value: Double): String {
    val money = unit in setOf("£", "$", "€")
    val whole = round(value) == value
    val places = if (money && !whole) 2 else decimals(step)
    var number = String.format(Locale.UK, "%.${places}f", abs(value))
    if ('.' in number && (whole || !money)) number = number.trimEnd('0').trimEnd('.')
    val point = number.indexOf('.').let { if (it < 0) number.length else it }
    // Long numbers are easier to read in groups of three, as in the picture itself.
    if (point >= 5) number = number.take(point).reversed().chunked(3).joinToString("\u2009").reversed() + number.drop(point)
    val minus = if (value < 0 && number.any { it in '1'..'9' }) "−" else ""
    return when {
        unit.isEmpty() -> "$minus$number"
        money -> "$minus$unit$number"
        unit in setOf("°", "%", "×", "′", "″") -> "$minus$number$unit"
        // The space must not break, so that the unit stays with its number.
        else -> "$minus$number\u00a0${if (number == "1") ONE[unit] ?: unit else unit}"
    }
}

private val ONE = listOf(
    "seconds", "minutes", "hours", "days", "weeks", "months", "years", "metres", "kilometres", "centimetres", "millimetres",
    "miles", "grams", "kilograms", "litres", "degrees", "times", "turns", "sides", "points", "pounds", "items", "cups",
).associateWith { it.dropLast(1) } + mapOf("people" to "person", "children" to "child")

/** How many decimal places a step needs, such as 2 for 0.25. */
private fun decimals(step: Double): Int {
    if (!step.isFinite() || step <= 0) return 2
    for (places in 0..4) {
        val scaled = step * 10.0.pow(places)
        if (round(scaled) >= 1 && abs(scaled - round(scaled)) < 1e-6) return places
    }
    return ceil(-log10(step)).toInt().coerceIn(0, 6)
}

/** The nearest value that the slider can stop at. */
internal fun Slider.nearest(value: Double): Double {
    if (step <= 0 || value <= from) return value.coerceIn(from, maxOf(from, to))
    return (from + round((value - from) / step) * step).coerceIn(from, maxOf(from, to))
}

/** Where a value is along the slider, from 0 to 1. */
internal fun Slider.share(value: Double): Float =
    if (to > from) ((value - from) / (to - from)).toFloat().coerceIn(0f, 1f) else 0f

internal fun Slider.at(share: Float): Double = nearest(from + (to - from) * share)

/** How many stops there are between the ends when that is few enough to step through, or 0. */
internal fun Slider.stops(): Int = if (step > 0) ((to - from) / step).roundToInt().takeIf { it in 2..40 }?.minus(1) ?: 0 else 0

/**
 * What stays from [old] when the owner asks for a change. A slider keeps its value, unless the change gave it a new
 * start. While the model only adds lines, everything stays.
 */
internal fun kept(values: Map<String, Double>, old: Picture, new: Picture): Map<String, Double> {
    if (values.isEmpty()) return values
    val grew = new.source.startsWith(old.source.trimEnd())
    val before = old.sliders.associateBy { it.name }
    val sliders = new.sliders.associateBy { it.name }
    return values.mapNotNull { (name, value) ->
        val slider = sliders[name]
        when {
            slider == null -> (name to value).takeIf { grew }
            before[name]?.start == slider.start -> name to slider.nearest(value)
            else -> null
        }
    }.toMap()
}

/** Decides when a drag should be felt: at each new choice, and at round numbers along a smooth one. */
internal class Ticks(private var values: Map<String, Double>, private var x: Float, private var y: Float) {
    private val steps = HashMap<String, Double>()
    private var sinceTick = 0f

    fun due(now: Map<String, Double>, toX: Float, toY: Float): Boolean {
        val moved = hypot(toX - x, toY - y)
        x = toX
        y = toY
        sinceTick += moved
        var crossed = false
        for ((name, value) in now) {
            val old = values[name] ?: continue
            if (value == old || moved == 0f) continue
            val step = steps.getOrPut(name) { if (isWhole(value) && isWhole(old)) 1.0 else tidy(abs(value - old) / moved * APART) }
            if (step > 0 && floor(value / step) != floor(old / step)) crossed = true
        }
        values = now
        return (crossed && sinceTick >= LEAST_APART).also { if (it) sinceTick = 0f }
    }

    private fun isWhole(value: Double) = round(value) == value

    /** The nearest of 1, 2, 5, 10, 20 and so on. */
    private fun tidy(value: Double): Double {
        if (!value.isFinite() || value <= 0) return 0.0
        val ten = 10.0.pow(floor(log10(value)))
        return ten * when { value / ten < 1.5 -> 1; value / ten < 3.5 -> 2; value / ten < 7.5 -> 5; else -> 10 }
    }

    private companion object {
        /** How far a finger moves between ticks, in dp. */
        const val APART = 28.0
        const val LEAST_APART = 10f
    }
}
