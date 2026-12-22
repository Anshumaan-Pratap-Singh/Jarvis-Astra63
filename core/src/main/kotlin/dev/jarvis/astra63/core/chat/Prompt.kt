package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.knowledge.asReference
import kotlinx.coroutines.flow.Flow

/** One finished request and reply. Every model reads the same exchanges, so switching keeps the thread. */
data class Exchange(val id: Long, val request: String, val reply: String)

/** Everything the language model needs for one reply. [id] is the exchange that this reply completes. */
data class Prompt(val id: Long, val system: String, val history: List<Exchange>, val message: String)

/** The language model that is loaded now. */
interface Brain {
    /** Returns once a model can answer. Throws PartFailure if none is chosen or it failed to load. */
    suspend fun awaitReady()

    /** Reads the system text and history ahead of time, so the next reply starts sooner. */
    suspend fun prepare(system: String, history: List<Exchange>)

    /** Streams pieces of the reply. Cancelling the collector stops generation. */
    fun reply(prompt: Prompt): Flow<String>
}

const val HISTORY_TOKENS = 500

/** A cautious estimate: English averages about four characters a token. */
fun estimateTokens(text: String): Int = (text.length + 2) / 3

/** The latest exchanges that fit the budget, oldest first. An exchange is never split. */
fun recent(history: List<Exchange>, tokens: Int = HISTORY_TOKENS): List<Exchange> {
    var left = tokens
    return history.takeLastWhile {
        left -= estimateTokens(it.request) + estimateTokens(it.reply)
        left >= 0
    }
}

/** Changes at most once a day unless the profile does, so the model can keep what it has already read. */
fun systemText(today: String, profile: String): String = buildString {
    append("You are Jarvis, a private assistant that runs on the owner's phone. ")
    append("Reply in plain British English that sounds natural when read aloud. ")
    append("Use one to three short sentences unless the owner asks for more detail. ")
    append("Do not use Markdown, lists or emoji unless asked. ")
    append("Give only the answer, with no remarks about yourself or how you know it. ")
    append("If you do not know, say so. ")
    append("If the owner asks for a timer, an app, a setting, a saved memory or a web search, ")
    append("say that you could not do it, and never claim that you did. ")
    append("Today is $today.")
    if (profile.isNotBlank()) append("\n\nAbout the owner:\n").append(profile.trim())
}

/** Adds only what this request needs. Reference text is fenced because it comes from outside. */
fun messageText(request: String, memories: List<Memory>, passages: List<Passage>): String {
    if (memories.isEmpty() && passages.isEmpty()) return request
    return buildString {
        if (memories.isNotEmpty()) {
            appendLine("The owner said these things to you earlier. “I” means the owner. Use them only if they help:")
            for (memory in memories) appendLine("- “${memory.text.oneLine()}”")
            appendLine()
        }
        if (passages.isNotEmpty()) {
            appendLine(passages.asReference())
            appendLine("Answer from the references when they cover the question. If they do not, say so.")
            appendLine()
        }
        append("The owner says: ").append(request)
    }
}

private fun String.oneLine() = replace(Regex("\\s+"), " ").trim()
