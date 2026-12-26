package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.testClock
import java.io.File
import java.time.LocalDateTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** Splitting, tidying up what was said, blanks in templates, and lines of writing in a picture. */
class LongNotesTest {
    private val file = File.createTempFile("long", ".notes").also { it.delete() }
    private val notes = LinkedNotes({ JdbcSql(file) }, clock = testClock)

    @After fun close() = runBlocking { notes.close(); file.delete(); Unit }

    private val holiday = "# Holiday\n\nWe go in May.\n\n## Flights\nWe fly at 9\n### Seats\nBy the window\n\n## Hotel\n- [ ] Book it\n\n## Later\n"

    @Test fun findsTheParts() {
        assertEquals(listOf("Flights" to "We fly at 9\n### Seats\nBy the window", "Hotel" to "- [ ] Book it"), sectionsOf(holiday).map { it.title to it.text })
        assertEquals(listOf("First thought", "Second one"), sectionsOf("First thought. It goes on\nhere\n\n\n**Second** one").map { it.title.substringBefore('.') })
        assertEquals(1, sectionsOf("```\n# a\n\n# b\n```").size)
        assertTrue(sectionsOf("One line").size < 2)
        assertEquals("[[x]] y".let { "x y" }, sectionsOf("[[x]] y\n\nz").first().title)
    }

    @Test fun splitsANoteAndLinksIt() = runBlocking {
        val id = notes.add(holiday)
        notes.add("# Hotel\nAnother one")
        val shelf = notes.map().shelves.first()
        notes.putOn(id, shelf.id)
        val names = notes.split(notes.map().notes.find { it.id == id }!!, sectionsOf(notes.map().notes.find { it.id == id }!!.text))
        assertEquals(listOf("Flights", "Hotel (2)"), names)
        val map = notes.map()
        assertEquals("# Holiday\n\nWe go in May.\n\n- [[Flights]]\n- [[Hotel (2)]]\n\n## Later", map.notes.find { it.id == id }!!.text)
        val flights = map.notes.find { it.title == "Flights" }!!
        assertTrue(map.links.any { id in listOf(it.first, it.second) && flights.id in listOf(it.first, it.second) })
        assertTrue(flights.id in map.shelves.find { it.id == shelf.id }!!.members)
        assertThrows(PartFailure::class.java) { runBlocking { notes.split(flights.copy(text = "old"), sectionsOf(holiday)) } }
        assertEquals("“Flights” has only one part, so there’s nothing to split.", notes.command("Split the note about Flights")?.text?.takeIf { sectionsOf(flights.text).size < 2 })
    }

    @Test fun splitsWhenAsked() = runBlocking {
        notes.add(holiday)
        assertEquals("I split “Holiday” into 2 notes, and left a link where each one was: Flights, Hotel.", notes.command("Split my holiday note into smaller notes")!!.text)
        assertEquals("I couldn’t find a note about “zebras”.", notes.command("Split my note about zebras")!!.text)
        assertNull(notes.command("Split the bill"))
    }

    private class Says(val answer: (Prompt) -> String) : Brain {
        override suspend fun awaitReady() = Unit
        override suspend fun prepare(system: String, history: List<Exchange>) = Unit
        override fun reply(prompt: Prompt): Flow<String> = flowOf(answer(prompt))
    }

    private val ramble = "Um, so I, I went to see the the flat on Mill Road today and it was, you know, really quite nice with two bedrooms and a balcony and a tiny kitchen at the back. " +
        "The rent is 1,150 a month. I need to call Priya tomorrow. I've decided to give up the car. Oh and don't forget to measure the sofa. I should say it was raining. Do I need to call Tom?"

    @Test fun picksOutDutiesAndDecisions() {
        val said = sentencesOf(ramble)
        assertEquals("so I went to see the flat on Mill Road today and it was really quite nice with two bedrooms and a balcony and a tiny kitchen at the back.", said.first())
        assertEquals(listOf("Call Priya tomorrow", "Measure the sofa"), said.mapNotNull(::dutyIn))
        assertEquals(listOf("I've decided to give up the car"), said.mapNotNull(::choiceIn))
        for (words in listOf("I haven't decided yet", "I need to say she was kind", "She has to go", "We should have left")) { assertNull(words, dutyIn(words)); assertNull(words, choiceIn(words)) }
    }

    @Test fun writesATidyNote() = runBlocking {
        val note = Says { if ("name a person's" in it.system) "The flat on Mill Road" else "- Saw the flat on Mill Road today: two bedrooms, a balcony, tiny kitchen at the back, quite nice\n- The rent is 1,150 a month\n- I should say it was raining\n- Tom: do I need to call him?" }.scribe(ramble)
        assertEquals("# The flat on Mill Road\n\n- Saw the flat on Mill Road today: two bedrooms, a balcony, tiny kitchen at the back, quite nice\n- The rent is 1,150 a month\n- I should say it was raining\n- Tom: do I need to call him?\n\n## Decided\n- I've decided to give up the car\n\n## To do\n- [ ] Call Priya tomorrow\n- [ ] Measure the sofa", note.note())
    }

    @Test fun keepsTheOwnWordsWhenTheModelMakesThingsUp() = runBlocking {
        assertEquals("Spoke to the landlord, Mr Okafor", beginningOf("Spoke to the landlord, Mr Okafor, this morning"))
        assertEquals("Rent is going up", beginningOf("Rent is going up"))
        val note = Says { "- The flat costs 1,500 and has a garden" }.scribe(ramble)
        assertTrue(note.note(), "The rent is 1,150 a month" in note.note() && "garden" !in note.note() && "1,500" !in note.note())
        assertThrows(PartFailure::class.java) { runBlocking { Says { "" }.scribe("um, uh") } }
        assertEquals(ramble.trim(), toScribe("Scribe this: $ramble")?.let { ramble.trim() })
        assertNull(toScribe("Scribe this: hello"))
    }

    @Test fun asksForTheBlanks() {
        val meeting = TEMPLATES.first { it.name == "Meeting" }
        assertEquals(listOf("With", "About"), blanksIn(meeting))
        assertEquals(listOf("Book", "By"), blanksIn(TEMPLATES.first { it.name == "Book" }))
        val at = LocalDateTime.of(2026, 12, 3, 9, 5)
        assertEquals("# Meeting on 3 December 2026\n\n**With:** Ann \$1\n**About:** ", begun(meeting, at, mapOf("With" to " Ann \$1 ")).substringBefore("\n\n## What"))
        val own = Template("Call", "Call with {ask Who called?} on {day} at {time}\n- {ask Who called?}")
        assertEquals(listOf("Who called?"), blanksIn(own))
        assertEquals("Call with Sam on Thursday at 09:05\n- Sam", begun(own, at, mapOf("Who called?" to "Sam")))
        for (template in TEMPLATES) assertTrue("{" !in begun(template, at))
    }

    @Test fun findsLinesOfWriting() {
        val map = FloatArray(200 * 100)
        for (y in 20 until 30) for (x in 20 until 180) map[y * 200 + x] = 0.9f
        for (y in 60 until 70) for (x in 20 until 80) map[y * 200 + x] = 0.9f
        val (first, second) = linesIn(map, 200, 100).sortedBy { it.y }
        assertEquals(100.0, first.x, 0.6); assertEquals(25.0, first.y, 0.6); assertEquals(0.0, first.turn, 0.0)
        assertTrue(first.width in 170.0..180.0 && first.height in 20.0..30.0)
        assertEquals("one  two\n\nthree", inOrder(listOf(second.copy(y = 90.0) to "three", first.copy(x = 150.0) to "two", first.copy(y = 26.0) to "one")))
        // The same page, held at an angle.
        fun turned(x: Double, y: Double) = Line(x * 0.99 - y * 0.14, x * 0.14 + y * 0.99, 50.0, 14.0, PI * 8 / 180)
        assertEquals("Milk  1.45\nBread  3.20", inOrder(listOf(turned(500.0, 20.0) to "1.45", turned(0.0, 40.0) to "Bread", turned(0.0, 20.0) to "Milk", turned(500.0, 40.0) to "3.20")))
    }

    @Test fun joinsWordsWhoseBoxesReachIntoEachOther() {
        // "The ferry" and "leaves" in one row, a row below them, and a price at the other end of the first row.
        val row = listOf(Line(50.0, 20.0, 60.0, 20.0, 0.0), Line(110.0, 22.0, 64.0, 18.0, 0.0), Line(400.0, 20.0, 60.0, 20.0, 0.0), Line(60.0, 42.0, 80.0, 20.0, 0.0))
        val found = joined(row).sortedBy { it.y }
        assertEquals(3, found.size)
        val whole = found.first { it.width > 100 }
        assertEquals(20.0, whole.x - whole.width / 2, 0.01)
        assertEquals(142.0, whole.x + whole.width / 2, 0.01)
        // Three in a row become one, also at an angle.
        fun turned(x: Double, wide: Double) = Line(x * cos(0.2), x * sin(0.2), wide, 14.0, 0.2)
        val one = joined(listOf(turned(0.0, 40.0), turned(80.0, 50.0), turned(38.0, 50.0))).single()
        assertEquals(125.0, one.width, 0.01); assertEquals(14.0, one.height, 0.01); assertEquals(0.2, one.turn, 0.0)
        // A heading beside small print, and lines that stand on their side, stay apart.
        assertEquals(2, joined(listOf(Line(50.0, 20.0, 60.0, 40.0, 0.0), Line(90.0, 20.0, 60.0, 14.0, 0.0))).size)
        assertEquals(2, joined(listOf(Line(50.0, 50.0, 14.0, 80.0, 0.0), Line(62.0, 50.0, 14.0, 80.0, 0.0))).size)
    }

    @Test fun readsWithTwoModels() {
        val finds = Numbers { _, shape -> FloatArray((shape[2] * shape[3]).toInt()).also { map -> for (y in 10 until 20) for (x in 40 until 200) map[(y * shape[3] + x).toInt()] = 1f } to longArrayOf(1, 1, shape[2], shape[3]) }
        val steps = listOf(1, 1, 0, 1, 2, 3)
        val reads = Numbers { _, shape -> assertEquals(48L, shape[2]); FloatArray(steps.size * 4).also { for ((at, kind) in steps.withIndex()) it[at * 4 + kind] = 0.9f } to longArrayOf(1, steps.size.toLong(), 4) }
        assertEquals("aa£", LetterReader(finds, reads, listOf("", "a", "£")).read(Pixels(640, 320, IntArray(640 * 320))))
        assertEquals("aa£", LetterReader(finds, reads, listOf("\u3000", "a", "£")).read(Pixels(640, 320, IntArray(640 * 320))))
        assertEquals("aa£", LetterReader(finds, reads, listOf("a", "£")).read(Pixels(640, 320, IntArray(640 * 320))))
    }
}
