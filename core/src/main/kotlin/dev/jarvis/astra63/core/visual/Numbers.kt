package dev.jarvis.astra63.core.visual

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/** The nearest of 1, 2 and 5 times a power of ten that is not less than [rough]. */
internal fun niceStep(rough: Double): Double {
    if (!(rough > 0) || rough.isInfinite()) return 1.0
    val power = 10.0.pow(floor(log10(rough)))
    val lead = rough / power
    return (if (lead <= 1.0000001) 1.0 else if (lead <= 2.0000001) 2.0 else if (lead <= 5.0000001) 5.0 else 10.0) * power
}

/** Round numbers from [low] to [high], at most [most] of them. */
internal fun ticks(low: Double, high: Double, most: Int): List<Double> {
    val step = niceStep((high - low) / maxOf(1, most))
    val first = ceil(low / step - 1e-6)
    val last = floor(high / step + 1e-6)
    if (last - first > 60 || (last - first).isNaN()) return emptyList()
    return (0..(last - first).toInt()).map { (first + it) * step + 0.0 }
}

/** How many decimal places numbers this far apart need. */
internal fun placesFor(step: Double): Int = if (!(step > 0) || step >= 1) 0 else minOf(9, ceil(-log10(step) - 1e-9).toInt())

private const val POWERS = "⁰¹²³⁴⁵⁶⁷⁸⁹"

/**
 * A number as people write it: −1.5, 12,000 or 6.02 × 10²³.
 *
 * @param places How many decimal places at most, or null for a sensible number of them.
 * @param keep Whether to write noughts at the end, so that a changing number does not jump about.
 * @param commas Whether 1914 is a quantity, as in 1,914 people, and not a year.
 */
internal fun written(value: Double, places: Int? = null, keep: Boolean = false, commas: Boolean = true): String {
    if (value.isNaN()) return "–"
    if (value.isInfinite()) return if (value > 0) "∞" else "−∞"
    val size = abs(value)
    // What is left after rounding errors is not worth writing, but a small number that somebody wrote is.
    val meant = size >= 1e-12 || java.math.BigDecimal(size.toString()).precision() <= 6
    if (size >= 1e12 || size > 0 && size < 1e-4 && meant && places == null) {
        var power = floor(log10(size)).toInt()
        var lead = size / 10.0.pow(power)
        if (lead >= 9.995) { lead = 1.0; power++ }
        val small = power.toString().map { if (it == '-') '⁻' else POWERS[it - '0'] }.joinToString("")
        return (if (value < 0) "−" else "") + written(lead, 2) + " × 10" + small
    }
    val most = places ?: when { size >= 1000 -> 0; size >= 100 -> 1; size >= 1 -> 2; size >= 0.1 -> 3; else -> 4 }
    var text = java.math.BigDecimal(size).setScale(most, java.math.RoundingMode.HALF_UP).toPlainString()
    if ('.' in text && !keep) text = text.trimEnd('0').trimEnd('.')
    val whole = text.substringBefore('.')
    val spaced = if (whole.length < 4 || whole.length == 4 && !commas) whole else whole.reversed().chunked(3).joinToString(",").reversed()
    val figure = if ('.' in text) spaced + "." + text.substringAfter('.') else spaced
    return if (value < 0 && figure.any { it in '1'..'9' }) "−$figure" else figure
}

/** A value with its unit. Money has either no pence or both figures of them. */
internal fun amount(value: Double, places: Int, unit: String, keep: Boolean = false): String {
    val money = unit.isNotEmpty() && unit[0] in "£$€¥" && places > 0
    val whole = abs(value - Math.rint(value)) < 0.005
    return withUnit(if (money) written(value, if (whole) 0 else 2, keep = true) else written(value, if (abs(value) >= 1e12) null else places, keep), unit)
}

/** The figure with its unit: £40, 25%, 3 mm. */
internal fun withUnit(figure: String, unit: String) = when {
    unit.isEmpty() -> figure
    unit.length == 1 && unit in "£$€¥" -> if (figure.startsWith("−")) "−" + unit + figure.drop(1) else unit + figure
    unit[0] in "£$€¥" -> (if (figure.startsWith("−")) "−" + unit[0] + figure.drop(1) else unit[0] + figure) + " " + unit.drop(1).trim()
    unit == "%" || unit == "°" || unit == "×" -> figure + unit
    else -> figure + "\u00a0" + unit
}

private val HALVES = mapOf(1 to "", 2 to "/2", 3 to "/3", 4 to "/4", 6 to "/6")

/** Multiples of π as people write them, or null when [value] is not one. */
internal fun inPi(value: Double): String? {
    for ((under, end) in HALVES) {
        val over = value * under / Math.PI
        val whole = Math.rint(over)
        if (abs(over - whole) > 1e-6 || abs(whole) > 99) continue
        if (whole == 0.0) return "0"
        val size = abs(whole).toInt()
        return (if (whole < 0) "−" else "") + (if (size == 1) "" else "$size") + "π" + end
    }
    return null
}
