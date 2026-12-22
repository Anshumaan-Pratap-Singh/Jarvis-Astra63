package dev.jarvis.astra63.core.speaking

import org.junit.Assert.assertEquals
import org.junit.Test

class SpokenLevelTest {
    private fun pcm(milliseconds: Int, amplitude: Int) = ByteArray(milliseconds * 2 * 20).also {
        for (i in it.indices step 2) {
            val sample = if (i % 4 == 0) amplitude else -amplitude
            it[i] = sample.toByte()
            it[i + 1] = (sample shr 8).toByte()
        }
    }

    @Test fun theLevelFollowsPlaybackNotSynthesis() {
        val level = SpokenLevel()
        level.begin("a", 20_000)
        level.add("a", pcm(50, 0))
        level.add("a", pcm(25, 4_096))
        level.add("a", pcm(25, 4_096))
        level.add("a", pcm(50, 30_000))
        assertEquals("nothing is heard yet", 0f, level.at(1_000), 0f)
        level.started("a", 1_000)
        assertEquals(0f, level.at(1_000), 0f)
        assertEquals(0.5f, level.at(1_060), 0.01f)
        assertEquals(1f, level.at(1_120), 0f)
        assertEquals("the sentence is over", 0f, level.at(1_200), 0f)
    }

    @Test fun eachSentenceHasItsOwnLevel() {
        val level = SpokenLevel()
        for ((id, amplitude) in listOf("a" to 4_096, "b" to 2_048)) {
            level.begin(id, 20_000)
            level.add(id, pcm(100, amplitude))
        }
        level.add("unknown", pcm(50, 9_000))
        level.started("a", 0)
        assertEquals(0.5f, level.at(10), 0.01f)
        level.started("b", 500)
        assertEquals(0.25f, level.at(510), 0.01f)
        level.clear()
        assertEquals(0f, level.at(510), 0f)
    }
}
