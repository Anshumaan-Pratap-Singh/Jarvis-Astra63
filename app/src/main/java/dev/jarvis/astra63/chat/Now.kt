package dev.jarvis.astra63.chat

import dev.jarvis.astra63.Chip
import dev.jarvis.astra63.Processor
import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.actions.inWords
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.Trial
import dev.jarvis.astra63.look.Mood
import dev.jarvis.astra63.look.Persona
import dev.jarvis.astra63.look.figure.Acting
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.first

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
 * @property asks The owner said what is in [caption], and [words] is the answer to it.
 * @property hears The owner is saying [words] right now.
 * @property greets Nothing has been asked yet.
 * @property writing The model is still adding to [words], so nobody knows yet how long they will be.
 * @property done It worked. If it set an alert, [rings] says when.
 */
internal data class Now(
    val mood: Mood,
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
    val greets: Boolean = false,
    val asks: Boolean = false,
    val hears: Boolean = false,
) {
    /** There is no answer yet, and [words] only say what is going on. */
    val waits get() = asks && live && entry == null && spoken == null && !writing

    /** What is going on, in a few words that always stand in the same place. */
    val standing get() = when {
        waits -> words
        status != null -> status
        else -> when (mood) {
            Mood.Listening -> "Listening"
            Mood.Muted -> "Microphone off"
            Mood.Speaking -> "Speaking"
            Mood.Ringing -> "Ringing"
            Mood.Loading -> "Loading"
            Mood.Thinking, Mood.Searching -> "Thinking"
            Mood.Idle, Mood.Acting, Mood.Error -> "Ready"
        }
    }
}

private val OWN_NAME = Regex("(?<!Apps, )(?<!allow )\\bJarvis\\b")

/**
 * Works out the main screen from the state alone. Whatever needs the owner most comes first.
 *
 * @param fresh The newest request has only just ended, so the screen still shows how.
 */
internal fun ChatState.now(fresh: Boolean, who: Persona = Persona.Iris): Now {
    // Whoever is on speaks of himself by his own name. The app itself is still Jarvis in the phone's settings.
    val notice = notice?.replace(OWN_NAME, who.name)
    val button = when {
        ringing.isNotEmpty() -> Main.StopAlert
        busy || tries -> Main.Stop
        !thinks && visible -> Main.Begin
        (microphone || called) && canHear -> Main.Mute
        else -> Main.Talk
    }
    // What the phone itself does is only a reserve while the PC thinks.
    val loading = if (onPc != null) null else (brain as? BrainState.Loading)?.model?.name
    val failed = if (onPc != null) null else brain as? BrainState.Failed
    val cpu = "Running on the slower CPU, so replies take longer.".takeIf { onPc == null && (brain as? BrainState.Ready)?.backend == "CPU" }
    val rest = when {
        loading != null -> Mood.Loading
        listening -> Mood.Listening
        canHear && !microphone && !called && !awaitsCall -> Mood.Muted
        else -> Mood.Idle
    }
    val sound = when {
        !canHear || !thinks -> null
        listening -> "Listening"
        mayListen -> "Getting ready to listen…"
        awaitsCall -> "Say “Hey ${who.name}”"
        !microphone -> "Microphone off"
        else -> null
    }
    val status = when {
        loading == null -> sound
        listening -> "Listening while $loading loads"
        else -> "Loading $loading…"
    }
    val whileReplying = when {
        !microphone && !called || !canHear -> null
        overhears && (spoken ?: 0) > 0 -> "Talk or tap to interrupt"
        speaks && (spoken ?: 0) > 0 -> "Tap me to interrupt"
        else -> "Not listening while I think"
    }
    // His words appear as he says them, so until then he is still thinking as far as anyone can see.
    val shown = partial.takeUnless { spoken == 0 }.orEmpty()
    val last = entries.lastOrNull()?.takeIf { outcome != null }

    return when {
        ringing.isNotEmpty() -> {
            val alert = ringing.inWords()
            Now(
                Mood.Ringing, alert.words, button, caption = alert.kinds, more = notice, done = true, rings = ringing.first().dueMs, live = true,
            )
        }
        tuning != null && !busy -> tuning.now(button, rest)
        interrupting && heard.isNotEmpty() -> Now(Mood.Listening, heard, button, caption = "Listening", live = true, hears = true)
        // Each of them has the screen to himself while he speaks. Without a voice all of it stays to be read.
        busy && turn?.spoken != null -> turn!!.let {
            val speaks = it.spoken!! > 0
            Now(
                if (speaks) Mood.Speaking else Mood.Thinking, it.words.takeIf { speaks }.orEmpty(), button, caption = it.who, more = notice,
                spoken = it.spoken, status = if (speaks) whileReplying else "Thinking", live = true, writing = request != null && speaks,
            )
        }
        busy && request != null -> Now(
            mood = when {
                partial.isEmpty() && loading != null -> Mood.Loading
                searching || reading != null -> Mood.Searching
                (spoken ?: 0) > 0 -> Mood.Speaking
                else -> Mood.Thinking
            },
            words = shown.ifEmpty { if (loading != null) "Loading $loading…" else if (searching) "Looking it up…" else if (reading != null) "Reading part ${reading.first} of ${reading.second}…" else if (this.slow) "Still thinking…" else "Thinking…" },
            main = button, caption = request, more = notice, spoken = spoken.takeIf { shown.isNotEmpty() },
            status = whileReplying, live = true, writing = shown.isNotEmpty(), asks = true,
        )
        heard.isNotEmpty() -> Now(Mood.Listening, heard, button, caption = "Listening", live = true, hears = true)
        !thinks && visible -> Now(
            Mood.Idle, "Hello, I’m ${who.name}.", button,
            more = "I listen, think and remember on this phone, and what you say stays here. To begin, choose a language model for me to think with.",
        )
        missed != null && !busy -> Now(rest, missed, button, caption = "While you were away", more = notice, status = status, step = Step.GotIt)
        last != null -> Now(
            mood = when {
                busy && outcome is Outcome.Answered -> Mood.Speaking
                !fresh && !busy -> rest
                outcome is Outcome.Failed || outcome is Outcome.TimedOut -> Mood.Error
                outcome is Outcome.Succeeded -> Mood.Acting
                busy -> Mood.Speaking
                else -> rest
            },
            words = last.reply, main = button, caption = last.request, entry = last, asks = true,
            more = listOfNotNull(notice, failed?.message.takeIf { it != last.reply }, cpu).joinToString("\n\n").ifEmpty { null },
            status = if (busy) whileReplying else status,
            step = Step.TryAgain.takeIf { failed != null && !busy },
            spoken = spoken.takeIf { busy },
            done = outcome is Outcome.Succeeded && (fresh || busy), rings = rings,
        )
        failed != null -> Now(Mood.Error, failed.message, button, caption = failed.model.name, more = notice, status = sound, step = Step.TryAgain)
        else -> Now(
            mood = rest,
            words = if (rest == Mood.Muted) "The microphone is off." else "Ready when you are.",
            main = button,
            caption = if (listening && loading == null) "Listening" else "",
            greets = true,
            more = listOfNotNull(notice, cpu, onPc?.let { "I’m thinking with ${it.model} on ${it.name}." }).joinToString("\n\n").ifEmpty { null },
            status = if (loading != null) status else sound?.takeIf { awaitsCall || it.endsWith("…") },
        )
    }
}

/** The search for the fastest setup, and afterwards what it found. */
private fun Tuning.now(button: Main, rest: Mood): Now {
    if (running) return Now(
        Mood.Thinking, if (loading) "Loading my language model…" else "Trying the ${draws.said} for me${thinks?.let { if (it == draws) " and for thinking" else " and the ${it.said} for thinking" }.orEmpty()}…",
        button, caption = "Finding your fastest setup, ${step + 1} of $steps", status = "Keep this screen open", live = true,
    )
    val best = best ?: return Now(Mood.Error, "I couldn’t measure anything.", button, caption = "Finding your fastest setup", more = "Nothing has changed. Keep this screen open while I try, and then start again.", step = Step.GotIt)
    val found = when {
        best.words == null -> "I’m smoothest on the ${best.on}."
        best.drawsOnChip == best.thinksOnChip -> "The ${best.on} is best for both me and my thinking."
        best.eased -> "I think fastest when I move half as often, so I’ll do that while I think."
        else -> "The ${best.on} is best for me, and the ${best.thinks.said} for thinking."
    }
    return Now(
        rest, found, button, caption = "Your fastest setup, now in use",
        more = tried.sortedByDescending { it === best }.joinToString("\n") { it.said }, step = Step.GotIt,
    )
}

private val Trial.on get() = (if (drawsOnChip) WorksOn.Chip else WorksOn.Processor).said

private val Trial.said: String
    get() {
        val pictures = "${pictures.roundToInt()} pictures a second"
        val where = if (eased) " for me at half the pace, ${thinks.said} for thinking" else if (words == null) "" else if (drawsOnChip == thinksOnChip) " for both" else " for me, ${thinks.said} for thinking"
        return "${on.replaceFirstChar(Char::uppercase)}$where: $pictures${words?.let { " and ${it.roundToInt()} words a second${if (waits > 0) String.format(Locale.UK, ", the first after %.1f s", waits) else ""}" }.orEmpty()}."
    }

private val WorksOn?.said get() = if (this == WorksOn.Processor) "processor" else "graphics chip"
