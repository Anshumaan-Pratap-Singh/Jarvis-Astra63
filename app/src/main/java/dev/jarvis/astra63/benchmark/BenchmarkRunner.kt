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
import com.google.ai.edge.litertlm.ThinkingConfig
import dev.jarvis.astra63.Chip
import dev.jarvis.astra63.core.LocalModel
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

private const val REPLY_TOKENS = 96
private const val SUSTAINED_MS = 15 * 60_000L
/** Only one engine may be starting or running a test at a time. */
internal val engineLock = Mutex()
private class ThermalStop : Exception()

// Adaptive mode drafts only while the runtime measures it to be faster.
internal fun speculation(drafting: Boolean) =
    SpeculativeDecodingConfig(if (drafting) SpeculativeDecodingMode.ADAPTIVE else SpeculativeDecodingMode.OFF)

/** Where the runtime keeps compiled files for one model. */
internal fun runtimeCache(cacheDir: File, model: LocalModel) = File(cacheDir, "litert/${model.id}")

@OptIn(ExperimentalApi::class)
internal class BenchmarkRunner(context: Context) {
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
        model: LocalModel,
        file: File,
        sustained: Boolean,
        onProgress: (String) -> Unit,
    ): BenchmarkReport = withContext(Dispatchers.IO) {
        engineLock.withLock {
            require(file.isFile)
            val oldFlag = ExperimentalFlags.enableBenchmark
            ExperimentalFlags.enableBenchmark = true
            try {
                val failures = mutableListOf<FailedAttempt>()
                val plans = attempts(model.drafts)
                for (attempt in plans) {
                    currentCoroutineContext().ensureActive()
                    val report = measure(model, file, attempt, sustained, failures.toList(), onProgress)
                    val failed = report.retryAfter
                    if (failed == null || attempt == plans.last()) return@withLock report
                    failures += failed
                }
                error("A benchmark needs at least one attempt.")
            } finally {
                ExperimentalFlags.enableBenchmark = oldFlag
            }
        }
    }

    private suspend fun measure(
        model: LocalModel,
        file: File,
        attempt: Attempt,
        sustained: Boolean,
        earlier: List<FailedAttempt>,
        onProgress: (String) -> Unit,
    ): BenchmarkReport = kotlinx.coroutines.coroutineScope {
        val initial = thermalStatus()
        if (heatLimitReached(initial)) {
            return@coroutineScope BenchmarkReport(
                model, attempt, sustained, null, null, initial, initial, emptyList(), earlierFailures = earlier,
            )
        }
        var peakPss = 0L
        val peakHeat = AtomicInteger(initial ?: -1)
        val trials = mutableListOf<Trial>()
        var loadMs: Long? = null
        var sample: String? = null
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
        Chip.begin()
        try {
            onProgress("Loading ${model.name} on ${attempt.label}. The first load can take a few minutes.")
            val loading = elapsedRealtime()
            val backendCache = File(runtimeCache(cache, model), attempt.backend)
            val cachePath = if (backendCache.isDirectory || backendCache.mkdirs()) {
                backendCache.absolutePath
            } else {
                ":nocache"
            }
            val engine = Engine(
                EngineConfig(
                    modelPath = file.absolutePath,
                    backend = if (attempt.backend == "GPU") Backend.GPU() else Backend.CPU(),
                    cacheDir = cachePath,
                    maxNumTokens = CONTEXT_TOKENS,
                    speculativeDecodingConfig = speculation(attempt.drafting),
                )
            )
            engine.initialize()
            engine.use {
                val start = elapsedRealtime()
                loadMs = start - loading
                val steps = if (sustained) {
                    generateSequence { Step(Prompt.SHORT, attempt.drafting) }
                } else {
                    quickSteps(attempt.drafting).asSequence()
                }
                for (step in steps) {
                    if (tooHot()) break
                    currentCoroutineContext().ensureActive()
                    val elapsed = elapsedRealtime() - start
                    val time = if (sustained) " · ${elapsed / 1000} of 900 seconds" else ""
                    onProgress("${model.name} · ${attempt.backend} · Run ${trials.size + 1}$time")
                    try {
                        val (trial, reply) = trial(engine, step, start, ::tooHot) { stage = it }
                        trials += trial
                        if (step.prompt == Prompt.LONG || sample == null) sample = reply
                    } catch (_: ThermalStop) {
                        break
                    }
                    trials.last().thermalStatus?.let { peakHeat.accumulateAndGet(it, ::maxOf) }
                    if (sustained && elapsedRealtime() - start >= SUSTAINED_MS) break
                }
                stage = BenchmarkStage.CLOSE
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            failure = BenchmarkFailure.from(stage, error, nativeError = error is LiteRtLmJniException)
        } finally {
            Chip.end()
            sampler.cancel()
        }
        sampler.join()
        thermalStatus()?.let { peakHeat.accumulateAndGet(it, ::maxOf) }
        BenchmarkReport(
            model, attempt, sustained, loadMs, maxOf(peakPss, processMemory()).takeIf { it > 0 },
            initial, peakHeat.get().takeIf { it >= 0 }, trials, failure, earlier, sample,
        )
    }

    // Start with an empty context each time so context growth cannot masquerade as heat slowdown.
    private suspend fun trial(
        engine: Engine,
        step: Step,
        start: Long,
        tooHot: () -> Boolean,
        setStage: (BenchmarkStage) -> Unit,
    ): Pair<Trial, String> {
        setStage(BenchmarkStage.CONVERSATION)
        val config = ConversationConfig(
            samplerConfig = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0),
            thinkingConfig = ThinkingConfig(enableThinking = false),
            speculativeDecodingConfig = speculation(step.drafting),
        )
        return engine.createConversation(config).use { conversation ->
            setStage(BenchmarkStage.GENERATION)
            val before = elapsedRealtime()
            val reply = StringBuilder()
            var firstSentenceMs: Long? = null
            try {
                withTimeoutOrNull(120_000L) {
                    conversation.sendMessageStream(step.prompt.text, maxOutputToken = REPLY_TOKENS).collect { part ->
                        if (tooHot()) throw ThermalStop()
                        reply.append(part.toString())
                        if (firstSentenceMs == null && hasFirstSentence(reply)) {
                            firstSentenceMs = elapsedRealtime() - before
                        }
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
            if (firstSentenceMs == null && hasFirstSentence(reply, finished = true)) firstSentenceMs = end - before
            setStage(BenchmarkStage.METRICS)
            val info = try {
                conversation.getBenchmarkInfo()
            } catch (_: IllegalStateException) {
                null
            } catch (_: LiteRtLmJniException) {
                null
            }
            if (reply.isBlank()) throw NoModelOutput()
            val trial = Trial(
                prompt = step.prompt,
                drafting = step.drafting,
                warmUp = step.warmUp,
                elapsedMs = end - start,
                durationMs = end - before,
                firstTokenMs = info?.let { (it.timeToFirstTokenInSecond * 1000).measured() },
                firstSentenceMs = firstSentenceMs,
                prefillTokens = info?.lastPrefillTokenCount?.takeIf { it > 0 },
                prefillTokensPerSecond = info?.lastPrefillTokensPerSecond?.measured(),
                decodeTokens = info?.lastDecodeTokenCount?.takeIf { it > 0 },
                decodeTokensPerSecond = info?.lastDecodeTokensPerSecond?.measured(),
                thermalStatus = thermalStatus(),
            )
            trial to reply.trim().toString()
        }
    }
}
