package dev.jarvis.astra63.speaking

import android.media.AudioFormat
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Test

class SamplesTest {
    @Test fun everyFormatBecomesTheSameSound() {
        val expected = shortArrayOf(0, 16_384, -16_384)
        val short = ByteBuffer.allocate(6).order(ByteOrder.LITTLE_ENDIAN).apply { expected.forEach(::putShort) }.array()
        assertArrayEquals(expected, samples(short, AudioFormat.ENCODING_PCM_16BIT, 1))
        assertArrayEquals(expected, samples(byteArrayOf(-128, -64, 64), AudioFormat.ENCODING_PCM_8BIT, 1))
        val float = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN).apply { listOf(0f, 0.5f, 2f).forEach(::putFloat) }.array()
        assertArrayEquals(shortArrayOf(0, 16_383, 32_767), samples(float, AudioFormat.ENCODING_PCM_FLOAT, 1))
    }

    @Test fun twoChannelsAreMixed() {
        val sound = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN).apply { listOf<Short>(100, 300, -100, 100).forEach(::putShort) }.array()
        assertArrayEquals(shortArrayOf(200, 0), samples(sound, AudioFormat.ENCODING_PCM_16BIT, 2))
    }
}
