package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.memory.Embedder
import dev.jarvis.astra63.core.memory.JdbcSql
import dev.jarvis.astra63.core.memory.LongTermMemory
import dev.jarvis.astra63.core.memory.terms
import java.io.File
import java.time.ZonedDateTime
import kotlin.random.Random
import kotlin.system.measureNanoTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test

/** How long everything takes with a large collection. Prints the times, and fails only when something takes seconds again. */
class LargeCollectionTest {
    private object BySound : Embedder {
        override val id = "sound"
        private val known = HashMap<String, FloatArray>()
        override suspend fun embed(text: String, isQuestion: Boolean): FloatArray {
            val sum = FloatArray(256)
            for (word in terms(text)) known.getOrPut(word) { Random(word.hashCode()).let { chance -> FloatArray(256) { chance.nextFloat() - 0.5f } } }.forEachIndexed { i, v -> sum[i] += v }
            if (sum.all { it == 0f }) sum[0] = 1f
            return sum
        }
    }

    @Test fun staysQuick() = runBlocking {
        val chance = Random(7)
        val words = (0 until 6_000).map { n -> buildString { repeat(2 + n % 3) { append("bdfgklmnprstvz".random(chance)).append("aeiou".random(chance)) } } }
        fun word() = words[(chance.nextDouble() * chance.nextDouble() * words.size).toInt()]
        fun sentence(most: Int) = (0 until 6 + chance.nextInt(most)).joinToString(" ") { word() }.replaceFirstChar { it.uppercase() }
        val folder = kotlin.io.path.createTempDirectory("large").toFile()
        val memory = LongTermMemory({ JdbcSql(File(folder, "m")) })
        val notes = LinkedNotes({ JdbcSql(File(folder, "n")) }, { memory.search("", 100_000) }, factPlaces = memory::places)
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        // Many real notes name somebody.
        val people = (0 until 60).map { words[it * 31 + 7].replaceFirstChar(Char::uppercase) }
        fun named(text: String) = if (chance.nextInt(3) > 0) text else "$text. Met ${people.random(chance)} and ${people.random(chance)}'s ${word()}"
        val many = (0 until NOTES).map { Note("n$it", named(sentence(24)), now - it * day / 8, now - it * day / 8) } +
            (0 until NOTES / 66).map { n -> Note("f$n", (0 until 400).joinToString(". ") { sentence(12) }, now - n * day, now - n * day, title = "Paper $n", file = NoteFile.PDF) }
        val facts = (0 until NOTES / 4).map { Memory("m$it", "My ${word()} ${sentence(5).lowercase()}", now - it * day, now - it * day) }
        val links = (0 until NOTES).map { "n${chance.nextInt(NOTES)}" to "n${chance.nextInt(NOTES)}" }.filter { it.first != it.second }
        suspend fun time(name: String, times: Int = 3, work: suspend (Int) -> Unit) {
            val took = (0 until times).map { n -> measureNanoTime { work(n) } / 1_000_000.0 }
            println("%-34s first %8.1f ms, then %8.1f ms".format(name, took.first(), took.drop(1).minOrNull() ?: 0.0))
            if (times > 1) assertTrue("$name $took", took.min() < 1_500)
        }
        time("restore facts", 1) { memory.restore(facts) }
        time("restore notes", 1) { notes.restore(many, links) }
        time("map, by words") { notes.map() }
        time("recall notes, by words") { notes.recall("What did I write about ${words[it * 7]} ${words[it * 9 + 30]}?", emptyList()) }
        memory.embedder = BySound
        notes.embedder = BySound
        time("place facts", 1) { memory.catchUp() }
        time("place notes", 1) { notes.catchUp() }
        time("map, by meaning") { notes.map() }
        time("linked (sync)") { notes.linked() }
        time("recall notes, by meaning") { notes.recall("What did I write about ${words[it * 5]} ${words[it * 9 + 70]}?", emptyList()) }
        time("recall facts") { memory.recall("What is my ${words[it * 5]} ${words[it * 9 + 70]}?") }
        time("search facts") { memory.search(words[it + 20], 200) }
        time("unsorted") { notes.unsorted() }
        time("sort one") { notes.unsorted()!!.let { (note, near) -> notes.sort(note, near.take(1), near.drop(1)) } }
        time("unnamed") { notes.unnamed() }
        time("search, mistyped") { notes.search("${words[it * 3 + 200]}x ") }
        time("add a note") { notes.add("Something new ${words[it]}") }
        time("say: note this") { notes.command("Note this: ${words[it]} ${words[it + 1]} is good") }
        time("edit a note") { notes.edit("n$it", "Changed ${words[it]}") }
        time("delete a note") { notes.delete("n${it + 100}") }
        time("find by voice") { notes.command("Find my notes about ${words[it * 11]}") }
        time("say: look back") { notes.command("Look back") }
        time("learn a fact") { memory.learn("My ${listOf("sister", "brother", "boss")[it]} is called ${listOf("Priya", "Owen", "Maya")[it]}") }
        time("delete a fact") { memory.delete("m$it") }
        time("catch up, nothing new") { notes.catchUp(); memory.catchUp() }
        // As after a new start of the app.
        notes.catchUp()
        notes.close()
        suspend fun again(name: String, model: Embedder? = BySound, work: suspend (LinkedNotes) -> Unit) = LinkedNotes({ JdbcSql(File(folder, "n")) }, { memory.search("", 100_000) }, factPlaces = memory::places).let {
            it.embedder = model
            time("new start: $name", 1) { _ -> work(it) }
            time("  and once more", 3) { _ -> work(it) }
            it.close()
        }
        again("map") { it.map() }
        // The PC has no meaning model.
        again("map, by words", null) { it.map() }
        again("map, by words, kept", null) { it.map() }
        again("look back, asked for first") { it.command("Look back") }
        again("a question") { it.recall("What did I write about ${words[40]} ${words[90]}?", emptyList()) }
        again("read ahead") { it.readAhead() }
        val map = notes.map()
        time("look back, without people") { map.lookBack(ZonedDateTime.now(), turn = it, people = false) }
        if (System.getenv("PROFILE") != null) {
            val seen = HashMap<String, Int>()
            val me = Thread.currentThread()
            var on = true
            val watch = Thread { while (on) { Thread.sleep(1); me.stackTrace.firstOrNull { "LookingBack" in it.toString() }?.let { seen.merge("${it.methodName}:${it.lineNumber}", 1, Int::plus) } } }.also { it.start() }
            repeat(30) { LastPeople.forget(); map.lookBack(ZonedDateTime.now(), turn = it) }
            on = false
            watch.join()
            println(seen.entries.sortedByDescending { it.value }.take(14).joinToString("\n") { "PROF ${it.value / 30.0} ${it.key}" })
        }
        time("look back, as the first") { LastPeople.forget(); map.lookBack(ZonedDateTime.now(), turn = it) }
        time("look back") { map.lookBack(ZonedDateTime.now(), turn = it) }
        println("Notes ${File(folder, "n").length() / 1_000_000.0} MB, facts ${File(folder, "m").length() / 1_000_000.0} MB")
        notes.close()
        memory.close()
        folder.deleteRecursively()
        Unit
    }

    private companion object {
        val NOTES = System.getenv("NOTES")?.toInt() ?: 1_500
    }
}
