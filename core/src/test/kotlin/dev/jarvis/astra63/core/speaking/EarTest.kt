package dev.jarvis.astra63.core.speaking

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** No recording may be in this repository, so these sounds are only something like speech. How well it hears the voices is in docs/DECISIONS.md. */
class EarTest {
    private fun silence(ms: Int, rate: Int) = ShortArray(rate * ms / 1000)

    /** Something like an AA: a buzz of 120 swings a second that rings at three places. */
    private fun vowel(ms: Int, rate: Int) = ShortArray(rate * ms / 1000) { i ->
        val since = i % (rate / 120) / rate.toDouble()
        (listOf(700 to 9_000, 1_200 to 6_000, 2_600 to 1_500).sumOf { (hz, loud) -> loud * exp(-since * 400) * sin(2 * PI * hz * since + 0.5) }).toInt().toShort()
    }

    /** Something like an S: noise without its low half. */
    private fun hiss(ms: Int, rate: Int): ShortArray {
        val random = Random(4)
        var last = 0.0
        return ShortArray(rate * ms / 1000) { val next = random.nextDouble(-1.0, 1.0); ((next - last) * 1_800).toInt().toShort().also { last = next } }
    }

    @Test fun `hears a hiss, a vowel and silence, at any rate`() {
        for (rate in listOf(24_000, 44_100)) {
            val sound = silence(300, rate) + vowel(300, rate) + hiss(200, rate) + vowel(300, rate) + silence(300, rate)
            val misfits = misfits(bandsOf(sound, rate))
            assertEquals("a hundred times a second", 140, misfits.size)
            fun heard(ms: Int) = Phone.entries[misfits[ms / 10].let { all -> all.indices.minBy { all[it] } }]
            assertEquals(Phone.Rest, heard(100))
            assertEquals(Phone.S, heard(700))
            assertTrue("${heard(450)} is a vowel", heard(450) in listOf(Phone.AA, Phone.AE, Phone.EH, Phone.OH, Phone.UH))
        }
    }

    @Test fun `finds where a sound begins and ends`() {
        val rate = 44_100
        val sound = silence(150, rate) + vowel(250, rate) + hiss(180, rate) + vowel(250, rate) + silence(200, rate)
        val said = alignEnglish(listOf("asa"), listOf(listOf(Phone.AA, Phone.S, Phone.AA)), sound, rate).filter { it.phone != Phone.Rest }
        assertEquals(listOf(Phone.AA, Phone.S, Phone.AA), said.map { it.phone })
        for ((at, ms) in listOf(said[0].from to 150, said[1].from to 400, said[1].to to 580, said[2].to to 830)) assertTrue("${at * 1_000 / rate} is near $ms", abs(at * 1_000 / rate - ms) <= 40)
    }

    @Test fun `nothing to hear is nothing`() {
        assertEquals(0, bandsOf(ShortArray(0), 44_100).size)
        assertTrue(alignEnglish(listOf("mama"), listOf(soundsOf("mama")), ShortArray(100), 44_100).isEmpty())
    }
}
