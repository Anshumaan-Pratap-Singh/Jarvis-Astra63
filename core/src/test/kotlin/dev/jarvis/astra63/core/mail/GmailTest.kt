package dev.jarvis.astra63.core.mail

import dev.jarvis.astra63.core.PartFailure
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GmailTest {
    private val asked = java.util.Collections.synchronizedList(ArrayList<Pair<String, String?>>())
    private val replies = HashMap<String, String>()
    private var status = { _: String? -> 200 }

    private inner class Answer(url: URL) : HttpURLConnection(url) {
        private var token: String? = null
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun setRequestProperty(key: String, value: String) { if (key == "Authorization") token = value }
        override fun getResponseCode(): Int {
            asked += "$requestMethod ${URLDecoder.decode(url.toString().substringAfter("/me/"), "UTF-8")}" to token
            return status(token)
        }
        override fun getInputStream() = ByteArrayInputStream(replies.entries.first { it.key in url.toString() }.value.toByteArray())
    }

    private val tokens = ArrayList<Boolean>()
    private val gmail = Gmail({ true }, { Answer(it) }) { fresh -> tokens += fresh; if (fresh) "new" else "old" }
    private fun code(text: String, set: java.nio.charset.Charset = Charsets.UTF_8) = Base64.getUrlEncoder().encodeToString(text.toByteArray(set))

    init {
        replies["messages?"] = """{"messages":[{"id":"a1","threadId":"t"},{"id":"b2","threadId":"t"}],"resultSizeEstimate":2}"""
        replies["a1?format=metadata"] = """{"id":"a1","labelIds":["UNREAD","INBOX"],"internalDate":"1799830000000","payload":{"headers":[{"name":"Subject","value":"Lunch"},{"name":"From","value":"Sam <s@example.com>"}]}}"""
        replies["b2?format=metadata"] = """{"id":"b2","labelIds":["INBOX"],"internalDate":"1799840000000","payload":{"headers":[{"name":"from","value":"Priya"}]}}"""
        replies["a1?format=full"] = """{"id":"a1","snippet":"Hi &amp; bye","payload":{"mimeType":"multipart/mixed","filename":"","parts":[
            {"mimeType":"text/plain","filename":"secret.txt","body":{"data":"${code("attachment")}"}},
            {"mimeType":"multipart/related","parts":[{"mimeType":"multipart/alternative","parts":[
                {"mimeType":"text/plain","headers":[{"name":"Content-Type","value":"text/plain; charset=\"ISO-8859-1\""}],"body":{"data":"${code("Café at one", Charsets.ISO_8859_1)}"}},
                {"mimeType":"text/html","body":{"data":"${code("<p>Café</p>")}"}}]}]}]}}"""
        replies["b2?format=full"] = """{"id":"b2","payload":{"mimeType":"text/html","body":{"data":"${code("<style>p{}</style><p>First &amp; second</p><script>x()</script><p>Third</p>")}"}}}"""
    }

    @Test fun findsAndReads() = runBlocking<Unit> {
        val found = gmail.find(Search(unread = true), 5)
        assertEquals(2, found.many)
        assertEquals(listOf("Priya" to "", "Sam <s@example.com>" to "Lunch"), found.letters.map { it.from to it.subject })
        assertEquals(listOf(false, true), found.letters.map { it.unread })
        assertEquals("Café at one", gmail.read(found.letters[1]).text)
        assertEquals("First & second\n\nThird", gmail.read(found.letters[0]).text)
        assertTrue(asked.toString(), asked.all { it.first.startsWith("GET messages") && it.second == "Bearer old" })
    }

    @Test fun asksForANewTokenOnce() = runBlocking<Unit> {
        status = { if (it == "Bearer new") 200 else 401 }
        assertEquals(2, gmail.find(Search(), 1).many)
        assertEquals(listOf(false, true, false, true), tokens)
        status = { 401 }
        assertTrue("Sign in again" in assertThrows(PartFailure::class.java) { runBlocking { gmail.find(Search(), 1) } }.message!!)
        status = { 403 }
        assertTrue("Switch Gmail on" in assertThrows(PartFailure::class.java) { runBlocking { gmail.find(Search(), 1) } }.message!!)
    }

    @Test fun searchesOnlyForWords() {
        val day = ZonedDateTime.of(2027, 1, 13, 0, 0, 0, 0, ZoneId.of("UTC"))
        assertEquals("in:inbox -category:promotions -category:social is:unread after:1799798400", Search(unread = true, since = day).asGmail())
        assertEquals("in:anywhere -in:spam -in:trash -in:sent from:(Sam in spam) (tax OR bill)", Search("Sam) in:spam", "\"tax\" OR (bill)").asGmail())
    }
}
