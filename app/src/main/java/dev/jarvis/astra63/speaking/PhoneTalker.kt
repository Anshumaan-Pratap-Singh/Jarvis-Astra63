package dev.jarvis.astra63.speaking

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.speaking.BritishSpeaker
import dev.jarvis.astra63.core.speaking.PhoneVoice
import dev.jarvis.astra63.core.speaking.SpeechEngine
import dev.jarvis.astra63.core.speaking.chooseVoice
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** A voice that is already on the phone, and never one that needs a network. */
internal class PhoneTalker private constructor(
    private val tts: TextToSpeech, private val voice: Voice, engine: SpeechEngine, description: PhoneVoice, private val speed: Float,
) : Talker, SpeechEngine by engine {
    override val name = "your phone’s voice, ${description.name}"
    override val british = description.british

    // Setting the voice again also shows whether the engine is still there.
    override fun suits(speaker: BritishSpeaker?, speed: Float) =
        speaker == null && speed == this.speed && tts.setVoice(voice) == TextToSpeech.SUCCESS

    override fun close() = tts.shutdown()

    companion object {
        private const val START_LIMIT_MS = 10_000L
        private const val NO_ENGINE = "Your phone’s speech engine didn’t start. The reply is on your screen."
        private const val NO_VOICE = "There’s no offline English voice on your phone. Download Jarvis’s British voice in " +
            "Settings, or add English (United Kingdom) in your phone’s text-to-speech settings."

        suspend fun start(context: Context, speed: Float): PhoneTalker {
            val started = CompletableDeferred<Int>()
            val tts = TextToSpeech(context) { started.complete(it) }
            try {
                val status = withTimeoutOrNull(START_LIMIT_MS) { started.await() }
                if (status != TextToSpeech.SUCCESS) throw PartFailure(NO_ENGINE)
                val voices = tts.voices.orEmpty().associateBy(::describe)
                val description = chooseVoice(voices.keys) ?: throw PartFailure(NO_VOICE)
                val voice = voices.getValue(description)
                val engine = AndroidSpeech(tts, File(context.cacheDir, "speech/piece.wav"))
                if (tts.setVoice(voice) != TextToSpeech.SUCCESS || !engine.listening) throw PartFailure(NO_ENGINE)
                tts.setSpeechRate(speed)
                return PhoneTalker(tts, voice, engine, description, speed)
            } catch (error: Throwable) {
                tts.shutdown()
                throw error
            }
        }

        private fun describe(voice: Voice) = PhoneVoice(
            name = voice.name,
            language = voice.locale.language,
            country = voice.locale.country,
            quality = voice.quality,
            needsNetwork = voice.isNetworkConnectionRequired,
            installed = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features.orEmpty(),
        )
    }
}
