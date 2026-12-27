package dev.jarvis.astra63.core.speaking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.cos
import kotlin.math.sin

class VoicesTest {
    @Test fun `every file is pinned`() {
        assertEquals(145_295_768L, VoiceModels.totalBytes)
        assertEquals(VoiceModels.files.size, VoiceModels.files.map { it.sha256 }.toSet().size)
        for (file in VoiceModels.files) {
            assertTrue(file.name, Regex("/[0-9a-f]{40}/").containsMatchIn(file.url))
            assertTrue(file.name, file.url.endsWith("/" + file.name))
        }
    }

    @Test fun `three downloaded voices and the phone's own`() {
        assertEquals(listOf("Iris", "Plato", "Brahma", "System"), ChosenVoice.entries.map { it.name })
        assertEquals(listOf(ChosenVoice.System), ChosenVoice.entries.filter { it.manner.speaker.id == null })
        assertEquals(4, ChosenVoice.entries.map { it.manner.speaker }.toSet().size)
        assertTrue(Manner.Brahma.pitch < Manner.Plato.pitch && Manner.Plato.pitch < Manner.Iris.pitch)
        for (voice in ChosenVoice.entries) assertEquals(voice, ChosenVoice.named(voice.name))
        assertEquals(null, ChosenVoice.named("George"))
    }

    @Test fun `after an update he sounds as he did before`() {
        for (voice in ChosenVoice.entries - ChosenVoice.System) assertEquals(voice, ChosenVoice.before(voice.name, one = false, speaker = "Marcus"))
        assertEquals(ChosenVoice.Iris, ChosenVoice.before(null, one = false, speaker = null))
        assertEquals("One voice for everybody", ChosenVoice.Plato, ChosenVoice.before("Brahma", one = true, speaker = "Arthur"))
        for (gone in listOf(null, "Saraswati", "George")) assertEquals(ChosenVoice.System, ChosenVoice.before("Brahma", one = true, speaker = gone))
    }

    private val rate = 24_000
    private fun tone(hertz: Double, samples: Int = rate) = ShortArray(samples) { (sin(2 * PI * hertz * it / rate) * 12_000).toInt().toShort() }

    /** How much of one frequency there is, from 0 to about 1. */
    private fun ShortArray.has(hertz: Double): Double {
        val each = indices.map { this[it] / 12_000.0 to 2 * PI * hertz * it / rate }
        return hypot(each.sumOf { (value, at) -> value * cos(at) }, each.sumOf { (value, at) -> value * sin(at) }) * 2 / size
    }

    @Test fun `a lower pitch lasts longer`() {
        val low = pitched(tone(400.0), 0.8f)
        assertEquals(rate / 0.8, low.size.toDouble(), 1.0)
        assertTrue(low.has(320.0) > 0.9)
        assertTrue(low.has(400.0) < 0.05)
    }

    @Test fun `only a hymn is recited`() {
        for (request in listOf("Chant something for me", "Sing a hymn", "Recite the Vedas")) assertTrue(request, isHymn(request, "Yes."))
        assertTrue(isHymn("What does the Rigveda open with?", "It opens with agnim īḷe purohitaṃ."))
        for (request in listOf("What is the capital of France?", "How do atoms stick together?")) assertTrue(request, !isHymn(request, "Paris."))
    }
}
