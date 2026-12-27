package dev.jarvis.astra63.core.diary

import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class DiaryAnswersTest {
    private val zone = ZoneId.of("Europe/London")

    /** A Wednesday. */
    private var now = ZonedDateTime.of(2027, 1, 13, 10, 0, 0, 0, zone)

    private fun at(day: Int, hour: Int, minute: Int = 0, month: Int = 1) = ZonedDateTime.of(2027, month, day, hour, minute, 0, 0, zone)
    private fun event(title: String, begin: ZonedDateTime, hours: Long = 1, place: String? = null) = Event(title, begin, begin.plusHours(hours), place = place)
    private fun whole(title: String, first: LocalDate, days: Long = 1) = Event(title, first.atStartOfDay(zone), first.plusDays(days).atStartOfDay(zone), allDay = true)

    private var kept = listOf(
        event("Stand-up", at(13, 9)),
        event("Lunch with Sam", at(13, 13), place = "Dishoom, 12 Upper St Martin's Lane, London WC2H 9FB, UK"),
        event("Dentist", at(14, 15), place = "High Street Clinic"),
        event("Team call", at(14, 9, 30), place = "https://meet.example.com/abc"),
        whole("Priya’s birthday", LocalDate.of(2027, 1, 15)),
        event("Piano lesson", at(18, 17)),
        event("Flight to Mumbai", at(6, 21, month = 2), hours = 9, place = "Heathrow Terminal 2"),
        event("Dentist", at(4, 11).minusMonths(2)),
        whole("Half-term", LocalDate.of(2027, 2, 15), days = 5),
    )
    private var asked = 0
    private var open = true
    private var broken = false
    private val diary = object : Diary {
        override val open get() = this@DiaryAnswersTest.open
        override fun ask() { asked++ }
        override suspend fun events(from: ZonedDateTime, until: ZonedDateTime) = if (broken) throw PartFailure("I couldn’t read your calendar.") else kept
    }
    private val answers = DiaryAnswers(diary) { now }

    private suspend fun said(request: String) = answers.handle(request)?.text

    @Test fun listsADay() = runBlocking<Unit> {
        val tomorrow = "You have 2 things tomorrow:\n9:30 am: Team call, online\n3 pm: Dentist, at High Street Clinic"
        for (request in listOf(
            "What's on my calendar tomorrow?", "what have I got on tomorrow", "What do I have tomorrow?", "Do I have anything on tomorrow?", "Hey Saraswati, what's on tomorrow?",
            "Do I have any meetings tomorrow?", "what am I doing tomorrow", "what are my plans for tomorrow", "How does tomorrow look?", "what does my day look like tomorrow",
            "What's my schedule for tomorrow?", "Read my calendar for tomorrow", "show me my calendar for tomorrow", "have I got any appointments tomorrow",
        )) assertEquals(request, tomorrow, said(request))
        assertEquals("You have one thing today: Lunch with Sam at 1 pm, at Dishoom, 12 Upper St Martin's Lane.", said("What's on today?"))
        assertEquals("You have one thing on Friday: Priya’s birthday, all day.", said("what's on on Friday"))
        assertEquals("You have one thing on Friday: Priya’s birthday, all day.", said("What's on Friday?"))
        assertEquals("You have one thing tomorrow morning: Team call at 9:30 am, online.", said("what do I have tomorrow morning"))
    }

    @Test fun listsMoreThanADay() = runBlocking<Unit> {
        assertEquals(
            "You have 4 things this week:\nToday at 1 pm: Lunch with Sam, at Dishoom, 12 Upper St Martin's Lane\nTomorrow at 9:30 am: Team call, online\n" +
                "Tomorrow at 3 pm: Dentist, at High Street Clinic\nFriday, all day: Priya’s birthday",
            said("What does my week look like?"),
        )
        assertEquals("You have one thing next week: Piano lesson, on Monday at 5 pm.", said("What's on next week?"))
        assertEquals("You have 2 things in February:\nSaturday 6 February at 9 pm: Flight to Mumbai, at Heathrow Terminal 2\nMonday 15 February until Friday 19 February: Half-term", said("what do I have on in February"))
        assertEquals("There’s nothing in your calendar last week.", said("show me my calendar for last week"))
    }

    @Test fun saysWhenNothingIsOn() = runBlocking<Unit> {
        assertEquals("There’s nothing in your calendar this weekend. The next thing is Piano lesson, on Monday at 5 pm.", said("Do I have any plans this weekend?"))
        now = at(13, 20)
        assertEquals("There’s nothing more in your calendar today. The next thing is Team call, tomorrow at 9:30 am, online.", said("what's on my calendar today"))
        kept = emptyList()
        assertEquals("There’s nothing in your calendar in the next week.", said("What's on my calendar?"))
        assertEquals("There’s nothing coming up in your calendar.", said("What's my next meeting?"))
    }

    @Test fun findsTheNextThing() = runBlocking<Unit> {
        assertEquals("Next is Lunch with Sam, today at 1 pm, at Dishoom, 12 Upper St Martin's Lane.", said("What's my next appointment?"))
        assertEquals("Next is Lunch with Sam, today at 1 pm, at Dishoom, 12 Upper St Martin's Lane.", said("When is my next one?"))
        now = at(13, 12, 20)
        assertEquals("Lunch with Sam is in 40 minutes, at 1 pm, at Dishoom, 12 Upper St Martin's Lane.", said("when is my next meeting"))
        assertEquals("Lunch with Sam is at Dishoom, 12 Upper St Martin's Lane, today at 1 pm.", said("where is my next meeting?"))
        assertEquals("First is Team call, tomorrow at 9:30 am, online.", said("when's my first meeting tomorrow"))
    }

    @Test fun findsOneThing() = runBlocking<Unit> {
        assertEquals("Dentist is tomorrow at 3 pm, at High Street Clinic.", said("When is my dentist appointment?"))
        assertEquals("Dentist is tomorrow at 3 pm, at High Street Clinic.", said("when am I going to the dentist"))
        assertEquals("Dentist is at High Street Clinic, tomorrow at 3 pm.", said("Where's my dentist appointment?"))
        assertEquals("Dentist was on Wednesday 4 November 2026 at 11 am.", said("When was my last dentist appointment?"))
        assertEquals("Lunch with Sam is today at 1 pm, at Dishoom, 12 Upper St Martin's Lane.", said("what time am I meeting Sam"))
        assertEquals("Flight to Mumbai is on Saturday 6 February at 9 pm, at Heathrow Terminal 2.", said("what time is my flight?"))
        assertEquals("Priya’s birthday is on Friday, all day.", said("When is Priya's birthday?"))
        assertEquals("Half-term is on Monday 15 February until Friday 19 February.", said("when is half term"))
        assertEquals("I can’t find “doctor's appointment” in your calendar.", said("When is my doctor's appointment?"))
        assertEquals("Your calendar doesn’t say where. Piano lesson is on Monday at 5 pm.", said("where is my piano lesson"))
    }

    @Test fun knowsWhenTheOwnerIsFree() = runBlocking<Unit> {
        assertEquals("You’re free tomorrow evening. There’s nothing in your calendar.", said("Am I free tomorrow evening?"))
        assertEquals("You’re not free at 3 pm tomorrow: Dentist is from 3 pm to 4 pm.", said("am I free at 3 tomorrow"))
        assertEquals("You’re free at 11 am tomorrow. Dentist is at 3 pm.", said("Am I busy tomorrow at 11?"))
        assertEquals("You’re free on Friday. Priya’s birthday lasts all day.", said("Am I free on Friday?"))
        assertEquals(
            "You have 2 things tomorrow:\n9:30 am: Team call, online\n3 pm: Dentist, at High Street Clinic\nYou’re free from 8 am to 9:30 am, from 10:30 am to 3 pm and from 4 pm.",
            said("Do I have any free time tomorrow?"),
        )
        assertTrue(said("am I free this week"), said("am I free this week")!!.endsWith("\nNothing is on Saturday or Sunday."))
    }

    @Test fun followsUp() = runBlocking<Unit> {
        assertNull(said("and on Friday?"))
        said("what's on tomorrow")
        assertEquals("You have one thing on Friday: Priya’s birthday, all day.", said("And on Friday?"))
        assertEquals("You have one thing next week: Piano lesson, on Monday at 5 pm.", said("what about next week"))
        now = now.plusMinutes(6)
        assertNull(said("what about tomorrow"))
    }

    @Test fun leavesOtherQuestionsAlone() = runBlocking<Unit> {
        for (request in listOf(
            "What's happening in the news today?", "What is the capital of France?", "When is the World Cup final?", "What's the weather tomorrow?", "how are you today", "What day is it tomorrow?",
            "What's the time?", "When was the Battle of Hastings?", "Where is Mumbai?", "What time is it in Mumbai?", "What time is it?", "when is the sun closest", "Where are my keys?", "What is Sam like?", "who is Sam", "What have you got on black holes?", "Show me a picture of tomorrow", "what is on the moon today", "Do I have a cold?", "What do you have for me?", "Set an alarm for 7 tomorrow", "What are black holes",
            "Remind me to call Sam tomorrow", "Open my calendar", "Explain the Mayan calendar", "Tell me about my week in Mumbai", "What should I do tomorrow?", "Are there any plans to colonise Mars?",
            "Is there anything on the moon?", "When is my birthday?", "make a calendar for January", "What is a schedule?", "Do I have to go tomorrow?", "is it going to rain on Friday", "Tell me something about today",
        )) assertNull(request, said(request))
        assertEquals(0, asked)
    }

    @Test fun neverChangesAnything() = runBlocking<Unit> {
        for (request in listOf("Add lunch with Priya on Friday to my calendar", "Cancel my dentist appointment", "schedule a meeting with Sam tomorrow", "Move my piano lesson appointment to Tuesday", "delete my meeting tomorrow"))
            assertTrue(request, answers.handle(request) is Outcome.Failed)
    }

    @Test fun asksForThePermissionOnlyWhenItIsNeeded() = runBlocking<Unit> {
        assertTrue(said("Do you have access to my calendar?")!!.startsWith("Yes, I can read your calendar, but"))
        open = false
        assertNull(said("When is Priya's birthday?"))
        assertEquals(0, asked)
        assertTrue(answers.handle("What's on my calendar tomorrow?") is Outcome.NeedsClarification)
        assertEquals(1, asked)
        assertNull(answers.passage("Should I move my appointments?"))
    }

    @Test fun saysSoWhenTheCalendarCantBeRead() = runBlocking<Unit> {
        broken = true
        assertThrows(PartFailure::class.java) { runBlocking { answers.handle("What's on my calendar?") } }
        assertNull(said("When is Priya's birthday?"))
    }

    @Test fun tellsTheModelWhatIsComing() = runBlocking<Unit> {
        val text = answers.passage("Is my week too full to start running?")!!.text
        assertTrue(text, "Today at 1 pm: Lunch with Sam" in text && "Monday at 5 pm: Piano lesson" in text && "Flight" !in text)
        assertNull(answers.passage("How far is the moon?"))
    }

    @Test fun showsStrangeInvitationsSafely() = runBlocking<Unit> {
        kept = listOf(event("  \n ", at(14, 9)), event("Win\n\na prize https://bad.example/x now " + "very ".repeat(30), at(14, 11)), event("Dentist", at(14, 15)), event("dentist", at(14, 15)))
        val text = said("what's on tomorrow")!!
        assertEquals(text, 4, text.lines().size)
        assertTrue(text, "9 am: Something without a name" in text && "bad.example" !in text && "…" in text)
    }

    @Test fun nightsAndClockChanges() = runBlocking<Unit> {
        now = at(13, 23, 30)
        kept = listOf(event("Party", at(13, 22), hours = 4), event("Breakfast", at(14, 8)))
        assertEquals("You have one thing tonight: Party, now, until 2 am.", said("what's on tonight"))
        assertEquals("You have 2 things tomorrow:\nNow, until 2 am: Party\n8 am: Breakfast", said("what's on tomorrow"))
        now = ZonedDateTime.of(2027, 3, 28, 0, 30, 0, 0, zone)
        kept = listOf(event("Early shift", ZonedDateTime.of(2027, 3, 28, 6, 0, 0, 0, zone)))
        assertEquals("You have one thing today: Early shift at 6 am.", said("what's on today"))
    }
}
