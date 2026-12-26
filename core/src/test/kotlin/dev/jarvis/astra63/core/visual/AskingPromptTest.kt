package dev.jarvis.astra63.core.visual

import dev.jarvis.astra63.core.chat.Exchange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskingPromptTest {
    private fun problems(source: String, showing: String? = null): List<String> {
        val reader = pictureReader(showing)
        source.chunked(5).forEach { reader.add(it) }
        reader.finish()
        assertTrue(source, reader.say.isNotBlank() && reader.picture!!.title.isNotBlank())
        return reader.problems
    }

    @Test fun everyExampleIsUnderstoodWhole() {
        assertTrue(Examples.size >= 30)
        assertEquals(Examples.size, Examples.map { it.request }.distinct().size)
        for (example in Examples) {
            assertEquals(example.request, emptyList<String>(), problems(example.source))
            assertTrue(example.request, readPicture(example.source)!!.frame(moment()).marks.isNotEmpty())
        }
        assertEquals(emptySet<Form>(), Form.entries.toSet() - Examples.flatMap { it.forms }.toSet())
    }

    @Test fun changeExamplesKeepWhatTheyDoNotMention() {
        for (example in ChangeExamples) {
            assertEquals(emptyList<String>(), problems(example.source) + problems(example.changed, example.source))
            val changed = pictureReader(example.source).apply { add(example.changed); finish() }.picture!!
            assertTrue(changed.source, changed.source.lines().size > example.source.lines().size - 1)
            assertEquals(false, drawsTheSame(changed.source, example.source))
        }
    }

    @Test fun aNamedPictureComesStraightFromTheLibrary() {
        for (request in listOf("show me the solar system", "Draw a pendulum", "show me how a pendulum works", "draw me a castle please", "Show me Pythagoras' theorem", "show me how gears work"))
            assertTrue(request, readyPicture(request.asked()) != null)
        for (request in listOf("draw a castle on fire", "show me the solar system in 1800", "draw a red pendulum", "draw it", "show me two pendulums colliding", ""))
            assertNull(request, readyPicture(request.asked()))
    }

    @Test fun picksExamplesThatAreNearTheRequest() {
        for ((request, near) in mapOf(
            "Show me how Jupiter's moons go round it" to "Moon", "Give me a timeline of the Romans" to "timeline", "Compare trains and planes in a table" to "Compare",
            "Draw a flowchart for changing a tyre" to "flowchart", "Make a pie chart of a balanced diet" to "pie", "Chart the highest waterfalls" to "tallest", "Show me the rock cycle" to "cycle",
            "Show me the slope of x cubed" to "slope", "Draw the flag of France" to "flag", "Simulate a swing" to "pendulum", "Draw a chemistry lab" to "",
        )) assertTrue("$request: ${examplesFor(request).map { it.request }}", near in examplesFor(request).last().request)
        assertEquals(3, examplesFor("").distinct().size)
    }

    @Test fun hintsNameTheRightKind() {
        for ((request, hint) in mapOf(
            "Compare trains and planes in a table" to "(Use compare and row.)", "Give me a timeline of the Tudors" to "(Use timeline.)", "Explain how a solar panel powers a house with a diagram" to "(Use link.)",
            "Show me a windmill with turning sails" to "(Use shapes. Make it move with t.)", "Animate a fish swimming across the sea" to "(Use fish and shapes. Make it move with t.)",
            "Chart the five largest countries by area" to "(Use bars.)", "Show me a square with a slider for its size" to "(Use shapes. Give it a slider.)", "Show me the life cycle of a butterfly" to "(Use cycle.)",
            "Draw a flowchart for fixing a broken lamp" to "(Use steps.)", "Draw a robot" to "(Use robot and shapes.)", "Show me how the number of cars has changed since 1950" to "(Use trend.)",
            "Draw a molecule of ethanol" to "(Use space and ball.)", "Show me Mars and its moons in orbit" to "(Use space and ball. Make it move with t.)", "Draw a square inside a cube, in 2D" to "(Use shapes.)",
        )) assertEquals(request, "\n$hint", hint(request))
    }

    @Test fun promptsLeaveRoomForThePicture() {
        val long = "Draw " + "a very long request about many things ".repeat(20)
        val prompts = Examples.map { picturePrompt(1, it.request) } + picturePrompt(1, "Draw that", before = Exchange(1, long, "word ".repeat(900))) +
            picturePrompt(1, "Draw it", notes = "- A fact. ".repeat(200)) + Examples.map { picturePrompt(1, "Make it red", Exchange(1, long, "Here."), it.source) }
        for (prompt in prompts) {
            assertTrue("${prompt.message.take(40)}: ${prompt.tokens()}", prompt.tokens() <= PICTURE_PROMPT_TOKENS)
            assertTrue(prompt.drawing && prompt.history.isNotEmpty() && prompt.system == pictureSystem)
        }
    }

    /** Without an example of what is asked for, a small model makes up its own commands. */
    @Test fun mostPromptsKeepAnExampleOrTwo() {
        val kept = Examples.map { picturePrompt(1, it.request + " today").history.size }
        println("Examples in a prompt: ${kept.average()}")
        assertTrue("${kept.average()}", kept.average() >= 1.5)
    }

    @Test fun aChangeShowsTheModelWhatItMadeBefore() {
        val prompt = picturePrompt(7, "Add Mars", Exchange(3, "Draw the Sun", "Here’s the Sun."), "circle 0, 0, 1 yellow \"Sun\"")
        assertEquals("Draw the Sun" to "circle 0, 0, 1 yellow \"Sun\"", prompt.history.last().let { it.request to it.reply })
        assertTrue(prompt.message.startsWith("Add Mars"))
        val again = prompt.again("I can't.", listOf("“x”: no."))
        assertTrue("“x”: no." in again.message && again.tokens() < PICTURE_PROMPT_TOKENS)
    }

    @Test fun readyMadeThingsBecomeShapes() {
        for (name in listOf("person", "tree", "house", "car", "bus", "train", "bicycle", "boat", "fish", "bird", "cat", "dog", "flower", "cloud", "sun", "moon", "saturn", "mountain", "rocket", "plane", "robot", "apple", "cup", "bulb", "computer")) {
            for (line in listOf("$name 1, 2, 3", "$name 3*t, 0, size blue left \"One\"", "repeat i from 1 to 3: $name 4*i, 0, 2")) {
                val source = "slider size 1 to 5 start 2 \"Size\"\n$line"
                assertEquals("$line: ", emptyList<String>(), pictureReader().apply { add(source); finish() }.problems)
            }
            assertTrue(name in pictureSystem || name == "saturn")
        }
        assertEquals(readyMade("tree 0, 0, 10"), listOf("box 0, 2, 1.1, 4 brown", "circle -1.7, 5.5, 2 green", "circle 1.7, 5.5, 2 green", "circle 0, 7.4, 2.6 green"))
        assertEquals("text 2, -1.2 \"Oak\"", readyMade("tree(x=2, y=0, size=10) \"Oak\"")!!.last())
        for (line in listOf("tree = 5", "Catherine 1, 2", "cat sat on the mat", "say cat 1, 2", "circle 0, 0, 1")) assertNull(line, readyMade(line))
    }
}
