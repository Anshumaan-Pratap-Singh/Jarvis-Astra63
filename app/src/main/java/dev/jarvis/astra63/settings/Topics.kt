package dev.jarvis.astra63.settings

import dev.jarvis.astra63.Chip
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.core.Ears
import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.actions.Phone
import dev.jarvis.astra63.core.hearing.CallModels
import dev.jarvis.astra63.core.hearing.CheckingModels
import dev.jarvis.astra63.core.hearing.FilterModels
import dev.jarvis.astra63.core.hearing.HearingModels
import dev.jarvis.astra63.core.hearing.SecondHearingModels
import dev.jarvis.astra63.core.hearing.WorldHearingModels
import dev.jarvis.astra63.core.images.ImageModels
import dev.jarvis.astra63.core.knowledge.PackOffer
import dev.jarvis.astra63.core.learning.Progress
import dev.jarvis.astra63.core.looks.Looks
import dev.jarvis.astra63.core.memory.MeaningModel
import dev.jarvis.astra63.core.sharing.Sharing
import dev.jarvis.astra63.core.speaking.ChosenVoice
import dev.jarvis.astra63.core.speaking.VoiceModels
import dev.jarvis.astra63.knowledge.Learning
import dev.jarvis.astra63.look.Said
import dev.jarvis.astra63.images.MAKES_IMAGES
import dev.jarvis.astra63.look.bytesName
import java.util.Locale

/** What the settings are about. */
internal enum class About(val title: String) { Hearing("How I hear you"), Voice("How I speak"), Knowing("What I know"), Making("What I make"), Looks("How I move"), Computer("On your PC"), Phone("On this phone") }

/** Everything that can be set. He says each of them in one sentence. */
internal enum class Topic(val about: About, val title: String) {
    Ears(About.Hearing, "Hearing"), Wait(About.Hearing, "How long I wait"), Interrupt(About.Hearing, "Interrupting me"),
    Calls(About.Hearing, "Being called"),
    Twice(About.Hearing, "Sharper hearing"), Checked(About.Hearing, "Checking what I heard"), Owner(About.Hearing, "Only your voice"),
    Languages(About.Hearing, "Languages"),
    Aloud(About.Voice, "Speaking aloud"), Opening(About.Voice, "While I think"), Voice(About.Voice, "Voice"), Speed(About.Voice, "Speaking speed"),
    Memory(About.Knowing, "Memory"), Wikipedia(About.Knowing, "Wikipedia"), Web(About.Knowing, "Web search"),
    Learning(About.Knowing, "Learning at night"), Email(About.Knowing, "Gmail"), Sharing(About.Knowing, "Other AIs"),
    Images(About.Making, "Making images"),
    Detail(About.Looks, "How many dots we show"), Drawing(About.Looks, "What draws us"), Thinking(About.Looks, "What I think on"), Test(About.Looks, "Speed test"),
    Pc(About.Computer, "Your PC"),
    Ringing(About.Phone, "Timers and alarms"), Quick(About.Phone, "Quick ways in"),
    Chat(About.Phone, "Our chat"), Backup(About.Phone, "Backup"), Licences(About.Phone, "Licences");

    /** Some of them only make sense once there is something to set. */
    fun shows(state: SettingsState) = when (this) {
        Wait, Interrupt, Calls, Twice, Languages -> state.hearing && state.hearingBytes == null
        Opening -> state.hearing && state.hearingBytes == null && state.aloud && state.moreVoices
        Checked, Owner -> state.hearing && state.sharpHearing && state.sharpBytes == null
        // While he makes none, only for as long as there is something to delete.
        Images -> MAKES_IMAGES || state.imageFileBytes > 0
        else -> true
    }
}

/** How [topic] stands right now, in his words. */
internal fun SettingsState.says(topic: Topic, alarms: AlarmNeeds): Said {
    val coming = downloading(topic)?.let { (done, total) -> "${done * 100 / total}% downloaded" }
    return when (topic) {
        Topic.Ears -> if (coming != null) Said("My hearing is ", coming) else if (hearing) Said("I can ", "hear you") else Said("I ", "can’t hear you", " yet.")
        Topic.Wait -> Said("When you stop talking, I wait ", seconds(silenceMs), " before I answer.")
        Topic.Interrupt -> Said("You ", if (overhears) "can" else "can’t", " interrupt me by talking.")
        Topic.Calls -> if (coming != null) Said("The ear for my name is ", coming) else Said("I ", if (calls.on) "listen" else "don’t listen", " for my name.")
        Topic.Twice -> if (coming != null) Said("My second pair of ears is ", coming) else Said("I listen to each sentence ", if (sharpHearing) "twice" else "once", if (sharpHearing) ", to get it right." else "")
        Topic.Checked -> if (coming != null) Said("The checker is ", coming) else Said("What I heard is ", if (checks) "checked" else "not checked", " by a second model.")
        Topic.Owner -> if (coming != null) Said("The filter for your voice is ", coming) else Said("I listen to ", if (filters && knowsVoice) "only you" else "everyone I hear")
        Topic.Languages -> if (coming != null) Said("More languages are ", coming) else Said("I understand ", if (worldHearing) "Hindi and many more" else "only English")
        Topic.Aloud -> if (aloud) Said("I say my answers ", "out loud") else Said("I give my answers ", "in writing")
        Topic.Opening -> Said("While I think, I ", if (opens) "say a word first" else "stay silent")
        Topic.Voice -> when {
            coming != null -> Said("My voice is ", coming)
            !moreVoices || chosen == ChosenVoice.System -> Said("I speak with ", "the phone’s voice")
            else -> Said("I speak with ", "${chosen.name}’s voice")
        }
        Topic.Speed -> Said("I talk ", if (speed == 1f) "at normal speed" else "${number(speed)} times as fast")
        Topic.Memory -> if (coming != null) Said("Better memory search is ", coming) else Said("I find memories by ", if (meaning) "what they mean" else "their words")
        Topic.Wikipedia -> if (coming != null) Said("Wikipedia is ", coming) else Said("Without a connection, I ", if (pack != null) "have" else "don’t have", " Wikipedia.")
        Topic.Web -> Said("I ", if (webSearch) "may" else "may not", " search the web for you.")
        Topic.Learning -> Said("At night I ", if (learning) "read and learn" else "don’t learn", if (learned != null && learned.pages > 0) ". I know ${learned.named()} so far." else " by myself.")
        Topic.Email -> Said("I ", if (mail) "can" else "can’t", " read your Gmail.")
        Topic.Sharing -> when {
            sharing.address == null -> Said("I ", "don’t share", " your memories with other AIs.")
            sharing.asked.isNotEmpty() -> Said("Another AI wants to ", "delete or change", " something. Have a look.")
            sharing.guests.isEmpty() && sharing.onSite -> Said("The main copy of your memories is ", "on your website")
            sharing.guests.isEmpty() -> Said("I share your memories with ", "nobody yet")
            else -> Said("I share your memories with ", if (sharing.guests.size < 3) sharing.guests.joinToString(" and ") { it.name } else "${sharing.guests.size} other AIs")
        }
        Topic.Images -> if (!MAKES_IMAGES) Said("The files for making images take up ", bytesName(imageFileBytes)) else if (coming != null) Said("What I need for images is ", coming) else Said("I ", if (images) "can" else "can’t", if (images) " make images for you." else " make images yet.")
        Topic.Detail -> Said("I show you ", if (detail == 100) "every dot" else "$detail% of my dots")
        Topic.Drawing -> Said("I’m drawn by ", when (drawsOn) {
            WorksOn.Automatic -> "whatever is free"
            WorksOn.Chip -> "the graphics chip"
            WorksOn.Processor -> "the processor"
        })
        Topic.Thinking -> Said("I think on ", if (thinksOn == WorksOn.Processor) "the processor" else "the graphics chip")
        Topic.Test -> Said("I can measure ", "how smoothly I run", " on this phone.")
        Topic.Pc -> pc.says()
        Topic.Ringing -> when (val missing = alarms.missing.size) {
            0 -> Said("I ", "can ring", " for timers and alarms.")
            1 -> Said("Before I can ring, Android has to allow ", "one thing")
            else -> Said("Before I can ring, Android has to allow ", "$missing things")
        }
        Topic.Quick -> Said("You can open me ", "in one touch")
        Topic.Chat -> if (exchanges == 0) Said("We ", "haven’t talked", " yet.") else Said("This phone keeps ", if (exchanges == 1) "one question" else "$exchanges questions", ", with my answers.")
        Topic.Backup -> if (snapshots.isEmpty()) Said("You can ", "save or restore", " our chat and my memories.") else Said("I kept how things were on ", day(snapshots[0].takenAtMs), ", in case you lose something.")
        Topic.Licences -> Said("I’m based on ", "other people’s work")
    }
}

internal fun number(value: Float) = String.format(Locale.UK, "%.2f", value).trimEnd('0').trimEnd('.')

/** Such as "0.7 seconds". */
internal fun seconds(ms: Int) = "${number(ms / 1000f)} ${if (ms == 1000) "second" else "seconds"}"

/** What is being downloaded for a topic: the bytes that are here, and all of them. */
internal fun SettingsState.downloading(topic: Topic): Pair<Long, Long>? = when (topic) {
    Topic.Ears -> hearingBytes?.to(HearingModels.totalBytes)
    Topic.Twice -> sharpBytes?.to(SecondHearingModels.totalBytes)
    Topic.Checked -> checkingBytes?.to(CheckingModels.totalBytes)
    Topic.Owner -> filterBytes?.to(FilterModels.totalBytes)
    Topic.Languages -> worldBytes?.to(WorldHearingModels.totalBytes)
    Topic.Images -> imageBytes?.to(ImageModels.totalBytes)
    Topic.Calls -> callBytes?.to(CallModels.totalBytes)
    Topic.Voice -> voiceBytes?.to(VoiceModels.totalBytes)
    Topic.Memory -> meaningBytes?.to(MeaningModel.bytes)
    Topic.Wikipedia -> packBytes?.let { bytes -> packTotal()?.let { bytes to it } }
    else -> null
}

/** The size of the pack that is being downloaded. */
internal fun SettingsState.packTotal() =
    packBytes?.let { bytes -> (offers + listOfNotNull(unfinished)).firstOrNull { it.file.bytes >= bytes }?.file?.bytes }

internal fun PackOffer.describe() = "${if (fullArticles) "Full articles" else "Introductions only"}, ${bytesName(file.bytes)}, $month"

/** How many pages Jarvis has learned. */
internal fun Progress.named() = "${String.format(Locale.UK, "%,d", pages)} ${if (pages == 1) "page" else "pages"}"
