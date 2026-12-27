package dev.jarvis.astra63.core.actions

import dev.jarvis.astra63.core.Actions
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Carries out commands and reports only what Android confirmed. One request at a time, one outcome each.
 *
 * If Jarvis asked a question, the next request is tried as the answer for up to a minute. Keep one instance for
 * the whole conversation, or answers such as "the morning one" will not be understood.
 */
class JarvisActions(
    private val alerts: AlertBook,
    private val scheduler: AlertScheduler,
    private val phone: Phone,
    private val clock: PhoneClock,
    private val background: CoroutineDispatcher = Dispatchers.IO,
    private val settleMs: Long = 2_000,
) : Actions {
    private class Pending(val question: Question, val askedAtMs: Long)

    private val oneAtATime = Mutex()
    private var pending: Pending? = null

    /** How to take back what was done last, as long as nothing else was said since. */
    private var undo: (suspend (ZonedDateTime) -> Outcome)? = null

    override suspend fun handle(ownerText: String): Outcome? = oneAtATime.withLock {
        withContext(background) {
            try {
                answer(ownerText)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: PartFailure) {
                Outcome.Failed(failure.message ?: PROBLEM)
            } catch (_: Exception) {
                Outcome.Failed(PROBLEM)
            }
        }
    }

    override suspend fun movedOn() = oneAtATime.withLock { undo = null }

    private suspend fun answer(ownerText: String): Outcome? {
        val moment = clock.now()
        val now = moment.local
        val back = undo
        undo = null
        if (back != null && asksToUndo(ownerText)) return back(now)
        val open = pending?.takeIf { moment.elapsedMs - it.askedAtMs in 0..ANSWER_WITHIN_MS }?.question
        pending = null
        if (open != null) {
            val reply = Spoken.of(ownerText).plain()
            if (reply.isNo()) return Outcome.Cancelled("Okay, I’ll leave it.")
            open.reply(reply, now)?.let { return act(it, now) }
        }
        return understand(ownerText, now)?.let { act(it, now) }
    }

    private suspend fun act(meaning: Meaning, now: ZonedDateTime): Outcome? = when (meaning) {
        is Question -> ask(meaning)
        is Refusal -> Outcome.Failed(meaning.text)
        is Command.Set -> set(meaning, now)
        is Command.Cancel -> cancel(meaning, now)
        is Command.CancelThese -> cancelled(alerts.cancel(meaning.ids), now)
        is Command.Show -> show(meaning, now)
        is Command.TimeLeft -> timeLeft(meaning, now)
        Command.StopRinging -> alerts.stop().takeIf { it.isNotEmpty() }?.let { Outcome.Succeeded("Stopped.") }
        is Command.Snooze -> snooze(meaning)
        is Command.OpenApp -> openApp(meaning)
        is Command.Launch -> launch(meaning.app)
        is Command.OpenPanel -> openPanel(meaning.panel)
        is Command.Torch -> torch(meaning.on)
        is Command.SetVolume -> volume(meaning.percent)
        is Command.ChangeVolume -> changeVolume(meaning.by)
        is Command.Mute -> mute(meaning.on)
        is Command.Media -> media(meaning)
        Command.TellTime -> Outcome.Answered("It’s ${timeName(now.toLocalTime())}.")
        is Command.TellDate -> tellDate(now, meaning.daysAhead)
    }

    private fun ask(question: Question): Outcome {
        pending = Pending(question, clock.now().elapsedMs)
        return Outcome.NeedsClarification(question.text)
    }

    // ---- Timers, alarms and reminders ----

    private fun set(command: Command.Set, now: ZonedDateTime): Outcome {
        scheduler.blocked()?.let { return Outcome.Failed(it) }
        val due = command.due
        val alert = when (due) {
            is Due.After -> alerts.setCountdown(command.kind, due.length, command.label)
            is Due.At -> alerts.setAt(command.kind, due.time, command.label)
        }
        undo = { cancelled(alerts.cancel(listOf(alert.id)), it) }
        val at = momentName(alert.time(now), now)
        val text = when (due) {
            is Due.After -> when (command.kind) {
                AlertKind.Timer -> "${command.label?.let { "$it timer" }?.sentence() ?: "Timer"} set for ${lengthName(due.length)}."
                AlertKind.Alarm -> "Alarm set for ${lengthName(due.length)} from now, at $at."
                AlertKind.Reminder -> "Reminder set for ${lengthName(due.length)} from now${wording(command.label)}."
            }
            is Due.At -> if (command.kind == AlertKind.Reminder) "Reminder set for $at${wording(command.label)}."
                else "Alarm set for $at${command.label?.let { ", called $it" }.orEmpty()}."
        }
        return Outcome.Succeeded(listOfNotNull(text, (due as? Due.At)?.note, scheduler.warning()).joinToString(" "))
    }

    private fun wording(label: String?) = label?.let { ": $it" }.orEmpty()

    private fun cancel(command: Command.Cancel, now: ZonedDateTime): Outcome {
        val name = plural(command.kind)
        val candidates = alerts.waiting().filter { command.kind == null || it.kind == command.kind }
        // "Turn off the alarm" means the one that is making a noise.
        val ringing = alerts.ringing.value.any { command.kind == null || it.kind == command.kind }
        if (ringing && (candidates.isEmpty() || command.quiet && !command.which.all)) {
            alerts.stop()
            return Outcome.Succeeded("Stopped.")
        }
        if (candidates.isEmpty()) return Outcome.Failed("You have no $name set.")
        val which = command.which
        val chosen = when {
            which.all -> candidates
            which.first -> candidates.take(1)
            which.last -> candidates.takeLast(1)
            else -> candidates.filter { it.fits(which, now) }
        }
        return when {
            chosen.isEmpty() -> Outcome.Failed("I couldn’t find that one. You have ${candidates.map { it.article(now) }.spokenList()}.")
            chosen.size == 1 || which.all -> cancelled(alerts.cancel(chosen.map { it.id }), now)
            else -> ask(Question("Which one: ${chosen.map { it.describe(now) }.spokenList("or")}?") { reply, later -> chosen.choose(reply, later) })
        }
    }

    private fun cancelled(gone: List<Alert>, now: ZonedDateTime): Outcome {
        if (gone.isNotEmpty()) undo = { putBack(gone, it) }
        return when (gone.size) {
            0 -> Outcome.Failed("That one has already gone.")
            1 -> Outcome.Succeeded("Cancelled your ${gone.single().describe(now)}.")
            else -> Outcome.Succeeded("Cancelled ${gone.size} ${plural(gone.map { it.kind }.distinct().singleOrNull())}.")
        }
    }

    private fun putBack(gone: List<Alert>, now: ZonedDateTime): Outcome {
        scheduler.blocked()?.let { return Outcome.Failed(it) }
        val back = alerts.putBack(gone)
        if (back.isNotEmpty()) undo = { cancelled(alerts.cancel(back.map { it.id }), it) }
        return when (back.size) {
            0 -> Outcome.Failed("Its time has passed, so I can’t set it again.")
            1 -> Outcome.Succeeded("Your ${back.single().describe(now)} is set again.")
            else -> Outcome.Succeeded("${back.size} ${plural(back.map { it.kind }.distinct().singleOrNull())} are set again.")
        }
    }

    private fun List<Alert>.choose(reply: Spoken, now: ZonedDateTime): Meaning? {
        val words = reply.tokens.filterNot { it in setOf("the", "one", "1", "timer", "alarm", "reminder", "for", "please", "cancel", "at") }
        if (words.firstOrNull() in setOf("all", "both", "everything")) return Command.CancelThese(map { it.id })
        val place = listOf("1th", "second", "3th", "4th").indexOf(words.singleOrNull())
        val alert = when {
            place >= 0 -> getOrNull(place)
            words.singleOrNull() == "last" -> last()
            else -> {
                val time = reply.withoutFiller().answerWhen()
                filter { it.fits(Which(time = time, label = if (time == null) words.joinToString(" ") else null), now) }.singleOrNull()
            }
        }
        return alert?.let { Command.CancelThese(listOf(it.id)) }
    }

    /** "the 10 minute one" and "the 7 am one" */
    private fun Spoken.withoutFiller(): Spoken {
        val from = if (tokens.firstOrNull() == "the") 1 else 0
        val to = if (tokens.lastOrNull() in setOf("1", "timer", "alarm", "reminder")) size - 1 else size
        return slice(from, maxOf(from, to))
    }

    private fun Alert.fits(which: Which, now: ZonedDateTime): Boolean {
        which.label?.let { wanted ->
            val words = Spoken.of(label.orEmpty()).tokens
            val asked = Spoken.of(wanted).tokens.filterNot { it in setOf("to", "the", "my", "for", "about", "a") }
            if (asked.isEmpty() || !asked.all { it in words }) return false
        }
        val said = which.time ?: return true
        said.after?.let { return countdown?.lengthMs == it.length.toMillis() }
        return listOf(time(now)).pick(said, now) != null
    }

    private fun Alert.article(now: ZonedDateTime) = describe(now).let { if (it.first() in "aeiou") "an $it" else "a $it" }

    private fun plural(kind: AlertKind?) = when (kind) {
        AlertKind.Timer -> "timers"
        AlertKind.Alarm -> "alarms"
        AlertKind.Reminder -> "reminders"
        null -> "timers, alarms or reminders"
    }

    private fun show(command: Command.Show, now: ZonedDateTime): Outcome {
        val found = alerts.waiting().filter { command.kind == null || it.kind == command.kind }
        val missed = alerts.missedReport()
        val text = when {
            found.isEmpty() -> "You have no ${plural(command.kind)} set."
            command.next -> "Your next ${found.first().kind.name.lowercase(Locale.UK)} is ${found.first().whenDue(now)}."
            else -> {
                val shown = found.take(SHOWN).map { it.article(now) + left(it) }
                val more = if (found.size > SHOWN) listOf("${found.size - SHOWN} more") else emptyList()
                "You have ${(shown + more).spokenList()}."
            }
        }
        return Outcome.Answered(listOfNotNull(text, missed).joinToString(" "))
    }

    private fun Alert.whenDue(now: ZonedDateTime) =
        if (kind == AlertKind.Timer) "due in ${remaining(this)}" else "for ${momentName(time(now), now)}" + wording(label)

    private fun left(alert: Alert) = if (alert.kind == AlertKind.Timer) " with ${remaining(alert)} left" else ""

    private fun remaining(alert: Alert): String {
        val now = clock.now()
        return remainingName(alert.dueOn(now) - now.wallMs)
    }

    private fun timeLeft(command: Command.TimeLeft, now: ZonedDateTime): Outcome? {
        val waiting = alerts.waiting()
        val kind = command.kind ?: AlertKind.Timer
        val all = waiting.filter { it.kind == kind }
        val found = all.filter { command.label == null || it.fits(Which(label = command.label), now) }
        return when {
            all.isEmpty() -> if (command.sure) Outcome.Answered("You have no ${plural(kind)} set.") else null
            found.isEmpty() -> Outcome.Failed("I couldn’t find that one. You have ${all.map { it.article(now) }.spokenList()}.")
            found.size == 1 || kind != AlertKind.Timer -> Outcome.Answered(
                found.first().let { alert ->
                    if (kind == AlertKind.Timer) "${remaining(alert)} left.".sentence() else "${remaining(alert)} until your ${alert.describe(now)}.".sentence()
                }
            )
            else -> Outcome.Answered(found.take(SHOWN).map { "${it.describe(now)}: ${remaining(it)} left" }.joinToString("; ").sentence() + ".")
        }
    }

    private fun snooze(command: Command.Snooze): Outcome? {
        val length = command.length ?: AlertBook.SNOOZE
        return when {
            alerts.snooze(length).isNotEmpty() -> Outcome.Succeeded("Snoozed for ${lengthName(length)}.")
            command.sure -> Outcome.Failed("Nothing is ringing.")
            else -> null
        }
    }

    // ---- Apps and phone controls ----

    private fun openApp(command: Command.OpenApp): Outcome? {
        val match = matchApp(command.name, phone.apps())
        if (!command.sure) {
            // "Start running" is only a command if there is an app with exactly that name.
            return (match as? AppMatch.One)?.app?.takeIf { it.sameName(command.name) }?.let { launch(it) }
        }
        return when (match) {
            is AppMatch.One -> launch(match.app)
            is AppMatch.Ask -> {
                val sameName = match.apps.map { it.name }.distinct().size < match.apps.size
                val names = match.apps.map { if (sameName) "${it.name} from ${it.maker()}" else it.name }
                val text = if (names.size == 1) "I couldn’t find ${command.name}. Did you mean ${names.single()}?" else "Do you mean ${names.spokenList("or")}?"
                ask(Question(text) { reply, _ -> match.apps.choose(reply) })
            }
            AppMatch.None -> Outcome.Failed("I couldn’t find ${command.name.sentence()}.")
        }
    }

    private fun InstalledApp.sameName(spoken: String) =
        Spoken.of(name).tokens.joinToString("") == Spoken.of(spoken).tokens.joinToString("")

    /** Tells two apps with the same name apart, such as Google's and Xiaomi's calendars. */
    private fun InstalledApp.maker() = id.split('.').let { if (it.size > 1 && it[0].length <= 3) it[1] else it[0] }.sentence()

    private fun List<InstalledApp>.choose(reply: Spoken): Meaning? {
        if (size == 1 && reply.isYes()) return Command.Launch(single())
        val words = reply.tokens.filterNot { it in setOf("the", "one", "1", "open", "from") }
        val place = listOf("1th", "second", "3th").indexOf(words.singleOrNull())
        if (place >= 0) return getOrNull(place)?.let { Command.Launch(it) }
        val named = (matchApp(words.joinToString(" "), this) as? AppMatch.One)?.app
            ?: filter { app -> words.any { it == app.maker().lowercase(Locale.UK) } }.singleOrNull()
        return named?.let { Command.Launch(it) }
    }

    private fun launch(app: InstalledApp): Outcome {
        phone.launch(app)
        return Outcome.Succeeded("Opening ${app.name}.")
    }

    private fun openPanel(panel: Panel): Outcome {
        phone.open(panel)
        return Outcome.Succeeded(
            when (panel) {
                Panel.WiFi -> "Android won’t let me switch Wi-Fi, so I’ve opened its settings for you."
                Panel.Bluetooth -> "Android won’t let me switch Bluetooth, so I’ve opened its settings for you."
                Panel.MobileData -> "Android won’t let me switch mobile data, so I’ve opened the internet settings for you."
                Panel.Settings -> "I’ve opened Settings."
            }
        )
    }

    private suspend fun torch(on: Boolean): Outcome =
        if (phone.setTorch(on) == on) Outcome.Succeeded("The torch is ${if (on) "on" else "off"}.").also { undo = { torch(!on) } }
        else Outcome.Failed("The torch didn’t turn ${if (on) "on" else "off"}. Another app may be using the camera.")

    private fun volume(percent: Int): Outcome {
        val before = phone.volume()
        val after = phone.setVolume(percent)
        return when {
            after.muted && percent > 0 -> Outcome.Failed("The media volume is still muted.")
            // Phones have a limited number of steps, so the level may be a little off.
            after.percent == before.percent && kotlin.math.abs(after.percent - percent) > 10 ->
                Outcome.Failed("Android didn’t change the volume. It’s still at ${after.percent} per cent.")
            else -> Outcome.Succeeded(volumeText(after)).also { undo = { volumeBack(before) } }
        }
    }

    private fun volumeBack(before: MediaVolume): Outcome {
        phone.setVolume(before.percent)
        val after = phone.setMuted(before.muted)
        return Outcome.Succeeded(if (after.muted) "Media is muted again." else volumeText(after))
    }

    private fun changeVolume(by: Int): Outcome {
        val before = phone.volume()
        if (by > 0 && before.percent >= 100 && !before.muted) return Outcome.Succeeded("The media volume is already at full.")
        if (by < 0 && before.percent == 0) return Outcome.Succeeded("The media volume is already at zero.")
        val after = phone.setVolume((before.percent + by).coerceIn(0, 100))
        val moved = if (by > 0) after.percent > before.percent || before.muted && !after.muted else after.percent < before.percent
        if (moved) undo = { volumeBack(before) }
        return if (moved) Outcome.Succeeded(volumeText(after)) else Outcome.Failed("Android didn’t change the volume. It’s at ${after.percent} per cent.")
    }

    private fun volumeText(volume: MediaVolume) =
        if (volume.percent >= 100) "Media volume is at full." else "Media volume is at ${volume.percent} per cent."

    private fun mute(on: Boolean): Outcome {
        val before = phone.volume()
        val after = phone.setMuted(on)
        if (after.muted != before.muted) undo = { volumeBack(before) }
        return when {
            after.muted != on -> Outcome.Failed("Android didn’t ${if (on) "mute" else "unmute"} the media volume.")
            on -> Outcome.Succeeded("Media is muted.")
            else -> Outcome.Succeeded("Media is unmuted. ${volumeText(after)}")
        }
    }

    private suspend fun media(command: Command.Media): Outcome? {
        val playing = phone.isPlaying()
        return when (command.key) {
            MediaKey.Play -> {
                if (playing) return Outcome.Succeeded("Something is already playing.")
                phone.press(MediaKey.Play)
                if (settles { phone.isPlaying() }) Outcome.Succeeded("Playing.")
                else Outcome.Failed("Nothing started playing. Open your music app first, then ask me again.")
            }
            MediaKey.Pause -> {
                if (!playing) return if (command.sure) Outcome.Failed("Nothing is playing.") else null
                phone.press(MediaKey.Pause)
                if (settles { !phone.isPlaying() }) Outcome.Succeeded("Paused.") else Outcome.Failed("It’s still playing. That app ignored me.")
            }
            MediaKey.Next, MediaKey.Previous -> {
                if (!playing) return if (command.sure) Outcome.Failed("Nothing is playing.") else null
                phone.press(command.key)
                // Android doesn't report track changes, so only claim what happened.
                Outcome.Succeeded("I’ve asked your media app for the ${if (command.key == MediaKey.Next) "next" else "previous"} track.")
            }
        }
    }

    private suspend fun settles(done: () -> Boolean): Boolean {
        val attempts = 20
        repeat(attempts) {
            if (done()) return true
            delay(settleMs / attempts)
        }
        return done()
    }

    private fun tellDate(now: ZonedDateTime, daysAhead: Long): Outcome {
        val date = now.toLocalDate().plusDays(daysAhead).format(DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.UK))
        return Outcome.Answered(
            when {
                daysAhead == 0L -> "It’s $date."
                daysAhead > 0 -> "Tomorrow is $date."
                else -> "Yesterday was $date."
            }
        )
    }

    private companion object {
        const val PROBLEM = "Something went wrong and I couldn’t do that."
        const val ANSWER_WITHIN_MS = 60_000L
        const val SHOWN = 5
    }
}
