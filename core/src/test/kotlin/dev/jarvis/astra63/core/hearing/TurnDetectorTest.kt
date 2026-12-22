package dev.jarvis.astra63.core.hearing

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TurnDetectorTest {
    private fun TurnDetector.feed(probability: Float, windows: Int) = List(windows) { accept(probability) }

    private fun windowsUntilEnd(silenceMs: Int): Int {
        val turns = TurnDetector(silenceMs)
        turns.feed(0.9f, 10)
        return turns.feed(0.01f, 400).indexOf(TurnChange.Ended) + 1
    }

    @Test
    fun startsAfterAboutATenthOfASecondOfSpeech() {
        assertEquals(
            listOf(TurnChange.None, TurnChange.None, TurnChange.Started, TurnChange.None),
            TurnDetector(700).feed(0.9f, 4),
        )
    }

    @Test
    fun clicksDoNotStartATurn() {
        val turns = TurnDetector(700)
        repeat(50) {
            assertTrue((turns.feed(0.95f, 1) + turns.feed(0.05f, 3)).all { it == TurnChange.None })
        }
    }

    @Test
    fun oneWeakWindowDoesNotResetTheOnset() {
        val turns = TurnDetector(700)
        turns.feed(0.9f, 2)
        turns.feed(0.2f, 1)
        assertEquals(listOf(TurnChange.None, TurnChange.Started), turns.feed(0.9f, 2))
    }

    @Test
    fun endsAfterTheChosenSilence() {
        assertEquals(22, windowsUntilEnd(700))
        assertEquals(38, windowsUntilEnd(1_200))
    }

    @Test
    fun unusableSilenceSettingsAreBounded() {
        assertEquals(16, windowsUntilEnd(0))
        assertEquals(157, windowsUntilEnd(Int.MAX_VALUE))
    }

    @Test
    fun aShortPauseKeepsTheTurnOpen() {
        val turns = TurnDetector(700)
        turns.feed(0.9f, 10)
        repeat(5) {
            assertTrue(turns.feed(0.01f, 21).all { it == TurnChange.None })
            assertTrue(turns.feed(0.4f, 1).all { it == TurnChange.None })
        }
        assertEquals(TurnChange.Ended, turns.feed(0.01f, 22).last())
    }

    @Test
    fun constantSpeechEndsAtTheLimitAndTheNextTurnStartsAfresh() {
        val turns = TurnDetector(700, maxTurnMs = 3_200)
        assertEquals(listOf(99, 199), turns.feed(0.9f, 200).mapIndexedNotNull { i, change -> i.takeIf { change == TurnChange.Ended } })
    }
}
