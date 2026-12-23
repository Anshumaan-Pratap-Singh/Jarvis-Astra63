package dev.jarvis.astra63.hearing

import android.content.Context
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineRecognizer
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.hearing.CallFiles
import dev.jarvis.astra63.core.hearing.Callee
import dev.jarvis.astra63.core.hearing.Loudness
import dev.jarvis.astra63.core.hearing.OneSaying
import dev.jarvis.astra63.core.hearing.SAMPLE_RATE
import dev.jarvis.astra63.core.hearing.SoundGate
import dev.jarvis.astra63.core.hearing.WINDOW_SAMPLES
import dev.jarvis.astra63.core.hearing.callLength
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun CallFiles.config() = OnlineModelConfig(
    transducer = OnlineTransducerModelConfig(encoder.path, decoder.path, joiner.path), tokens = tokens.path, numThreads = 1, modelType = "zipformer2",
)

/**
 * Waits for the calls in the file [words], and understands nothing else. Asleep while the room is quiet. Not thread-safe.
 */
internal class CallSpotter(files: CallFiles, words: File) : AutoCloseable {
    /** Who was called, and how many [seconds] ago the call began. */
    class Call(val callee: Callee, val seconds: Float)

    private val spotter = KeywordSpotter(config = KeywordSpotterConfig(modelConfig = files.config(), keywordsFile = words.path))
    private val gate = SoundGate()
    private val loudness = Loudness()

    // Goes on for as long as there is sound. A new one in the middle of it would miss more calls.
    private var stream: OnlineStream? = null

    fun accept(window: FloatArray): Call? {
        val sound = gate.accept(window)
        if (sound.isEmpty()) {
            forget()
            return null
        }
        val stream = stream ?: spotter.createStream("").also {
            stream = it
            loudness.start()
        }
        for (part in sound) stream.acceptWaveform(loudness.raise(part), SAMPLE_RATE)
        while (spotter.isReady(stream)) {
            spotter.decode(stream)
            val found = spotter.getResult(stream)
            val callee = Callee.entries.find { it.name == found.keyword.trim() } ?: continue
            return Call(callee, callLength(found.timestamps))
        }
        return null
    }

    private fun forget() {
        stream?.release()
        stream = null
    }

    override fun close() {
        forget()
        spotter.release()
    }
}

/**
 * Listens to the owner saying one short thing, and returns it in the pieces of words that the [CallSpotter] knows. Throws a
 * [PartFailure] when nobody speaks.
 */
internal suspend fun listenOnce(context: Context, files: CallFiles): List<String> = withContext(Dispatchers.Default) {
    val one = OneSaying()
    Microphone.open(context).use { microphone ->
        val window = ShortArray(WINDOW_SAMPLES)
        do microphone.read(window) while (one.accept(FloatArray(WINDOW_SAMPLES) { window[it] / 32_768f }))
    }
    piecesOf(files, one.said ?: throw PartFailure("I didn’t hear anything. Tap it again, then speak."))
}

/** Writes down how a call sounds to the [CallSpotter], in the pieces of words that it knows. */
private fun piecesOf(files: CallFiles, samples: FloatArray): List<String> {
    val recogniser = OnlineRecognizer(config = OnlineRecognizerConfig(modelConfig = files.config(), enableEndpoint = false))
    var stream: OnlineStream? = null
    try {
        stream = recogniser.createStream()
        stream.acceptWaveform(Loudness.even(samples), SAMPLE_RATE)
        // It writes words late, so it needs some quiet after them.
        stream.acceptWaveform(FloatArray(SAMPLE_RATE), SAMPLE_RATE)
        stream.inputFinished()
        while (recogniser.isReady(stream)) recogniser.decode(stream)
        return recogniser.getResult(stream).tokens.toList()
    } finally {
        stream?.release()
        recogniser.release()
    }
}
