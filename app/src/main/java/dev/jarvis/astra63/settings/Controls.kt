package dev.jarvis.astra63.settings

import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.Chip
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.actions.XiaomiStep
import dev.jarvis.astra63.core.Ears
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.hearing.CallEase
import dev.jarvis.astra63.core.hearing.CallModels
import dev.jarvis.astra63.core.hearing.Callee
import dev.jarvis.astra63.core.hearing.CheckingModels
import dev.jarvis.astra63.core.hearing.FilterModels
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.hearing.SecondHearingModels
import dev.jarvis.astra63.core.hearing.WhenLocked
import dev.jarvis.astra63.core.hearing.WorldHearingModels
import dev.jarvis.astra63.core.images.ImageModels
import dev.jarvis.astra63.core.learning.Learned
import dev.jarvis.astra63.core.memory.MeaningModel
import dev.jarvis.astra63.core.notes.brief
import dev.jarvis.astra63.core.speaking.VoiceModels
import dev.jarvis.astra63.core.things.makersOfThings
import dev.jarvis.astra63.images.MAKES_IMAGES
import dev.jarvis.astra63.images.PhonePainter
import dev.jarvis.astra63.knowledge.Learning
import dev.jarvis.astra63.look.Choice
import dev.jarvis.astra63.look.ChoicePlate
import dev.jarvis.astra63.look.FillSlider
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Opening
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.ProgressPlate
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.VoiceChoices
import dev.jarvis.astra63.look.WritingPlate
import dev.jarvis.astra63.look.YesOrNo
import dev.jarvis.astra63.look.asWords
import dev.jarvis.astra63.look.bytesName
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.withContext

/** What changes [topic]. It opens right under his sentence. */
@Composable
internal fun Controls(topic: Topic, state: SettingsState, alarms: AlarmNeeds, calls: SettingsCalls, remove: (Removal) -> Unit) = when (topic) {
    Topic.Ears -> Extra(
        if (state.hearing) "Your voice is recognised on this phone and never saved." else "Download speech recognition to talk instead of typing. It works without a connection.",
        state.hearing, state.hearingBytes, HearingModels.totalBytes + if (state.hearingBytes == null) SecondHearingModels.totalBytes else 0,
        "Download speech recognition", "Remove speech recognition", state, calls.installHearing, calls.cancel,
    ) { remove(Removal.Hearing) }
    Topic.Wait -> FillSlider("Silence", seconds(state.silenceMs), state.silenceMs.toFloat(), 500f..2_000f, 100f, says = "How long to wait") { calls.setSilence((it / 100).roundToInt() * 100) }
    Topic.Interrupt -> {
        Why("While this is on, the microphone also listens while I speak, but only with the app open in front of you.")
        YesOrNo(state.overhears, calls.setOverhears, "You can", "You can’t")
    }
    Topic.Calls -> Calling(state, alarms, calls)
    Topic.Twice -> Extra(
        if (state.sharpHearing) "I hear each sentence a second time before I answer, and make fewer mistakes." else "A second look at each sentence before I answer makes fewer mistakes. It happens on this phone.",
        state.sharpHearing, state.sharpBytes, SecondHearingModels.totalBytes, "Download sharper hearing", "Remove sharper hearing", state, calls.installSharpHearing, calls.cancel,
    ) { remove(Removal.SharpHearing) }
    Topic.Checked -> Extra(
        if (state.checks) "A second model of another kind hears you as well, and I believe the surer of the two." else "A second model of another kind hears you as well, and I believe the surer of the two. It helps most when you’re further away.",
        state.checks, state.checkingBytes, CheckingModels.totalBytes, "Download the checker", "Remove the checker", state, calls.careful.installChecking, calls.cancel,
    ) { remove(Removal.Checking) }
    Topic.Owner -> OnlyTheOwner(state, calls, remove)
    Topic.Languages -> Extra(
        if (state.worldHearing) "I hear Hindi and many other languages, and answer in the one that you speak." else "Speak Hindi, Spanish, French, German and more. I work out the language by myself, on this phone.",
        state.worldHearing, state.worldBytes, WorldHearingModels.totalBytes, "Download more languages", "Remove the other languages", state, calls.installWorldHearing, calls.cancel,
    ) { remove(Removal.WorldHearing) }
    Topic.Aloud -> YesOrNo(state.aloud, calls.setAloud, "Out loud", "In writing")
    Topic.Opening -> {
        Why("When you ask me something aloud, I say something like “Let’s see” at once, and the answer follows when it’s ready.")
        YesOrNo(state.opens, calls.setOpens, "Say a word", "Stay silent")
    }
    Topic.Voice -> Voices(state, calls, remove)
    Topic.Speed -> {
        FillSlider("Speed", "${number(state.speed)} times", state.speed, 0.8f..1.6f, 0.05f, says = "Speaking speed") { calls.setSpeed((it * 20).roundToInt() / 20f) }
        HearIt(state, calls)
    }
    Topic.Memory -> {
        Why("I remember lasting facts that you tell me. " + if (state.sharing.address == null) "They stay on this phone." else if (state.sharing.onSite) "The main copy is on your website, and this phone follows it." else "A copy is on your server, for the AIs that you let in.")
        Plate("See what I remember", calls.openMemories, Modifier.fillMaxWidth(), Stuff.Solid)
        Extra(
            if (state.meaning) "I can find a memory when you use different words." else "Experimental: I could find a memory when you use different words. It takes more of the phone’s memory.",
            state.meaning, state.meaningBytes, MeaningModel.bytes, "Download better memory search", "Remove better memory search", state, calls.installMeaning, calls.cancel, later = true,
        ) { remove(Removal.Meaning) }
    }
    Topic.Wikipedia -> Wikipedia(state, calls, remove)
    Topic.Web -> WebSearch(state, calls, remove)
    Topic.Learning -> LearningByMyself(state, calls, remove)
    Topic.Email -> Email(state.mail, state.busy, calls.mail)
    Topic.Sharing -> Sharing(state.sharing, state.busy, calls.sharing, { remove(Removal.Occupied) }) { remove(if (state.sharing.onSite) Removal.Leave else Removal.Sharing) }
    Topic.Images -> if (!MAKES_IMAGES) {
        Why("I don’t make images or videos at the moment, so you can free this space. The ones I’ve already made stay in our chat.")
        Plate("Delete the files (${bytesName(state.imageFileBytes)})", { remove(Removal.Images) }, Modifier.fillMaxWidth(), Stuff.Solid, !state.busy)
    } else {
        Extra(
            if (state.images) "Say “Make me an image of a lighthouse in a storm”, then “make it night” or “animate it”. Or ask for a film: “Make a short film about a lonely robot”. It happens on this phone, and nobody else sees it." else "Ask for an image or a film of anything and I’ll make it, on this phone and without a connection. While I use it, it takes another ${bytesName(PhonePainter.PACKED_BYTES)} of storage.",
            state.images, state.imageBytes, ImageModels.totalBytes, "Download image making", "Remove image making", state, calls.installImages, calls.cancel,
        ) { remove(Removal.Images) }
        Why("Graphs, diagrams, 3D pictures and myself I can film without that: “Make a video of the graph”, “Make a video of you saying good night”.", below = true)
        Why("Powered by Stability AI", below = true)
    }
    Topic.Detail -> FillSlider(
        "Detail", if (state.detail == 100) "Every dot" else "${state.detail}%", state.detail.toFloat(), LEAST_DETAIL..100f, 5f, says = "Detail of the faces",
    ) { calls.setDetail(it.roundToInt()) }.also { Why("With fewer dots each one is a little larger, and I’m lighter to draw. I’m up there, so you can see what it does.", below = true) }
    Topic.Drawing -> {
        Why(
            when (state.drawsOn) {
                WorksOn.Automatic -> "The graphics chip draws me, also while I think on it. If I would move less smoothly there, the processor takes over."
                WorksOn.Chip -> "The graphics chip, even if each picture takes it long. Only if my pictures come late does the processor take over for a while."
                WorksOn.Processor -> "Always the processor. I have the graphics chip to think on, all for myself."
            },
        )
        Choice(listOf(WorksOn.Automatic, WorksOn.Chip, WorksOn.Processor), state.drawsOn, { it.label }, calls.setDrawsOn)
        Plate("Find the fastest setup", calls.findFastest, Modifier.fillMaxWidth(), enabled = !state.busy)
        Why("I try each way for a few seconds and keep the one I answer quickest with, as long as I still move evenly. It takes two or three minutes.", below = true)
        for (line in state.report) Quiet(line, Modifier.asWords(), MaterialTheme.typography.bodySmall)
    }
    Topic.Thinking -> {
        Why(
            if (state.thinksOn == WorksOn.Processor) "My answers take longer, but the graphics chip is always free to draw me."
            else "Usually the fastest answers. If the chip can’t load a model, the processor runs it.",
        )
        Choice(listOf(WorksOn.Chip, WorksOn.Processor), if (state.thinksOn == WorksOn.Processor) WorksOn.Processor else WorksOn.Chip, { it.label }, calls.setThinksOn)
    }
    Topic.Test -> {
        Why("I go through the app by myself for a minute and count pictures, and what the processor and the graphics chip do. The result fits on one page, for a screenshot.")
        Plate("Open the speed test", calls.openTest, Modifier.fillMaxWidth(), enabled = !state.busy)
    }
    Topic.Pc -> YourPc(state.pc, state.sharing.address != null, state.busy, calls.pc) { remove(Removal.Pc) }
    Topic.Ringing -> Ringing(alarms, calls)
    Topic.Quick -> QuickOpening(calls.quick)
    Topic.Chat -> {
        Why("Pull down in the chat to read what we said before. My memories stay when you clear it.")
        Plate("Clear this chat", { remove(Removal.Chat) }, Modifier.fillMaxWidth(), enabled = state.exchanges > 0 && !state.busy)
    }
    Topic.Backup -> Backup(state, calls) { remove(Removal.Snapshots) }
    Topic.Licences -> {
        Why("The famous faces come from scans of statues, turned into dots and made to move. Under CC BY 4.0, from sketchfab.com: Abraham Lincoln by Brad Short, Albert Einstein by ewa_podermanska, Charles Darwin by Manun, Benjamin Franklin by Wes Bedrosian, Leonardo da Vinci by Mario Stocco, Shakespeare by Huuxloc, Mozart by pixelsound, Beethoven by Moshe Caine, Napoleon by the Virtual Museums of Małopolska, Socrates by nikolettarok, and Marcus Aurelius and Augustus by Geoffrey Marchal. George Washington is by the Smithsonian Institution (CC0).")
        Why("Powered by Stability AI. This Stability AI Model is licensed under the Stability AI Community License, Copyright © Stability AI Ltd. All Rights Reserved. It is SD-Turbo, made ready for phones by frankdu, with TAESD by Ollin Boer Bohan (MIT) for the last step.")
        MadeBy()
        Why("The memories are drawn with three.js (MIT).")
        Why("The letters are cut from Bricolage Grotesque by Mathieu Triay and Hanken Grotesk by Alfredo Marco Pradil, both under the SIL Open Font License 1.1.")
    }
}

/** So many dots still make a face. */
private const val LEAST_DETAIL = 30f

private val WorksOn.label get() = when (this) {
    WorksOn.Automatic -> "Automatic"
    WorksOn.Processor -> "Processor"
    WorksOn.Chip -> "Graphics chip"
}

/** Who made the things that the ball becomes, a few at a time, because there are more than a thousand. */
@Composable
private fun MadeBy() {
    val all by produceState(emptyList()) { value = withContext(Dispatchers.IO) { makersOfThings() } }
    if (all.isEmpty()) return
    var wanted by rememberSaveable { mutableStateOf("") }
    var shown by rememberSaveable { mutableIntStateOf(MAKERS_AT_ONCE) }
    val found = remember(all, wanted) { all.filter { it.contains(wanted.trim(), ignoreCase = true) } }
    Why("The ${all.size} real things that I can become were made or scanned by the people below, and turned into dots. From sketchfab.com through Objaverse, under CC BY 4.0 (creativecommons.org/licenses/by/4.0) or CC0.")
    WritingPlate(wanted, { wanted = it; shown = MAKERS_AT_ONCE }, "Find a thing or a maker", singleLine = true)
    Why(found.take(shown).joinToString("\n").ifEmpty { "Nothing with that name." }, below = true)
    if (found.size > shown) Plate("Show more", { shown += MAKERS_AT_ONCE }, Modifier.fillMaxWidth().padding(bottom = 12.dp))
}

private const val MAKERS_AT_ONCE = 40

private fun several(count: Int, one: String, many: String) = if (count == 0) null else "$count ${if (count == 1) one else many}"

/** Such as "1 December 2026". */
internal fun day(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK))

/** What a choice means, before it or [below] it. */
@Composable
internal fun Why(text: String, below: Boolean = false) = Quiet(text, Modifier.asWords().padding(top = if (below) 10.dp else 0.dp, bottom = 12.dp))

/** What the plates below are for, when there are several kinds of them. */
@Composable
private fun Part(title: String, text: String? = null) = Column(Modifier.asWords().padding(top = 18.dp, bottom = 10.dp), Arrangement.spacedBy(3.dp)) {
    Text(title, color = Look.line, style = MaterialTheme.typography.titleMedium)
    if (text != null) Quiet(text)
}

/** Something that can be downloaded, is coming, or is here. */
@Composable
private fun Extra(
    text: String, here: Boolean, bytes: Long?, total: Long, get: String, drop: String, state: SettingsState, install: () -> Unit, cancel: () -> Unit, later: Boolean = false, remove: () -> Unit,
) {
    if (later) Spacer(Modifier.height(20.dp))
    Why(text)
    when {
        bytes != null -> Coming(bytes, total, cancel)
        here -> Plate(drop, remove, Modifier.fillMaxWidth(), enabled = !state.busy)
        else -> Plate("$get (${bytesName(total)})", install, Modifier.fillMaxWidth(), if (later) Stuff.Soft else Stuff.Solid, !state.busy)
    }
}

@Composable
private fun Coming(bytes: Long, total: Long, pause: () -> Unit) {
    ProgressPlate("${bytesName(bytes)} of ${bytesName(total)}", "${if (total > 0) bytes * 100 / total else 0}%", if (total > 0) (bytes.toDouble() / total).toFloat() else 0f)
    Plate("Pause download", pause, Modifier.fillMaxWidth())
}

@Composable
private fun OnlyTheOwner(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) {
    if (!state.filters || state.filterBytes != null) return Extra(
        "I can leave out what a television or somebody else says while you speak to me. For that I learn your voice once, on this phone.",
        here = false, state.filterBytes, FilterModels.totalBytes, "Download the filter", "", state, calls.careful.installFilter, calls.cancel,
    ) {}
    Why(if (state.knowsVoice) "I know your voice, and leave out what others say. If I miss your words, let me learn it again." else "Read this aloud, close to the phone and with nobody else speaking:")
    ReadingPlate { Text("“$READ_ALOUD”", Modifier.asWords(), style = MaterialTheme.typography.bodyLarge) }
    val heard = state.learningVoice
    if (heard != null) ProgressPlate("I’m listening", "${(heard * 100).roundToInt()}%", heard)
    else Plate(if (state.knowsVoice) "Learn my voice again" else "Learn my voice", calls.careful.learnVoice, Modifier.fillMaxWidth(), if (state.knowsVoice) Stuff.Soft else Stuff.Solid, !state.busy)
    Why("I don’t keep the recording, only what the filter needs to know your voice. It never leaves this phone.", below = true)
    Plate("Remove the filter", { remove(Removal.Filter) }, Modifier.fillMaxWidth(), enabled = !state.busy)
}

/** About eight seconds, with every kind of sound in it. */
private const val READ_ALOUD = "Good evening. Today I’d like to look at a few graphs, hear a short story about the sea, and find out what the weather will be like in Paris this Thursday."

@Composable
private fun Calling(state: SettingsState, alarms: AlarmNeeds, calls: SettingsCalls) {
    val now = state.calls
    Why("Say “Hey Saraswati”, and then what you want. I answer aloud, also while you use another app. Until then I understand nothing else, and nothing is saved or leaves this phone.")
    if (state.callBytes != null) return Coming(state.callBytes, CallModels.totalBytes, calls.cancel)
    if (!state.callsHere) return Plate("Listen for my name (${bytesName(CallModels.totalBytes)})", calls.call.install, Modifier.fillMaxWidth(), Stuff.Solid, !state.busy)
    YesOrNo(now.on, { on -> if (on) calls.call.install() else calls.call.change(now.copy(on = false)) }, "Listen", "Don’t listen", !state.busy)
    if (!now.on) return
    Why("Android shows its green dot for as long as the microphone is open.", below = true)

    Part("When", "Always costs more battery, because the phone never sleeps deeply. Its own battery page shows how much I use.")
    Column(Modifier.selectableGroup(), Arrangement.spacedBy(Look.gap)) {
        ChoicePlate("Screen on or charging", now.onlyWhenHandy, { calls.call.change(now.copy(onlyWhenHandy = true)) }, "Never in your pocket")
        ChoicePlate("Always", !now.onlyWhenHandy, { calls.call.change(now.copy(onlyWhenHandy = false)) }, "Also with the screen off")
    }
    if (state.callsOpenMs > 60_000) Why("So far the microphone was open for ${lasting(state.callsOpenMs)}, and the processor worked on it for ${lasting(state.callsWorkMs)}.", below = true)

    Part("While the phone is locked")
    Column(Modifier.selectableGroup(), Arrangement.spacedBy(Look.gap)) {
        for (choice in WhenLocked.entries) {
            val (name, about) = when (choice) {
                WhenLocked.Careful -> "Answer, but keep secrets" to "No memories, notes, calendar or emails"
                WhenLocked.Everything -> "Answer everything" to "Anyone nearby can ask about you"
                WhenLocked.Nothing -> "Don’t listen" to "Only when it is unlocked"
            }
            ChoicePlate(name, now.whenLocked == choice, { calls.call.change(now.copy(whenLocked = choice)) }, about)
        }
    }

    Part("After an answer", "I can listen eight seconds longer, so that you needn’t say my name again.")
    YesOrNo(now.goesOn, { calls.call.change(now.copy(goesOn = it)) }, "Listen on", "Wait for my name")

    Part("How easily I hear it", "Easily also means that I sometimes come when nobody called.")
    Choice(CallEase.entries, now.ease, { it.label }, { calls.call.change(now.copy(ease = it)) })

    Part("Which listener decides", "The new one misses far fewer calls. In an hour or two of talk without a break it may come once when nobody called. The old one hardly ever does.")
    YesOrNo(now.judged, { calls.call.change(now.copy(judged = it)) }, "The new one", "The old one")

    Part("Your way of saying it", "If I miss my name, press this and say the call once. Three times is best.")
    for (callee in Callee.entries) Plate(callee.call, { calls.call.teach(callee) }, Modifier.fillMaxWidth(), enabled = !state.busy, says = "Teach me how you say “${callee.call}”")
    if (now.own.isNotEmpty()) Plate("Forget how I say it", calls.call.forget, Modifier.fillMaxWidth(), enabled = !state.busy)

    if (!alarms.opensAnywhere) {
        Part("Opening things for you", "“Hey Saraswati, open Spotify” only works from another app once Android lets me show something over it.")
        Plate("Allow it in Android", calls.call.openAnywhere, Modifier.fillMaxWidth())
    }
    if (XiaomiStep.Battery in alarms.xiaomi) {
        Part("On Xiaomi phones", "Your phone stops me after a while unless you choose “No restrictions” in my battery settings. After a restart, open me once.")
        Plate("Open the settings", { calls.open(XiaomiStep.Battery) }, Modifier.fillMaxWidth())
    }
}

private val CallEase.label get() = when (this) {
    CallEase.Strict -> "Strictly"
    CallEase.Normal -> "Normally"
    CallEase.Easy -> "Easily"
}

/** Such as "2 h 5 min". */
internal fun lasting(ms: Long): String {
    val minutes = ms / 60_000
    return when {
        minutes < 1 -> "${ms / 1000} s"
        minutes < 60 -> "$minutes min"
        else -> "${minutes / 60} h ${minutes % 60} min"
    }
}

@Composable
private fun HearIt(state: SettingsState, calls: SettingsCalls) {
    Plate("Hear the voice", calls.tryVoice, Modifier.fillMaxWidth(), enabled = !state.busy)
    state.voice?.let { Why(it, below = true) }
}

@Composable
private fun Voices(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) {
    VoiceChoices(state.chosen, calls.choose)
    if (!state.moreVoices) {
        Extra(
            "Until you download them, Iris, Plato and Brahma are only your phone’s own voice, as near as it gets. The real ones are free, run on this phone and work offline.",
            false, state.voiceBytes, VoiceModels.totalBytes, "Download the real voices", "", state, calls.installVoices, calls.cancel,
        ) {}
        HearIt(state, calls)
        return
    }
    HearIt(state, calls)
    Plate("Remove the extra voices", { remove(Removal.Voices) }, Modifier.fillMaxWidth(), enabled = !state.busy)
}

@Composable
private fun Wikipedia(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) {
    val pack = state.pack
    Why(if (pack != null) "On this phone: ${pack.describe()}." else "I could answer factual questions from it without a connection. Use Wi-Fi.")
    val bytes = state.packBytes
    if (bytes != null) Coming(bytes, state.packTotal() ?: bytes, calls.cancel)
    else {
        state.unfinished?.let { Plate("Resume: ${it.describe()}", { calls.install(it) }, Modifier.fillMaxWidth(), Stuff.Solid, !state.busy) }
        for (offer in state.offers) Plate(offer.describe(), { calls.install(offer) }, Modifier.fillMaxWidth(), enabled = !state.busy)
        if (state.offers.isEmpty()) {
            Plate(if (pack == null) "See packs and sizes" else "Check for a newer pack", calls.findPacks, Modifier.fillMaxWidth(), if (pack == null && state.unfinished == null) Stuff.Solid else Stuff.Soft, !state.busy)
        }
        if (pack != null || state.unfinished != null) Plate("Remove Wikipedia", { remove(Removal.Pack) }, Modifier.fillMaxWidth(), enabled = !state.busy)
    }
    Why("Text from Wikipedia contributors, CC BY-SA 4.0, packaged by Kiwix.", below = true)
}

@Composable
private fun WebSearch(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) {
    var key by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    Why("Free, with no account. Only a short query goes to Tavily, Firecrawl or Wikipedia, or a town’s name to Open-Meteo, never your chat or memories.")
    YesOrNo(state.webSearch, calls.setWebSearch, "When needed", "Never")
    if (state.hasKey) Plate("Remove your Tavily key", { remove(Removal.Key) }, Modifier.fillMaxWidth(), enabled = !state.busy)
    else if (adding) {
        WritingPlate(
            key, { key = it }, "Tavily key", singleLine = true, hide = PasswordVisualTransformation(),
            keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
        )
        Plate("Save key", { calls.saveKey(key); key = ""; adding = false }, Modifier.fillMaxWidth(), Stuff.Live, key.isNotBlank() && !state.busy)
    } else Plate("Add your own Tavily key for more searches", { adding = true }, Modifier.fillMaxWidth(), enabled = !state.busy)
}

@Composable
private fun LearningByMyself(state: SettingsState, calls: SettingsCalls, remove: (Removal) -> Unit) {
    Why("While your phone charges on Wi-Fi at night, I read about the things you asked about, then what lies near them, and save the pages here.")
    YesOrNo(state.learning, calls.setLearning, "Learn at night", "Don’t learn")
    Why("I use only Wikipedia and its sister sites, MedlinePlus and GOV.UK. They see the topics I look up, never your chat or memories.", below = true)
    val learned = state.learned?.takeIf { it.pages > 0 }
    if (state.learning) {
        Part("Space it may use", learned?.let { "${bytesName(it.bytes)} so far" })
        Choice(Learning.LIMITS, state.learningLimit, { "$it GB" }, calls.setLearningLimit)
        Plate("Learn a little now", calls.learnNow, Modifier.fillMaxWidth(), enabled = !state.busy)
    }
    if (learned != null) {
        Plate("See what I learned", calls.openLearned, Modifier.fillMaxWidth(), Stuff.Solid)
        Plate("Delete everything it learned", { remove(Removal.Learned) }, Modifier.fillMaxWidth(), enabled = !state.busy)
    }
    Why("Text from the Wikimedia sites is by their contributors, CC BY-SA 4.0. GOV.UK text is under the Open Government Licence v3.0. Health summaries are from MedlinePlus.gov.", below = true)
}

@Composable
private fun Email(signedIn: Boolean, busy: Boolean, calls: MailCalls) {
    if (signedIn) {
        Why("Google doesn’t let me send, change or delete anything. Ask “any new emails?”, “did Sam reply?” or “read the latest one”. Emails go from Google to this phone and nowhere else. If Google won’t give them out, switch Gmail on for this app on its Gmail page.")
        Plate("Open the Gmail page", calls.openGmail, Modifier.fillMaxWidth())
        Plate("Sign out", calls.signOut, Modifier.fillMaxWidth(), enabled = !busy)
        return
    }
    Why("I can read it when you ask about it. Google won’t let me send, change or delete anything. Because this app isn’t in a shop, you first tell Google about it, once.")
    Part("1. Tell Google about this app", "Open Google’s page, choose Android, paste the app’s name and its fingerprint, and continue.")
    Plates {
        Plate("Copy the name", calls.copyName)
        Plate("Copy the fingerprint", calls.copyFingerprint)
    }
    Plate("Open Google’s page", calls.openApp, Modifier.fillMaxWidth())
    Part("2. Switch Gmail on for it", "Choose the same project at the top of the page, then press Enable.")
    Plate("Open the Gmail page", calls.openGmail, Modifier.fillMaxWidth())
    Part("3. Sign in", "Use the same Google account. Google may need a few minutes after step 2.")
    Plate("Sign in with Google", calls.signIn, Modifier.fillMaxWidth(), Stuff.Solid, !busy)
}

/** So many are named before the owner says yes or no to all of them. */
private const val MOST_LISTED = 50

@Composable
private fun Sharing(state: SharingState, busy: Boolean, calls: SharingCalls, startAfresh: () -> Unit, stop: () -> Unit) {
    if (state.address == null) {
        var address by remember { mutableStateOf("") }
        Why(
            "Claude and other AIs could search your memories and notes, see your categories, pictures, PDFs and sketches, and add to, sort or change them when you ask, from anywhere. For that, a copy of all of them goes to a server of your own at Vercel. " +
                "Vercel, and every AI that you let in, can read it.",
        )
        Part("1. Make the server", "Vercel opens with everything filled in. Add the free Turso database, choose a place in Europe, and press Deploy.")
        Plate("Open Vercel", calls.openVercel, Modifier.fillMaxWidth(), enabled = !busy)
        Part("2. Start sharing", "Paste the server’s address. It ends in “vercel.app”. If your website already has your memories, open it, go to Controls, press “Connect a phone”, and paste the line that it shows.")
        WritingPlate(address, { address = it }, "Address", singleLine = true, keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
        Plate("Start sharing", { calls.start(address) }, Modifier.fillMaxWidth(), Stuff.Solid, address.isNotBlank() && !busy)
        if (state.occupied != null) {
            Part("The server has other memories", "They were sent before Saraswati was set up on this phone, and I can’t open them. An AI that you let in earlier may still read them. If you miss any here, restore a backup or copy them from there first.")
            Plate("Delete them and start afresh", startAfresh, Modifier.fillMaxWidth(), enabled = !busy)
        }
        return
    }
    val made = state.newKey
    if (made != null) {
        Part("The key for ${made.name}", "Copy it now, because I won’t show it again. In ${made.name}, add a custom connector with the address, and choose an API key sent as Bearer.")
        Plates {
            Plate("Copy the key", calls.copyKey, stuff = Stuff.Solid)
            Plate("Copy the address", calls.copyAddress)
        }
        Plate("Done", calls.hideKey, Modifier.fillMaxWidth())
        return
    }
    for ((source, all) in state.asked.filter { it.request.text == null }.groupBy { it.request.source }) if (all.size > 1) {
        Part("$source wants to delete ${all.size} memories", all.take(MOST_LISTED).joinToString("\n") { "• ${brief(it.note.title ?: it.note.text, 120)}" } + if (all.size > MOST_LISTED) "\n…and ${all.size - MOST_LISTED} more" else "")
        Why("I delete nothing of this unless you say yes.")
        Plates {
            Plate("Yes, delete all ${all.size}", { calls.answerAll(all, true) }, stuff = Stuff.Solid, enabled = !busy)
            Plate("No, keep them", { calls.answerAll(all, false) }, enabled = !busy)
        }
    }
    val alone = state.asked.filter { one -> one.request.text != null || state.asked.count { it.request.text == null && it.request.source == one.request.source } == 1 }
    for (one in alone) {
        val text = one.request.text
        val now = "“${brief(one.note.title ?: one.note.text, 300)}”"
        if (text == null) Part("${one.request.source} asks me to forget", now)
        else Part("${one.request.source} asks me to correct", "Now: $now\n\nNew: “$text”")
        Plates {
            Plate(if (text == null) "Forget it" else "Correct it", { calls.answer(one, true) }, stuff = Stuff.Solid, enabled = !busy)
            Plate("Leave it", { calls.answer(one, false) }, enabled = !busy)
        }
    }
    if (state.onSite) Why("Your website holds the main copy of your memories, and this phone follows it each time you open or leave Saraswati. You can do everything there without the app: add, change and delete, let AIs in, and bring back a backup. It also takes over what you change here.")
    else Why("The server’s copy follows this phone each time you open or leave Saraswati, so what you forget here goes there too. That includes your sketches, pictures and the first 40 pages of each PDF, with everything that can be read on them.")
    for (guest in state.guests) {
        val used = guest.usedAtMs?.let { "Last used: ${DateUtils.getRelativeTimeSpanString(it)}" } ?: "Not used yet"
        Part(guest.name, "${if (guest.mayAdd) "Can read, add and change, and delete up to four a day without asking" else "Can only read"}. $used.")
        Plate("Cancel ${guest.name}’s key", { calls.cancel(guest) }, Modifier.fillMaxWidth(), enabled = !busy)
    }
    var name by remember(state.guests) { mutableStateOf("") }
    var mayAdd by remember { mutableStateOf(true) }
    Part("Let another AI in")
    WritingPlate(name, { name = it }, "Its name", singleLine = true, hint = "Its name, such as Claude")
    YesOrNo(mayAdd, { mayAdd = it }, "Read and change", "Only read")
    if (mayAdd) Why("It can add, change and delete memories when you tell it to. From five deletions a day on, I ask you first.")
    Plates {
        Plate("Make a key", { calls.allow(name, mayAdd) }, stuff = Stuff.Solid, enabled = name.isNotBlank() && !busy)
        Plate("Copy the address", calls.copyAddress)
    }
    Spacer(Modifier.height(20.dp))
    Plate(if (state.onSite) "Disconnect this phone" else "Stop sharing", stop, Modifier.fillMaxWidth(), enabled = !busy)
}

@Composable
private fun Ringing(alarms: AlarmNeeds, calls: SettingsCalls) {
    if (alarms.missing.isEmpty()) Why("Android allows me to ring.")
    for (need in alarms.missing) {
        Part(need.title, need.explanation)
        Plate("Allow", { calls.allow(need) }, Modifier.fillMaxWidth(), Stuff.Solid, says = need.title)
    }
    if (alarms.xiaomi.isEmpty()) return
    Part("On Xiaomi phones", "They also need these. I can’t see whether they are on, so check each one.")
    for (step in alarms.xiaomi) {
        Part(step.title, step.instruction)
        Plate("Open", { calls.open(step) }, Modifier.fillMaxWidth(), says = "Open: ${step.title}")
    }
}

@Composable
private fun QuickOpening(calls: QuickCalls) {
    Why("Hold the app’s icon to talk or type at once. Or put me somewhere closer.")
    calls.addWidget?.let { Plate("Add a widget to the home screen", it, Modifier.fillMaxWidth()) }
    calls.addTile?.let { Plate("Add a tile to the quick settings", it, Modifier.fillMaxWidth()) }
        ?: Why("For a tile, pull down the quick settings, tap Edit, and drag “Talk to Saraswati” in.", below = true)
    Part("With the assistant gesture", "Choose Saraswati as the phone’s digital assistant app. I then replace Gemini or Google there.")
    Plate("Choose the assistant app", calls.chooseAssistant, Modifier.fillMaxWidth())
}

@Composable
private fun Backup(state: SettingsState, calls: SettingsCalls, removeSnapshots: () -> Unit) {
    if (state.snapshots.isNotEmpty()) {
        Why("Once a month I keep how my memories and your notes are, for a year. So what you delete or change by mistake can come back. What you ask me to forget goes from here too.")
        var chosen by remember { mutableStateOf<Long?>(null) }
        for (one in state.snapshots) {
            val open = one.takenAtMs == chosen
            ChoicePlate(day(one.takenAtMs), open, { chosen = one.takenAtMs.takeUnless { open } }, listOfNotNull(several(one.notes, "note", "notes"), several(one.memories, "memory", "memories")).joinToString(" and "))
            if (open) Plate("Bring back what is missing since", { chosen = null; calls.bringBack(one) }, Modifier.fillMaxWidth(), Stuff.Solid, enabled = !state.busy)
        }
        Why("An earlier version of one note is on its own page, under Memories.", below = true)
        Plate("Delete the snapshots", removeSnapshots, Modifier.fillMaxWidth(), enabled = !state.busy)
    }
    Part(
        "After a new installation",
        "If Google’s backup is on in your phone’s settings and your phone has a screen lock, Android keeps what I remember, your notes with the newest 20 MB of their PDFs and pictures, and the key to your own server in your Google account. " +
            "When you delete me and install me again, they come back by themselves. It’s encrypted with your screen lock. Our chat isn’t in it.",
    )
    Why((state.cloudTakenAtMs?.let { "Android last took a copy on ${day(it)}." } ?: "Android hasn’t taken a copy yet.") + " It does so about once a day, while the phone rests on Wi-Fi.")
    var password by remember { mutableStateOf("") }
    Part("A backup", "The snapshots are lost with your phone, and a backup isn’t. It is one .zip file with our chat, what I remember, and your notes with their PDFs and pictures, wherever you choose. Models, settings and your Tavily key aren’t in it.")
    WritingPlate(
        password, { password = it }, "Password (optional)", singleLine = true, hide = PasswordVisualTransformation(),
        keyboard = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
    )
    Plates {
        Plate("Save a backup", { calls.saveBackup(password); password = "" }, stuff = Stuff.Solid, enabled = !state.busy)
        Plate("Share a backup", { calls.shareBackup(password); password = "" }, enabled = !state.busy)
    }
    Plate("Restore a backup", { calls.restoreBackup(password); password = "" }, Modifier.fillMaxWidth(), enabled = !state.busy)
    Why(if (password.isEmpty()) "Without a password, anyone with the file can read it." else "Nobody can open the file without this password, and it can’t be recovered.", below = true)
    Why("I can restore any .zip that I saved, and the .jarvis files from before. Restoring adds to what is here and deletes nothing. It also brings back anything you’ve deleted since the backup.")
}
