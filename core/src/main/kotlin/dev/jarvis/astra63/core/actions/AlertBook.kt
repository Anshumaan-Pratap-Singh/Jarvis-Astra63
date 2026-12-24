package dev.jarvis.astra63.core.actions

import dev.jarvis.astra63.core.PartFailure
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.IOException
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime

enum class AlertKind { Timer, Alarm, Reminder }

/** A countdown is measured on the phone's stopwatch, so correcting the clock does not change its length. */
data class Countdown(val lengthMs: Long, val endsAtElapsedMs: Long, val boot: Int)

/**
 * A timer, alarm or reminder that belongs to Jarvis.
 *
 * @property dueMs When it goes off, on the phone's clock.
 * @property localTime The time the owner named, which follows the phone to another time zone. Null for countdowns.
 * @property label The owner's wording. Null when there is none, or when [labelLocked].
 * @property labelLocked The phone has restarted and the owner has not unlocked it, so the wording can't be read yet.
 */
data class Alert(
    val id: Long,
    val kind: AlertKind,
    val dueMs: Long,
    val localTime: LocalDateTime? = null,
    val countdown: Countdown? = null,
    val label: String? = null,
    val labelLocked: Boolean = false,
    val missed: Boolean = false,
)

/** The phone's clocks. [elapsedMs] counts from the last restart, and [boot] numbers the restarts. */
data class Moment(val wallMs: Long, val elapsedMs: Long, val boot: Int, val zone: ZoneId) {
    val local: ZonedDateTime get() = Instant.ofEpochMilli(wallMs).atZone(zone)
}

fun interface PhoneClock {
    fun now(): Moment
}

/** Asks Android to wake Jarvis at a time, even when the app is closed. */
interface AlertScheduler {
    /** What the owner must allow before an alert can be relied on, or null when nothing is missing. */
    fun blocked(): String?

    /** A warning to add to a confirmation, such as a silent alarm volume. */
    fun warning(): String?

    /** Replaces any earlier time for [id]. Throws [PartFailure] when Android refuses. */
    fun schedule(id: Long, atMs: Long)
    fun cancel(id: Long)
}

/**
 * Jarvis's own timers, alarms and reminders. The files are the record, and Android's alarms are rebuilt from
 * them after a restart, an update or a clock change. Every call is quick and safe from any thread.
 */
class AlertBook(private val files: AlertFiles, private val scheduler: AlertScheduler, private val clock: PhoneClock) {
    private var saved: AlertFiles.Contents? = null
    private val live = MutableStateFlow<List<Alert>>(emptyList())

    /** Alerts that are sounding now. */
    val ringing: StateFlow<List<Alert>> = live.asStateFlow()

    private val contents get() = saved ?: files.read().also { saved = it }

    /** Everything still to come, soonest first. */
    @Synchronized fun waiting(): List<Alert> {
        val sounding = live.value.map { it.id }
        return contents.alerts.filter { !it.missed && it.id !in sounding }.sortedBy { it.dueMs }
    }

    @Synchronized fun setCountdown(kind: AlertKind, length: Duration, label: String?): Alert {
        val now = clock.now()
        val ms = length.toMillis()
        return add(Alert(0, kind, now.wallMs + ms, countdown = Countdown(ms, now.elapsedMs + ms, now.boot), label = label))
    }

    @Synchronized fun setAt(kind: AlertKind, time: ZonedDateTime, label: String?): Alert {
        val due = time.toInstant().toEpochMilli()
        if (due <= clock.now().wallMs) throw PartFailure("That time has just passed, so I haven’t set anything.")
        return add(Alert(0, kind, due, localTime = time.toLocalDateTime(), label = label))
    }

    /** Sets alerts again that were cancelled by mistake. Returns those that still have their time to come. */
    @Synchronized fun putBack(gone: List<Alert>): List<Alert> {
        val now = clock.now()
        return gone.filter { it.dueOn(now) > now.wallMs }.map { add(it.copy(dueMs = it.dueOn(now))) }
    }

    private fun add(draft: Alert): Alert {
        val before = contents
        if (before.alerts.size >= LIMIT) throw PartFailure("You already have $LIMIT timers, alarms and reminders. Cancel one first.")
        val alert = draft.copy(id = before.nextId)
        save(before.copy(alerts = before.alerts + alert, nextId = before.nextId + 1))
        try {
            scheduler.schedule(alert.id, alert.dueMs)
        } catch (refused: Exception) {
            // Nothing may stay behind that could ring after Jarvis said it had failed.
            runCatching { scheduler.cancel(alert.id) }
            save(contents.copy(alerts = before.alerts))
            throw refused
        }
        return alert
    }

    /** Returns what was cancelled. An alert that has already gone is left out. */
    @Synchronized fun cancel(ids: Collection<Long>): List<Alert> {
        val gone = contents.alerts.filter { it.id in ids && !it.missed }
        remove(gone)
        return gone
    }

    private fun remove(alerts: List<Alert>) {
        if (alerts.isEmpty()) return
        val ids = alerts.map { it.id }
        save(contents.copy(alerts = contents.alerts.filterNot { it.id in ids }))
        // If Android keeps an alarm for a removed alert, fire() ignores it.
        for (id in ids) runCatching { scheduler.cancel(id) }
        live.value = live.value.filterNot { it.id in ids }
    }

    /** Android says [id] is due. Returns true when it should sound. */
    @Synchronized fun fire(id: Long): Boolean {
        val alert = contents.alerts.find { it.id == id && !it.missed } ?: return false
        if (live.value.any { it.id == id }) return true
        val now = clock.now()
        val due = alert.dueOn(now)
        // The clock was moved, so this alert is early.
        if (due > now.wallMs + 1000) {
            scheduler.schedule(id, due)
            return false
        }
        live.value += alert
        return true
    }

    /** The owner has seen the alerts that are sounding. */
    @Synchronized fun stop(): List<Alert> {
        val stopped = live.value
        live.value = emptyList()
        // The wording of a reminder can't be shown before the first unlock, so keep it to report later.
        val unread = stopped.filter { it.labelLocked }.map { it.id }
        if (unread.isNotEmpty()) markMissed(unread)
        remove(stopped.filterNot { it.id in unread })
        return stopped
    }

    @Synchronized fun snooze(length: Duration = SNOOZE): List<Alert> {
        val now = clock.now()
        val ms = length.toMillis()
        val snoozed = live.value.map { alert ->
            alert.copy(
                dueMs = now.wallMs + ms, localTime = null,
                countdown = Countdown(alert.countdown?.lengthMs ?: ms, now.elapsedMs + ms, now.boot),
            )
        }
        if (snoozed.isEmpty()) return emptyList()
        replace(snoozed)
        for (alert in snoozed) scheduler.schedule(alert.id, alert.dueMs)
        live.value = emptyList()
        return snoozed
    }

    /** Nobody answered the alerts that are sounding. They stop and are reported as missed. */
    @Synchronized fun giveUp(): List<Alert> {
        val unanswered = live.value
        live.value = emptyList()
        markMissed(unanswered.map { it.id })
        return unanswered
    }

    /**
     * Sets Android's alarms again. Call it after a restart, an update, a clock or time-zone change, and when the
     * app opens. Anything that should have sounded within the last ten minutes sounds now, and anything older is
     * marked as missed. Returns the newly missed alerts.
     */
    @Synchronized fun restore(): List<Alert> {
        saved = files.read()
        val now = clock.now()
        val sounding = live.value.map { it.id }
        live.value = live.value.mapNotNull { old -> contents.alerts.find { it.id == old.id } }
        val current = contents.alerts.filter { !it.missed && it.id !in sounding }.map { alert ->
            // A countdown from before a restart can only follow the clock.
            alert.copy(dueMs = alert.dueOn(now))
        }
        val missed = current.filter { it.dueMs < now.wallMs - LATE.toMillis() }.map { it.copy(missed = true) }
        replace(current.filterNot { alert -> missed.any { it.id == alert.id } } + missed)
        var refused: Exception? = null
        for (alert in current) {
            if (missed.any { it.id == alert.id }) continue
            try {
                scheduler.schedule(alert.id, alert.dueMs)
            } catch (failure: Exception) {
                refused = failure
            }
        }
        refused?.let { throw it }
        return missed
    }

    /** What the owner has missed, in words, or null. Stays until [clearMissed]. */
    @Synchronized fun missedReport(): String? {
        val now = clock.now().local
        val missed = contents.alerts.filter { it.missed && !it.labelLocked }.sortedBy { it.dueMs }
        val lines = missed.map { it.describe(now) }
        val damage = "My saved timers, alarms and reminders were damaged, so some are lost. Please set them again.".takeIf { contents.damaged }
        val list = lines.takeIf { it.isNotEmpty() }?.let { "You missed ${if (it.size == 1) "this" else "these"}: ${it.joinToString("; ")}." }
        return listOfNotNull(damage, list).joinToString(" ").ifEmpty { null }
    }

    @Synchronized fun clearMissed() {
        if (contents.damaged || contents.alerts.any { it.missed && !it.labelLocked }) {
            save(contents.copy(alerts = contents.alerts.filterNot { it.missed && !it.labelLocked }, damaged = false))
        }
    }

    private fun markMissed(ids: List<Long>) = save(
        contents.copy(alerts = contents.alerts.map { if (it.id in ids) it.copy(missed = true) else it })
    )

    private fun replace(changed: List<Alert>) {
        val byId = changed.associateBy { it.id }
        val updated = contents.alerts.map { byId[it.id] ?: it }
        if (updated != contents.alerts) save(contents.copy(alerts = updated))
    }

    private fun save(next: AlertFiles.Contents) {
        try {
            files.write(next)
        } catch (_: IOException) {
            throw PartFailure("I couldn’t save that. Free some space on your phone and try again.")
        }
        saved = next
    }

    companion object {
        val SNOOZE: Duration = Duration.ofMinutes(10)

        /** How late an alert may still sound after a restart. */
        val LATE: Duration = Duration.ofMinutes(10)

        /** Android allows 500 alarms for one app. */
        private const val LIMIT = 200
    }
}

/** When this alert is due, given how the clock, the zone and restarts have changed since it was set. */
internal fun Alert.dueOn(now: Moment): Long = when {
    countdown != null -> if (countdown.boot == now.boot) now.wallMs + countdown.endsAtElapsedMs - now.elapsedMs else dueMs
    localTime != null -> localTime.atZone(now.zone).toInstant().toEpochMilli()
    else -> dueMs
}
