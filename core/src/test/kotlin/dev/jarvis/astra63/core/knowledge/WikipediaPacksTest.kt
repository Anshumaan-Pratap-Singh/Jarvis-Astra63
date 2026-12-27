package dev.jarvis.astra63.core.knowledge

import dev.jarvis.astra63.core.DownloadFailure
import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.PartFailure
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class WikipediaPacksTest {
    @get:Rule val storage = TemporaryFolder()
    private val mini = "wikipedia_en_top_mini_2026-12.zim"
    private val full = "wikipedia_en_top_nopic_2026-12.zim"
    private val catalogue = "https://opds.library.kiwix.org/catalog/v2/entries"
    private val replies = mutableMapOf<String, Reply>()
    private val web = FakeWeb { url, connection ->
        val reply = replies[url.toString().substringBefore('?')] ?: Reply(404)
        val from = connection.getRequestProperty("Range")?.removePrefix("bytes=")?.removeSuffix("-")?.toInt()
        if (from == null || reply.status != 200) reply
        else Reply(206, reply.body.drop(from).toByteArray(), mapOf("Content-Range" to "bytes $from-${reply.body.size - 1}/${reply.body.size}"))
    }
    private val folder by lazy { File(storage.root, "wikipedia") }
    private val packs by lazy { WikipediaPacks(folder, zstd, 0, web::open) }

    /** In the shape of Kiwix's own feed and checksum files. */
    private fun publish(vararg names: String, bytes: ByteArray = tinyPack, sha: String = sha256(bytes), mirrors: List<String> = emptyList()) {
        replies[catalogue] = Reply(names.joinToString("", "<feed>", "</feed>") {
            """<entry><link type="application/x-zim" href="https://download.kiwix.org/zim/wikipedia/$it.meta4" length="1" /></entry>"""
        })
        for (name in names) {
            replies["https://download.kiwix.org/zim/wikipedia/$name"] = Reply(200, bytes)
            replies["https://download.kiwix.org/zim/wikipedia/$name.meta4"] = Reply(
                """<metalink xmlns="urn:ietf:params:xml:ns:metalink"><file name="$name"><size>${bytes.size}</size>
                <hash type="md5">6f06866b61c4a921b57f28cfd4307220</hash><hash type="sha-256">$sha</hash>
                <pieces length="1048576" type="sha-1"><hash>f36815d904d4fd563aaef4ee6ef2600fb1fd70b2</hash></pieces>
                ${mirrors.joinToString("") { """<url location="gb" priority="1">$it</url>""" }}</file></metalink>""",
            )
        }
    }

    private fun install(offer: PackOffer) = runBlocking { packs.install(offer) {} }
    private fun ask(request: String) = runBlocking { OfflineWikipedia(packs).lookUp(request) }

    @Test fun offersTheNewestOfEachWithItsSize() {
        publish("wikipedia_en_top_mini_2026-09.zim", mini, full, "wikipedia_en_top_nopic_2026-09.zim", "wikipedia_en_top_maxi_2026-12.zim")
        val offers = runBlocking { packs.offers() }
        assertEquals(setOf(mini, full), offers.map { it.file.name }.toSet())
        assertTrue(offers.all { it.file.bytes == tinyPack.size.toLong() && it.month == "2026-12" })
        assertEquals(1, offers.count { it.fullArticles })
        assertFalse(folder.exists())
    }

    @Test fun installsAnswersAndRemoves() {
        assertEquals(emptyList<Any>(), ask("What is Mars?"))
        publish(mini)
        val seen = mutableListOf<DownloadProgress>()
        val offer = runBlocking { packs.offers().single().also { packs.install(it) { seen += it } } }
        assertEquals(DownloadProgress.Verifying, seen.last())
        assertEquals(offer, packs.installed())
        assertNull(packs.unfinished())
        assertEquals("Mars", ask("What is Mars?").first().source.title)
        runBlocking { packs.close() }
        assertEquals("Mars", ask("What is Mars?").first().source.title)
        assertEquals(emptyList<Any>(), ask("how are you"))
        assertEquals(emptyList<Any>(), ask("search the web for Mars"))
        // Another instance finds the same pack, even if the index was lost.
        folder.listFiles()!!.single { it.name.endsWith(".titles") }.delete()
        assertEquals("Mars", runBlocking { OfflineWikipedia(WikipediaPacks(folder, zstd, 0, web::open)).lookUp("What is Mars?") }[0].source.title)

        runBlocking { packs.remove() }
        assertNull(packs.installed())
        assertEquals(0, folder.listFiles()!!.size)
        assertEquals(emptyList<Any>(), ask("What is Mars?"))
    }

    @Test fun anInterruptedDownloadResumesInALaterSession() {
        publish(mini)
        val offer = runBlocking { packs.offers().single() }
        val whole = replies.getValue(offer.file.url)
        replies[offer.file.url] = Reply(200, tinyPack.copyOf(10_000))
        assertThrows(DownloadFailure::class.java) { install(offer) }
        val later = WikipediaPacks(folder, zstd, 0, web::open)
        assertEquals(offer, later.unfinished())
        assertEquals(10_000L, later.downloadedBytes(offer))
        assertNull(later.installed())
        replies[offer.file.url] = whole
        runBlocking { later.install(later.unfinished()!!) {} }
        assertNotNull(later.installed())
        assertEquals("bytes=10000-", web.requests.last().getRequestProperty("Range"))
    }

    @Test fun aReplacedPackIsNeverResumedOrTrusted() {
        publish(mini)
        val offer = runBlocking { packs.offers().single() }
        replies[offer.file.url] = Reply(200, tinyPack.copyOf(10_000))
        assertThrows(DownloadFailure::class.java) { install(offer) }
        replies.clear()
        publish("wikipedia_en_top_mini_2027-03.zim")
        assertTrue("replaced" in assertThrows(DownloadFailure::class.java) { install(offer) }.message!!)
        assertNull(packs.unfinished())
        assertEquals(0, folder.listFiles()!!.size)
        install(runBlocking { packs.offers().single() })
        assertEquals("2027-03", packs.installed()!!.month)
    }

    @Test fun aWrongChecksumIsNeverOpened() {
        publish(mini, sha = "0".repeat(64))
        assertThrows(DownloadFailure::class.java) { install(runBlocking { packs.offers().single() }) }
        assertNull(packs.installed())
        assertEquals(emptyList<Any>(), ask("What is Mars?"))
    }

    @Test fun aMatchingChecksumOnAnUnreadablePackIsStillRefused() {
        publish(mini, bytes = ByteArray(5_000) { 7 })
        val failure = assertThrows(DownloadFailure::class.java) { install(runBlocking { packs.offers().single() }) }
        assertTrue("read that Wikipedia pack" in failure.message!!)
        assertNull(packs.installed())
    }

    @Test fun mirrorsAreUsedOnlyWhenTheMainAddressSendsNothing() {
        val good = "https://mirror.example/kiwix/$mini"
        publish(mini, mirrors = listOf("http://insecure.example/$mini", "https://other.example/something-else.zim", good))
        val offer = runBlocking { packs.offers().single() }
        assertEquals(listOf(good), offer.mirrors)
        replies[offer.file.url] = Reply(302, headers = mapOf("Location" to "http://insecure.example/$mini"))
        replies[good] = Reply(200, tinyPack)
        install(offer)
        assertNotNull(packs.installed())
    }

    @Test fun aNewPackReplacesTheOldOne() {
        publish(mini)
        install(runBlocking { packs.offers().single() })
        ask("What is Mars?")
        publish(full, bytes = tinyPack + 0)
        install(runBlocking { packs.offers().single() })
        assertTrue(packs.installed()!!.fullArticles)
        assertEquals(3, folder.listFiles()!!.size)
        assertEquals("Mars", ask("What is Mars?").first().source.title)
    }

    @Test fun onlyKiwixMaySayWhichPackToTrust() {
        publish(mini)
        for (location in listOf("https://evil.example/feed", "http://library.kiwix.org/feed", "https://notkiwix.org/", "https://kiwix.org.evil.example/")) {
            replies[catalogue] = Reply(302, headers = mapOf("Location" to location))
            assertTrue("unexpected address" in assertThrows(DownloadFailure::class.java) { runBlocking { packs.offers() } }.message!!)
        }
        replies["https://library.kiwix.org/feed"] = Reply("https://download.kiwix.org/zim/wikipedia/$mini")
        replies[catalogue] = Reply(302, headers = mapOf("Location" to "https://library.kiwix.org/feed"))
        assertEquals(mini, runBlocking { packs.offers() }.single().file.name)
    }

    @Test fun unusableRepliesFailPlainly() {
        for (reply in listOf(Reply(500), Reply(200, ByteArray(5 * 1024 * 1024)), Reply("<feed></feed>"), Reply(302), Reply(404))) {
            replies[catalogue] = reply
            val message = assertThrows(DownloadFailure::class.java) { runBlocking { packs.offers() } }.message!!
            assertTrue(message, message.endsWith("ry again later.") || message.endsWith("try again."))
        }
        publish(mini)
        replies["https://download.kiwix.org/zim/wikipedia/$mini.meta4"] = Reply("<file name=\"$mini\"><size>12</size></file>")
        assertTrue("checksum" in assertThrows(DownloadFailure::class.java) { runBlocking { packs.offers() } }.message!!)
        val offline = WikipediaPacks(folder, zstd, 0) { throw IOException("secret detail") }
        assertFalse("secret" in assertThrows(DownloadFailure::class.java) { runBlocking { offline.offers() } }.message!!)
    }

    @Test fun aPackDamagedLaterFailsPlainly() {
        publish(mini)
        install(runBlocking { packs.offers().single() })
        val pack = folder.listFiles()!!.single { it.name.endsWith(".zim") }
        pack.writeBytes(ByteArray(tinyPack.size))
        assertTrue("damaged" in assertThrows(PartFailure::class.java) { ask("What is Mars?") }.message!!)
        folder.listFiles()!!.single { it.name == "installed.properties" }.writeText("name=../../etc/passwd\nbytes=1\nsha256=x\nmirrors=")
        assertNull(packs.installed())
    }
}
