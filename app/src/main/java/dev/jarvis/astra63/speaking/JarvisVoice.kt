package dev.jarvis.astra63.speaking

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.speech.tts.TextToSpeech
import android.util.Log
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Voice
import dev.jarvis.astra63.core.speaking.Narrator
import dev.jarvis.astra63.core.speaking.PhoneVoice
import dev.jarvis.astra63.core.speaking.SpeechEngine
import dev.jarvis.astra63.core.speaking.chooseVoice
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import android.speech.tts.Voice as AndroidVoice

/**
 * Speaks with a voice that is already on the phone, and never with one that needs a network.
 *
 * @param speed How fast to talk, where 1 is the voice's own speed.
 */
class JarvisVoice(context: Context, private val speed: () -> Float = { 1f }) : Voice, AutoCloseable {
    private class Connection(val tts: TextToSpeech, val voice: AndroidVoice, val description: PhoneVoice, val engine: SpeechEngine)

    private val appContext = context.applicationContext
    private val audio = appContext.getSystemService(AudioManager::class.java)
    private val turn = Mutex()
    private val loudness = MutableStateFlow(0f)

    /** Loudness from 0 to 1 while Jarvis speaks, about 25 times a second, and otherwise 0. */
    val level = loudness.asStateFlow()

    @Volatile private var connection: Connection? = null

    /** Ends the reply in progress with a reason. */
    @Volatile private var interrupt: ((String) -> Unit)? = null

    /**
     * Starts the speech engine ahead of the first reply, because that can take a second or more.
     * Returns the voice in use, so that the app can suggest installing a British one.
     */
    suspend fun prepare(): PhoneVoice = turn.withLock { connect().description }

    override suspend fun speak(text: Flow<String>, onSpoken: (Int) -> Unit) = turn.withLock {
        try {
            val now = connect()
            now.tts.setSpeechRate(speed())
            say(now.engine, text, onSpoken)
        } catch (error: PartFailure) {
            // These failures never contain what was said.
            Log.w("JarvisVoice", "The voice stopped", error)
            // A fresh connection next time clears an engine that stalled or was stopped by the phone.
            close()
            throw error
        }
    }

    /** Stays silent when a call or another app holds the sound, or when Android cannot play it. */
    override suspend fun tone() {
        val focus = audioFocus {}
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return
        var tone: ToneGenerator? = null
        try {
            tone = ToneGenerator(AudioManager.STREAM_MUSIC, TONE_VOLUME)
            tone.startTone(ToneGenerator.TONE_PROP_NACK, TONE_MS)
            delay(TONE_MS + BLUETOOTH_DELAY_MS)
        } catch (error: CancellationException) {
            throw error
        } catch (_: RuntimeException) {
            // The reply is already on the screen.
        } finally {
            tone?.release()
            audio.abandonAudioFocusRequest(focus)
        }
    }

    /** Frees the speech engine and ends any reply in progress. The next reply starts the engine again. */
    override fun close() {
        interrupt?.invoke("Jarvis stopped speaking.")
        val old = connection
        connection = null
        old?.tts?.shutdown()
    }

    private suspend fun say(engine: SpeechEngine, text: Flow<String>, onSpoken: (Int) -> Unit) = coroutineScope {
        val lost = CompletableDeferred<PartFailure>()
        val focus = audioFocus { lost.complete(PartFailure(SOUND_IN_USE)) }
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) throw PartFailure(SOUND_IN_USE)
        interrupt = { reason -> lost.complete(PartFailure(reason)) }
        val watch = launch { throw lost.await() }
        try {
            Narrator(engine, { rate -> PhoneSpeaker(rate, SPEECH) }).speak(text, onSpoken) { loudness.value = it }
        } finally {
            watch.cancel()
            interrupt = null
            audio.abandonAudioFocusRequest(focus)
        }
    }

    private suspend fun connect(): Connection {
        // Setting the voice again also shows whether the engine is still there.
        connection?.let { if (it.tts.setVoice(it.voice) == TextToSpeech.SUCCESS) return it }
        close()
        return withContext(Dispatchers.IO) {
            val started = CompletableDeferred<Int>()
            val tts = TextToSpeech(appContext) { started.complete(it) }
            try {
                val status = withTimeoutOrNull(START_LIMIT_MS) { started.await() }
                if (status != TextToSpeech.SUCCESS) throw PartFailure(NO_ENGINE)
                val voices = tts.voices.orEmpty().associateBy(::describe)
                val description = chooseVoice(voices.keys) ?: throw PartFailure(NO_VOICE)
                val voice = voices.getValue(description)
                val engine = AndroidSpeech(tts, File(appContext.cacheDir, "speech/piece.wav"))
                if (tts.setVoice(voice) != TextToSpeech.SUCCESS || !engine.listening) throw PartFailure(NO_ENGINE)
                Connection(tts, voice, description, engine).also { connection = it }
            } catch (error: Throwable) {
                tts.shutdown()
                throw error
            }
        }
    }

    private fun describe(voice: AndroidVoice) = PhoneVoice(
        name = voice.name,
        language = voice.locale.language,
        country = voice.locale.country,
        quality = voice.quality,
        needsNetwork = voice.isNetworkConnectionRequired,
        installed = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in voice.features.orEmpty(),
    )

    private fun audioFocus(onLost: () -> Unit) =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(SPEECH)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) onLost()
            }
            .build()

    private companion object {
        const val START_LIMIT_MS = 10_000L
        const val TONE_MS = 400
        const val TONE_VOLUME = 70
        const val BLUETOOTH_DELAY_MS = 300L

        const val NO_ENGINE = "Your phone’s speech engine didn’t start. The reply is on your screen."
        const val NO_VOICE = "There’s no offline English voice on your phone. Add English (United Kingdom) in " +
            "your phone’s text-to-speech settings."
        const val SOUND_IN_USE = "Another app is using the sound. The reply is on your screen."

        val SPEECH: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }
}
