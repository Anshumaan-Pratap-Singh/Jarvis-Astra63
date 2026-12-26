package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.memory.Embedder
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.memory.testClock
import java.io.File
import java.util.Random
import kotlin.math.sqrt
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Made-up notes about 12 subjects, written before anything was scored with them. Some subjects share words on purpose. */
private val subjects = mapOf(
    "drums" to listOf("My brother Owen plays the drums", "Owen's concert is on Friday 4 June", "New cymbals cost about ninety pounds", "The band rehearses in our garage", "Owen broke a stick at the last gig", "Lend Owen the big speaker"),
    "running" to listOf("I'm training for the Leeds half marathon", "My long run is on Sunday mornings", "My left knee aches after ten kilometres", "The race starts at nine by the town hall", "Buy trail shoes before the marathon", "Interval sessions on Tuesdays with the club"),
    "economics" to listOf("GDP leaves out unpaid work", "Inflation is a rise in the general level of prices", "The essay on measuring growth is due on 2 March", "GDP per head hides how income is shared", "Central banks raise interest rates against inflation", "Read chapter four on economic growth"),
    "wedding" to listOf("My cousin Theo is getting married in Lisbon", "I need a suit for Theo's wedding", "Theo asked me to give a speech", "Flights to Lisbon are cheapest on Tuesdays", "The wedding is at a farm outside the city", "Sofia, Theo's fiancée, is allergic to nuts"),
    "boiler" to listOf("The boiler pressure keeps dropping", "The plumber said the boiler needs a new valve", "Our plumber is called Reg", "The radiator upstairs stays cold", "The boiler was serviced in May", "Reg charges sixty pounds an hour"),
    "dog" to listOf("My dog Pepper hates the vet", "Pepper needs a booster jab in March", "Walk Pepper before eight", "The vet is on Mill Road", "Pepper is allergic to chicken", "Book the kennel for August"),
    "ethics" to listOf("Kant thought that lying is always wrong", "The categorical imperative asks what everyone could will", "Utilitarians count only the consequences", "Mill wrote about higher and lower pleasures", "Kant says never to treat people merely as a means", "The trolley problem sets consequences against duty"),
    "algebra" to listOf("A matrix is invertible if its determinant isn't zero", "The determinant is the product of the eigenvalues", "Eigenvectors keep their direction under the matrix", "Rank plus nullity is the number of columns", "Symmetric matrices have real eigenvalues", "Practise row reduction before the test"),
    "garden" to listOf("The tomatoes need water every evening", "Plant the garlic in October", "Slugs ate the lettuce again", "The compost heap needs turning", "Grandad's roses want pruning in February", "Tomatoes need a stake once they're tall"),
    "job" to listOf("My interview at the museum is on 12 April", "The museum wants two references", "Ask Dr Lowe for a reference", "The job starts in September", "Prepare a talk about the Roman collection", "The museum pays for the train"),
    "car" to listOf("The car needs new tyres before winter", "The MOT runs out in November", "The garage on Mill Road is honest", "The brakes squeak in the rain", "Car insurance renews on 3 May", "The tyres cost sixty pounds each"),
    "spanish" to listOf("I'm learning Spanish with an app", "Ser is for what lasts and estar for how things are", "My Spanish teacher Ines is from Madrid", "Practise the past tense every day", "We're going to Madrid in the summer", "Ines lends me Spanish films"),
)
private val loose = listOf(
    "I hate onions", "The bins go out on Thursday", "My blood pressure is a bit high", "I love the smell of rain", "Return the library book by Friday", "The kitchen light flickers", "My umbrella is at Claire's", "I prefer tea to coffee",
    "Dad's birthday is on 9 June", "I sat on the river bank all day", "Never lend money before a holiday", "The wifi drops in the bath",
)

/** What came out: links that are right, of all links, and notes that ended up with their own kind. */
internal class Marked(val links: Int, val rightLinks: Int, val grouped: Double, val clean: Double, val asked: Int) {
    val f1 get() = if (grouped + clean == 0.0) 0.0 else 2 * grouped * clean / (grouped + clean)
    override fun toString() = "links %d, right %.0f%%; pairs grouped %.0f%%, of pairs in groups right %.0f%%, F1 %.2f; asked %d".format(links, 100.0 * rightLinks / maxOf(1, links), grouped * 100, clean * 100, f1, asked)
}

class SortingExamTest {
    private val subjectOf = subjects.flatMap { (name, notes) -> notes.map { it to name } }.toMap() + loose.map { it to it }

    /** Places notes as a real model does: near their subject, with noise, and with a neighbouring subject not far away. */
    private class Around(private val subjectOf: Map<String, String>, private val seed: Long) : Embedder {
        override val id = "around"
        private fun direction(of: String, seed: Long) = Random(of.hashCode() * 31L + seed).let { random -> FloatArray(128) { random.nextGaussian().toFloat() } }
        override suspend fun embed(text: String, isQuestion: Boolean): FloatArray {
            val common = direction("everything", 7)
            val subject = direction(subjectOf[text] ?: text, 7)
            val own = direction(text, seed)
            val place = FloatArray(128) { common[it] * 1.5f + subject[it] * 0.6f + own[it] * 0.8f }
            val size = sqrt(place.sumOf { (it * it).toDouble() }).toFloat()
            return FloatArray(128) { place[it] / size }
        }
    }

    /** Is right as often as LFM3 1.7B was in `measure`: nine of ten that belong together, and nine of ten that don't. */
    private class Judge(private val subjectOf: Map<String, String>, private val seed: Long) : Brain {
        var asked = 0
        override suspend fun awaitReady() = Unit
        override suspend fun prepare(system: String, history: List<Exchange>) = Unit
        override fun reply(prompt: Prompt): Flow<String> {
            if ("belong together" !in prompt.system) return flowOf(if ("title" in prompt.system) "Some notes" else "You keep notes.")
            asked++
            val (one, other) = prompt.message.lines().map { it.substringAfter(". ") }
            val same = full(one) == full(other)
            // Asked the other way round it may judge differently, but mostly makes the same mistake.
            val pair = Random((minOf(one, other) + maxOf(one, other)).hashCode() + seed).nextInt(100)
            val order = Random((one + other).hashCode() + seed + 1).nextInt(100)
            val wrong = if (order < 30) order % 10 == 0 else pair < 10
            return flowOf(if (same != wrong) "The subject" else "None")
        }
        private fun full(shown: String) = subjectOf[shown] ?: subjectOf.entries.first { it.key.trimEnd('.') == shown.trimEnd('.') }.value
    }

    internal fun mark(seed: Long, meaning: Boolean): Marked = runBlocking {
        val file = File.createTempFile("exam", ".notes").also { it.delete() }
        val facts = File.createTempFile("exam", ".facts").also { it.delete() }
        val model = if (meaning) Around(subjectOf, seed) else null
        val memory = LongTermMemory({ JdbcSql(facts) }, testClock).also { it.embedder = model }
        val notes = LinkedNotes({ JdbcSql(file) }, { emptyList() }, testClock, factPlaces = memory::places).also { it.embedder = model }
        val brain = Judge(subjectOf, seed)
        try {
            for (text in subjectOf.keys.shuffled(Random(seed))) notes.add(text)
            Organiser(brain, memory, notes).work()
            val map = notes.map()
            val subject = map.notes.associate { it.id to subjectOf.getValue(it.text) }
            fun pairs(ids: List<String>) = ids.flatMapIndexed { i, a -> ids.drop(i + 1).map { a to it } }
            val inGroups = map.topics.flatMap { pairs(it.members) }
            val right = inGroups.count { (a, b) -> subject[a] == subject[b] }
            val all = subjects.values.sumOf { it.size * (it.size - 1) / 2 }
            Marked(map.links.size, map.links.count { (a, b) -> subject[a] == subject[b] }, right.toDouble() / all, if (inGroups.isEmpty()) 0.0 else right.toDouble() / inGroups.size, brain.asked)
        } finally {
            notes.close()
            memory.close()
            file.delete()
            facts.delete()
        }
    }

    /**
     * Before the second look, the neighbours and the new grouping, in the same exam: 94% of the links were right, and of the
     * pairs in one topic 83% belonged together with a model for meaning and 85% without.
     */
    @Test fun putsNotesWithTheirOwnKind() {
        for ((meaning, together) in listOf(true to 0.95, false to 0.25)) {
            val marks = (1L..8L).map { mark(it, meaning) }
            assertTrue("$marks", marks.sumOf { it.rightLinks } >= marks.sumOf { it.links } * 0.96)
            assertTrue("$marks", marks.map { it.clean }.average() >= 0.95)
            assertTrue("$marks", marks.map { it.grouped }.average() >= together)
            assertTrue("$marks", marks.all { it.asked <= subjectOf.size * 7 })
        }
    }

    @Test fun oneWrongLinkDoesNotMakeOneSubjectOfTwo() {
        fun full(name: String, size: Int) = (0 until size).flatMap { a -> (a + 1 until size).map { "$name$it" to "$name$a" } }
        fun ids(name: String, size: Int) = List(size) { "$name$it" }
        assertEquals(listOf(ids("a", 3), ids("b", 3)), groupsIn(ids("a", 3) + ids("b", 3), full("a", 3) + full("b", 3) + ("a0" to "b0")))
        val both = full("a", 4) + full("b", 4) + listOf("a0" to "b0", "a1" to "b1", "a2" to "b2", "a3" to "b3", "a0" to "b1", "a1" to "b0", "a2" to "b3")
        assertEquals("Held by many", 1, groupsIn(ids("a", 4) + ids("b", 4), both).size)
        val chain = ids("c", 5)
        assertEquals("A few in a row stay together", listOf(chain), groupsIn(chain, chain.zipWithNext()))
        assertEquals("A pair goes with what it hangs on", 1, groupsIn(ids("a", 5) + "x" + "y", full("a", 5) + listOf("a0" to "x", "x" to "y")).size)
        assertTrue(groupsIn(listOf("a", "b"), listOf("a" to "b", "b" to "gone")).isEmpty())
    }
}
