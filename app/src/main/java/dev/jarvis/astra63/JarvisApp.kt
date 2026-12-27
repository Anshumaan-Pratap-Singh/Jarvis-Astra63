package dev.jarvis.astra63

import android.app.ActivityManager
import android.app.Application
import android.app.KeyguardManager
import android.content.Context
import android.content.SharedPreferences
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import dev.jarvis.astra63.actions.JarvisAlerts
import dev.jarvis.astra63.chat.BrainState
import dev.jarvis.astra63.chat.ChatViewModel
import dev.jarvis.astra63.chat.HistoryFile
import dev.jarvis.astra63.chat.LiteRtBrain
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.backup.Snapshots
import dev.jarvis.astra63.core.chat.Assistant
import dev.jarvis.astra63.core.chat.Waited
import dev.jarvis.astra63.core.chat.WhileLocked
import dev.jarvis.astra63.core.diary.DiaryAnswers
import dev.jarvis.astra63.core.diary.InTurn
import dev.jarvis.astra63.core.diary.OwnKnowledge
import dev.jarvis.astra63.core.hearing.CallModels
import dev.jarvis.astra63.core.hearing.CheckingModels
import dev.jarvis.astra63.core.hearing.Corrections
import dev.jarvis.astra63.core.hearing.FamousNames
import dev.jarvis.astra63.core.hearing.FilterModels
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.hearing.OwnNames
import dev.jarvis.astra63.core.hearing.OwnerVoice
import dev.jarvis.astra63.core.hearing.SecondHearingModels
import dev.jarvis.astra63.core.hearing.WorldHearingModels
import dev.jarvis.astra63.core.images.ImageModels
import dev.jarvis.astra63.core.looks.Looks
import dev.jarvis.astra63.core.mail.Gmail
import dev.jarvis.astra63.core.mail.MailAnswers
import dev.jarvis.astra63.core.mail.Mailbox
import dev.jarvis.astra63.core.memory.AskedOnce
import dev.jarvis.astra63.core.memory.MeaningModel
import dev.jarvis.astra63.core.notes.LetterModels
import dev.jarvis.astra63.core.memory.Personal
import dev.jarvis.astra63.core.notes.LinkedNotes
import dev.jarvis.astra63.core.notes.Organiser
import dev.jarvis.astra63.core.notes.asks
import dev.jarvis.astra63.core.notes.Seen
import dev.jarvis.astra63.core.notes.TaskBells
import dev.jarvis.astra63.core.notes.Templates
import dev.jarvis.astra63.core.sharing.Sharing
import dev.jarvis.astra63.core.speaking.ChosenVoice
import dev.jarvis.astra63.core.speaking.Sayings
import dev.jarvis.astra63.core.speaking.VoiceModels
import dev.jarvis.astra63.core.visual.Paintings
import dev.jarvis.astra63.core.visual.madeIn
import dev.jarvis.astra63.diary.PhoneDiary
import dev.jarvis.astra63.films.PhoneCinema
import dev.jarvis.astra63.films.PhoneFilmer
import dev.jarvis.astra63.hearing.CallSettings
import dev.jarvis.astra63.hearing.SecondEarsFiles
import dev.jarvis.astra63.hearing.SherpaEars
import dev.jarvis.astra63.images.ImageStore
import dev.jarvis.astra63.images.MAKES_IMAGES
import dev.jarvis.astra63.images.PhonePainter
import dev.jarvis.astra63.images.Resting
import dev.jarvis.astra63.knowledge.AndroidKnowledge
import dev.jarvis.astra63.knowledge.Learning
import dev.jarvis.astra63.mail.GoogleMail
import dev.jarvis.astra63.memory.GemmaEmbedder
import dev.jarvis.astra63.memory.NoteFiles
import dev.jarvis.astra63.memory.PictureWords
import dev.jarvis.astra63.memory.SeenByOthers
import dev.jarvis.astra63.memory.Tending
import dev.jarvis.astra63.memory.openMemory
import dev.jarvis.astra63.memory.openNotes
import dev.jarvis.astra63.opening.offerShortcuts
import dev.jarvis.astra63.pc.YourPc
import dev.jarvis.astra63.settings.Backup
import dev.jarvis.astra63.settings.CloudCopy
import dev.jarvis.astra63.settings.LockedSharing
import dev.jarvis.astra63.settings.SettingsViewModel
import dev.jarvis.astra63.speaking.JarvisVoice
import dev.jarvis.astra63.speaking.VoiceChoice
import java.io.File
import java.net.HttpURLConnection
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

class JarvisApp : Application(), ViewModelStoreOwner {
    /** One set of parts for the whole process, because only one model fits in memory at a time. */
    internal val parts get() = made.value
    private val made = lazy { Parts(this) }

    /** These outlive the screen, so that closing Jarvis doesn't stop what they download. */
    override val viewModelStore = ViewModelStore()
    internal val setup by lazy { ViewModelProvider(this, AndroidViewModelFactory.getInstance(this))[SetupViewModel::class.java] }
    internal val settings by lazy { ViewModelProvider(this, AndroidViewModelFactory.getInstance(this))[SettingsViewModel::class.java] }
    internal val downloads by lazy { Downloads(this) }

    /** Whoever calls Jarvis by name goes on with the same conversation, whether or not it is on the screen. */
    internal val chat by lazy { ViewModelProvider(this, AndroidViewModelFactory.getInstance(this))[ChatViewModel::class.java] }

    internal val tending by lazy { Tending(this) }

    private val seen = MutableStateFlow(false)

    /** Whether the owner can see Jarvis. */
    internal val onScreen = seen.asStateFlow()
    internal var visible
        get() = seen.value
        set(value) {
            seen.value = value
            if (value) tending.appear() else tending.disappear()
            nearPc(value)
        }

    /** Whether Jarvis is needed now, so that the owner's PC should be within reach. */
    internal fun nearPc(needed: Boolean) = if (needed) parts.pc.appear(background) else parts.pc.disappear(background)

    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        Falls.watch(this)
        background.launch { offerShortcuts(this@JarvisApp) }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_BACKGROUND && made.isInitialized()) background.launch { parts.restMeaning() }
    }
}

internal class Parts(private val app: Application) {
    val downloads = JarvisModels.associate { it.id to ModelDownload(File(app.noBackupFilesDir, "models"), it.file) }
    val images = ImageStore(File(app.noBackupFilesDir, "images"))
    val history = HistoryFile(File(app.noBackupFilesDir, "chat/history.json")) { left -> images.keepOnly(left.mapNotNullTo(HashSet()) { madeIn(it.picture) }) }
    val prepared = prepared(app)
    val brain = LiteRtBrain(
        prepared,
    )

    /** The owner's PC, if there is one. */
    val pc = YourPc(app) { sharing }

    /** The language model of the PC while it is there, and otherwise the one that is loaded here. */
    private val mind = pc.side.brain(brain)
    val settings: SharedPreferences = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** The graphics chip belongs to the language model again, which the owner should know, because the setting has changed. */
    val gaveBackChip = giveBackChip(settings)
    val voices = VoiceModels(File(app.noBackupFilesDir, "voices"))

    /** How the owner wants words to be said. */
    val sayings = Sayings(settings.getString(SAYINGS, null).orEmpty(), { settings.edit().putString(SAYINGS, it).apply() }) { voice.scripts }

    /** The words that Jarvis misheard and the owner put right. */
    private val corrections = Corrections(settings.getString(CORRECTIONS, null).orEmpty()) { settings.edit().putString(CORRECTIONS, it).apply() }
    val voice: JarvisVoice = JarvisVoice(app, prepared, { sayings.all() }, { opening -> waited?.run { if (opening == null) said() else opened(opening) } }, { waited?.enough() }) { who ->
        VoiceChoice(settings.getFloat(SPEED, DEFAULT_SPEED), voices.installed(), manner(who))
    }

    /** The voice that the owner chose. */
    val chosen get() = ChosenVoice.named(settings.getString(VOICE, null)) ?: ChosenVoice.before(settings.getString(CHARACTER, null), !settings.getBoolean(OWN_VOICES, true), settings.getString(SPEAKER, null))

    /** How [who] speaks, who is one of the voices in a debate, or he himself. */
    fun manner(who: String? = null) = (ChosenVoice.named(who) ?: chosen).manner

    val learning = Learning(app)
    val knowledge = AndroidKnowledge(app, learning.learned)
    /** How the notes and memories were, once a month. */
    val snapshots = Snapshots(File(app.noBackupFilesDir, "snapshots"))
    val memory = openMemory(app) { forgotten ->
        try {
            snapshots.forget(forgotten)
            // Never waits for the memory, which is waiting here.
            runBlocking { learning.library.forget(forgotten) }
        } finally {
            history.forget(forgotten)
        }
        (app as? JarvisApp)?.tending?.forgot()
    }
    val personal = Personal(mind, memory)

    /** How each character looks, which the owner can change by asking. */
    val looks = Looks({ settings.getString("$LOOK$it", null) }, { name, look -> settings.edit().putString("$LOOK$name", look).apply() })
    val notes: LinkedNotes = openNotes(app, { memory.search("", MOST_FACTS) }, memory::places).also {
        it.asks(mind, memory) { brain.state.value is BrainState.Ready }
        it.sortsHere = true
    }
    val noteFiles = NoteFiles(app, snapshots)
    val seen = Seen(File(app.noBackupFilesDir, "seen.json")).also { notes.seen = it::all }
    val templates = Templates(File(app.noBackupFilesDir, "templates.json"))
    /** The reminders for what is due in the notes. */
    val bells = TaskBells(File(app.noBackupFilesDir, "task-bells"))
    val organiser = Organiser(mind, memory, notes)

    val pictureWords = PictureWords(LetterModels(File(app.noBackupFilesDir, "letters")))

    /** Off until the owner switches it on, and does nothing until then. */
    val sharing = Sharing(notes, LockedSharing(app), memory, pictures = SeenByOthers(app, noteFiles, pictureWords))
    val backup = Backup(history, memory, notes, noteFiles, templates)

    /** What survives when Jarvis is deleted and installed again. */
    val cloud = CloudCopy(
        File(app.filesDir, CloudCopy.PLACE), File(app.noBackupFilesDir, CloudCopy.MINE), backup, noteFiles::all, noteFiles::putBack, sharing::copy, sharing::goOn,
        { listOf(memory.changes(), notes.changes(), templates.own(), sharing.copy(), noteFiles.all().map { it.name to it.lastModified() }.sortedBy { it.first }) },
    )
    val meaningDownload = ModelDownload(File(app.noBackupFilesDir, "models"), MeaningModel)
    private var meaning: GemmaEmbedder? = null
    val hearing = HearingModels(File(app.noBackupFilesDir, "hearing"))
    val secondHearing = SecondHearingModels(File(app.noBackupFilesDir, "hearing"))
    val checking = CheckingModels(File(app.noBackupFilesDir, "hearing"))
    val filter = FilterModels(File(app.noBackupFilesDir, "hearing"))

    /** What the filter knows about the owner's voice. */
    val ownerVoice = File(app.noBackupFilesDir, "owner-voice")
    val worldHearing = WorldHearingModels(File(app.noBackupFilesDir, "hearing"))
    private val imageFolders = listOf(File(app.noBackupFilesDir, "images-model"), File(prepared, "images-packed"))
    val imageModels = ImageModels(imageFolders[0])
    val painter = PhonePainter(app, imageModels, images, imageFolders[1])

    /** How much storage is taken by what makes images, and not by the images themselves. */
    fun imageFileBytes() = imageFolders.sumOf { folder -> folder.walk().filter { it.isFile }.sumOf { it.length() } }

    /** Deletes all of that. */
    fun deleteImageFiles() = imageFolders.forEach { it.deleteRecursively() }
    val filmer = PhoneFilmer(app, painter, images, voice, looks)
    val cinema = PhoneCinema(images, filmer::premieres) { voice.quiet() }
    val callModels = CallModels(File(app.noBackupFilesDir, "hearing"))
    val calls = CallSettings(settings)

    /** So that Jarvis writes the people that the owner talks about the way the owner does. */
    private val names = OwnNames({ memory.changes() to notes.changes() }, { app.getSystemService(KeyguardManager::class.java).isDeviceLocked }, corrections, famous = {
        app.assets.open(FAMOUS).bufferedReader().useLines { FamousNames(it) }
    }) {
        // What others wrote is full of names that the owner never says.
        notes.map().notes.asSequence().filter { it.file == null && !it.byJarvis }.flatMap { listOfNotNull(it.title, it.text) }
    }
    private var ears: SherpaEars? = null

    /** Frees the 295 MB of the British voice, which the four newer voices replaced in 0.4.2. */
    suspend fun removeOldVoice() = withContext(Dispatchers.IO) {
        File(app.noBackupFilesDir, "models").listFiles { file -> "kokoro" in file.name }.orEmpty().forEach { it.delete() }
    }

    /** The loaded speech recognition, or null until its files are downloaded. */
    @Synchronized fun ears(): SherpaEars? = ears ?: hearing.installed()?.let { SherpaEars(app, it, secondEars(it.detector), worldHearing.installed(), names, brain::settled) }.also { ears = it }

    /** The rest only helps a second hearing, so there is nothing without that. */
    private fun secondEars(detector: File) = secondHearing.installed()?.let { SecondEarsFiles(it, checking.installed(), filter.installed(), OwnerVoice.load(ownerVoice), detector) }

    /** How the second hearing is getting on, for the speed report. */
    @Synchronized fun secondHearing(): String? = ears?.run {
        val took = secondMs?.let { "Hearing the last sentence again took ${"%.1f".format(Locale.UK, it / 1000f)} s." }
        val filtered = filterShare?.let { "Keeping only your voice took ${"%.0f".format(Locale.UK, it * 100)}% of the time that you spoke." }
        listOfNotNull(took, filtered, secondProblem?.let { "The second hearing doesn’t work here: $it" }).joinToString(" ").ifEmpty { null }
    }

    /** How long the owner waited for the last answer to something that was said aloud, for the same report. */
    @Volatile var waited: Waited? = null

    /** How long the ears took to load, for the same report. */
    @Synchronized fun earsMs() = ears?.loadMs

    /** Whether the phone has so much memory left that what Jarvis loaded can stay for the next time. */
    val roomy: Boolean
        get() {
            val memory = ActivityManager.MemoryInfo()
            app.getSystemService(ActivityManager::class.java).getMemoryInfo(memory)
            return !memory.lowMemory && memory.availMem > memory.totalMem / 4
        }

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
            meaning ?: GemmaEmbedder(file, File(prepared, "meaning")).also { meaning = it }
        }
        try {
            embedder.embed("Hello", isQuestion = false)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            throw PartFailure("This phone couldn’t start better memory search. Saraswati still searches your memories by their words.")
        }
        val shared = AskedOnce(embedder)
        memory.embedder = shared
        notes.embedder = shared
        memory.catchUp()
        notes.catchUp()
    }

    /**
     * Loads the language model that the owner chose, for work while nobody is looking. Whether it was loaded here, or null when
     * there is none to load.
     */
    suspend fun loadBrain(): Boolean? {
        if (brain.state.value is BrainState.Ready) return false
        val id = settings.getString(MODEL, null)
        val installed = JarvisModels.mapNotNull { model -> downloads.getValue(model.id).installed()?.let { model to it } }
        val (model, file) = installed.find { it.first.id == id } ?: installed.firstOrNull() ?: return null
        brain.load(model, file, thinksOn(settings))
        return if (brain.state.value is BrainState.Ready) true else null
    }

    /** Frees the meaning model's memory. It loads again when next needed. */
    suspend fun restMeaning() = withContext(Dispatchers.IO) { synchronized(this@Parts) { meaning }?.close() }

    suspend fun removeMeaning() {
        memory.embedder = null
        notes.embedder = null
        restMeaning()
        synchronized(this) { meaning = null }
        meaningDownload.delete()
        withContext(Dispatchers.IO) { File(prepared, "meaning").deleteRecursively() }
    }

    val diary = PhoneDiary(app)
    private val ownDiary = DiaryAnswers(diary)
    val mail = GoogleMail(app, settings)
    val mailbox: Mailbox = Gmail({ mail.signedIn }, { it.openConnection() as HttpURLConnection }, mail::token)
    private val ownMail = MailAnswers(mailbox)

    val assistant = Assistant(
        brain = mind,
        voice = voice,
        memory = memory,
        actions = InTurn(ownDiary, ownMail, JarvisAlerts.actions(app)),
        knowledge = OwnKnowledge(ownMail, ownDiary, knowledge),
        notes = notes,
        sayings = sayings,
        corrections = corrections,
        today = ::today,
        looks = looks,
        painter = if (MAKES_IMAGES) painter else Resting,
        filmer = if (MAKES_IMAGES) filmer else Resting,
    )

    /** Answers whoever calls while the phone is locked. He knows nothing about the owner, so he can't give anything away. */
    val stranger = Assistant(
        brain = mind,
        voice = voice,
        actions = WhileLocked(JarvisAlerts.actions(app)),
        knowledge = knowledge,
        today = ::today,
        looks = looks,
    )

    init {
        Paintings.find = images::find
    }

    private fun today() = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK))

    companion object {
        /** Titles of the articles that Wikipedia calls vital, CC BY-SA 4.0. */
        private const val FAMOUS = "hearing/famous.txt"

        /** The id of the language model that the owner chose. */
        const val MODEL = "chat_model"
        const val SPEED = "voice_speed"

        /** The voice that the owner chose, by the name of a [ChosenVoice]. */
        const val VOICE = "voice"

        /** Until 0.4.6-preview40 there were three characters, each with a voice of its own, or one speaker for all of them. */
        private const val CHARACTER = "character"
        private const val OWN_VOICES = "voice_by_character"
        private const val SPEAKER = "voice_speaker"

        /** What draws him, and what the language model runs on, each the name of a [WorksOn]. */
        const val DRAWS_ON = "characters_on"
        const val THINKS_ON = "model_on"

        /** How much of him there is to see, in percent of his dots. */
        const val DETAIL = "characters_detail"

        /** Until 0.4.6-preview13 there was only this choice: whether the chip draws also while the language model works on it. */
        private const val CHIP_ALWAYS = "chip_draws_always"

        /** Until 0.4.6-preview25 "Find the fastest setup" could give the graphics chip to both, although thinking got far slower by it. */
        private const val CHIP_FOR_BOTH = "chip_for_both_undone"


        /** Undoes that once. Whoever chooses it again keeps it. True when there was something to undo. */
        fun giveBackChip(settings: SharedPreferences): Boolean {
            if (settings.getBoolean(CHIP_FOR_BOTH, false)) return false
            val both = drawsOn(settings) == WorksOn.Chip && thinksOn(settings) != WorksOn.Processor
            settings.edit().putBoolean(CHIP_FOR_BOTH, true).apply { if (both) putString(DRAWS_ON, WorksOn.Automatic.name) }.apply()
            return both
        }

        fun drawsOn(settings: SharedPreferences) =
            if (DRAWS_ON !in settings && settings.getBoolean(CHIP_ALWAYS, false)) WorksOn.Chip else WorksOn.named(settings.getString(DRAWS_ON, null))
        fun thinksOn(settings: SharedPreferences) = WorksOn.named(settings.getString(THINKS_ON, null))

        /** The owner found the phone's own speed too slow. */
        const val DEFAULT_SPEED = 1f
        const val SAYINGS = "sayings"
        const val CORRECTIONS = "corrections"

        /** Before the name of a character, whose look is saved under it. */
        private const val LOOK = "look_"

        /** The newest facts that notes can be linked to, and that the brain and the web show. */
        private const val MOST_FACTS = 100_000
    }
}
