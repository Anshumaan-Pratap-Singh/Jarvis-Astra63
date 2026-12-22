package dev.jarvis.astra63.look

import android.content.res.Configuration
import android.widget.ImageView
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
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
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.actions.Alert
import dev.jarvis.astra63.core.actions.AlertKind
import dev.jarvis.astra63.core.speaking.Speaker
import dev.jarvis.astra63.settings.AlarmNeeds
import dev.jarvis.astra63.settings.MemoryCalls
import dev.jarvis.astra63.settings.MemoryScreen
import dev.jarvis.astra63.settings.MemoryState
import dev.jarvis.astra63.settings.ModelCalls
import dev.jarvis.astra63.settings.ModelsScreen
import dev.jarvis.astra63.settings.SettingsCalls
import dev.jarvis.astra63.settings.SettingsScreen
import dev.jarvis.astra63.settings.SettingsState
import org.junit.Test
import org.robolectric.annotation.Config

private const val SMALL = "w320dp-h568dp-320dpi"
private const val WIDE = "w873dp-h393dp-440dpi"

/** Long enough to see a whole page at once. */
private const val TALL = "w393dp-h2600dp-320dpi"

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
        hearing = true, moreVoices = true, speaker = Speaker.Arthur, webSearch = true, hasKey = true, voice = "Using Arthur, in 8 steps.",
        meaningBytes = 98_000_000, busy = true, message = "Downloading better memory search…",
    )

    @Test fun settings() = both("settings") { SettingsScreen(settled, AlarmNeeds(), SettingsCalls()) }
    @Test @Config(qualifiers = TALL) fun wholeSettings() = both("settings-tall") { SettingsScreen(settled, AlarmNeeds(), SettingsCalls()) }
    @Test @Config(qualifiers = TALL) fun newSettings() = both("settings-new-tall", alsoDark = false) {
        SettingsScreen(SettingsState(), AlarmNeeds(SetupNeed.entries.take(2), XiaomiStep.entries), SettingsCalls())
    }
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

    private val memories = MemoryState(found = listOf(
        "Your cat is called Biscuit.", "You are allergic to penicillin.", "Your sister Maya lives in Leeds, and her birthday is on 4 March.", "You prefer tea.",
    ).mapIndexed { i, text -> Memory("$i", text, 0, 0) })

    @Test fun memories() = both("memories") { MemoryScreen(memories, MemoryCalls()) }
    @Test fun noMemories() = both("memories-none", alsoDark = false) { MemoryScreen(MemoryState(), MemoryCalls()) }
    @Test fun oneMemory() = both("memory-open") { MemoryScreen(memories, MemoryCalls(), memories.found[2]) }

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
