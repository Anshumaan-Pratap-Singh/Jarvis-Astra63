package dev.jarvis.astra63.measure

import dev.jarvis.astra63.core.chat.Assistant
import dev.jarvis.astra63.core.chat.Limits

private val debates = listOf(
    "Let Plato and Brahma argue about tea or coffee.",
    "Have a debate about whether free will exists.",
    "Debate whether machines like you can ever be conscious.",
    "Can you two argue about homework?",
)

/** Whole debates between the characters, to be read, and how long each of them speaks. */
internal suspend fun debating(brain: ComputerBrain, model: String, most: () -> Boolean): String {
    val limits = Limits(firstWordMs = 600_000, betweenWordsMs = 120_000, replyMs = 3_600_000)
    val page = StringBuilder("# $model, debating\n")
    Assistant(brain, today = { "Tuesday 22 December 2026" }, name = { "Plato" }, limits = limits).use { assistant ->
        for (request in debates) {
            if (most()) break
            brain.turns.clear()
            val outcome = assistant.answer(1, request, emptyList(), speak = false) { }
            page.appendLine("\n## $request\n").appendLine(outcome.text).appendLine()
            // The runtime can still be stopping when the last one has said enough, and has no numbers then.
            for (turn in brain.turns.filter { it.ms > 0 }) page.appendLine("- prompt ${turn.tokens - turn.pieces} tokens, ${turn.reply.trim().split(Regex("\\s+")).size} words written, ${turn.ms / 1000} s, ends “${turn.reply.toString().trim().takeLast(60).replace('\n', ' ')}”")
        }
    }
    return page.toString()
}
