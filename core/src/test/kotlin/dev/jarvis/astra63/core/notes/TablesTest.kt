package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.testClock
import dev.jarvis.astra63.core.visual.readPicture
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tables, numbers over time and rundowns. The clock stands on Tuesday 22 December 2026, noon. */
class TablesTest {
    private val file = File.createTempFile("tables", ".notes").also { it.delete() }
    private val notes = LinkedNotes({ JdbcSql(file) }, clock = testClock)
    private val now = ZonedDateTime.now(testClock)

    @After fun close() = runBlocking { notes.close(); file.delete(); Unit }

    private suspend fun say(words: String) = notes.command(words)
    private suspend fun told(words: String) = say(words)?.text

    /** Puts a note into the past. */
    private suspend fun on(day: String, text: String, title: String? = null) {
        val at = LocalDate.parse(day).atTime(10, 0).toInstant(ZoneOffset.UTC).toEpochMilli()
        notes.restore(listOf(Note("$day-${text.hashCode()}", text, at, at, title = title)), emptyList())
    }

    @Test fun understandsRanges() {
        fun range(words: String) = rangeOf(words, now)?.let { "${it.start} ${it.endInclusive}" }
        assertEquals("2026-12-16 2026-12-22", range("my week"))
        assertEquals("2026-11-23 2026-12-22", range("my month"))
        assertEquals("2026-12-14 2026-12-20", range("last week"))
        assertEquals("2026-11-01 2026-11-30", range("November"))
        assertEquals("2026-01-03 2026-01-10", range("3 to 10 January"))
        assertEquals("2026-03-01 2026-04-04", range("between 1 March and 4 April"))
        assertEquals("2025-12-28 2026-01-05", range("from 28 December to 5 January"))
        assertEquals("2026-12-18 2026-12-22", range("since Friday"))
        assertEquals("2026-12-20 2026-12-22", range("the last three days"))
        assertEquals("2026-10-01 2026-12-22", range("October to December"))
        assertEquals("2025-01-01 2025-12-31", range("2025"))
        assertNull(range("the French Revolution"))
        assertNull(range("apples to oranges"))
    }

    @Test fun makesTablesFromFields() = runBlocking {
        on("2026-12-01", "# Book: The Dispossessed\n\n**By:** Ursula Le Guin\n**Started:** 1 December 2026\n**Rating:** 9")
        on("2026-12-05", "# Book: Emma\n\n**By:** Jane Austen\n**Started:** 5 December 2026\n**Rating:** 7")
        on("2026-12-06", "The bins go out on Monday")
        assertEquals("| Note | Author | Rating |\n| --- | --- | --- |\n| The Dispossessed | Ursula Le Guin | 9 |\n| Emma | Jane Austen | 7 |", told("Make a table of my books with author and rating, sorted by rating highest first")!!.substringBefore("\n\n"))
        assertEquals("| Note | Rating |\n| --- | --- |\n| The Dispossessed | 9 |", told("Show me a table of my books with rating where rating is over 8")!!.substringBefore("\n\n"))
        assertEquals("Saved as the note “Books”. The table in it stays up to date by itself.", told("Save that table"))
        assertEquals("my books with rating where rating is over 8", notes.map().notes.last().let { tableWords(it.text) })
        on("2026-12-07", "# Book: Ulysses\n\n**Rating:** 10")
        assertEquals(2, notes.map().table("books with rating where rating is over 8", now, sure = true)!!.rows.size)
        assertTrue(told("Show my books table")!!.contains("Ulysses"))
        assertNull(say("Make a table of the planets"))
        assertNull(say("Draw a table with four legs"))
    }

    @Test fun makesTablesOfTasksAndProjects() = runBlocking {
        say("Make a project called Garden"); say("Add a task to the Garden project: dig the pond tomorrow"); say("Add a task to call Mum")
        assertEquals("| Task | Due | State |\n| --- | --- | --- |\n| Dig the pond | tomorrow | To do |\n| Call Mum |  | To do |", told("Make a table of my open tasks")!!.substringBefore("\n\n"))
        assertEquals("| Project | Next step | Deadline | Progress |\n| --- | --- | --- | --- |\n| Garden | Dig the pond |  | 0% |", told("Give me a table of my projects")!!.substringBefore("\n\n"))
        assertEquals(1, notes.map().table("tasks for Garden", now)!!.rows.size)
    }

    @Test fun tracksNumbers() = runBlocking {
        on("2026-12-18", "I slept 7 hours and ran 5 km"); on("2026-12-19", "Slept 450 minutes. Ran 3 km, then ran 2 km more"); on("2026-12-20", "Sleep: 6.5 hours"); on("2026-12-21", "I went to sleep at 11")
        val sleep = notes.map().track("sleep", ZoneOffset.UTC)!!
        assertEquals(listOf(7.0, 7.5, 6.5), sleep.readings.map { it.value })
        assertEquals("hours", sleep.unit)
        assertEquals(listOf(5.0, 5.0), notes.map().track("run", ZoneOffset.UTC)!!.readings.map { it.value })
        val shown = say("Show me a chart of my sleep") as Outcome.Answered
        assertEquals("It went from 7 hours on 18 Dec to 6.5 hours on 20 Dec, over 3 days with a number. The average is 7 hours, the lowest 6.5 hours and the highest 7.5 hours.", shown.text)
        assertNotNull(readPicture(shown.picture!!))
        assertTrue(shown.picture, "trend \"18 Dec\" 7, \"19 Dec\" 7.5, \"20 Dec\" 6.5 \"hours\"" in shown.picture!!)
        assertNull(say("Draw a graph of y = 2x"))
        assertNull(say("Make a chart of the population of France"))
    }

    @Test fun logsNumbers() = runBlocking {
        assertEquals("Logged: weight, 72.4 kg.", told("Log my weight as 72.4 kg"))
        assertEquals("Logged: weight, 73 kg for 21 December 2026.", told("Log weight 73 kg yesterday")!!.substringBefore(" Before"))
        assertEquals("- 2026-12-21: 73 kg\n- 2026-12-22: 72.4 kg", notes.map().notes.single().text)
        assertEquals(listOf("Weight"), notes.map().tracked(ZoneOffset.UTC).map { it.name })
        assertTrue(told("How has my weight changed?")!!.startsWith("It went from 73 kg on 21 Dec to 72.4 kg on 22 Dec"))
        assertEquals("Logged: water, 3 glasses.", told("Log 3 glasses of water"))
    }

    @Test fun givesARundownOnlyOfDays() = runBlocking {
        on("2026-12-15", "I decided to stay vegetarian"); on("2026-12-16", "The library shuts at nine"); on("2026-11-02", "An old one")
        say("Add a task to call Mum"); say("Tick off call Mum")
        val week = told("Give me a rundown of the last ten days")!!
        assertTrue(week, week.startsWith("Your rundown of 13 to 22 December 2026. 2 notes, 1 task done."))
        assertTrue(week, "**Decided**\n\n- I decided to stay vegetarian" in week && "**Done**\n\n- Call Mum" in week && "- The library shuts at nine" in week && "An old one" !in week)
        assertTrue("An old one" in told("Rundown of November")!!)
        assertEquals("I kept nothing for you from 1 to 30 June 2026, and nothing was due.", told("Give me a rundown of June"))
        for (words in listOf("Give me a rundown of the French Revolution", "What did I do wrong", "Write a review of Emma", "Recap")) assertNull(words, say(words))
    }
}
