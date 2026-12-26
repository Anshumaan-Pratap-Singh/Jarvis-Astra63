package dev.jarvis.astra63.core.knowledge

import dev.jarvis.astra63.core.PartFailure
import java.io.ByteArrayInputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WebPagesTest {
    private class Reply(url: URL, val status: Int, val type: String?, val body: ByteArray, val location: String?) : HttpURLConnection(url) {
        override fun connect() = Unit
        override fun disconnect() = Unit
        override fun usingProxy() = false
        override fun getResponseCode() = status
        override fun getContentType() = type
        override fun getHeaderField(name: String?) = if (name == "Location") location else null
        override fun getInputStream() = ByteArrayInputStream(body)
    }

    private val asked = mutableListOf<String>()
    private fun fetch(address: String, vararg replies: Triple<Int, String?, String>, called: String? = null) = runBlocking {
        val left = replies.toMutableList()
        WebPages { url -> asked += url.toString(); left.removeAt(0).let { (status, type, body) -> Reply(url, status, type, body.toByteArray(), body.takeIf { status in 300..399 }) } }.fetch(address, called)
    }
    private fun failure(address: String, vararg replies: Triple<Int, String?, String>) = runCatching { fetch(address, *replies) }.exceptionOrNull().let { (it as PartFailure).message!! }

    private val filler = "The tide comes in twice a day because the Moon pulls on the sea, and the Earth turns under it. "

    @Test fun keepsTheArticleWithItsShape() {
        val html = """<!DOCTYPE html><html><head><title>Tides | Sea site</title><meta content="Tides &amp; moons" property="og:title"><style>p{}</style></head><body class="menu">
            <nav><a href="/">Home</a></nav><div class="cookie-banner">We use cookies</div><header><h1>Tides &amp; moons</h1></header>
            <article><h1>Tides &amp; moons</h1><p>$filler<b> Twice </b>a day.<br>Then again.</p><h2>Why <b>two</b></h2>
            <ul><li>One <a href="x">near</a><ul><li>deep</li></ul></li><li><p>Two</p></li></ul><ol><li>first</li><li>second</li></ol>
            <blockquote><p>Time and tide</p></blockquote><pre>a  =  1
b &lt; 2</pre><table><tr><th>Sea</th><th>Height</th></tr><tr><td>North|South</td><td><b>3</b> m</td></tr></table>
            <p># not a heading, 3 < 4</p><p hidden>secret words</p><script>if (a < b) alert("<p>no</p>")</script><div class="share">Tweet</div><p>$filler</p><h3>More</h3></article>
            <aside>Buy now</aside><footer>© Sea site</footer></body></html>"""
        val page = fetch("http://www.example.com/tides?x=1#top", Triple(301, null, "/tides/"), Triple(200, "text/html; charset=UTF-8", html))
        assertEquals(listOf("https://www.example.com/tides?x=1", "https://www.example.com/tides/"), asked)
        assertEquals("Tides & moons", page.title)
        assertEquals(
            "${filler.trim()} **Twice** a day.\nThen again.\n\n## Why two\n\n- One near\n  - deep\n- Two\n\n1. first\n2. second\n\n> Time and tide\n\n```\na  =  1\nb < 2\n```\n\n" +
                "| Sea | Height |\n| --- | --- |\n| North\\|South | 3 m |\n\n\\# not a heading, 3 < 4\n\n${filler.trim()}",
            page.text,
        )
    }

    @Test fun findsTheWordsWhenNothingSaysWhereTheyAre() {
        val page = fetch("https://example.com/", Triple(200, "text/html", "<title>Plain</title><div>${filler.repeat(3)}</div><ul><li><a href=a>One page</a></li><li><a href=b>Other page</a></li></ul>"))
        assertEquals("Plain" to filler.repeat(3).trim(), page.title to page.text)
        val scripted = fetch("https://example.com/", Triple(200, "text/html", "<meta name='description' content='What it is about'><div id=root></div>"), called = "Shared name")
        assertEquals("Shared name" to "What it is about", scripted.title to scripted.text)
        assertEquals("caf\u00e9", runBlocking { WebPages { Reply(it, 200, "text/plain; charset=iso-8859-1", byteArrayOf(99, 97, 102, 0xe9.toByte()), null) }.fetch("https://example.com/a.txt") }.text)
    }

    @Test fun survivesBrokenPages() {
        for (html in listOf("<", "<p", "<p>a<", "<table><tr><td>a", "</ul></li></a></table>x", "<!--", "<li>a</li>", "<pre>x", "<b>", "<a href=\"x>y", "&#99999999;")) Readable(html)
        val began = System.nanoTime()
        Readable("<div><a href='x'>y</a>".repeat(60_000))
        assertTrue("${(System.nanoTime() - began) / 1_000_000} ms", System.nanoTime() - began < 5_000_000_000)
    }

    @Test fun saysWhyAPageCouldNotBeSaved() {
        assertTrue("sign in" in failure("https://example.com", Triple(403, null, "")))
        assertTrue("no page" in failure("https://example.com", Triple(404, null, "")))
        assertTrue("PDF" in failure("https://example.com/a", Triple(200, "application/pdf", "%PDF")))
        assertTrue("file" in failure("https://example.com/a", Triple(200, "image/png", "x")))
        for (home in listOf("https://192.168.0.1/", "https://localhost/", "https://router/", "https://10.0.0.1/", "https://user:key@example.com/", "ftp://example.com", "file:///etc/hosts")) assertTrue(home, "isn’t the address" in failure(home))
        asked.clear()
        failure("https://example.com", Triple(302, null, "https://192.168.0.1/admin"))
        assertEquals("Nothing in the house is asked", 1, asked.size)
        assertTrue(failure("https://example.com", *Array(6) { Triple(302, null, "https://example.com/again") }).isNotEmpty())
    }

    @Test fun findsTheAddressInWhatWasShared() {
        assertEquals("https://example.com/a" to "Look at this:", addressIn("Look at this: https://example.com/a."))
        assertEquals("https://en.wikipedia.org/wiki/Set_(card_game)" to "", addressIn("https://en.wikipedia.org/wiki/Set_(card_game)"))
        assertEquals("https://example.com" to "a quote", addressIn("“a quote”\n https://example.com"))
        assertNull(addressIn("no link"))
        assertFalse(addressIn("HTTPS://EXAMPLE.COM/x") == null)
    }
}
