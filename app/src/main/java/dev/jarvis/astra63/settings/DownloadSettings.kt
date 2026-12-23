package dev.jarvis.astra63.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.hearing.SecondHearingModels
import dev.jarvis.astra63.core.hearing.WorldHearingModels
import dev.jarvis.astra63.core.knowledge.PackOffer
import dev.jarvis.astra63.core.learning.Progress
import dev.jarvis.astra63.core.memory.MeaningModel
import dev.jarvis.astra63.core.speaking.Speaker
import dev.jarvis.astra63.core.speaking.VoiceModels
import dev.jarvis.astra63.knowledge.Learning
import dev.jarvis.astra63.look.BeadSlider
import dev.jarvis.astra63.look.Block
import dev.jarvis.astra63.look.Downloading
import dev.jarvis.astra63.look.Group
import dev.jarvis.astra63.look.GroupRow
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Part
import dev.jarvis.astra63.look.Pill
import dev.jarvis.astra63.look.Portrait
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.Segments
import dev.jarvis.astra63.look.SwitchRow
import dev.jarvis.astra63.look.WordButton
import dev.jarvis.astra63.look.WritingLine
import dev.jarvis.astra63.look.bytesName
import java.util.Locale
import kotlin.math.roundToInt

internal fun PackOffer.describe() = "${if (fullArticles) "Full articles" else "Introductions only"} · ${bytesName(file.bytes)} · $month"

/** The size of the pack that is being downloaded. */
internal fun SettingsState.packTotal() =
    packBytes?.let { bytes -> (offers + listOfNotNull(unfinished)).firstOrNull { it.file.bytes >= bytes }?.file?.bytes }

/** How many pages Jarvis has learned. */
internal fun Progress.named() = "${String.format(Locale.UK, "%,d", pages)} ${if (pages == 1) "page" else "pages"}"

/** A value with its name and its line. */
@Composable
private fun Setting(
    name: String, reading: String, value: Float, range: ClosedFloatingPointRange<Float>, step: Float, first: Boolean = false, onChange: (Float) -> Unit,
) = Block(first = first) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(name, style = MaterialTheme.typography.titleMedium)
        Quiet(reading, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = Look.FIGURES))
    }
    BeadSlider(value, onChange, range, step, name, reading)
}

/** Something that can be downloaded, is coming, or is here. */
@Composable
private fun Extra(
    name: String, text: String, here: Boolean, bytes: Long?, total: Long, get: String, drop: String, state: SettingsState,
    install: () -> Unit, cancel: () -> Unit, remove: () -> Unit, main: Boolean = false, first: Boolean = false,
) = Block(first = first) {
    Text(name, style = MaterialTheme.typography.titleMedium)
    Quiet(text)
    when {
        bytes != null -> Downloading(bytes, total, cancel)
        here -> WordButton(drop, remove, enabled = !state.busy)
        else -> Pill("$get (${bytesName(total)})", install, filled = main, enabled = !state.busy)
    }
}

@Composable
internal fun Talking(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) {
    if (state.hearing && state.hearingBytes == null) {
        Setting(
            "How long to wait", "${String.format(Locale.UK, "%.1f", state.silenceMs / 1000.0)} seconds of silence before replying",
            state.silenceMs.toFloat(), 500f..2_000f, 100f, first = true,
        ) { calls.setSilence((it / 100).roundToInt() * 100) }
        Block {
            SwitchRow(
                "Talk over Jarvis to interrupt", state.overhears, calls.setOverhears,
                detail = "While this is on, the microphone also listens while Jarvis speaks, but only with the app open in front of you.",
            )
        }
    }
    Extra(
        "Speech recognition",
        if (state.hearing) "Jarvis can listen. Your voice is recognised on this phone and never saved."
        else "Download speech recognition to talk instead of typing. It works without a connection.",
        state.hearing, state.hearingBytes, HearingModels.totalBytes + if (state.hearingBytes == null) SecondHearingModels.totalBytes else 0,
        "Download speech recognition", "Remove speech recognition", state, calls.installHearing, calls.cancel, { remove(Removal.Hearing) }, main = true, first = !state.hearing,
    )
    if (!state.hearing || state.hearingBytes != null) return
    Extra(
        "Sharper hearing",
        if (state.sharpHearing) "Jarvis hears each sentence a second time before it answers, and makes fewer mistakes."
        else "Makes fewer mistakes. It hears each sentence a second time, on this phone, before Jarvis answers.",
        state.sharpHearing, state.sharpBytes, SecondHearingModels.totalBytes, "Download sharper hearing", "Remove sharper hearing",
        state, calls.installSharpHearing, calls.cancel, { remove(Removal.SharpHearing) },
    )
    Extra(
        "Other languages",
        if (state.worldHearing) "Jarvis hears Hindi and many other languages, and answers in the one that you speak."
        else "Speak Hindi, Spanish, French, German and more. Jarvis works out the language by itself, on this phone.",
        state.worldHearing, state.worldBytes, WorldHearingModels.totalBytes, "Download more languages", "Remove the other languages",
        state, calls.installWorldHearing, calls.cancel, { remove(Removal.WorldHearing) },
    )
}

@Composable
internal fun VoiceSettings(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) {
    if (!state.moreVoices) Extra(
        "Natural voices",
        "Jarvis uses your phone’s own voice. Download natural voices for Iris, Plato and Brahma. They are free, run on this phone and work offline.",
        false, state.voiceBytes, VoiceModels.totalBytes, "Download the characters’ voices", "", state, calls.installVoices, calls.cancel, {}, main = true, first = true,
    ) else {
        Block(first = true) {
            SwitchRow(
                "A voice for each character", state.ownVoices, calls.setOwnVoices,
                detail = if (state.ownVoices) "Iris is a calm woman, Plato a warm old teacher, and Brahma is deep and slow." else "One voice for all of them.",
            )
            AnimatedVisibility(!state.ownVoices, enter = expandVertically(tween(280, easing = Look.easeOut)) + fadeIn(tween(200, 60)), exit = shrinkVertically(tween(220, easing = Look.easeOut)) + fadeOut(tween(120))) {
                Group(Speaker.entries, Modifier.padding(top = 6.dp).selectableGroup()) { speaker, spot ->
                    GroupRow(speaker.name, speaker.manner, spot, { calls.setSpeaker(speaker) }, chosen = speaker == state.speaker)
                }
            }
        }
    }
    Setting("Speaking speed", "${String.format(Locale.UK, "%.2f", state.speed)} times normal", state.speed, 0.8f..1.6f, 0.05f) {
        calls.setSpeed((it * 20).roundToInt() / 20f)
    }
    Column(Modifier.padding(top = 6.dp), Arrangement.spacedBy(8.dp)) {
        Pill("Hear the voice", calls.tryVoice, filled = state.moreVoices, enabled = !state.busy)
        state.voice?.let { Quiet(it) }
        if (state.moreVoices) WordButton("Remove the extra voices", { remove(Removal.Voices) }, Modifier.padding(top = 12.dp), enabled = !state.busy)
    }
}

@Composable
internal fun MemorySettings(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) {
    Quiet("Jarvis remembers lasting facts that you tell it. " + if (state.sharing.address == null) "They stay on this phone." else "A copy is on your server, for the AIs that you let in.")
    Pill("See what Jarvis remembers", calls.openMemories, Modifier.padding(top = 16.dp))
    Extra(
        "Better memory search",
        if (state.meaning) "Better memory search is on. Jarvis can find a memory when you use different words."
        else "Experimental: finds a memory when you use different words, and uses more of the phone’s memory.",
        state.meaning, state.meaningBytes, MeaningModel.bytes, "Download better memory search", "Remove better memory search",
        state, calls.installMeaning, calls.cancel, { remove(Removal.Meaning) },
    )
}

@Composable
internal fun Wikipedia(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) {
    val pack = state.pack
    if (pack != null) Text("On this phone: ${pack.describe()}")
    else Quiet("Lets Jarvis answer factual questions from Wikipedia without a connection. Use Wi-Fi.")
    val bytes = state.packBytes
    Block {
        if (bytes != null) {
            Downloading(bytes, state.packTotal() ?: bytes, calls.cancel)
        } else {
            state.unfinished?.let { Pill("Resume: ${it.describe()}", { calls.install(it) }, enabled = !state.busy) }
            for (offer in state.offers) Pill(offer.describe(), { calls.install(offer) }, enabled = !state.busy)
            if (state.offers.isEmpty()) {
                Pill(if (pack == null) "See packs and sizes" else "Check for a newer pack", calls.findPacks, filled = pack == null && state.unfinished == null, enabled = !state.busy)
            }
            if (pack != null || state.unfinished != null) {
                WordButton("Remove Wikipedia", { remove(Removal.Pack) }, enabled = !state.busy)
            }
        }
    }
    Quiet("Text from Wikipedia contributors, CC BY-SA 4.0, packaged by Kiwix.", Modifier.padding(top = 28.dp), MaterialTheme.typography.bodySmall)
}

@Composable
internal fun WebSearch(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) {
    var key by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    SwitchRow(
        "Search the web when needed", state.webSearch, calls.setWebSearch,
        detail = "Free, with no account. Only a short query goes to Tavily, Firecrawl or Wikipedia, or a town’s name to Open-Meteo, never your chat or memories.",
    )
    Block {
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
}

@Composable
internal fun LearningSettings(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) {
    SwitchRow(
        "Learn at night", state.learning, calls.setLearning,
        detail = "While your phone charges on Wi-Fi at night, Jarvis reads about the things you asked about, then what lies near them, and saves the pages here.",
    )
    Quiet("It uses only Wikipedia and its sister sites, MedlinePlus and GOV.UK. They see the topics it looks up, never your chat or memories.", Modifier.padding(top = 10.dp))
    val learned = state.learned?.takeIf { it.pages > 0 }
    if (learned != null) Block {
        Column {
            Text(learned.named(), style = MaterialTheme.typography.displaySmall.copy(fontFeatureSettings = Look.FIGURES))
            Quiet("${bytesName(learned.bytes)} on this phone")
        }
        Pill("See what Jarvis learned", calls.openLearned)
    }
    if (state.learning) Block {
        Text("Space it may use", style = MaterialTheme.typography.titleMedium)
        Segments(Learning.LIMITS, state.learningLimit, { "$it GB" }, calls.setLearningLimit)
        Pill("Learn a little now", calls.learnNow, Modifier.padding(top = 6.dp), filled = false, enabled = !state.busy)
    }
    if (learned != null) Block { WordButton("Delete everything it learned", { remove(Removal.Learned) }, enabled = !state.busy) }
    Quiet(
        "Text from the Wikimedia sites is by their contributors, CC BY-SA 4.0. GOV.UK text is under the Open Government Licence v3.0. Health summaries are from MedlinePlus.gov.",
        Modifier.padding(top = 28.dp), MaterialTheme.typography.bodySmall,
    )
}

/** What each part of the app works on. The owner's phone shows which is best, so the owner can choose. */
@Composable
internal fun SpeedSettings(state: SettingsState, calls: SettingsCalls) {
    Portrait(state.detail / 100f, Modifier.fillMaxWidth().height(PORTRAIT.dp).clip(RoundedCornerShape(28.dp)))
    Setting("Detail of the faces", detailed(state.detail), state.detail.toFloat(), LEAST_DETAIL..100f, 5f) { calls.setDetail(it.roundToInt()) }
    Block {
        Text("Fastest setup", style = MaterialTheme.typography.titleMedium)
        Quiet("${Look.who.name} tries the graphics chip and the processor for a few seconds each, and keeps what runs best on this phone. It takes a minute or two.")
        Pill("Find the fastest setup", calls.findFastest, Modifier.padding(top = 4.dp), filled = false, enabled = !state.busy)
    }
    Block {
        Text("Draw the characters with", style = MaterialTheme.typography.titleMedium)
        Segments(listOf(WorksOn.Automatic, WorksOn.Chip, WorksOn.Processor), state.drawsOn, { it.label }, calls.setDrawsOn)
        Quiet(
            when (state.drawsOn) {
                WorksOn.Automatic -> "The graphics chip draws them while it is free. While the language model works on it, the processor does."
                WorksOn.Chip -> "Always the graphics chip. If they stutter while Jarvis thinks, let the language model use the processor, or choose Automatic."
                WorksOn.Processor -> "Always the processor. The language model has the graphics chip to itself."
            }
        )
    }
    Block {
        Text("Run the language model on", style = MaterialTheme.typography.titleMedium)
        Segments(listOf(WorksOn.Chip, WorksOn.Processor), if (state.thinksOn == WorksOn.Processor) WorksOn.Processor else WorksOn.Chip, { it.label }, calls.setThinksOn)
        Quiet(
            if (state.thinksOn == WorksOn.Processor) "Replies take longer, but the graphics chip is always free for the characters."
            else "Usually the fastest replies. If the chip can’t load a model, the processor runs it."
        )
    }
    if (state.report.isNotEmpty()) Part("Speed report") {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (line in state.report) Quiet(line, style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = Look.FIGURES))
        }
    }
}

/** So many dots still make a face. */
private const val LEAST_DETAIL = 30f
private const val PORTRAIT = 264

private fun detailed(percent: Int) = if (percent == 100) "Every dot and fibre" else "$percent% of the dots and fibres, a little larger, and lighter to draw"

private val WorksOn.label get() = when (this) {
    WorksOn.Automatic -> "Automatic"
    WorksOn.Processor -> "Processor"
    WorksOn.Chip -> "Graphics chip"
}
