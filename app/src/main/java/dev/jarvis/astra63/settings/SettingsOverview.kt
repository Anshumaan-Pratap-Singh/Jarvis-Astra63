package dev.jarvis.astra63.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.hearing.SecondHearingModels
import dev.jarvis.astra63.core.hearing.WorldHearingModels
import dev.jarvis.astra63.core.memory.MeaningModel
import dev.jarvis.astra63.core.speaking.VoiceModels
import dev.jarvis.astra63.look.Group
import dev.jarvis.astra63.look.GroupRow
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.ProgressLine
import java.util.Locale

/** The parts of the settings. Each has a page of its own. */
internal enum class SettingsPart(val title: String) {
    Talking("Talking to Jarvis"), Voice("Jarvis’s voice"),
    Memory("Memory"), Sharing("Other AIs"), Wikipedia("Offline Wikipedia"), Web("Web search"), Learning("Learning by itself"), Email("Email"),
    Alarms("Timers, alarms and reminders"), Quick("Opening Jarvis quickly"), Speed("Speed"), Backup("Backup"), Licences("Licences"),
}

private val GROUPS = listOf(
    "Conversation" to listOf(SettingsPart.Talking, SettingsPart.Voice),
    "What Jarvis knows" to listOf(SettingsPart.Memory, SettingsPart.Sharing, SettingsPart.Wikipedia, SettingsPart.Web, SettingsPart.Learning, SettingsPart.Email),
    "This phone" to listOf(SettingsPart.Alarms, SettingsPart.Quick, SettingsPart.Speed, SettingsPart.Backup, SettingsPart.Licences),
)

/** How a part stands right now, so that most questions are answered without opening it. */
internal fun SettingsState.standing(part: SettingsPart, alarms: AlarmNeeds): String {
    downloading(part)?.let { (done, total) -> return "Downloading, ${done * 100 / total}%" }
    return when (part) {
        SettingsPart.Talking -> when {
            !hearing -> "Speech recognition isn’t downloaded"
            else -> "Replies after ${String.format(Locale.UK, "%.1f", silenceMs / 1000.0)} seconds of silence"
        }
        SettingsPart.Voice -> (if (!moreVoices) "Your phone’s own voice" else if (ownVoices) "A voice for each character" else speaker.name) + if (speed == 1f) "" else ", ${times(speed)}"
        SettingsPart.Memory -> if (meaning) "Finds a memory when you use different words" else "Finds a memory by its words"
        SettingsPart.Sharing -> when {
            sharing.address == null -> "They can’t use your memory"
            sharing.guests.isEmpty() -> "On your server, and nobody is let in"
            else -> "${sharing.guests.joinToString(" and ") { it.name }.takeIf { sharing.guests.size < 3 } ?: "${sharing.guests.size} of them"} can use your memory"
        }
        SettingsPart.Wikipedia -> pack?.describe() ?: if (unfinished != null) "The download isn’t finished" else "Not downloaded"
        SettingsPart.Web -> if (webSearch) "On" else "Off"
        SettingsPart.Learning -> (if (learning) "On" else "Off") + (learned?.takeIf { it.pages > 0 }?.let { ", ${it.named()}" } ?: "")
        SettingsPart.Email -> if (mail) "Jarvis can read your Gmail" else "Not signed in"
        SettingsPart.Alarms -> when (val missing = alarms.missing.size) {
            0 -> "Android allows Jarvis to ring"
            1 -> "Android still has to allow one thing"
            else -> "Android still has to allow $missing things"
        }
        SettingsPart.Quick -> "Widget, tile and assistant gesture"
        SettingsPart.Speed -> "Characters: ${drawsOn.said}. Model: ${if (thinksOn == WorksOn.Processor) "processor" else "graphics chip"}"
        SettingsPart.Backup -> "Save or restore the chat and memories"
        SettingsPart.Licences -> "Whose work the characters are based on"
    }
}

private val WorksOn.said get() = when (this) {
    WorksOn.Automatic -> "automatic"
    WorksOn.Processor -> "processor"
    WorksOn.Chip -> "graphics chip"
}

internal fun times(speed: Float) = "${String.format(Locale.UK, "%.2f", speed)} times normal speed"

/** What is being downloaded for a part: the bytes that are here, and all of them. */
private fun SettingsState.downloading(part: SettingsPart): Pair<Long, Long>? = when (part) {
    SettingsPart.Talking -> hearingBytes?.to(HearingModels.totalBytes) ?: sharpBytes?.to(SecondHearingModels.totalBytes) ?: worldBytes?.to(WorldHearingModels.totalBytes)
    SettingsPart.Voice -> voiceBytes?.to(VoiceModels.totalBytes)
    SettingsPart.Memory -> meaningBytes?.to(MeaningModel.bytes)
    SettingsPart.Wikipedia -> packBytes?.let { bytes -> packTotal()?.let { bytes to it } }
    else -> null
}

/** Every part, with how it stands. */
@Composable
internal fun Overview(state: SettingsState, alarms: AlarmNeeds, unfolds: @Composable (SettingsPart) -> Modifier, open: (SettingsPart) -> Unit) {
    Column(Modifier.padding(top = 8.dp), Arrangement.spacedBy(28.dp)) {
        for ((name, parts) in GROUPS) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Heading(name, style = MaterialTheme.typography.titleSmall)
            Group(parts) { part, spot ->
                val coming = state.downloading(part)
                GroupRow(
                    part.title, state.standing(part, alarms), spot, { open(part) }, unfolds(part),
                    alert = part == SettingsPart.Alarms && alarms.missing.isNotEmpty(),
                    below = coming?.let { (done, total) -> { ProgressLine((done.toDouble() / total).toFloat(), Modifier.padding(top = 10.dp)) } },
                )
            }
        }
    }
}
