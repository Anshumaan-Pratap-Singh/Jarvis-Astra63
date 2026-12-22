package dev.jarvis.astra63.core.memory

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The specification wants the right memory in the top 5 at least 90% of the time, and needless retrieval
 * under 5%. Keyword search alone does NOT reach 90% on questions it has never seen. Three exams, each
 * written before the code it tested and run once with 10,050 memories, gave:
 *
 * - 82.7% found, 5.5% needless
 * - 84.1% found, 5.5% needless
 * - 83.3% found, 4.5% needless (final)
 *
 * Fixing what each exam exposed turned its questions into practice, so passing here only shows that
 * nothing learned so far has been lost. A fair new score needs new questions.
 */
class MemoryExamTest {
    private val sets = listOf(
        devNeedles to devNoMemory, firstExamNeedles to firstExamNoMemory,
        secondExamNeedles to secondExamNoMemory, heldOutNeedles to heldOutNoMemory,
    )

    @Test
    fun keepsWhatPractiseAchieved() {
        val exams = sets.map { (needles, unanswerable) -> SearchExam(needles, unanswerable, 2_000, seed = 2026) }
        exams.forEach { println(it.report("Practised")) }
        val recall = 1 - exams.sumOf { it.missed.size }.toDouble() / sets.sumOf { it.first.size }
        val needless = exams.sumOf { it.needless.size }.toDouble() / sets.sumOf { it.second.size }
        println("Practised overall: %.1f%% found, %.1f%% needless".format(recall * 100, needless * 100))
        assertTrue("Recall $recall", recall >= 0.90)
        assertTrue("Needless $needless", needless < 0.05)
    }

    @Test
    fun staysQuickAndBrieflyWordedAmongTenThousand() {
        assertTrue(heldOutNeedles.size >= 100)
        val small = SearchExam(heldOutNeedles, heldOutNoMemory, 1_000, seed = 2026)
        val large = SearchExam(heldOutNeedles, heldOutNoMemory, 10_050, seed = 2026)
        println(small.report("Practised"))
        println(large.report("Practised"))
        assertTrue(large.stored >= 10_000)
        for (exam in listOf(small, large)) {
            assertTrue(exam.largestItems <= 5)
            assertTrue(exam.largestTokens <= 400)
            assertTrue(exam.profileTokens <= 150)
        }
        // Ten times the history must not mean a bigger prompt.
        assertTrue("${small.averageTokens} then ${large.averageTokens}", large.averageTokens <= small.averageTokens * 1.25)
        assertTrue("95th percentile ${large.percentile(0.95)} ms", large.percentile(0.95) < 100)
    }
}
