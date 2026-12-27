package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.memory.testClock
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ShelvesTest {
    private val file = File.createTempFile("shelves", ".notes").also { it.delete() }
    private val facts = File.createTempFile("shelves", ".facts").also { it.delete() }
    private val memory = LongTermMemory({ JdbcSql(facts) }, testClock)
    private var notes = open()
    private fun open() = LinkedNotes({ JdbcSql(file) }, { memory.search("", Int.MAX_VALUE) }, testClock).also {
        it.keepFact = { said -> memory.command("Remember that $said") }
        it.changeFact = memory::edit
    }

    /** Sorts by single words, as the real one does by what they mean. */
    private val brain = object : Brain {
        var asked = 0
        override suspend fun awaitReady() = Unit
        override suspend fun prepare(system: String, history: List<Exchange>) = Unit
        override fun reply(prompt: Prompt): Flow<String> {
            asked++
            val lines = prompt.message.lines()
            return flowOf(
                when {
                    "one category and one note" in prompt.system -> {
                        val (category, note) = lines[0].lowercase() to lines[1].lowercase()
                        if ("project" in category && "build" in note || "recipes" in category && "oven" in note) "Yes" else "No, it doesn't."
                    }
                    "making, building, writing" in prompt.system -> if ("build" in lines[0].lowercase()) "Yes" else "No"
                    "name of a topic" in prompt.system -> if (lines[0].removePrefix("Topic: ").lowercase().split(' ').any { it in lines[1].lowercase() }) "Yes" else "No"
                    "belong together" in prompt.system -> "None"
                    "in their own life" in prompt.system -> if ("Carter" in lines[1] || "Patel" in lines[1]) "Yes" else "No"
                    "title" in prompt.system -> if ("shed" in prompt.message) "The shed" else "Chess program"
                    else -> "None"
                },
            )
        }
    }
    private val organiser = Organiser(brain, memory, notes)

    private suspend fun shelf(name: String) = notes.map().shelves.single { it.name == name }
    private suspend fun textsOn(name: String) = notes.map().let { map -> map.on(map.shelves.single { it.name == name }).map { it.text }.toSet() }
    private suspend fun say(text: String) = notes.command(text)?.text

    @After fun tidyUp() = runBlocking {
        notes.close()
        memory.close()
        file.delete()
        facts.delete()
        Unit
    }

    @Test fun sortsEverythingWhenAsked() = runBlocking {
        for (order in listOf("Now, auto-sort the notes in memory.", "Sort my notes", "Can you organise all my notes into categories please", "sort the memories", "Put my notes into the right categories", "categorise my notes again", "Sort my notes out", "Finish the sort", "finish sorting", "Continue sorting my notes", "carry on with the sort", "Auto-sort my unsorted memories",
            "those aren't in my memories, I mean look they'll my memories, find the unsorted ones and sort them",
            "I did not mean in a clean sequential list, I meant sort them using our sorting mechanisms such as put it into the category, subcategory, subtopic, and then topic.",
            "Find the unsorted notes or memories and sort them", "go through my memories and put them in the right topics")) {
            assertEquals(order, ShelfCommand.SortAll, shelfCommand(order))
        }
        for (other in listOf("sort my notes into Recipes", "sort these numbers: 3, 1, 2", "how do I sort a list", "group the notes about soup under Recipes", "sort my life out", "How do you sort notes into categories?", "remember to sort the unsorted post", "put the kettle on", "group these words by topic")) assertTrue(other, shelfCommand(other) != ShelfCommand.SortAll)
        for (text in listOf("I build a shed", "I build a boat", "Rex is a dog")) notes.add(text)
        assertTrue("Not on a computer", say("sort my notes")!!.contains("on your phone"))
        notes.sortsHere = true
        assertEquals("I’ll sort your notes now. 3 have no place yet. Keep me open, because it can take a few minutes. I’ll tell you when I’m done.", say("Now, auto-sort the notes in memory."))
        assertTrue(notes.sortAsked)
        organiser.work()
        assertEquals("Your notes are sorted. 2 of 3 have a place, and one has none yet.", notes.sortedAll())
        assertEquals("Said once", null, notes.sortedAll())
        // What fitted nowhere is looked at again.
        val before = brain.asked
        organiser.work()
        assertEquals(before, brain.asked)
        say("sort my notes")
        organiser.work()
        assertTrue(brain.asked > before)
        Unit
    }

    @Test fun tellsHowFarTheSortingIsAndGoesOnAfterItWasClosed() = runBlocking {
        for (question in listOf("Are my notes sorted?", "Did you sort my notes?", "Have you finished sorting?", "Is the sort done yet?", "How far are you with the sorting?", "Are you still sorting?", "How long will the sorting take?", "how's the sorting going")) {
            assertEquals(question, ShelfCommand.SortProgress(true), shelfCommand(question))
        }
        for (other in listOf("Is it raining?", "how far is Leeds", "is the kettle done", "how long does sorting a list take in Python")) assertTrue(other, shelfCommand(other) !is ShelfCommand.SortProgress)
        for (text in listOf("I build a shed", "I build a boat", "Rex is a dog")) notes.add(text)
        assertNull("About something else", say("Is it done?"))
        assertEquals("3 notes have no place yet. Say “sort my notes”, and I’ll go through them.", say("Are my notes sorted?"))
        notes.sortsHere = true
        say("sort my notes")
        assertTrue(say("Is it done?")!!.startsWith("Not yet. I’ve done about 0%"))
        organiser.work(4)
        val far = notes.sortedSoFar()
        assertTrue("$far%", far in 1..99)
        notes.close()
        notes = open()
        notes.sortsHere = true
        assertTrue("Asked for before it was closed", notes.sortWanted())
        assertTrue(say("finish the sort")!!.startsWith("I’m still sorting: about $far%"))
        var steps = 0
        Organiser(brain, memory, notes).work { steps++ }
        assertTrue(steps > 1)
        assertEquals("Your notes are sorted. 2 of 3 have a place, and one has none yet.", notes.sortedAll())
        assertTrue(say("is it done?")!!.startsWith("One note has no place yet."))
        notes.close()
        notes = open()
        assertTrue(!notes.sortWanted())
    }

    @Test fun beginsWithItsCategoriesAndTakesMore() = runBlocking {
        assertEquals(listOf(PEOPLE to ShelfKind.PEOPLE, PROJECTS to ShelfKind.PROJECTS, EDUCATION to ShelfKind.EDUCATION, PLACES to ShelfKind.PLACES), notes.map().shelves.map { it.name to it.kind })
        assertEquals("I made the category “Recipes”, and I’ll sort your notes into it.", say("Make a new category called recipes"))
        assertEquals("I made “Baking” in Recipes.", say("Add a topic called baking in recipes"))
        assertEquals("I made “Bread” in Baking.", say("Create a subtopic in Baking called bread."))
        assertEquals("I made “Garden wall” in $PROJECTS.", say("add a project called garden wall"))
        assertEquals("$PROJECTS › Garden wall", notes.map().shelves.let { it.pathOf(shelf("Garden wall")) })
        assertEquals(ShelfKind.PROJECTS, shelf("Garden wall").kind)
        assertTrue(say("make a topic called cakes")!!.startsWith("In which category"))
        assertTrue("Nothing goes deeper", notes.command("add a topic called rolls in bread") is Outcome.Failed)
        assertTrue(notes.command("make a category called Recipes") is Outcome.Failed)
        assertEquals("“Recipes” is now called “Food”.", say("rename the recipes category to food"))
        assertEquals("I removed the category “Food”. Its notes are all still here.", say("delete the food category"))
        assertEquals(listOf(PEOPLE, PROJECTS, "Garden wall", EDUCATION, PLACES), notes.map().shelves.map { it.name })
        notes.close()
        notes = open()
        assertEquals("They are there the next time", 5, notes.map().shelves.size)
    }

    @Test fun leavesAloneWhatIsAboutNoCategory() = runBlocking {
        notes.add("The kettle is broken")
        for (other in listOf("put the kettle in the kitchen", "what's in Paris?", "show me Priya", "rename my file to report", "take the bins out of the garage", "call me an ambulance", "what's in the news", "move the timer to 5 minutes", "open the camera", "add milk to my shopping list")) {
            assertNull(other, notes.command(other))
        }
    }

    @Test fun theOwnerPutsNotesInAsManyPlacesAsTheyLike() = runBlocking {
        say("make a category called Recipes")
        say("Note this: the lasagne from Priya needs two hours")
        assertEquals("“The lasagne from Priya needs two hours” is now in Recipes.", say("put it in recipes"))
        assertEquals("“The lasagne from Priya needs two hours” is now in $PROJECTS.", say("also put the note about lasagne in projects"))
        assertEquals(setOf("The lasagne from Priya needs two hours"), textsOn("Recipes") intersect textsOn(PROJECTS))
        assertEquals("Noted under Recipes: “Soup needs salt”.", say("Add a note to recipes: soup needs salt"))
        assertEquals(2, textsOn("Recipes").size)
        assertTrue(say("what's in recipes?")!!.contains("Soup needs salt"))
        assertEquals("“Soup needs salt” is no longer in Recipes.", say("take the note about soup out of recipes"))
        assertTrue(say("what's not sorted?")!!.contains("Soup needs salt"))
        say("move the note about lasagne to my people to remember")
        assertTrue(textsOn("Recipes").isEmpty() && textsOn(PROJECTS).isEmpty() && textsOn(PEOPLE).size == 1)
        assertTrue(say("What are my categories?")!!.contains("**Recipes** (0 notes)"))
    }

    @Test fun jarvisSortsTheRestAndNeverMovesWhatTheOwnerPlaced() = runBlocking {
        notes.add("I want to build a shed behind the house")
        notes.add("Build the shed roof before June")
        notes.add("The bins go out on Monday")
        val placed = notes.add("Build a chess program")
        say("make a category called Fun")
        notes.putOn(placed, shelf("Fun").id)
        memory.command("Remember that my sister Priya lives in Leeds")
        notes.add("Priya wants to come to the concert")
        organiser.work()

        assertEquals(setOf("I want to build a shed behind the house", "Build the shed roof before June"), textsOn("The shed"))
        assertEquals("Saraswati leaves it where the owner put it", setOf("Build a chess program"), textsOn("Fun"))
        assertFalse(notes.map().shelves.any { it.name == "Chess program" })
        assertEquals(2, textsOn("Priya").size)
        assertEquals(listOf("The bins go out on Monday"), notes.map().unsorted().map { it.text })
        val calls = brain.asked
        assertEquals(0, organiser.work())
        assertEquals("Nothing is asked twice", calls, brain.asked)

        // Taken away by the owner, so it stays away.
        val roof = notes.map().notes.single { "roof" in it.text }
        notes.takeOff(roof.id, shelf("The shed").id)
        organiser.work()
        assertEquals(1, textsOn("The shed").size)

        // A new place makes him look again.
        notes.add("Lasagne: two hours in the oven")
        organiser.work()
        assertEquals(2, notes.map().unsorted().count { it.id != roof.id })
        say("make a category called recipes")
        organiser.work()
        assertEquals(setOf("Lasagne: two hours in the oven"), textsOn("Recipes"))

        // A person that is removed doesn't come back, but their notes stay.
        say("delete the topic Priya")
        organiser.work()
        assertFalse(notes.map().shelves.any { it.name == "Priya" })
        assertEquals(2, notes.map().notes.count { "Priya" in it.text })
    }

    private suspend fun people() = notes.map().let { map -> map.shelves.inside(map.shelves.first { it.kind == ShelfKind.PEOPLE }).associate { shelf -> shelf.name to map.on(shelf).map { it.text }.toSet() } }

    @Test fun everyPersonHasAPlaceByTheirFullName() = runBlocking {
        memory.command("Remember that my brother is called Owen James Hart")
        memory.command("Remember that my name is spelt Rowan Peter Hart")
        notes.add("Whenever you say my name, use the Welsh pronunciation")
        memory.command("Remember that my sister Priya lives in Leeds")
        notes.add("Priya wants to come to the concert")
        notes.add("My OrbiTrading project has guides to firms such as Optiver, IMC, Jane Street and Goldman Sachs")
        notes.add("I applied to Jane Street and Goldman Sachs")
        organiser.work()
        assertEquals(setOf("Owen James Hart", "Rowan Peter Hart", "Priya"), people().keys)
        assertEquals(1, people()["Owen James Hart"]!!.size)
        assertEquals(2, people()["Rowan Peter Hart"]!!.size)
        assertEquals("Nobody is left over", 2, people()["Priya"]!!.size)

        // Named once, so the model judges.
        notes.add("I met Daniel Carter at the careers fair, with people from Optiver")
        organiser.work()
        assertEquals(setOf("Owen James Hart", "Rowan Peter Hart", "Priya", "Daniel Carter"), people().keys)
        notes.delete(notes.map().notes.single { "Carter" in it.text }.id)

        // The full name comes later.
        notes.add("Dinner with Priya Shah on Friday")
        organiser.work()
        assertEquals(setOf("Owen James Hart", "Rowan Peter Hart", "Priya Shah"), people().keys)
        assertEquals(3, people()["Priya Shah"]!!.size)

        // Another one with the same first name.
        notes.add("My colleague Priya Patel likes tea")
        organiser.work()
        assertEquals(setOf("Dinner with Priya Shah on Friday"), people()["Priya Shah"])
        assertEquals(setOf("My colleague Priya Patel likes tea"), people()["Priya Patel"])
        val asked = notes.doubt()!!
        assertTrue(asked, "Priya Shah or Priya Patel" in asked || "Priya Patel or Priya Shah" in asked)
        val told = say("Priya Shah")!!
        assertTrue(told, "Priya Shah" in told)
        organiser.work()
        assertEquals(2, people()["Priya Shah"]!!.size)
        assertEquals(1, notes.map().doubts().size)
        say("neither")
        val calls = brain.asked
        organiser.work()
        assertEquals("Not asked again", 0, notes.map().doubts().size)
        assertEquals(calls, brain.asked)
    }

    @Test fun aNameGoesWithTheLastThatWasSaidAboutThem() = runBlocking {
        memory.command("Remember that my brother Quentin plays the drums")
        organiser.work()
        assertEquals(1, textsOn("Quentin").size)
        memory.delete(memory.search("Quentin").single().id)
        assertEquals(listOf(PEOPLE, PROJECTS, EDUCATION, PLACES), notes.map().shelves.map { it.name })
        notes.tidyUp()
        assertFalse("Quentin" in notes.exportJson())
        notes.deleteAll()
        assertEquals(listOf(PEOPLE, PROJECTS, EDUCATION, PLACES), notes.map().shelves.map { it.name })
    }

    @Test fun movesAndRestores() = runBlocking {
        val a = notes.addShelf("Food", null)
        val b = notes.addShelf("Baking", a)
        val c = notes.addShelf("Bread", b)
        val home = notes.addShelf("Home", null)
        assertThrows(PartFailure::class.java) { runBlocking { notes.moveShelf(a, c) } }
        assertThrows(PartFailure::class.java) { runBlocking { notes.moveShelf(a, home) } }
        notes.moveShelf(b, home)
        val id = notes.add("Rye needs a day")
        notes.putOn(id, c)
        val before = notes.map()
        notes.deleteAll()
        notes.restore(before.notes, before.links)
        notes.restoreShelves(before.shelves)
        assertEquals("Home › Baking › Bread", notes.map().shelves.let { all -> all.pathOf(all.single { it.name == "Bread" }) })
        assertEquals(setOf("Rye needs a day"), textsOn("Home"))
        assertEquals(before.shelves.size, notes.map().shelves.size)
    }

    // ---- Disagreement ----

    @Test fun tellsWhatDisagreesBeforeItSaves() = runBlocking {
        notes.add("The dentist appointment is on Friday")
        val asked = notes.command("Note this: the dentist appointment is on Tuesday")
        assertTrue(asked is Outcome.NeedsClarification)
        assertTrue(asked!!.text, "The dentist appointment is on Friday" in asked.text)
        assertEquals("Nothing is saved before the answer", 1, notes.map().notes.size)
        assertTrue(notes.command("leave it") is Outcome.Cancelled)
        assertEquals(1, notes.map().notes.size)

        notes.command("Note this: the dentist appointment is on Tuesday")
        assertTrue(notes.command("save it anyway") is Outcome.Succeeded)
        assertEquals(2, notes.map().notes.size)
    }

    @Test fun replacesOverridesAndRewords() = runBlocking {
        val old = notes.add("The dentist appointment is on Friday")
        notes.command("Note this: the dentist appointment is on Tuesday")
        assertTrue(notes.command("Replace the old one") is Outcome.Succeeded)
        assertEquals(old to "The dentist appointment is on Tuesday", notes.map().notes.single().let { it.id to it.text })

        assertEquals("Noted: “The dentist appointment is on Monday”.", notes.command("Note this: the dentist appointment is on Monday, override")?.text)
        assertEquals(2, notes.map().notes.size)
        notes.delete(old)

        notes.command("Note this: the dentist appointment is on Tuesday")
        assertTrue("It agrees now", notes.command("no, make it Monday") is Outcome.Succeeded)
        assertEquals(listOf("The dentist appointment is on Monday"), notes.map().notes.map { it.text })
        notes.command("Note this: the dentist appointment is on Wednesday")
        assertEquals("What should it say instead?", notes.command("change the new one")?.text)
        assertTrue(notes.command("The dentist moved to Leeds") is Outcome.Succeeded)
        assertEquals(2, notes.map().notes.size)
    }

    @Test fun asksTheModelAboutWhatTheWordsDontShow() = runBlocking {
        val shown = ArrayList<Pair<String, String>>()
        notes.contradicts = { old, new -> shown += old to new; "vegetarian" in old && "steak" in new }
        notes.add("I decided to stay vegetarian and skip the restaurant with Owen")
        notes.add("The bins go out on Monday")
        val asked = notes.objection("I've decided to eat steak at the restaurant with Owen")
        assertTrue(asked!!.text, asked.text.startsWith("Before you settle on that") && "stay vegetarian" in asked.text)
        assertFalse("Only what is near is compared", shown.any { "bins" in it.first })
        assertTrue(notes.command("both are true") is Outcome.Succeeded)
        assertEquals(3, notes.map().notes.size)
        assertNull(notes.objection("I've decided to paint the hall"))
        assertNull(notes.objection("Should I eat steak at the restaurant with Owen?"))
    }

    @Test fun asksBeforeAMemoryIsReplaced() = runBlocking {
        memory.command("Remember that my dentist appointment is on Friday")
        assertTrue(notes.objection("Remember that my dentist appointment is on Tuesday") is Outcome.NeedsClarification)
        assertNull(notes.objection("Remember that my dentist appointment is on Tuesday, override"))
        assertEquals(1, memory.search("", 9).size)
        assertTrue(notes.command("replace it") is Outcome.Succeeded)
        assertTrue("Tuesday" in memory.search("", 9).single().text)
    }

    @Test fun changesOnlyTheSentenceOfALongNote() = runBlocking {
        val long = "Plans for the party. " + "We need plates and cups for everyone who comes along to it. ".repeat(6) + "The party in the garden is on Friday. Owen brings the music."
        notes.add(long)
        assertTrue(notes.command("Note this: the party in the garden is on Saturday") is Outcome.NeedsClarification)
        notes.command("update the old one")
        assertEquals(long.replace("The party in the garden is on Friday.", "The party in the garden is on Saturday"), notes.map().notes.single().text)
    }

    @Test fun understandsOverride() {
        assertEquals("the dentist is on Friday", withoutOverride("the dentist is on Friday, override"))
        assertEquals("note this: x is 3", withoutOverride("override, note this: x is 3"))
        assertEquals("the dentist is on Friday", withoutOverride("the dentist is on Friday and just override it."))
        for (text in listOf("the pump has a manual override", "never use the override", "the dentist is on Friday")) assertNull(withoutOverride(text))
    }

    @Test fun aShelfKeepsItsPlaceInAList() {
        val all = listOf(Shelf("1", "Projects"), Shelf("2", "Shed", "1"), Shelf("3", "Roof", "2"))
        assertEquals(listOf(0, 1, 2), all.map(all::depthOf))
        assertEquals("1", all.categoryOf(all[2]).id)
        assertEquals("2", all.called("the shed project")?.id)
    }
}
