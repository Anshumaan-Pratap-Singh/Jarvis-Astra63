package dev.jarvis.astra63.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FastestTest {
    private val both = Trial(drawsOnChip = true, thinksOnChip = true, pictures = 24.0, late = 0.4, words = 12.0)
    private val apart = Trial(drawsOnChip = false, thinksOnChip = true, pictures = 56.0, late = 0.02, words = 11.0)
    private val slowWords = Trial(drawsOnChip = true, thinksOnChip = false, pictures = 60.0, late = 0.0, words = 6.0)

    @Test fun aJerkyCharacterLosesHoweverFastTheRepliesAre() = assertEquals(apart, fastest(listOf(both.copy(words = 20.0), apart, slowWords)))

    @Test fun ofTwoSmoothWaysTheOneWithTheFasterRepliesWins() {
        assertEquals(apart, fastest(listOf(slowWords, apart)))
        val asGood = both.copy(pictures = 59.0, late = 0.0)
        assertEquals(asGood, fastest(listOf(slowWords, asGood, apart)))
    }

    @Test fun quickAnswersAreWorthALessLivelyCharacter() {
        val calm = apart.copy(pictures = 30.0, late = 0.0, words = 13.0, eased = true)
        assertEquals("Slower thinking isn't worth more pictures", calm, fastest(listOf(slowWords, calm)))
        assertEquals("Nobody notices a tenth", apart, fastest(listOf(apart, calm.copy(words = 12.0), slowWords)))
        assertEquals("The chip for both costs half of the speed", apart.copy(pictures = 45.0), fastest(listOf(both.copy(pictures = 60.0, late = 0.0, words = 5.5), apart.copy(pictures = 45.0))))
    }

    @Test fun theWaitForTheFirstWordCountsToo() =
        assertEquals(apart, fastest(listOf(apart.copy(waits = 1.0), slowWords.copy(words = 11.5, waits = 6.0))).let { it?.copy(waits = 0.0) })

    @Test fun whenAllOfThemJerkTheSmoothestIsLeft() = assertEquals(both.copy(pictures = 30.0), fastest(listOf(both, both.copy(pictures = 30.0))))

    @Test fun withoutALanguageModelOnlyTheCharacterCounts() {
        val chip = Trial(drawsOnChip = true, thinksOnChip = true, pictures = 60.0, late = 0.0, words = null)
        assertEquals(chip, fastest(listOf(chip.copy(drawsOnChip = false, pictures = 41.0), chip)))
        assertNull(fastest(emptyList()))
    }
}
