package dev.jarvis.astra63.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.hearing.SecondHearingModels
import dev.jarvis.astra63.core.hearing.WorldHearingModels
import dev.jarvis.astra63.core.knowledge.PackOffer
import dev.jarvis.astra63.core.memory.MeaningModel
import dev.jarvis.astra63.core.speaking.Speaker
import dev.jarvis.astra63.core.speaking.VoiceModels
import dev.jarvis.astra63.knowledge.Learning
import dev.jarvis.astra63.look.Choice
import dev.jarvis.astra63.look.Downloading
import dev.jarvis.astra63.look.Part
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.SwitchRow
import dev.jarvis.astra63.look.BeadSlider
import dev.jarvis.astra63.look.WordButton
import dev.jarvis.astra63.look.WritingLine
import dev.jarvis.astra63.look.bytesName
import java.util.Locale
import kotlin.math.roundToInt

private fun PackOffer.describe() = "${if (fullArticles) "Full articles" else "Introductions only"} · ${bytesName(file.bytes)} · $month"

/** The size of the pack that is being downloaded. */
internal fun SettingsState.packTotal() =
    packBytes?.let { bytes -> (offers + listOfNotNull(unfinished)).firstOrNull { it.file.bytes >= bytes }?.file?.bytes }

/** A value with its name and its line. */
@Composable
private fun Setting(name: String, reading: String, value: Float, range: ClosedFloatingPointRange<Float>, step: Float, onChange: (Float) -> Unit) {
    Column {
        Text(name, style = MaterialTheme.typography.titleMedium)
        Quiet(reading)
        BeadSlider(value, onChange, range, step, name, reading)
    }
}

@Composable
internal fun Talking(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) = Part("Talking to Jarvis", first = true) {
    val bytes = state.hearingBytes
    when {
        bytes != null -> Downloading(bytes, HearingModels.totalBytes, calls.cancel)
        state.hearing -> {
            Quiet("Jarvis can listen. Your voice is recognised on this phone and never saved.")
            Setting(
                "How long to wait", "${String.format(Locale.UK, "%.1f", state.silenceMs / 1000.0)} seconds of silence before replying",
                state.silenceMs.toFloat(), 500f..2_000f, 100f,
            ) { calls.setSilence((it / 100).roundToInt() * 100) }
            SwitchRow("Talk over Jarvis to interrupt", state.overhears, calls.setOverhears)
            Quiet("While this is on, the microphone also listens while Jarvis speaks, but only with the app open in front of you.")
            val sharp = state.sharpBytes
            when {
                sharp != null -> Downloading(sharp, SecondHearingModels.totalBytes, calls.cancel)
                state.sharpHearing -> {
                    Quiet("Sharper hearing is on. Jarvis hears each sentence a second time before it answers.")
                    WordButton("Remove sharper hearing", { remove(Removal.SharpHearing) }, enabled = !state.busy)
                }
                else -> {
                    Quiet("Sharper hearing makes fewer mistakes. It hears each sentence a second time, on this phone, before Jarvis answers.")
                    Pill("Download sharper hearing (${bytesName(SecondHearingModels.totalBytes)})", calls.installSharpHearing, filled = false, enabled = !state.busy)
                }
            }
            val world = state.worldBytes
            when {
                world != null -> Downloading(world, WorldHearingModels.totalBytes, calls.cancel)
                state.worldHearing -> {
                    Quiet("Jarvis hears Hindi and many other languages, and answers in the one that you speak.")
                    WordButton("Remove the other languages", { remove(Removal.WorldHearing) }, enabled = !state.busy)
                }
                else -> {
                    Quiet("Speak Hindi, Spanish, French, German and more. Jarvis works out the language by itself, on this phone.")
                    Pill("Download more languages (${bytesName(WorldHearingModels.totalBytes)})", calls.installWorldHearing, filled = false, enabled = !state.busy)
                }
            }
            WordButton("Remove speech recognition", { remove(Removal.Hearing) }, enabled = !state.busy)
        }
        else -> {
            Quiet("Download speech recognition to talk instead of typing. It works without a connection.")
            Pill("Download speech recognition (${bytesName(HearingModels.totalBytes + SecondHearingModels.totalBytes)})", calls.installHearing, enabled = !state.busy)
        }
    }
}

@Composable
internal fun VoiceSettings(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) = Part("Jarvis’s voice") {
    if (state.moreVoices) {
        SwitchRow("A voice for each character", state.ownVoices, calls.setOwnVoices)
        if (state.ownVoices) Quiet("Iris is a calm woman, Plato a warm old teacher, and Brahma is deep and slow.")
        else FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            for (speaker in Speaker.entries) Choice(speaker.name, speaker == state.speaker, { calls.setSpeaker(speaker) })
        }
        if (!state.ownVoices) Quiet(state.speaker.manner)
    } else {
        Quiet("Jarvis uses your phone’s own voice. Download natural voices for Iris, Plato and Brahma. They are free, run on this phone and work offline.")
        val bytes = state.voiceBytes
        if (bytes != null) Downloading(bytes, VoiceModels.totalBytes, calls.cancel)
        else Pill("Download the characters’ voices (${bytesName(VoiceModels.totalBytes)})", calls.installVoices, enabled = !state.busy)
    }
    Setting("Speaking speed", "${String.format(Locale.UK, "%.2f", state.speed)} times normal", state.speed, 0.8f..1.6f, 0.05f) {
        calls.setSpeed((it * 20).roundToInt() / 20f)
    }
    Pill("Hear the voice", calls.tryVoice, filled = false, enabled = !state.busy)
    state.voice?.let { Quiet(it) }
    if (state.moreVoices) WordButton("Remove the extra voices", { remove(Removal.Voices) }, enabled = !state.busy)
}

@Composable
internal fun MemorySettings(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) = Part("Memory") {
    Quiet("Jarvis remembers lasting facts that you tell it. " + if (state.sharing.address == null) "They stay on this phone." else "A copy is on your server, for the AIs that you let in.")
    Pill("See what Jarvis remembers", calls.openMemories, filled = false)
    val bytes = state.meaningBytes
    when {
        bytes != null -> Downloading(bytes, MeaningModel.bytes, calls.cancel)
        state.meaning -> {
            Quiet("Better memory search is on. Jarvis can find a memory when you use different words.")
            WordButton("Remove better memory search", { remove(Removal.Meaning) }, enabled = !state.busy)
        }
        else -> {
            Quiet("Experimental: finds a memory when you use different words, and uses more of the phone’s memory.")
            Pill("Download better memory search (${bytesName(MeaningModel.bytes)})", calls.installMeaning, filled = false, enabled = !state.busy)
        }
    }
}

@Composable
internal fun Wikipedia(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) = Part("Offline Wikipedia") {
    val pack = state.pack
    if (pack != null) Text("On this phone: ${pack.describe()}")
    else Quiet("Lets Jarvis answer factual questions from Wikipedia without a connection. Use Wi-Fi.")
    val bytes = state.packBytes
    if (bytes != null) {
        Downloading(bytes, state.packTotal() ?: bytes, calls.cancel)
    } else {
        state.unfinished?.let { Pill("Resume: ${it.describe()}", { calls.install(it) }, enabled = !state.busy) }
        for (offer in state.offers) Pill(offer.describe(), { calls.install(offer) }, enabled = !state.busy)
        if (state.offers.isEmpty()) {
            Pill(if (pack == null) "See packs and sizes" else "Check for a newer pack", calls.findPacks, filled = false, enabled = !state.busy)
        }
        if (pack != null || state.unfinished != null) {
            WordButton("Remove Wikipedia", { remove(Removal.Pack) }, enabled = !state.busy)
        }
    }
    Quiet("Text from Wikipedia contributors, CC BY-SA 4.0, packaged by Kiwix.", style = MaterialTheme.typography.bodySmall)
}

@Composable
internal fun WebSearch(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) = Part("Web search") {
    var key by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    SwitchRow("Search the web when needed", state.webSearch, calls.setWebSearch)
    Quiet("Free, with no account. Only a short query goes to Tavily, Firecrawl or Wikipedia, or a town’s name to Open-Meteo, never your chat or memories.")
    if (state.hasKey) {
        WordButton("Remove your Tavily key", { remove(Removal.Key) }, enabled = !state.busy)
    } else if (adding) {
        WritingLine(
            key, { key = it }, "Tavily key", singleLine = true, hide = PasswordVisualTransformation(),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        )
        Pill("Save key", { calls.saveKey(key); key = ""; adding = false }, enabled = key.isNotBlank() && !state.busy)
    } else {
        WordButton("Add your own Tavily key for more searches", { adding = true }, enabled = !state.busy)
    }
}

@Composable
internal fun LearningSettings(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) = Part("Learning by itself") {
    SwitchRow("Learn at night", state.learning, calls.setLearning)
    Quiet(
        "While your phone charges on Wi-Fi at night, Jarvis reads about the things you asked about, then what lies near them, and saves the pages here. " +
            "It uses only Wikipedia and its sister sites, MedlinePlus and GOV.UK. They see the topics it looks up, never your chat or memories.",
    )
    val learned = state.learned?.takeIf { it.pages > 0 }
    if (learned != null) Text("${String.format(Locale.UK, "%,d", learned.pages)} ${if (learned.pages == 1) "page" else "pages"} · ${bytesName(learned.bytes)}")
    if (state.learning) {
        Text("Space it may use", style = MaterialTheme.typography.titleMedium)
        FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
            for (size in Learning.LIMITS) Choice("$size GB", size == state.learningLimit, { calls.setLearningLimit(size) })
        }
        Pill("Learn a little now", calls.learnNow, filled = false, enabled = !state.busy)
    }
    if (learned != null) {
        Pill("See what Jarvis learned", calls.openLearned, filled = false)
        WordButton("Delete everything it learned", { remove(Removal.Learned) }, enabled = !state.busy)
    }
    Quiet("Text from the Wikimedia sites is by their contributors, CC BY-SA 4.0. GOV.UK text is under the Open Government Licence v3.0. Health summaries are from MedlinePlus.gov.", style = MaterialTheme.typography.bodySmall)
}

/** Which part of the phone draws the characters while the language model works. The owner's phone shows which is smoother. */
@Composable
internal fun DrawingSettings(state: SettingsState, calls: SettingsCalls) = Part("Drawing the characters") {
    Text("While Jarvis thinks, draw with", style = MaterialTheme.typography.titleMedium)
    FlowRow(Modifier.selectableGroup(), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        Choice("Processor", !state.chipAlways, { calls.setChipAlways(false) })
        Choice("Graphics chip", state.chipAlways, { calls.setChipAlways(true) })
    }
    Quiet(
        if (state.chipAlways) "The characters share the graphics chip with the language model. If they stutter while Jarvis thinks, choose the processor."
        else "The language model has the graphics chip to itself. When it isn’t working, the chip draws the characters."
    )
}

/** For the owner to read out or photograph when something is slow. */
@Composable
internal fun SpeedReport(lines: List<String>) = Part("Speed report") {
    for (line in lines) Quiet(line)
}
