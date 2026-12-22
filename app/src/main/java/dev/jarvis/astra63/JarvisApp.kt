package dev.jarvis.astra63

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import dev.jarvis.astra63.actions.JarvisAlerts
import dev.jarvis.astra63.chat.HistoryFile
import dev.jarvis.astra63.chat.LiteRtBrain
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Assistant
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.memory.MeaningModel
import dev.jarvis.astra63.core.speaking.BritishSpeaker
import dev.jarvis.astra63.core.speaking.BritishVoiceModel
import dev.jarvis.astra63.hearing.SherpaEars
import dev.jarvis.astra63.knowledge.AndroidKnowledge
import dev.jarvis.astra63.memory.GemmaEmbedder
import dev.jarvis.astra63.memory.openMemory
import dev.jarvis.astra63.speaking.JarvisVoice
import dev.jarvis.astra63.speaking.VoiceChoice
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class JarvisApp : Application() {
    /** One set of parts for the whole process, because only one model fits in memory at a time. */
    internal val parts get() = made.value
    private val made = lazy { Parts(this) }
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // The British voice has a process of its own, which has none of these parts.
        if (level >= TRIM_MEMORY_BACKGROUND && made.isInitialized()) background.launch { parts.restMeaning() }
    }
}

internal class Parts(private val app: Application) {
    val downloads = JarvisModels.associate { it.id to ModelDownload(File(app.noBackupFilesDir, "models"), it.file) }
    val history = HistoryFile(File(app.noBackupFilesDir, "chat/history.json"))
    val brain = LiteRtBrain(app)
    val settings: SharedPreferences = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val voiceDownload = ModelDownload(File(app.noBackupFilesDir, "models"), BritishVoiceModel)
    val voice = JarvisVoice(app, settings) {
        VoiceChoice(settings.getFloat(SPEED, DEFAULT_SPEED), voiceDownload.installed(), BritishSpeaker.named(settings.getString(SPEAKER, null)))
    }
    val knowledge = AndroidKnowledge(app)
    val memory = openMemory(app, history::forget)
    val meaningDownload = ModelDownload(File(app.noBackupFilesDir, "models"), MeaningModel)
    private var meaning: GemmaEmbedder? = null
    val hearing = HearingModels(File(app.noBackupFilesDir, "hearing"))
    private var ears: SherpaEars? = null

    /** The loaded speech recognition, or null until its files are downloaded. */
    @Synchronized fun ears(): SherpaEars? = ears ?: hearing.installed()?.let { SherpaEars(app, it) }.also { ears = it }

    @Synchronized fun closeEars() {
        ears?.close()
        ears = null
    }

    /**
     * Turns on search by meaning if its model is downloaded, and reads any memories it has not seen.
     * Throws [PartFailure] if the model can't start.
     */
    suspend fun startMeaning() {
        val file = withContext(Dispatchers.IO) { meaningDownload.installed() } ?: return
        val embedder = synchronized(this) {
            meaning ?: GemmaEmbedder(file, File(app.cacheDir, "meaning")).also { meaning = it }
        }
        try {
            embedder.embed("Hello", isQuestion = false)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw PartFailure("This phone couldn’t start better memory search. Jarvis still searches your memories by their words.")
        }
        memory.embedder = embedder
        memory.catchUp()
    }

    /** Frees the meaning model's memory. It loads again when next needed. */
    suspend fun restMeaning() = withContext(Dispatchers.IO) { synchronized(this@Parts) { meaning }?.close() }

    suspend fun removeMeaning() {
        memory.embedder = null
        restMeaning()
        synchronized(this) { meaning = null }
        meaningDownload.delete()
    }

    val assistant = Assistant(
        brain = brain,
        voice = voice,
        memory = memory,
        actions = JarvisAlerts.actions(app),
        knowledge = knowledge,
        today = { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK)) },
    )

    companion object {
        const val SPEED = "voice_speed"
        const val SPEAKER = "voice_speaker"

        /** The owner found the phone's own speed too slow. */
        const val DEFAULT_SPEED = 1.15f
    }
}
