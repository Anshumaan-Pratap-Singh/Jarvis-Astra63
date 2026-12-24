package dev.jarvis.astra63.measure

import dev.jarvis.astra63.core.chat.Assistant
import dev.jarvis.astra63.core.chat.Limits
import dev.jarvis.astra63.core.chat.Speech
import dev.jarvis.astra63.core.films.Drawn
import dev.jarvis.astra63.core.films.Filmer
import dev.jarvis.astra63.core.films.Script

private val wishes = listOf(
    "make a short film about a lonely robot who finds a flower",
    "make a movie about a pirate who can't swim",
    "create a video about how the pyramids were built",
    "make a 40 second film about the first people on Mars",
    "make a scary story video about an empty hotel",
    "make a film about friendship",
    "make a trailer about a detective cat in Paris",
)

/** The stories that a model writes for films. Nothing is filmed. */
internal suspend fun filming(brain: ComputerBrain, model: String, most: () -> Boolean): String {
    val page = StringBuilder("# $model, writing films\n")
    val filmer = object : Filmer {
        override fun unable(): String? = null
        override suspend fun film(name: String, script: Script, show: (place: Int?) -> Unit) {
            for (shot in script.shots) page.appendLine("- ${shot.say ?: "(not told)"}\n  - ${shot.see}")
        }
        override suspend fun film(name: String, drawing: Drawn, show: (percent: Int) -> Unit) = Unit
        override suspend fun film(name: String, speeches: List<Speech>, show: (percent: Int) -> Unit) = false
    }
    Assistant(brain, filmer = filmer, today = { "Tuesday 22 December 2026" }, name = { "Plato" }, limits = Limits(firstWordMs = 600_000, betweenWordsMs = 120_000, replyMs = 3_600_000)).use { assistant ->
        for (wish in wishes) if (!most()) {
            page.appendLine("\n**$wish**\n")
            val outcome = assistant.answer(2, wish, emptyList(), speak = false) { }
            page.appendLine("\n${outcome.text}")
        }
    }
    return page.toString()
}
