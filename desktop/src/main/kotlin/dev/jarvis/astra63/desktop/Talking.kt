package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.HearingEvent
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.hearing.OwnNames
import dev.jarvis.astra63.core.hearing.SecondHearingModels
import dev.jarvis.astra63.core.hearing.WorldHearingModels
import dev.jarvis.astra63.core.hearing.echoes
import dev.jarvis.astra63.core.speaking.VoiceModels
import dev.jarvis.astra63.desktop.Jarvis.Companion.onPc
import dev.jarvis.astra63.droid.content.Context
import dev.jarvis.astra63.hearing.SecondEarsFiles
import dev.jarvis.astra63.hearing.SherpaEars
import dev.jarvis.astra63.look.Persona
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** What he needs for talking, each a download of its own. */
internal enum class Sense(val title: String, val about: String, val bytes: Long) {
    Voices("Voices", "One for each of the three", VoiceModels.totalBytes),
    Hearing("Hearing", "So that you can talk to me, in English", HearingModels.totalBytes),
    Sharp("Sharper hearing", "I hear each sentence a second time, and make fewer mistakes", SecondHearingModels.totalBytes),
    World("More languages", "Hindi, Spanish, French, German and more", WorldHearingModels.totalBytes),
}

internal data class TalkState(
    val here: Set<Sense> = emptySet(),
    /** What is on its way here, and how much of it has arrived. */
    val coming: Sense? = null,
    val bytes: Long = 0,
    val checking: Boolean = false,
    /** The owner wants to hear the answers. */
    val speaks: Boolean = true,
    val speed: Float = 1f,
    /** The owner has switched the microphone on. It is only open while [listening] is true. */
    val microphone: Boolean = false,
    val listening: Boolean = false,
    /** What the owner has said so far. */
    val heard: String = "",
    val problem: String? = null,
) {
    val aloud get() = speaks && problem == null && Sense.Voices in here
}

/** His voice and his ears. Everything about them happens on this PC, and no sound is ever kept. */
internal class Talking(
    folder: File, private val context: Context, private val scope: CoroutineScope, private val names: OwnNames, sayings: () -> Map<String, String>,
    private val who: () -> Persona, private val tell: (String?) -> Unit,
) {
    private val settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val voices = VoiceModels(File(folder, "voices"))
    private val hearing = HearingModels(File(folder, "hearing"))
    private val sharp = SecondHearingModels(File(folder, "hearing"))
    private val world = WorldHearingModels(File(folder, "hearing"))
    private var ears: SherpaEars? = null
    private var download: Job? = null
    private val current = MutableStateFlow(TalkState(speaks = settings.getBoolean(SPEAKS, true), speed = settings.getFloat(SPEED, 1f)))
    val state = current.asStateFlow()

    val voice = PcVoice(File(folder, "prepared"), sayings) { name ->
        voices.installed()?.let { HowToSpeak(it, (Persona.entries.find { one -> one.name == name } ?: who()).manner, current.value.speed) }
    }

    @Volatile private var microphoneLevel = 0f

    /** From 0 to 1: his voice while he speaks, and the owner's while he listens. */
    val loudness get() = maxOf(voice.level.value, microphoneLevel)
    val mouth get() = voice.mouth.now()

    init {
        scope.launch {
            look()
        }
    }

    private suspend fun look() {
        val here = withContext(Dispatchers.IO) { Sense.entries.filterTo(HashSet()) { isHere(it) } }
        current.update { it.copy(here = here) }
    }

    private fun isHere(sense: Sense) = when (sense) {
        Sense.Voices -> voices.installed() != null
        Sense.Hearing -> hearing.installed() != null
        Sense.Sharp -> sharp.installed() != null
        Sense.World -> world.installed() != null
    }

    /**
     * Loads the voice ahead of the first reply. Not while a language model loads, because that keeps the whole processor busy,
     * and the voice would seem too slow for this PC.
     */
    suspend fun prepare() {
        look()
        if (!current.value.aloud) return
        try {
            voice.prepare()
        } catch (failure: PartFailure) {
            current.update { it.copy(problem = failure.message) }
        }
    }

    // ---- Downloads ----

    fun begun(sense: Sense) = when (sense) {
        Sense.Voices -> voices.downloadedBytes()
        Sense.Hearing -> hearing.downloadedBytes()
        Sense.Sharp -> sharp.downloadedBytes()
        Sense.World -> world.downloadedBytes()
    }

    /** Fetches what the owner asked for. It goes on where it stopped the last time. */
    fun get(sense: Sense) {
        if (download?.isActive == true) return
        tell(null)
        current.update { it.copy(coming = sense, bytes = begun(sense), checking = false) }
        download = scope.launch {
            val follow: (DownloadProgress) -> Unit = { progress ->
                current.update { if (progress is DownloadProgress.Transferring) it.copy(bytes = progress.bytes, checking = false) else it.copy(checking = true) }
            }
            try {
                when (sense) {
                    Sense.Voices -> voices.download(follow)
                    Sense.Hearing -> hearing.download(follow)
                    Sense.Sharp -> sharp.download(follow)
                    Sense.World -> world.download(follow)
                }
                if (sense != Sense.Voices) closeEars()
                look()
            } catch (failure: IOException) {
                tell(failure.message.orEmpty().onPc())
            } finally {
                current.update { it.copy(coming = null) }
            }
            if (sense == Sense.Voices) prepare()
        }
    }

    fun pause() {
        download?.cancel()
    }

    fun remove(sense: Sense) {
        if (sense == Sense.Hearing) current.update { it.copy(microphone = false) }
        current.update { it.copy(here = it.here - sense) }
        scope.launch {
            try {
                if (sense == Sense.Voices) voice.close() else closeEars()
                when (sense) {
                    Sense.Voices -> {
                        voices.delete()
                        voice.forget()
                    }
                    Sense.Hearing -> hearing.delete()
                    Sense.Sharp -> sharp.delete()
                    Sense.World -> world.delete()
                }
            } catch (failure: IOException) {
                tell(failure.message.orEmpty().onPc())
            }
            look()
        }
    }

    // ---- What the owner chooses ----

    fun speak(on: Boolean) {
        settings.edit().putBoolean(SPEAKS, on).apply()
        // Another chance, because a PC that was busy once isn't too slow for good.
        voice.forgive()
        current.update { it.copy(speaks = on, problem = null) }
        scope.launch { prepare() }
    }

    fun speed(speed: Float) {
        settings.edit().putFloat(SPEED, speed).apply()
        current.update { it.copy(speed = speed) }
    }

    /** The microphone is off at every start, until the owner switches it on. */
    fun microphone(on: Boolean) = current.update { it.copy(microphone = on && Sense.Hearing in it.here) }

    // ---- Listening ----

    /**
     * Listens until this is cancelled, and hands over each thing that the owner says.
     *
     * @param lastSaid What he has just said aloud, whose end can still be in the room.
     */
    suspend fun listen(lastSaid: String, onHeard: (String) -> Unit) {
        val ears = ears() ?: return
        val began = System.nanoTime()
        try {
            ears.listen { event ->
                when (event) {
                    is HearingEvent.Level -> {
                        microphoneLevel = event.value
                        if (!current.value.listening) current.update { it.copy(listening = true) }
                    }
                    // Here he begins to think only once the owner has finished.
                    HearingEvent.SpeechStarted, is HearingEvent.Likely, HearingEvent.GoesOn -> Unit
                    is HearingEvent.Partial -> current.update { it.copy(heard = event.text) }
                    is HearingEvent.Heard -> {
                        current.update { it.copy(heard = "") }
                        val echo = System.nanoTime() - began < ECHO_NS && echoes(event.text, lastSaid)
                        if (!echo) scope.launch { onHeard(event.text) }
                    }
                }
            }
        } catch (failure: PartFailure) {
            current.update { it.copy(microphone = false) }
            tell(failure.message.orEmpty().onPc())
        } finally {
            microphoneLevel = 0f
            current.update { it.copy(listening = false, heard = "") }
        }
    }

    private suspend fun ears(): SherpaEars? = withContext(Dispatchers.IO) {
        synchronized(this@Talking) { ears ?: hearing.installed()?.let { SherpaEars(context, it, sharp.installed()?.let(::SecondEarsFiles), world.installed(), names) }.also { ears = it } }
    }

    private fun closeEars() = synchronized(this) {
        ears?.close()
        ears = null
    }

    private companion object {
        const val SPEAKS = "speak_replies"
        const val SPEED = "voice_speed"

        /** For so long after the microphone has opened, what it hears may be the end of his own reply. */
        const val ECHO_NS = 6_000_000_000L
    }
}
