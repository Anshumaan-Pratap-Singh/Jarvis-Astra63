package dev.jarvis.astra63.core.actions

import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.time.Duration

class JarvisActionsTest {
    @get:Rule val folder = TemporaryFolder()
    private val clock = FakeClock()
    private val scheduler = FakeScheduler()
    private val phone = FakePhone(
        listOf(
            InstalledApp("Spotify", "com.spotify.music"), InstalledApp("Monzo", "co.uk.getmondo"), InstalledApp("BBC News", "bbc.news"),
            InstalledApp("BBC Sounds", "bbc.sounds"), InstalledApp("Calendar", "com.google.android.calendar"),
            InstalledApp("Calendar", "com.xiaomi.calendar"),
        )
    )
    private val book by lazy { AlertBook(FakeStorage(folder.root).files(), scheduler, clock) }
    private val actions by lazy { JarvisActions(book, scheduler, phone, clock, Dispatchers.Unconfined, settleMs = 20) }

    private fun say(text: String) = runBlocking { actions.handle(text) }
    private fun succeeded(expected: String, text: String) = assertEquals(Outcome.Succeeded(expected), say(text))
    private fun failed(expected: String, text: String) = assertEquals(Outcome.Failed(expected), say(text))
    private fun answered(expected: String, text: String) = assertEquals(Outcome.Answered(expected), say(text))
    private fun asked(expected: String, text: String) = assertEquals(Outcome.NeedsClarification(expected), say(text))

    @Test fun confirmsWhatWasSet() {
        succeeded("Timer set for 10 minutes.", "Set a timer for ten minutes")
        succeeded("Pasta timer set for 1 hour 30 minutes.", "set a pasta timer for an hour and a half")
        succeeded("Alarm set for 7 am tomorrow.", "wake me up at seven")
        succeeded("Alarm set for 6:30 am on Friday, called Gym.", "set an alarm for 6:30 am on Friday called Gym")
        succeeded("Alarm set for 20 minutes from now, at 2:20 pm today.", "set an alarm in 20 minutes")
        succeeded("Reminder set for 5 pm today: call Mum.", "remind me to call Mum at 5")
        succeeded("Reminder set for 1 hour from now.", "remind me in an hour")
        succeeded("Alarm set for midnight tonight.", "set an alarm for midnight")
        assertEquals(8, scheduler.set.size)
    }

    @Test fun takesBackWhatItDidLast() {
        assertNull(say("undo that"))
        succeeded("Alarm set for 7 am tomorrow.", "wake me up at seven")
        succeeded("Cancelled your alarm for 7 am tomorrow.", "No, undo that.")
        assertTrue(book.waiting().isEmpty())
        succeeded("Your alarm for 7 am tomorrow is set again.", "undo")
        assertEquals(1, book.waiting().size)

        say("set a pasta timer for ten minutes")
        say("cancel my timers and alarms")
        assertTrue(book.waiting().isEmpty())
        clock.pass(Duration.ofMinutes(1))
        succeeded("2 timers, alarms or reminders are set again.", "Oh, take that back")
        answered("9 minutes left.", "how long is left on the pasta timer")

        val before = phone.volume().percent
        say("set the volume to 80")
        succeeded("Media volume is at $before per cent.", "undo that")
        assertEquals(before, phone.volume().percent)
        say("turn on the torch")
        succeeded("The torch is off.", "undo it")
    }

    @Test fun takesBackNothingOlder() {
        say("wake me up at seven")
        assertNull(say("tell me a joke"))
        assertNull(say("undo that"))
        say("cancel my alarm")
        runBlocking { actions.movedOn() }
        assertNull(say("undo that"))
        say("set a timer for one minute")
        say("cancel the timer")
        clock.pass(Duration.ofMinutes(2))
        failed("Its time has passed, so I can’t set it again.", "undo that")
    }

    @Test fun explainsAClockChange() {
        clock.wallMs = FakeClock("2027-03-27T20:00").wallMs
        succeeded("Alarm set for 2:30 am tomorrow. The clocks go forward then, so the time you asked for doesn’t exist.", "set an alarm for 1:30 am")
    }

    @Test fun saysExactlyWhatToAllow() {
        scheduler.blocked = "Allow notifications first."
        failed("Allow notifications first.", "set a timer for 5 minutes")
        assertTrue(scheduler.set.isEmpty())
        assertEquals(emptyList<Alert>(), book.waiting())
    }

    @Test fun passesOnAWarningWithTheConfirmation() {
        scheduler.warning = "Your alarm volume is off, so turn it up."
        succeeded("Timer set for 5 minutes. Your alarm volume is off, so turn it up.", "set a timer for 5 minutes")
    }

    @Test fun neverClaimsAnAlertThatAndroidRefused() {
        scheduler.refuses = true
        failed("Android wouldn’t set that.", "set a timer for 5 minutes")
        assertEquals(emptyList<Alert>(), book.waiting())
    }

    @Test fun listsAndCancels() {
        answered("You have no timers set.", "what timers do I have")
        failed("You have no alarms set.", "cancel my alarm")
        say("set a timer for 10 minutes")
        say("set a pasta timer for 8 minutes")
        say("set an alarm for 7 am")
        clock.pass(Duration.ofSeconds(90))
        answered("You have a pasta timer for 8 minutes with 6 minutes 30 seconds left and a timer for 10 minutes with 8 minutes 30 seconds left.", "list my timers")
        answered("6 minutes 30 seconds left.", "how long is left on the pasta timer")
        answered("Pasta timer for 8 minutes: 6 minutes 30 seconds left; timer for 10 minutes: 8 minutes 30 seconds left.", "how long left")
        answered("Your next alarm is for 7 am tomorrow.", "when is my next alarm")
        failed("I couldn’t find that one. You have an alarm for 7 am tomorrow.", "cancel my 8 am alarm")
        succeeded("Cancelled your alarm for 7 am tomorrow.", "cancel my 7 o'clock alarm")
        asked("Which one: pasta timer for 8 minutes or timer for 10 minutes?", "cancel the timer")
        succeeded("Cancelled your timer for 10 minutes.", "the ten minute one")
        succeeded("Cancelled your pasta timer for 8 minutes.", "cancel the timer")
        assertTrue(scheduler.set.isEmpty())
    }

    @Test fun cancelsAllAndByAnswer() {
        repeat(3) { say("set a timer for ${it + 5} minutes") }
        asked("Which one: timer for 5 minutes, timer for 6 minutes or timer for 7 minutes?", "cancel the timer")
        succeeded("Cancelled your timer for 6 minutes.", "the second one")
        succeeded("Cancelled 2 timers.", "cancel all my timers")
        answered("You have no timers set.", "do I have any timers")
    }

    @Test fun aQuestionIsAnsweredByTheNextRequest() {
        clock.wallMs = FakeClock("2026-12-22T13:00").wallMs
        asked("Do you mean 7 pm today or 7 am tomorrow?", "set an alarm for seven")
        succeeded("Alarm set for 7 am tomorrow.", "the morning")
        // The question was answered, so the same words are no longer a command.
        assertNull(say("the morning"))
    }

    @Test fun aQuestionCanBeDroppedOrReplacedOrLeftTooLong() {
        asked("How long should the timer be?", "set a timer")
        assertEquals(Outcome.Cancelled("Okay, I’ll leave it."), say("never mind"))
        asked("How long should the timer be?", "set a timer")
        answered("It’s 2 pm.", "what time is it")
        assertNull(say("ten minutes"))
        asked("How long should the timer be?", "set a timer")
        clock.pass(Duration.ofSeconds(61))
        assertNull(say("ten minutes"))
        assertTrue(scheduler.set.isEmpty())
    }

    @Test fun stopAndSnoozeOnlyWorkWhileRinging() {
        assertNull(say("stop"))
        failed("Nothing is ringing.", "snooze")
        say("set a timer for 1 minute")
        clock.pass(Duration.ofMinutes(1))
        book.fire(scheduler.set.keys.single())
        succeeded("Snoozed for 5 minutes.", "snooze for five minutes")
        clock.pass(Duration.ofMinutes(5))
        book.fire(scheduler.set.keys.single())
        succeeded("Stopped.", "turn off the timer")
        assertNull(say("stop"))
        assertEquals(emptyList<Alert>(), book.waiting())
        say("set a timer for 1 minute")
        clock.pass(Duration.ofMinutes(1))
        book.fire(scheduler.set.keys.single())
        succeeded("Stopped.", "cancel the timer")
    }

    @Test fun missedAlertsComeUpInAList() {
        say("remind me to call Mum at 3 pm")
        clock.restart(offFor = Duration.ofHours(4))
        book.restore()
        answered("You have no reminders set. You missed this: reminder for 3 pm today: call Mum.", "what reminders do I have")
    }

    @Test fun opensAppsAndNeverTheWrongOne() {
        succeeded("Opening Spotify.", "open Spotify")
        failed("I couldn’t find Tinder.", "open Tinder")
        asked("I couldn’t find mono. Did you mean Monzo?", "open mono")
        succeeded("Opening Monzo.", "yes")
        asked("Do you mean BBC News or BBC Sounds?", "open BBC")
        succeeded("Opening BBC Sounds.", "sounds")
        asked("Do you mean Calendar from Google or Calendar from Xiaomi?", "open calendar")
        succeeded("Opening Calendar.", "the Google one")
        asked("Do you mean BBC News or BBC Sounds?", "open BBC")
        assertEquals(Outcome.Cancelled("Okay, I’ll leave it."), say("neither"))
        assertEquals(listOf("com.spotify.music", "co.uk.getmondo", "bbc.sounds", "com.google.android.calendar").map { "launch $it" }, phone.did)
        // Only an exact name turns ordinary speech into a command.
        assertNull(say("start running"))
        assertNull(say("go to the shops"))
        succeeded("Opening Spotify.", "go to spotify")
    }

    @Test fun reportsWhatTheTorchDid() {
        succeeded("The torch is on.", "turn on the torch")
        phone.torchWorks = false
        failed("The torch didn’t turn off. Another app may be using the camera.", "torch off")
    }

    @Test fun reportsTheVolumeThatAndroidGives() {
        succeeded("Media volume is at 30 per cent.", "set the volume to 30 percent")
        succeeded("Media volume is at 45 per cent.", "turn it up")
        succeeded("Media volume is at full.", "volume to max")
        succeeded("The media volume is already at full.", "turn it up")
        succeeded("Media is muted.", "mute")
        succeeded("Media is unmuted. Media volume is at full.", "unmute")
        phone.volumeWorks = false
        failed("Android didn’t change the volume. It’s still at 100 per cent.", "volume 20 percent")
        failed("Android didn’t change the volume. It’s at 100 per cent.", "turn it down")
        failed("Android didn’t mute the media volume.", "mute")
    }

    @Test fun onlyClaimsPlaybackThatStartedOrStopped() {
        failed("Nothing is playing.", "pause")
        assertNull(say("next"))
        succeeded("Playing.", "play some music")
        succeeded("Something is already playing.", "play")
        succeeded("I’ve asked your media app for the next track.", "next song")
        succeeded("Paused.", "pause the music")
        phone.obeysMedia = false
        failed("Nothing started playing. Open your music app first, then ask me again.", "play")
        phone.playing = true
        failed("It’s still playing. That app ignored me.", "pause")
    }

    @Test fun opensPanelsAndSaysSo() {
        succeeded("Android won’t let me switch Wi-Fi, so I’ve opened its settings for you.", "turn on the wifi")
        succeeded("Android won’t let me switch Bluetooth, so I’ve opened its settings for you.", "turn off bluetooth")
        succeeded("Android won’t let me switch mobile data, so I’ve opened the internet settings for you.", "switch mobile data off")
        assertEquals(listOf("open WiFi", "open Bluetooth", "open MobileData"), phone.did)
    }

    @Test fun refusesPolitelyWithoutTouchingThePhone() {
        for (request in listOf("call Mum", "text Dave that I'm late", "send 20 pounds to Dave", "delete all my photos", "wake me at 7 every day")) {
            assertTrue(request, say(request) is Outcome.Failed)
        }
        assertEquals(emptyList<String>(), phone.did)
        assertTrue(scheduler.set.isEmpty())
    }

    @Test fun tellsTheTimeAndDate() {
        answered("It’s 2 pm.", "what time is it")
        answered("It’s Tuesday 22 December 2026.", "what's the date")
        answered("Tomorrow is Wednesday 23 December 2026.", "what's the date tomorrow")
    }

    /** Whatever breaks, one plain outcome comes back and no private or native text gets out. */
    @Test fun everyFailureBecomesOneOutcome() {
        val requests = listOf(
            "turn on the torch", "volume up", "volume 50 percent", "mute", "turn on wifi", "open settings", "open spotify", "play", "pause",
        )
        for (failure in listOf(PartFailure("Plain words."), SecurityException("uid 10234 denied"), IllegalStateException("native"))) {
            for (request in requests) {
                phone.fails = failure
                phone.playing = request == "pause"
                val text = (say(request) as Outcome.Failed).text
                assertEquals(request, if (failure is PartFailure) "Plain words." else "Something went wrong and I couldn’t do that.", text)
            }
        }
        assertFalse(book.waiting().isNotEmpty())
    }

    @Test fun cancellationIsNotAnOutcome() {
        phone.fails = CancellationException("stop")
        assertThrows(CancellationException::class.java) { say("turn on the torch") }
        phone.fails = null
        succeeded("The torch is on.", "turn on the torch")
    }

    @Test fun manyRequestsAtOnceEachGetOneOutcome() = runBlocking {
        val shared = JarvisActions(book, scheduler, phone, clock, Dispatchers.Default, settleMs = 20)
        val outcomes = (1..50).map { async(Dispatchers.Default) { shared.handle("set a timer for $it minutes") } }.awaitAll()
        assertEquals(50, outcomes.count { it is Outcome.Succeeded })
        assertEquals(50, book.waiting().map { it.id }.distinct().size)
        assertEquals(50, scheduler.set.size)
    }

    @Test fun questionsForTheLanguageModelAreLeftAlone() {
        for (text in listOf("how do alarms work?", "tell me about the torch relay", "", "   ", "?!", "hello")) assertNull(text, say(text))
        assertEquals(emptyList<String>(), phone.did)
    }
}
