package dev.jarvis.astra63.benchmark

import android.content.Context
import android.os.Debug
import android.os.PowerManager
import android.os.SystemClock.elapsedRealtime
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.ExperimentalFlags
import com.google.ai.edge.litertlm.SamplerConfig
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private const val PROMPT = "Explain how a rainbow forms in 120 words for a school science class."
private const val SUSTAINED_MS = 15 * 60_000L
private val engineLock = Mutex()
private class GpuStartupFailed(cause: Exception) : Exception(cause)
private class ThermalStop : Exception()

@OptIn(ExperimentalApi::class)
class BenchmarkRunner(context: Context) {
    private val cache = context.cacheDir.absolutePath
    private val power = context.getSystemService(PowerManager::class.java)

    private fun thermalStatus() = power?.currentThermalStatus

    suspend fun run(
        model: File,
        sustained: Boolean,
        onProgress: (String) -> Unit,
    ): BenchmarkReport = withContext(Dispatchers.IO) {
        engineLock.withLock {
            require(model.isFile)
            val oldFlag = ExperimentalFlags.enableBenchmark
            ExperimentalFlags.enableBenchmark = true
            try {
                try {
                    measure(model, sustained, true, onProgress)
                } catch (_: GpuStartupFailed) {
                    currentCoroutineContext().ensureActive()
                    onProgress("GPU unavailable. Retrying Gemma 4 E4B on CPU.")
                    measure(model, sustained, false, onProgress)
                }
            } finally {
                ExperimentalFlags.enableBenchmark = oldFlag
            }
        }
    }

    private suspend fun measure(
        model: File,
        sustained: Boolean,
        gpu: Boolean,
        onProgress: (String) -> Unit,
    ): BenchmarkReport = kotlinx.coroutines.coroutineScope {
        val name = if (gpu) "GPU" else "CPU"
        val initial = thermalStatus()
        check((initial ?: 0) < PowerManager.THERMAL_STATUS_SEVERE) { "Let the phone cool down first." }
        var peakPss = 0L
        val peakHeat = AtomicInteger(initial ?: -1)
        val trials = mutableListOf<Trial>()
        fun tooHot() = peakHeat.get() >= PowerManager.THERMAL_STATUS_SEVERE
        val sampler = launch {
            while (true) {
                peakPss = maxOf(peakPss, Debug.getPss())
                thermalStatus()?.let { peakHeat.accumulateAndGet(it, ::maxOf) }
                delay(2_000)
            }
        }
        try {
            onProgress("Loading Gemma 4 E4B on $name…")
            val loading = elapsedRealtime()
            val engine = Engine(
                EngineConfig(
                    modelPath = model.absolutePath,
                    backend = if (gpu) Backend.GPU() else Backend.CPU(),
                    cacheDir = cache,
                    maxNumTokens = 1024,
                )
            )
            engine.initialize()
            engine.use {
                val start = elapsedRealtime()
                while (!tooHot()) {
                    currentCoroutineContext().ensureActive()
                    val elapsed = elapsedRealtime() - start
                    val time = if (sustained) " · ${elapsed / 1000} of 900 seconds" else ""
                    onProgress("$name · Run ${trials.size + 1}$time")
                    try {
                        trials += trial(engine, start, ::tooHot)
                    } catch (_: ThermalStop) {
                        break
                    }
                    trials.last().thermalStatus?.let { peakHeat.accumulateAndGet(it, ::maxOf) }
                    if (!sustained || elapsedRealtime() - start >= SUSTAINED_MS) break
                }
                sampler.cancel()
                sampler.join()
                BenchmarkReport(
                    name, sustained, start - loading, maxOf(peakPss, Debug.getPss()).takeIf { it > 0 },
                    initial, peakHeat.get().takeIf { it >= 0 }, trials, tooHot(),
                )
            }
        } catch (failure: Exception) {
            if (!gpu || failure is CancellationException || trials.isNotEmpty() || tooHot()) throw failure
            throw GpuStartupFailed(failure)
        } finally {
            sampler.cancel()
        }
    }

    // Start with an empty context each time so context growth cannot masquerade as heat slowdown.
    private suspend fun trial(engine: Engine, start: Long, tooHot: () -> Boolean): Trial {
        val config = ConversationConfig(
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0)
        )
        return engine.createConversation(config).use { conversation ->
            val before = elapsedRealtime()
            var streamed = false
            try {
                withTimeoutOrNull(120_000L) {
                    conversation.sendMessageAsync(PROMPT, maxOutputToken = 96).collect {
                        if (tooHot()) throw ThermalStop()
                        streamed = true
                    }
                } ?: error("Generation timed out.")
            } catch (failure: Exception) {
                conversation.cancelProcess()
                throw failure
            }
            val end = elapsedRealtime()
            val info = try {
                conversation.getBenchmarkInfo()
            } catch (_: IllegalStateException) {
                null
            } catch (_: com.google.ai.edge.litertlm.LiteRtLmJniException) {
                null
            }
            check(streamed || (info?.lastDecodeTokenCount ?: 0) > 0) { "No model output." }
            Trial(
                elapsedMs = end - start,
                durationMs = end - before,
                firstTokenMs = info?.let { (it.timeToFirstTokenInSecond * 1000).measured() },
                prefillTokens = info?.lastPrefillTokenCount?.takeIf { it > 0 },
                prefillTokensPerSecond = info?.lastPrefillTokensPerSecond?.measured(),
                decodeTokens = info?.lastDecodeTokenCount?.takeIf { it > 0 },
                decodeTokensPerSecond = info?.lastDecodeTokensPerSecond?.measured(),
                thermalStatus = thermalStatus(),
            )
        }
    }
}
