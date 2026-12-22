package dev.jarvis.astra63.benchmark

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import dev.jarvis.astra63.core.GemmaE2B
import dev.jarvis.astra63.core.GemmaE4B
import dev.jarvis.astra63.core.Lfm3
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

private val gpu = Attempt("GPU", drafting = false)
private val cpu = Attempt("CPU", drafting = false)

private fun trial(
    rate: Double? = null,
    prompt: Prompt = Prompt.SHORT,
    drafting: Boolean = false,
    warmUp: Boolean = false,
    firstSentenceMs: Long? = null,
) = Trial(
    prompt, drafting, warmUp, elapsedMs = 200L, durationMs = 150L, firstTokenMs = null,
    firstSentenceMs = firstSentenceMs, prefillTokens = null, prefillTokensPerSecond = null,
    decodeTokens = null, decodeTokensPerSecond = rate?.measured(), thermalStatus = null,
)

private fun BenchmarkReport.json(): JsonObject =
    JsonParser.parseString(listOf(this).toJson()).asJsonObject["reports"].asJsonArray.single().asJsonObject

class BenchmarkReportTest {
    private fun sustained(vararg rates: Double?) =
        BenchmarkReport(GemmaE4B, gpu, true, 1250, 12000, null, null, rates.map { trial(it) })

    private fun failed(
        failure: BenchmarkFailure,
        attempt: Attempt = gpu,
        peakHeat: Int? = null,
        trials: List<Trial> = emptyList(),
        earlier: List<FailedAttempt> = emptyList(),
    ) = BenchmarkReport(GemmaE4B, attempt, false, null, null, 0, peakHeat, trials, failure, earlier)

    @Test fun slowdownUsesDisjointMedianWindows() {
        assertEquals(20.0, sustained(10.0, 1.0, 10.0, 99.0, 8.0, 20.0, 8.0).slowdownPercent!!, 0.001)
        assertEquals(-25.0, sustained(8.0, 10.0).slowdownPercent!!, 0.001)
        assertNull(sustained(8.0).slowdownPercent)
        assertNull(sustained(null, 7.0).slowdownPercent)
    }

    @Test fun resultsSeparateSettingsAndIgnoreTheWarmUp() {
        val report = BenchmarkReport(
            GemmaE2B, Attempt("GPU", true), false, 900, 12000, 0, 0,
            listOf(
                trial(1.0, warmUp = true, firstSentenceMs = 9000),
                trial(10.0, firstSentenceMs = 3000),
                trial(20.0, drafting = true, firstSentenceMs = 2000),
                trial(15.0, prompt = Prompt.LONG, drafting = true, firstSentenceMs = 4000),
            ),
        )
        assertEquals(listOf(10.0, 20.0, 15.0), report.results.map { it.medianDecodeTokensPerSecond })
        assertEquals(listOf(3000.0, 2000.0, 4000.0), report.results.map { it.medianFirstSentenceMs })
        assertNull(report.slowdownPercent)
        assertTrue("First sentence 2.0 s" in report.summary)
        assertFalse("9.0 s" in report.summary)
        assertEquals(4, report.json()["trials"].asJsonArray.size())
    }

    @Test fun unavailableMetricsAreExplicitJsonNulls() {
        val report = sustained(Double.NaN, Double.POSITIVE_INFINITY, 0.0, -1.0)
        val whole = JsonParser.parseString(listOf(report).toJson()).asJsonObject
        for (name in listOf("speechRecognitionDelayMs", "voiceRealTimeFactor")) assertTrue(whole[name].isJsonNull)
        val json = report.json()
        for (name in listOf("decodeSlowdownPercent", "peakThermalStatus", "failure")) assertTrue(json[name].isJsonNull)
        assertEquals(4, json["trials"].asJsonArray.size())
        val result = json["results"].asJsonArray.single().asJsonObject
        for (name in listOf("medianFirstTokenMs", "medianFirstSentenceMs", "medianDecodeTokensPerSecond",
            "medianPrefillTokensPerSecond")) {
            assertTrue(result[name].isJsonNull)
        }
    }

    @Test fun exportNamesEachModelAndLeavesOutPromptsAndReplies() {
        val reports = listOf(GemmaE2B, Lfm3).map {
            BenchmarkReport(it, gpu, false, 1, 1, 0, 0, listOf(trial(9.0)), sampleReply = "Private reply")
        }
        val exported = reports.toJson()
        val names = JsonParser.parseString(exported).asJsonObject["reports"].asJsonArray
            .map { it.asJsonObject["modelId"].asString }
        assertEquals(listOf("gemma-4-e2b", "lfm3-1.7b"), names)
        assertFalse("Private reply" in exported)
        for (prompt in Prompt.entries) assertFalse(prompt.text.take(20) in exported)
    }

    @Test fun onlyASevereAndroidReadingJustifiesCoolingAdvice() {
        for (status in listOf(null, 0, 1, 2, 3, 4, 5, 6)) {
            val report = BenchmarkReport(GemmaE4B, gpu, false, null, null, status, status, emptyList())
            val json = report.json()
            val severe = status != null && status >= 3
            assertEquals(severe, json["stoppedForHeat"].asBoolean)
            assertEquals(severe, "cool" in report.summary)
            assertNull(report.retryAfter)
            assertTrue(json["loadMs"].isJsonNull)
        }
    }

    @Test fun errorReportIdentifiesEveryAttemptWithoutIncludingNativeText() {
        val graphics = BenchmarkFailure.from(
            BenchmarkStage.LOAD, IllegalStateException("OpenCL failed for /private/device/path")
        )
        val generation = BenchmarkFailure.from(
            BenchmarkStage.GENERATION, IllegalStateException("Status Code: 13. Message: private prompt")
        )
        val earlier = listOf(FailedAttempt("GPU", true, graphics), FailedAttempt("GPU", false, graphics))
        val report = failed(generation, cpu, peakHeat = 1, earlier = earlier)
        val json = report.json()
        val first = json["earlierFailures"].asJsonArray.first().asJsonObject
        assertEquals("GRAPHICS", first["failure"].asJsonObject["reason"].asString)
        assertTrue(first["drafting"].asBoolean)
        assertEquals("GENERATION", json["failure"].asJsonObject["stage"].asString)
        assertEquals(13, json["failure"].asJsonObject["nativeStatus"].asInt)
        assertFalse(json["stoppedForHeat"].asBoolean)
        assertTrue("GPU with drafting" in report.summary && "CPU" in report.summary)
        assertFalse("cool" in report.summary)
        assertFalse("private" in report.summary + json)
    }

    @Test fun onlyAnEarlyNonThermalFailureRetries() {
        val failure = BenchmarkFailure.from(BenchmarkStage.GENERATION, TimeoutException())
        val early = failed(failure, peakHeat = 1)
        assertEquals(FailedAttempt("GPU", false, failure), early.retryAfter)
        assertTrue("two minutes" in early.summary)
        assertNull(failed(failure, peakHeat = 3).retryAfter)
        assertNull(failed(BenchmarkFailure.from(BenchmarkStage.CLOSE, Exception())).retryAfter)
        val partial = failed(failure, peakHeat = 1, trials = listOf(trial()))
        assertNull(partial.retryAfter)
        assertNotNull(partial.failure)
        assertEquals(1, partial.json()["trials"].asJsonArray.size())
    }

    @Test fun failedStagesNeverInferHeatFromAnException() {
        val errors = listOf(
            IllegalStateException("Cannot allocate memory") to FailureReason.MEMORY,
            IllegalStateException("ENOSPC") to FailureReason.STORAGE,
            IllegalArgumentException("bad configuration") to FailureReason.CONFIGURATION,
            NoModelOutput() to FailureReason.EMPTY_OUTPUT,
            RuntimeException("unknown") to FailureReason.UNEXPECTED,
        )
        for (stage in BenchmarkStage.entries) {
            for ((error, reason) in errors) {
                val failure = BenchmarkFailure.from(stage, error)
                assertEquals(reason, failure.reason)
                val report = failed(failure, cpu)
                assertTrue(stage.label in report.summary)
                assertFalse("cool" in report.summary)
            }
        }
        val native = BenchmarkFailure.from(BenchmarkStage.LOAD, Exception("private"), nativeError = true)
        assertEquals(FailureReason.RUNTIME, native.reason)
        assertThrows(CancellationException::class.java) {
            BenchmarkFailure.from(BenchmarkStage.GENERATION, CancellationException())
        }
    }
}
