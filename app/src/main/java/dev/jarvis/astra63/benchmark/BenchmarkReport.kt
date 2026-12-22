package dev.jarvis.astra63.benchmark

import android.os.PowerManager
import com.google.gson.GsonBuilder
import dev.jarvis.astra63.BuildConfig
import dev.jarvis.astra63.core.LocalModel
import java.util.Locale

/** The context that Jarvis needs for a profile, recent turns, memories and a reply. */
internal const val CONTEXT_TOKENS = 2048

internal data class Trial(
    val prompt: Prompt,
    val drafting: Boolean,
    val warmUp: Boolean,
    val elapsedMs: Long,
    val durationMs: Long,
    val firstTokenMs: Double?,
    val firstSentenceMs: Long?,
    val prefillTokens: Int?,
    val prefillTokensPerSecond: Double?,
    val decodeTokens: Int?,
    val decodeTokensPerSecond: Double?,
    val thermalStatus: Int?,
)

/** Medians for the runs that share a prompt and a drafting setting. */
internal data class Result(
    val prompt: Prompt,
    val drafting: Boolean,
    val runs: Int,
    val promptTokens: Int?,
    val medianFirstTokenMs: Double?,
    val medianFirstSentenceMs: Double?,
    val medianPrefillTokensPerSecond: Double?,
    val medianDecodeTokensPerSecond: Double?,
)

internal data class FailedAttempt(val backend: String, val drafting: Boolean, val failure: BenchmarkFailure)

internal fun Double.measured() = takeIf { it.isFinite() && it > 0.0 }

private fun List<Double>.median(): Double? {
    if (isEmpty()) return null
    val values = sorted()
    return (values[(size - 1) / 2] + values[size / 2]) / 2
}

private fun Double?.display() = this?.let { String.format(Locale.UK, "%.1f", it) } ?: "unavailable"

internal fun heatLimitReached(status: Int?): Boolean =
    status != null && status >= PowerManager.THERMAL_STATUS_SEVERE

/** Only numerical measurements and application-defined labels may enter the export. */
internal class BenchmarkReport(
    val model: LocalModel,
    private val attempt: Attempt,
    private val sustained: Boolean,
    private val loadMs: Long?,
    private val sampledPeakProcessPssKiB: Long?,
    private val initialThermalStatus: Int?,
    private val peakThermalStatus: Int?,
    private val trials: List<Trial>,
    val failure: BenchmarkFailure? = null,
    private val earlierFailures: List<FailedAttempt> = emptyList(),
    /** Shown on screen so the owner can judge quality. Never exported. */
    val sampleReply: String? = null,
) {
    private val stoppedForHeat = heatLimitReached(peakThermalStatus)

    /** The failure to carry into the next attempt, or null when this report is final. */
    val retryAfter: FailedAttempt? = failure
        ?.takeIf { trials.isEmpty() && !stoppedForHeat && it.stage != BenchmarkStage.CLOSE }
        ?.let { FailedAttempt(attempt.backend, attempt.drafting, it) }

    val results: List<Result> = trials.filterNot { it.warmUp }.groupBy { it.prompt to it.drafting }
        .map { (setting, runs) ->
            Result(
                prompt = setting.first,
                drafting = setting.second,
                runs = runs.size,
                promptTokens = runs.firstNotNullOfOrNull { it.prefillTokens },
                medianFirstTokenMs = runs.mapNotNull { it.firstTokenMs }.median(),
                medianFirstSentenceMs = runs.mapNotNull { it.firstSentenceMs?.toDouble() }.median(),
                medianPrefillTokensPerSecond = runs.mapNotNull { it.prefillTokensPerSecond }.median(),
                medianDecodeTokensPerSecond = runs.mapNotNull { it.decodeTokensPerSecond }.median(),
            )
        }

    // Compare disjoint windows. Thermal readings are context, not proof of causation.
    val slowdownPercent: Double? = if (sustained && trials.size >= 2) {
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
            failure?.let { appendLine(it.explain(attempt.label)) }
            for (earlier in earlierFailures) {
                appendLine(earlier.failure.explain(Attempt(earlier.backend, earlier.drafting).label))
            }
            if (failure != null) appendLine("Save the benchmark JSON to share the error details.")
            if (trials.isEmpty()) return@buildString
            appendLine("Ran on ${attempt.backend} · loaded in ${loadMs?.div(1000.0).display()} s")
            for (result in results) {
                val drafting = if (result.drafting) ", drafting on" else ""
                val tokens = result.promptTokens?.let { " ($it tokens)" }.orEmpty()
                appendLine("${result.prompt.label}$tokens$drafting")
                appendLine("  First sentence ${result.medianFirstSentenceMs?.div(1000).display()} s")
                appendLine("  Writes ${result.medianDecodeTokensPerSecond.display()} tokens/s")
            }
            append("Peak sampled memory ${sampledPeakProcessPssKiB?.div(1024.0 * 1024.0).display()} GiB")
            if (sustained) append("\nDecode slowdown ${slowdownPercent.display()}% over ${trials.size} runs")
        }

    fun export(): Map<String, Any?> = linkedMapOf(
        "modelId" to model.id,
        "model" to model.name,
        "modelSha256" to model.file.sha256,
        "backend" to attempt.backend,
        "drafterLoaded" to attempt.drafting,
        "sustained" to sustained,
        "stoppedForHeat" to stoppedForHeat,
        "failure" to failure,
        "earlierFailures" to earlierFailures,
        "loadMs" to loadMs,
        "sampledPeakProcessPssKiB" to sampledPeakProcessPssKiB,
        "initialThermalStatus" to initialThermalStatus,
        "peakThermalStatus" to peakThermalStatus,
        "results" to results,
        "decodeSlowdownPercent" to slowdownPercent,
        "trials" to trials,
    )
}

internal fun List<BenchmarkReport>.toJson(): String =
    GsonBuilder().serializeNulls().setPrettyPrinting().create().toJson(
        linkedMapOf(
            "schemaVersion" to 3,
            "appVersion" to BuildConfig.VERSION_NAME,
            "liteRtLmVersion" to BuildConfig.LITERT_LM_VERSION,
            "contextTokens" to CONTEXT_TOKENS,
            "thermalScale" to "Android PowerManager 0 (none) to 6 (shutdown)",
            "slowdownMethod" to "First vs last median decode rate, up to three runs each. Negative means faster.",
            "speechRecognitionDelayMs" to null,
            "voiceRealTimeFactor" to null,
            "speechStatus" to "unavailable_in_this_build",
            "reports" to map { it.export() },
        )
    )
