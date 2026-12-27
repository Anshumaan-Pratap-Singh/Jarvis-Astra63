package dev.jarvis.astra63.core.actions

import java.time.LocalDate
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DatesAskedTest {
    private val christmasEve = ZonedDateTime.parse("2026-12-24T13:10:20+00:00[Europe/London]")

    private fun check(vararg asked: Pair<String, String>, now: ZonedDateTime = christmasEve) =
        assertEquals(asked.joinToString("\n") { (request, answer) -> "$request: $answer" }, asked.joinToString("\n") { (request) -> "$request: ${dateAnswer(request, now)}" })

    @Test fun countsTheDaysUntilOne() = check(
        "How many days until Christmas?" to "Christmas is tomorrow.",
        "How many days till the 5th of March?" to "It’s 71 days until Friday 5 March.",
        "How many weeks until Easter?" to "It’s 13 weeks and 3 days until Easter, on Sunday 28 March.",
        // What the microphone made of "until".
        "How many weeks will the 5th of March?" to "It’s 10 weeks and 1 day until Friday 5 March.",
        "How long until Good Friday" to "It’s 13 weeks and 1 day until Good Friday, on 26 March.",
        "How many sleeps until Boxing Day?" to "It’s 2 sleeps until Boxing Day, on Saturday 26 December.",
        "How many months until Halloween" to "It’s 10 months and 7 days until Halloween, on Sunday 31 October 2027.",
        "How long until the weekend?" to "It’s 2 days until the weekend, on Saturday 26 December.",
        "How many days until Friday?" to "That’s tomorrow.",
        "How far away is Easter?" to "It’s 13 weeks and 3 days until Easter, on Sunday 28 March.",
        "How many days are left in the year?" to "There are 7 days left after today.",
    )

    @Test fun countsTheHoursUntilOne() = check(
        "How long until 6 pm?" to "It’s 4 hours 49 minutes until 6 pm.",
        "Hey Saraswati, how long until 6?" to "It’s 4 hours 49 minutes until 6 pm.",
        "How many hours until midnight?" to "It’s 10 hours 49 minutes until midnight tonight.",
        "How many minutes until 2 o'clock?" to "It’s 50 minutes until 2 pm.",
        "How long until 7 am tomorrow" to "It’s 17 hours 49 minutes until 7 am tomorrow.",
    )

    @Test fun countsTheDaysSinceOne() = check(
        "How many days since Christmas?" to "It’s been 364 days since Christmas, which was on Thursday 25 December 2025.",
        "How long since the 1st of January 2000?" to "It’s been 26 years, 11 months and 23 days since Saturday 1 January 2000.",
        "How long ago was Halloween" to "7 weeks and 5 days ago, on Saturday 31 October.",
    )

    @Test fun knowsTheDayOfADate() = check(
        "What day is Christmas this year?" to "Christmas is on Friday 25 December.",
        "When is Easter?" to "Easter is on Sunday 28 March.",
        "When's Pancake Day?" to "Pancake Day is on Tuesday 9 February.",
        "What date is Good Friday?" to "Good Friday is on 26 March.",
        "When is Mother's Day?" to "Mother’s Day in the UK is on Sunday 7 March.",
        "What day of the week is the 14th of February?" to "14 February 2027 is a Sunday.",
        "What day was the 1st of January 2000?" to "1 January 2000 was a Saturday.",
        "What day was the first of January two thousand" to "1 January 2000 was a Saturday.",
        "What day was the third of May nineteen ninety eight" to "3 May 1998 was a Sunday.",
        "What day was the 5th of March" to "5 March was a Thursday.",
        "What day is the 29th of February?" to "29 February 2028 is a Tuesday.",
        "What date is next Friday?" to "This Friday is 25 December, and the one after it is 1 January.",
        "What date is Monday?" to "Monday is 28 December.",
        "What date was last Tuesday?" to "Last Tuesday was 22 December.",
    )

    @Test fun movesTheClockAndTheCalendar() = check(
        "What time will it be in 45 minutes?" to "It will be 1:55 pm.",
        "What time will it be in 12 hours" to "It will be 1:10 am tomorrow.",
        "What time was it 2 hours ago?" to "It was 11:10 am.",
        "What's 3 weeks from today?" to "That’s Thursday 14 January.",
        "What day will it be in 100 days?" to "That’s Saturday 3 April.",
        "What's the date in 3 months" to "That’s Wednesday 24 March.",
        "What date was it 10 days ago" to "That was Monday 14 December.",
    )

    @Test fun knowsTheClocksElsewhere() = check(
        "What time is it in Tokyo?" to "It’s 10:10 pm in Tokyo, 9 hours ahead of you.",
        "What time is in Mumbai?" to "It’s 6:40 pm in Mumbai, 5 hours 30 minutes ahead of you.",
        "What's the time in New York right now?" to "It’s 8:10 am in New York, 5 hours behind you.",
        "What time is it in India?" to "It’s 6:40 pm in India, 5 hours 30 minutes ahead of you.",
        "What time is it in Auckland" to "It’s 2:10 am on Friday in Auckland, 13 hours ahead of you.",
        "What time is it in the US?" to "It’s 8:10 am in New York and 5:10 am in Los Angeles.",
        "What's the time in the UK" to "It’s 1:10 pm in the UK, the same as here.",
        "What day is it in Sydney?" to "It’s Friday 25 December in Sydney.",
        "What's the time difference between London and Mumbai?" to "Mumbai is 5 hours 30 minutes ahead of London.",
        "How many hours ahead is Tokyo?" to "Tokyo is 9 hours ahead of you.",
    )

    /** In summer, London is an hour ahead of itself in winter. India never changes its clocks. */
    @Test fun knowsWhenTheClocksChange() = check(
        "What time is it in India?" to "It’s 5:30 pm in India, 4 hours 30 minutes ahead of you.",
        now = ZonedDateTime.parse("2026-07-01T13:00:00+01:00[Europe/London]"),
    )

    @Test fun knowsTheYear() = check(
        "How many days are there in February?" to "February has 28 days in 2026.",
        "How many days does March have" to "March has 31 days.",
        "Is it a leap year?" to "No, 2026 is not a leap year.",
        "Is twenty twenty eight a leap year?" to "Yes, 2028 will be a leap year.",
        "When is the next leap year?" to "The next one is 2028.",
        "What week is it?" to "It’s week 52.",
    )

    @Test fun leavesTheRestToOthers() {
        for (request in listOf(
            "What time is it?", "What's the date?", "What's on on Friday?", "When was the war", "When is the match on Friday?", "When is my dentist appointment?", "How long to boil an egg",
            "How long to get to London", "How many days to climb Everest?", "What day is best for a haircut?", "What is the 4th of July?", "How long before bed should I eat?", "How many minutes to 5 km",
            "What time is dinner in 2 hours?", "What time is it in Narnia?", "What's the time in space?", "When was Christmas invented?", "When is Christmas celebrated in Russia?", "How long until my alarm?",
            "How long until dinner?", "How many days until my birthday?", "How long until summer?", "How far away is the moon?", "How far is London?", "How long will the trip to London take?", "How many days will it rain?", "Wake me up in 3 hours", "How long is left on my timer?",
        )) assertNull(request, dateAnswer(request, christmasEve))
    }

    /** From the tables of the Church of England. */
    @Test fun findsEaster() {
        val easters = listOf("2024-03-31", "2025-04-20", "2026-04-05", "2027-03-28", "2028-04-16", "2029-04-01", "2030-04-21", "2038-04-25")
        for (day in easters) {
            val date = LocalDate.parse(day)
            assertEquals("Easter", dateAnswer("When is Easter ${date.year}?", christmasEve)?.substringBefore(" is")?.substringBefore(" was"))
            assertEquals(dateAnswer("What day is Easter in ${date.year}?", christmasEve), dateAnswer("When is Easter ${date.year}?", christmasEve))
            assert(" ${date.dayOfMonth} ${date.month.name.lowercase().replaceFirstChar { it.uppercase() }}" in dateAnswer("When is Easter ${date.year}?", christmasEve)!!) { day }
        }
    }

    @Test fun knowsEveryPlaceItLists() {
        for (place in listOf("uk", "Mumbai", "San Francisco", "New York City", "Kyiv", "Bali", "Buenos Aires", "St Petersburg", "Rio de Janeiro", "Russia", "Brazil", "Mexico", "Indonesia", "Canada", "Australia", "Doha", "Hanoi", "Wellington"))
            assert(placeCalled(place) != null) { place }
        assertNull(placeCalled("the kitchen"))
    }
}
