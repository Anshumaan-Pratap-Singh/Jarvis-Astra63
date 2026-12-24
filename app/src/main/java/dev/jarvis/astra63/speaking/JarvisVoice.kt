package dev.jarvis.astra63.speaking

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.ToneGenerator
import android.util.Log
import dev.jarvis.astra63.BuildConfig
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Voice
import dev.jarvis.astra63.core.films.Said
import dev.jarvis.astra63.core.speaking.Manner
import dev.jarvis.astra63.core.speaking.Mouth
import dev.jarvis.astra63.core.speaking.Narrator
import dev.jarvis.astra63.core.speaking.Opening
import dev.jarvis.astra63.core.speaking.Recital
import dev.jarvis.astra63.core.speaking.Rehearsal
import dev.jarvis.astra63.core.speaking.SaidBefore
import dev.jarvis.astra63.core.speaking.SpeechEngine
import dev.jarvis.astra63.core.speaking.SpeechReport
import dev.jarvis.astra63.core.speaking.Utterance
import dev.jarvis.astra63.core.speaking.VoiceFiles
import dev.jarvis.astra63.core.speaking.recite
import dev.jarvis.astra63.core.speaking.speakable
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What the owner chose: how fast to talk, who speaks, and the downloaded voices if they are here. */
internal class VoiceChoice(val speed: Float, val files: VoiceFiles?, val manner: Manner)

/**
 * Reads replies aloud with the voice that the owner chose, or with the phone's offline voice if that one can't be used.
 *
 * @param prepared Where the downloaded voices keep what they find out about this phone, and a quicker copy of themselves.
 * @param onSound Called when the first sound of a reply can be heard, and before that when that of an opening can.
 * @param onEnough Called when there is enough of a reply to begin with the first sound.
 */
internal class JarvisVoice(
    context: Context, prepared: File, private val sayings: () -> Map<String, String>, private val onSound: (Opening?) -> Unit = {},
    private val onEnough: () -> Unit = {}, private val choice: suspend (who: String?) -> VoiceChoice,
) : Voice, AutoCloseable {
    private val appContext = context.applicationContext
    private val audio = appContext.getSystemService(AudioManager::class.java)
    private val turn = Mutex()
    private val before = File(prepared, "voice")
    private val quick = File(prepared, "voice-quick.onnx")

    /** Only one engine is started at a time. */
    private val door = Mutex()
    private val loudness = MutableStateFlow(0f)

    /** Loudness from 0 to 1 while Jarvis speaks, about 25 times a second, and otherwise 0. */
    val level = loudness.asStateFlow()

    /** The shape of the mouth and the look on the face while Jarvis speaks. */
    val mouth = Mouth()

    @Volatile private var talker: Talker? = null

    /** Whether the voice in use reads other alphabets. */
    val scripts get() = talker is OwnTalker

    /** How the last reply was spoken, for the speed report in settings. It never says what was spoken. */
    @Volatile var lastReply: String? = null
        private set

    /** How long the downloaded voices took to load the last time, in milliseconds, or null before that. */
    @Volatile var loadMs: Long? = null
        private set

    /**
     * Why the downloaded voices can't be used just now, for the owner to read, or null. Jarvis tries them again a few
     * times, because a phone that was too busy for them once isn't so for good.
     */
    @Volatile var ownVoiceProblem: String? = null

    /** How often they were tried again. */
    private val retries = AtomicInteger()

    /** Ends the reply in progress with a reason. */
    @Volatile private var interrupt: ((String) -> Unit)? = null

    private val opening = AtomicReference<String?>()

    /** The next reply begins with these [words], one of the [dev.jarvis.astra63.core.speaking.OPENINGS], unless it is about to begin itself. */
    fun openWith(words: String?) = opening.set(words)

    /**
     * Starts the speech engine ahead of the first reply, because that can take a few seconds.
     * Returns the voice in use.
     */
    suspend fun prepare(): Talker = turn.withLock { connect(null) }

    // Away from the thread that draws the screen, or every busy moment there would be a pause in the speech.
    override suspend fun speak(text: Flow<String>, onSpoken: (Int) -> Unit, who: String?) = withContext(Dispatchers.Default) {
        turn.withLock { speakInTurn(text, onSpoken, who) }
    }

    /** The beginning of a reply that nobody has asked for yet, and who would say it. */
    private class Trial(val engine: Talker, val choice: VoiceChoice, val sound: Rehearsal, val work: Job) {
        fun fits(engine: Talker, choice: VoiceChoice) = this.engine === engine && this.choice.manner == choice.manner && this.choice.speed == choice.speed
    }

    private val trial = AtomicReference<Trial?>()

    /** Where that is made. */
    private val studio = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override suspend fun rehearse(text: Flow<String>) = withContext(Dispatchers.Default) {
        // Whoever still speaks needs the voice for himself.
        if (turn.isLocked) return@withContext
        val engine = connect(null) as? OwnTalker ?: return@withContext
        engine.begin()
        val sound = Rehearsal(engine, studio)
        val work = launch(start = CoroutineStart.LAZY) { sound.learn(text) }
        trial.getAndSet(Trial(engine, choice(null), sound, work))?.work?.cancel()
        if (turn.isLocked) work.cancel()
        work.join()
    }

    private suspend fun speakInTurn(text: Flow<String>, onSpoken: (Int) -> Unit, who: String?) {
        try {
            val engine = connect(who)
            val before = trial.getAndSet(null)?.also { it.work.cancel() }
            say(engine, before?.takeIf { it.fits(engine, choice(who)) }?.sound, text, onSpoken)
        } catch (error: PartFailure) {
            // These failures never contain what was said.
            Log.w("JarvisVoice", "The voice stopped", error)
            // A fresh connection next time clears an engine that stalled or was stopped by the phone.
            close()
            throw error
        }
    }

    /** Waits until nothing is being said. */
    suspend fun quiet() = turn.withLock { }

    /** Says [text] into a film instead of aloud, also while a reply is still being spoken. Null when no voice can. */
    suspend fun record(text: String): Said? = filming(null) { engine ->
        val sounds = engine.make(speakable(text)).filterIsInstance<Utterance.Sound>().toList()
        sounds.firstOrNull()?.samplesPerSecond?.let { rate ->
            Said(ShortArray(sounds.sumOf { it.samples.size }).also { all -> sounds.fold(0) { at, sound -> sound.samples.copyInto(all, at); at + sound.samples.size } }, rate)
        }
    }

    /** Says [text] as [who] would, for a film in which he can be seen, also while a reply is still being spoken. Null when no voice can. */
    suspend fun recite(who: String, text: String): Recital? = filming(who) { recite(it, text) }

    /** Lets a voice do the [work] for a film: that of [who], or the one that speaks just now. */
    private suspend fun <T> filming(who: String?, work: suspend (SpeechEngine) -> T?): T? = withContext(Dispatchers.Default) {
        val choice = choice(who)
        val files = choice.files?.takeIf { choice.manner.speaker.id != null }
        try {
            if (files != null) {
                val now = orNull { connect(null) as? OwnTalker }
                // It may be closed in the middle of this, when the reply that it is speaking fails.
                now?.let { orNull { work(it.beside(choice.manner, choice.speed)) } }?.let { return@withContext it }
                // Nobody waits for each word of a film, so a voice that is too slow for talking still does.
                orNull { OwnTalker.start(files.quick(quick), choice.manner, choice.speed, OwnTalker.BEST_STEPS, sayings, patient = true).use { work(it) } }?.let { return@withContext it }
            }
            PhoneTalker.start(appContext, choice.manner, choice.speed, sayings, scratch = "film.wav").use { work(it) }
        } catch (error: PartFailure) {
            Log.w("JarvisVoice", "The film can’t be spoken", error)
            null
        }
    }

    private suspend fun <T> orNull(work: suspend () -> T?): T? = try {
        work()
    } catch (error: PartFailure) {
        Log.w("JarvisVoice", "Not with this voice", error)
        null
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

    private suspend fun say(engine: Talker, before: Rehearsal?, text: Flow<String>, onSpoken: (Int) -> Unit) = coroutineScope {
        val lost = CompletableDeferred<PartFailure>()
        val focus = audioFocus { lost.complete(PartFailure(SOUND_IN_USE)) }
        if (audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) throw PartFailure(SOUND_IN_USE)
        if (before == null) engine.begin()
        val words = opening.getAndSet(null)?.let(engine::opening)
        interrupt = { reason -> lost.complete(PartFailure(reason)) }
        val watch = launch { throw lost.await() }
        try {
            note(engine, Narrator(before ?: engine, { rate -> PhoneSpeaker(rate, SPEECH) }, mouth = mouth, onSound = onSound, onEnough = onEnough).speak(text, onSpoken, words) { loudness.value = it })
        } finally {
            watch.cancel()
            interrupt = null
            audio.abandonAudioFocusRequest(focus)
        }
    }

    private fun note(engine: Talker, report: SpeechReport) {
        lastReply = String.format(
            Locale.UK, "%s. %d pieces, made at %.1f times the speed of speech. %d pauses: %.1f s for the voice, %.1f s for the model.",
            engine.name, report.pieces, report.pace, report.gaps, report.voiceGapMs / 1000f, report.textGapMs / 1000f,
        )
    }

    private suspend fun connect(who: String?): Talker = door.withLock { withContext(Dispatchers.IO) { reach(who) } }

    private suspend fun reach(who: String?): Talker {
        val choice = choice(who)
        val files = choice.files.takeIf { choice.manner.speaker.id != null && ownVoiceProblem == null }
        // The phone's voice keeps the character's pitch and pace, and is a man or a woman as the character is.
        val manner = choice.manner
        talker?.let { if (it is OwnTalker == (files != null) && it.use(manner, choice.speed)) return it }
        close()
        val own = files?.let { startOwnVoice(it, manner, choice.speed) }
        return (own ?: PhoneTalker.start(appContext, manner, choice.speed, sayings)).also { talker = it }
    }

    private suspend fun startOwnVoice(files: VoiceFiles, manner: Manner, speed: Float): Talker? {
        val began = System.nanoTime()
        var error: Exception? = null
        // The quicker copy first. If that can't be used, the files as they were downloaded still can.
        for (its in setOf(files.quick(quick), files)) {
            try {
                val known = SaidBefore(before, "${BuildConfig.VERSION_CODE} ${its.vectorEstimator.length()}")
                return OwnTalker.start(its, manner, speed, OwnTalker.BEST_STEPS, sayings, known).also { loadMs = (System.nanoTime() - began) / 1_000_000 }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (problem: Exception) {
                error = problem
                if (problem is TooSlow) break
            }
        }
        Log.w("JarvisVoice", "The downloaded voices didn't start", error)
        RETRY_MS.getOrNull(retries.getAndIncrement())?.let { wait ->
            studio.launch {
                delay(wait)
                retry()
            }
        }
        ownVoiceProblem = if (error is TooSlow) {
            "The downloaded voices run at only ${"%.1f".format(Locale.UK, error.pace)} times the speed of speech here, so they would stutter."
        } else {
            "The downloaded voices couldn’t start on this phone."
        }
        return null
    }

    /** Removes the quicker copy, once the voices themselves are gone. */
    fun forget() {
        quick.delete()
    }

    /** Tries the downloaded voices once more. The phone's own voice goes on until they have started. */
    private suspend fun retry() {
        val choice = choice(null)
        val files = choice.files?.takeIf { choice.manner.speaker.id != null && ownVoiceProblem != null } ?: return
        val own = startOwnVoice(files, choice.manner, choice.speed) ?: return
        turn.withLock {
            door.withLock {
                ownVoiceProblem = null
                if (talker is OwnTalker) {
                    own.close()
                } else {
                    close()
                    talker = own
                }
            }
        }
    }

    private fun audioFocus(onLost: () -> Unit) =
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(SPEECH)
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) onLost()
            }
            .build()

    private companion object {
        const val TONE_MS = 400
        const val TONE_VOLUME = 70
        const val BLUETOOTH_DELAY_MS = 300L

        /** How long Jarvis waits before the voices that didn't start are tried again. */
        val RETRY_MS = listOf(60_000L, 300_000L, 1_200_000L)

        const val SOUND_IN_USE = "Another app is using the sound. The reply is on your screen."

        val SPEECH: AudioAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }
}
