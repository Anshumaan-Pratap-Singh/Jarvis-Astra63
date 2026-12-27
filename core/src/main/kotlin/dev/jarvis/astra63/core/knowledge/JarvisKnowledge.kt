package dev.jarvis.astra63.core.knowledge

import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.learning.Learned

/**
 * Every source behind one [Knowledge]. The web answers searches and current questions. Wikipedia and the pages that
 * Jarvis saved by itself answer everything else, and stand in for current questions when the web is off or
 * unreachable, with their dates to show their age.
 */
class JarvisKnowledge(private val wikipedia: Knowledge, private val web: Knowledge, private val learned: Learned? = null) : Knowledge {
    override suspend fun lookUp(request: String): List<Passage> {
        learned?.wonder(request)
        var failure: PartFailure? = null
        val current = try {
            web.lookUp(request)
        } catch (error: PartFailure) {
            failure = error
            emptyList()
        }
        val passages = current.ifEmpty { saved(request) }
        if (passages.isEmpty()) failure?.let { throw it }
        return passages
    }

    override suspend fun known(request: String): List<Passage>? = if (web.known(request) == null) null else saved(request)

    private suspend fun saved(request: String): List<Passage> {
        val own = learned?.lookUp(request).orEmpty()
        val pack = try {
            wikipedia.lookUp(request)
        } catch (error: PartFailure) {
            if (own.isEmpty()) throw error
            emptyList()
        }
        // The learned copy of an article is the newer one.
        val titles = own.mapTo(HashSet()) { it.source.title.lowercase() }
        val others = pack.filter { it.source.title.lowercase() !in titles }
        return (own.take(1) + others.take(1) + own.drop(1) + others.drop(1)).take(MOST)
    }

    private companion object {
        const val MOST = 2
    }
}
