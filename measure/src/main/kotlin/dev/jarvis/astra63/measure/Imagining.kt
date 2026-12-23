package dev.jarvis.astra63.measure

import dev.jarvis.astra63.core.chat.Assistant
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Limits
import dev.jarvis.astra63.core.images.Painter
import dev.jarvis.astra63.core.visual.Paintings
import dev.jarvis.astra63.core.visual.Pixels

/** What is on the screen, and what the owner says to it. Each chain of changes goes on from the image before. */
private val changes = listOf(
    "make me an image of a cat on a wall" to listOf("make it night", "now with a red hat", "in the style of Van Gogh", "without the hat"),
    "a photo of an old fisherman on a pier" to listOf("make him younger", "add a dog", "change the pier to a beach", "a woman instead"),
    "make an image of a red sports car in the desert" to listOf("it should be blue", "make it rain", "zoom out", "as a watercolour", "remove the car"),
    "create an image of a castle on a hill" to listOf("more dramatic", "what if it was made of ice", "put a dragon above it"),
)
private val chats = listOf(
    Exchange(1, "Tell me about octopuses.", "Octopuses have eight arms and three hearts. They live in reefs and can change their colour in a moment to hide from sharks.") to "make an image of that",
    Exchange(1, "What did Vikings sail in?", "They sailed in longships, which were narrow wooden boats with a square sail and a carved head at the front.") to "paint an image of them",
    Exchange(1, "Where would you go on holiday?", "I’d go to Kyoto in spring, when the cherry trees are in flower along the canals and the old temples.") to "show me an image of it",
)

/** The descriptions that a model writes when an image should be changed or show what was just said. Nothing is painted. */
internal suspend fun imagining(brain: ComputerBrain, model: String, most: () -> Boolean): String {
    val limits = Limits(firstWordMs = 600_000, betweenWordsMs = 120_000, replyMs = 3_600_000)
    val page = StringBuilder("# $model, describing images\n")
    var described = ""
    val painter = object : Painter {
        override fun unable(): String? = null
        override suspend fun paint(name: String, description: String, seed: Long, show: () -> Unit) {
            described = description
        }
    }
    Paintings.find = { Pixels(1, 1, IntArray(1)) }
    Assistant(brain, painter = painter, today = { "Tuesday 22 December 2026" }, name = { "Plato" }, limits = limits).use { assistant ->
        suspend fun ask(request: String, history: List<Exchange>, showing: String?): String? {
            val outcome = assistant.answer(2, request, history, speak = false, showing = showing) { }
            page.appendLine("- “$request” → ${described.ifEmpty { outcome.text }}")
            described = ""
            return (outcome as? dev.jarvis.astra63.core.Outcome.Answered)?.picture
        }
        for ((first, then) in changes) {
            if (most()) break
            page.appendLine()
            var showing = ask(first, emptyList(), null)
            for (change in then) showing = ask(change, emptyList(), showing) ?: showing
        }
        page.appendLine()
        for ((said, request) in chats) if (!most()) ask(request, listOf(said), null)
    }
    return page.toString()
}
