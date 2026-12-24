package dev.jarvis.astra63.core.hearing

import java.nio.file.Files
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerVoiceTest {
    private val folder = Files.createTempDirectory("voice").toFile().apply { deleteOnExit() }

    @Test
    fun isTheSameAfterSaving() {
        val file = folder.resolve("deep/owner-voice")
        OwnerVoice(floatArrayOf(1f, -2.5f), floatArrayOf(0.25f)).save(file)
        OwnerVoice(floatArrayOf(3f), floatArrayOf(4f, 5f)).save(file)
        val voice = checkNotNull(OwnerVoice.load(file))
        assertArrayEquals(floatArrayOf(3f), voice.loudness, 0f)
        assertArrayEquals(floatArrayOf(4f, 5f), voice.manner, 0f)
        assertEquals(listOf("owner-voice"), file.parentFile.list()?.toList())
    }

    @Test
    fun aMissingOrDamagedOneIsNone() {
        assertNull(OwnerVoice.load(folder.resolve("nothing")))
        val file = folder.resolve("damaged").apply { writeBytes(ByteArray(3)) }
        assertNull(OwnerVoice.load(file))
        file.writeBytes(byteArrayOf(127, 0, 0, 0, 1))
        assertNull(OwnerVoice.load(file))
    }

    @Test
    fun learnsFromTheLoudestThreeSeconds() {
        val spoken = FloatArray(5 * SAMPLE_RATE) { if (it / SAMPLE_RATE in 1..3) 0.5f else 0.01f }
        val sample = checkNotNull(OwnerVoice.sample(spoken))
        assertEquals(OwnerVoice.LEARNT_FROM, sample.size)
        assertTrue(sample.count { it > 0.4f } > OwnerVoice.LEARNT_FROM - 10)
        assertNull(OwnerVoice.sample(FloatArray(OwnerVoice.LEARNT_FROM - 1)))
    }

    @Test
    fun aLessonLeavesThePausesOutAndEndsWhenThereIsEnough() {
        val lesson = VoiceLesson()
        var windows = 0
        do windows++ while (lesson.accept(FloatArray(WINDOW_SAMPLES) { if (windows % 2 == 0) 0.4f else 0f }, if (windows % 2 == 0) 0.9f else 0.1f))
        assertEquals(250, windows)
        assertEquals(1f, lesson.heard, 0f)
        assertTrue(checkNotNull(lesson.sample()).all { it > 0.3f })
    }

    @Test
    fun aLessonWithNobodySpeakingEndsToo() {
        val lesson = VoiceLesson()
        var windows = 0
        do windows++ while (lesson.accept(FloatArray(WINDOW_SAMPLES), 0f))
        assertEquals(937, windows)
        assertNull(lesson.sample())
    }
}
