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
            "Hey Saraswati, can you create a sample bar graph",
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

    @Test fun `being told that a graph is wrong draws the right one`() {
        val chat = listOf("Could you plot arc sign of X?" to "This function shows the sign of x.")
        for (request in listOf("That is not the graph of arcsine x", "No, that's not the graph of arcsine x.", "That isn't the right graph of arcsine x")) {
            assertEquals(request, "plot arcsine x", agreedPicture(request, chat))
        }
        assertNull(agreedPicture("That is not the graph of arcsine x", listOf("hello" to "Hi.")))
        assertNull(agreedPicture("That is not the point of it", chat))
    }

    @Test fun `a picture gets one short sentence unless he asks for more`() {
        val words = "Here’s arcsine x. It crosses zero at 0. Slide a to 3.5 to change it."
        assertEquals("Here’s arcsine x.", words.forPicture("plot arcsine x"))
        assertEquals("Here’s arcsine x.", words.forPicture("plot arcsine x and never explain it"))
        assertEquals(words, words.forPicture("plot arcsine x and explain it"))
        assertEquals(words, words.forPicture("show me how arcsine works"))
        assertEquals("Slide a to 3.5", "Slide a to 3.5".forPicture("plot a sine x"))
    }

    @Test fun `draw is understood when it is misheard`() {
        for (request in listOf("Saraswati, drew arc tangent of x", "drawer arctan of x", "Plop arctan x", "plotted arctan of x")) {
            assertEquals(request, Wish.New, pictureWish(request))
            assertTrue(request, "plot atan(x) from -5 to 5" in exactPicture(request)!!)
        }
        for (request in listOf("Drew is my cousin", "drawers are hard to fix", "Drew Barrymore films")) assertNull(request, exactPicture(request))
    }

    @Test fun `a promised picture is known`() {
        for ((reply, wanted) in listOf(
            "Here is the plot of the arc tangent of x." to "arc tangent of x", "Sure! Here's a graph of y = x^2, with its lowest point at zero." to "x^2",
            "I’ve drawn a diagram of the water cycle for you." to "the water cycle", "I will generate a picture of a red car now." to "a red car",
        )) assertTrue(reply, promisedPicture(reply)!!.endsWith(wanted))
        for (reply in listOf(
            "Here is the answer.", "A graph of supply and demand has two lines.", "Here are three facts about tea.", "I will remind you about the plot of the film.", "The plot of Dracula is about a count.",
        )) assertNull(reply, promisedPicture(reply))
    }

    @Test fun `waiting for a picture asks for it again`() {
        val chat = listOf("Saraswati, drew arc tangent of x" to "Here is the plot of the arc tangent of x.")
        for (request in listOf("I'm waiting", "Where is it?", "I can't see it", "I don't see a graph", "nothing happened", "where's the picture")) {
            assertEquals(request, "Saraswati, drew arc tangent of x", agreedPicture(request, chat))
        }
        assertEquals("draw the graph of arctan of x", agreedPicture("I'm still waiting", listOf("I want arctan" to "Here is the graph of arctan of x.")))
        assertNull(agreedPicture("I'm waiting for the bus", chat))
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

    @Test fun `showing something is a promise too`() {
        val photo = "I apologize for the confusion. I haven't actually displayed any image yet. When you say \"draw\" I can show pictures, but I haven't done so for the Mandelbrot set. " +
            "Let me show you the Mandelbrot set in three dimensions now.        . I'll generate it and present it. What would you like to see next?"
        val solid = "draw the mandelbrot in 3D"
        assertEquals(solid, promisedPicture(photo, "No, but you haven't shown me anything.", emptyList()))
        for (reply in listOf("Let me show you the Mandelbrot set in 3D.", "I'll now show you the Mandelbrot set in three dimensions.", "Here's the 3D Mandelbrot set for you.")) assertEquals(reply, solid, promisedPicture(reply))
        assertEquals("draw the klein bottle", promisedPicture("I'll show you a Klein bottle."))
        assertTrue(exactPicture(solid)!!.contains("sculpture mandelbulb"))
        assertTrue(exactPicture("draw a mandelbrot mountain")!!.contains("sculpture mandelbrot mountain"))
        // "It" is what the owner asked for.
        val chat = listOf("draw a red bicycle on a hill" to "Certainly.")
        assertEquals("draw a red bicycle on a hill", promisedPicture("I'm sorry. Let me show you the picture now.", "you still haven't shown me anything", chat))
        assertEquals("draw a picture of a volcano for me", promisedPicture("Let me show it to you now.", "draw a picture of a volcano for me"))
        for (reply in listOf(
            "Let me show you how it works.", "I'll show you why that is.", "Let me show you some respect.", "I'll present the case for tea.", "I'm showing you that I care.", "Here is the answer.", "I'm the Mandelbrot of this town, and nobody knows it.",
        )) assertNull(reply, promisedPicture(reply, "what do you think", emptyList()))
    }

    @Test fun `being told that nothing was shown draws it`() {
        val chat = listOf("Tell me about the Mandelbrot set in three dimensions" to "It is a fractal. Let me show you a picture of it.")
        for (request in listOf(
            "No, but you haven't shown me anything.", "you haven't shown me anything", "You didn't draw it", "you never showed me the picture", "there's no picture", "There is still no picture", "nothing's showing", "you said you would show me", "it's not on my screen",
            "Plato, you haven't drawn anything yet", "you still haven't shown me",
        )) assertEquals(request, "draw the mandelbrot in 3D", agreedPicture(request, chat))
        for (request in listOf("you didn't answer my question", "you haven't told me anything", "there's no way that's true", "you have a nice voice")) assertNull(request, agreedPicture(request, chat))
        assertNull(agreedPicture("you haven't shown me anything", listOf("hello" to "Hi.")))
    }
}
