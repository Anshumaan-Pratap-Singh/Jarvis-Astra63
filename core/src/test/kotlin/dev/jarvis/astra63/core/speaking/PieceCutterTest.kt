package dev.jarvis.astra63.core.speaking

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/** The next piece with something to say: one that nothing is gained by waiting for, or in a [hurry] the best that is here. */
private fun PieceCutter.next(hurry: Boolean): Piece? {
    while (true) {
        val cut = best()?.takeIf { hurry || it.rests } ?: return null
        take(cut).let { if (it.text.isNotEmpty()) return it }
    }
}

/** Every piece that is ready after each chunk, as when the voice always has plenty left to say. */
private fun Flow<String>.sentences(): Flow<String> = flow {
    val cutter = PieceCutter()
    collect { chunk ->
        cutter.add(chunk)
        while (true) emit((cutter.next(hurry = false) ?: break).text)
    }
    cutter.finish()?.let { emit(it.text) }
}

class PieceCutterTest {
    /** What the voice would say first if it is silent while [text] arrives one word at a time. */
    private fun hurried(text: String): List<String> {
        val cutter = PieceCutter()
        val said = mutableListOf<String>()
        for (word in text.split(" ")) {
            cutter.add("$word ")
            while (true) said += (cutter.next(hurry = true) ?: break).text
        }
        cutter.finish()?.let { said += it.text }
        return said
    }

    @Test fun aHurryStartsAfterAFewWordsButNeverInAnAwkwardPlace() {
        assertEquals(listOf("The capital of France", "is Paris."), hurried("The capital of France is Paris.").let { listOf(it.first(), it.drop(1).joinToString(" ")) })
        for (text in listOf(
            "The Moon is about 384,000 kilometres away from the Earth.",
            "You should ask Dr. Patel about the results on Monday.",
            "It was built in the 1930s by a team of engineers.",
        )) {
            val pieces = hurried(text)
            assertEquals(text, pieces.joinToString(" "))
            for (piece in pieces.dropLast(1)) {
                val last = piece.substringAfterLast(' ').lowercase()
                assertTrue(piece, last !in setOf("the", "a", "of", "about", "in", "by", "dr.", "is", "was") && last.none(Char::isDigit))
            }
        }
    }

    @Test fun aHurryPrefersACommaThenAJoiningWord() {
        fun first(text: String) = PieceCutter().apply { add(text) }.next(hurry = true)?.text
        assertEquals("Yes it does,", first("Yes it does, although the effect is quite sm"))
        assertEquals("Plants make their own food", first("Plants make their own food from sunl ight wat"))
        assertEquals(null, first("Plants make"))
        assertEquals("a whole sentence still comes first", "It rained.", first("It rained. Then the sun came out and"))
    }

    @Test fun piecesCoverTheWholeReplyInOrder() {
        val text = "**Tea** is a drink, and it comes from China. Try `this`:\n```\nx = 1\n```\nIt works well."
        for (hurry in listOf(true, false)) {
            val cutter = PieceCutter()
            val pieces = mutableListOf<Piece>()
            for (letter in text) {
                cutter.add(letter.toString())
                while (true) pieces += cutter.next(hurry) ?: break
            }
            cutter.finish()?.let { pieces += it }
            for (piece in pieces) assertEquals(piece.raw, text.substring(piece.from, piece.from + piece.raw.length))
            assertEquals("It works well.", pieces.takeLastWhile { "x = 1" !in it.raw && "```" !in it.raw }.joinToString(" ") { it.text })
        }
    }

    private fun cut(vararg chunks: String): List<String> = runBlocking { chunks.asList().asFlow().sentences().toList() }

    private fun cuts(text: String, vararg expected: String) {
        assertEquals(expected.asList(), cut(text))
        assertEquals("one character at a time", expected.asList(), cut(*text.map(Char::toString).toTypedArray()))
    }

    /** What has been spoken by the time that [received] has arrived. */
    private fun spokenAfter(received: String): List<String> = runBlocking {
        val spoken = mutableListOf<String>()
        var before = emptyList<String>()
        flow { received.forEach { emit(it.toString()) }; before = spoken.toList() }.sentences().collect { spoken += it }
        before
    }

    @Test fun splitsAtTheEndOfEachSentence() =
        cuts("Hello there. How are you? I'm well! Good…", "Hello there.", "How are you?", "I'm well!", "Good…")

    @Test fun speaksAsSoonAsTheNextSentenceBegins() {
        assertEquals(emptyList<String>(), spokenAfter("It is raining. "))
        assertEquals(listOf("It is raining."), spokenAfter("It is raining. T"))
        assertEquals(listOf("It is raining."), spokenAfter("It is raining.\n"))
        assertEquals(listOf("Here is the list:"), spokenAfter("Here is the list:\n"))
    }

    @Test fun shortFormsDoNotEndASentence() {
        cuts("Dr. Patel met Mrs. Jones on Baker St. London. They spoke.", "Dr. Patel met Mrs. Jones on Baker St. London.", "They spoke.")
        cuts("Take fruit, e.g. Apples. Eat it.", "Take fruit, for example Apples.", "Eat it.")
        cuts("J. R. R. Tolkien wrote it. Read it.", "J. R. R. Tolkien wrote it.", "Read it.")
        cuts("The U.K. Government agreed. It voted.", "The U.K. Government agreed.", "It voted.")
        cuts("See No. 10 first. Then go.", "See No. 10 first.", "Then go.")
        cuts("The answer is no. Then why ask?", "The answer is no.", "Then why ask?")
        cuts("Bring pens, paper, etc. and arrive early. Bye.", "Bring pens, paper, etc. and arrive early.", "Bye.")
    }

    @Test fun decimalsAndTimesStayWhole() {
        cuts("It is 3.5 km away. Walk.", "It is 3.5 km away.", "Walk.")
        cuts("Meet at 10 a.m. on Friday. Bring a coat.", "Meet at 10 a.m. on Friday.", "Bring a coat.")
        cuts("It shuts at 5 p.m. Bring cash.", "It shuts at 5 p.m.", "Bring cash.")
        cuts("Pi is 3.14159. Use version 2.0. Now.", "Pi is 3.14159.", "Use version 2.0.", "Now.")
        cuts("It costs £1,000.50 today. Buy it.", "It costs £1,000.50 today.", "Buy it.")
    }

    @Test fun quotesAndBracketsStayWithTheirSentence() {
        cuts("He said \"Stop.\" Then he left.", "He said \"Stop.\"", "Then he left.")
        cuts("“Why?” she asked. Nobody knew.", "“Why?” she asked.", "Nobody knew.")
        cuts("(It was late.) We slept.", "(It was late.)", "We slept.")
        cuts("Wait... what? Oh?! Right.", "Wait... what?", "Oh?!", "Right.")
    }

    @Test fun listsAndHeadingsAreSpokenLineByLine() {
        cuts("## Plan\n1. Boil water\n2. **Add** tea.\n\nDone.", "Plan.", "1, Boil water.", "2, Add tea.", "Done.")
        cuts("You need:\n- milk\n- eggs\n", "You need:", "milk.", "eggs.")
    }

    @Test fun wrappedLinesStayTogether() =
        cuts("The train leaves at nine\nfrom platform two. Hurry.", "The train leaves at nine from platform two.", "Hurry.")

    @Test fun boldSentencesAndLinksAreCleaned() {
        cuts("**Yes.** It is [the. Best guide](https://example.com/a.b). Read it.", "Yes.", "It is the. Best guide.", "Read it.")
        cuts("Great! 😀 Let me help. 👍", "Great!", "Let me help.")
    }

    @Test fun codeIsSkippedEvenWhenFencesAreSplit() {
        cuts("Try this:\n```python\nprint('Hi. There.')\nx = 1\n```\nThen stop.", "Try this:", "The code is on your screen.", "Then stop.")
        cuts("```\nnever closed. Really.", "The code is on your screen.")
    }

    @Test fun aLongClauseIsSplitAtAPause() {
        val opening = "When the storm finally passed over the hills and the river began to fall back to its usual level,"
        assertTrue(opening.length > 80)
        assertEquals(listOf(opening), spokenAfter("$opening p"))
        assertEquals(emptyList<String>(), spokenAfter("After lunch, which was long, w"))
    }

    @Test fun textWithoutAnyPauseIsStillSpoken() {
        val words = List(120) { "word$it" }
        val spoken = cut(*words.map { "$it " }.toTypedArray())
        assertTrue(spoken.size > 2)
        assertTrue(spoken.all { it.length <= 241 })
        assertEquals(words.joinToString(" "), spoken.joinToString(" "))
    }

    @Test fun theUnfinishedTailIsSpoken() {
        cuts("First. And then the", "First.", "And then the")
        cuts("42", "42")
        cuts("42.", "42.")
    }

    @Test fun silenceProducesNothing() {
        cuts("")
        cuts(" \n\n ")
        cuts("👍")
        cuts("---\n***\n")
    }

    @Test fun anUnclosedBracketDoesNotHoldBackTheReply() {
        val spoken = cut(*("Press [ to begin. " + "Then keep going until you are finished. ".repeat(20)).chunked(3).toTypedArray())
        assertTrue(spoken.size > 5)
    }

    @Test fun chunkingNeverLosesOrRepeatsWords() {
        val reply = "Dr. Lee said **no**, i.e. \"Not at 10.30 a.m.\" Why? See [this page. Now](https://a.b/c.d), or call.\n" +
            "1. Eggs\n2. Milk, bread and butter from the shop on the corner of the very long street, which shuts early.\n" +
            "```\ncode. Here.\n```\nThat's it… I think 😀. Bye"
        val whole = cut(reply).joinToString(" ")
        val random = Random(63)
        repeat(300) {
            val chunks = buildList {
                var rest = reply
                while (rest.isNotEmpty()) { val n = random.nextInt(1, 9).coerceAtMost(rest.length); add(rest.take(n)); rest = rest.drop(n) }
            }
            assertEquals(whole, cut(*chunks.toTypedArray()).joinToString(" "))
        }
    }

    @Test fun `other languages end their sentences too`() {
        assertEquals(listOf("आज मौसम अच्छा है।", "कल बारिश होगी।"), cut("आज मौसम अच्छा है। ", "कल बारिश होगी।"))
        assertEquals(listOf("今日は晴れです。", "明日は雨です。"), cut("今日は晴れです。明日は雨です。"))
    }

    @Test fun `a short sentence is said with the next one when that is here`() {
        fun all(vararg chunks: String) = PieceCutter(joins = true).run { chunks.flatMap { add(it); generateSequence { next(hurry = false) } } + listOfNotNull(finish()) }.map { it.text }
        assertEquals(listOf("Hello there! How can I help you today?", "I know a lot about the history of tea."), all("Hello there! How can I help you today? I know a lot about the history of tea."))
        assertEquals(listOf("Hello there!", "How can I help?"), all("Hello there! How", " can I help?"))
    }

    @Test fun `a sentence that takes too long to make is broken in a good place`() {
        fun first(text: String, room: Int) = PieceCutter().run { add(text); take(checkNotNull(best(room))).text }
        val text = "Sunlight is scattered by the air, and blue light is scattered far more than red because its waves are shorter. So it"
        assertEquals(text.dropLast(6), first(text, 200))
        assertEquals("Sunlight is scattered by the air,", first(text, 60))
        assertEquals("before a joining word", "He came home", first("He came home so very late in the evening. Then", 20))
        assertEquals("not after a small word", "The heart pushes the blood", first("The heart pushes the blood through the body. It", 30))
        assertEquals("nothing is that short", "Sunlight is scattered", first(text, 5))
        assertEquals("the last word isn't left alone", "He came home late.", first("He came home late. Then", 12))
    }

    @Test fun `a comma is worth more than the end of what is here`() {
        val cut = PieceCutter().apply { add("Yes it does, although the effect is quite sm") }.best(60)!!
        assertEquals(Break.Clause, cut.at)
        assertEquals("the sentence may still end soon", false, cut.rests)
    }

    @Test fun `the last words of a sentence aren't left alone`() {
        val cutter = PieceCutter().apply { add("I start speaking after the first few words, and carry on while the rest is ") }
        assertEquals("I start speaking after the first few words,", cutter.take(checkNotNull(cutter.best(100))).text)
        cutter.add("written.")
        assertEquals("and carry on while the rest is written.", checkNotNull(cutter.finish()).text)
    }

    @Test fun `a piece that another cutter took is taken again`() {
        val text = "Hello there! How can I help? Try this:\n```\nx\n```\nGood luck."
        val other = PieceCutter(joins = true).apply { add(text) }
        val pieces = generateSequence { other.best()?.let(other::take) }.toList() + listOfNotNull(other.finish())
        val cutter = PieceCutter(joins = true).apply { add(text.take(7)) }
        assertTrue(cutter.awaits(pieces.first()) && !cutter.take(pieces.first()))
        cutter.add(text.drop(7))
        assertTrue(pieces.all(cutter::take))
        assertEquals(null, cutter.finish())
        assertTrue("another reply", PieceCutter().apply { add("Good morning to you.") }.run { !take(pieces.first()) && !awaits(pieces.first()) })
    }
}
