package dev.jarvis.astra63.core.speaking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneVoiceTest {
    private fun voice(name: String, country: String = "GB", quality: Int = 400, network: Boolean = false, installed: Boolean = true) =
        PhoneVoice(name, "en", country, quality, network, installed)

    private fun chosen(vararg voices: PhoneVoice) = chooseVoice(voices.asList())?.name

    @Test fun prefersAnInstalledOfflineBritishMan() {
        assertEquals(
            "en-gb-x-gbd-local",
            chosen(
                voice("en-gb-x-rjs-network", quality = 500, network = true),
                voice("en-gb-x-rjs-local", installed = false),
                voice("en-us-x-iom-local", country = "US", quality = 500),
                voice("en-GB-language"),
                voice("en-gb-x-gba-local"),
                voice("en-gb-x-gbd-local"),
            ),
        )
    }

    @Test fun ordersKnownMaleVoicesAndThenOtherBritishOnes() {
        assertEquals("en-gb-x-rjs-local", chosen(voice("en-gb-x-gbb-local"), voice("en-gb-x-rjs-local")))
        assertEquals("en-gb-x-gba-local", chosen(voice("en-gb-x-gba-local"), voice("en-au-x-aub-local", country = "AU", quality = 500)))
    }

    @Test fun anotherEnglishVoiceIsBetterThanSilence() =
        assertEquals("en-us-x-iom-local", chosen(voice("en-us-x-iom-local", country = "US")))

    @Test fun neverChoosesANetworkMissingOrForeignVoice() {
        assertNull(chosen())
        assertNull(
            chosen(
                voice("en-gb-x-rjs-network", network = true),
                voice("en-gb-x-rjs-local", installed = false),
                PhoneVoice("fr-fr-x-frb-local", "fr", "FR", 500, needsNetwork = false, installed = true),
            ),
        )
    }

    @Test fun eachCharacterSoundsLikeSomeoneElse() {
        val all = listOf("gba", "gbb", "gbc", "gbd", "gbg", "rjs").map { voice("en-gb-x-$it-local") } + voice("en-GB-language")
        assertEquals("en-gb-x-gba-local", chooseVoice(all, Manner.Iris.speaker)?.name)
        assertEquals("en-gb-x-rjs-local", chooseVoice(all, Manner.Plato.speaker)?.name)
        assertEquals("en-gb-x-gbd-local", chooseVoice(all, Manner.Brahma.speaker)?.name)
        assertEquals("nobody is better than a man for Iris", "en-GB-language", chooseVoice(listOf(voice("en-gb-x-rjs-local"), voice("en-GB-language")), Speaker.Iris)?.name)
    }

    @Test fun recognisesLongCodesAndStatedGender() {
        assertTrue(PhoneVoice("x", "eng", "GBR", 300, needsNetwork = false, installed = true).british)
        assertTrue(voice("en_GB_male_1").male)
        assertFalse(voice("en_GB_female_1").male)
        assertFalse(voice("en-gb-x-gbg-local").male)
    }
}
