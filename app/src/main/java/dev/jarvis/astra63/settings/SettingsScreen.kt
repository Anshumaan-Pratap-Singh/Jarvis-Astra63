package dev.jarvis.astra63.settings

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.actions.ActionSetup
import dev.jarvis.astra63.actions.SetupNeed
import dev.jarvis.astra63.actions.XiaomiStep
import dev.jarvis.astra63.actions.opens
import dev.jarvis.astra63.chat.ChatState
import dev.jarvis.astra63.chat.cameraFile
import dev.jarvis.astra63.chat.key
import dev.jarvis.astra63.chat.now
import dev.jarvis.astra63.core.backup.Snapshot
import dev.jarvis.astra63.core.hearing.Callee
import dev.jarvis.astra63.core.knowledge.PackOffer
import dev.jarvis.astra63.core.learning.Learned
import dev.jarvis.astra63.core.sharing.Sharing
import dev.jarvis.astra63.core.speaking.ChosenVoice
import dev.jarvis.astra63.hearing.CallChoices
import dev.jarvis.astra63.hearing.CallService
import dev.jarvis.astra63.look.Ask
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.Living
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.News
import dev.jarvis.astra63.look.Opening
import dev.jarvis.astra63.look.Page
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.ProgressPlate
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Sentence
import dev.jarvis.astra63.look.asWords
import dev.jarvis.astra63.look.edges
import dev.jarvis.astra63.look.lastOf
import dev.jarvis.astra63.look.rises
import kotlinx.coroutines.launch

/** What they can do about hearing that is even more careful. */
internal class CarefulCalls(
    val installChecking: () -> Unit = {},
    val removeChecking: () -> Unit = {},
    val installFilter: () -> Unit = {},
    val removeFilter: () -> Unit = {},
    val learnVoice: () -> Unit = {},
)

/** What the owner can do in the settings. */
internal class SettingsCalls(
    val back: () -> Unit = {},
    val openMemories: () -> Unit = {},
    val cancel: () -> Unit = {},
    val installHearing: () -> Unit = {},
    val removeHearing: () -> Unit = {},
    val installSharpHearing: () -> Unit = {},
    val removeSharpHearing: () -> Unit = {},
    val careful: CarefulCalls = CarefulCalls(),
    val installWorldHearing: () -> Unit = {},
    val removeWorldHearing: () -> Unit = {},
    val installImages: () -> Unit = {},
    val removeImages: () -> Unit = {},
    val call: CallCalls = CallCalls(),
    val setSilence: (Int) -> Unit = {},
    val setOverhears: (Boolean) -> Unit = {},
    val setOpens: (Boolean) -> Unit = {},
    val setAloud: (Boolean) -> Unit = {},
    val clearChat: () -> Unit = {},
    val setSpeed: (Float) -> Unit = {},
    val choose: (ChosenVoice) -> Unit = {},
    val setDrawsOn: (WorksOn) -> Unit = {},
    val setThinksOn: (WorksOn) -> Unit = {},
    val setDetail: (Int) -> Unit = {},
    val findFastest: () -> Unit = {},
    val tryVoice: () -> Unit = {},
    val installVoices: () -> Unit = {},
    val removeVoices: () -> Unit = {},
    val installMeaning: () -> Unit = {},
    val removeMeaning: () -> Unit = {},
    val findPacks: () -> Unit = {},
    val install: (PackOffer) -> Unit = {},
    val removePack: () -> Unit = {},
    val setWebSearch: (Boolean) -> Unit = {},
    val saveKey: (String) -> Unit = {},
    val removeKey: () -> Unit = {},
    val setLearning: (Boolean) -> Unit = {},
    val setLearningLimit: (Int) -> Unit = {},
    val learnNow: () -> Unit = {},
    val openLearned: () -> Unit = {},
    val removeLearned: () -> Unit = {},
    val saveBackup: (password: String) -> Unit = {},
    val shareBackup: (password: String) -> Unit = {},
    val restoreBackup: (password: String) -> Unit = {},
    val bringBack: (Snapshot) -> Unit = {},
    val removeSnapshots: () -> Unit = {},
    val quick: QuickCalls = QuickCalls(),
    val mail: MailCalls = MailCalls(),
    val sharing: SharingCalls = SharingCalls(),
    val pc: PcCalls = PcCalls(),
    val forgetPc: () -> Unit = {},
    val allow: (SetupNeed) -> Unit = {},
    val open: (XiaomiStep) -> Unit = {},
    val openTest: () -> Unit = {},
)

/** What the owner can do about being called. [install] also switches it on. */
internal class CallCalls(
    val install: () -> Unit = {}, val change: (CallChoices) -> Unit = {}, val teach: (Callee) -> Unit = {}, val forget: () -> Unit = {}, val openAnywhere: () -> Unit = {},
)

/**
 * What Android still has to allow before alarms can be relied on.
 *
 * @property opensAnywhere Whether Jarvis may open something while another app is on the screen.
 */
internal class AlarmNeeds(val missing: List<SetupNeed> = emptyList(), val xiaomi: List<XiaomiStep> = emptyList(), val opensAnywhere: Boolean = true)

/** Things in the settings that take a while to get back once they are gone. */
internal enum class Removal(val title: String, val text: String, val button: String = "Remove") {
    Hearing("Remove speech recognition?", "You’ll need to download it again before you can talk to Saraswati."),
    SharpHearing("Remove sharper hearing?", "Saraswati will still listen, and will mishear you more often."),
    Checking("Remove the checker?", "I’ll go by the second hearing alone, and mishear you more often when it’s noisy or you’re further away."),
    Filter("Remove the filter for your voice?", "I’ll forget your voice, and may write down what a television says."),
    WorldHearing("Remove the other languages?", "Saraswati will only hear English. You can still type in other languages."),
    Images("Delete the files for making images?", "If I make images again one day, you’ll need to download them again. The images in our chat stay.", "Delete"),
    Voices("Remove the extra voices?", "Saraswati will use your phone’s own voice until you download them again."),
    Meaning("Remove better memory search?", "Saraswati keeps your memories and still searches them by their words."),
    Pack("Remove Wikipedia?", "You’ll need to download it again to use it without a connection."),
    Learned("Delete everything it learned?", "Every page that Saraswati saved by itself will be gone, and the topics it wanted to read about.", "Delete"),
    Sharing("Stop sharing your memory?", "The copy on the server is deleted, with every file that you uploaded, and every key stops working. Your memories stay on this phone, and your PC keeps what it has.", "Stop sharing"),
    Leave("Disconnect this phone?", "Your website keeps the main copy, and other AIs can still use it. This phone keeps what it has now, and changes no longer go either way.", "Disconnect"),
    Occupied("Delete what the server has?", "The memories and files there and every key for other AIs are gone for good. Then I send what is on this phone.", "Delete"),
    Pc("Forget your PC?", "Saraswati will only think on this phone. To use the PC again, you’ll need a new code from it.", "Forget"),
    Chat("Clear this chat?", "This deletes the whole conversation from your phone. You can’t undo it.", "Clear chat"),
    Snapshots("Delete the snapshots?", "What you deleted or changed in the last year can’t be brought back after this. Everything that is here now stays.", "Delete"),
    Key("Remove your key?", "Web search still works without one, with a lower limit."),
}

/** Connects the settings to the phone. */
@Composable
internal fun SettingsRoute(settings: SettingsViewModel, talk: ChatState, setAloud: (Boolean) -> Unit, clearChat: () -> Unit, openMemories: () -> Unit, openLearned: () -> Unit, findFastest: () -> Unit, openTest: () -> Unit, back: () -> Unit) {
    val state by settings.state.collectAsState()
    LaunchedEffect(Unit) { settings.open() }
    val context = LocalContext.current
    val setup = remember { ActionSetup(context.applicationContext) }
    var missing by remember { mutableStateOf(setup.missing()) }
    var opensAnywhere by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    // The owner comes back from Android's settings, so look again each time.
    LifecycleResumeEffect(Unit) {
        missing = setup.missing()
        opensAnywhere = Settings.canDrawOverlays(context)
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) setup.open(SetupNeed.Notifications)
        missing = setup.missing()
    }
    // What to do with the microphone once the owner allows it.
    var forEars by remember { mutableStateOf<(() -> Unit)?>(null) }
    val askEars = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) forEars?.invoke() else settings.tell("I can’t listen without the microphone. You can allow it in the phone’s settings, under Apps, Saraswati, Permissions.")
        forEars = null
    }
    val withEars = { then: () -> Unit ->
        if (CallService.allowed(context)) then() else {
            forEars = then
            askEars.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    // Kept in memory only while the owner chooses a file. If Android closes the app meanwhile, nothing is saved at all.
    var password by remember { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val chosen = password
        if (uri != null && chosen != null) settings.saveBackup(uri, chosen)
        password = null
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) settings.restoreBackup(uri, password.orEmpty())
        password = null
    }
    val quick = remember { quickCalls(context) }
    val google = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { settings.signedIn(it.data) }
    val mail = remember { mailCalls(context, settings) { google.launch(IntentSenderRequest.Builder(it.intentSender).build()) } }
    val sharing = remember { sharingCalls(context, settings) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) settings.pairPc() }
    val pc = remember {
        pcCalls(settings) {
            try {
                camera.launch(cameraFile(context))
            } catch (_: ActivityNotFoundException) {
                settings.tell("This phone has no camera app that I can use. Paste the code instead.")
            }
        }
    }
    val calls = SettingsCalls(
        back, openMemories, settings::cancel, settings::installHearing, settings::removeHearing,
        settings::installSharpHearing, settings::removeSharpHearing,
        CarefulCalls(settings::installChecking, settings::removeChecking, settings::installFilter, settings::removeFilter, learnVoice = { withEars(settings::learnVoice) }),
        settings::installWorldHearing, settings::removeWorldHearing, settings::installImages, settings::removeImages,
        CallCalls(
            install = { withEars(settings::installCalls) }, settings::setCalls, teach = { callee -> withEars { settings.teach(callee) } }, settings::forgetTaught,
            openAnywhere = { context.opens(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null))) },
        ),
        settings::setSilence, settings::setOverhears, settings::setOpens, setAloud, clearChat,
        settings::setSpeed, settings::choose, settings::setDrawsOn, settings::setThinksOn, settings::setDetail, findFastest, settings::tryVoice, settings::installVoices, settings::removeVoices,
        settings::installMeaning, settings::removeMeaning, settings::findPacks, settings::install, settings::removePack,
        settings::setWebSearch, settings::saveKey, settings::removeKey,
        settings::setLearning, settings::setLearningLimit, settings::learnNow, openLearned, settings::removeLearned,
        saveBackup = {
            password = it
            save.launch(backupName())
        },
        shareBackup = { password ->
            settings.shareBackup(password) { address ->
                val send = Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM, address).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                send.clipData = ClipData.newRawUri(null, address)
                context.opens(Intent.createChooser(send, null))
            }
        },
        restoreBackup = {
            password = it
            restore.launch(arrayOf("*/*"))
        },
        bringBack = settings::bringBack,
        removeSnapshots = settings::removeSnapshots,
        quick = quick,
        mail = mail,
        sharing = sharing,
        pc = pc,
        forgetPc = settings::forgetPc,
        allow = { need ->
            if (need == SetupNeed.Notifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                setup.open(need)
            }
        },
        open = { setup.open(it) },
        openTest = openTest,
    )
    SettingsScreen(state.copy(aloud = talk.speaks, exchanges = talk.entries.size), AlarmNeeds(missing, setup.xiaomiSteps, opensAnywhere), calls)
}

/**
 * The settings. Each is a bead on a string, with a sentence of his about how it is, and the owner changes the part in colour.
 * So how everything stands can be read without opening anything.
 *
 * @param opened What is open at first.
 */
@Composable
internal fun SettingsScreen(state: SettingsState, alarms: AlarmNeeds, calls: SettingsCalls, opened: Topic? = null) {
    var open by rememberSaveable { mutableStateOf(opened) }
    var removing by remember { mutableStateOf<Removal?>(null) }
    // Something said before the owner came here is old news.
    var read by remember { mutableStateOf(state.message.takeIf { !state.busy }) }
    val message = state.message.takeIf { it != read || state.busy }
    val list = rememberLazyListState()
    val topics = Topic.entries.filter { it.shows(state) }
    val rows = remember(topics) { topics.groupBy { it.about }.flatMap { (about, its) -> listOf<Any>(about) + its } }
    val still = Look.still
    LaunchedEffect(open) {
        // What has just been opened goes up, so that there is room for it below.
        val at = rows.indexOf(open ?: return@LaunchedEffect)
        if (at >= 0) if (still || open == opened) list.scrollToItem(at) else list.animateScrollToItem(at)
    }
    BackHandler(open != null && removing == null) { open = null }

    Page(
        "Settings", Living.Settings.key, { if (open != null) open = null else calls.back() }, covered = removing != null,
        above = {
            // What is open already shows how far its own download is.
            val shown = open?.let(state::downloading) != null
            Message(message.takeUnless { shown }, state.percent(), state.busy) { read = state.message }
        },
        over = {
            val shown = lastOf(removing)
            Ask(removing != null, shown?.title.orEmpty(), shown?.text.orEmpty(), shown?.button.orEmpty(), { removing = null }) {
                when (shown) {
                    Removal.Hearing -> calls.removeHearing()
                    Removal.SharpHearing -> calls.removeSharpHearing()
                    Removal.Checking -> calls.careful.removeChecking()
                    Removal.Filter -> calls.careful.removeFilter()
                    Removal.WorldHearing -> calls.removeWorldHearing()
                    Removal.Images -> calls.removeImages()
                    Removal.Voices -> calls.removeVoices()
                    Removal.Meaning -> calls.removeMeaning()
                    Removal.Pack -> calls.removePack()
                    Removal.Chat -> calls.clearChat()
                    Removal.Key -> calls.removeKey()
                    Removal.Snapshots -> calls.removeSnapshots()
                    Removal.Learned -> calls.removeLearned()
                    Removal.Sharing, Removal.Leave -> calls.sharing.stop()
                    Removal.Occupied -> calls.sharing.startAfresh()
                    Removal.Pc -> calls.forgetPc()
                    null -> Unit
                }
            }
        },
    ) {
        LazyColumn(
            Modifier.fillMaxSize().edges({ list.canScrollBackward }, { list.canScrollForward }), list, PaddingValues(start = Look.rim, end = Look.rim, bottom = 40.dp),
        ) {
            itemsIndexed(rows, key = { _, row -> if (row is About) "about $row" else "$row" }) { i, row ->
                val order = (i - list.firstVisibleItemIndex).coerceIn(0, 12) + 1
                when (row) {
                    is About -> {
                        val back by animateFloatAsState(if (open != null) 0.34f else 1f, tween(260), label = "present")
                        Heading(
                            row.title, Modifier.fillMaxWidth().graphicsLayer { alpha = back }.asWords().padding(top = if (i == 0) 6.dp else 34.dp, bottom = 10.dp).rises(order),
                            MaterialTheme.typography.headlineSmall,
                        )
                    }
                    is Topic -> Sentence(
                        state.says(row, alarms), open == row, open != null && open != row, order, title = row.title, alert = row == Topic.Ringing && alarms.missing.isNotEmpty(),
                        onClick = { open = if (open == row) null else row },
                    ) { Controls(row, state, alarms, calls) { removing = it } }
                }
            }
        }
    }
}

/** How far the download is that keeps the rest of the page waiting. */
private fun SettingsState.percent(): Int? = Topic.entries.firstNotNullOfOrNull { downloading(it) }?.let { (done, total) -> (done * 100 / total).toInt() }

/**
 * What is going on or just happened, near the thumb wherever the page is. While something is being done, this is also
 * why the other plates are pale. Afterwards it stays until it is closed.
 */
@Composable
private fun Message(text: String?, percent: Int?, busy: Boolean, close: () -> Unit) {
    val shown = lastOf(text).orEmpty()
    Opening(text != null) {
        if (percent != null) ProgressPlate(shown, "$percent%", percent / 100f, Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        else ReadingPlate {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                News(shown, Modifier.weight(1f))
                if (!busy) Plate("Close", close, says = "Close this message", tall = 48.dp)
            }
        }
    }
}
