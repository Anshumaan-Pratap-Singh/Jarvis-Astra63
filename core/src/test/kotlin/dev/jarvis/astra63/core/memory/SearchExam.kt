package dev.jarvis.astra63.core.memory

import dev.jarvis.astra63.core.Memory
import kotlinx.coroutines.runBlocking
import java.io.File
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

internal val testClock: Clock = Clock.fixed(Instant.parse("2026-12-22T12:00:00Z"), ZoneOffset.UTC)

/** Asks a store full of [size] memories every question and keeps count. */
internal class SearchExam(needles: List<Needle>, unanswerable: List<String>, size: Int, seed: Int, embedder: Embedder? = null) {
    val missed = mutableListOf<String>()
    val needless = mutableListOf<String>()
    val searchMs = mutableListOf<Double>()
    var stored = 0
        private set
    var largestItems = 0
        private set
    var largestTokens = 0
        private set
    var averageTokens = 0.0
        private set
    var profileTokens = 0
        private set
    val recalled = needles.size
    val recallRate get() = 1 - missed.size.toDouble() / recalled
    val needlessRate: Double

    init {
        val file = File.createTempFile("memory", ".test")
        val sql = JdbcSql(file)
        // Only the test skips waiting for the disk, because it writes thousands of memories.
        sql.run("PRAGMA synchronous=OFF")
        val store = LongTermMemory({ sql }, testClock)
        try {
            runBlocking {
                val texts = SyntheticMemories(seed).make(size - needles.size).toMutableList()
                // Spread the answers evenly through the history.
                needles.forEachIndexed { index, needle -> texts.add(index * texts.size / needles.size, needle.memory) }
                // Jarvis may tidy the words, for example by adding a year, so follow each answer by its ID.
                val ids = texts.associateWith { text ->
                    check(store.command("Remember that $text")!!.text.startsWith("I’ll remember")) { text }
                    store.search("", 1).single().id
                }
                stored = store.search("", size * 2).size
                store.embedder = embedder
                store.catchUp()
                store.recall("Where do I live?")
                for (needle in needles) {
                    val found = ask(store, needle.question)
                    if (found.none { it.id == ids[needle.memory] }) missed += "${needle.question}  [${needle.memory}]  got ${found.map { it.text }}"
                }
                for (question in unanswerable) {
                    // A diet or an allergy belongs with a question about what to cook. These questions are older than that rule.
                    val found = ask(store, question).filterNot { mustKnow(question, it.text) }
                    if (found.isNotEmpty()) needless += "$question  got ${found.map { it.text }}"
                }
                averageTokens /= needles.size + unanswerable.size
                profileTokens = estimateTokens(store.profile())
            }
        } finally {
            runBlocking { store.close() }
            file.delete()
        }
        needlessRate = needless.size.toDouble() / unanswerable.size
        searchMs.sort()
    }

    private suspend fun ask(store: LongTermMemory, question: String): List<Memory> {
        val start = System.nanoTime()
        val found = store.recall(question)
        searchMs += (System.nanoTime() - start) / 1e6
        largestItems = maxOf(largestItems, found.size)
        val tokens = found.sumOf { estimateTokens(it.text) }
        largestTokens = maxOf(largestTokens, tokens)
        averageTokens += tokens
        return found
    }

    fun percentile(part: Double) = searchMs[((searchMs.size - 1) * part).toInt()]

    fun report(name: String) = "%s: %d stored, top-5 recall %.1f%% of %d, needless retrieval %.1f%%, search median %.1f ms, 95th percentile %.1f ms, slowest %.1f ms, at most %d items and %d tokens, average %.0f tokens, profile %d tokens"
        .format(name, stored, recallRate * 100, recalled, needlessRate * 100, percentile(0.5), percentile(0.95), searchMs.last(), largestItems, largestTokens, averageTokens, profileTokens)
}
