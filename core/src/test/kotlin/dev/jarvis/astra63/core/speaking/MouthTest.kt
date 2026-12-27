package dev.jarvis.astra63.core.speaking

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val RATE = 16_000

class MouthTest {
    @Test fun knowsHowLoudItWillBe() {
        val mouth = Mouth()
        assertNull(mouth.loudness(0))
        mouth.sounds(floatArrayOf(0.1f, 0.2f, 0.3f, 0.4f), each = 100)
        assertNull("nothing is heard yet", mouth.loudness(0))
        mouth.heard(sample = 100, rate = 1_000)
        val now = System.nanoTime()
        assertEquals(0.2f, mouth.loudness(0, now)!!, 0f)
        assertEquals("a picture that is seen in a fifth of a second", 0.4f, mouth.loudness(200_000_000, now)!!, 0f)
        assertEquals("nobody knows that far", 0f, mouth.loudness(900_000_000, now)!!, 0f)
        mouth.rest()
        assertNull(mouth.loudness(0))
    }

    private fun sounds(word: String) = soundsOf(word).joinToString(" ")

    @Test fun knowsHowWordsSound() {
        assertEquals("H EH L OH OO", sounds("Hello,"))
        assertEquals("TH UH", sounds("the"))
        assertEquals("P L AE K", sounds("black"))
        assertEquals("M EH EE K", sounds("make"))
        assertEquals("N EH EE CH UH N", sounds("nation."))
        assertEquals("T EE EH N EH EE", sounds("DNA"))
        assertEquals(sounds("nineteen") + " " + sounds("forty") + " " + sounds("five"), sounds("1945"))
        assertEquals("IH P T", sounds("ipt"))
        assertEquals(emptyList<Phone>(), soundsOf("—"))
        // Letters of other languages and signs must never stop a reply.
        for (word in listOf("Überraschung", "π", "½", "你好", "3.5%", "x²", "co-op", "…", "99999999999999999999", "e", "007")) soundsOf(word)
    }

    /** A hum for vowels, a hiss for S and silence for P, which is enough to line them up. */
    private fun voice(vararg parts: Pair<Char, Int>): ShortArray {
        val random = Random(1)
        return parts.flatMap { (kind, ms) ->
            (0 until RATE * ms / 1000).map { i ->
                when (kind) {
                    'a' -> (9_000 * sin(2 * PI * 500 * i / RATE) + 6_000 * sin(2 * PI * 1_500 * i / RATE)).toInt().toShort()
                    's' -> (random.nextInt(-1, 2) * 2_500 * if (i % 2 == 0) 1 else -1).toShort()
                    else -> 0
                }
            }
        }.toShortArray()
    }

    @Test fun findsWhenEachWordIsSaid() {
        // The second word is held far longer than its letters suggest.
        val sounds = align(listOf("Pass", "pa", "sap"), voice('p' to 60, 'a' to 120, 's' to 90, 'p' to 60, 'a' to 400, 's' to 100, 'a' to 120, 'p' to 60), RATE)
        fun start(word: Int) = sounds.first { it.word == word && it.phone != Phone.Rest }.from * 1000 / RATE
        // The silence before a P may count as a pause.
        assertTrue("${start(1)}", start(1) in 250..340)
        assertTrue("${start(2)}", abs(start(2) - 730) <= 60)
        assertEquals(emptyList<Said>(), align(listOf("Hello"), ShortArray(100), RATE))
        assertEquals(emptyList<Said>(), align(listOf("…"), ShortArray(RATE), RATE))
    }

    @Test fun shutsTheLipsWhenAPIsHeard() {
        val mouth = Mouth()
        assertNull(mouth.now())
        val words = listOf("Pass", "sap")
        mouth.begin(0, "Hello, pass sap.")
        mouth.add(0, words, align(words, voice('p' to 80, 'a' to 200, 's' to 100, 's' to 100, 'a' to 200, 'p' to 80), RATE), past = 0)
        fun at(ms: Int): FloatArray { mouth.heard(RATE * ms / 1000L, RATE); return mouth.now()!! }
        assertTrue("open in a vowel: ${at(130)[0]}", at(130)[0] > 0.5f)
        assertTrue("shut for the last P: ${at(675)[3]}", at(675)[3] > 0.8f)
        assertEquals(Feeling.Happy.ordinal, at(130)[7].toInt())
        mouth.rest()
        assertNull(mouth.now())
    }

    @Test fun looksAsTheWordsFeel() {
        assertEquals(Feeling.Sad, feelingOf("I’m sorry, that must be really hard."))
        assertEquals(Feeling.Curious, feelingOf("Would you like to hear more?"))
        assertEquals(Feeling.Happy, feelingOf("Hello, I’m Iris."))
        assertEquals(Feeling.Serious, feelingOf("Never mix bleach and ammonia."))
        // What a sentence is about is no reason for a face.
        for (plain in listOf("In 1945, the war ended and 60 million people had died.", "What is a black hole?", "Snakes never close their eyes.", "It is a great city with many important museums!", "The heart doesn’t hurt.")) assertEquals(plain, Feeling.Calm, feelingOf(plain))
        assertEquals(Feeling.Calm, feelingOf("Tea comes from the leaves of one plant."))
    }

    @Test fun knowsOtherAlphabets() {
        for (word in listOf("नमस्ते", "ब्रह्मा", "Привет", "مرحبا", "안녕하세요", "こんにちは", "天気")) assertTrue(word, soundsOf(word).size >= 2)
        assertEquals(listOf(Phone.N, Phone.UH, Phone.M, Phone.UH, Phone.S), soundsOf("नमस्").take(5))
    }
}
