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
import com.google.ai.edge.litertlm.LiteRtLmJniException
import com.google.ai.edge.litertlm.SamplerConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingConfig
import com.google.ai.edge.litertlm.SpeculativeDecodingMode
import java.io.File
import java.util.concurrent.TimeoutException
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
private class ThermalStop : Exception()

@OptIn(ExperimentalApi::class)
class BenchmarkRunner(context: Context) {
    private val cache = context.cacheDir
    private val power = context.getSystemService(PowerManager::class.java)

    private fun thermalStatus() = try {
        power?.currentThermalStatus
    } catch (_: RuntimeException) {
        null // Some Android builds do not expose a thermal reading.
    }

    private fun processMemory() = try {
        Debug.getPss()
    } catch (_: RuntimeException) {
        0L // Unavailable metrics must not abort generation.
    }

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
                val gpu = measure(model, sustained, onProgress)
                if (!gpu.retryOnCpu) return@withLock gpu
                currentCoroutineContext().ensureActive()
                onProgress("GPU unavailable. Retrying Gemma 4 E4B on CPU.")
                measure(model, sustained, onProgress, gpuFailure = checkNotNull(gpu.failure))
            } finally {
                ExperimentalFlags.enableBenchmark = oldFlag
            }
        }
    }

    private suspend fun measure(
        model: File,
        sustained: Boolean,
        onProgress: (String) -> Unit,
        gpuFailure: BenchmarkFailure? = null,
    ): BenchmarkReport = kotlinx.coroutines.coroutineScope {
        val gpu = gpuFailure == null
        val name = if (gpu) "GPU" else "CPU"
        val initial = thermalStatus()
        if (heatLimitReached(initial)) {
            return@coroutineScope BenchmarkReport(
                name, sustained, null, null, initial, initial, emptyList(), gpuFailure = gpuFailure,
            )
        }
        var peakPss = 0L
        val peakHeat = AtomicInteger(initial ?: -1)
        val trials = mutableListOf<Trial>()
        var loadMs: Long? = null
        var stage = BenchmarkStage.LOAD
        var failure: BenchmarkFailure? = null
        fun tooHot() = heatLimitReached(peakHeat.get())
        val sampler = launch {
            while (true) {
                peakPss = maxOf(peakPss, processMemory())
                thermalStatus()?.let { peakHeat.accumulateAndGet(it, ::maxOf) }
                delay(2_000)
            }
        }
        try {
            onProgress("Loading Gemma 4 E4B on $name…")
            val loading = elapsedRealtime()
            val backendCache = File(cache, "litert-$name")
            val cachePath = if (backendCache.isDirectory || backendCache.mkdirs()) {
                backendCache.absolutePath
            } else {
                ":nocache"
            }
            val engine = Engine(
                EngineConfig(
                    modelPath = model.absolutePath,
                    backend = if (gpu) Backend.GPU() else Backend.CPU(),
                    cacheDir = cachePath,
                    maxNumTokens = 1024,
                    speculativeDecodingConfig = SpeculativeDecodingConfig(SpeculativeDecodingMode.OFF),
                )
            )
            engine.initialize()
            engine.use {
                val start = elapsedRealtime()
                loadMs = start - loading
                while (!tooHot()) {
                    currentCoroutineContext().ensureActive()
                    val elapsed = elapsedRealtime() - start
                    val time = if (sustained) " · ${elapsed / 1000} of 900 seconds" else ""
                    onProgress("$name · Run ${trials.size + 1}$time")
                    try {
                        trials += trial(engine, start, ::tooHot) { stage = it }
                    } catch (_: ThermalStop) {
                        break
                    }
                    trials.last().thermalStatus?.let { peakHeat.accumulateAndGet(it, ::maxOf) }
                    if (!sustained || elapsedRealtime() - start >= SUSTAINED_MS) break
                }
                stage = BenchmarkStage.CLOSE
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            failure = BenchmarkFailure.from(stage, error, nativeError = error is LiteRtLmJniException)
        } finally {
            sampler.cancel()
        }
        sampler.join()
        thermalStatus()?.let { peakHeat.accumulateAndGet(it, ::maxOf) }
        BenchmarkReport(
            name, sustained, loadMs, maxOf(peakPss, processMemory()).takeIf { it > 0 },
            initial, peakHeat.get().takeIf { it >= 0 }, trials, failure, gpuFailure,
        )
    }

    // Start with an empty context each time so context growth cannot masquerade as heat slowdown.
    private suspend fun trial(
        engine: Engine,
        start: Long,
        tooHot: () -> Boolean,
        setStage: (BenchmarkStage) -> Unit,
    ): Trial {
        setStage(BenchmarkStage.CONVERSATION)
        val config = ConversationConfig(
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0)
        )
        return engine.createConversation(config).use { conversation ->
            setStage(BenchmarkStage.GENERATION)
            val before = elapsedRealtime()
            var streamed = false
            try {
                withTimeoutOrNull(120_000L) {
                    conversation.sendMessageStream(PROMPT, maxOutputToken = 96).collect {
                        if (tooHot()) throw ThermalStop()
                        streamed = true
                    }
                } ?: throw TimeoutException()
            } catch (failure: Exception) {
                try {
                    conversation.cancelProcess()
                } catch (cleanup: Exception) {
                    failure.addSuppressed(cleanup)
                }
                throw failure
            }
            val end = elapsedRealtime()
            setStage(BenchmarkStage.METRICS)
            val info = try {
                conversation.getBenchmarkInfo()
            } catch (_: IllegalStateException) {
                null
            } catch (_: LiteRtLmJniException) {
                null
            }
            if (!streamed && (info?.lastDecodeTokenCount ?: 0) <= 0) throw NoModelOutput()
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
