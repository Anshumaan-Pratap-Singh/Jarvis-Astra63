package dev.jarvis.astra63.core.learning

import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.Source
import dev.jarvis.astra63.core.knowledge.FakeWeb
import dev.jarvis.astra63.core.knowledge.JarvisKnowledge
import dev.jarvis.astra63.core.knowledge.Reply
import dev.jarvis.astra63.core.knowledge.Web
import dev.jarvis.astra63.core.memory.JdbcSql
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.HttpURLConnection
import java.net.URLDecoder
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

class LearnerTest {
    @get:Rule val folder = TemporaryFolder()

    private class Hands(var at: Instant = Instant.parse("2026-12-23T02:00:00Z")) : Clock() {
        override fun instant() = at
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId) = this
    }

    private val clock = Hands()
    private val file by lazy { File(folder.root, "library.db") }
    private val library by lazy { Library({ JdbcSql(file) }, { file.delete() }, clock) }

    /** Pages by title. Searching finds every title that shares a word with the query. */
    private class Site(override val name: String, val pages: MutableMap<String, List<String>>) : TrustedSite {
        val asked = mutableListOf<String>()
        override suspend fun find(query: String, near: Boolean): List<Lead> {
            asked += if (near) "near $query" else query
            return pages.keys.filter { title -> query.lowercase().split(' ').any { it in title.lowercase() } }.map { Lead(it, "https://example.org/$it") }
        }
        override suspend fun read(lead: Lead) = pages[lead.title].orEmpty()
    }

    private val moon = "The Moon is the only natural satellite of the Earth. Its average distance from the Earth is 384,400 kilometres."
    private val site = Site("Wikipedia", mutableMapOf("Moon" to listOf(moon, "People first walked on the Moon in July 1969."), "Volcano" to listOf("A volcano is a rupture in the crust of a planet.")))
    private fun learner(vararg sites: TrustedSite) = Learner(library, sites.toList(), 0, clock::millis)
    private fun learn(limit: Long = Long.MAX_VALUE, most: Int = Int.MAX_VALUE, vararg sites: TrustedSite = arrayOf(site)) =
        runBlocking { learner(*sites).learn(limit, most) }
    private fun titles() = runBlocking { library.pages("", 1_000) }.map { it.title }.toSet()

    @Test fun readsWhatTheOwnerAskedAboutAndAnswersFromIt() = runBlocking {
        val learned = Learned(library) { true }
        learned.wonder("Hey Saraswati, how far is the moon from the earth?")
        assertEquals(Ending.Enough, learn(most = 1))
        assertEquals("moon earth", site.asked.single())
        assertEquals(setOf("Moon"), titles())
        val passage = learned.lookUp("how far away is the moon").first()
        assertTrue("384,400" in passage.text)
        assertEquals(Source("Moon", "Wikipedia, learned 23 December 2026", "https://example.org/Moon"), passage.source)
        assertEquals(emptyList<Passage>(), learned.lookUp("what is a volcano"))
        assertEquals(emptyList<Passage>(), learned.lookUp("set a timer for the moon"))
    }

    @Test fun writesNothingPersonalDown() {
        for (request in listOf("what's my sister's name", "set an alarm for seven", "I'm sad", "is it going to rain today", "what should I cook", "how are you",
            "what did Sam say in his email about the tax return", "find emails about my operation", "what is on my calendar about chemotherapy")) {
            assertNull(request, topicOf(request))
        }
        assertEquals("quantum computers", topicOf("search the web for quantum computers because I'm writing about them for my teacher Sam"))
        runBlocking { Learned(library) { false }.wonder("what is a volcano") }
        assertNull(runBlocking { library.next(full = false) })
    }

    @Test fun widensOnceTheTopicsAreDone() {
        runBlocking { library.want("volcano") }
        assertEquals(Ending.NothingLeft, learn())
        assertEquals("volcano", site.asked[0])
        assertEquals("near Volcano", site.asked[1])
        assertTrue("mathematics" in site.asked)
        val before = site.asked.size
        assertEquals(Ending.NothingLeft, learn())
        assertEquals("Nothing is asked twice", before, site.asked.size)
    }

    @Test fun readsOldPagesAgain() {
        runBlocking { library.want("volcano") }
        learn()
        site.pages["Volcano"] = listOf("A volcano is a mountain that opens downward.")
        clock.at += Duration.ofDays(31)
        learn()
        val found = runBlocking { library.find("what is a volcano") }
        assertEquals(listOf("A volcano is a mountain that opens downward."), found.map { it.text })
        assertTrue("January 2027" in found[0].source.detail)
    }

    @Test fun staysWithinItsLimit() {
        val large = Site("Wikipedia", (1..60).associateTo(mutableMapOf()) { n -> "Volcano $n" to List(20) { "Volcano number $n has been described at length by many people. ".repeat(9) } })
        runBlocking { library.want("volcano") }
        val limit = 400_000L
        learn(limit, sites = arrayOf(large))
        val progress = runBlocking { library.progress() }
        assertTrue("$progress", progress.bytes in 1..limit && progress.pages in 1..59)
    }

    @Test fun removedPagesStayAway() {
        runBlocking { library.want("volcano") }
        learn()
        runBlocking { library.remove(library.pages("volc", 5).single().id) }
        runBlocking { library.want("volcanoes erupting volcano") }
        learn()
        assertFalse("Volcano" in titles())
        assertEquals(emptyList<Passage>(), runBlocking { library.find("what is a volcano") })
        runBlocking { library.removeAll() }
        assertEquals(0, runBlocking { library.progress() }.pages)
    }

    @Test fun forgetsTopicsWithTheMemories() = runBlocking {
        library.want("coeliac disease")
        library.want("volcano")
        library.forget(listOf("You have coeliac disease."))
        assertEquals("volcano", (library.next(false) as Task.Topic).query)
        library.forget(null)
        assertNull(library.next(false))
    }

    @Test fun keepsTheTopicWhenNobodyAnswers() {
        runBlocking { library.want("volcano") }
        val down = trustedSites(Web({ FakeWeb { _, _ -> Reply(503) }.open(it) }))
        assertEquals(Ending.NoAnswer, learn(sites = down.toTypedArray()))
        assertEquals("volcano", (runBlocking { library.next(false) } as Task.Topic).query)
    }

    @Test fun readsTheRealSites() {
        fun form(connection: HttpURLConnection) = URLDecoder.decode(connection.outputStream.toString(), "UTF-8")
        val web = FakeWeb { url, connection ->
            val said = if (url.path == "/w/api.php") form(connection).substringAfterLast("action=query") else ""
            when {
                url.host == "en.wikipedia.org" && "list=search" in said -> Reply("""{"query":{"search":[{"ns":0,"title":"Asthma"},{"ns":0,"title":"AC/DC (band)"}]}}""")
                url.host == "en.wikipedia.org" && "titles=Asthma" in said ->
                    Reply("""{"query":{"pages":[{"title":"Asthma","extract":"Asthma is a long-term disease of the airways of the lungs.\n\n\n== Signs ==\nshort\nIt is characterised by wheezing, coughing and shortness of breath.\n== See also ==\nA line that is long enough but comes after the end."}]}}""")
                url.host == "en.wikipedia.org" -> Reply("""{"query":{"pages":[{"title":"AC/DC","extract":"AC/DC may refer to:\nA band"}]}}""")
                url.host == "wsearch.nlm.nih.gov" -> Reply(
                    """<?xml version="1.0"?><nlmSearchResult><list num="1"><document rank="0" url="https://medlineplus.gov/asthma.html"><content name="title">&lt;span class="qt0"&gt;Asthma&lt;/span&gt;</content><content name="FullSummary">&lt;p&gt;Asthma is a chronic disease that affects your &lt;b&gt;airways&lt;/b&gt;.&lt;/p&gt;</content></document></list></nlmSearchResult>""",
                )
                url.path == "/api/search.json" -> Reply("""{"results":[{"title":"Tax your vehicle","link":"/vehicle-tax"},{"title":"Asthma and driving","link":"/asthma-and-driving"}]}""")
                url.path == "/api/content/asthma-and-driving" -> Reply("""{"details":{"body":"<p>You do not need to tell DVLA if you have asthma.</p>"}}""")
                url.path == "/w/api.php" -> Reply("""{"query":{"search":[{"title":"Something else"}]}}""")
                else -> Reply(404)
            }
        }
        runBlocking { library.want("asthma") }
        learn(most = 3, sites = trustedSites(Web(web::open, "test")).toTypedArray())
        val pages = runBlocking { library.pages("", 10) }.associate { it.site to it.url }
        assertEquals(mapOf("Wikipedia" to "https://en.wikipedia.org/wiki/Asthma", "MedlinePlus.gov" to "https://medlineplus.gov/asthma.html", "GOV.UK" to "https://www.gov.uk/asthma-and-driving"), pages)
        assertTrue(web.requests.all { it.getRequestProperty("User-Agent") == "test" })
        assertEquals(listOf("Asthma is a long-term disease of the airways of the lungs.", "It is characterised by wheezing, coughing and shortness of breath."), extractParagraphs("Asthma is a long-term disease of the airways of the lungs.\n== Signs ==\nshort\nIt is characterised by wheezing, coughing and shortness of breath.\n== References ==\nA line that is long enough but comes after the end."))
    }

    @Test fun goesOnToWhatIsOnlyLooselyRelated() {
        val web = FakeWeb { _, connection ->
            val said = URLDecoder.decode(connection.outputStream.toString(), "UTF-8")
            if ("action=parse" in said) Reply("""{"parse":{"title":"Asthma","links":[{"ns":0,"title":"Asthma","exists":true},{"ns":0,"title":"Lung","exists":true},{"ns":0,"title":"ISBN (identifier)","exists":true},{"ns":14,"title":"Category:Airways","exists":true},{"ns":0,"title":"Never written","exists":false},{"ns":0,"title":"Ancient Egypt","exists":true}]}}""")
            else Reply("""{"query":{"search":[{"title":"Bronchitis"},{"title":"Lung"}]}}""")
        }
        val site = trustedSites(Web(web::open, "test")).first()
        assertEquals(listOf("Bronchitis", "Lung", "Ancient Egypt"), runBlocking { site.find("Asthma", near = true) }.map { it.title })
    }

    @Test fun sideSourcesMustBeAboutTheTopic() {
        assertTrue(isAbout("income tax", "Income Tax"))
        assertTrue(isAbout("paris", "Paris"))
        assertTrue(isAbout("asthma", "Asthma and driving"))
        assertFalse(isAbout("income tax", "Tax your vehicle"))
        assertFalse(isAbout("black holes", "Black pudding"))
        assertFalse(isAbout("moon", "Get help with moving abroad"))
    }

    @Test fun standsBesideOfflineWikipedia() = runBlocking {
        library.want("moon")
        learn(most = 1)
        val pack = object : Knowledge {
            override suspend fun lookUp(request: String) = listOf(Passage("Old.", Source("Moon", "Wikipedia, 2024")), Passage("Orbit.", Source("Orbit of the Moon", "Wikipedia, 2024")))
        }
        val none = object : Knowledge {
            override suspend fun lookUp(request: String) = emptyList<Passage>()
        }
        val both = JarvisKnowledge(pack, none, Learned(library) { true }).lookUp("how far is the moon from the earth")
        assertEquals(listOf("Moon", "Orbit of the Moon"), both.map { it.source.title })
        assertTrue("384,400" in both[0].text)
    }
}
