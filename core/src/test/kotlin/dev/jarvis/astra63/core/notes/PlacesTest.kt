package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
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

class PlacesTest {
    private val file = File.createTempFile("places", ".notes").also { it.delete() }
    private val facts = File.createTempFile("places", ".facts").also { it.delete() }
    private val memory = LongTermMemory({ JdbcSql(facts) }, testClock)
    private var notes = open()
    private fun open() = LinkedNotes({ JdbcSql(file) }, { memory.search("", Int.MAX_VALUE) }, testClock)

    /** What the language model would say: which places a note is about, where each is, and what a university note is on. */
    private val brain = object : Brain {
        val places = mapOf("British Museum" to "London, United Kingdom", "Dishoom" to "Unknown", "Louvre" to "Paris, France", "Fushimi Inari" to "Kyoto, Japan", "Ben Nevis" to "United Kingdom", "Kyoto" to "", "Japan" to "", "Cambridge" to "", "Nopi" to "London, United Kingdom")
        var second: String? = null
        override suspend fun awaitReady() = Unit
        override suspend fun prepare(system: String, history: List<Exchange>) = Unit
        override fun reply(prompt: Prompt): Flow<String> {
            val (system, lines) = prompt.system to prompt.message.lines()
            val note = lines[0].removePrefix("Note: ")
            return flowOf(
                when {
                    "have been to a place" in system -> places.keys.filter { it in note && "lives in" !in note }.joinToString("; ").ifEmpty { "None" }
                    "Say Yes if the name is a place" in system || "You see a note and a place in it" in system -> "Yes"
                    "You know where places are" in system -> places.getValue(lines[1].removePrefix("Place: "))
                    "Say where a famous place is" in system -> second ?: places.entries.first { it.key in note }.value
                    "own university work" in system || "if it is about university" in system -> if (Regex("elasticity|lecture|GDP|essay").containsMatchIn(lines[0])) "Yes" else "No"
                    "making, building, writing" in system -> if (Regex("app|essay").containsMatchIn(lines[0])) "Yes" else "No"
                    "into modules" in system -> if ("essay on wages" in prompt.message) "Economics" else if ("lecture on unemployment" in prompt.message) prompt.message.substringAfter("Modules: ").substringBefore(";") else if ("GDP" in prompt.message) "Macroeconomics" else if ("elasticity" in prompt.message) "Microeconomics" else "None"
                    "topics of that module" in system -> if ("elasticity" in prompt.message) "Elasticity" else if ("GDP" in prompt.message) "Growth theory" else "None"
                    "title" in system -> "Trading app"
                    else -> "None"
                },
            )
        }
    }
    private val organiser get() = Organiser(brain, memory, notes)
    private suspend fun paths() = notes.map().let { map -> map.shelves.flatMap { shelf -> map.notes.filter { it.id in shelf.members }.map { "${map.shelves.pathOf(shelf)} › ${it.title ?: it.text}" } }.toSet() }
    private suspend fun place(name: String) = notes.map().notes.single { it.isPlace() && it.title == name }
    private suspend fun say(text: String) = notes.command(text)?.text

    @After fun tidyUp() = runBlocking {
        notes.close()
        memory.close()
        file.delete()
        facts.delete()
        Unit
    }

    @Test fun knowsCitiesAndCountries() {
        fun at(said: String, vararg known: String, trusted: Boolean = false) = when (val found = Atlas.locate(said, known.toSet(), trusted)) {
            is Located.In -> found.where.toString()
            is Located.Several -> found.countries.joinToString(" or ")
            Located.Nowhere -> null
        }
        assertEquals("London, United Kingdom", at("London"))
        assertEquals("London, Canada", at("London, Canada"))
        assertEquals("New York City, United States", at("new york"))
        assertEquals("Royal Leamington Spa, United Kingdom", at("Leamington Spa"))
        assertEquals("Zürich, Switzerland", at("Zurich"))
        assertEquals("Munich, Germany", at("München, Germany"))
        assertEquals("United Kingdom", at("Scotland"))
        assertEquals("Cambridge, United Kingdom", at("Cambridge UK"))
        assertEquals("Cambridge, United States", at("Cambridge, Massachusetts"))
        assertTrue(at("Cambridge")!!.startsWith("United Kingdom or"))
        assertEquals("Cambridge, United Kingdom", at("Cambridge", "United Kingdom"))
        assertEquals("Paris, France", at("Paris", "United States"))
        assertEquals("Singapore", at("Singapore"))
        assertEquals("Venice, Italy", at("Venice"))
        assertNull(at("trouble"))
        assertNull(at("Hallstatt"))
        assertEquals("Austria", at("Hallstatt, Austria"))
        assertEquals("Hallstatt, Austria", at("Hallstatt, Austria", trusted = true))
        assertTrue(listOf("a tie" to "The Louvre in May", "two" to "Fly to Rome and then to Oslo for the Louvre").all { (_, text) -> Atlas.namedIn(text, "Louvre") == Located.Nowhere })
        assertEquals(Located.In(Where("Portugal", "Lisbon")), Atlas.namedIn("Belcanto in Lisbon, Portugal was superb", "Belcanto"))
    }

    @Test fun asksWhichModuleWhenItIsNotClear() = runBlocking {
        for (name in listOf("Macroeconomics", "Economic History")) notes.command("add a module called $name")
        suspend fun asked(text: String): String? {
            notes.add(text)
            organiser.work()
            return notes.doubt()
        }
        assertNull(asked("GDP adds up everything that a country makes"))
        // The model takes whichever comes first.
        assertEquals("Where should “The lecture on unemployment in the thirties” go: Macroeconomics or Economic History? You can also say both or neither.", asked("The lecture on unemployment in the thirties"))
        assertEquals("“The lecture on unemployment in the thirties” is in Education › Macroeconomics and Education › Economic History now.", say("both"))
        assertEquals("Where should “The lecture moved to room 3” go: Macroeconomics or Economic History? You can also say both or neither.", asked("The lecture moved to room 3"))
        assertTrue(say("Economic history")!!.endsWith("is in Education › Economic History now."))
        notes.command("add a module called Microeconomics")
        // It says "Economics" for either of them.
        assertTrue(asked("My essay on wages is due")!!.contains("Macroeconomics or Microeconomics"))
        say("neither")
        assertTrue(asked("My essay needs macroeconomics and economic history")!!.contains("Macroeconomics or Economic History"))
        Unit
    }

    @Test fun makesANoteForEachPlaceUnderItsCityAndCountry() = runBlocking {
        val visit = notes.add("The British Museum was crowded but the Egyptian rooms are great")
        notes.add("Dinner at Dishoom in Birmingham was lovely")
        notes.add("I want to walk up through Fushimi Inari before sunrise")
        notes.add("I want to climb Ben Nevis in June")
        notes.add("I want to spend a month in Kyoto")
        notes.add("My cousin lives in Lisbon")
        organiser.work()
        assertEquals(
            setOf(
                "Places › United Kingdom › London › British Museum", "Places › United Kingdom › Birmingham › Dishoom", "Places › Japan › Kyoto › Fushimi Inari",
                "Places › United Kingdom › Ben Nevis", "Places › Japan › Kyoto › I want to spend a month in Kyoto",
            ), paths(),
        )
        val map = notes.map()
        val museum = place("British Museum")
        assertEquals("British Museum is in London, United Kingdom.", museum.text)
        assertTrue(map.links.any { it.toList().toSet() == setOf(museum.id, visit) })
        assertEquals("Only what is about no place is left", listOf("My cousin lives in Lisbon"), map.unsorted().map { it.text })
        assertEquals(0, organiser.work())

        // Another note that names it is linked to it, even when the place doesn't matter there.
        val later = notes.add("Meet Priya, who lives in a flat behind the British Museum")
        organiser.work()
        assertTrue(notes.map().links.any { it.toList().toSet() == setOf(museum.id, later) })
        assertEquals(1, notes.map().notes.count { it.title == "British Museum" })

        // It goes with the last note that names it.
        notes.delete(visit)
        assertTrue(notes.map().notes.any { it.id == museum.id })
        notes.edit(later, "Meet Priya at home")
        organiser.work()
        assertFalse(notes.map().notes.any { it.id == museum.id })
        assertFalse("London" in notes.exportJson())
    }

    @Test fun readsWhatTheModelSaysAboutPlaces() = runBlocking {
        fun brain(answers: Map<String, String>) = object : Brain {
            override suspend fun awaitReady() = Unit
            override suspend fun prepare(system: String, history: List<Exchange>) = Unit
            override fun reply(prompt: Prompt): Flow<String> = flowOf(answers.entries.firstOrNull { it.key in prompt.system }?.value ?: "Yes. It says so")
        }
        suspend fun found(text: String, names: String, where: String = "Unknown", knows: String = where, vararg more: Pair<String, String>) =
            brain(mapOf("have been to a place" to names, "You know where places are" to where, "Say where a famous place is" to knows) + more).placesIn(Note(text, text, 0, 0), setOf("United Kingdom")).map { "${it.name}: ${it.where}" }
        // What it adds, and where it is, are no part of the name.
        assertEquals(listOf("Tate Modern: London, United Kingdom"), found("The café on top of Tate Modern in London has the best view", "Tate Modern (top of) — but the note says so"))
        assertEquals(listOf("Grand Hotel: Brighton, United Kingdom"), found("We stayed at the Grand Hotel in Brighton", "Grand Hotel in Brighton"))
        assertEquals(listOf("British Museum: London, United Kingdom"), found("The British Museum was packed but the Egyptian rooms were worth it", "British Museum; Egyptian rooms (or is it?", "London, United Kingdom"))
        assertEquals(listOf("Franco's café: null"), found("Go back to Franco's café", "Franco's café"))
        // The famous one, and not the town in America that has the same name.
        assertEquals(listOf("Alhambra: Granada, Spain"), found("I want to see the Alhambra", "the Alhambra", "Granada, Spain"))
        assertEquals("One of them only knows the country", listOf("Tokyo National Museum: Tokyo, Japan"), found("The Tokyo National Museum was quiet", "Tokyo National Museum", "Japan", "Tokyo, Japan"))
        assertEquals(listOf("Whitby: Whitby, United Kingdom"), found("Whitby was lovely", "Whitby", "Whitby, United Kingdom", "United Kingdom"))
        // A city that is only mentioned needs two opinions.
        assertEquals(emptyList<String>(), found("My boss is from Glasgow", "Glasgow", more = arrayOf("Say Yes if the name is a place" to "No")))
    }

    @Test fun aPlaceThatTheOwnerDeletesStaysAway() = runBlocking {
        notes.add("The British Museum was crowded")
        organiser.work()
        notes.delete(place("British Museum").id)
        notes.add("The British Museum has a new roof, and I liked it")
        organiser.work()
        assertTrue(paths().isEmpty())
        notes.add("Nopi was the best dinner of the year")
        organiser.work()
        notes.removeShelf(notes.map().shelves.single { it.name == "London" }.id)
        assertFalse(notes.map().notes.any { it.isPlace() })
        assertEquals(3, notes.map().notes.size)
        // Without the category nothing is looked for, and it doesn't come back by itself.
        notes.removeShelf(notes.map().shelves.places()!!.id)
        notes.add("The Louvre was closed when we went")
        organiser.work()
        notes.close()
        notes = open()
        assertNull(notes.map().shelves.places())
        say("make a category called places")
        organiser.work()
        assertTrue("Places › France › Paris › Louvre" in paths())
    }

    @Test fun asksWhenItIsUnclear() = runBlocking {
        notes.add("Dishoom has the best black daal")
        notes.add("Cambridge is lovely in the spring and I want to go again")
        notes.add("The Louvre was closed when we went")
        brain.second = "Rome, Italy"
        organiser.work()
        assertEquals("Both answers have to agree", setOf("Places › Dishoom", "Places › Cambridge", "Places › Louvre"), paths())
        assertEquals("I don’t know yet where Dishoom is.", place("Dishoom").text)
        val told = say("show my places")!!
        assertTrue(told, "Which city is Dishoom in?" in told && "Which country is Cambridge in?" in told)
        assertNull("About nothing that is kept", notes.command("Priya is in London"))
        assertNull(notes.command("Dishoom is in trouble"))
        assertEquals("Thanks. Dishoom is now under Places › United Kingdom › London.", say("Dishoom is in London"))
        assertEquals("Dishoom is in London, United Kingdom.", place("Dishoom").text)
        assertNull("Known already", notes.command("Dishoom is in London"))
        assertEquals("Thanks. Dishoom is now under Places › United Kingdom › Manchester.", say("No, Dishoom is in Manchester"))
        assertThrows(PartFailure::class.java) { runBlocking { notes.placeIn(place("Louvre").id, "Hallstatt") } }
        assertTrue(assertThrows(PartFailure::class.java) { runBlocking { notes.placeIn(place("Louvre").id, "Richmond") } }.message!!.startsWith("There is a Richmond in the United States, Canada"))
        notes.placeIn(place("Louvre").id, "paris")
        assertEquals("Thanks. Cambridge is now under Places › United Kingdom › Cambridge.", say("Cambridge is in the UK"))
        assertEquals(
            setOf("Places › United Kingdom › Manchester › Dishoom", "Places › France › Paris › Louvre", "Places › United Kingdom › Cambridge › Cambridge is lovely in the spring and I want to go again"), paths(),
        )
        assertEquals(0, organiser.work())
        assertFalse("An empty city goes", notes.map().shelves.any { it.name == "London" })
    }

    @Test fun theOwnerMovesPlacesByHand() = runBlocking {
        notes.add("The British Museum was crowded")
        organiser.work()
        val museum = place("British Museum")
        val uk = notes.map().shelves.single { it.name == "United Kingdom" }
        notes.renameShelf(uk.id, "UK")
        val oxford = notes.addShelf("Oxford", uk.id)
        notes.putOn(museum.id, oxford)
        assertEquals(setOf("Places › UK › Oxford › British Museum"), paths())
        assertEquals("British Museum is in Oxford, United Kingdom.", place("British Museum").text)
        notes.add("Nopi was the best dinner of the year")
        organiser.work()
        assertEquals("The country keeps the owner’s name", setOf("Places › UK › Oxford › British Museum", "Places › UK › London › Nopi"), paths())
        for (other in listOf("Take the train from London", "Move the meeting to London", "What's in London?", "add milk to my list in London")) assertNull(other, notes.command(other))
        // From a backup, everything is where it was.
        val before = notes.map()
        notes.deleteAll()
        assertEquals(4, notes.map().shelves.size)
        notes.restore(before.notes, before.links, before.made)
        notes.restoreShelves(before.shelves)
        assertEquals(setOf("Places › UK › Oxford › British Museum", "Places › UK › London › Nopi"), paths())
        organiser.work()
        assertEquals(2, notes.map().notes.count { it.isPlace() })
        // Words that the owner changes are theirs.
        notes.edit(place("Nopi").id, "Nopi, near Regent Street")
        organiser.work()
        assertTrue(notes.map().notes.any { it.text == "Nopi, near Regent Street" })
    }

    @Test fun universityWorkGoesIntoModulesAndTopics() = runBlocking {
        notes.add("Price elasticity of demand compares two percentages")
        notes.add("My essay on GDP is due on Monday")
        notes.add("The lecture moved to room 3")
        notes.add("The trading app needs a login page")
        organiser.work()
        assertEquals(
            setOf(
                "Education › Microeconomics › Elasticity › Price elasticity of demand compares two percentages", "Education › Macroeconomics › My essay on GDP is due on Monday",
                "Education › The lecture moved to room 3", "$PROJECTS › Trading app › The trading app needs a login page",
            ), paths(),
        )
        assertEquals("I made “Statistics” in Education.", say("add a module called statistics"))
        assertTrue(notes.command("add a module called Statistics")!!.text, notes.command("add a module called Statistics") is Outcome.Failed)
        say("delete the topic Elasticity")
        organiser.work()
        assertTrue("Education › Microeconomics › Price elasticity of demand compares two percentages" in paths())
    }

    @Test fun oldCategoriesTakeTheirPart() = runBlocking {
        // A phone from before: it has a category of the owner's own for each.
        notes.map()
        notes.close()
        JdbcSql(file).run {
            run("DROP TABLE seeded")
            run("DELETE FROM shelves WHERE kind IN ('EDUCATION', 'PLACES')")
            run("INSERT INTO shelves(id, parent, name, made, kind, position) VALUES('u', NULL, 'University', 0, 'PLAIN', 9)")
            run("INSERT INTO shelves(id, parent, name, made, kind, position) VALUES('m', 'u', 'Maths', 0, 'PLAIN', 10)")
            close()
        }
        notes = open()
        assertEquals(listOf(PEOPLE, PROJECTS, "University", "Maths", PLACES), notes.map().shelves.map { it.name })
        assertEquals(listOf(ShelfKind.EDUCATION, ShelfKind.EDUCATION, ShelfKind.PLACES), notes.map().shelves.drop(2).map { it.kind })
    }
}
