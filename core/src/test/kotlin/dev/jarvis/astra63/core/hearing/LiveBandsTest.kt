package dev.jarvis.astra63.core.hearing

import kotlin.math.PI
import kotlin.math.sin
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveBandsTest {
    /** A second with a steady tone, one that climbs, and a click. */
    private val sound = FloatArray(16_000) { n ->
        val t = n / 16_000.0
        (0.3 * sin(2 * PI * 440 * t) + 0.1 * sin(2 * PI * (200 + 3_000 * t) * t)).toFloat() + if (n == 5_000) 0.5f else 0f
    }

    @Test fun `matches what the listener learned from`() {
        val frames = LiveBands().accept(sound)
        // Worked out with kaldi-native-fbank, which sherpa-onnx uses. It mirrors the end too, so it has one frame more.
        assertEquals(99, frames.size)
        val bands = listOf(0, 1, 7, 20, 40, 60, 79)
        for ((column, expected) in listOf(
            0 to listOf(-4.491f, -3.811f, -1.0f, -0.803f, -3.344f, -4.753f, -8.422f),
            30 to listOf(-9.357f, -9.658f, -8.467f, -5.22f, -3.024f, -1.16f, 0.15f),
            97 to listOf(-13.022f, -11.889f, -8.741f, -7.893f, -15.942f, -15.942f, -13.724f),
        )) assertArrayEquals("frame $column", expected.toFloatArray(), FloatArray(bands.size) { frames[column][bands[it]] }, 0.05f)
    }

    @Test fun `the sound may come in pieces of any size`() {
        val whole = LiveBands().accept(sound)
        val live = LiveBands()
        var at = 0
        val pieces = generateSequence(512) { (it * 7 + 13) % 900 + 1 }.takeWhile { at < sound.size }.flatMap { size ->
            live.accept(sound.copyOfRange(at, minOf(at + size, sound.size))).also { at += size }
        }.toList()
        assertEquals(whole.size, pieces.size)
        for (i in whole.indices) assertArrayEquals(whole[i], pieces[i], 1e-4f)
    }

    @Test fun `silence has the lowest values and no gaps`() = assertTrue(LiveBands().accept(FloatArray(4_000)).all { frame -> frame.all { it < -15.9f } })
}
