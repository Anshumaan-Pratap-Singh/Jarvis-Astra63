package dev.jarvis.astra63.benchmark

import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BenchmarkReportTest {
    private fun report(vararg rates: Double?) = BenchmarkReport(
        "GPU", true, 1250, 12000, null, null,
        rates.map { Trial(200L, 150L, null, null, null, null, it?.measured(), null) },
        false,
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
}
