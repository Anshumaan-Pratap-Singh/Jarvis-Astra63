package dev.jarvis.astra63.core.hearing

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MelSpectrumTest {
    /** Half a second in which a low tone grows and a high one fades. */
    private val sound = FloatArray(8_000) { n ->
        (0.3 * sin(2 * PI * 440 * n / SAMPLE_RATE) * n / 8_000 + 0.1 * sin(2 * PI * 3_000 * n / SAMPLE_RATE) * (1 - n / 8_000.0)).toFloat()
    }

    @Test fun `matches what the models learned from`() {
        val mel = MelSpectrum.of(sound)
        assertEquals(51 * MelSpectrum.BANDS, mel.size)
        // Worked out with NumPy, by the same steps as NVIDIA's NeMo.
        for ((band, column, expected) in listOf(
            Triple(0, 0, 0.6572f), Triple(17, 3, -1.7017f), Triple(18, 40, 0.7673f), Triple(77, 10, -0.2267f), Triple(127, 50, 3.8553f), Triple(77, 49, 1.2124f),
        )) assertEquals("band $band, column $column", expected, mel[column * MelSpectrum.BANDS + band], 0.02f)
    }

    @Test fun `hardly minds how loud it is`() {
        val noise = Random(1)
        val room = FloatArray(sound.size) { sound[it] + (noise.nextFloat() - 0.5f) * 0.4f }
        val quieter = MelSpectrum.of(FloatArray(room.size) { room[it] * 0.5f })
        // The models learned with a floor under the quietest moments, so a few of those do change.
        val change = MelSpectrum.of(room).zip(quieter.asIterable()) { a, b -> abs(a - b) }.average()
        assertEquals(0.0, change, 0.02)
    }

    @Test fun `silence and next to nothing are fine`() {
        assertTrue(MelSpectrum.of(FloatArray(4_000)).all { it.isFinite() })
        assertEquals(MelSpectrum.BANDS, MelSpectrum.of(FloatArray(0)).size)
        assertTrue(MelSpectrum.of(FloatArray(1) { 1f }).all { it.isFinite() })
    }
}
