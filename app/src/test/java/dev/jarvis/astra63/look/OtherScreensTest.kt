package dev.jarvis.astra63.look

import android.content.res.Configuration
import android.widget.ImageView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.viewinterop.AndroidView
import dev.jarvis.astra63.ModelState
import dev.jarvis.astra63.Operation
import dev.jarvis.astra63.R
import dev.jarvis.astra63.SetupState
import dev.jarvis.astra63.actions.AlertView
import dev.jarvis.astra63.actions.SetupNeed
import dev.jarvis.astra63.actions.XiaomiStep
import dev.jarvis.astra63.core.GemmaE2B
import dev.jarvis.astra63.core.JarvisModels
import dev.jarvis.astra63.core.Lfm3
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertKind
import dev.jarvis.astra63.core.learning.LearnedPage
import dev.jarvis.astra63.core.learning.Progress
import dev.jarvis.astra63.core.sharing.Guest
import dev.jarvis.astra63.core.speaking.Speaker
import dev.jarvis.astra63.settings.AlarmNeeds
import dev.jarvis.astra63.settings.LearnedScreen
import dev.jarvis.astra63.settings.LearnedState
import dev.jarvis.astra63.settings.MemoryCalls
import dev.jarvis.astra63.settings.MemoryScreen
import dev.jarvis.astra63.settings.MemorySheet
import dev.jarvis.astra63.settings.MemoryState
import dev.jarvis.astra63.settings.MemoryView
import dev.jarvis.astra63.settings.ModelCalls
import dev.jarvis.astra63.settings.ModelsScreen
import dev.jarvis.astra63.settings.NewKey
import dev.jarvis.astra63.settings.SettingsCalls
import dev.jarvis.astra63.settings.SettingsPart
import dev.jarvis.astra63.settings.SettingsScreen
import dev.jarvis.astra63.settings.SettingsState
import dev.jarvis.astra63.settings.SharingState
import org.junit.Test
import org.robolectric.annotation.Config

private const val SMALL = "w320dp-h568dp-320dpi"
private const val WIDE = "w873dp-h393dp-440dpi"

/** Long enough to see a whole page at once. */
private const val TALL = "w393dp-h3300dp-320dpi"

class OtherScreensTest : LookTest() {
    private fun models(vararg here: Pair<Int, Long>) = JarvisModels.mapIndexed { i, model ->
        val bytes = here.find { it.first == i }?.second ?: 0
        ModelState(model, bytes == model.file.bytes, bytes)
    }

    private val first = SetupState(models(), GemmaE2B.id)
    private val some = SetupState(models(0 to GemmaE2B.file.bytes, 1 to 445_000_000L), Lfm3.id)

    @Test fun firstRun() = both("models-first") { ModelsScreen(first, ModelCalls()) }
    @Test fun downloading() = both("models-downloading") {
        ModelsScreen(some.copy(operation = Operation.Download, busyId = Lfm3.id, status = "Downloading LFM3 1.7B…"), ModelCalls())
    }
    @Test @Config(qualifiers = TALL) fun allModels() = both("models-tall", alsoDark = false) {
        ModelsScreen(some.copy(selectedId = GemmaE2B.id, status = "Ready for offline use."), ModelCalls())
    }
    @Test fun testing() = both("models-testing", alsoDark = false) {
        ModelsScreen(some.copy(selectedId = GemmaE2B.id, operation = Operation.Benchmark, busyId = GemmaE2B.id, status = "Testing Gemma 4 E2B on the GPU, run 2 of 5…"), ModelCalls())
    }
    @Test fun downloadFailed() = both("models-failed", textScale = 2f, alsoDark = false) {
        ModelsScreen(some.copy(error = "The download stopped. Check your connection, then resume."), ModelCalls())
    }

    private val settled = SettingsState(
        hearing = true, moreVoices = true, speaker = Speaker.Arthur, webSearch = true, hasKey = true, mail = true, voice = "Using Arthur, in 8 steps.",
        learning = true, learned = Progress(1_284, 96_000_000, 0),
        meaningBytes = 98_000_000, busy = true, message = "Downloading better memory search…",
    )

    private fun part(part: SettingsPart, state: SettingsState = settled, alarms: AlarmNeeds = AlarmNeeds(), name: String = part.name.lowercase(), dark: Boolean = false) =
        both("settings-$name", alsoDark = dark) { SettingsScreen(state, alarms, SettingsCalls(), part) }

    @Test fun settings() = both("settings") { SettingsScreen(settled, AlarmNeeds(), SettingsCalls()) }
    @Test @Config(qualifiers = TALL) fun wholeSettings() = both("settings-tall") { SettingsScreen(settled, AlarmNeeds(), SettingsCalls()) }
    @Test @Config(qualifiers = TALL) fun newSettings() = both("settings-new-tall", alsoDark = false) {
        SettingsScreen(SettingsState(), AlarmNeeds(SetupNeed.entries.take(2), XiaomiStep.entries), SettingsCalls())
    }

    @Test @Config(qualifiers = TALL) fun talkingPart() = part(SettingsPart.Talking, settled.copy(sharpBytes = 139_000_000, meaningBytes = null), dark = true)
    @Test fun talkingBefore() = part(SettingsPart.Talking, SettingsState(), name = "talking-before")
    @Test fun voicePart() = part(SettingsPart.Voice, settled.copy(busy = false, message = null), dark = true)
    @Test fun oneVoicePart() = part(SettingsPart.Voice, settled.copy(ownVoices = false, busy = false, message = null), name = "voice-one")
    @Test fun voiceBefore() = part(SettingsPart.Voice, SettingsState(), name = "voice-before")
    @Test fun memoryPart() = part(SettingsPart.Memory)
    @Test fun wikipediaPart() = part(SettingsPart.Wikipedia)
    @Test fun webPart() = part(SettingsPart.Web)
    @Test @Config(qualifiers = TALL) fun learningPart() = part(SettingsPart.Learning, dark = true)
    @Test @Config(qualifiers = TALL) fun emailPart() = part(SettingsPart.Email, SettingsState())
    @Test fun emailSignedIn() = part(SettingsPart.Email, name = "email-in")
    @Test @Config(qualifiers = TALL) fun alarmsPart() = part(SettingsPart.Alarms, SettingsState(), AlarmNeeds(SetupNeed.entries.take(2), XiaomiStep.entries))
    @Test fun quickPart() = part(SettingsPart.Quick, SettingsState())
    @Test fun speedPart() = part(SettingsPart.Speed, SettingsState(report = listOf("Characters: 58 pictures a second, 6.2 ms each", "Language model: graphics chip")), dark = true)
    @Test fun backupPart() = part(SettingsPart.Backup, SettingsState())
    @Test fun licencesPart() = part(SettingsPart.Licences, SettingsState())

    /** The row grows into its page and back, and can turn round on the way. */
    @Test fun aPartUnfolds() {
        shoot("unfold-0") { JarvisTheme { SettingsScreen(settled.copy(busy = false, message = null), AlarmNeeds(), SettingsCalls()) } }
        compose.onNodeWithText("Web search").performClick()
        for (i in 1..5) save("unfold-$i", 80)
        save("unfold-6", 600)
        compose.onNodeWithText("Search the web when needed").assertIsDisplayed()
        compose.onNodeWithContentDescription("Back").performClick()
        for (i in 1..3) save("unfold-back-$i", 80)
        save("unfold-back-4", 600)
        compose.onNodeWithText("Offline Wikipedia").assertIsDisplayed()
    }

    private val shared = SharingState(
        "https://jarvis-memory.vercel.app/mcp",
        listOf(Guest("a", "Claude", true, System.currentTimeMillis() - 7_200_000), Guest("b", "A reader", false)),
    )
    @Test fun sharingOff() = part(SettingsPart.Sharing, SettingsState(), name = "sharing-off", dark = true)
    @Test fun sharingOn() = part(SettingsPart.Sharing, settled.copy(sharing = shared, busy = false, message = null), name = "sharing-on", dark = true)
    @Test fun sharingKey() = part(SettingsPart.Sharing, SettingsState(sharing = shared.copy(newKey = NewKey("Claude", "made-up"))), name = "sharing-key")

    @Test fun settingsMessage() {
        var state by mutableStateOf(SettingsState(hearing = true))
        both("settings-before", alsoDark = false) { SettingsScreen(state, AlarmNeeds(), SettingsCalls()) }
        state = state.copy(message = "Jarvis can listen now. Tap Talk in the chat.")
        Snapshot.sendApplyNotifications()
        save("settings-message", 600)
    }
    @Test @Config(qualifiers = SMALL) fun smallSettings() = both("settings-small-large-text", textScale = 2f, alsoDark = false) {
        SettingsScreen(SettingsState(hearing = true), AlarmNeeds(), SettingsCalls())
    }

    @Test fun learnedPages() = both("learned") {
        val at = 1_798_000_000_000
        LearnedScreen(
            LearnedState(
                listOf(
                    LearnedPage(1, "Quantum computing", "Wikipedia", "https://en.wikipedia.org/wiki/Quantum_computing", at),
                    LearnedPage(2, "Asthma", "MedlinePlus.gov", "https://medlineplus.gov/asthma.html", at),
                    LearnedPage(3, "Get help with your student loan repayments if you live abroad", "GOV.UK", "https://www.gov.uk/student-loan", at),
                ),
            ), {}, {}, {}, {},
        )
    }

    private val kept = NoteMap(
        listOf(
            Note("0", "Your cat is called Biscuit.", 0, 0, fact = true), Note("1", "You are allergic to penicillin.", 0, 0, fact = true),
            Note("2", "Your sister Maya lives in Leeds, and her birthday is on 4 March.", 0, 0, fact = true),
            Note("3", "Ideas for Maya’s birthday: a day at the Royal Armouries, then supper by the canal.", 0, 0),
            Note("4", "Bayes’ theorem turns P(B|A) into P(A|B). The starting odds matter as much as the evidence.", 0, 0),
            Note("5", "A tide has two bulges, because the Moon pulls harder on the near side than on the far side.", 0, 0, byJarvis = true),
        ),
        listOf("2" to "3"),
    )
    private val brain = MemoryState(kept, found = kept.notes.asReversed())
    private val list = brain.copy(view = MemoryView.List)

    @Test fun memoryBrain() = both("memory-brain", alsoDark = false) { MemoryScreen(brain, MemoryCalls()) }
    @Test fun memoryBrainOpen() = both("memory-brain-open", alsoDark = false) { MemoryScreen(brain, MemoryCalls(), opened = "2") }
    @Test fun noMemories() = both("memory-none", alsoDark = false) { MemoryScreen(MemoryState(NoteMap()), MemoryCalls()) }
    @Test fun memoryList() = both("memory-list") { MemoryScreen(list, MemoryCalls()) }
    @Test fun memoryListOpen() = both("memory-list-open") { MemoryScreen(list, MemoryCalls(), opened = "3") }
    @Test fun memoryLinks() = both("memory-links", alsoDark = false) { MemoryScreen(brain, MemoryCalls(), opened = "3", sheet = MemorySheet.Linking("3")) }
    @Test fun memoryChanging() = both("memory-change", alsoDark = false) { MemoryScreen(brain, MemoryCalls(), opened = "4", sheet = MemorySheet.Changing(kept.notes[4])) }
    @Test @Config(qualifiers = SMALL) fun smallMemory() = both("memory-small-large-text", textScale = 2f, alsoDark = false) { MemoryScreen(brain, MemoryCalls(), opened = "4") }
    @Test @Config(qualifiers = WIDE) fun wideMemory() = both("memory-wide", alsoDark = false) { MemoryScreen(brain, MemoryCalls(), opened = "3") }

    private fun alarm(name: String, dark: Boolean, vararg alerts: Alert) = shoot(name, dark, afterMs = 200) {
        AndroidView(
            { context ->
                val night = Configuration(context.resources.configuration).apply {
                    uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or if (dark) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
                }
                AlertView(context.createConfigurationContext(night)).apply { show(alerts.toList()) }
            },
            Modifier.fillMaxSize(),
        )
    }

    private val four = arrayOf(
        Examples.alert(AlertKind.Reminder, "Take the bins out", 1), Examples.alert(AlertKind.Timer, "Pasta", 2),
        Examples.alert(AlertKind.Alarm, "Leave for the station", 3), Examples.alert(AlertKind.Reminder, "Ring the dentist about Thursday", 4),
    )

    @Test fun alarmTimer() = alarm("alarm", false, Examples.alert(AlertKind.Timer))
    @Test fun alarmReminder() = alarm("alarm-reminder-dark", true, Examples.alert(AlertKind.Reminder, "Take the bins out"))
    @Test fun alarmFour() = alarm("alarm-four", false, *four)
    @Test @Config(qualifiers = WIDE) fun alarmWide() = alarm("alarm-wide", true, four[2])
    @Test @Config(qualifiers = SMALL) fun alarmSmall() = alarm("alarm-small", false, four[2])

    @Test fun icon() = both("icon", alsoDark = false) {
        AndroidView({ context ->
            ImageView(context).apply { setImageDrawable(context.getDrawable(R.drawable.jarvis_icon)); setPadding(200, 200, 200, 200) }
        }, Modifier.fillMaxSize())
    }
}
