package dev.jarvis.astra63.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.knowledge.PackOffer
import dev.jarvis.astra63.core.memory.MeaningModel
import dev.jarvis.astra63.core.speaking.BritishSpeaker
import dev.jarvis.astra63.core.speaking.BritishVoiceModel
import java.util.Locale
import kotlin.math.roundToInt

private fun PackOffer.describe(): String {
    val size = String.format(Locale.UK, if (file.bytes >= 1e9) "%.2f GB" else "%.0f MB", file.bytes / (if (file.bytes >= 1e9) 1e9 else 1e6))
    return "${if (fullArticles) "Full articles" else "Introductions only"} · $size · $month"
}

@Composable
internal fun DownloadSettings(settings: SettingsViewModel, openMemories: () -> Unit) {
    val state by settings.state.collectAsState()
    LaunchedEffect(Unit) { settings.open() }

    state.message?.let { Text(it, Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
    Section("Talking to Jarvis") { Talking(state, settings) }
    Section("Jarvis’s voice") { VoiceSettings(state, settings) }
    Section("Memory") { MemorySettings(state, settings, openMemories) }
    Section("Offline Wikipedia") { Wikipedia(state, settings) }
    Section("Web search") { WebSearch(state, settings) }
}

@Composable
private fun Talking(state: SettingsState, settings: SettingsViewModel) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val size = "${HearingModels.totalBytes / 1_000_000} MB"
    val bytes = state.hearingBytes
    when {
        bytes != null -> {
            LinearProgressIndicator({ (bytes.toDouble() / HearingModels.totalBytes).toFloat() }, Modifier.fillMaxWidth())
            OutlinedButton(settings::cancel) { Text("Pause download") }
        }
        state.hearing -> {
            Text("Jarvis can listen. Your voice is recognised on this phone and never saved.", color = quiet)
            Text("Wait ${String.format(Locale.UK, "%.1f", state.silenceMs / 1000.0)} seconds of silence before replying")
            Slider(
                state.silenceMs.toFloat(), { settings.setSilence((it / 100).roundToInt() * 100) },
                valueRange = 500f..2_000f, steps = 14,
            )
            TextButton(settings::removeHearing, enabled = !state.busy) { Text("Remove speech recognition") }
        }
        else -> {
            Text("Download speech recognition to talk instead of typing. It works without a connection.", color = quiet)
            Button(settings::installHearing, enabled = !state.busy) { Text("Download speech recognition ($size)") }
        }
    }
}

@Composable
private fun VoiceSettings(state: SettingsState, settings: SettingsViewModel) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Text("Speaking speed: ${String.format(Locale.UK, "%.2f", state.speed)} times normal")
    Slider(state.speed, { settings.setSpeed((it * 20).roundToInt() / 20f) }, valueRange = 0.8f..1.6f, steps = 15)
    OutlinedButton(settings::tryVoice, enabled = !state.busy) { Text("Hear the voice") }
    state.voice?.let { Text(it, color = quiet) }
    val bytes = state.voiceBytes
    when {
        bytes != null -> {
            LinearProgressIndicator({ (bytes.toDouble() / BritishVoiceModel.bytes).toFloat() }, Modifier.fillMaxWidth())
            OutlinedButton(settings::cancel) { Text("Pause download") }
        }
        state.ownVoice -> {
            Text("Choose who speaks, then hear them.", color = quiet)
            Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                for (speaker in BritishSpeaker.entries) {
                    FilterChip(speaker == state.speaker, { settings.setSpeaker(speaker) }, { Text(speaker.name) }, enabled = !state.busy)
                }
            }
            TextButton(settings::removeVoice, enabled = !state.busy) { Text("Remove the British voice") }
        }
        else -> {
            Text("Give Jarvis a natural British man’s voice. It runs on this phone and works offline.", color = quiet)
            Button(settings::installVoice, enabled = !state.busy) {
                Text("Download the British voice (${BritishVoiceModel.bytes / 1_000_000} MB)")
            }
        }
    }
}

@Composable
private fun MemorySettings(state: SettingsState, settings: SettingsViewModel, openMemories: () -> Unit) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    Text("Jarvis remembers lasting facts that you tell it. They stay on this phone.", color = quiet)
    Button(openMemories) { Text("See what Jarvis remembers") }
    val bytes = state.meaningBytes
    when {
        bytes != null -> {
            LinearProgressIndicator({ (bytes.toDouble() / MeaningModel.bytes).toFloat() }, Modifier.fillMaxWidth())
            OutlinedButton(settings::cancel) { Text("Pause download") }
        }
        state.meaning -> {
            Text("Better memory search is on. Jarvis can find a memory when you use different words.", color = quiet)
            TextButton(settings::removeMeaning, enabled = !state.busy) { Text("Remove better memory search") }
        }
        else -> {
            Text("Experimental: finds a memory when you use different words, and uses more of the phone’s memory.", color = quiet)
            OutlinedButton(settings::installMeaning, enabled = !state.busy) {
                Text("Download better memory search (${MeaningModel.bytes / 1_000_000} MB)")
            }
        }
    }
}

@Composable
private fun Wikipedia(state: SettingsState, settings: SettingsViewModel) {
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val pack = state.pack
    if (pack != null) {
        Text("Installed: ${pack.describe()}")
    } else {
        Text("Lets Jarvis answer factual questions from Wikipedia without a connection. Use Wi-Fi.", color = quiet)
    }
    state.packBytes?.let { bytes ->
        val total = (state.offers + listOfNotNull(state.unfinished)).firstOrNull { it.file.bytes >= bytes }?.file?.bytes
        if (total != null) LinearProgressIndicator({ (bytes.toDouble() / total).toFloat() }, Modifier.fillMaxWidth())
        OutlinedButton(settings::cancel) { Text("Pause download") }
        return
    }
    state.unfinished?.let { offer ->
        Button({ settings.install(offer) }, enabled = !state.busy) { Text("Resume: ${offer.describe()}") }
    }
    for (offer in state.offers) {
        Button({ settings.install(offer) }, enabled = !state.busy) { Text(offer.describe()) }
    }
    if (state.offers.isEmpty()) {
        OutlinedButton(settings::findPacks, enabled = !state.busy) { Text(if (pack == null) "See packs and sizes" else "Check for a newer pack") }
    }
    if (pack != null || state.unfinished != null) {
        TextButton(settings::removePack, enabled = !state.busy) { Text("Remove Wikipedia") }
    }
    Text("Text from Wikipedia contributors, CC BY-SA 4.0, packaged by Kiwix.", style = MaterialTheme.typography.bodySmall, color = quiet)
}

@Composable
private fun WebSearch(state: SettingsState, settings: SettingsViewModel) {
    var key by remember { mutableStateOf("") }
    Text(
        "Off unless you add your own Brave Search key. Only a short query leaves your phone, never your chat or memories. " +
            "Brave may charge you for searches.",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (state.hasKey) {
        Row(
            Modifier.fillMaxWidth().toggleable(state.webSearch, role = Role.Switch, onValueChange = settings::setWebSearch),
            Arrangement.SpaceBetween, Alignment.CenterVertically,
        ) {
            Text("Search the web when needed")
            Switch(state.webSearch, onCheckedChange = null)
        }
        TextButton(settings::removeKey, enabled = !state.busy) { Text("Remove key") }
    } else {
        OutlinedTextField(
            key, { key = it }, Modifier.fillMaxWidth(),
            label = { Text("Brave Search key") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        )
        Button({ settings.saveKey(key); key = "" }, enabled = key.isNotBlank() && !state.busy) { Text("Save key") }
    }
}
