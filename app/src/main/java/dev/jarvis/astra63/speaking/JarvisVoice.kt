package dev.jarvis.astra63.speaking

import android.content.Context
import android.content.SharedPreferences
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log
import dev.jarvis.astra63.BuildConfig
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Voice
import dev.jarvis.astra63.core.speaking.Choir
import dev.jarvis.astra63.core.speaking.Manner
import dev.jarvis.astra63.core.speaking.Mouth
import dev.jarvis.astra63.core.speaking.Narrator
import dev.jarvis.astra63.core.speaking.Speaker
import dev.jarvis.astra63.core.speaking.SpeechEngine
import dev.jarvis.astra63.core.speaking.SpeechReport
import dev.jarvis.astra63.core.speaking.Utterance
import dev.jarvis.astra63.core.speaking.VoiceFiles
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** A speech engine that is loaded and ready. Closing it frees its memory. */
internal interface Talker : SpeechEngine, AutoCloseable {
    val name: String

    /** Changes to these settings, or returns false if that needs another engine or this one has stopped. */
    fun use(manner: Manner, speed: Float): Boolean
}

/** What the owner chose: how fast to talk, who speaks, and the downloaded voices if they are here. */
internal class VoiceChoice(val speed: Float, val files: VoiceFiles?, val manner: Manner)

/** Reads replies aloud with the voice that the owner chose, or with the phone's offline voice if that one can't be used. */
internal class JarvisVoice(context: Context, private val settings: SharedPreferences, private val choice: suspend () -> VoiceChoice) : Voice, AutoCloseable {

    private val appContext = context.applicationContext
    private val audio = appContext.getSystemService(AudioManager::class.java)
    private val turn = Mutex()
    private val loudness = MutableStateFlow(0f)

    /** Loudness from 0 to 1 while Jarvis speaks, about 25 times a second, and otherwise 0. */
    val level = loudness.asStateFlow()

    /** The shape of the mouth and the look on the face while Jarvis speaks. */
    val mouth = Mouth()

    @Volatile private var talker: Talker? = null

    /** Whether all four of Brahma's mouths speak now. Asked for every piece, because a reply can turn into a hymn. */
    @Volatile var together: () -> Boolean = { false }

    /** How the last reply was spoken, for the speed report in settings. It never says what was spoken. */
    @Volatile var lastReply: String? = null
        private set

    /**
     * Why the downloaded voices can't be used, for the owner to read, or null. Jarvis uses the phone's voice until this
     * is cleared or a new version is installed.
     */
    var ownVoiceProblem: String?
        get() = settings.getString(PROBLEM, null)
        set(value) = settings.edit().putString(PROBLEM, value).apply()

    /** Ends the reply in progress with a reason. */
    @Volatile private var interrupt: ((String) -> Unit)? = null

    /**
     * Starts the speech engine ahead of the first reply, because that can take a few seconds.
     * Returns the voice in use.
     */
    suspend fun prepare(): Talker = turn.withLock { connect() }

    // Away from the thread that draws the screen, or every busy moment there would be a pause in the speech.
    override suspend fun speak(text: Flow<String>, onSpoken: (Int) -> Unit) = withContext(Dispatchers.Default) {
        turn.withLock { speakInTurn(text, onSpoken) }
    }

    private suspend fun speakInTurn(text: Flow<String>, onSpoken: (Int) -> Unit) {
        try {
            say(connect(), text, onSpoken)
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
        val old = talker
        talker = null
        old?.close()
    }

    private suspend fun say(engine: Talker, text: Flow<String>, onSpoken: (Int) -> Unit) = coroutineScope {
        val lost = CompletableDeferred<PartFailure>()
        val focus = audioFocus { lost.complete(PartFailure(SOUND_IN_USE)) }
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) throw PartFailure(SOUND_IN_USE)
        interrupt = { reason -> lost.complete(PartFailure(reason)) }
        val watch = launch { throw lost.await() }
        try {
            note(engine, Narrator(Together(engine), { rate -> PhoneSpeaker(rate, SPEECH) }, mouth = mouth).speak(text, onSpoken) { loudness.value = it })
        } finally {
            watch.cancel()
            interrupt = null
            audio.abandonAudioFocusRequest(focus)
        }
    }

    /** Turns one voice into four while [together] says so. */
    private inner class Together(private val engine: SpeechEngine) : SpeechEngine {
        override fun make(text: String): Flow<Utterance> = flow {
            var choir: Choir? = null
            val many = together()
            engine.make(text).collect { made ->
                if (!many || made !is Utterance.Sound) return@collect emit(made)
                val four = choir ?: Choir(made.samplesPerSecond).also { choir = it }
                emit(Utterance.Sound(four.sing(made.samples), made.samplesPerSecond))
            }
        }
    }

    private fun note(engine: Talker, report: SpeechReport) {
        lastReply = String.format(
            Locale.UK, "%s. %d pieces, made at %.1f times the speed of speech. %d pauses: %.1f s for the voice, %.1f s for the model.",
            engine.name, report.pieces, report.pace, report.gaps, report.voiceGapMs / 1000f, report.textGapMs / 1000f,
        )
        // It can be quick enough alone and still fall behind while the language model writes.
        if (engine is OwnTalker && report.voiceGapMs > MOST_GAP_MS) {
            if (engine.hurry()) settings.edit().putInt(STEPS, engine.steps).apply()
            else ownVoiceProblem = "The downloaded voices couldn’t keep up while a model was writing, so Jarvis uses your phone’s own voice."
        }
    }

    private suspend fun connect(): Talker = withContext(Dispatchers.IO) {
        val choice = choice()
        val files = choice.files.takeIf { choice.manner.speaker.id != null && ownVoiceProblem == null }
        // The phone's voice keeps the character's pitch and pace.
        val manner = if (files == null) choice.manner.copy(speaker = Speaker.Jarvis) else choice.manner
        talker?.let { if (it.use(manner, choice.speed)) return@withContext it }
        close()
        val own = files?.let { startOwnVoice(it, manner, choice.speed) }
        (own ?: PhoneTalker.start(appContext, manner, choice.speed)).also { talker = it }
    }

    private suspend fun startOwnVoice(files: VoiceFiles, manner: Manner, speed: Float): Talker? {
        val error = try {
            return OwnTalker.start(files, manner, speed, settings.getInt(STEPS, OwnTalker.BEST_STEPS))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            error
        }
        Log.w("JarvisVoice", "The downloaded voices didn't start", error)
        ownVoiceProblem = if (error is TooSlow) {
            "The downloaded voices run at only ${"%.1f".format(Locale.UK, error.pace)} times the speed of speech here, so they would stutter."
        } else {
            "The downloaded voices couldn’t start on this phone."
        }
        return null
    }

    private fun audioFocus(onLost: () -> Unit) =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(SPEECH)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) onLost()
            }
            .build()

    private companion object {
        const val PROBLEM = "voice_problem_${BuildConfig.VERSION_CODE}"
        const val STEPS = "voice_steps_${BuildConfig.VERSION_CODE}"
        const val MOST_GAP_MS = 1_500
        const val TONE_MS = 400
        const val TONE_VOLUME = 70
        const val BLUETOOTH_DELAY_MS = 300L

        const val SOUND_IN_USE = "Another app is using the sound. The reply is on your screen."

        val SPEECH: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }
}
