package dev.jarvis.astra63.hearing

import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import dev.jarvis.astra63.core.hearing.HearingFiles
import dev.jarvis.astra63.core.hearing.Loudness
import dev.jarvis.astra63.core.hearing.Recogniser
import dev.jarvis.astra63.core.hearing.SAMPLE_RATE
import dev.jarvis.astra63.core.hearing.SpeechDetector
import dev.jarvis.astra63.core.hearing.WINDOW_SAMPLES
import dev.jarvis.astra63.core.hearing.WorldHearingFiles

/** The loaded models, with [world] in place of the ones for English. Not thread-safe: one caller at a time. */
internal class SherpaEngine(files: HearingFiles, world: WorldHearingFiles? = null) : SpeechDetector, Recogniser, AutoCloseable {
    private val vad = Vad(
        config = VadModelConfig(
            sileroVadModelConfig = SileroVadModelConfig(model = files.detector.path, windowSize = WINDOW_SAMPLES),
            sampleRate = SAMPLE_RATE,
        ),
    )
    private val recogniser = try {
        OnlineRecognizer(
            config = OnlineRecognizerConfig(
                modelConfig = if (world != null) OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(world.encoder.path, world.decoder.path, world.joiner.path),
                    tokens = world.tokens.path,
                    numThreads = 2,
                ) else OnlineModelConfig(
                    transducer = OnlineTransducerModelConfig(files.encoder.path, files.decoder.path, files.joiner.path),
                    tokens = files.tokens.path,
                    numThreads = 2,
                    modelType = "zipformer2",
                ),
                enableEndpoint = false,
            ),
        )
    } catch (error: Throwable) {
        vad.release()
        throw error
    }
    private var stream: OnlineStream? = null
    private val loudness = Loudness()
    private val scored = FloatArray(CONTEXT_SAMPLES + WINDOW_SAMPLES)

    /**
     * Whether quiet sound is made louder before it is searched for speech. Of 120 quiet recordings the detector missed 8
     * and noticed 29 late, and only 1 and 12 when they were louder.
     */
    var raises = true
    private var raised = Loudness()

    override fun reset() {
        vad.reset()
        scored.fill(0f)
        raised = Loudness()
    }

    override fun probability(window: FloatArray): Float {
        scored.copyInto(scored, 0, WINDOW_SAMPLES)
        (if (raises) raised.raise(window) else window).copyInto(scored, CONTEXT_SAMPLES)
        val score = vad.compute(scored)
        check(score >= 0) { "Speech detection failed" }
        return score
    }

    override fun start() {
        stream?.release()
        stream = null
        stream = recogniser.createStream()
        loudness.start()
    }

    override fun accept(samples: FloatArray): String {
        val stream = checkNotNull(stream)
        stream.acceptWaveform(loudness.raise(samples), SAMPLE_RATE)
        return decode(stream)
    }

    override fun finish(): String {
        val stream = checkNotNull(stream)
        // The model writes words late: without about 1.6 s of quiet after speech it drops the last one.
        stream.acceptWaveform(FloatArray(FLUSH_SAMPLES), SAMPLE_RATE)
        stream.inputFinished()
        return decode(stream).also {
            stream.release()
            this.stream = null
        }
    }

    private fun decode(stream: OnlineStream): String {
        while (recogniser.isReady(stream)) recogniser.decode(stream)
        return recogniser.getResult(stream).text
    }

    override fun close() {
        stream?.release()
        stream = null
        recogniser.release()
        vad.release()
    }

    private companion object {
        /** Silero 5 and later score each window together with the end of the one before. */
        const val CONTEXT_SAMPLES = 64
        const val FLUSH_SAMPLES = SAMPLE_RATE * 11 / 10
    }
}
