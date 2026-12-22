package dev.jarvis.astra63.benchmark

import java.io.IOException
import java.util.concurrent.TimeoutException
import kotlinx.coroutines.CancellationException

internal enum class BenchmarkStage(val label: String) {
    LOAD("loading the model"),
    CONVERSATION("starting the test conversation"),
    GENERATION("generating the test response"),
    METRICS("reading performance counters"),
    CLOSE("closing the test"),
}

internal enum class FailureReason(val description: String) {
    TIMEOUT("The response took longer than two minutes."),
    STORAGE("Free some storage and try again."),
    MEMORY("The runtime ran out of memory. Close other apps and try again."),
    GRAPHICS("The graphics driver couldn’t run this model."),
    CACHE("The runtime couldn’t use its model cache."),
    CONFIGURATION("The runtime rejected the test settings."),
    MODEL_FILE("The runtime couldn’t read the model file."),
    EMPTY_OUTPUT("The model returned no output."),
    RUNTIME("The on-device runtime reported an error."),
    UNEXPECTED("An unexpected error interrupted the test."),
}

// Export only predefined categories and numerical status codes. Native errors can contain paths.
internal data class BenchmarkFailure(
    val stage: BenchmarkStage,
    val reason: FailureReason,
    val nativeStatus: Int? = null,
) {
    fun explain(backend: String): String {
        val code = nativeStatus?.let { " (status $it)" }.orEmpty()
        return "$backend stopped while ${stage.label}$code. ${reason.description}"
    }

    companion object {
        private val statusPattern = Regex("""Status Code:\s*(\d{1,2})\b""", RegexOption.IGNORE_CASE)

        fun from(
            stage: BenchmarkStage,
            failure: Exception,
            nativeError: Boolean = false,
        ): BenchmarkFailure {
            if (failure is CancellationException) throw failure
            val message = failure.message.orEmpty().lowercase()
            val code = statusPattern.find(message)?.groupValues?.get(1)?.toIntOrNull()
            val reason = when {
                failure is TimeoutException -> FailureReason.TIMEOUT
                failure is NoModelOutput -> FailureReason.EMPTY_OUTPUT
                "no space left" in message || "enospc" in message -> FailureReason.STORAGE
                "out of memory" in message || "cannot allocate memory" in message ||
                    "failed to allocate" in message || "bad_alloc" in message -> FailureReason.MEMORY
                "opencl" in message || "cl_out_of_resources" in message -> FailureReason.GRAPHICS
                "cache file" in message || "cache directory" in message -> FailureReason.CACHE
                code == 3 || "invalid_argument" in message || failure is IllegalArgumentException ->
                    FailureReason.CONFIGURATION
                failure is IOException || "failed to open model" in message -> FailureReason.MODEL_FILE
                nativeError || code != null -> FailureReason.RUNTIME
                else -> FailureReason.UNEXPECTED
            }
            return BenchmarkFailure(stage, reason, code)
        }
    }
}

internal class NoModelOutput : Exception()
