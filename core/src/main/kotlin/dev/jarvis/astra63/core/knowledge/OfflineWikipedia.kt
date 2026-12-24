package dev.jarvis.astra63.core.knowledge

import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Passage
import java.io.IOException

/** Answers factual questions from the downloaded Wikipedia pack. Empty when no pack is installed. */
class OfflineWikipedia(private val packs: WikipediaPacks) : Knowledge {
    override suspend fun lookUp(request: String): List<Passage> {
        val question = Question.of(request)
        if (question.need != Need.Fact && question.need != Need.Recent) return emptyList()
        return try {
            packs.search(question.topic)
        } catch (error: IOException) {
            throw PartFailure("The Wikipedia pack is damaged. Remove it and download it again.", error)
        }
    }

    override suspend fun known(request: String) = lookUp(request)
}
