package dev.jarvis.astra63.core.speaking

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RATE = 24_000

class SpliceTest {
    /** Something like a vowel: a buzz of so many swings a second that rings at [ring]. */
    private fun vowel(ms: Int, swings: Int, ring: Int, loud: Int = 9_000) = ShortArray(RATE * ms / 1000) { i ->
        val since = (i % (RATE / swings)) / RATE.toDouble()
        (loud * exp(-since * 350) * sin(2 * PI * ring * since + 0.5)).toInt().toShort()
    }
    private val gap = ShortArray(RATE * 60 / 1000)

    /** Three words with short rests between them. */
    private val sentence = vowel(300, 120, 500) + gap + vowel(300, 120, 500) + gap + vowel(300, 120, 500)

    /** How much of [sound] rings at [hz]. */
    private fun rings(sound: ShortArray, hz: Int): Double {
        var a = 0.0; var b = 0.0; var all = 1.0
        for (i in sound.indices) {
            a += sound[i] * sin(2 * PI * hz * i / RATE)
            b += sound[i] * sin(2 * PI * hz * i / RATE + PI / 2)
            all += sound[i].toDouble() * sound[i]
        }
        return 2 * (a * a + b * b) / (all * sound.size)
    }

    /** The bands are as wide as the swings are fast, so all of them near [hz] count. */
    private fun near(sound: ShortArray, hz: Int) = (-300..300 step 10).sumOf { rings(sound, hz + it) }

    private fun swings(sound: ShortArray) = Tune(sound, RATE).swings.filter { it > 0 }.sorted().let { RATE / it[it.size / 2] }

    @Test fun `hears how high a voice is`() {
        for (high in listOf(90, 120, 200, 260)) assertEquals(high.toFloat(), swings(vowel(400, high, 600)), high * 0.03f)
        assertTrue("silence has no pitch", Tune(gap, RATE).swings.all { it == 0f })
    }

    @Test fun `sings higher and shorter with the same voice`() {
        val low = vowel(500, 120, 600)
        val high = sung(low, RATE, 0.8f) { 0.8f }
        assertEquals(low.size * 0.8, high.size.toDouble(), 2.0)
        assertEquals(150f, swings(high.copyOfRange(high.size / 5, high.size * 4 / 5)), 6f)
        assertTrue("it still rings at the same place", near(high, 600) > near(high, 1_100) * 2)
    }

    @Test fun `a word takes the place of another and leaves the rest alone`() {
        val made = checkNotNull(spliced(sentence, RATE, "Mama, Shiva, mama", listOf(6..10 to vowel(400, 150, 1_500, 3_000))))
        assertArrayEquals("the beginning is as it was", sentence.copyOf(RATE / 4), made.copyOf(RATE / 4))
        assertArrayEquals("and so is the end", sentence.copyOfRange(sentence.size - RATE / 4, sentence.size), made.copyOfRange(made.size - RATE / 4, made.size))
        val middle = made.copyOfRange(made.size / 2 - RATE / 20, made.size / 2 + RATE / 20)
        assertTrue("the new word is there", near(middle, 1_500) > near(middle, 500) * 2)
        assertEquals("as high as the voice around it", 120f, swings(middle), 8f)
        assertTrue("and about as loud", middle.maxOf { abs(it.toInt()) } in 4_000..12_000)
        assertTrue("not much longer than what was there", made.size < sentence.size + RATE * 80 / 1000)
    }

    @Test fun `first and last words leave nothing behind`() {
        val made = checkNotNull(spliced(sentence, RATE, "Shiva, mama, Krishna", listOf(0..4 to vowel(400, 120, 1_500), 13..19 to vowel(400, 120, 1_500))))
        for (end in listOf(made.copyOf(RATE / 5), made.copyOfRange(made.size - RATE / 5, made.size))) assertTrue(near(end, 1_500) > near(end, 500) * 2)
    }

    @Test fun `without other words or without room nothing changes`() {
        assertArrayEquals(sentence, spliced(sentence, RATE, "Mama, mama, mama", emptyList()))
        assertNull(spliced(ShortArray(200), RATE, "Mama Shiva mama", listOf(5..9 to vowel(100, 120, 1_500))))
        assertEquals(0, rested(gap, RATE, 240).size)
    }
}
