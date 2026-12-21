package dev.jarvis.astra63.benchmark

import com.google.gson.GsonBuilder
import java.util.Locale

internal data class Trial(
    val elapsedMs: Long,
    val durationMs: Long,
    val firstTokenMs: Double?,
    val prefillTokens: Int?,
    val prefillTokensPerSecond: Double?,
    val decodeTokens: Int?,
    val decodeTokensPerSecond: Double?,
    val thermalStatus: Int?,
)

internal fun Double.measured() = takeIf { it.isFinite() && it > 0.0 }

private fun List<Double>.median(): Double? {
    if (isEmpty()) return null
    val values = sorted()
    return (values[(size - 1) / 2] + values[size / 2]) / 2
}

private fun Double?.display() = this?.let { String.format(Locale.UK, "%.1f", it) } ?: "unavailable"

/** Only numerical measurements and application-defined labels may enter this export. */
class BenchmarkReport internal constructor(
    private val backend: String,
    private val sustained: Boolean,
    private val loadMs: Long,
    private val sampledPeakProcessPssKiB: Long?,
    private val initialThermalStatus: Int?,
    private val peakThermalStatus: Int?,
    private val trials: List<Trial>,
    private val stoppedForHeat: Boolean,
) {
    private val decode = trials.mapNotNull { it.decodeTokensPerSecond }.median()
    private val prefill = trials.mapNotNull { it.prefillTokensPerSecond }.median()
    private val firstToken = trials.mapNotNull { it.firstTokenMs }.median()

    // Compare disjoint windows. Thermal readings are context, not proof of causation.
    internal val slowdownPercent: Double? = if (sustained && trials.size >= 2) {
        val window = minOf(3, trials.size / 2)
        val start = trials.take(window).mapNotNull { it.decodeTokensPerSecond }.median()
        val end = trials.takeLast(window).mapNotNull { it.decodeTokensPerSecond }.median()
        if (start == null || end == null) null else (100 * (1 - end / start)).takeIf { it.isFinite() }
    } else null

    val summary: String
        get() = buildString {
            if (stoppedForHeat) appendLine("Stopped early because the phone got hot.")
            appendLine("Gemma 4 E4B · $backend · ${trials.size} runs")
            appendLine("Load time $loadMs ms")
            appendLine("Median first token (ms)  ${firstToken.display()}")
            appendLine("Median prefill (tokens/s)  ${prefill.display()}")
            appendLine("Median decode (tokens/s)  ${decode.display()}")
            appendLine("Peak sampled process memory (MiB)  ${(sampledPeakProcessPssKiB?.div(1024.0)).display()}")
            if (sustained) appendLine("Decode slowdown (%)  ${slowdownPercent.display()}")
            append("Speech recognition and voice speed are unavailable in this build.")
        }

    fun toJson(): String = GsonBuilder().serializeNulls().setPrettyPrinting().create().toJson(
        linkedMapOf(
            "schemaVersion" to 1,
            "model" to "Gemma 4 E4B IT",
            "liteRtLmVersion" to "0.16.1",
            "backend" to backend,
            "sustained" to sustained,
            "stoppedForHeat" to stoppedForHeat,
            "loadMs" to loadMs,
            "sampledPeakProcessPssKiB" to sampledPeakProcessPssKiB,
            "initialThermalStatus" to initialThermalStatus,
            "peakThermalStatus" to peakThermalStatus,
            "thermalScale" to "Android PowerManager 0 (none) to 6 (shutdown)",
            "medianFirstTokenMs" to firstToken,
            "medianPrefillTokensPerSecond" to prefill,
            "medianDecodeTokensPerSecond" to decode,
            "decodeSlowdownPercent" to slowdownPercent,
            "slowdownMethod" to "First vs last median decode rate, up to three runs each. Negative means faster.",
            "speechRecognitionDelayMs" to null,
            "voiceRealTimeFactor" to null,
            "speechStatus" to "unavailable_in_this_build",
            "trials" to trials,
        )
    )
}
