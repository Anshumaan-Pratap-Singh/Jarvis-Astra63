package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.memory.memoryCommand
import dev.jarvis.astra63.core.memory.testClock
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EditRequestsTest {
    private val file = File.createTempFile("edits", ".notes").also { it.delete() }
    private val facts = File.createTempFile("edits", ".facts").also { it.delete() }
    private val memory = LongTermMemory({ JdbcSql(facts) }, testClock)
    private val notes = LinkedNotes({ JdbcSql(file) }, { memory.search("", Int.MAX_VALUE) }, testClock).also { it.changeFact = memory::edit }

    /** As in the chat: memory hears it first. */
    private suspend fun say(text: String) = (memory.command(text) ?: notes.command(text))?.text
    private suspend fun texts() = notes.map().notes.map { it.text }

    @After fun tidyUp() = runBlocking {
        notes.close()
        memory.close()
        file.delete()
        facts.delete()
        Unit
    }

    @Test fun understandsWhatShouldChange() {
        for ((said, wanted) in mapOf(
            "Change my note about the party to the party is on Friday" to EditCommand("the party", Edit.Rewrite("The party is on Friday")),
            "update my memory about Priya to say that she lives in Leeds" to EditCommand("Priya", Edit.Rewrite("She lives in Leeds")),
            "Can you edit the note about going to Rome to say: Rome is off" to EditCommand("going to Rome", Edit.Rewrite("Rome is off")),
            "change my note about going to Rome to Rome is off" to EditCommand("going", Edit.Ask),
            "In my shopping note, change milk to oat milk" to EditCommand("shopping", Edit.Swap(listOf("milk" to "oat milk"))),
            "replace Friday with Monday in the note about the party, please" to EditCommand("the party", Edit.Swap(listOf("Friday" to "Monday"))),
            "add eggs to my shopping note" to EditCommand("shopping", Edit.Append("Eggs")),
            "Add to my note about the party: bring a cake" to EditCommand("the party", Edit.Append("Bring a cake")),
            "remove milk from my note about shopping" to EditCommand("shopping", Edit.Cut("milk")),
            "delete the second line from that note" to EditCommand(null, Edit.Cut("the second line")),
            "edit my last note" to EditCommand(null, Edit.Ask),
        )) {
            assertEquals(said, wanted, editCommand(said))
            assertNull(said, memoryCommand(said))
        }
        for (other in listOf(
            "add a note to my diary note", "delete my note about milk", "change the volume to 5", "remove the link from my note about milk to my note about tea", "add milk to my shopping list", "change the timer to ten minutes",
            "Can I change my note about milk?", "note this: change the oil", "correct my grammar", "move my note about milk to Recipes", "replace the battery with a new one", "forget everything", "take a note",
        )) assertNull(other, editCommand(other))
    }

    @Test fun changesExactlyWhatWasSaid() = runBlocking {
        notes.add("The party is on Friday at Sam's. Bring milk, eggs and flour")
        notes.add("Milk is cheaper at the market")
        assertEquals("Changed. It now says “The party is on Monday at Sam's. Bring milk, eggs and flour”.", say("In my note about the party, change Friday to Monday"))
        say("remove eggs and flour from my note about the party")
        say("change milk to oat milk in my party note")
        say("add ask Priya too to my party note")
        assertEquals(listOf("The party is on Monday at Sam's. Bring oat milk. Ask Priya too", "Milk is cheaper at the market"), texts())
        assertEquals("“Milk is cheaper at the market” doesn’t have “cheese” in it, so I left it as it was.", say("replace cheese with butter in my note about the market"))
        assertEquals("I couldn’t find a note about “unicorns”.", say("change my note about unicorns to hello there"))
        assertTrue(say("edit my note about the market")!!.endsWith("What should it say instead?"))
        assertTrue(say("Milk costs one pound at the market")!!.startsWith("Changed."))
        assertTrue("Milk costs one pound at the market" in texts())
    }

    @Test fun changesMemoriesAndAsksWhichOne() = runBlocking {
        memory.command("Remember that my sister Priya lives in Leeds")
        assertEquals("Changed. It now says “your sister Priya lives in York”.", say("Change Leeds to York in my memory about Priya"))
        assertEquals("My sister Priya lives in York", memory.search("Priya").single().text)
        notes.add("Bread needs salt")
        notes.add("Bread needs time")
        assertTrue(say("change my note about bread to bread needs heat")!!.endsWith("Which one should I change?"))
        assertTrue(say("the second one")!!.startsWith("Changed."))
        assertEquals(1, texts().count { it == "Bread needs heat" })
        assertTrue(say("edit my note about heat")!!.endsWith("say instead?"))
        assertEquals("OK, I’ve left it as it was.", say("never mind"))
    }

    @Test fun manyDeletionsNeedAYesOfTheirOwn() = runBlocking {
        for (city in listOf("Leeds", "York", "Hull", "Derby", "Bath", "Truro")) memory.command("Remember that the red bicycle shop in $city opens at nine")
        val before = memory.search("bicycle").size
        assertEquals(6, before)
        say("forget everything about the red bicycle shop")!!.let { assertTrue(it, "Which one" in it) }
        memory.command("all of them")!!.text.let { assertTrue(it, it.startsWith("That deletes 6 memories for good")) }
        assertEquals(before, memory.search("bicycle").size)
        assertTrue(memory.command("no") is Outcome.Cancelled)
        say("forget everything about the red bicycle shop")
        memory.command("all of them")
        assertTrue(memory.command("yes") is Outcome.Succeeded)
        assertTrue(memory.search("bicycle").isEmpty())
    }
}
