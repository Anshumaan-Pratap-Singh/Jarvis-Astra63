package dev.jarvis.astra63.droid.sherpa

import com.k2fsa.sherpa.onnx.OfflineModelConfig as Offline
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig as OfflineAll
import com.k2fsa.sherpa.onnx.OfflineTransducerModelConfig as OfflineParts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig as TtsAll
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig as Tts
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig as Supertonic
import com.k2fsa.sherpa.onnx.OnlineModelConfig as Online
import com.k2fsa.sherpa.onnx.OnlineRecognizerConfig as OnlineAll
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig as OnlineParts
import com.k2fsa.sherpa.onnx.SileroVadModelConfig as Silero
import com.k2fsa.sherpa.onnx.VadModelConfig as VadAll

// sherpa-onnx has one way to call it on Android and another one on a PC. These are the parts of the first that the phone's
// voice and ears use, made of the second.

internal fun SileroVadModelConfig(model: String, windowSize: Int): Silero = Silero.Builder().setModel(model).setWindowSize(windowSize).build()
internal fun VadModelConfig(sileroVadModelConfig: Silero, sampleRate: Int): VadAll = VadAll.Builder().setSileroVadModelConfig(sileroVadModelConfig).setSampleRate(sampleRate).setDebug(false).build()
internal class Vad(config: VadAll) : com.k2fsa.sherpa.onnx.Vad(config)

internal fun OnlineTransducerModelConfig(encoder: String, decoder: String, joiner: String): OnlineParts = OnlineParts.Builder().setEncoder(encoder).setDecoder(decoder).setJoiner(joiner).build()
internal fun OnlineModelConfig(transducer: OnlineParts, tokens: String, numThreads: Int, modelType: String = ""): Online =
    Online.Builder().setTransducer(transducer).setTokens(tokens).setNumThreads(numThreads).setModelType(modelType).setDebug(false).build()
internal fun OnlineRecognizerConfig(modelConfig: Online, enableEndpoint: Boolean): OnlineAll = OnlineAll.Builder().setOnlineModelConfig(modelConfig).setEnableEndpoint(enableEndpoint).build()
internal fun OnlineRecognizer(config: OnlineAll) = com.k2fsa.sherpa.onnx.OnlineRecognizer(config)
internal typealias OnlineStream = com.k2fsa.sherpa.onnx.OnlineStream

internal fun OfflineTransducerModelConfig(encoder: String, decoder: String, joiner: String): OfflineParts = OfflineParts.Builder().setEncoder(encoder).setDecoder(decoder).setJoiner(joiner).build()
internal fun OfflineModelConfig(transducer: OfflineParts, tokens: String, numThreads: Int, modelType: String): Offline =
    Offline.Builder().setTransducer(transducer).setTokens(tokens).setNumThreads(numThreads).setModelType(modelType).setDebug(false).build()
internal fun OfflineRecognizerConfig(modelConfig: Offline): OfflineAll = OfflineAll.Builder().setOfflineModelConfig(modelConfig).build()
internal fun OfflineRecognizer(config: OfflineAll) = com.k2fsa.sherpa.onnx.OfflineRecognizer(config)

internal fun OfflineTtsSupertonicModelConfig(
    durationPredictor: String, textEncoder: String, vectorEstimator: String, vocoder: String, ttsJson: String, unicodeIndexer: String, voiceStyle: String,
): Supertonic = Supertonic.Builder().setDurationPredictor(durationPredictor).setTextEncoder(textEncoder).setVectorEstimator(vectorEstimator).setVocoder(vocoder)
    .setTtsJson(ttsJson).setUnicodeIndexer(unicodeIndexer).setVoiceStyle(voiceStyle).build()
internal fun OfflineTtsModelConfig(supertonic: Supertonic, numThreads: Int): Tts = Tts.Builder().setSupertonic(supertonic).setNumThreads(numThreads).setDebug(false).build()
internal fun OfflineTtsConfig(model: Tts): TtsAll = TtsAll.Builder().setModel(model).build()

internal class GenerationConfig(val speed: Float, val sid: Int, val numSteps: Int, val extra: Map<String, String>)

internal class OfflineTts(config: TtsAll) {
    private val made = com.k2fsa.sherpa.onnx.OfflineTts(config)
    fun sampleRate() = made.sampleRate
    fun generateWithConfig(text: String, config: GenerationConfig): com.k2fsa.sherpa.onnx.GeneratedAudio = made.generateWithConfig(
        text,
        com.k2fsa.sherpa.onnx.GenerationConfig().apply {
            speed = config.speed
            sid = config.sid
            numSteps = config.numSteps
            extra = config.extra
        },
    )
    fun release() = made.release()
}
