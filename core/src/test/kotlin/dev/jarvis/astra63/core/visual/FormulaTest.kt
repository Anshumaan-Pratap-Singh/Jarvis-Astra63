package dev.jarvis.astra63.core.visual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FormulaTest {
    private fun value(text: String, vararg names: Pair<String, Double>): Double {
        val binder = Binder(names.associate { it.first to Binder.Let(it.first, body = Constant(it.second)) })
        val reader = FormulaReader(tokens(text), names.mapTo(HashSet()) { it.first })
        val formula = binder.bind(reader.read())
        assertTrue("left over in $text", reader.done)
        return formula.at(DoubleArray(binder.slots).also { binder.settle(it) })
    }

    private fun check(expected: Double, text: String, vararg names: Pair<String, Double>) = assertEquals(text, expected, value(text, *names), 1e-9)

    @Test
    fun `sums follow the usual order`() {
        check(14.0, "2 + 3*4")
        check(-9.0, "-3^2")
        check(512.0, "2^3^2")
        check(0.25, "2^-2")
        check(2.0, "8/2/2")
        check(1.0, "7 % 3")
        check(2.0, "mod(-1, 3)")
        check(1.0, "2 < 3 and not 4 < 3")
        check(1.0, "0 < 2 <= 2")
        check(5.0, "if(1 > 2, 4, 5)")
        check(4.0, "2 > 1 ? 4 : 5")
        check(24.0, "4!")
    }

    @Test
    fun `sums can be written as people and models write them`() {
        check(10.0, "2x", "x" to 5.0)
        check(12.0, "3(x + 1)", "x" to 3.0)
        check(6.0, "2 pi x / pi", "x" to 3.0)
        check(1.0, "sin²(x) + cos²(x)", "x" to 0.7)
        check(kotlin.math.sin(1.4) + 1, "sin 2x + 1", "x" to 0.7)
        check(0.5, "sin(30 deg)")
        check(0.5, "sin 30°")
        check(9.0, "x²", "x" to -3.0)
        check(3.0, "√9")
        check(3.0, "|x|", "x" to -3.0)
        check(6.0, "2 × 9 ÷ 3")
        check(-1.0, "2 − 3")
        check(8.0, "x**3", "x" to 2.0)
        check(2.0, "Math.sqrt(4)")
        check(6.0, "kx", "k" to 2.0, "x" to 3.0)
        check(3.0, "v_0", "v0" to 3.0)
        check(4.0, "ω", "omega" to 4.0)
        check(kotlin.math.asin(0.5), "sin^-1(0.5)")
    }

    @Test
    fun `it knows the functions of the language`() {
        check(2.0, "log(100)")
        check(3.0, "log(8, 2)")
        check(1.0, "ln e")
        check(3.0, "clamp(9, 1, 3)")
        check(2.5, "mix(1, 4, 0.5)")
        check(10.0, "choose(5, 2)")
        check(0.24609375, "binomial(5, 10, 0.5)")
        check(0.3989422804014327, "normal(0)")
        check(25.0 / 12, "sum(k, 1, 4, 1/k)")
        check(24.0, "product(k, 1, 4, k)")
        assertEquals(value("random(4)"), value("random(4)"), 0.0)
        assertTrue(value("random(1, 6)") in 1.0..6.0)
        check(0.0, "walk(0)")
        assertEquals(1.0, kotlin.math.abs(value("walk(8)") - value("walk(7)")), 1e-12)
    }

    @Test
    fun `nonsense is explained and never overflows`() {
        for (text in listOf("", "2 +", "sin", "a?", "* 3", "sin()", "if(1)", "foo(1, 2)", "sum(1, 2)")) {
            val problem = assertThrows(text, Throwable::class.java) { value(text) }
            assertTrue("$text: $problem", problem is Puzzled || problem is Missing || problem is AssertionError)
        }
        assertThrows(Puzzled::class.java) { value("(".repeat(500) + "1") }
        assertThrows(Puzzled::class.java) { value(List(900) { "1" }.joinToString("+")) }
        assertTrue(value("1/0").isInfinite())
        assertTrue(value("0/0").isNaN())
        assertTrue(value("fact(9999)").isInfinite())
    }

    @Test
    fun `figures are written as people write them`() {
        assertEquals("−1.5", written(-1.5))
        assertEquals("7,040", written(7039.99))
        assertEquals("149,600,000", written(1.496e8))
        assertEquals("5.97 × 10²⁴", written(5.97e24))
        assertEquals("1.6 × 10⁻¹⁹", written(1.6e-19))
        assertEquals("0", written(1.2246467991473532e-16))
        assertEquals("0", written(-0.0001, 2))
        assertEquals("1914", written(1914.0, commas = false))
        assertEquals("£5.50", amount(5.5, 1, "£"))
        assertEquals("−£3", amount(-3.0, 1, "£"))
        assertEquals("3π/2", inPi(1.5 * Math.PI))
        assertEquals(listOf(0.0, 5.0, 10.0), ticks(0.0, 12.0, 4))
    }
}
