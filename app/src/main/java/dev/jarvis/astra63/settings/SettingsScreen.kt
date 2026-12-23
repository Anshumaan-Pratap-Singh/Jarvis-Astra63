package dev.jarvis.astra63.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.actions.ActionSetup
import dev.jarvis.astra63.actions.SetupNeed
import dev.jarvis.astra63.actions.XiaomiStep
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.hearing.SecondHearingModels
import dev.jarvis.astra63.core.hearing.WorldHearingModels
import dev.jarvis.astra63.core.knowledge.PackOffer
import dev.jarvis.astra63.core.memory.MeaningModel
import dev.jarvis.astra63.core.speaking.Speaker
import dev.jarvis.astra63.core.speaking.VoiceModels
import dev.jarvis.astra63.look.Ask
import dev.jarvis.astra63.look.Block
import dev.jarvis.astra63.look.Glyph
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Part
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.RoundButton
import dev.jarvis.astra63.look.RoundLook
import dev.jarvis.astra63.look.ScrollingPage
import dev.jarvis.astra63.look.TurnedOver
import dev.jarvis.astra63.look.Unfolding
import dev.jarvis.astra63.look.lastOf
import java.time.LocalDate

/** What the owner can do in the settings. */
internal class SettingsCalls(
    val back: () -> Unit = {},
    val openMemories: () -> Unit = {},
    val cancel: () -> Unit = {},
    val installHearing: () -> Unit = {},
    val removeHearing: () -> Unit = {},
    val installSharpHearing: () -> Unit = {},
    val removeSharpHearing: () -> Unit = {},
    val installWorldHearing: () -> Unit = {},
    val removeWorldHearing: () -> Unit = {},
    val setSilence: (Int) -> Unit = {},
    val setOverhears: (Boolean) -> Unit = {},
    val setSpeed: (Float) -> Unit = {},
    val setSpeaker: (Speaker) -> Unit = {},
    val setOwnVoices: (Boolean) -> Unit = {},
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
    val restoreBackup: (password: String) -> Unit = {},
    val quick: QuickCalls = QuickCalls(),
    val mail: MailCalls = MailCalls(),
    val sharing: SharingCalls = SharingCalls(),
    val allow: (SetupNeed) -> Unit = {},
    val open: (XiaomiStep) -> Unit = {},
)

/** What Android still has to allow before alarms can be relied on. */
internal class AlarmNeeds(val missing: List<SetupNeed> = emptyList(), val xiaomi: List<XiaomiStep> = emptyList())

/** Things in the settings that take a while to get back once they are gone. */
internal enum class Removal(val title: String, val text: String, val button: String = "Remove") {
    Hearing("Remove speech recognition?", "You’ll need to download it again before you can talk to Jarvis."),
    SharpHearing("Remove sharper hearing?", "Jarvis will still listen, and will mishear you more often."),
    WorldHearing("Remove the other languages?", "Jarvis will only hear English. You can still type in other languages."),
    Voices("Remove the extra voices?", "Jarvis will use your phone’s own voice until you download them again."),
    Meaning("Remove better memory search?", "Jarvis keeps your memories and still searches them by their words."),
    Pack("Remove Wikipedia?", "You’ll need to download it again to use it without a connection."),
    Learned("Delete everything it learned?", "Every page that Jarvis saved by itself will be gone, and the topics it wanted to read about.", "Delete"),
    Sharing("Stop sharing your memory?", "The copy on the server is deleted, and every key stops working. Everything stays on this phone.", "Stop sharing"),
    Key("Remove your key?", "Web search still works without one, with a lower limit."),
}

/** Connects the settings to the phone. */
@Composable
internal fun SettingsRoute(settings: SettingsViewModel, openMemories: () -> Unit, openLearned: () -> Unit, findFastest: () -> Unit, back: () -> Unit) {
    val state by settings.state.collectAsState()
    LaunchedEffect(Unit) { settings.open() }
    val context = LocalContext.current
    val setup = remember { ActionSetup(context.applicationContext) }
    var missing by remember { mutableStateOf(setup.missing()) }
    // The owner comes back from Android's settings, so look again each time.
    LifecycleResumeEffect(Unit) {
        missing = setup.missing()
        onPauseOrDispose {}
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (!granted) setup.open(SetupNeed.Notifications)
        missing = setup.missing()
    }
    // Kept in memory only while the owner chooses a file. If Android closes the app meanwhile, nothing is saved at all.
    var password by remember { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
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
    val calls = SettingsCalls(
        back, openMemories, settings::cancel, settings::installHearing, settings::removeHearing,
        settings::installSharpHearing, settings::removeSharpHearing, settings::installWorldHearing, settings::removeWorldHearing,
        settings::setSilence, settings::setOverhears,
        settings::setSpeed, settings::setSpeaker, settings::setOwnVoices, settings::setDrawsOn, settings::setThinksOn, settings::setDetail, findFastest, settings::tryVoice, settings::installVoices, settings::removeVoices,
        settings::installMeaning, settings::removeMeaning, settings::findPacks, settings::install, settings::removePack,
        settings::setWebSearch, settings::saveKey, settings::removeKey,
        settings::setLearning, settings::setLearningLimit, settings::learnNow, openLearned, settings::removeLearned,
        saveBackup = {
            password = it
            save.launch("jarvis-backup-${LocalDate.now()}.jarvis")
        },
        restoreBackup = {
            password = it
            restore.launch(arrayOf("*/*"))
        },
        quick = quick,
        mail = mail,
        sharing = sharing,
        allow = { need ->
            if (need == SetupNeed.Notifications && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ask.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                setup.open(need)
            }
        },
        open = { setup.open(it) },
    )
    SettingsScreen(state, AlarmNeeds(missing, setup.xiaomiSteps), calls)
}

/** @param opened The part that is open at first. */
@Composable
internal fun SettingsScreen(state: SettingsState, alarms: AlarmNeeds, calls: SettingsCalls, opened: SettingsPart? = null) {
    var open by rememberSaveable { mutableStateOf(opened) }
    var removing by remember { mutableStateOf<Removal?>(null) }
    // Something said before the owner came here is old news.
    var read by remember { mutableStateOf(state.message.takeIf { !state.busy }) }
    val message = state.message.takeIf { it != read || state.busy }
    // The rows are where the owner left them.
    val scroll = rememberScrollState()

    Box(Modifier.fillMaxSize().background(Look.ground)) {
        Box(if (removing == null) Modifier else Modifier.clearAndSetSemantics {}) {
            Unfolding(open, canLeave = removing == null, { open = null }) { part ->
                ScrollingPage(
                    part?.title ?: "Settings", { if (part == null) calls.back() else open = null },
                    scroll = if (part == null) scroll else rememberScrollState(), modifier = if (part == null) Modifier else Modifier.unfolds(part),
                ) {
                    if (part == null) Overview(state, alarms, { it: SettingsPart -> Modifier.unfolds(it) }) { open = it }
                    else Opened(part, state, alarms, calls) { removing = it }
                    // Room to scroll the last things out from under the message.
                    if (message != null) Spacer(Modifier.height(96.dp))
                }
            }
        }
        Message(message, state.percent(), state.busy) { read = state.message }
        val shown = lastOf(removing)
        Ask(removing != null, shown?.title.orEmpty(), shown?.text.orEmpty(), shown?.button.orEmpty(), { removing = null }) {
            when (shown) {
                Removal.Hearing -> calls.removeHearing()
                Removal.SharpHearing -> calls.removeSharpHearing()
                Removal.WorldHearing -> calls.removeWorldHearing()
                Removal.Voices -> calls.removeVoices()
                Removal.Meaning -> calls.removeMeaning()
                Removal.Pack -> calls.removePack()
                Removal.Key -> calls.removeKey()
                Removal.Learned -> calls.removeLearned()
                Removal.Sharing -> calls.sharing.stop()
                null -> Unit
            }
        }
    }
}

@Composable
private fun ColumnScope.Opened(part: SettingsPart, state: SettingsState, alarms: AlarmNeeds, calls: SettingsCalls, remove: (Removal) -> Unit) = when (part) {
    SettingsPart.Talking -> Talking(state, calls, remove)
    SettingsPart.Voice -> VoiceSettings(state, calls, remove)
    SettingsPart.Memory -> MemorySettings(state, calls, remove)
    SettingsPart.Sharing -> SharingSettings(state.sharing, state.busy, calls.sharing) { remove(Removal.Sharing) }
    SettingsPart.Wikipedia -> Wikipedia(state, calls, remove)
    SettingsPart.Web -> WebSearch(state, calls, remove)
    SettingsPart.Learning -> LearningSettings(state, calls, remove)
    SettingsPart.Email -> MailSettings(state.mail, state.busy, calls.mail)
    SettingsPart.Alarms -> AlarmSettings(alarms, calls)
    SettingsPart.Quick -> QuickOpening(calls.quick)
    SettingsPart.Speed -> SpeedSettings(state, calls)
    SettingsPart.Backup -> BackupSettings(state, calls)
    SettingsPart.Licences -> Licences()
}

/** How far the download is that keeps the rest of the page waiting. */
private fun SettingsState.percent(): Int? {
    val (done, total) = when {
        hearingBytes != null -> hearingBytes to HearingModels.totalBytes
        sharpBytes != null -> sharpBytes to SecondHearingModels.totalBytes
        worldBytes != null -> worldBytes to WorldHearingModels.totalBytes
        voiceBytes != null -> voiceBytes to VoiceModels.totalBytes
        meaningBytes != null -> meaningBytes to MeaningModel.bytes
        packBytes != null -> packBytes to (packTotal() ?: return null)
        else -> return null
    }
    return (done * 100 / total).toInt()
}

/**
 * What is going on or just happened, near the thumb wherever the page is. While something is being done, this is also
 * why the other buttons are pale. Afterwards it stays until it is closed.
 */
@Composable
private fun BoxScope.Message(text: String?, percent: Int?, busy: Boolean, close: () -> Unit) {
    val shown = lastOf(text)
    AnimatedVisibility(
        text != null, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp),
        enter = slideInVertically(tween(260, easing = Look.easeOut)) { it / 2 } + fadeIn(tween(160)),
        exit = slideOutVertically(tween(180, easing = Look.easeOut)) { it / 2 } + fadeOut(tween(120)),
    ) {
        TurnedOver {
            Row(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().background(Look.ground, RoundedCornerShape(28.dp)).padding(start = 22.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Text(
                    shown.orEmpty(), Modifier.weight(1f).padding(vertical = 10.dp).semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleMedium,
                )
                // Not part of the news, or a screen reader would read out every step.
                if (percent != null) {
                    Text("$percent%", Modifier.padding(end = 14.dp), style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"))
                }
                if (!busy) RoundButton(Glyph.Close, "Close this message", close, size = 48.dp, look = RoundLook.Bare)
            }
        }
    }
}

@Composable
private fun Need(title: String, text: String, button: String, onClick: () -> Unit) = Block {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Quiet(text)
    Pill(button, onClick, filled = false)
}

/** What the makers of the characters' sources ask for, or are owed. */
@Composable
private fun Licences() {
    Quiet("Plato is based on “Plato” by the Fitzwilliam Museum (sketchfab.com/fitzwilliammuseum), under CC BY 4.0. It was refitted, turned into dots and made to move.")
    Quiet("Brahma’s face starts from the MakeHuman model (CC0). The characters are drawn with three.js (MIT).", Modifier.padding(top = 14.dp))
}

@Composable
private fun AlarmSettings(alarms: AlarmNeeds, calls: SettingsCalls) {
    if (alarms.missing.isEmpty()) Quiet("Android allows Jarvis to ring.")
    for (need in alarms.missing) Need(need.title, need.explanation, "Allow") { calls.allow(need) }
    if (alarms.xiaomi.isNotEmpty()) Part("On Xiaomi phones") {
        Quiet("Xiaomi phones also need these. Jarvis can’t see whether they are on, so check each one.")
        for (step in alarms.xiaomi) Need(step.title, step.instruction, "Open") { calls.open(step) }
    }
}
