package dev.jarvis.astra63.hearing

import dev.jarvis.astra63.core.hearing.Loudness
import dev.jarvis.astra63.core.hearing.SAMPLE_RATE
import dev.jarvis.astra63.core.hearing.SecondHearing
import dev.jarvis.astra63.core.hearing.SecondHearingFiles
import dev.jarvis.astra63.droid.sherpa.OfflineModelConfig
import dev.jarvis.astra63.droid.sherpa.OfflineRecognizer
import dev.jarvis.astra63.droid.sherpa.OfflineRecognizerConfig
import dev.jarvis.astra63.droid.sherpa.OfflineTransducerModelConfig

internal class SecondEarsFiles(val first: SecondHearingFiles)

/**
 * The PC's second hearing: Parakeet alone, which reads a whole sentence at once. The phone's, with a filter for the owner's
 * voice and a second model that checks, needs a runtime that the PC doesn't have yet.
 */
internal class SecondEars(files: SecondEarsFiles) : SecondHearing, AutoCloseable {
    private val recogniser = OfflineRecognizer(
        config = OfflineRecognizerConfig(
            modelConfig = OfflineModelConfig(
                transducer = OfflineTransducerModelConfig(files.first.encoder.path, files.first.decoder.path, files.first.joiner.path),
                tokens = files.first.tokens.path,
                numThreads = 4,
                modelType = "nemo_transducer",
            ),
        ),
    )

    private var closed = false

    /** What it took for the last sentence, in milliseconds. */
    @Volatile var lastMs = 0L
        private set

    /** The PC has no filter for the owner's voice. */
    val filterShare = 0f

    @Synchronized override fun hear(samples: FloatArray): String {
        if (closed) return ""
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

    /** This recogniser doesn't say how sure it is. */
    override fun hearIfSure(samples: FloatArray) = ""

    @Synchronized override fun close() {
        if (!closed) recogniser.release()
        closed = true
    }
}
