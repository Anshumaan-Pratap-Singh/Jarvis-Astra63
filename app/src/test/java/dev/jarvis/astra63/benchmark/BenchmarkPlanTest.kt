package dev.jarvis.astra63.benchmark

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkPlanTest {
    @Test fun draftingFallsBackToPlainGpuBeforeCpu() {
        assertEquals(
            listOf(Attempt("GPU", true), Attempt("GPU", false), Attempt("CPU", false)), attempts(drafts = true),
        )
        assertEquals(listOf(Attempt("GPU", false), Attempt("CPU", false)), attempts(drafts = false))
    }

    @Test fun quickTestMeasuresTheBaselineBeforeDrafting() {
        val steps = quickSteps(drafting = true)
        assertTrue(steps.first().warmUp)
        assertEquals(1, steps.count { it.warmUp })
        assertTrue(steps.indexOf(Step(Prompt.SHORT, false)) < steps.indexOfFirst { it.drafting })
        assertEquals(Step(Prompt.LONG, true), steps.last())
        assertTrue(quickSteps(drafting = false).none { it.drafting })
    }

    @Test fun firstSentenceNeedsAnEndMarkFollowedBySpace() {
        assertFalse(hasFirstSentence(""))
        assertFalse(hasFirstSentence("Rain falls"))
        assertFalse(hasFirstSentence("It is 3.5 km"))
        assertFalse(hasFirstSentence("Rain falls."))
        assertTrue(hasFirstSentence("Rain falls.", finished = true))
        assertTrue(hasFirstSentence("“Pack a coat.”\n", finished = false))
        assertTrue(hasFirstSentence("Rain falls. Then"))
        assertFalse(hasFirstSentence("Rain falls and", finished = true))
    }
}
