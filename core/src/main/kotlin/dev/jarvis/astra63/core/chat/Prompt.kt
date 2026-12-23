package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.Memory
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.knowledge.asReference
import dev.jarvis.astra63.core.memory.toldToOwner
import kotlinx.coroutines.flow.Flow

/** One finished request and reply. Every model reads the same exchanges, so switching keeps the thread. */
data class Exchange(val id: Long, val request: String, val reply: String)

/**
 * Everything the language model needs for one reply.
 *
 * @property id The exchange that this reply completes.
 * @property drawing The reply is a picture, so it should be steadier and may be longer. Its history is made of
 * examples, so nothing in it belongs to the conversation.
 * @property photo A picture to look at while answering, or null.
 */
class Prompt(val id: Long, val system: String, val history: List<Exchange>, val message: String, val drawing: Boolean = false, val photo: ByteArray? = null) {
    fun copy(history: List<Exchange> = this.history, message: String = this.message) = Prompt(id, system, history, message, drawing, photo)
}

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
fun systemText(today: String, profile: String, name: String = "Jarvis"): String = buildString {
    append("You are $name, the owner's private assistant. ")
    append("Reply in plain, natural British English, as if speaking. Give the answer first, then explain it fully: ")
    append("usually five to eight sentences with the main facts, the reasons and an example. ")
    append("Greetings, small talk and simple facts need only a sentence or two. Do not use Markdown, lists or emoji. ")
    // Small models repeat any mention of what they can't do in every reply, so keep this short.
    append("Never make up an answer, and never say that you have done something on the phone. ")
    append("Pictures appear when the owner says \"draw\", so never describe one instead. ")
    append("The owner speaks, and a word can be misheard, so go by what makes sense. ")
    append("Today is $today.")
    if (profile.isNotBlank()) append("\n\nBackground about the owner. Bring it up only when the request is about it:\n").append(profile.trim())
}

/** Leaves out "Hey Iris," and ", Iris" when that is the [name] of whoever is asked, or an order would not be understood. */
fun unaddressed(request: String, name: String): String {
    val called = "(?:$name|jarvis)"
    val bare = request.trim()
        .replace(Regex("^(?:(?:hey|hi|hello|ok|okay|so|and)[, ]+$called\\b(?!['’])|$called[,.!:])[,.!: ]*", RegexOption.IGNORE_CASE), "")
        .replace(Regex(", *$called([.!?]*)$", RegexOption.IGNORE_CASE), "$1")
    return if (bare.none(Char::isLetterOrDigit)) request else bare
}

/** Adds only what this request needs. Reference text is fenced because it comes from outside. */
fun messageText(request: String, memories: List<Memory>, passages: List<Passage>): String {
    if (memories.isEmpty() && passages.isEmpty()) return request
    return buildString {
        if (memories.isNotEmpty()) {
            appendLine("Facts about the owner, worded as you would say them to the owner. Use them only if they help:")
            for (memory in memories) appendLine("- ${toldToOwner(memory.text.oneLine())}")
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
