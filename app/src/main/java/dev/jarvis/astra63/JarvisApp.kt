package dev.jarvis.astra63

import android.app.Application
import dev.jarvis.astra63.actions.JarvisAlerts
import dev.jarvis.astra63.chat.HistoryFile
import dev.jarvis.astra63.chat.LiteRtBrain
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.chat.Assistant
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.speaking.sentences
import dev.jarvis.astra63.hearing.SherpaEars
import dev.jarvis.astra63.knowledge.AndroidKnowledge
import dev.jarvis.astra63.speaking.JarvisVoice
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

class JarvisApp : Application() {
    /** One set of parts for the whole process, because only one model fits in memory at a time. */
    internal val parts by lazy { Parts(this) }
}

internal class Parts(private val app: Application) {
    val downloads = JarvisModels.associate { it.id to ModelDownload(File(app.noBackupFilesDir, "models"), it.file) }
    val history = HistoryFile(File(app.noBackupFilesDir, "chat/history.json"))
    val brain = LiteRtBrain(app)
    val voice = JarvisVoice(app)
    val knowledge = AndroidKnowledge(app)
    val hearing = HearingModels(File(app.noBackupFilesDir, "hearing"))
    private var ears: SherpaEars? = null

    /** The loaded speech recognition, or null until its files are downloaded. */
    @Synchronized fun ears(): SherpaEars? = ears ?: hearing.installed()?.let { SherpaEars(app, it) }.also { ears = it }

    @Synchronized fun closeEars() {
        ears?.close()
        ears = null
    }

    val assistant = Assistant(
        brain = brain,
        voice = voice,
        actions = JarvisAlerts.actions(app),
        knowledge = knowledge,
        sentences = { it.sentences() },
        today = { LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK)) },
    )
}
