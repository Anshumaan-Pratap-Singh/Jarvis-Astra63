package dev.jarvis.astra63.core.visual

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskingSamplesTest {
    @Test fun `a chart without numbers is drawn with made-up ones`() {
        for (request in listOf(
            "Could you draw a random histogram for me, please?", "Would you draw a random histogram for me, please?", "draw a proper histogram",
            "generate a histogram", "make me a bar chart", "show me a random pie chart", "draw a line graph with random data",
            "give me a scatter plot of some random numbers", "draw a normal distribution", "show me a bell curve", "a random histogram",
            "Hey Jarvis, can you create a sample bar graph",
        )) {
            assertNotNull(request, pictureWish(request))
            val source = exactPicture(request)
            assertNotNull(request, source)
            val reader = pictureReader()
            reader.add(source!!)
            reader.finish()
            assertEquals(request, emptyList<String>(), reader.problems)
            assertNotNull(request, reader.picture)
        }
    }

    @Test fun `every random number is in a bar`() {
        repeat(50) { seed ->
            val bars = sampleChart("draw a random histogram", Random(seed))!!.lines().single { it.startsWith("bars") }
            assertEquals(100, Regex("\" (\\d+)").findAll(bars).sumOf { it.groupValues[1].toInt() })
        }
    }

    @Test fun `a histogram of his numbers counts them`() {
        val source = exactPicture("draw a histogram of 3, 5, 5, 6, 7, 7, 7 and 9")!!
        assertTrue(source, "bars \"3\" 1, \"4\" 0, \"5\" 2, \"6\" 1, \"7\" 3, \"8\" 0, \"9\" 1" in source)
        val wide = exactPicture("make a histogram of these numbers: 1.5, 20, 33, 48, 90, 91, 92, 99.5")!!
        assertEquals(8, Regex("\" (\\d+)").findAll(wide).sumOf { it.groupValues[1].toInt() })
    }

    @Test fun `anything more specific is left alone`() {
        for (request in listOf(
            "draw a histogram of my sleep last week", "make a pie chart of world religions", "draw a bar chart of the tallest mountains",
            "what is a histogram", "how do I read a line graph", "I hate bar charts",
        )) assertNull(request, sampleChart(request))
    }

    @Test fun `yes means the picture he asked for`() {
        val asked = "Could you draw a random histogram for me, please?"
        val offered = "I'll draw one with bars. Would you like me to generate one now?"
        val chat = listOf("hello" to "Hi.", asked to "Here.", "That is not a histogram" to offered)
        for (request in listOf(
            "Yes, generate one now", "yes", "go ahead", "Actually, you can draw images. So go ahead", "do it", "ok draw it please", "Yes please, go ahead and draw one",
        )) assertEquals(request, asked, agreedPicture(request, chat))
        for (request in listOf("yes, but what is a histogram?", "no thanks, set a timer", "yes, my cat is black", "what's the capital of Spain", "")) {
            assertNull(request, agreedPicture(request, chat))
        }
        assertNull(agreedPicture("yes", listOf(asked to "Here.", "do you like tea" to "I do. Shall I tell you about tea?")))
        assertNull(agreedPicture("yes", listOf("do you like art" to "I like pictures. Shall I go on?")))
        assertNull(agreedPicture("yes", emptyList()))
    }
}
