package dev.jarvis.astra63.speaking

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.Voice
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.language.Language
import dev.jarvis.astra63.core.language.Tongue
import dev.jarvis.astra63.core.speaking.Manner
import dev.jarvis.astra63.core.speaking.PhoneVoice
import dev.jarvis.astra63.core.speaking.SpeechEngine
import dev.jarvis.astra63.core.speaking.Utterance
import dev.jarvis.astra63.core.speaking.chooseVoice
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withTimeoutOrNull

/** A voice that is already on the phone, and never one that needs a network. */
internal class PhoneTalker private constructor(
    private val tts: TextToSpeech, private val voice: Voice, private val engine: SpeechEngine, description: PhoneVoice, private val manner: Manner, private val speed: Float,
) : Talker, SpeechEngine {
    override val name = "your phone’s own voice, ${description.name}"

    // Setting the voice again also shows whether the engine is still there.
    override fun use(manner: Manner, speed: Float) =
        manner == this.manner && speed == this.speed && (tts.setVoice(voice) == TextToSpeech.SUCCESS).also { speaking = null }

    private val tongue = Tongue()
    private var speaking: Language? = null
    private val others = HashMap<Language, Voice?>()

    override fun begin() = tongue.begin()

    /** With a voice of the phone for the language of [text], if there is one. */
    override fun make(text: String): Flow<Utterance> {
        val language = tongue.of(text)
        if (language != speaking) {
            val other = language?.let { others.getOrPut(it) { voiceFor(it) } }
            if (tts.setVoice(other ?: voice) == TextToSpeech.SUCCESS) speaking = language
        }
        return engine.make(text)
    }

    private fun voiceFor(language: Language): Voice? = tts.voices.orEmpty()
        .filter { it.locale.language == Locale.forLanguageTag(language.code).language && !it.isNetworkConnectionRequired && TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in it.features.orEmpty() }
        .maxByOrNull { it.quality }

    override fun close() = tts.shutdown()

    companion object {
        private const val START_LIMIT_MS = 10_000L
        private const val NO_ENGINE = "Your phone’s speech engine didn’t start. The reply is on your screen."
        private const val NO_VOICE = "There’s no offline English voice on your phone. Download the extra voices in " +
            "Settings, or add English (United Kingdom) in your phone’s text-to-speech settings."

        /** @param scratch The name of a file for the sound, which no other talker may use at the same time. */
        suspend fun start(context: Context, manner: Manner, speed: Float, own: () -> Map<String, String>, scratch: String = "piece.wav"): PhoneTalker {
            val started = CompletableDeferred<Int>()
            val tts = TextToSpeech(context) { started.complete(it) }
            try {
                val status = withTimeoutOrNull(START_LIMIT_MS) { started.await() }
                if (status != TextToSpeech.SUCCESS) throw PartFailure(NO_ENGINE)
                val voices = tts.voices.orEmpty().associateBy(::describe)
                val description = chooseVoice(voices.keys, manner.speaker) ?: throw PartFailure(NO_VOICE)
                val voice = voices.getValue(description)
                val engine = AndroidSpeech(tts, File(context.cacheDir, "speech/$scratch"), own)
                if (tts.setVoice(voice) != TextToSpeech.SUCCESS || !engine.listening) throw PartFailure(NO_ENGINE)
                tts.setSpeechRate(speed * manner.pace)
                tts.setPitch(manner.pitch)
                return PhoneTalker(tts, voice, engine, description, manner, speed)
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
