package dev.jarvis.astra63.core.sums

import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import java.math.RoundingMode

/** A fraction in its lowest terms, so that 0.1 + 0.2 is 0.3 and a third stays a third. */
internal class Exact private constructor(val over: BigInteger, val under: BigInteger) : Comparable<Exact> {
    val whole get() = under == BigInteger.ONE
    val sign get() = over.signum()

    operator fun plus(other: Exact) = of(over * other.under + other.over * under, under * other.under)
    operator fun minus(other: Exact) = of(over * other.under - other.over * under, under * other.under)
    operator fun times(other: Exact) = of(over * other.over, under * other.under)

    /** Throws [ArithmeticException] for a division by zero. */
    operator fun div(other: Exact) = of(over * other.under, under * other.over)
    override fun compareTo(other: Exact) = (over * other.under).compareTo(other.over * under)

    /** Null when the result would be too long to be of any use. */
    fun power(by: Int): Exact? {
        val size = kotlin.math.abs(by)
        if (maxOf(over.bitLength(), under.bitLength()).toLong() * size > MOST_BITS) return null
        val raised = of(over.pow(size), under.pow(size))
        return if (by < 0) of(BigInteger.ONE) / raised else raised
    }

    /** The exact root, or null when there is none. */
    fun root(of: Int): Exact? {
        if (sign < 0 && of % 2 == 0) return null
        fun whole(value: BigInteger): BigInteger? {
            if (value.bitLength() > 900) return null
            val near = Math.round(Math.pow(value.abs().toDouble(), 1.0 / of))
            // A double finds the neighbourhood of a large root, and whole numbers settle it.
            var guess = BigInteger.valueOf(near)
            if (of == 2) guess = value.abs().sqrt()
            return listOf(guess - BigInteger.ONE, guess, guess + BigInteger.ONE).firstOrNull { it.signum() >= 0 && it.pow(of) == value.abs() }?.let { if (value.signum() < 0) it.negate() else it }
        }
        return Exact(whole(over) ?: return null, whole(under) ?: return null)
    }

    fun toDouble() = BigDecimal(over).divide(BigDecimal(under), MathContext.DECIMAL64).toDouble()
    fun rounded(digits: Int): BigDecimal = BigDecimal(over).divide(BigDecimal(under), MathContext(digits, RoundingMode.HALF_UP))

    /** The whole decimal, or null when it never ends or is longer than [digits]. */
    fun decimal(digits: Int): BigDecimal? = try {
        BigDecimal(over).divide(BigDecimal(under)).stripTrailingZeros().takeIf { it.precision() <= digits || whole }
    } catch (_: ArithmeticException) {
        null
    }

    companion object {
        private const val MOST_BITS = 4_000L
        fun of(over: BigInteger, under: BigInteger = BigInteger.ONE): Exact {
            if (under.signum() == 0) throw ArithmeticException("Division by zero")
            val shared = over.gcd(under).max(BigInteger.ONE).let { if (under.signum() < 0) it.negate() else it }
            return Exact(over / shared, under / shared)
        }
        fun of(value: Long) = of(BigInteger.valueOf(value))
        fun of(text: String): Exact = BigDecimal(text).let { if (it.scale() > 0) of(it.unscaledValue(), BigInteger.TEN.pow(it.scale())) else of(it.toBigIntegerExact()) }
    }
}

/** 1234567.5 as 1,234,567.5, with a real minus. */
internal fun written(value: BigDecimal): String {
    val plain = value.stripTrailingZeros().toPlainString()
    val whole = plain.removePrefix("-").substringBefore('.')
    val rest = plain.substringAfter('.', "")
    val grouped = if (whole.length < 5) whole else whole.reversed().chunked(3).joinToString(",").reversed()
    return (if (value.signum() < 0) "−" else "") + grouped + if (rest.isEmpty()) "" else ".$rest"
}

/** Numbers too large or too small to read are written as 1.234 × 10^30. */
internal fun legible(value: BigDecimal): String {
    val size = value.precision() - value.scale() - 1
    if (value.signum() == 0 || size in -6..20) return written(value)
    return written(value.movePointLeft(size).round(MathContext(6)).stripTrailingZeros()) + " × 10^" + size.toString().replace('-', '−')
}
