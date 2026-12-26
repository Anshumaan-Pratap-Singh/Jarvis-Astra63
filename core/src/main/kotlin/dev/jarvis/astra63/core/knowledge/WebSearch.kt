package dev.jarvis.astra63.core.knowledge

import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Passage
import kotlinx.coroutines.withTimeoutOrNull
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.TimeSource

/** A web service that answers a short query. */
internal interface WebSource {
    /** Tells apart the sources whose limits are remembered. */
    val name: String

    /** Whether it uses the owner's own key. */
    val hasKey: Boolean get() = false

    suspend fun search(query: String): List<Passage>
}

/**
 * Optional web search with services that are free and need no account. Runs only when the owner asks for a search or the
 * question needs current information, and sends only the question, stripped of personal details. Weather comes from
 * Open-Meteo. Everything else tries Tavily, Firecrawl and Wikipedia in turn until one answers.
 *
 * @param key Returns the owner's own Tavily key, or null to search without one. Throws [PartFailure] with the reason
 * when web search is off.
 * @param limitMs For all the sources together. Shorter than the assistant's own limit for a lookup.
 */
class WebSearch(
    private val key: suspend () -> String?,
    open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
    private val now: () -> Long = System::currentTimeMillis,
    private val limitMs: Long = 9_000,
) : Knowledge {
    private val web = Web(open)

    /** When each source that reached its limit may be asked again. */
    private val resting = ConcurrentHashMap<String, Long>()

    override suspend fun lookUp(request: String): List<Passage> {
        val question = Question.of(request)
        if (!question.need.isForTheWeb) return emptyList()
        val token = key()
        if (token != null && !looksLikeTavilyKey(token)) throw PartFailure(BAD_KEY)
        val weather = WeatherQuestion.of(question.topic)
        if (weather != null && weather.place == null) throw PartFailure(WHICH_TOWN)
        val query = minimalQuery(question.topic)
        if (query.isEmpty()) throw PartFailure("Tell me what to search for, without personal details.")
        val engines = listOf(TavilySearch(web, token), FirecrawlSearch(web))
        return firstAnswer(query, if (weather == null) engines + LiveWikipedia(web) else listOf(OpenMeteo(web, weather)) + engines)
    }

    override suspend fun known(request: String): List<Passage>? = if (Question.of(request).need.isForTheWeb) null else emptyList()

    private val Need.isForTheWeb get() = this != Need.None && this != Need.Fact

    private suspend fun firstAnswer(query: String, sources: List<WebSource>): List<Passage> {
        val start = TimeSource.Monotonic.markNow()
        val failures = mutableSetOf<String>()
        for ((index, source) in sources.withIndex()) {
            // Keeps some time for each source still to come.
            val later = (sources.lastIndex - index) * limitMs / 4
            try {
                val passages = ask(source, query, limitMs - start.elapsedNow().inWholeMilliseconds - later)
                if (passages.isNotEmpty()) return passages.take(MAX_PASSAGES)
                failures += "The web search didn’t find anything useful."
            } catch (failure: PartFailure) {
                failures += failure.message!!
            }
        }
        throw PartFailure(if (BAD_KEY in failures) BAD_KEY else failures.singleOrNull() ?: NOBODY)
    }

    private suspend fun ask(source: WebSource, query: String, timeMs: Long): List<Passage> {
        val rest = (resting[source.name] ?: 0) - now()
        // A longer rest than any that is allowed means that the clock was changed.
        val limit = if (source.hasKey) KEY_LIMIT else LIMIT
        if (rest in 1..Web.MAX_WAIT_MS) throw PartFailure(limit)
        try {
            return withTimeoutOrNull(timeMs) { source.search(query) } ?: throw PartFailure(Web.UNREACHABLE)
        } catch (refused: Refused) {
            val keyRefused = refused.status == 401 || refused.status == 403
            if (keyRefused && source.hasKey) throw PartFailure(BAD_KEY)
            // Without a key, a refusal means that the free searches are used up.
            if (!keyRefused && refused.status !in LIMITS && refused.waitMs == null) throw PartFailure("Web search isn’t working right now. Try again later.")
            resting[source.name] = now() + (refused.waitMs ?: USUAL_REST_MS)
            throw PartFailure(limit)
        }
    }

    private companion object {
        const val MAX_PASSAGES = 3
        const val USUAL_REST_MS = 10 * 60_000L
        val LIMITS = setOf(402, 429, 432, 433)

        const val WHICH_TOWN = "Which town should I check, as in “what’s the weather in Leeds today”?"
        const val BAD_KEY = "Tavily rejected the search. Check your key in settings."
        const val LIMIT = "Free web search has reached its limit for now. Try later, or add a free Tavily key in settings."
        const val KEY_LIMIT = "Your Tavily key has reached its limit for now."
        const val NOBODY = "No web search could answer just now: each one reached its limit, failed or found nothing."
    }
}
