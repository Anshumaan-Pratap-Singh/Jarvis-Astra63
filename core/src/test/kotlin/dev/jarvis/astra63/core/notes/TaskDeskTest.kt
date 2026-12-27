package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.LongTermMemory
import java.io.File
import java.time.Clock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskDeskTest {
    /** A Saturday. */
    private val clock = ZonedDateTime.parse("2026-12-26T14:00:00+00:00[Europe/London]").let { Clock.fixed(it.toInstant(), it.zone) }
    private val today = LocalDate.now(clock)
    private val file = File.createTempFile("tasks", ".notes").also { it.delete() }
    private val facts = File.createTempFile("tasks", ".facts").also { it.delete() }
    private val memory = LongTermMemory({ JdbcSql(facts) }, clock)
    private val notes = LinkedNotes({ JdbcSql(file) }, { memory.search("", Int.MAX_VALUE) }, clock)

    @After fun close() = runBlocking { notes.close(); memory.close(); file.delete(); facts.delete(); Unit }

    private suspend fun say(words: String) = notes.command(words)?.text

    @Test fun addsAndListsTasks() = runBlocking {
        assertEquals("Added to your tasks: “Call the dentist”, due Monday 28 December, 5 pm. I’ll remind you.", say("Add a task to call the dentist on Monday at 5"))
        assertEquals("Added to your tasks: “Buy milk”.", say("Add buy milk to my to-do list"))
        assertEquals("Added to your tasks: “Water the plants”, every week, due today.", say("New task: water the plants every week"))
        val all = notes.map()
        assertEquals("To do", all.notes.single().title)
        assertEquals(listOf("Water the plants", "Call the dentist", "Buy milk"), all.tasks().map { it.words })
        assertEquals("You have 3 open tasks.\n\n- Water the plants, due today\n- Call the dentist, due Monday 28 December, 5 pm\n- Buy milk", say("What's on my to-do list?"))
        assertEquals("- Water the plants, due today", say("What do I have to do today?"))
        assertEquals("- Call the dentist, due Monday 28 December, 5 pm", say("What tasks are due on Monday?"))
        assertEquals("Nothing is overdue.", say("What's overdue?"))
    }

    @Test fun changesTasks() = runBlocking {
        say("Add a task to call the dentist"); say("Add a task to write to Tom every week")
        assertEquals("Done: “Call the dentist”.", say("Tick off call the dentist"))
        assertEquals("That one is already done.", say("Tick off call the dentist"))
        assertEquals("“Call the dentist” is open again.", say("Mark call the dentist as to do"))
        assertEquals("You’re on “Call the dentist” now.", say("Mark call the dentist as doing"))
        assertEquals("“Call the dentist” is now due Friday 1 January.", say("Move the task call the dentist to Friday"))
        assertEquals("Done: “Write to Tom”. It comes again on Saturday 2 January.", say("I've finished the task write to Tom"))
        assertEquals("I took “Call the dentist” off your list.", say("Remove the task call the dentist"))
        assertEquals("I couldn’t find a task about “the dentist”.", say("Remove the task the dentist"))
    }

    @Test fun leavesOtherRequestsAlone() = runBlocking {
        say("Add a task to call the dentist")
        for (words in listOf(
            "What's on TV", "What is on in Paris today", "Set a timer for 5 minutes", "Check the weather", "Mark Twain was born when?", "How is the weather", "Add 5 and 7", "Remind me to call Mum at 5",
            "What is stuck in my drain?", "What is the goal of life", "How is Paris", "When was Einstein's birthday", "Move the sofa to the left", "What do I have to do to get a passport", "Add milk to the coffee", "Start a timer",
            "What is the deadline for tax returns", "What tasks can a robot do",
        )) assertNull(words, say(words))
    }

    @Test fun keepsProjects() = runBlocking {
        say("Make a project called Garden"); say("Make a project called Novel")
        assertEquals("Added to Garden: “Dig the pond”.", say("Add a task to the Garden project: dig the pond"))
        assertEquals("Added to Garden: “Buy seeds”.", say("Add buy seeds to my tasks for the Garden project"))
        assertEquals("The goal of Garden is now “A pond with frogs”.", say("The goal of Garden is a pond with frogs"))
        assertEquals("Garden is due 1 March 2027. I’ll remind you a week before and on the day.".replace("1 March 2027", "Monday 1 March"), say("The deadline of my Garden project is 1 March"))
        say("Tick off buy seeds")
        val project = notes.map().projects().first()
        assertEquals(0.5f, project.progress)
        assertEquals("Dig the pond", project.next)
        assertEquals("- **Novel** is stuck, because it has no next step.", say("What's stuck?"))
        assertEquals("You have 2 projects.\n\n- **Garden**: 1 of 2 tasks done; next: Dig the pond; due Monday 1 March\n- **Novel**: stuck, because it has no next step", say("How are my projects going?"))
        assertTrue(say("How is my Garden project going?")!!.contains("**Goal:** A pond with frogs"))
        assertEquals(1, notes.map().notes.size)
    }

    @Test fun knowsBirthdays() = runBlocking {
        memory.command("Remember that my sister Anna's birthday is on 1 January"); notes.add("# Tom Baker\n\n**How we met:** school\n**Birthday:** 3 May 1996")
        notes.add("Priya was born on 28 December 2000. Ben's birthday is June 5th.")
        notes.add("My birthday is on 4 April")
        val all = notes.map().birthdays(today)
        assertEquals(listOf("Priya", "Your sister Anna", "Tom Baker", "Ben"), all.map { it.who.replaceFirstChar(Char::uppercase) })
        assertEquals("Priya’s birthday is on Monday 28 December, in 2 days, turning 26.", say("Whose birthday is next?")!!.lines().first().removePrefix("- ").removeSuffix(".") + ".")
        assertEquals("Your sister Anna’s birthday is on Friday 1 January, in 6 days.", say("Birthdays next month".let { "Which birthdays are next month" }))
        val bells = notes.bells()
        assertEquals(8, bells.size)
        assertEquals("Your sister Anna’s birthday is in a week", bells.first { it.at == LocalDateTime.parse("2026-12-25T09:00") }.label)
    }

    @Test fun oldAndNewNotesAreFound() = runBlocking {
        val id = notes.add("- [ ] Pay tomorrow")
        assertEquals("- [ ] Pay 📅 2026-12-27", notes.map().notes.single().text)
        val task = notes.map().tasks().single()
        assertTrue(notes.tasks.set(task, TaskState.DONE))
        assertEquals("- [x] Pay 📅 2026-12-27 ✅ 2026-12-26", notes.map().notes.single { it.id == id }.text)
        assertTrue(notes.command("What tasks do I have?") is Outcome.Answered)
    }
}
