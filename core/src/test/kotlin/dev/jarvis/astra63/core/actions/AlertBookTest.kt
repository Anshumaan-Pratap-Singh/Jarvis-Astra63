package dev.jarvis.astra63.core.actions

import dev.jarvis.astra63.core.PartFailure
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Duration
import java.time.ZoneId

class AlertBookTest {
    @get:Rule val folder = TemporaryFolder()
    private val clock = FakeClock()
    private val scheduler = FakeScheduler()
    private val storage by lazy { FakeStorage(folder.root) }
    private val minutes: (Long) -> Duration = Duration::ofMinutes

    private fun book() = AlertBook(storage.files(), scheduler, clock)
    private fun timeToday(hour: Int, minute: Int = 0) = clock.now().local.withHour(hour).withMinute(minute).withSecond(0).withNano(0)

    @Test fun alertsSurviveTheAppClosing() {
        val first = book()
        first.setCountdown(AlertKind.Timer, minutes(10), "Pasta")
        first.setAt(AlertKind.Reminder, timeToday(17), "call Mum")
        assertEquals(listOf("Pasta", "call Mum"), book().waiting().map { it.label })
        assertEquals(first.waiting(), book().waiting())
    }

    @Test fun restartSetsAndroidAlarmsAgain() {
        book().setAt(AlertKind.Alarm, timeToday(18), null)
        val due = scheduler.set.values.single()
        scheduler.set.clear()
        clock.restart(offFor = minutes(5))
        assertEquals(emptyList<Alert>(), book().restore())
        assertEquals(due, scheduler.set.values.single())
    }

    @Test fun aTimerKeepsItsEndAcrossARestart() {
        val book = book()
        val end = book.setCountdown(AlertKind.Timer, minutes(30), null).dueMs
        clock.pass(minutes(10))
        clock.restart(offFor = minutes(5))
        book().restore()
        assertEquals(end, scheduler.set.values.single())
        assertEquals(end, book().waiting().single().dueMs)
    }

    @Test fun anAlertMissedWhileOffIsReportedUntilTheOwnerSeesIt() {
        val book = book()
        book.setAt(AlertKind.Reminder, timeToday(15), "call Mum")
        book.setCountdown(AlertKind.Timer, minutes(10), "pasta")
        clock.restart(offFor = Duration.ofHours(3))
        scheduler.set.clear()
        val missed = book().restore()
        assertEquals(2, missed.size)
        assertTrue(scheduler.set.isEmpty())
        val report = "You missed these: pasta timer for 10 minutes; reminder for 3 pm today: call Mum."
        assertEquals(report, book().missedReport())
        assertEquals(emptyList<Alert>(), book().waiting())
        // A second restart does not lose it or report it twice.
        assertEquals(emptyList<Alert>(), book().restore())
        val last = book()
        assertEquals(report, last.missedReport())
        last.clearMissed()
        assertNull(last.missedReport())
        assertNull(book().missedReport())
    }

    @Test fun anAlertThatIsOnlyAFewMinutesLateStillSounds() {
        val id = book().setAt(AlertKind.Alarm, timeToday(15), null).id
        clock.restart(offFor = Duration.ofMinutes(64))
        val restored = book()
        assertEquals(emptyList<Alert>(), restored.restore())
        assertTrue(scheduler.set.getValue(id) < clock.wallMs)
        assertTrue(restored.fire(id))
    }

    @Test fun correctingTheClockDoesNotChangeATimer() {
        val book = book()
        val id = book.setCountdown(AlertKind.Timer, minutes(10), null).id
        clock.pass(minutes(4))
        clock.wallMs += Duration.ofHours(1).toMillis()
        // Android fires early because its clock jumped past the old time.
        assertFalse(book.fire(id))
        assertEquals(clock.wallMs + minutes(6).toMillis(), scheduler.set.getValue(id))
        book.restore()
        assertEquals(clock.wallMs + minutes(6).toMillis(), scheduler.set.getValue(id))
        clock.pass(minutes(6))
        assertTrue(book.fire(id))
    }

    @Test fun alarmsFollowThePhoneToAnotherTimeZoneAndTimersDoNot() {
        val book = book()
        val alarm = book.setAt(AlertKind.Alarm, timeToday(20), null)
        val timer = book.setCountdown(AlertKind.Timer, minutes(90), null)
        clock.zone = ZoneId.of("Europe/Paris")
        book.restore()
        assertEquals(alarm.dueMs - Duration.ofHours(1).toMillis(), scheduler.set.getValue(alarm.id))
        assertEquals(timer.dueMs, scheduler.set.getValue(timer.id))
    }

    @Test fun ringingStopsOnceAndIsForgotten() {
        val book = book()
        val id = book.setCountdown(AlertKind.Timer, minutes(1), null).id
        clock.pass(minutes(1))
        assertTrue(book.fire(id))
        assertEquals(listOf(id), book.ringing.value.map { it.id })
        assertEquals(emptyList<Alert>(), book.waiting())
        assertEquals(1, book.stop().size)
        assertEquals(emptyList<Alert>(), book.stop())
        assertEquals(emptyList<Alert>(), book.ringing.value)
        assertFalse(book.fire(id))
        assertNull(book.missedReport())
    }

    @Test fun snoozeRingsAgainAndSurvivesARestart() {
        val book = book()
        val id = book.setAt(AlertKind.Alarm, timeToday(15), "Gym").id
        clock.pass(minutes(60))
        book.fire(id)
        book.snooze(minutes(5))
        assertEquals(emptyList<Alert>(), book.ringing.value)
        assertEquals(clock.wallMs + minutes(5).toMillis(), scheduler.set.getValue(id))
        assertEquals("Gym", book().waiting().single().label)
        clock.pass(minutes(5))
        assertTrue(book().fire(id))
    }

    @Test fun anUnansweredAlertIsReportedAsMissed() {
        val book = book()
        val id = book.setAt(AlertKind.Reminder, timeToday(15), "call Mum").id
        clock.pass(minutes(60))
        book.fire(id)
        assertEquals(1, book.giveUp().size)
        assertEquals("You missed this: reminder for 3 pm today: call Mum.", book().missedReport())
    }

    @Test fun ringingContinuesAfterTheAppIsKilled() {
        val id = book().setCountdown(AlertKind.Timer, minutes(1), null).id
        clock.pass(minutes(1))
        book().fire(id)
        val reborn = book()
        clock.pass(minutes(2))
        reborn.restore()
        assertTrue(scheduler.set.getValue(id) <= clock.wallMs)
        assertTrue(reborn.fire(id))
    }

    @Test fun restoringWhileRingingLeavesItRinging() {
        val book = book()
        val id = book.setCountdown(AlertKind.Timer, minutes(1), null).id
        clock.pass(minutes(1))
        book.fire(id)
        scheduler.set.clear()
        book.restore()
        assertEquals(listOf(id), book.ringing.value.map { it.id })
        assertTrue(scheduler.set.isEmpty())
    }

    @Test fun nothingIsKeptWhenAndroidRefuses() {
        val book = book()
        scheduler.refuses = true
        assertThrows(PartFailure::class.java) { book.setCountdown(AlertKind.Timer, minutes(5), null) }
        assertEquals(emptyList<Alert>(), book.waiting())
        assertEquals(emptyList<Alert>(), book().waiting())
    }

    @Test fun nothingIsScheduledWhenItCannotBeSaved() {
        // A folder where the file should be makes every write fail.
        storage.schedule.mkdirs()
        folder.root.resolve("schedule/blocker").writeText("x")
        val book = AlertBook(AlertFiles(folder.root.resolve("schedule/blocker/file")) { null }, scheduler, clock)
        val failure = assertThrows(PartFailure::class.java) { book.setCountdown(AlertKind.Timer, minutes(5), null) }
        assertEquals("I couldn’t save that. Free some space on your phone and try again.", failure.message)
        assertTrue(scheduler.set.isEmpty())
        assertEquals(emptyList<Alert>(), book.waiting())
    }

    @Test fun oneRefusalDoesNotStopTheOthersBeingRestored() {
        val book = book()
        book.setCountdown(AlertKind.Timer, minutes(5), null)
        val second = book.setCountdown(AlertKind.Timer, minutes(6), null)
        val picky = object : AlertScheduler by scheduler {
            override fun schedule(id: Long, atMs: Long) = if (id == second.id) scheduler.schedule(id, atMs) else throw PartFailure("No.")
        }
        scheduler.set.clear()
        assertThrows(PartFailure::class.java) { AlertBook(storage.files(), picky, clock).restore() }
        assertEquals(setOf(second.id), scheduler.set.keys)
        assertEquals(2, book().waiting().size)
    }

    @Test fun beforeTheFirstUnlockTheAlarmSoundsAndTheWordingWaits() {
        book().setAt(AlertKind.Reminder, timeToday(15), "call the clinic")
        clock.restart(offFor = minutes(60))
        storage.unlocked = false
        val locked = book()
        locked.restore()
        val id = scheduler.set.keys.single()
        assertTrue(locked.fire(id))
        assertNull(locked.ringing.value.single().label)
        assertTrue(locked.ringing.value.single().labelLocked)
        locked.stop()
        // Stopping it unread must not lose what it said.
        storage.unlocked = true
        locked.restore()
        assertEquals("You missed this: reminder for 3 pm today: call the clinic.", locked.missedReport())
    }

    @Test fun privateWordingStaysOutOfTheFileThatIsReadableWhileLocked() {
        book().setAt(AlertKind.Reminder, timeToday(15), "call the clinic")
        assertFalse(storage.schedule.readBytes().toString(Charsets.ISO_8859_1).contains("clinic"))
        assertTrue(storage.labels.readBytes().toString(Charsets.ISO_8859_1).contains("clinic"))
        val book = book()
        book.cancel(book.waiting().map { it.id })
        assertFalse(storage.labels.readBytes().toString(Charsets.ISO_8859_1).contains("clinic"))
        assertEquals(setOf("schedule", "labels"), folder.root.list()!!.toSet())
    }

    @Test fun damagedFilesAreReportedAndDoNotBlockNewAlerts() {
        val old = book().setCountdown(AlertKind.Timer, minutes(5), null)
        storage.schedule.writeBytes(storage.schedule.readBytes().dropLast(3).toByteArray())
        val book = book()
        val damage = "My saved timers, alarms and reminders were damaged, so some are lost. Please set them again."
        assertEquals(damage, book.missedReport())
        val fresh = book.setCountdown(AlertKind.Timer, minutes(9), null)
        assertNotEquals(old.id, fresh.id)
        assertFalse(book.fire(old.id))
        assertEquals(damage, book().missedReport())
        book.clearMissed()
        assertNull(book().missedReport())
        assertEquals(1, book().waiting().size)
    }

    @Test fun everyShortenedFileIsHandled() {
        val book = book()
        book.setAt(AlertKind.Reminder, timeToday(15), "call Mum")
        book.setCountdown(AlertKind.Timer, minutes(5), "tea")
        val whole = storage.schedule.readBytes()
        for (length in whole.indices) {
            storage.schedule.writeBytes(whole.copyOf(length))
            assertTrue("at $length", book().missedReport() != null)
        }
        storage.schedule.writeBytes(whole)
        val labels = storage.labels.readBytes()
        for (length in labels.indices) {
            storage.labels.writeBytes(labels.copyOf(length))
            assertEquals("at $length", 2, book().waiting().size)
        }
    }

    @Test fun aHalfWrittenFileIsIgnored() {
        book().setCountdown(AlertKind.Timer, minutes(5), null)
        folder.root.resolve("schedule.new").writeText("half")
        assertEquals(1, book().waiting().size)
    }

    @Test fun cancellingTwiceCancelsOnce() {
        val book = book()
        val id = book.setCountdown(AlertKind.Timer, minutes(5), null).id
        assertEquals(1, book.cancel(listOf(id)).size)
        assertEquals(0, book.cancel(listOf(id)).size)
        assertTrue(scheduler.set.isEmpty())
        clock.pass(minutes(5))
        assertFalse(book.fire(id))
    }
}
