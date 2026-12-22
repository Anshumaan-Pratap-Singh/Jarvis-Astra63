package dev.jarvis.astra63.core.knowledge

import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Passage

/**
 * Both sources behind one [Knowledge]. The web answers searches and current questions. Wikipedia answers everything
 * else, and stands in for current questions when the web is off or unreachable, with its pack date to show its age.
 */
class JarvisKnowledge(private val wikipedia: Knowledge, private val web: Knowledge) : Knowledge {
    override suspend fun lookUp(request: String): List<Passage> {
        var failure: PartFailure? = null
        val current = try {
            web.lookUp(request)
        } catch (error: PartFailure) {
            failure = error
            emptyList()
        }
        val passages = current.ifEmpty { wikipedia.lookUp(request) }
        if (passages.isEmpty()) failure?.let { throw it }
        return passages
    }
}
