package dev.jarvis.astra63.benchmark

import android.os.PowerManager
import com.google.gson.GsonBuilder
import dev.jarvis.astra63.BuildConfig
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

internal fun heatLimitReached(status: Int?): Boolean =
    status != null && status >= PowerManager.THERMAL_STATUS_SEVERE

/** Only numerical measurements and application-defined labels may enter this export. */
class BenchmarkReport internal constructor(
    private val backend: String,
    private val sustained: Boolean,
    private val loadMs: Long?,
    private val sampledPeakProcessPssKiB: Long?,
    private val initialThermalStatus: Int?,
    private val peakThermalStatus: Int?,
    private val trials: List<Trial>,
    internal val failure: BenchmarkFailure? = null,
    private val gpuFailure: BenchmarkFailure? = null,
) {
    private val stoppedForHeat = heatLimitReached(peakThermalStatus)
    internal val retryOnCpu = backend == "GPU" && failure != null && trials.isEmpty() &&
        !stoppedForHeat && failure.stage != BenchmarkStage.CLOSE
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
            if (stoppedForHeat) {
                appendLine("Android reported high thermal stress (level $peakThermalStatus of 6). Let the phone cool before retrying.")
            }
            failure?.let { appendLine(it.explain(backend)) }
            if (gpuFailure != null) {
                if (failure != null) appendLine(gpuFailure.explain("GPU"))
                else if (trials.isNotEmpty()) appendLine("Jarvis switched to CPU after a GPU error.")
            }
            if (failure != null) appendLine("Save the benchmark JSON to share the error details.")
            if (trials.isEmpty()) return@buildString
            val runs = if (trials.size == 1) "1 run" else "${trials.size} runs"
            appendLine("Gemma 4 E4B · $backend · $runs")
            if (loadMs != null) appendLine("Load time $loadMs ms")
            appendLine("Median first token (ms)  ${firstToken.display()}")
            appendLine("Median prefill (tokens/s)  ${prefill.display()}")
            appendLine("Median decode (tokens/s)  ${decode.display()}")
            appendLine("Peak sampled process memory (MiB)  ${(sampledPeakProcessPssKiB?.div(1024.0)).display()}")
            if (sustained) appendLine("Decode slowdown (%)  ${slowdownPercent.display()}")
            append("Speech recognition and voice speed are unavailable in this build.")
        }

    fun toJson(): String = GsonBuilder().serializeNulls().setPrettyPrinting().create().toJson(
        linkedMapOf(
            "schemaVersion" to 2,
            "appVersion" to BuildConfig.VERSION_NAME,
            "model" to "Gemma 4 E4B IT",
            "liteRtLmVersion" to BuildConfig.LITERT_LM_VERSION,
            "backend" to backend,
            "sustained" to sustained,
            "stoppedForHeat" to stoppedForHeat,
            "failure" to failure,
            "gpuFailure" to gpuFailure,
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
