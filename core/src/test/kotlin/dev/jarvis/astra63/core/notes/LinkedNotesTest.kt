package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.agreedOrder
import dev.jarvis.astra63.core.memory.JdbcSql
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LinkedNotesTest {
    private class SteppingClock : Clock() {
        var now: Instant = Instant.parse("2026-12-23T12:00:00Z")
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId) = this
        override fun instant(): Instant = now.also { now = now.plusMillis(5) }
    }

    private val clock = SteppingClock()
    private val file = File.createTempFile("notes", ".test").also { it.delete() }
    private var facts = emptyList<Memory>()
    private var notes = LinkedNotes({ JdbcSql(file) }, { facts }, clock)

    private fun say(text: String, before: Pair<String, String>? = null) = runBlocking { notes.command(text, before?.first, before?.second) }
    private fun texts() = runBlocking { notes.map().notes.map { it.text } }
    private fun links() = runBlocking {
        val map = notes.map()
        map.links.map { (a, b) -> setOf(map.notes.single { it.id == a }.text, map.notes.single { it.id == b }.text) }.toSet()
    }

    @After fun tidyUp() = runBlocking {
        notes.close()
        file.delete()
        Unit
    }

    @Test fun restoresWhatIsMissingWithItsLinks() = runBlocking {
        facts = listOf(Memory("fact", "Likes tea", 1, 1))
        notes.add("Buy milk")
        val old = listOf(Note("a", "Buy milk", 10, 10), Note("b", "Milk goes in tea", 20, 30, byJarvis = true), Note("c", " ", 1, 1))
        val links = listOf("a" to "b", "b" to "fact", "b" to "gone")
        assertEquals(1, notes.restore(old, links))
        assertEquals(listOf("Likes tea", "Milk goes in tea", "Buy milk"), texts())
        assertEquals(setOf(setOf("Buy milk", "Milk goes in tea"), setOf("Milk goes in tea", "Likes tea")), links())
        assertEquals(old[1], notes.map().notes.single { it.id == "b" })
        assertEquals(0, notes.restore(old, links))
    }

    @Test fun recallsNotesAboutARequestAndFollowsTheirLinks() = runBlocking {
        facts = listOf(Memory("priya", "My sister Priya is allergic to nuts", 1, 1), Memory("home", "I live in Leeds", 2, 2))
        val saved = listOf(
            Note("cake", "Birthday cake idea: lemon drizzle with almonds", 3, 3), Note("shop", "The bakery on Mill Lane opens at eight", 4, 4),
            Note("far", "Mill Lane is closed to cars in June", 5, 5), Note("day", "Had a good day at the lake", 6, 6),
        )
        notes.restore(saved, listOf("cake" to "priya", "cake" to "shop", "shop" to "far"))
        suspend fun recalled(request: String, vararg ids: String) = notes.recall(request, facts.filter { it.id in ids }).map { it.id }

        assertEquals("One step along the links, facts included", listOf("cake", "priya", "shop"), recalled("What was my birthday cake idea?").let { listOf(it.first()) + it.drop(1).sorted() })
        assertEquals("From a memory to the note linked to it", listOf("cake"), recalled("What is Priya allergic to?", "priya"))
        assertEquals("What was recalled already is left out", listOf("cake", "shop"), recalled("What was my birthday cake idea?", "priya"))
        assertEquals(emptyList<String>(), recalled("How was your day?"))
        assertEquals(emptyList<String>(), recalled("What is the capital of Peru?"))
        assertEquals(emptyList<String>(), recalled("Where do I live?", "home"))

        facts = emptyList()
        assertEquals("A forgotten fact stays forgotten", listOf("cake", "shop"), recalled("What was my birthday cake idea?"))
        notes.edit("cake", "Buy candles")
        assertEquals(emptyList<String>(), recalled("What was my birthday cake idea?"))
        notes.deleteAll()
        assertEquals(emptyList<String>(), recalled("candles"))
    }

    @Test fun relatedNotesAreNotLinks() {
        for (text in listOf("A continuous function has no jumps", "Buy oat milk", "A continuous function on a closed interval is bounded")) runBlocking { notes.add(text) }
        val map = runBlocking { notes.map() }
        assertTrue(map.links.isEmpty())
        assertEquals(listOf(setOf(map.notes[0].id, map.notes[2].id)), map.related.map { setOf(it.first, it.second) })
    }

    @Test fun savesOnlyWhenAskedAndLinksOnlyAfterAYes() {
        assertNull(say("A continuous function has no jumps"))
        assertTrue(texts().isEmpty())
        assertEquals(Outcome.Succeeded("Noted: “A continuous function has no jumps”."), say("Note this"))
        val offer = say("Note this: a continuous function on a closed interval is bounded")!!
        assertEquals("Noted: “A continuous function on a closed interval is bounded”. It looks related to “A continuous function has no jumps”. Shall I link them?", offer.text)
        assertNull("The yes must reach the notes", agreedOrder("Yes", offer.text, ZonedDateTime.now(clock)))
        assertTrue(links().isEmpty())
        assertTrue(say("No") is Outcome.Cancelled)
        assertTrue(links().isEmpty())
        say("Note this: a continuous function can take every value between two others")
        assertEquals("Linked to “A continuous function has no jumps” and “A continuous function on a closed interval is bounded”.".length, say("Yes")!!.text.length)
        assertEquals(2, links().size)
        assertNull("The question is settled", say("Yes"))
    }

    @Test fun oneOfSeveralCanBeLinked() {
        say("Note this: a sequence converges to a limit")
        say("Note this: a series is a sequence of partial sums")
        say("No")
        val offer = say("Note this: a sequence that is bounded and monotone converges")!!.text
        assertTrue(offer, "1, “A sequence converges to a limit”; 2, “A series" in offer)
        say("Yes, just the second one")
        assertEquals(setOf(setOf("A sequence that is bounded and monotone converges", "A series is a sequence of partial sums")), links())
    }

    @Test fun aQuestionLapsesWhenTheOwnerMovesOn() = runBlocking {
        say("Note this: a set is a collection")
        say("Note this: the empty set is a set without members")
        notes.movedOn()
        assertNull(say("Yes"))
        say("Note this: a power set is the set of every subset")
        assertNull(say("What's the weather like?"))
        assertNull(say("Yes"))
        say("Note this: a set is countable if a list can hold it")
        clock.now = clock.now.plusSeconds(180)
        assertNull(say("Yes"))
        assertTrue(links().isEmpty())
    }

    @Test fun asksForTheWordsWhenThereAreNone() {
        assertEquals(Outcome.NeedsClarification("What should I note?"), say("Note this"))
        assertEquals(Outcome.Succeeded("Noted: “Every prime above two is odd”."), say("every prime above two is odd"))
        say("New note")
        assertNull("A new request is no note", say("Set a timer for five minutes"))
        say("New note")
        assertTrue(say("Never mind") is Outcome.Cancelled)
        assertNull(say("What's the capital of Peru?"))
        assertTrue("A question is not a note", say("Note this") is Outcome.NeedsClarification)
        say("Never mind")
        assertNull(say("Don't save this, but I failed the test"))
        assertTrue(say("Note this") is Outcome.NeedsClarification)
        assertEquals(1, texts().size)
    }

    @Test fun keepsAReplyAndSaysWhoseItIs() = runBlocking {
        assertNull(say("What is a prime?"))
        assertTrue(say("Note your answer", "What is a prime?" to "A number with two divisors.") is Outcome.Succeeded)
        assertTrue(notes.map().notes.single().byJarvis)
        assertTrue(say("Find my note about divisors")!!.text.startsWith("You kept this from one of my replies: “A number"))
        assertNull(say("What is a group?"))
        assertTrue("An older reply isn't what he means", say("Note your answer", "What is a prime?" to "Something older.") is Outcome.NeedsClarification)
    }

    @Test fun findsLinksAndDeletesByVoice() {
        for (text in listOf("Bayes turns the odds around", "The Eiffel tower is in Paris", "Paris has forty bridges")) { say("Note this: $text"); say("No") }
        assertEquals("“Bayes turns the odds around”", say("Find my notes about Bayes")!!.text)
        assertEquals("You have 2 notes about that: 1, “The Eiffel tower is in Paris”; 2, “Paris has forty bridges”.", say("What did I note about Paris?")!!.text)
        assertEquals("I couldn’t find a note about “whales”.", say("Find my notes about whales")!!.text)
        assertNull(say("Show me the notes of C major"))
        assertTrue(say("Link my note about Bayes to my note about the Eiffel tower") is Outcome.Succeeded)
        assertTrue("Eiffel" in say("What's linked to my note about Bayes?")!!.text)
        assertTrue("Eiffel" in say("Find my notes about Bayes")!!.text)
        assertTrue(say("Unlink my note about Bayes from the Eiffel tower") is Outcome.Succeeded)
        assertTrue(links().isEmpty())
        assertTrue(say("Delete my note about bridges") is Outcome.NeedsClarification)
        assertEquals(3, texts().size)
        assertEquals("Deleted “Paris has forty bridges”.", say("Yes")!!.text)
        assertEquals("That deletes all 2 notes and their links for good. Shall I go ahead?", say("Delete all my notes")!!.text)
        assertTrue(say("No") is Outcome.Cancelled)
        assertEquals(2, texts().size)
        say("Delete all my notes")
        say("Yes")
        assertTrue(texts().isEmpty())
    }

    @Test fun rememberedFactsAreNodesThatCanBeLinked() = runBlocking {
        facts = listOf(Memory("m1", "My sister is called Priya", 1, 1), Memory("m2", "I live in Leeds", 2, 2))
        assertEquals("Noted: “Ideas for Priya's wedding speech”. It looks related to “your sister is called Priya”. Shall I link them?", say("Note this: ideas for Priya's wedding speech")!!.text)
        say("Yes please")
        assertEquals(1, links().size)
        assertEquals(listOf(true, true, false), notes.map().notes.map { it.fact })
        notes.link("m1", "m2")
        assertEquals(2, links().size)
        assertTrue("Deleting a note never reaches memory", say("Delete my note about Leeds") is Outcome.Answered)
        facts = facts.drop(1)
        assertTrue("A forgotten fact takes its links along", links().isEmpty())
    }

    @Test fun nothingSecretOrTooLongIsKept() = runBlocking {
        assertTrue(say("Note this: my PIN is 4821") is Outcome.Failed)
        assertTrue(say("Note this: " + "very long ".repeat(300)) is Outcome.Failed)
        assertTrue(say("Note this: P(A|B)=P(A∩B)/P(B)") is Outcome.Succeeded)
        for (bad in listOf(" ", "The door code is 1234")) try {
            notes.add(bad)
            throw AssertionError(bad)
        } catch (_: PartFailure) {
        }
        assertEquals(1, texts().size)
    }

    @Test fun survivesARestartAndLeavesNoTraceOfDeletedText() = runBlocking {
        notes.add("Alpha is first")
        notes.add("Zanzibar is an island")
        val (alpha, island) = notes.map().notes
        notes.link(island.id, alpha.id)
        notes.link(alpha.id, island.id)
        notes.close()
        notes = LinkedNotes({ JdbcSql(file) }, { facts }, clock)
        assertEquals(1, notes.map().links.size)
        notes.edit(alpha.id, "Alpha comes \"first\"")
        val saved = notes.exportJson()
        assertTrue(saved, "\"Alpha comes \\\"first\\\"\"" in saved && alpha.id in saved.substringAfter("\"links\""))
        notes.delete(island.id)
        assertTrue(notes.map().links.isEmpty())
        notes.close()
        val bytes = file.readBytes().toString(Charsets.ISO_8859_1)
        assertFalse("Zanzibar" in bytes)
        assertFalse("Alpha is first" in bytes)
    }

    /**
     * Sample notes with some links made by hand. Many of the other offers make sense too, such as Taylor series with geometric
     * series, so this guards against offers getting worse and doesn't measure how good they are.
     */
    @Test fun offersSensibleLinks() {
        val samples = javaClass.getResource("/notes.tsv")!!.readText().trim().lines().map { it.split('\t') }
        val all = samples.mapIndexed { index, (_, title, text) -> Note("$index", "$title. $text", index.toLong(), index.toLong()) }
        val wanted = samples.flatMapIndexed { index, row -> row[3].split(',').filter { it.isNotEmpty() }.map { setOf("$index", it) } }.toSet()
        val offered = all.indices.flatMap { index -> Related(all.take(index)).to(all[index], 3).map { setOf("$index", it.id) } }
        val right = offered.count { it in wanted }
        assertTrue("$right of ${offered.size} offers were made by hand too", right * 5 >= offered.size * 2)
        assertTrue("$right of ${wanted.size} links made by hand were offered", right * 3 >= wanted.size)
    }

    @Test fun staysQuickWithThousandsOfNotes() {
        val words = "river stone cloud maple candle engine violin harbour copper meadow lantern pepper".split(' ')
        val many = List(3_000) { Note("$it", "${words[it % 12]} ${words[it * 7 % 11]} number$it stands beside the ${words[it * 5 % 9]}", 0, 0) }
        val began = System.nanoTime()
        assertTrue(Related(many).about("violin").isNotEmpty())
        assertTrue("${(System.nanoTime() - began) / 1_000_000} ms", System.nanoTime() - began < 3_000_000_000)
    }
}
