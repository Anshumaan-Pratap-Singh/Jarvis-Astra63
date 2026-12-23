package dev.jarvis.astra63.core.speaking

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RATE = 24_000

class SpliceTest {
    private fun tone(ms: Int, hz: Int, loud: Int = 9_000) = ShortArray(RATE * ms / 1000) { (loud * sin(2 * PI * hz * it / RATE)).toInt().toShort() }
    private val gap = ShortArray(RATE * 60 / 1000)

    /** Three words of low sound with short rests between them. */
    private val sentence = tone(300, 200) + gap + tone(300, 200) + gap + tone(300, 200)

    /** How much of [sound] is at [hz], from 0 to 1. */
    private fun share(sound: ShortArray, hz: Int): Double {
        var a = 0.0; var b = 0.0; var all = 0.0
        for (i in sound.indices) {
            a += sound[i] * sin(2 * PI * hz * i / RATE)
            b += sound[i] * sin(2 * PI * hz * i / RATE + PI / 2)
            all += sound[i].toDouble() * sound[i]
        }
        return 2 * (a * a + b * b) / (all * sound.size)
    }

    @Test fun `a word takes the place of another and leaves the rest alone`() {
        val made = checkNotNull(spliced(sentence, RATE, "Mama, Shiva, mama", listOf(6..10 to tone(500, 1_000, 3_000))))
        assertTrue("${made.size}", abs(made.size * 1000 / RATE - (sentence.size * 1000 / RATE + 200)) <= 80)
        assertArrayEquals("the beginning is as it was", sentence.copyOf(RATE / 4), made.copyOf(RATE / 4))
        assertArrayEquals("and so is the end", sentence.copyOfRange(sentence.size - RATE / 4, sentence.size), made.copyOfRange(made.size - RATE / 4, made.size))
        val middle = made.copyOfRange(made.size / 2 - RATE / 10, made.size / 2 + RATE / 10)
        assertTrue("the new word is there", share(middle, 1_000) > 0.9)
        assertTrue("and about as loud as the others", middle.maxOf { it.toInt() } in 4_000..9_500)
    }

    @Test fun `first and last words leave nothing behind`() {
        val made = checkNotNull(spliced(sentence, RATE, "Shiva, mama, Krishna", listOf(0..4 to tone(400, 1_000), 13..19 to tone(400, 1_000))))
        assertTrue(share(made.copyOf(RATE / 4), 1_000) > 0.9)
        assertTrue(share(made.copyOfRange(made.size - RATE / 4, made.size), 1_000) > 0.9)
    }

    @Test fun `without other words or without room nothing changes`() {
        assertArrayEquals(sentence, spliced(sentence, RATE, "Mama, mama, mama", emptyList()))
        assertNull(spliced(ShortArray(200), RATE, "Mama Shiva mama", listOf(5..9 to tone(100, 1_000))))
        assertEquals(0, rested(gap, RATE, 240).size)
    }
}
