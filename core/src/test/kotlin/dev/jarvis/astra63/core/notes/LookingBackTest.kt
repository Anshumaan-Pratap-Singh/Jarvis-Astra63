package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.memory.JdbcSql
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LookingBackTest {
    private val now = ZonedDateTime.parse("2026-12-24T09:00:00Z")
    private fun note(id: String, text: String, daysAgo: Long = 0, fact: Boolean = false) = now.minusDays(daysAgo).toInstant().toEpochMilli().let { Note(id, text, it, it, fact) }

    private val file = File.createTempFile("notes", ".test").also { it.delete() }
    private var facts = emptyList<Memory>()
    private val notes = LinkedNotes({ JdbcSql(file) }, { facts }, Clock.fixed(now.toInstant(), ZoneOffset.UTC))
    private fun ask(text: String) = runBlocking { notes.command(text) }
    private fun told(text: String) = (ask(text) as Outcome.Answered).text

    @After fun tidyUp() = runBlocking {
        notes.close()
        file.delete()
        Unit
    }

    @Test fun nothingComesFromNothing() {
        assertEquals(LookBack(), NoteMap().lookBack(now))
        assertTrue(told("Look back").startsWith("There is nothing"))
    }

    @Test fun oldNotesComeBackOnTheirDay() {
        val map = NoteMap(listOf(note("w", "Began the pottery course", 7), note("x", "Something in between", 9), note("y", "Moved into the flat", 365), note("z", "Finished school", 730 + 1)))
        assertEquals(listOf("A week ago" to "w", "A year ago" to "y"), map.lookBack(now).earlier.map { it.first to it.second.id }.take(2))
        assertEquals(emptyList<String>(), NoteMap(listOf(note("x", "Something in between", 9))).lookBack(now).earlier.map { it.second.id })
    }

    @Test fun aSparkIsNeverMadeOfLinkedOnesAndStaysForTheDay() {
        val many = (0 until 12).map { note("n$it", "Something worth writing down, number $it") }
        val map = NoteMap(many, links = (0 until 10).map { "n$it" to "n${it + 1}" })
        for (turn in 0 until 50) {
            val (one, other) = map.lookBack(now, turn = turn).spark!!
            assertTrue(kotlin.math.abs(one.id.drop(1).toInt() - other.id.drop(1).toInt()) > 2 || "n11" in listOf(one.id, other.id))
            assertEquals(one to other, map.lookBack(now.plusHours(5), turn = turn).spark)
        }
        assertTrue((0 until 10).map { map.lookBack(now, turn = it).spark }.distinct().size > 5)
        assertNull("Two facts have nothing to say to each other", NoteMap(listOf(note("a", "I live in Leeds now", fact = true), note("b", "My cat is called Biscuit", fact = true))).lookBack(now).spark)
        assertNull(NoteMap(many.take(2), links = listOf("n0" to "n1")).lookBack(now).spark)
    }

    @Test fun knowsOpenQuestionsAndDecisions() {
        for (open in listOf("Why do I sleep badly on Sundays?", "Question: how do bees find home", "# Question: is it worth it?\n\nI keep coming back to this.", "**Question:** where to live\n\n**Answer:** "))
            assertTrue(open, note("a", open).isOpenQuestion())
        for (not in listOf("Buy milk", "Question: how do bees find home\n\n**Answer:** By the sun", "He asked me: why? And I didn't know.", "Questions for the exam are in the folder"))
            assertFalse(not, note("a", not).isOpenQuestion())
        for (decision in listOf("Decision: take the job in Leeds", "# Decision: which phone\n\n**On:** 1 May 2026", "I've decided to stop eating meat", "I decided on the blue one")) assertTrue(decision, note("a", decision).isDecision())
        assertFalse(note("a", "She has decided to leave").isDecision())
        val made = NoteMap(listOf(note("old", "I've decided to stop eating meat", 31), note("new", "I decided on the blue one", 3), note("done", "Decision: buy the bike\n\n**How it turned out:** Great", 60)))
        assertEquals(listOf("old"), made.lookBack(now).decisions.map { it.id })
        assertEquals("Not now", emptyList<Note>(), made.lookBack(now, mapOf("old" to now.minusDays(2).toInstant().toEpochMilli())).decisions)
        assertEquals("But again a month later", 1, made.lookBack(now, mapOf("old" to now.minusDays(30).toInstant().toEpochMilli())).decisions.size)
    }

    @Test fun findsWhatMayNotAgree() {
        val disagreeing = listOf(
            "The dentist is on 3 May at the clinic" to "The dentist is on 5 May at the clinic", "Owen likes coffee with milk" to "Owen doesn't like coffee with milk",
            "The gym class is on Monday evening" to "Gym class is on Thursday evening", "The wifi router is in the hall, price 40 pounds" to "The wifi router is in the hall, price 60 pounds",
        )
        for ((one, other) in disagreeing) assertTrue("$one / $other", disagree(note("a", one), note("b", other)))
        val fine = listOf(
            "The dentist is on 3 May" to "The dentist on 3 May is in Mill Lane", "Owen likes coffee" to "Priya doesn't like coffee", "I live in Leeds" to "I hate onions",
            "Chapter 3 is about supply and demand" to "The exam covers chapter 5, inflation", "Is the dentist on 3 May at the clinic?" to "The dentist is on 5 May at the clinic",
        )
        for ((one, other) in fine) assertFalse("$one / $other", disagree(note("a", one), note("b", other)))
        val map = NoteMap(listOf(note("a", disagreeing[0].first, 5), note("b", disagreeing[0].second)), related = listOf("a" to "b"))
        assertEquals(listOf("a" to "b"), map.lookBack(now).disagreeing.map { it.first.id to it.second.id })
        assertEquals(0, map.lookBack(now, mapOf("a b" to 1L)).disagreeing.size)
    }

    @Test fun asksAboutOldMemoriesThatCanChange() {
        val map = NoteMap(listOf(note("job", "I work at the library", 200, true), note("birth", "My birthday is on 3 May", 400, true), note("new", "I live in Leeds", 20, true), note("note", "The shop opens at eight", 300)))
        val back = map.lookBack(now)
        assertEquals(listOf("job"), back.ageing.map { it.id })
        assertEquals(listOf("note"), back.alone.map { it.id })
        assertEquals(0, map.lookBack(now, mapOf("job" to now.toInstant().toEpochMilli())).ageing.size)
    }

    @Test fun gathersPeopleAndMonths() {
        val map = NoteMap(listOf(note("a", "My sister Priya is allergic to nuts", 40, true), note("b", "Lunch with Priya: she wants to move to Spain", 2), note("c", "# Person: Omar Haddad\n\n**How we met:** at school"), note("d", "The Priyanka film was good")))
        val people = map.lookBack(now).people.toMap()
        assertEquals(listOf("a", "b"), people["Priya"]?.map { it.id })
        assertEquals(listOf("c"), people["Omar Haddad"]?.map { it.id })
        assertEquals("One film is nobody", setOf("Priya", "Omar Haddad"), people.keys)
        assertEquals(listOf("2026-12", "2026-11"), map.lookBack(now).months.map { it.first.toString() })
    }

    @Test fun understandsTimes() {
        val today = LocalDate.of(2026, 12, 24) // A Thursday.
        fun days(text: String) = daysOf(text, today).let { "${it.start} ${it.endInclusive}" }
        assertEquals("2026-12-14 2026-12-20", days("last week"))
        assertEquals("2026-12-21 2026-12-24", days("this week"))
        assertEquals("2026-11-01 2026-11-30", days("last month"))
        assertEquals("2026-03-01 2026-03-31", days("in March"))
        assertEquals("2025-12-01 2025-12-31", days("last December"))
        assertEquals("2024-02-01 2024-02-29", days("in February 2024"))
        assertEquals("2026-12-23 2026-12-23", days("yesterday"))
        assertEquals("2025-01-01 2025-12-31", days("last year"))
    }

    @Test fun understandsHowItIsAsked() {
        val asked = mapOf(
            "Look back" to NoteCommand.LookBack, "Hey Saraswati, look back over my notes please" to NoteCommand.LookBack, "Surprise me with two notes" to NoteCommand.Spark,
            "What are my open questions?" to NoteCommand.Questions, "Show me my decisions" to NoteCommand.Decisions, "Do any of my notes contradict each other?" to NoteCommand.Disagreeing,
            "What did I note last week?" to NoteCommand.During("last week"), "What did I note down in March 2025?" to NoteCommand.During("in march 2025"), "Show me my notes from yesterday" to NoteCommand.During("yesterday"),
            "How has my thinking about university changed?" to NoteCommand.Thinking("university"), "How have my views changed on meat?" to NoteCommand.Thinking("meat"),
            "Brief me on Priya" to NoteCommand.Person("Priya"), "What should I know before I meet Priya tomorrow?" to NoteCommand.Person("Priya"), "I'm meeting Priya tonight, what should I remember?" to NoteCommand.Person("Priya"),
            "The answer to my question about bees is they follow the sun" to NoteCommand.Answer("bees", "They follow the sun"), "My decision about the bike turned out great" to NoteCommand.TurnedOut("the bike", "great"),
            "Note this question: how do bees find home?" to NoteCommand.Save("Question: how do bees find home?"),
        )
        for ((text, command) in asked) assertEquals(text, command, noteCommand(text))
        for (other in listOf("Look back at the Roman empire", "What happened last week?", "How has my computer changed?", "I'm meeting Priya tonight", "What did I say yesterday?", "Show me the weather in March", "How did Rome change over time?", "My decision is final", "What is a spark plug?", "Give me an answer to the question of life"))
            assertNull(other, noteCommand(other))
    }

    @Test fun answersFromWhatWasKept() = runBlocking {
        facts = listOf(Memory("p", "My sister Priya is allergic to nuts", now.minusDays(90).toInstant().toEpochMilli(), 1))
        notes.restore(listOf(note("a", "Lunch with Priya: she wants to move to Spain", 8), note("q", "Why do bees always find home?", 3), note("d", "I've decided to buy the red bike", 45), note("m", "Meat: I could never give it up", 200), note("n", "Meat: two weeks without it and I feel fine", 10)), emptyList())
        told("Brief me on Priya").let { assertTrue(it, "nuts" in it && "Spain" in it && it.indexOf("Spain") < it.indexOf("nuts")) }
        assertNull("The world, not a note", ask("Brief me on inflation"))
        told("How has my thinking about meat changed?").let { assertTrue(it, it.indexOf("never give") in 0 until it.indexOf("feel fine")) }
        told("What did I note last week?").let { assertTrue(it, "Spain" in it && "bees" !in it) }
        assertTrue("bees" in told("What are my open questions?"))
        assertTrue(ask("The answer to my question about bees is: they follow the sun") is Outcome.Succeeded)
        assertTrue(ask("My decision about the bike turned out great") is Outcome.Succeeded)
        val now = notes.map().notes.associate { it.id to it.text }
        assertEquals("Why do bees always find home?\n\n**Answer:** They follow the sun", now["q"])
        assertEquals("I've decided to buy the red bike\n\n**How it turned out:** great", now["d"])
        assertTrue("no open questions" in told("What are my open questions?"))
        assertNotEquals(told("Surprise me with my notes"), "")
    }

    @Test fun fillsInTheEmptyLineOfATemplate() {
        assertEquals("**Answer:** Yes\n\nmore", answeredWith("**Answer:** \n\nmore", "Yes "))
        assertEquals("a\n\n**How it turned out:** Fine", turnedOut("a\n", "Fine"))
    }

    @Test fun remembersWhatIsFine() {
        val kept = File.createTempFile("seen", ".json").also { it.delete() }
        val seen = Seen(kept)
        assertEquals(emptyMap<String, Long>(), seen.all())
        seen.add("a b", 1_766_000_000_000)
        seen.add("c", 2)
        assertEquals(mapOf("a b" to 1_766_000_000_000, "c" to 2L), Seen(kept).all())
        seen.keepOnly(setOf("a", "c"))
        assertEquals(setOf("c"), seen.all().keys)
        kept.writeText("{broken")
        assertEquals(emptyMap<String, Long>(), seen.all())
        kept.delete()
    }
}
