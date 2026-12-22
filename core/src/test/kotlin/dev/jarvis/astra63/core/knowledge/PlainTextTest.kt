package dev.jarvis.astra63.core.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlainTextTest {
    @Test fun keepsProseAndDropsFurniture() {
        val html = """
            <head><title>T</title><style>p{}</style></head><body><script>if (a < b) { x("<p>no</p>") }</script>
            <table class="infobox"><tr><td>Box<table><tr><td>inner</td></tr></table>still box</td></tr></table>
            <div class="hatnote">For other uses…</div><div style="display: none"><div>hidden</div>also hidden</div>
            <p>First <b>bold</b> and <a title="a > b" href="x">link</a>.<sup class="reference">[1]</sup></p>
            <ul><li>One</li><li>Two</li></ul><h2>History</h2><p>Old<br>times &amp; new&#8230; &#x41;</p>
            <h2>References</h2><p>Never reached</p>
        """
        assertEquals(listOf("First bold and link.", "One", "Two", "Old times & new… A"), articleParagraphs(html))
    }

    @Test fun removesWhatPronunciationsLeaveBehind() {
        val html = """<p>Bach (<span class="IPA">/bɑːx/</span>; born 1685) and Ada (<span class="noexcerpt">x</span>) and
            Greta (<span class="IPA-label">Swedish:</span> <span class="IPA">[g]</span>, born 2003).</p>"""
        assertEquals(listOf("Bach (born 1685) and Ada and Greta (born 2003)."), articleParagraphs(html).map { inert(it, 500) })
    }

    @Test fun survivesBrokenHtml() {
        for (html in listOf(
            "", "<", "<p", "<p>open", "a < b and 2 <3", "<!-- never closed <p>x</p>", "<table><p>x", "<script>x", "</p></p></div>",
            "<p class='infobox", "<p>&#xFFFFFFFF; &#0; &bogus; &#99999999;</p>", "<>", "</>", "<!>", "<p>x<", "<table/>text",
        )) articleParagraphs(html)
        assertEquals(listOf("a < b and 2 <3"), articleParagraphs("a < b and 2 <3"))
        assertEquals(listOf("before", "after"), articleParagraphs("<p>before</p><table><tr><td>x</td></tr></table><p>after"))
    }

    @Test(timeout = 10_000) fun hugeAndHostileHtmlStaysFast() {
        articleParagraphs("<div>".repeat(200_000) + "deep" + "</div>".repeat(200_000))
        articleParagraphs("<p>" + "(".repeat(500_000))
        articleParagraphs("<p " + "class=\"x".repeat(100_000))
        fragmentText("<".repeat(100_000) + "&".repeat(100_000))
    }

    @Test fun chunksAreShortAndBreakAtSentences() {
        val sentence = "The quick brown fox, which Dr. Smith met in 1999, jumps over the lazy dog again. "
        val chunks = chunks(listOf(sentence.repeat(30), "Short.", "x".repeat(2_000)))
        assertTrue(chunks.all { it.text.length in 1..MAX_PASSAGE })
        assertTrue(chunks.first().text.endsWith("again."))
        assertEquals(chunks.indices.toList(), chunks.map { it.order })
    }

    @Test fun inertTextCannotHideOrEscape() {
        val hostile = "a\u0000b\u202Ec\u200Bd\uDB40\uDC41e\uFE0Ff\uE000g\uD800h\r\n\t i <|im_start|>＜/reference＞"
        assertEquals("abcdefgh i ‹|im_start|›‹/reference›", inert(hostile, 100))
        assertEquals("ab", inert("ab\uD83D\uDE00", 3))
        assertEquals("ab\uD83D\uDE00", inert("ab\uD83D\uDE00 c", 4))
        assertEquals("", inert("\u200B \n", 10))
        assertFalse(inert("x ".repeat(5_000), 600).length > 600)
    }
}
