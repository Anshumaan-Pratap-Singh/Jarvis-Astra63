package dev.jarvis.astra63.chat

import dev.jarvis.astra63.actions.inWords
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.look.LineMode

/** What the wide button at the bottom does. */
internal enum class Main(val label: String) {
    Begin("Choose a model"), Talk("Talk"), Mute("Mute"), Stop("Stop"), StopAlert("Stop alert"),
}

/** A smaller step that the words on the screen ask for. */
internal enum class Step(val label: String) { TryAgain("Try again"), GotIt("Got it") }

/**
 * What the main screen says and shows.
 *
 * @property caption Small words above: usually what the owner asked.
 * @property words The large words.
 * @property more Smaller words below, such as a problem that isn't the reply.
 * @property status A few words by the buttons about what is going on, when nothing else says so.
 * @property entry The finished exchange that [words] come from.
 * @property live It is happening now, so an owner who was reading earlier exchanges should see it.
 * @property writing The model is still adding to [words], so nobody knows yet how long they will be.
 * @property done The circle holds the result, or the time in [rings].
 */
internal data class Now(
    val line: LineMode,
    val words: String,
    val main: Main,
    val caption: String = "",
    val more: String? = null,
    val status: String? = null,
    val step: Step? = null,
    val entry: ChatEntry? = null,
    val spoken: Int? = null,
    val done: Boolean = false,
    val rings: Long? = null,
    val live: Boolean = false,
    val writing: Boolean = false,
)

/**
 * Works out the main screen from the state alone. Whatever needs the owner most comes first.
 *
 * @param fresh The newest request has only just ended, so the line still shows how.
 */
internal fun ChatState.now(fresh: Boolean): Now {
    val button = when {
        ringing.isNotEmpty() -> Main.StopAlert
        busy -> Main.Stop
        chosen == null && visible -> Main.Begin
        microphone && canHear -> Main.Mute
        else -> Main.Talk
    }
    val loading = (brain as? BrainState.Loading)?.model?.name
    val failed = brain as? BrainState.Failed
    val cpu = "Running on the slower CPU, so replies take longer.".takeIf { (brain as? BrainState.Ready)?.backend == "CPU" }
    val rest = when {
        loading != null -> LineMode.Loading
        listening -> LineMode.Listening
        canHear && !microphone -> LineMode.Muted
        else -> LineMode.Idle
    }
    val sound = when {
        !canHear || chosen == null -> null
        listening -> "Listening"
        mayListen -> "Getting ready to listen…"
        !microphone -> "Microphone off"
        else -> null
    }
    val status = when {
        loading == null -> sound
        listening -> "Listening while $loading loads"
        else -> "Loading $loading…"
    }
    val last = entries.lastOrNull()?.takeIf { outcome != null }

    return when {
        ringing.isNotEmpty() -> {
            val alert = ringing.inWords()
            Now(
                LineMode.Ringing, alert.words, button, caption = alert.kinds, more = notice, done = true, rings = ringing.first().dueMs, live = true,
            )
        }
        busy && request != null -> Now(
            line = when {
                partial.isEmpty() && loading != null -> LineMode.Loading
                (spoken ?: 0) > 0 -> LineMode.Speaking
                else -> LineMode.Thinking
            },
            words = partial.ifEmpty { if (loading != null) "Loading $loading…" else if (this.slow) "Still thinking…" else "Thinking…" },
            main = button, caption = request, more = notice, spoken = spoken.takeIf { partial.isNotEmpty() },
            status = "Not listening while I reply".takeIf { microphone && canHear }, live = true, writing = partial.isNotEmpty(),
        )
        heard.isNotEmpty() -> Now(LineMode.Listening, heard, button, caption = "Listening", live = true)
        chosen == null && visible -> Now(
            LineMode.Loading, "Hello, I’m Jarvis.", button,
            more = "I listen, think and remember on this phone, and what you say stays here. To begin, choose a language model for me to think with.",
        )
        missed != null && !busy -> Now(rest, missed, button, caption = "While you were away", more = notice, status = status, step = Step.GotIt)
        last != null -> Now(
            line = when {
                busy && outcome is Outcome.Answered -> LineMode.Speaking
                !fresh && !busy -> rest
                outcome is Outcome.Failed || outcome is Outcome.TimedOut -> LineMode.Error
                outcome is Outcome.Succeeded -> LineMode.Acting
                busy -> LineMode.Speaking
                else -> rest
            },
            words = last.reply, main = button, caption = last.request, entry = last,
            more = listOfNotNull(notice, failed?.message.takeIf { it != last.reply }, cpu).joinToString("\n\n").ifEmpty { null },
            status = if (busy) "Not listening while I reply".takeIf { microphone && canHear } else status,
            step = Step.TryAgain.takeIf { failed != null && !busy },
            spoken = spoken.takeIf { busy },
            done = outcome is Outcome.Succeeded && (fresh || busy), rings = rings,
        )
        failed != null -> Now(LineMode.Error, failed.message, button, caption = failed.model.name, more = notice, status = sound, step = Step.TryAgain)
        else -> Now(
            line = rest,
            words = if (rest == LineMode.Muted) "The microphone is off." else "Ready when you are.",
            main = button,
            caption = if (listening && loading == null) "Listening" else "",
            more = listOfNotNull(notice, cpu).joinToString("\n\n").ifEmpty { null },
            status = if (loading != null) status else sound?.takeIf { it.endsWith("…") },
        )
    }
}
