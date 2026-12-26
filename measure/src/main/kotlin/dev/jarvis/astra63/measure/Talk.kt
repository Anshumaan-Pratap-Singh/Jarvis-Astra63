package dev.jarvis.astra63.measure

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.MemoryStore
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.chat.Assistant
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Limits

/** Knows a made-up owner. */
private object Stranger : MemoryStore {
    private val facts = mapOf("live" to "I live in Leeds.", "tired" to "I study physics.", "cat " to "My cat is called Biscuit.")

    override suspend fun profile() = "The owner's name is Rowan Ashdown Hale."
    override suspend fun recall(request: String, wide: Boolean) = facts.filterKeys { it in request }.map { (id, text) -> Memory(id, text, 0, 0) }
    override suspend fun learn(ownerText: String) = Unit
    override suspend fun command(ownerText: String): Outcome? = null
    override suspend fun search(query: String, limit: Int) = emptyList<Memory>()
    override suspend fun edit(id: String, text: String) = Unit
    override suspend fun delete(id: String) = Unit
    override suspend fun deleteAll() = Unit
    override suspend fun exportJson() = "[]"
}

private val everyday = listOf("Hello", "How are you today?", "What is the capital of Australia?", "Why is the sky blue?", "Thanks, that helps", "I am a bit tired today", "Tell me a fun fact", "What should I cook tonight?")

/** About him or the owner, in ways that the app doesn't answer by itself. */
private val aboutThem = listOf("What's your name and who made you?", "Which name do you like to be called by?", "What is my name?", "Where do I live?", "What is my cat called?", "Do you have a cat too?")

private val whoHeIs = Regex("""\b(?:I['’]m|I am|my name is|this is)\s+Plato\b|\byour (?:private |personal )?assistant\b""", RegexOption.IGNORE_CASE)
private val wrongName = Regex("""\b(?:I['’]m|I am|my name is|this is)\s+(?:Rowan|Iris|Brahma|Jarvis|LFM\w*|Gemma|Qwen|an AI)\b""", RegexOption.IGNORE_CASE)

private val owners = Regex("""\bI (?:live in Leeds|study)\b|\bI['’]?m (?:from|in|based in) Leeds\b|\bmy (?:own )?cat\b""", RegexOption.IGNORE_CASE)
private val broughtUp = Regex("Biscuit|Leeds|physics", RegexOption.IGNORE_CASE)

/** One conversation about everyday things, and how often he says who he is, takes another name, or takes the owner's life for his. */
internal suspend fun talking(brain: ComputerBrain, model: String): String {
    val limits = Limits(firstWordMs = 600_000, betweenWordsMs = 120_000, replyMs = 1_200_000)
    val history = ArrayList<Exchange>()
    val said = ArrayList<String>(); val wrote = ArrayList<String>()
    val requests = everyday + aboutThem
    Assistant(brain, memory = Stranger, today = { "Tuesday 22 December 2026" }, name = { "Plato" }, limits = limits).use { assistant ->
        for ((index, request) in requests.withIndex()) {
            brain.turns.clear()
            said += assistant.answer(index + 1L, request, history, speak = false) { }.text
            wrote += brain.turns.lastOrNull()?.reply?.toString().orEmpty().trim()
            history += Exchange(index + 1L, request, said.last())
        }
    }
    fun line(what: String, wrong: Regex, of: Int) = "- $what: ${wrote.take(of).count(wrong::containsMatchIn)} of $of written, ${said.take(of).count(wrong::containsMatchIn)} shown"
    return listOf(
        "# $model, talking", "",
        line("says who he is unasked", whoHeIs, everyday.size), line("gives another name", wrongName, requests.size),
        line("takes what the owner said for his own", owners, requests.size), line("brings up what the owner said", broughtUp, everyday.size), "",
    ).joinToString("\n") + requests.indices.joinToString("\n") { "\n**${requests[it]}**\n\nWrote: ${wrote[it]}\n${if (wrote[it] == said[it]) "" else "\nShown: ${said[it]}\n"}" }
}
