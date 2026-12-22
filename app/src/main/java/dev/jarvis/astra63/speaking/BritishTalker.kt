package dev.jarvis.astra63.speaking

import com.google.mediapipe.tasks.audio.texttospeech.SynthesisOptions
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeech
import com.google.mediapipe.tasks.audio.texttospeech.TextToSpeechOptions
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import dev.jarvis.astra63.core.speaking.BritishSpeaker
import dev.jarvis.astra63.core.speaking.Utterance
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/** Jarvis's own voice, which runs on the phone. Loading takes a few seconds, so do it before the first reply. */
internal class BritishTalker(model: File, cache: File, private val speaker: BritishSpeaker, private val speed: Float) : Talker {
    override val name = "Jarvis’s own voice, ${speaker.name}"
    override val british = true

    private val tts = TextToSpeech.create(
        TextToSpeechOptions(
            BaseOptions.builder().setModelAssetPath(model.absolutePath).setDelegate(Delegate.GPU).build(),
            speaker.id, LOCALE, speed, 0, cache.also { it.mkdirs() }.absolutePath,
        )
    )

    init {
        // The first use is slow while the phone prepares its graphics chip, so get it out of the way.
        try {
            tts.synthesize("Ready.", SynthesisOptions(speaker.id, LOCALE))
        } catch (error: Exception) {
            tts.close()
            throw error
        }
    }

    override fun suits(speaker: BritishSpeaker?, speed: Float) = speaker == this.speaker && speed == this.speed

    override fun make(text: String): Flow<Utterance> = flow {
        var before = 0
        tts.synthesizeStream(text, SynthesisOptions(speaker.id, LOCALE)).collect { chunk ->
            for (word in chunk.wordTimestamps) {
                val at = (word.startSec * chunk.sampleRateHz).toInt()
                // Times may count from the start of this chunk or of the whole text.
                emit(Utterance.Word(word.startChar, if (at < before) before + at else at))
            }
            emit(Utterance.Sound(ShortArray(chunk.samples.size) { (chunk.samples[it].coerceIn(-1f, 1f) * 32_767).toInt().toShort() }, chunk.sampleRateHz))
            before += chunk.samples.size
        }
    }.flowOn(Dispatchers.IO)

    override fun close() = tts.close()

    private companion object {
        const val LOCALE = "en-GB"
    }
}
