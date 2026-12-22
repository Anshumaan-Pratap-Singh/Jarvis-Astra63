package dev.jarvis.astra63.core.actions

import java.time.Duration
import java.time.ZonedDateTime

/** What Jarvis understood. Null, wherever one of these is expected, means "not a command". */
internal sealed interface Meaning

/** Jarvis needs one more detail. [reply] returns null when the next words don't answer the question. */
internal class Question(val text: String, val reply: (Spoken, ZonedDateTime) -> Meaning?) : Meaning

/** A clear request that Jarvis can't or won't carry out. */
internal data class Refusal(val text: String) : Meaning

/** Commands marked `sure = false` are only commands if they fit what the phone is doing. */
internal sealed interface Command : Meaning {
    data class Set(val kind: AlertKind, val due: Due, val label: String? = null) : Command
    data class Cancel(val kind: AlertKind?, val which: Which, val quiet: Boolean = false) : Command
    data class CancelThese(val ids: List<Long>) : Command
    data class Show(val kind: AlertKind?, val next: Boolean = false) : Command
    data class TimeLeft(val kind: AlertKind?, val label: String? = null, val sure: Boolean = true) : Command
    data object StopRinging : Command
    data class Snooze(val length: Duration?, val sure: Boolean = true) : Command

    data class OpenApp(val name: String, val sure: Boolean = true) : Command
    data class Launch(val app: InstalledApp) : Command
    data class OpenPanel(val panel: Panel) : Command
    data class Torch(val on: Boolean) : Command
    data class SetVolume(val percent: Int) : Command
    data class ChangeVolume(val by: Int) : Command
    data class Mute(val on: Boolean) : Command
    data class Media(val key: MediaKey, val sure: Boolean = true) : Command

    data object TellTime : Command
    data class TellDate(val daysAhead: Long = 0) : Command
}

internal sealed interface Due {
    data class After(val length: Duration) : Due
    data class At(val time: ZonedDateTime, val note: String? = null) : Due
}

/** Which timer, alarm or reminder the owner means. Empty means "the only one". */
internal data class Which(
    val all: Boolean = false,
    val first: Boolean = false,
    val last: Boolean = false,
    val time: SpokenWhen? = null,
    val label: String? = null,
) {
    val open get() = this == Which()
}
