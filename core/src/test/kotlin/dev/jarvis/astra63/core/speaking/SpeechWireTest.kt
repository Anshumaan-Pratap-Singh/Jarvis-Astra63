package dev.jarvis.astra63.core.speaking

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class SpeechWireTest {
    private fun sent(write: SpeechWriter.() -> Unit) =
        ByteArrayOutputStream().also { SpeechWriter(DataOutputStream(it)).write() }.toByteArray()

    private fun reader(bytes: ByteArray) = SpeechReader(DataInputStream(ByteArrayInputStream(bytes)))

    @Test fun `speech arrives as it was sent`() {
        val samples = ShortArray(3_000) { (it * 21).toShort() }
        val read = reader(sent {
            ready(2.5f)
            say(Utterance.Word(4, 1_200))
            say(Utterance.Sound(samples, 24_000))
            done()
        })
        assertEquals(2.5f, read.ready())
        val word = read.next() as Utterance.Word
        assertEquals(4 to 1_200, word.at to word.sample)
        val sound = read.next() as Utterance.Sound
        assertEquals(24_000, sound.samplesPerSecond)
        assertArrayEquals(samples, sound.samples)
        assertNull(read.next())
    }

    @Test fun `a voice that crashes is a failure, wherever it stops`() {
        val whole = sent {
            ready(1f)
            say(Utterance.Sound(ShortArray(50), 24_000))
            done()
        }
        for (length in 0 until whole.size) {
            assertThrows(IOException::class.java) {
                val read = reader(whole.copyOf(length))
                read.ready()
                while (read.next() != null) Unit
            }
        }
    }

    @Test fun `nonsense is refused before it takes memory`() {
        val huge = sent { ready(1f) } + byteArrayOf(3, 0, 0, 0x5D, 0xC0.toByte(), 0x7F, -1, -1, -1)
        assertThrows(IOException::class.java) { reader(huge).apply { ready() }.next() }
        assertThrows(IOException::class.java) { reader(byteArrayOf(9)).next() }
    }
}
