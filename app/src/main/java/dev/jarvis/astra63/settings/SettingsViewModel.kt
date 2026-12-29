package dev.jarvis.astra63.settings

import android.app.Application
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import dev.jarvis.astra63.BuildConfig
import dev.jarvis.astra63.Falls
import dev.jarvis.astra63.JarvisApp
import dev.jarvis.astra63.Parts
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.chat.ChatViewModel
import dev.jarvis.astra63.chat.forgetCameraFile
import dev.jarvis.astra63.core.DownloadFailure
import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.backup.Snapshot
import dev.jarvis.astra63.core.hearing.CallModels
import dev.jarvis.astra63.core.hearing.Callee
import dev.jarvis.astra63.core.hearing.CheckingModels
import dev.jarvis.astra63.core.hearing.FilterModels
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.hearing.SecondHearingModels
import dev.jarvis.astra63.core.hearing.WorldHearingModels
import dev.jarvis.astra63.core.hearing.ownCall
import dev.jarvis.astra63.core.images.ImageModels
import dev.jarvis.astra63.core.knowledge.PackOffer
import dev.jarvis.astra63.core.learning.Ending
import dev.jarvis.astra63.core.learning.Progress
import dev.jarvis.astra63.core.link.Pc
import dev.jarvis.astra63.core.mail.Search
import dev.jarvis.astra63.core.memory.MeaningModel
import dev.jarvis.astra63.core.sharing.Asked
import dev.jarvis.astra63.core.sharing.Guest
import dev.jarvis.astra63.core.sharing.OtherPhone
import dev.jarvis.astra63.core.speaking.ChosenVoice
import dev.jarvis.astra63.core.speaking.VoiceModels
import dev.jarvis.astra63.hearing.CallChoices
import dev.jarvis.astra63.hearing.CallService
import dev.jarvis.astra63.hearing.learnOwner
import dev.jarvis.astra63.hearing.listenOnce
import dev.jarvis.astra63.images.MAKES_IMAGES
import dev.jarvis.astra63.knowledge.Learning
import dev.jarvis.astra63.look.FrameCount
import dev.jarvis.astra63.look.Pace
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.pc.codeInPhoto
import dev.jarvis.astra63.speaking.OwnTalker
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class SettingsState(
    val pack: PackOffer? = null,
    val unfinished: PackOffer? = null,
    val offers: List<PackOffer> = emptyList(),
    /** Bytes of the pack downloaded so far, or null when nothing is downloading. */
    val packBytes: Long? = null,
    val hearing: Boolean = false,
    val hearingBytes: Long? = null,
    /** Jarvis hears every sentence a second time, with the larger model. */
    val sharpHearing: Boolean = false,
    val sharpBytes: Long? = null,
    /** Whether a second model checks the second hearing. */
    val checks: Boolean = false,
    val checkingBytes: Long? = null,
    /** Whether the filter for the owner's voice is here, and whether it knows that voice. */
    val filters: Boolean = false,
    val filterBytes: Long? = null,
    val knowsVoice: Boolean = false,
    /** How much of the owner's voice has been heard, from 0 to 1, while it is being learned. */
    val learningVoice: Float? = null,
    /** Jarvis hears Hindi and other languages too. */
    val worldHearing: Boolean = false,
    val worldBytes: Long? = null,
    /** Whether Jarvis can make images, and how much of what it needs for that is here while it downloads. */
    val images: Boolean = false,
    val imageBytes: Long? = null,

    /** How much storage the files for that take. */
    val imageFileBytes: Long = 0,
    /** How Jarvis can be called by name, whether the listener for that is here, and how long it took so far. */
    val calls: CallChoices = CallChoices(),
    val callsHere: Boolean = false,
    val callBytes: Long? = null,
    val callsOpenMs: Long = 0,
    val callsWorkMs: Long = 0,
    val meaning: Boolean = false,
    val meaningBytes: Long? = null,
    val silenceMs: Int = ChatViewModel.DEFAULT_SILENCE_MS,
    val overhears: Boolean = true,
    val opens: Boolean = true,
    val speed: Float = Parts.DEFAULT_SPEED,
    /** Describes the voice in use once it has been heard. */
    val voice: String? = null,
    /** The voice that the owner chose. */
    val chosen: ChosenVoice = ChosenVoice.Iris,
    /** What draws him, and what the language model runs on. */
    val drawsOn: WorksOn = WorksOn.Automatic,
    val thinksOn: WorksOn = WorksOn.Automatic,
    /** How much of him there is to see, in percent. */
    val detail: Int = 100,
    /** The four extra voices are downloaded. */
    val moreVoices: Boolean = false,
    val voiceBytes: Long? = null,
    /** How speech and the screen have been doing, in numbers. */
    val report: List<String> = emptyList(),
    val webSearch: Boolean = false,
    val hasKey: Boolean = false,
    /** Jarvis reads by itself at night. */
    val learning: Boolean = false,
    val learningLimit: Int = Learning.DEFAULT_LIMIT,
    val learned: Progress? = null,
    /** The owner lets Jarvis read their Gmail. */
    val mail: Boolean = false,
    val sharing: SharingState = SharingState(),
    /** The PC that Jarvis may think with. */
    val pc: Pc = Pc.None,
    /** Answers are spoken, and not only written. */
    val aloud: Boolean = true,
    /** How much of the chat this phone keeps. */
    val exchanges: Int = 0,
    /** What there was in each of the last months, newest first. */
    val snapshots: List<Snapshot> = emptyList(),
    /** When Android last took a copy for the owner's Google account. */
    val cloudTakenAtMs: Long? = null,
    val busy: Boolean = false,
    val message: String? = null,
)

/** Everything in Settings that takes time: downloads and the web search key. */
internal class SettingsViewModel(app: Application) : AndroidViewModel(app) {
    private val parts = (app as JarvisApp).parts
    private val packs = parts.knowledge.packs
    private val web = parts.knowledge.webSearch
    private val saved = parts.settings
    private val wanted = (app as JarvisApp).downloads
    private val learning = parts.learning
    private val current = MutableStateFlow(
        SettingsState(
            webSearch = web.enabled, hasKey = web.hasKey, learning = learning.on, learningLimit = learning.limit,
            speed = saved.getFloat(Parts.SPEED, Parts.DEFAULT_SPEED),
            drawsOn = Parts.drawsOn(saved),
            thinksOn = Parts.thinksOn(saved),
            detail = saved.getInt(Parts.DETAIL, 100),
            chosen = parts.chosen,
            silenceMs = saved.getInt(ChatViewModel.SILENCE, ChatViewModel.DEFAULT_SILENCE_MS),
            overhears = saved.getBoolean(ChatViewModel.OVERHEARS, true),
            opens = saved.getBoolean(ChatViewModel.OPENS, true),
            calls = parts.calls.now.value,
        )
    )
    val state = current.asStateFlow()
    private var job: Job? = null

    /** How the app last closed by accident, if it ever did. */
    private var falls: String? = null

    init {
        // Listening can be switched off outside the app as well.
        viewModelScope.launch { parts.calls.now.collect { calls -> current.update { it.copy(calls = calls) } } }
        viewModelScope.launch { parts.pc.side.state.collect { pc -> current.update { it.copy(pc = pc) } } }
    }

    fun open() {
        viewModelScope.launch { refresh() }
    }

    private suspend fun refresh() {
        val (pack, unfinished) = withContext(Dispatchers.IO) { packs.installed() to packs.unfinished() }
        val hearing = parts.hearing.installed() != null
        val sharpHearing = parts.secondHearing.installed() != null
        val worldHearing = parts.worldHearing.installed() != null
        val checks = parts.checking.installed() != null
        val filters = parts.filter.installed() != null
        val knowsVoice = withContext(Dispatchers.IO) { parts.ownerVoice.exists() }
        val images = parts.imageModels.installed() != null
        val imageFileBytes = withContext(Dispatchers.IO) { parts.imageFileBytes() }
        val meaning = parts.meaningDownload.installed() != null
        val moreVoices = parts.voices.installed() != null
        val callsHere = parts.callModels.installed() != null
        val (callsOpenMs, callsWorkMs) = parts.calls.effort
        falls = withContext(Dispatchers.IO) { Falls.describe(getApplication()) }
        val learned = learning.library.progress()
        val snapshots = withContext(Dispatchers.IO) { parts.snapshots.all() }
        withContext(Dispatchers.IO) { dropShared() }
        val cloud = withContext(Dispatchers.IO) { File(getApplication<Application>().noBackupFilesDir, CloudCopy.TAKEN).takeIf { it.exists() }?.readText()?.toLongOrNull() }
        val sharing = withContext(Dispatchers.IO) { SharingState(parts.sharing.guestAddress, parts.sharing.follows, parts.sharing.guests, asked = asked()) }
        current.update {
            it.copy(images = images, imageFileBytes = imageFileBytes, callsHere = callsHere, callsOpenMs = callsOpenMs, callsWorkMs = callsWorkMs, snapshots = snapshots, cloudTakenAtMs = cloud, sharing = sharing.copy(newKey = it.sharing.newKey, occupied = it.sharing.occupied), learned = learned, pack = pack, unfinished = unfinished, hearing = hearing, sharpHearing = sharpHearing, checks = checks, filters = filters, knowsVoice = knowsVoice, worldHearing = worldHearing, meaning = meaning, moreVoices = moreVoices, webSearch = web.enabled, hasKey = web.hasKey, mail = parts.mail.signedIn, report = report())
        }
    }

    /** The other settings still open when the memory can't be read. */
    private suspend fun asked() = try {
        parts.sharing.asked()
    } catch (_: PartFailure) {
        emptyList()
    }

    private fun report() = listOfNotNull(
        "Saraswati ${BuildConfig.VERSION_NAME}.",
        listOfNotNull(parts.brain.lastLoad, parts.voice.loadMs?.let { "The voice took ${seconds(it)} s." }, parts.earsMs()?.let { "The ears took ${seconds(it)} s." }).joinToString(" ").takeIf { it.isNotEmpty() },
        parts.voice.lastReply?.let { "Last speech: $it" } ?: "Speech: nothing spoken yet.",
        parts.voice.ownVoiceProblem,
        parts.painter.stepMs.takeIf { it.isNotEmpty() }?.let { steps -> "The last image took ${"%.0f".format(Locale.UK, steps.sum() / 1000f)} s, in steps of ${steps.joinToString { "%.1f".format(Locale.UK, it / 1000f) }} s." },
        parts.filmer.last?.let { (took, long) -> "The last film took $took s and is ${long.roundToInt()} s long." },
        parts.waited?.describe(),
        parts.secondHearing(),
        FrameCount.describe(),
        parts.brain.lastReply?.let { "Language model: $it" },
        parts.assistant.lastLook,
        Pace.describe(),
        falls,
    )

    private fun seconds(ms: Long) = "%.1f".format(Locale.UK, ms / 1000f)

    val fingerprint get() = parts.mail.fingerprint()

    /** Signs in to Gmail. [show] opens Google's own page when it wants to ask the owner first. */
    fun signIn(show: (PendingIntent) -> Unit) = work("Asking Google…") {
        val question = parts.mail.begin()
        if (question == null) lookIn() else null.also { show(question) }
    }

    fun signedIn(answer: Intent?) = work("Asking Google…") {
        parts.mail.finish(answer)
        lookIn()
    }

    /** Google lets the owner sign in before Gmail is switched on for this app, so only looking shows whether it works. */
    private suspend fun lookIn(): String {
        withContext(Dispatchers.IO) { parts.mailbox.find(Search(), 1) }
        return "Saraswati can read your emails now. Ask “any new emails?” in the chat."
    }

    fun signOut() = work("Signing out…") {
        parts.mail.leave()
        "Saraswati can’t read your emails any more. To take the permission away at Google too, open your Google account, Security, Third-party connections."
    }

    /** Gives [open] what the owner's new server needs to recognise this phone. */
    fun withPhoneCode(open: (String) -> Unit) = work("Opening Vercel…") {
        open(withContext(Dispatchers.IO) { parts.sharing.phoneCode() })
        null
    }

    fun startSharing(address: String) = work("Sending your memories and notes…") {
        current.update { it.copy(sharing = it.sharing.copy(occupied = null)) }
        try {
            withContext(Dispatchers.IO) {
                parts.cloud.comeBack()
                parts.sharing.start(address)
            }
        } catch (other: OtherPhone) {
            current.update { it.copy(sharing = it.sharing.copy(occupied = address)) }
            throw other
        }
        SHARES
    }

    /** Deletes what the server holds from another phone, which the owner has said yes to. */
    fun startAfresh() = work("Starting afresh…") {
        val address = current.value.sharing.occupied ?: return@work null
        withContext(Dispatchers.IO) { parts.sharing.start(address, afresh = true) }
        current.update { it.copy(sharing = it.sharing.copy(occupied = null)) }
        SHARES
    }

    fun stopSharing() = work(if (parts.sharing.follows) "Disconnecting…" else "Deleting the server’s copy…") {
        val follows = parts.sharing.follows
        withContext(Dispatchers.IO) { parts.sharing.stop() }
        hideKey()
        if (follows) "This phone no longer follows your website. Everything there stays, and everything here too."
        else "The server’s copy is deleted, and the keys no longer work. You can delete the server itself at Vercel."
    }

    fun letIn(name: String, mayAdd: Boolean) = work("Making a key…") {
        val key = withContext(Dispatchers.IO) { parts.sharing.allow(name, mayAdd) }
        current.update { it.copy(sharing = it.sharing.copy(newKey = NewKey(name.trim(), key))) }
        null
    }

    fun shutOut(guest: Guest) = work("Cancelling the key…") {
        withContext(Dispatchers.IO) { parts.sharing.cancel(guest) }
        "${guest.name} can’t use your memory any more."
    }

    /** Says yes or no to what another AI asks. */
    fun answer(asked: Asked, yes: Boolean) = work(if (yes) "Doing it…" else "Leaving it…") {
        withContext(Dispatchers.IO) { parts.sharing.answer(asked, yes) }
        when {
            !yes -> "I left it as it was."
            asked.request.text == null -> "I’ve forgotten it."
            else -> "I’ve corrected it."
        }
    }

    fun answer(asked: List<Asked>, yes: Boolean) = work(if (yes) "Deleting them…" else "Leaving them…") {
        var left = 0
        withContext(Dispatchers.IO) {
            for (one in asked) try {
                parts.sharing.answer(one, yes)
            } catch (_: PartFailure) {
                left++
            }
        }
        when {
            !yes -> "I kept all of them."
            left == 0 -> "I’ve deleted all ${asked.size}."
            else -> "I’ve deleted ${asked.size - left}. The other $left changed meanwhile, so I left them."
        }
    }

    fun pairPc(code: String) = work("Connecting to your PC…") {
        withContext(Dispatchers.IO) { parts.pc.side.pair(code) }
        "Connected. I think with your PC now, whenever it’s there."
    }

    /** Connects with the code in the photo that the owner has just taken, which is deleted at once. */
    fun pairPc() = work("Looking for the code…") {
        val code = withContext(Dispatchers.IO) { try { codeInPhoto(getApplication()) } finally { forgetCameraFile(getApplication()) } }
        current.update { it.copy(message = "Connecting to your PC…") }
        withContext(Dispatchers.IO) { parts.pc.side.pair(code) }
        "Connected. I think with your PC now, whenever it’s there."
    }

    fun forgetPc() = work("Forgetting your PC…") {
        withContext(Dispatchers.IO) {
            parts.pc.side.forget()
            // Without a connection the server hears of it later.
            parts.sharing.shutPcOut()
        }
        "Saraswati only thinks on this phone now. To take this phone off the PC’s list too, do it there."
    }

    fun lookForPc() = parts.pc.side.look()

    fun tell(message: String) = current.update { it.copy(message = message) }

    fun hideKey() = current.update { it.copy(sharing = it.sharing.copy(newKey = null)) }

    fun installHearing() = download("Downloading speech recognition…", HEARING, "Speech recognition") {
        current.update { it.copy(hearingBytes = parts.hearing.downloadedBytes()) }
        parts.hearing.download { progress ->
            if (progress is DownloadProgress.Transferring) {
                current.update { it.copy(hearingBytes = progress.bytes) }
                wanted.report("Speech recognition", progress.bytes, HearingModels.totalBytes)
            }
        }
        // One hearing alone makes about twice as many mistakes, so both come together. The first already works meanwhile.
        current.update { it.copy(hearing = true, hearingBytes = null) }
        downloadSharpHearing()
        "Saraswati can listen now. Tap Talk in the chat."
    }

    fun removeHearing() = work("Removing speech recognition…") {
        wanted.forget(listOf(HEARING, SHARP, CHECKING, FILTER, WORLD))
        parts.closeEars()
        parts.hearing.delete()
        parts.secondHearing.delete()
        parts.checking.delete()
        parts.filter.delete()
        parts.worldHearing.delete()
        withContext(Dispatchers.IO) { parts.ownerVoice.delete() }
        "Speech recognition removed."
    }

    fun installSharpHearing() = download("Downloading sharper hearing…", SHARP, "Sharper hearing") {
        downloadSharpHearing()
        "Saraswati now checks every sentence you say. The first one takes a few seconds longer."
    }

    private suspend fun downloadSharpHearing() {
        current.update { it.copy(sharpBytes = parts.secondHearing.downloadedBytes()) }
        parts.secondHearing.download { progress ->
            if (progress is DownloadProgress.Transferring) {
                current.update { it.copy(sharpBytes = progress.bytes) }
                wanted.report("Sharper hearing", progress.bytes, SecondHearingModels.totalBytes)
            }
        }
        // It loads with the rest the next time Jarvis listens.
        parts.closeEars()
    }

    fun removeSharpHearing() = work("Removing sharper hearing…") {
        wanted.forget(listOf(SHARP))
        parts.closeEars()
        parts.secondHearing.delete()
        "Sharper hearing removed. Saraswati can still listen."
    }

    fun installChecking() = download("Downloading the checker…", CHECKING, "The checker") {
        current.update { it.copy(checkingBytes = parts.checking.downloadedBytes()) }
        parts.checking.download { progress ->
            if (progress is DownloadProgress.Transferring) {
                current.update { it.copy(checkingBytes = progress.bytes) }
                wanted.report("The checker", progress.bytes, CheckingModels.totalBytes)
            }
        }
        parts.closeEars()
        "Saraswati checks what you said with a second model now."
    }

    fun removeChecking() = work("Removing the checker…") {
        wanted.forget(listOf(CHECKING))
        parts.closeEars()
        parts.checking.delete()
        "The checker is removed. Saraswati still hears each sentence twice."
    }

    fun installFilter() = download("Downloading the filter for your voice…", FILTER, "The filter for your voice") {
        current.update { it.copy(filterBytes = parts.filter.downloadedBytes()) }
        parts.filter.download { progress ->
            if (progress is DownloadProgress.Transferring) {
                current.update { it.copy(filterBytes = progress.bytes) }
                wanted.report("The filter for your voice", progress.bytes, FilterModels.totalBytes)
            }
        }
        parts.closeEars()
        if (current.value.knowsVoice) "Saraswati listens only to you now." else "Now read the sentence aloud, so that Saraswati knows your voice."
    }

    fun removeFilter() = work("Removing the filter for your voice…") {
        wanted.forget(listOf(FILTER))
        parts.closeEars()
        parts.filter.delete()
        withContext(Dispatchers.IO) { parts.ownerVoice.delete() }
        "The filter is removed, and so is what it knew about your voice."
    }

    /** Listens to the owner until there is enough of their voice, learns it, and forgets the sound. */
    fun learnVoice() = work("Read the sentence aloud now…") {
        val files = parts.filter.installed() ?: return@work null
        val detector = parts.hearing.installed()?.detector ?: return@work null
        parts.closeEars()
        parts.calls.teaches.value = true
        try {
            current.update { it.copy(learningVoice = 0f) }
            val voice = learnOwner(getApplication(), files, detector) { heard -> current.update { it.copy(learningVoice = heard) } }
                ?: throw PartFailure("I didn’t hear enough. Read the whole sentence aloud, close to the phone.")
            withContext(Dispatchers.IO) { voice.save(parts.ownerVoice) }
            parts.closeEars()
            "I know your voice now, and leave out what others say."
        } finally {
            parts.calls.teaches.value = false
            current.update { it.copy(learningVoice = null) }
        }
    }

    fun installWorldHearing() = download("Downloading more languages…", WORLD, "More languages") {
        current.update { it.copy(worldBytes = parts.worldHearing.downloadedBytes()) }
        parts.worldHearing.download { progress ->
            if (progress is DownloadProgress.Transferring) {
                current.update { it.copy(worldBytes = progress.bytes) }
                wanted.report("More languages", progress.bytes, WorldHearingModels.totalBytes)
            }
        }
        parts.closeEars()
        "You can speak Hindi and other languages now. Saraswati answers in the language that you use."
    }

    fun removeWorldHearing() = work("Removing the other languages…") {
        wanted.forget(listOf(WORLD))
        parts.closeEars()
        parts.worldHearing.delete()
        "Saraswati only hears English now. You can still type in other languages."
    }

    fun installImages() = download("Downloading what I need for images…", IMAGES, "Making images") {
        current.update { it.copy(imageBytes = parts.imageModels.downloadedBytes()) }
        parts.imageModels.download { progress ->
            if (progress is DownloadProgress.Transferring) {
                current.update { it.copy(imageBytes = progress.bytes) }
                wanted.report("Making images", progress.bytes, ImageModels.totalBytes)
            }
        }
        "I can make images now. Ask me for an image of anything you like."
    }

    fun removeImages() = work("Removing what makes images…") {
        wanted.forget(listOf(IMAGES))
        parts.imageModels.delete()
        parts.painter.forget()
        withContext(Dispatchers.IO) { parts.deleteImageFiles() }
        "The files are gone. The images in our chat are still there."
    }

    /** Downloads the listener for his name if it isn't here yet, and begins to listen. */
    fun installCalls() = if (parts.callModels.installed() != null) setCalls(parts.calls.now.value.copy(on = true)) else download("Learning my name…", CALLS, "The listener for its name") {
        current.update { it.copy(callBytes = parts.callModels.downloadedBytes()) }
        parts.callModels.download { progress ->
            if (progress is DownloadProgress.Transferring) {
                current.update { it.copy(callBytes = progress.bytes) }
                wanted.report("The listener for its name", progress.bytes, CallModels.totalBytes)
            }
        }
        setCalls(parts.calls.now.value.copy(on = true))
        "You can call me now. Say “Hey ${Persona.NAME}”, and then what you want."
    }

    fun setCalls(calls: CallChoices) {
        if (calls.on && !parts.calls.now.value.on) parts.calls.forgetEffort()
        parts.calls.change(calls)
        if (calls.on) CallService.start(getApplication())
    }

    /** Listens once to how the owner says a call, and knows it from then on. */
    fun teach(callee: Callee) = work("Say “${callee.call}” now…") {
        val files = parts.callModels.installed() ?: return@work null
        parts.calls.teaches.value = true
        try {
            val said = ownCall(listenOnce(getApplication(), files)) ?: throw PartFailure("I didn’t catch that. Say only “${callee.call}”, a little louder.")
            val calls = parts.calls.now.value
            val ways = (listOf(said) + calls.own[callee].orEmpty()).distinct().take(MOST_WAYS)
            setCalls(calls.copy(own = calls.own + (callee to ways)))
            if (ways.size < ENOUGH_WAYS) "Got it. Say it once or twice more, because nobody says it the same way each time." else "Got it. I know how you say “${callee.call}” now."
        } finally {
            parts.calls.teaches.value = false
        }
    }

    fun forgetTaught() = setCalls(parts.calls.now.value.copy(own = emptyMap()))

    fun installMeaning() = download("Downloading better memory search…", MEANING, "Better memory search") {
        current.update { it.copy(meaningBytes = parts.meaningDownload.downloadedBytes()) }
        parts.meaningDownload.fetch { progress ->
            if (progress is DownloadProgress.Transferring) {
                current.update { it.copy(meaningBytes = progress.bytes) }
                wanted.report("Better memory search", progress.bytes, MeaningModel.bytes)
            }
        }
        current.update { it.copy(meaningBytes = null, message = "Reading your memories…") }
        parts.startMeaning()
        "Better memory search is on."
    }

    fun removeMeaning() = work("Removing better memory search…") {
        wanted.forget(listOf(MEANING))
        parts.removeMeaning()
        "Better memory search removed. Saraswati still searches your memories by their words."
    }

    fun setSpeed(speed: Float) {
        saved.edit().putFloat(Parts.SPEED, speed).apply()
        current.update { it.copy(speed = speed) }
    }

    /** Changes the voice and lets the owner hear it. */
    fun choose(voice: ChosenVoice) {
        saved.edit().putString(Parts.VOICE, voice.name).apply()
        current.update { it.copy(chosen = voice) }
        viewModelScope.launch {
            if (trying) job?.cancelAndJoin()
            tryVoice()
        }
    }

    fun setDrawsOn(place: WorksOn) {
        saved.edit().putString(Parts.DRAWS_ON, place.name).apply()
        current.update { it.copy(drawsOn = place) }
    }

    fun setThinksOn(place: WorksOn) {
        saved.edit().putString(Parts.THINKS_ON, place.name).apply()
        current.update { it.copy(thinksOn = place) }
    }

    fun setDetail(percent: Int) {
        saved.edit().putInt(Parts.DETAIL, percent).apply()
        current.update { it.copy(detail = percent) }
    }

    fun installVoices() = download("Downloading the voices…", VOICES, "The voices") {
        current.update { it.copy(voiceBytes = parts.voices.downloadedBytes()) }
        parts.voices.download { progress ->
            if (progress is DownloadProgress.Transferring) {
                current.update { it.copy(voiceBytes = progress.bytes) }
                wanted.report("The voices", progress.bytes, VoiceModels.totalBytes)
            }
        }
        "The real voices of Iris, Plato and Brahma are here now."
    }

    fun removeVoices() = work("Removing the extra voices…") {
        wanted.forget(listOf(VOICES))
        parts.voice.close()
        parts.voices.delete()
        parts.voice.forget()
        current.update { it.copy(voice = null) }
        "Saraswati now uses your phone’s own voice."
    }

    private var trying = false

    fun tryVoice() = work("Speaking…") {
        trying = true
        try {
            speakSample()
        } finally {
            trying = false
        }
        null
    }

    private suspend fun speakSample() {
        parts.voice.ownVoiceProblem = null
        val voice = parts.voice.prepare()
        val advice = when {
            voice is OwnTalker -> " It makes speech ${"%.1f".format(Locale.UK, voice.pace)} times faster than you hear it."
            else -> parts.voice.ownVoiceProblem?.let { " $it" }.orEmpty()
        }
        current.update { it.copy(voice = "Using ${voice.name}.$advice") }
        // The words arrive about as fast as a model writes them.
        parts.voice.speak(flow {
            for (word in "Hello, this is how I sound. I start speaking after the first few words, and carry on while the rest is written.".split(" ")) {
                emit("$word ")
                delay(110)
            }
        })
    }

    fun setOverhears(on: Boolean) {
        saved.edit().putBoolean(ChatViewModel.OVERHEARS, on).apply()
        current.update { it.copy(overhears = on) }
    }

    fun setOpens(on: Boolean) {
        saved.edit().putBoolean(ChatViewModel.OPENS, on).apply()
        current.update { it.copy(opens = on) }
    }

    fun setSilence(ms: Int) {
        saved.edit().putInt(ChatViewModel.SILENCE, ms).apply()
        current.update { it.copy(silenceMs = ms) }
    }

    fun findPacks() = work("Asking Kiwix for the newest packs…") {
        val offers = packs.offers()
        current.update { it.copy(offers = offers) }
        null
    }

    fun install(offer: PackOffer) = download("Downloading Wikipedia…", PACK, "Wikipedia") {
        current.update { it.copy(packBytes = packs.downloadedBytes(offer)) }
        packs.install(offer) { progress ->
            when (progress) {
                is DownloadProgress.Transferring -> {
                    current.update { it.copy(packBytes = progress.bytes) }
                    wanted.report("Wikipedia", progress.bytes, offer.file.bytes)
                }
                DownloadProgress.Verifying -> current.update { it.copy(message = "Checking and indexing the pack…") }
            }
        }
        current.update { it.copy(offers = emptyList()) }
        "Wikipedia is ready to use offline."
    }

    fun removePack() = work("Removing Wikipedia…") {
        wanted.forget(listOf(PACK))
        packs.remove()
        "Wikipedia removed."
    }

    fun setWebSearch(on: Boolean) {
        web.enabled = on
        current.update { it.copy(webSearch = on) }
    }

    fun saveKey(key: String) = work("Saving your key…") {
        web.saveKey(key)
        web.enabled = true
        "Web search is on."
    }

    fun removeKey() = work("Removing your key…") {
        web.removeKey()
        "Your key is removed. Web search still works without one, with a lower limit."
    }

    /** Switches learning on, starting with what the owner has asked about in the chat so far, or off. */
    fun setLearning(on: Boolean) {
        learning.on = on
        current.update { it.copy(learning = on) }
        if (on) viewModelScope.launch {
            withContext(Dispatchers.IO) { parts.history.load() }
            for (entry in parts.history.entries.value) if (entry.usable) learning.learned.wonder(entry.request)
        }
    }

    fun setLearningLimit(gigabytes: Int) {
        learning.limit = gigabytes
        current.update { it.copy(learningLimit = gigabytes) }
    }

    /** A few pages at once, so that the owner doesn't have to wait for the night to see it work. */
    fun learnNow() = download("Looking for something to learn…", null, "pages to learn from") {
        if (!learning.mayDownload()) throw PartFailure("Connect to Wi-Fi first, so that this doesn’t use your mobile data.")
        var pages = 0
        val ending = learning.learner.learn(learning.limitBytes, FEW_PAGES) { title, count ->
            pages = count
            current.update { it.copy(message = "Read “$title”.") }
        }
        when {
            pages > 0 -> "Saraswati read $pages ${if (pages == 1) "page" else "pages"}. It carries on at night."
            ending == Ending.NoAnswer -> "None of the sites answered. Try again later."
            ending == Ending.Full -> "The space for learning is full. Choose more, or delete something."
            else -> "There is nothing new to read just now."
        }
    }

    fun removeLearned() = work("Deleting what Saraswati learned…") {
        learning.library.removeAll()
        "Everything that Saraswati learned by itself is deleted."
    }

    /** Writes the chat and memories to [uri], locked with [password] unless it is empty. */
    fun saveBackup(uri: Uri, password: String) = work("Saving your backup…") {
        withContext(Dispatchers.IO) {
            (getApplication<Application>().contentResolver.openOutputStream(uri, "wt") ?: throw PartFailure("Saraswati couldn’t write to that place. Choose another.")).use { parts.backup.write(it, password) }
        }
        if (password.isEmpty()) "Your backup is saved. It has no password, so anyone with the file can read it." else "Your backup is saved. You’ll need the password to restore it."
    }

    /** Makes the same file and hands it to [send], for another app that the owner chooses. */
    fun shareBackup(password: String, send: (Uri) -> Unit) = work("Packing your backup…") {
        val address = withContext(Dispatchers.IO) {
            val app = getApplication<Application>()
            val file = File(sharedBackups().apply { mkdirs() }, backupName())
            file.outputStream().use { parts.backup.write(it, password) }
            FileProvider.getUriForFile(app, "${app.packageName}.camera", file)
        }
        send(address)
        if (password.isEmpty()) "Your backup is ready to share. It has no password, so anyone who gets the file can read it." else "Your backup is ready to share. You’ll need the password to restore it."
    }

    private fun sharedBackups() = File(getApplication<Application>().cacheDir, "backups")

    /** Whoever got one has read it by now. */
    private fun dropShared() = sharedBackups().listFiles().orEmpty().filter { System.currentTimeMillis() - it.lastModified() > SHARED_MS }.forEach { it.delete() }

    fun restoreBackup(uri: Uri, password: String) = work("Restoring your backup…") {
        withContext(Dispatchers.IO) {
            (getApplication<Application>().contentResolver.openInputStream(uri) ?: throw PartFailure("Saraswati couldn’t open that file.")).use { parts.backup.read(it, password) }
        }
    }

    fun bringBack(snapshot: Snapshot) = work("Bringing it back…") {
        withContext(Dispatchers.IO) { parts.backup.bringBack(parts.snapshots.open(snapshot.takenAtMs) ?: throw PartFailure("That snapshot is gone.")) }
    }

    fun removeSnapshots() = work("Deleting the snapshots…") {
        withContext(Dispatchers.IO) { parts.snapshots.delete(null) }
        "The snapshots are deleted. The next one is made when Saraswati is opened again."
    }

    fun cancel() {
        job?.cancel()
    }

    /** Like [work], and carries on when Jarvis is closed. [name] is what to go on with after Android has ended Jarvis. */
    private fun download(starting: String, name: String?, title: String, task: suspend () -> String?) =
        work(starting) { wanted.during(title, setOfNotNull(name)) { task() } }

    /** Goes on with what was wanted when Android or the connection stopped the download, one after the other. */
    suspend fun carryOn() {
        val running = job
        if (running?.isActive == true) return running.join()
        for (name in NAMES) {
            if (name !in wanted.wanted) continue
            when (name) {
                HEARING -> installHearing()
                SHARP -> installSharpHearing()
                CHECKING -> installChecking()
                FILTER -> installFilter()
                WORLD -> installWorldHearing()
                MEANING -> installMeaning()
                CALLS -> installCalls()
                IMAGES -> if (MAKES_IMAGES) installImages() else wanted.forget(listOf(IMAGES))
                VOICES -> installVoices()
                PACK -> withContext(Dispatchers.IO) { packs.unfinished() }?.let(::install) ?: wanted.forget(listOf(PACK))
            }
            job?.join()
        }
    }

    /** Runs one task at a time. [task] returns what to tell the owner, or null for nothing. */
    private fun work(starting: String, task: suspend () -> String?) {
        if (current.value.busy) return
        current.update { it.copy(busy = true, message = starting) }
        job = viewModelScope.launch {
            var message: String? = null
            try {
                message = task()
            } catch (cancelled: CancellationException) {
                message = "Stopped. You can carry on later."
                throw cancelled
            } catch (failure: PartFailure) {
                message = failure.message
            } catch (failure: DownloadFailure) {
                message = failure.message
            } catch (_: FileNotFoundException) {
                message = "Saraswati couldn’t open that file. Choose another."
            } catch (_: IOException) {
                message = "The connection failed. Check it, then try again."
            } finally {
                val shown = message
                current.update { it.copy(busy = false, packBytes = null, hearingBytes = null, sharpBytes = null, checkingBytes = null, filterBytes = null, imageBytes = null, worldBytes = null, callBytes = null, meaningBytes = null, voiceBytes = null, message = shown) }
                viewModelScope.launch { refresh() }
            }
        }
    }

    private companion object {
        const val SHARES = "This phone is connected to your server. Each AI that may use your memories needs a key of its own."
        const val FEW_PAGES = 20
        const val SHARED_MS = 3_600_000L

        /** So many ways to say one call are kept. After [ENOUGH_WAYS], more hardly help. */
        const val MOST_WAYS = 6
        const val ENOUGH_WAYS = 3

        /** What the owner can want, as it is saved. */
        const val HEARING = "hearing"
        const val SHARP = "sharp"
        const val CHECKING = "checking"
        const val FILTER = "filter"
        const val WORLD = "world"
        const val IMAGES = "images"
        const val MEANING = "meaning"
        const val CALLS = "calls"
        const val VOICES = "voices"
        const val PACK = "pack"
        val NAMES = listOf(HEARING, SHARP, CHECKING, FILTER, WORLD, MEANING, CALLS, VOICES, IMAGES, PACK)
    }
}
