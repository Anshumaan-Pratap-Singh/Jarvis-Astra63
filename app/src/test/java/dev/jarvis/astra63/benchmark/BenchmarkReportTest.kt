package dev.jarvis.astra63.benchmark

import com.google.gson.JsonParser
import java.util.concurrent.CancellationException
import java.util.concurrent.TimeoutException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkReportTest {
    private fun report(vararg rates: Double?) = BenchmarkReport(
        "GPU", true, 1250, 12000, null, null,
        rates.map { Trial(200L, 150L, null, null, null, null, it?.measured(), null) },
    )

    @Test fun slowdownUsesDisjointMedianWindows() {
        assertEquals(20.0, report(10.0, 1.0, 10.0, 99.0, 8.0, 20.0, 8.0).slowdownPercent!!, 0.001)
        assertEquals(-25.0, report(8.0, 10.0).slowdownPercent!!, 0.001)
        assertNull(report(8.0).slowdownPercent)
        assertNull(report(null, 7.0).slowdownPercent)
    }

    @Test fun unavailableMetricsAreExplicitJsonNulls() {
        val export = report(Double.NaN, Double.POSITIVE_INFINITY, 0.0, -1.0).toJson()
        val json = JsonParser.parseString(export).asJsonObject
        for (name in listOf("speechRecognitionDelayMs", "voiceRealTimeFactor", "medianFirstTokenMs",
            "medianDecodeTokensPerSecond", "medianPrefillTokensPerSecond", "decodeSlowdownPercent",
            "peakThermalStatus")) {
            assertTrue(json[name].isJsonNull)
        }
        assertEquals(4, json["trials"].asJsonArray.size())
        assertEquals("Gemma 4 E4B IT", json["model"].asString)
    }

    @Test fun onlyASevereAndroidReadingJustifiesCoolingAdvice() {
        for (status in listOf(null, 0, 1, 2, 3, 4, 5, 6)) {
            val report = BenchmarkReport("GPU", false, null, null, status, status, emptyList())
            val json = JsonParser.parseString(report.toJson()).asJsonObject
            val severe = status != null && status >= 3
            assertEquals(severe, json["stoppedForHeat"].asBoolean)
            assertEquals(severe, "cool" in report.summary)
            assertFalse(report.retryOnCpu)
            assertTrue(json["loadMs"].isJsonNull)
        }
    }

    @Test fun errorReportIdentifiesBothAttemptsWithoutIncludingNativeText() {
        val gpu = BenchmarkFailure.from(
            BenchmarkStage.LOAD, IllegalStateException("OpenCL failed for /private/device/path")
        )
        val cpu = BenchmarkFailure.from(
            BenchmarkStage.GENERATION, IllegalStateException("Status Code: 13. Message: private prompt")
        )
        val report = BenchmarkReport("CPU", false, 100L, 1500L, 0, 1, emptyList(), cpu, gpu)
        val exported = report.toJson()
        val json = JsonParser.parseString(exported).asJsonObject
        assertEquals("GRAPHICS", json["gpuFailure"].asJsonObject["reason"].asString)
        assertEquals("GENERATION", json["failure"].asJsonObject["stage"].asString)
        assertEquals(13, json["failure"].asJsonObject["nativeStatus"].asInt)
        assertFalse(json["stoppedForHeat"].asBoolean)
        assertFalse(report.retryOnCpu)
        assertTrue("GPU" in report.summary && "CPU" in report.summary)
        assertFalse("cool" in report.summary)
        assertFalse("private" in report.summary + exported)
    }

    @Test fun onlyAnEarlyNonThermalGpuFailureRetries() {
        val failure = BenchmarkFailure.from(BenchmarkStage.GENERATION, TimeoutException())
        val gpu = BenchmarkReport("GPU", false, 120L, null, 0, 1, emptyList(), failure)
        assertTrue(gpu.retryOnCpu)
        assertTrue("two minutes" in gpu.summary)
        assertFalse("cool" in gpu.summary)
        val severe = BenchmarkReport("GPU", false, 120L, null, 0, 3, emptyList(), failure)
        assertFalse(severe.retryOnCpu)
        val trial = Trial(500L, 200L, null, null, null, null, null, 1)
        val partial = BenchmarkReport("GPU", true, 120L, null, 0, 1, listOf(trial), failure)
        assertFalse(partial.retryOnCpu)
        assertEquals(1, JsonParser.parseString(partial.toJson()).asJsonObject["trials"].asJsonArray.size())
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
                val report = BenchmarkReport("CPU", false, null, null, null, null, emptyList(), failure)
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
