package dev.jarvis.astra63.core.learning

import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.diary.diaryAsked
import dev.jarvis.astra63.core.knowledge.Keywords
import dev.jarvis.astra63.core.knowledge.Need
import dev.jarvis.astra63.core.knowledge.Question
import dev.jarvis.astra63.core.knowledge.Refused
import dev.jarvis.astra63.core.knowledge.Web
import dev.jarvis.astra63.core.knowledge.minimalQuery
import dev.jarvis.astra63.core.mail.mailAsked
import java.net.HttpURLConnection
import java.net.URL
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex

/**
 * What Jarvis learned by itself, as a source of answers. What was learned stays of use when [isOn] says that learning
 * is off, but then no new topics are written down.
 */
class Learned(val library: Library, private val isOn: () -> Boolean) : Knowledge {
    /** Writes down what the owner asked about, without anything personal, to read about it later. Never fails. */
    suspend fun wonder(request: String) {
        if (!isOn()) return
        val topic = topicOf(request) ?: return
        ignoring { library.want(topic) }
    }

    override suspend fun lookUp(request: String): List<Passage> {
        val question = Question.of(request)
        if (question.need != Need.Fact && question.need != Need.Recent) return emptyList()
        return ignoring { library.find(question.topic) }.orEmpty()
    }

    /** A fault in what was learned must not stop the other sources from answering. */
    private suspend fun <T> ignoring(work: suspend () -> T): T? = try {
        work()
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
}

/** The subject of a question about the world, or null for everything else. */
internal fun topicOf(request: String): String? {
    // What the owner asks about their own emails and days never goes to a site.
    val now = ZonedDateTime.now()
    if (OWN_THINGS.containsMatchIn(request) || mailAsked(request, now)?.sure == true || diaryAsked(request, now)?.sure == true) return null
    var question = Question.of(request)
    if (question.need == Need.Search) question = Question.of("what is ${minimalQuery(question.topic)}")
    if (question.need != Need.Fact && question.need != Need.Recent) return null
    val words = Keywords(minimalQuery(question.topic))
    val content = words.words.indices.filter(words::isContent)
    if (content.none { words.weight(it) >= 1.0 && words.words[it].length > 1 } || content.size > LONGEST_TOPIC) return null
    return content.joinToString(" ") { words.words[it] }
}

private val OWN_THINGS = Regex("""(?i)\b(?:my|our|his|her|their|the|an|that|this|’s|'s)\s(?:\S+\s){0,2}(?:e-?mails?|inbox|calendar|diary|schedule|appointments?|meetings?)\b""")

/** Longer ones are stories, which no page has for a title. */
private const val LONGEST_TOPIC = 8

/** Why the learner stopped. */
enum class Ending { NothingLeft, Full, Enough, NoAnswer }

/**
 * Reads pages from sites that Jarvis trusts and saves them in the [library], one request at a time.
 *
 * @param pauseMs Between two requests, so that no site notices them.
 */
class Learner internal constructor(
    private val library: Library,
    private val sites: List<TrustedSite>,
    private val pauseMs: Long,
    private val now: () -> Long,
) {
    constructor(library: Library, open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection }) :
        this(library, trustedSites(Web(open, AGENT)), 1_000, System::currentTimeMillis)

    /** When each site that asked to be left alone may be asked again. */
    private val resting = HashMap<String, Long>()
    private val one = Mutex()

    /** Whether it is reading now. */
    val busy get() = one.isLocked

    /**
     * Learns until nothing is left, the library takes [limit] bytes, or [most] pages are read. Can be cancelled at any
     * time, and carries on from there the next time.
     */
    suspend fun learn(limit: Long, most: Int = Int.MAX_VALUE, onPage: (title: String, count: Int) -> Unit = { _, _ -> }): Ending {
        // Two at once would ask the sites twice as often.
        if (!one.tryLock()) return Ending.Enough
        try {
            return Run(limit, most, onPage).go()
        } finally {
            one.unlock()
        }
    }

    private inner class Run(private val limit: Long, private val most: Int, private val onPage: (String, Int) -> Unit) {
        /** Sites that couldn't be reached this time. */
        private val gone = HashSet<String>()
        private var count = 0

        suspend fun go(): Ending {
            for (seed in SEEDS) library.want(seed, SEED_DEPTH)
            while (true) {
                if (count >= most) return Ending.Enough
                val full = library.isFull(limit)
                val task = library.next(full) ?: return if (full) Ending.Full else Ending.NothingLeft
                val answered = when (task) {
                    is Task.Topic -> read(task)
                    is Task.Refresh -> refresh(task)
                }
                if (answered) library.done(task) else return Ending.NoAnswer
                library.fit(limit)
            }
        }

        /** Whether any site answered. */
        private suspend fun read(task: Task.Topic): Boolean {
            var answered = false
            for (site in sites) {
                val leads = ask(site) { site.find(task.query, task.near != null) } ?: continue
                answered = true
                for (lead in leads) {
                    if (count >= most && task.depth > 0) return true
                    if (library.knows(lead.url)) continue
                    if (library.save(site.name, lead, ask(site) { site.read(lead) }.orEmpty(), task.depth)) onPage(lead.title, ++count)
                }
            }
            return answered
        }

        private suspend fun refresh(task: Task.Refresh): Boolean {
            // A site that Jarvis no longer uses, or that doesn't answer today: the old copy is still good.
            val site = sites.find { it.name == task.page.site } ?: return true
            val lead = Lead(task.page.title, task.page.url)
            val paragraphs = ask(site) { site.read(lead) }
            if (!paragraphs.isNullOrEmpty() && library.save(site.name, lead, paragraphs, 0)) onPage(lead.title, ++count)
            return paragraphs != null || sites.any(::isThere)
        }

        private fun isThere(site: TrustedSite) = site.name !in gone && (resting[site.name] ?: 0) <= now()

        /** Null when the site has nothing to say, now or for a while. */
        private suspend fun <T : Any> ask(site: TrustedSite, question: suspend () -> T): T? {
            if (!isThere(site)) return null
            delay(pauseMs)
            return try {
                question()
            } catch (refused: Refused) {
                if (refused.status == 429 || refused.status >= 500 || refused.waitMs != null) resting[site.name] = now() + (refused.waitMs ?: REST_MS)
                null
            } catch (failure: PartFailure) {
                if (failure.message == Web.UNREACHABLE) gone += site.name
                null
            }
        }
    }

    private companion object {
        const val AGENT = "PersonalAssistant/1.0 (Android app; saves pages for one person to read offline, at most one request a second)"
        const val REST_MS = 60 * 60_000L

        /** After everything that touches the owner's own topics. */
        const val SEED_DEPTH = 3

        /** Where to start when the owner hasn't asked about anything, and where to go when his topics run out. */
        val SEEDS = listOf(
            "mathematics", "physics", "chemistry", "biology", "astronomy", "geology", "medicine", "human body", "psychology", "computer science",
            "artificial intelligence", "engineering", "history of the world", "ancient greece", "roman empire", "world war ii", "geography", "climate",
            "economics", "money", "law", "politics", "philosophy", "religion", "languages", "literature", "music", "painting", "architecture", "film",
            "sport", "food", "cooking", "nutrition", "first aid", "sleep", "animals", "plants", "oceans", "space exploration",
        )
    }
}
