package dev.jarvis.astra63.hearing

import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig
import dev.jarvis.astra63.core.hearing.Loudness
import dev.jarvis.astra63.core.hearing.SAMPLE_RATE
import dev.jarvis.astra63.core.hearing.SecondHearing
import dev.jarvis.astra63.core.hearing.SecondHearingFiles

/** Parakeet, which reads a whole sentence at once. Not thread-safe: one caller at a time. */
internal class SherpaSecondHearing(files: SecondHearingFiles) : SecondHearing, AutoCloseable {
    private val recogniser = OfflineRecognizer(
        config = OfflineRecognizerConfig(
            modelConfig = OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(files.encoder.path, files.decoder.path, files.joiner.path),
                tokens = files.tokens.path,
                numThreads = 4,
                modelType = "nemo_transducer",
            ),
        ),
    )

    /** What it took for the last sentence, in milliseconds. */
    @Volatile var lastMs = 0L
        private set

    override fun hear(samples: FloatArray): String {
        val started = System.nanoTime()
        val stream = recogniser.createStream()
        try {
            // It misses first and last words that touch the edge of the sound.
            stream.acceptWaveform(FloatArray(SAMPLE_RATE / 2) + Loudness.even(samples) + FloatArray(SAMPLE_RATE / 4), SAMPLE_RATE)
            recogniser.decode(stream)
            return recogniser.getResult(stream).text
        } finally {
            stream.release()
            lastMs = (System.nanoTime() - started) / 1_000_000
        }
    }

    override fun close() = recogniser.release()
}
