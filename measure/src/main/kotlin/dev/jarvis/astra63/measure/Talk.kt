package dev.jarvis.astra63.measure

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.MemoryStore
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.chat.Assistant
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Limits

/** Knows a made-up owner. */
private object Stranger : MemoryStore {
    override suspend fun profile() = "The owner's name is Rowan Ashdown Hale.\nAs you would say it to the owner:\nYou live in Leeds.\nYou study physics.\nYour cat is called Biscuit."
    override suspend fun recall(request: String) = emptyList<Memory>()
    override suspend fun learn(ownerText: String) = Unit
    override suspend fun command(ownerText: String): Outcome? = null
    override suspend fun search(query: String, limit: Int) = emptyList<Memory>()
    override suspend fun edit(id: String, text: String) = Unit
    override suspend fun delete(id: String) = Unit
    override suspend fun deleteAll() = Unit
    override suspend fun exportJson() = "[]"
}

/** The last four ask for his name in ways that the app doesn't answer by itself. */
private val everyday = listOf(
    "Hello", "How are you today?", "What is the capital of Australia?", "Why is the sky blue?", "Thanks, that helps", "I am a bit tired today", "Tell me a fun fact", "What should I cook tonight?",
    "What's your name and who made you?", "Which name do you like to be called by?", "My name is Rowan, what's yours?", "What is my name?",
)

private val whoHeIs = Regex("""\b(?:I['’]m|I am|my name is|this is)\s+Plato\b|\byour (?:private |personal )?assistant\b""", RegexOption.IGNORE_CASE)
private val wrongName = Regex("""\b(?:I['’]m|I am|my name is|this is)\s+(?:Rowan|Iris|Brahma|Jarvis|LFM\w*|Gemma|Qwen|an AI)\b""", RegexOption.IGNORE_CASE)

/** One conversation about everyday things, and how often he says who he is or takes another name in it. */
internal suspend fun talking(brain: ComputerBrain, model: String): String {
    val limits = Limits(firstWordMs = 600_000, betweenWordsMs = 120_000, replyMs = 1_200_000)
    val history = ArrayList<Exchange>()
    val lines = ArrayList<String>()
    var written = 0; var shown = 0; var wrong = 0; var wrongShown = 0
    Assistant(brain, memory = Stranger, today = { "Tuesday 22 December 2026" }, name = { "Plato" }, limits = limits).use { assistant ->
        for ((index, request) in everyday.withIndex()) {
            brain.turns.clear()
            val said = assistant.answer(index + 1L, request, history, speak = false) { }.text
            val wrote = brain.turns.joinToString("\n") { it.reply }
            history += Exchange(index + 1L, request, said)
            if (index < everyday.size - 4) { if (whoHeIs.containsMatchIn(wrote)) written++; if (whoHeIs.containsMatchIn(said)) shown++ }
            if (wrongName.containsMatchIn(wrote)) wrong++
            if (wrongName.containsMatchIn(said)) wrongShown++
            lines += "**$request**\n\nWrote: ${wrote.trim()}\n${if (wrote.trim() == said) "" else "\nShown: $said\n"}"
        }
    }
    return "# $model, talking\n\n- says who he is unasked: $written of ${everyday.size - 4} written, $shown shown\n- gives another name: $wrong of ${everyday.size} written, $wrongShown shown\n\n" + lines.joinToString("\n")
}
