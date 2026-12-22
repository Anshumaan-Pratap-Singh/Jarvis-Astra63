package dev.jarvis.astra63.core.memory

import org.junit.Assert.assertTrue
import org.junit.Test

/** The specification's targets, measured on questions that were never used for tuning. */
class MemoryExamTest {
    @Test
    fun findsTheRightMemoryAmongTenThousand() {
        assertTrue(heldOutNeedles.size >= 100)
        val shared = (devNeedles + firstExamNeedles + secondExamNeedles).map { it.question }.intersect(heldOutNeedles.map { it.question }.toSet()) + (devNoMemory + firstExamNoMemory + secondExamNoMemory).intersect(heldOutNoMemory.toSet())
        assertTrue("$shared", shared.isEmpty())

        val small = SearchExam(heldOutNeedles, heldOutNoMemory, 1_000, seed = 2026)
        val large = SearchExam(heldOutNeedles, heldOutNoMemory, 10_050, seed = 2026)
        println(small.report("Exam"))
        println(large.report("Exam"))
        large.missed.forEach { println("  missed: $it") }
        large.needless.forEach { println("  needless: $it") }

        assertTrue(large.stored >= 10_000)
        for (exam in listOf(small, large)) {
            assertTrue(exam.largestItems <= 5)
            assertTrue(exam.largestTokens <= 400)
            assertTrue(exam.profileTokens <= 150)
        }
        // Ten times the history must not mean a bigger prompt.
        assertTrue("${small.averageTokens} then ${large.averageTokens}", large.averageTokens <= small.averageTokens * 1.25)
        assertTrue("Recall ${large.recallRate}", large.recallRate >= 0.90)
        assertTrue("Needless ${large.needlessRate}", large.needlessRate < 0.05)
        assertTrue("95th percentile ${large.percentile(0.95)} ms", large.percentile(0.95) < 100)
    }
}
