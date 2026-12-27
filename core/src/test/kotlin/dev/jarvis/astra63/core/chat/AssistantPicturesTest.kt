package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.Knowledge
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Passage
import dev.jarvis.astra63.core.Source
import dev.jarvis.astra63.core.Voice
import dev.jarvis.astra63.core.films.Drawn
import dev.jarvis.astra63.core.films.Filmer
import dev.jarvis.astra63.core.films.NO_SUCH_FILM
import dev.jarvis.astra63.core.films.Script
import dev.jarvis.astra63.core.films.WHAT_TO_FILM
import dev.jarvis.astra63.core.images.DECENT
import dev.jarvis.astra63.core.images.Painter
import dev.jarvis.astra63.core.images.WHAT_TO_SHOW
import dev.jarvis.astra63.core.looks.Looks
import dev.jarvis.astra63.core.visual.Paintings
import dev.jarvis.astra63.core.visual.Pixels
import dev.jarvis.astra63.core.visual.drawnIn
import dev.jarvis.astra63.core.visual.film
import dev.jarvis.astra63.core.visual.filmIn
import dev.jarvis.astra63.core.visual.filmedFrom
import dev.jarvis.astra63.core.visual.paintedFrom
import dev.jarvis.astra63.core.visual.painting
import dev.jarvis.astra63.core.visual.spokenIn
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DRAGON = "say Here is a dragon.\ntitle A dragon\ncircle 0, 0, 2 red\n"
private const val SHOWING = "title A dragon\ncircle 0, 0, 2 red \"Head\"\nbox 0, -4, 2, 3 red"

/** Answers each prompt with the next script. A failing or endless script is a function. */
private class ScriptedBrain(vararg val replies: suspend (suspend (String) -> Unit) -> Unit) : Brain {
    val prompts = CopyOnWriteArrayList<Prompt>()
    override suspend fun awaitReady() = Unit
    override suspend fun prepare(system: String, history: List<Exchange>) = Unit
    override fun reply(prompt: Prompt): Flow<String> = flow { prompts += prompt; replies[prompts.size - 1] { emit(it) } }
}

private fun says(text: String): suspend (suspend (String) -> Unit) -> Unit = { emit -> text.chunked(4).forEach { emit(it) } }

class AssistantPicturesTest {
    private val progress = CopyOnWriteArrayList<Progress>()
    private val spoken = CopyOnWriteArrayList<String>()
    private val voice = object : Voice {
        override suspend fun speak(text: Flow<String>, onSpoken: (Int) -> Unit, who: String?) = text.collect { spoken += it }
        override suspend fun tone() = Unit
    }
    private val quick = Limits(commandMs = 500, lookUpMs = 500, recallMs = 500, loadMs = 500, firstWordMs = 500, betweenWordsMs = 500, replyMs = 2_000, slowMs = 5_000, speechPerCharacterMs = 0)

    private fun ask(brain: Brain, request: String, showing: String? = null, history: List<Exchange> = emptyList(), knowledge: Knowledge? = null, limits: Limits = quick, being: String? = null, looks: Looks? = null) = runBlocking {
        Assistant(brain, voice, knowledge = knowledge, looks = looks, today = { "Tuesday" }, name = { if (looks == null) "Saraswati" else "Plato" }, limits = limits).answer(7, request, history, true, showing, being = being) { progress += it }
    }.also { outcome ->
        assertEquals(listOf(outcome), progress.filterIsInstance<Progress.Finished>().map { it.outcome })
        assertTrue(outcome.text.isNotBlank())
        // Everything on the screen is said once, and nothing else is.
        if (outcome !is Outcome.Cancelled) assertEquals(outcome.text, spoken.joinToString(""))
    }

    private val drawings get() = progress.filterIsInstance<Progress.Drawing>().map { it.picture }

    private val forms get() = progress.filterIsInstance<Progress.Forming>().map { it.form?.name }

    @Test fun drawsWhileTheModelWritesAndSpeaksOnlyItsWords() {
        val brain = ScriptedBrain(says(DRAGON))
        val outcome = ask(brain, "Draw a gremlin") as Outcome.Answered
        assertEquals("Here is a dragon.", outcome.text)
        assertTrue("circle 0, 0, 2 red" in outcome.picture!!)
        assertTrue(spoken.size > 2)
        assertTrue(progress.indexOfFirst { it is Progress.Drawing } < progress.indexOfFirst { it is Progress.Finished })
        val prompt = brain.prompts.single()
        assertTrue(prompt.drawing && prompt.message == "Draw a gremlin\n(Use shapes.)" && prompt.history.all { it.id == 0L })
    }

    @Test fun goingAheadDrawsWhatWasAskedFor() {
        val offered = listOf(Exchange(1, "Draw a random histogram", "I can’t draw images, but I can describe one. Shall I generate it?"))
        val drawn = ask(ScriptedBrain(), "Actually, you can draw images. So go ahead", history = offered) as Outcome.Answered
        assertTrue("bars " in drawn.picture!!)
        progress.clear(); spoken.clear()
        val numbers = listOf(Exchange(1, "How tall are they?", "Ann is 150 cm, Bob is 160 cm and Cy is 170 cm."))
        val brain = ScriptedBrain(says("say Here are their heights.\ntitle Heights\nbars \"Ann\" 150, \"Bob\" 160, \"Cy\" 170\n"))
        ask(brain, "Make me a bar chart", history = numbers)
        assertEquals(1, brain.prompts.size)
    }

    @Test fun aPictureThatWasPromisedInWordsIsDrawn() {
        val exact = ask(ScriptedBrain(says("Here is the plot of the arc tangent of x.")), "What does it do near zero, arc tangent I mean") as Outcome.Answered
        assertEquals("Here is the plot of the arc tangent of x.", exact.text)
        assertTrue("plot atan(x)" in exact.picture!!)
        progress.clear(); spoken.clear()
        val brain = ScriptedBrain(says("Sure. Here is a picture of a dragon."), says(DRAGON))
        val drawn = ask(brain, "I love dragons") as Outcome.Answered
        assertTrue("circle 0, 0, 2 red" in drawn.picture!!)
        assertEquals("Sure. Here is a picture of a dragon.", drawn.text)
        assertEquals(2, brain.prompts.size)
    }

    @Test fun turnsIntoWhatIsAskedForAndBack() {
        val none = ScriptedBrain()
        fun turned(request: String, being: String? = null): Pair<String, List<String?>> {
            progress.clear(); spoken.clear()
            val said = ask(none, request, being = being, looks = Looks()).text
            assertTrue("$request: $said", drawings.isEmpty())
            return said to forms
        }
        assertEquals("Here I am as a dragon." to listOf("a dragon"), turned("Turn into a dragon"))
        assertEquals("Here I am as a blue dragon." to listOf("a blue dragon"), turned("Can you turn into a big blue dragon?"))
        assertEquals("Here I am as a red dragon." to listOf("a red dragon"), turned("Make it red", being = "a blue dragon"))
        assertEquals("Here I am as a cube." to listOf("a cube"), turned("Now turn yourself into a cube"))
        assertEquals("Here I am as a wolf." to listOf("a wolf"), turned("become a wolf"))
        assertEquals("I haven’t got a jackal in me yet, so here’s a fox, the nearest I can do." to listOf("a fox"), turned("become a jackal"))
        assertEquals("Here I am as a lotus flower." to listOf("a lotus flower"), turned("Could you morph into a lotus flower"))
        assertEquals("Here’s a cat, made of me." to listOf("a cat"), turned("Draw me a cat"))
        assertEquals("Here I am as a dragon." to listOf("a dragon"), turned("look like a dragon"))
        for (back in listOf("Turn back into yourself", "Go back to normal", "Change back")) assertEquals("Here I am again." to listOf(null), turned(back, being = "a dragon"))
        assertEquals("I’m right here." to emptyList<String>(), turned("Turn back into yourself"))
        // A costume is no shape, and his face has to be there to be seen in it.
        assertEquals("Now I look like a pirate." to listOf(null), turned("Turn into a pirate", being = "a dragon"))
        assertEquals("Like this." to listOf(null), turned("Blink", being = "a dragon"))
        assertTrue(none.prompts.isEmpty())
    }

    private fun reading(text: String, title: String = "Zorble") = object : Knowledge {
        override suspend fun lookUp(request: String) = if (request.startsWith("What is")) listOf(Passage(text, Source(title, "Wikipedia"))) else emptyList()
    }

    @Test fun looksUpWhatHeHasNoModelOf() {
        val brain = ScriptedBrain(says("say A zorble.\nspace\nball 0, 0, 1, 0.4 orange\nblock 0, 0, 0, 0.5, 0.4, 1.4 green\n"))
        val outcome = ask(brain, "Turn into a zorble", looks = Looks(), knowledge = reading("A zorble has a green trunk and an orange crown.")) as Outcome.Answered
        assertEquals("Give me a moment to look up what a zorble looks like. I built this from what I read, so it’s only roughly right.", outcome.text)
        assertEquals("Zorble", outcome.sources.single().title)
        assertTrue("a green trunk" in brain.prompts.single().message)
        assertEquals(listOf("a zorble"), forms)
        assertTrue(progress.filterIsInstance<Progress.Forming>().single().form!!.cloud(2_000).size in 1_900..2_000)
        progress.clear(); spoken.clear()
        val lost = ask(ScriptedBrain(says("sorry"), says("sorry"), says("It is a sea creature.")), "Turn into a zorble", looks = Looks(), knowledge = reading("A zorble is round."))
        assertTrue(lost.text, lost.text.endsWith("I can’t build that one. Try something else."))
        assertTrue(forms.isEmpty())
    }

    @Test fun takesTheNearestThingThatHeReadAbout() {
        val outcome = ask(ScriptedBrain(), "Turn into a zorble", looks = Looks(), knowledge = reading("The zorble (Zorbus magnus), also called hill cat, is a species of large, flightless owl of the family Zorbidae, native to Peru."))
        assertEquals("Give me a moment to look up what a zorble looks like. A zorble is a kind of owl, so here’s an owl. I have no model of the exact one.", outcome.text)
        assertEquals(listOf("an owl"), forms)
    }

    @Test fun neverMakesUpWhatHeCouldNotFind() {
        for (knowledge in listOf(null, reading("Henry VII became king in 1485.", "Henry VII"))) {
            progress.clear(); spoken.clear()
            val outcome = ask(ScriptedBrain(), "Turn into a zorble", looks = Looks(), knowledge = knowledge)
            assertTrue(outcome.text, "I couldn’t find anything about it, so I won’t make it up." in outcome.text)
            assertTrue(forms.isEmpty())
        }
    }

    @Test fun neverSaysWhoHeIsUnasked() {
        val brain = ScriptedBrain(says("I'm Plato! Your private assistant. It is Paris."), says("I'm Plato, your private assistant."))
        assertEquals("It is Paris.", ask(brain, "What is the capital of France?", looks = Looks()).text)
        progress.clear(); spoken.clear()
        assertEquals("I’m here. What can I do for you?", ask(brain, "Good to see you", history = listOf(Exchange(1, "Hello", "I'm Plato, your private assistant. Hello.")), looks = Looks()).text)
        assertEquals("Hello.", brain.prompts.last().history.single().reply)
    }

    @Test fun blinksAsOftenAsItIsTold() {
        fun moves(request: String, history: List<Exchange> = emptyList()): Int {
            progress.clear(); spoken.clear()
            ask(ScriptedBrain(), request, history = history, looks = Looks())
            return progress.filterIsInstance<Progress.Moving>().sumOf { it.moves.size }
        }
        assertEquals(10, moves("Blink 10 times"))
        assertEquals(10, moves("Hey Plato, can you blink ten times in a row?"))
        assertEquals(10, moves("Do it again", listOf(Exchange(1, "Blink 10 times", "Ten blinks, coming up."))))
    }

    @Test fun changesItsLookOnlyWhenItReallyDoes() {
        val looks = Looks()
        assertEquals("I’m purple now.", ask(ScriptedBrain(), "Can you change your white dots into purple dots?", looks = looks).text)
        assertEquals("all: #8c3cd8", looks.of("Plato").toString())
        progress.clear(); spoken.clear()
        val brain = ScriptedBrain(says("skin: orange\nhair: blue"))
        assertEquals("This is my idea of it. I’m blue and orange.", ask(brain, "Look like Picasso painted you", looks = looks).text)
        assertTrue(brain.prompts.single().let { it.aside && "top hat" in it.system && it.history.map { one -> one.request } == looks.samples("Plato").map { one -> one.first } })
        progress.clear(); spoken.clear()
        assertTrue(ask(ScriptedBrain(says("nothing")), "Grow a third eye on your face", looks = looks).text.startsWith("I couldn’t work that one out"))
        progress.clear(); spoken.clear()
        // A model that only says so is put right.
        val fresh = Looks()
        val claimed = ask(ScriptedBrain(says("Sure! I have changed my dots to purple for you.")), "Purple is such a lovely shade, isn't it", looks = fresh).text
        assertTrue(claimed, claimed.endsWith("I got ahead of myself there, because I still look the same. Tell me what to change or who to look like, as in “make your dots purple” or “look like Einstein”."))
        assertTrue(fresh.of("Plato").plain)
        progress.clear(); spoken.clear()
        // What he looks like is told to the model only when it matters.
        val asked = ScriptedBrain(says("It suits me."), says("Four."))
        ask(asked, "Do you like your new colour?", looks = looks)
        progress.clear(); spoken.clear()
        assertTrue("I’m blue and orange" in asked.prompts[0].message)
    }

    @Test fun exactPicturesNeedNoModel() {
        val none = ScriptedBrain()
        val outcome = ask(none, "Plot x squared minus three x") as Outcome.Answered
        assertTrue("plot x^2 - 3*x" in outcome.picture!!)
        assertEquals(1, drawings.size)
        progress.clear(); spoken.clear()
        assertTrue("ball" in (ask(none, "Show me the solar system") as Outcome.Answered).picture!!)
        progress.clear(); spoken.clear()
        val changed = ask(none, "Make the head blue", SHOWING) as Outcome.Answered
        assertTrue("circle 0, 0, 2 blue \"Head\"" in changed.picture!! && "box 0, -4, 2, 3 red" in changed.picture!!)
        assertTrue(none.prompts.isEmpty())
    }

    @Test fun saysWhenFiguresCameFromTheModel() {
        val chart = "say Here are some rivers.\ntitle Rivers\nbars \"Nile\" 6650, \"Amazon\" 6400, \"Yangtze\" 6300"
        assertTrue("from memory" in ask(ScriptedBrain(says(chart)), "Chart the longest rivers in the world").text)
        progress.clear(); spoken.clear()
        assertFalse("from memory" in ask(ScriptedBrain(says(chart)), "Chart how the Nile at 6650, the Amazon at 6400 and roughly 6300 for the Yangtze compare as bars").text)
        progress.clear(); spoken.clear()
        assertFalse("from memory" in ask(ScriptedBrain(says("title A dragon\ncircle 0, 0, 2\ncircle 3, 4, 5")), "Draw a gremlin").text)
    }

    @Test fun triesOnceMoreAndSaysWhatWasWrong() {
        val brain = ScriptedBrain(says("I would love to draw a gremlin for you."), says("title A dragon\ncircle 0, 0, 2"))
        val outcome = ask(brain, "Draw a gremlin") as Outcome.Answered
        assertTrue("circle 0, 0, 2" in outcome.picture!!)
        assertEquals(2, brain.prompts.size)
        assertTrue("I would love to draw" in brain.prompts[1].message)
    }

    @Test fun aPictureWithoutWordsUsesItsTitle() =
        assertEquals("Here it is: A dragon.", ask(ScriptedBrain(says("title A dragon\ncircle 0, 0, 2")), "Draw a gremlin").text)

    @Test fun skippedLinesDoNotSpoilThePicture() =
        assertTrue("circle" in (ask(ScriptedBrain(says("say Hi there.\nwibble wobble 3\ncircle 0, 0, 2")), "Draw a gremlin") as Outcome.Answered).picture!!)

    @Test fun answersInWordsWhenNothingCanBeDrawn() {
        val brain = ScriptedBrain(says("wibble 3"), says("wobble 4"), says("A dragon is a big lizard."))
        val outcome = ask(brain, "Draw a gremlin") as Outcome.Answered
        assertNull(outcome.picture)
        assertEquals("I couldn’t draw that, so here it is in words. A dragon is a big lizard.", outcome.text)
        assertTrue(!brain.prompts[2].drawing && "Draw a gremlin" in brain.prompts[2].message)
        progress.clear(); spoken.clear()
        val talks = ScriptedBrain(says("say A dragon breathes fire."), says("say Truly it does."))
        assertEquals("A dragon breathes fire.\n\nI couldn’t draw it, though.", ask(talks, "Draw a gremlin").text)
    }

    @Test fun aChangeKeepsTheRest() {
        val brain = ScriptedBrain(says("say It has a hat now.\ntriangle 0, 3, 1 green \"Hat\""))
        val outcome = ask(brain, "Add a hat", SHOWING, listOf(Exchange(3, "Draw a gremlin", "Here is a dragon."))) as Outcome.Answered
        assertEquals("It has a hat now.", outcome.text)
        for (part in listOf("\"Head\"", "box 0, -4, 2, 3 red", "\"Hat\"")) assertTrue(part, part in outcome.picture!!)
        assertEquals("Draw a gremlin" to SHOWING, brain.prompts.single().history.last().let { it.request to it.reply })
    }

    @Test fun aChangedPictureReadsBackTheSame() {
        val ball = "title A ball\ncircle 4*cos(t), 4*sin(t), 0.6 red \"Ball\""
        val sized = ask(ScriptedBrain(says("say Slide it.\nslider size 0.5 to 5 start 2 \"Size\"\ncircle 4*cos(t), 4*sin(t), size red \"Ball\"")), "Add a slider for the size of the ball", ball) as Outcome.Answered
        assertTrue(sized.picture!!, "size red" in sized.picture!! && sized.picture!!.indexOf("slider") < sized.picture!!.indexOf("circle"))
        progress.clear(); spoken.clear()
        val wave = "title A wave\nplot 2*sin(x - t) from 0 to 12 blue"
        val taller = ask(ScriptedBrain(says("say Taller.\nplot 4*sin(x - t) from 0 to 12 purple")), "Make the wave twice as tall and turn it purple", wave) as Outcome.Answered
        assertEquals("say Taller.\ntitle A wave\nplot 4*sin(x - t) from 0 to 12 purple", taller.picture)
    }

    @Test fun aChangeThatChangesNothingIsAdmittedAndKeepsThePicture() {
        val outcome = ask(ScriptedBrain(says("say It has a hat now.\ntitle A dragon"), says("circle 0, 0, 2 red \"Head\"")), "Add a hat", SHOWING) as Outcome.Answered
        assertTrue(outcome.text, outcome.text.endsWith("The picture didn’t change, though. Try saying it another way."))
        assertEquals(SHOWING, outcome.picture)
    }

    @Test fun drawThatReadsTheChatAndOtherPicturesDoNot() {
        val history = listOf(Exchange(3, "How does a volcano work?", "Hot rock pushes up through a crack."))
        val brain = ScriptedBrain(says(DRAGON), says(DRAGON))
        ask(brain, "Draw that", history = history)
        assertTrue("Hot rock pushes up" in brain.prompts[0].message)
        progress.clear(); spoken.clear()
        ask(brain, "Draw a gremlin", history = history)
        assertTrue("Hot rock" !in brain.prompts[1].message && brain.prompts[1].history.none { "volcano" in it.request })
    }

    @Test fun looksUpFactsAndNamesTheSource() {
        val source = Source("Tudors", "2026-11")
        val knowledge = object : Knowledge { override suspend fun lookUp(request: String) = listOf(Passage("Henry VII became king in 1485. " + "x".repeat(2_000), source)) }
        val brain = ScriptedBrain(says("say The Tudors.\ntimeline 1485 \"Henry VII\", 1603 \"The end\""))
        val outcome = ask(brain, "Give me a timeline of the Tudors", knowledge = knowledge) as Outcome.Answered
        assertEquals(listOf(source), outcome.sources)
        assertTrue("1485" in brain.prompts.single().message && brain.prompts.single().message.length < 1_600)
    }

    @Test fun troubleEndsTheRequestOnceAsItDoesForWords() {
        val stops: suspend (suspend (String) -> Unit) -> Unit = { it("say Half.\ncircle 0, 0, 1\n"); throw PartFailure("The model stopped.") }
        val hangs: suspend (suspend (String) -> Unit) -> Unit = { it("say Half.\n"); awaitCancellation() }
        assertTrue(ask(ScriptedBrain(stops), "Draw a gremlin").let { it is Outcome.Failed && it.text == "Half.\n\nThe model stopped." })
        assertEquals(1, drawings.size)
        progress.clear(); spoken.clear()
        assertTrue(ask(ScriptedBrain(hangs), "Draw a gremlin", limits = quick.copy(betweenWordsMs = 60)) is Outcome.TimedOut)
    }

    @Test fun stoppingGivesOneCancelledOutcome() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val assistant = Assistant(ScriptedBrain({ it("say Half.\ncircle 0, 0, 1\n"); started.complete(Unit); awaitCancellation() }), today = { "Tuesday" })
        launch { started.await(); delay(50); assistant.stop() }
        val outcome = assistant.answer(1, "Draw a gremlin", emptyList(), false) { progress += it }
        assertTrue(outcome is Outcome.Cancelled && outcome.text.startsWith("Half."))
        assertEquals(1, progress.count { it is Progress.Finished })
    }

    // ---- Images ----

    /** Notes what it is asked to paint. */
    private class NotingPainter(private val why: String? = null, private val fails: Boolean = false) : Painter {
        val painted = ArrayList<Pair<String, Long>>()
        override fun unable() = why
        override suspend fun paint(name: String, description: String, seed: Long, show: () -> Unit) {
            if (fails) throw PartFailure("This phone couldn’t run it.")
            painted += description to seed
            repeat(2) { show() }
        }
    }

    private fun paint(painter: Painter?, brain: Brain, request: String, showing: String? = null, history: List<Exchange> = emptyList(), being: String? = null, name: String = "Plato") = runBlocking {
        progress.clear()
        Paintings.find = { Pixels(2, 2, IntArray(4)) }
        try {
            Assistant(brain, painter = painter, today = { "Tuesday" }, name = { name }, limits = quick).answer(7, request, history, false, showing, being = being) { progress += it }
        } finally {
            Paintings.find = { null }
        }
    }

    @Test fun makesAnImageWithoutAskingTheModel() {
        val painter = NotingPainter()
        val outcome = paint(painter, ScriptedBrain(), "Make me an image of a fox in the snow", being = "a cat") as Outcome.Answered
        assertEquals("Give me a moment to paint that. Here it is.", outcome.text)
        assertEquals("a fox in the snow", painter.painted.single().first)
        assertEquals("a fox in the snow", paintedFrom(outcome.picture))
        // It is seen while it becomes clearer, and he is himself again to make room for it.
        assertEquals(listOf(outcome.picture, outcome.picture), drawings.map { it.source })
        assertEquals(listOf(null), forms)
    }

    @Test fun aChangeStartsFromTheSameSeedAndAnotherOneDoesNot() {
        val painter = NotingPainter()
        val first = (paint(painter, ScriptedBrain(), "Make an image of a cat on a wall") as Outcome.Answered).picture
        val brain = ScriptedBrain(says("a cat on a wall at night\n"))
        val second = (paint(painter, brain, "Make it night", first) as Outcome.Answered).picture
        assertTrue(brain.prompts.single().aside && brain.prompts.single().message == "Image: a cat on a wall\nChange: Make it night")
        assertEquals("a cat on a wall at night" to painter.painted[0].second, painter.painted[1])
        assertTrue(first != second)
        paint(painter, ScriptedBrain(), "Another one", second)
        assertEquals("a cat on a wall at night", painter.painted[2].first)
        assertTrue(painter.painted[2].second != painter.painted[1].second)
        // Without a model that can answer, the change is simply added.
        paint(painter, ScriptedBrain({ throw PartFailure("No.") }), "Make it night", first)
        assertEquals("a cat on a wall, Make it night", painter.painted[3].first)
    }

    @Test fun paintsWhatWasJustTalkedAbout() {
        val painter = NotingPainter()
        val brain = ScriptedBrain(says("penguins on the ice"))
        paint(painter, brain, "Make an image of that", history = listOf(Exchange(1, "Where do penguins live?", "In Antarctica.")))
        assertEquals("penguins on the ice", painter.painted.single().first)
        assertTrue("In Antarctica." in brain.prompts.single().message)
    }

    @Test fun asksWhatAnImageShouldShow() {
        val painter = NotingPainter()
        assertEquals(WHAT_TO_SHOW, paint(painter, ScriptedBrain(), "Create an image").text)
        paint(painter, ScriptedBrain(), "A lighthouse in a storm", history = listOf(Exchange(1, "Create an image", WHAT_TO_SHOW)))
        assertEquals("A lighthouse in a storm", painter.painted.single().first)
    }

    @Test fun saysWhatItNeedsAndDrawsWithLinesUntilThen() {
        val painter = NotingPainter("I can’t make images yet.")
        assertEquals("I can’t make images yet.", paint(painter, ScriptedBrain(), "Make an image of a fox").text)
        // This always gave a drawing, and still does.
        assertTrue((paint(painter, ScriptedBrain(says(DRAGON)), "Make a picture of a gremlin") as Outcome.Answered).picture!!.contains("circle"))
        // Where nobody can make images, the model answers as before.
        assertEquals("No.", paint(null, ScriptedBrain(says("No.")), "Make an image of a fox").text)
    }

    @Test fun refusesAndFailsInWords() {
        val painter = NotingPainter()
        assertEquals(DECENT, paint(painter, ScriptedBrain(), "Make an image of a naked woman").text)
        assertTrue("don’t know what you look like" in paint(painter, ScriptedBrain(), "Make an image of me on the moon").text)
        assertTrue(painter.painted.isEmpty())
        val failed = paint(NotingPainter(fails = true), ScriptedBrain(), "Make an image of a fox")
        assertTrue(failed is Outcome.Failed && failed.text.endsWith("This phone couldn’t run it."))
    }

    @Test fun aDrawingAfterAnImageIsANewOne() {
        val image = painting("1-5", "a cat on a wall")
        val outcome = paint(NotingPainter(), ScriptedBrain(says(DRAGON)), "Draw a gremlin", image) as Outcome.Answered
        assertTrue("circle" in outcome.picture!! && "painting" !in outcome.picture!!)
    }

    // ---- Films ----

    /** Notes what it is asked to film. */
    private class NotingFilmer(private val why: String? = null, override val resting: String? = null) : Filmer {
        val filmed = ArrayList<Pair<String, Script>>()
        override fun unable() = why
        override suspend fun film(name: String, script: Script, show: (place: Int?) -> Unit) {
            filmed += name to script
            for (place in script.shots.indices) show(place + 1)
            show(null)
        }

        val drawings = ArrayList<Pair<String, Drawn>>()
        override suspend fun film(name: String, drawing: Drawn, show: (percent: Int) -> Unit) {
            drawings += name to drawing
            show(50)
        }

        var hasVoice = true
        val said = ArrayList<Pair<String, List<Speech>>>()
        override suspend fun film(name: String, speeches: List<Speech>, show: (percent: Int) -> Unit): Boolean {
            if (!hasVoice) return false
            said += name to speeches
            show(50)
            return true
        }
    }

    private fun film(filmer: Filmer?, brain: Brain, request: String, showing: String? = null, history: List<Exchange> = emptyList()) = runBlocking {
        progress.clear()
        Paintings.find = { Pixels(2, 2, IntArray(4)) }
        try {
            Assistant(brain, painter = NotingPainter(), filmer = filmer, today = { "Tuesday" }, name = { "Plato" }, limits = quick).answer(7, request, history, false, showing) { progress += it }
        } finally {
            Paintings.find = { null }
        }
    }

    @Test fun whileNoFilmsAreMadeItSaysSoAndStillDraws() {
        val filmer = NotingFilmer(resting = "Not at the moment.")
        val graph = "title A graph\ncurve x^2 red"
        for ((request, showing) in listOf(
            "Make a short film about a lonely robot" to null, "Make a video of the graph of x squared" to null, "Make a video of you saying good night" to null, "Make a video" to null, "Make a video of it" to graph,
            "Animate it" to painting("1-5", "a cat on a wall"), "Make it longer" to film("1-5", "a cat on a wall", told = false), "Another one" to film("1-5", "a cat on a wall", told = false),
        )) assertEquals(request, "Not at the moment.", film(filmer, ScriptedBrain(), request, showing).text)
        assertTrue(filmer.filmed.isEmpty() && filmer.drawings.isEmpty() && filmer.said.isEmpty())
        assertTrue("circle" in (film(filmer, ScriptedBrain(says(DRAGON)), "Make an animation of a gremlin") as Outcome.Answered).picture!!)
        assertTrue("sin" in (film(filmer, ScriptedBrain(), "Draw the graph of sin x") as Outcome.Answered).picture!!)
    }

    private val story = says("Tell: A robot lived alone.\nShow: a rusty robot on a hill, oil painting\nTell: Then a bird came.\nShow: a rusty robot with a bird, oil painting\n")

    @Test fun filmsAPlaceWithoutAskingTheModel() {
        val filmer = NotingFilmer()
        val outcome = film(filmer, ScriptedBrain(), "Make a video of a lighthouse in a storm") as Outcome.Answered
        assertEquals("Give me a few minutes to film that. You can use other apps until then. Here it is.", outcome.text)
        assertEquals("a lighthouse in a storm" to false, filmedFrom(outcome.picture))
        val (name, script) = filmer.filmed.single()
        assertEquals(name, filmIn(outcome.picture))
        assertEquals("a lighthouse in a storm", script.shots.first().see)
        assertEquals(listOf("Scene 1 of 2", "Scene 2 of 2", "Putting it together"), drawings.map { drawing -> Regex("title \"(.*)\"").find(drawing.source)!!.groupValues[1] })
    }

    @Test fun aStoryIsWrittenFirstAndTold() {
        val filmer = NotingFilmer()
        val brain = ScriptedBrain(story)
        val outcome = film(filmer, brain, "Make a 12 second film about a lonely robot") as Outcome.Answered
        assertTrue(brain.prompts.single().aside && brain.prompts.single().message == "A film in 2 parts about a lonely robot")
        assertEquals(listOf("A robot lived alone.", "Then a bird came."), filmer.filmed.single().second.shots.map { it.say })
        assertEquals("a lonely robot" to true, filmedFrom(outcome.picture))
        // A model that writes something else leaves a film without a story.
        film(filmer, ScriptedBrain(says("Sorry.")), "Make a film about a lonely robot")
        assertFalse(filmer.filmed.last().second.told)
        assertTrue(filmer.filmed.last().second.shots.first().see.startsWith("a lonely robot"))
    }

    @Test fun anImageBeginsToMoveFromItsOwnSeed() {
        val filmer = NotingFilmer()
        val outcome = film(filmer, ScriptedBrain(), "Animate it", painting("1-5", "a cat on a wall")) as Outcome.Answered
        assertEquals(listOf("a cat on a wall" to 5L), filmer.filmed.single().second.shots.map { it.see to it.seed })
        assertEquals("a cat on a wall" to false, filmedFrom(outcome.picture))
        assertEquals("Filming", Regex("title \"(.*)\"").find(drawings.first().source)!!.groupValues[1])
    }

    @Test fun aFilmCanBeChangedMadeLongerAndMadeAgain() {
        val filmer = NotingFilmer()
        val first = film("1-5", "a cat on a wall", told = false)
        film(filmer, ScriptedBrain(says("a cat on a wall at night")), "Make it night", first)
        assertEquals("a cat on a wall at night" to 5L, filmer.filmed.last().second.shots.first().let { it.see to it.seed })
        film(filmer, ScriptedBrain(), "Make it longer", first)
        assertEquals("a cat on a wall" to 5L, filmer.filmed.last().second.shots.first().let { it.see to it.seed })
        assertEquals(4, filmer.filmed.last().second.shots.size)
        film(filmer, ScriptedBrain(), "Again", first)
        assertTrue(filmer.filmed.last().second.shots.first().seed != 5L)
        // It is still told by somebody.
        film(filmer, ScriptedBrain(story), "Again", film("1-5", "a robot", told = true))
        assertTrue(filmer.filmed.last().second.told)
    }

    @Test fun filmsTheDrawingOnTheScreen() {
        val filmer = NotingFilmer("I can’t make films yet.")
        val graph = "say This is a parabola.\ntitle A parabola\nplot x^2"
        val outcome = film(filmer, ScriptedBrain(), "Make a 20 second video of it", graph) as Outcome.Answered
        assertEquals("Give me a moment to film it. Here it is.", outcome.text)
        val (name, drawn) = filmer.drawings.single()
        assertEquals(Triple("A parabola", "This is a parabola.", 20), Triple(drawn.picture.title, drawn.told, drawn.seconds))
        assertEquals(name, filmIn(outcome.picture))
        assertEquals(graph, drawnIn(outcome.picture))
        assertEquals("Filming, 50 %", drawings.last().title)

        // It can be changed, and is filmed again.
        val longer = film(filmer, ScriptedBrain(), "Make it 30 seconds long", outcome.picture) as Outcome.Answered
        assertEquals(30, filmer.drawings.last().second.seconds)
        assertEquals(graph, drawnIn(longer.picture))
        val changed = film(filmer, ScriptedBrain(says("plot x^2 red")), "Make it red", outcome.picture) as Outcome.Answered
        assertTrue("red" in drawnIn(changed.picture)!!)
        assertEquals(3, filmer.drawings.size)
    }

    @Test fun drawsWhatHasToBeRightAndFilmsIt() {
        val filmer = NotingFilmer()
        val sine = film(filmer, ScriptedBrain(), "Make a video of the graph of y = sin(x)") as Outcome.Answered
        assertTrue(sine.text, Regex("Here.s .* Give me a moment to film it. Here it is.").matches(sine.text))
        assertTrue("plot" in drawnIn(sine.picture)!!)
        val pump = film(filmer, ScriptedBrain(says("say The handle pulls the water up.\ntitle A pump\ncircle 0, 0, 2 \"Valve\"\n")), "Make a video explaining how a tyre pump works") as Outcome.Answered
        assertEquals("The handle pulls the water up.", filmer.drawings.last().second.told)
        assertEquals("how a tyre pump works", filmedFrom(pump.picture)!!.first)
        assertTrue(filmer.filmed.isEmpty())
    }

    @Test fun filmsHimselfWhileHeSpeaks() {
        val filmer = NotingFilmer("I can’t make films yet.")
        val exactly = film(filmer, ScriptedBrain(), "Make a video of yourself saying happy birthday Mum") as Outcome.Answered
        assertEquals(listOf(Speech("Plato", "Happy birthday Mum.")), filmer.said.single().second)
        assertEquals("Give me a moment to film that. Here it is.", exactly.text)
        assertEquals(filmer.said.single().first, filmIn(exactly.picture))

        val brain = ScriptedBrain(says("Why did the chicken cross the road? To get away from Socrates."))
        val joke = film(filmer, brain, "Film Brahma telling a joke") as Outcome.Answered
        assertTrue("You are Brahma" in brain.prompts.single().system && "telling a joke" in brain.prompts.single().message)
        assertEquals(listOf(Speech("Brahma", "Why did the chicken cross the road? To get away from Socrates.")), spokenIn(joke.picture))

        // A change is written by the same one, who knows what he said.
        val again = ScriptedBrain(says("Knock knock."))
        film(filmer, again, "Make it shorter", joke.picture)
        assertTrue("You are Brahma" in again.prompts.single().system && "chicken" in again.prompts.single().message)
        assertEquals(listOf(Speech("Brahma", "Knock knock.")), filmer.said.last().second)
        // What was said word for word stays as it is.
        film(filmer, ScriptedBrain(), "Again", exactly.picture)
        assertEquals("Happy birthday Mum.", filmer.said.last().second.single().text)

        val debate = listOf(Exchange(1, "Debate tea", "Plato: Tea is better.\n\nBrahma: Coffee is.\n\nIris: Plato won."))
        film(filmer, ScriptedBrain(), "Film that debate", history = debate)
        assertEquals(listOf("Plato", "Brahma", "Iris"), filmer.said.last().second.map { it.who })
        assertEquals(NO_SUCH_FILM, film(filmer, ScriptedBrain(), "Film yourself telling a story about naked people").text)
        assertTrue("voice" in film(filmer.apply { hasVoice = false }, ScriptedBrain(), "Film yourself saying hi").text)
    }

    @Test fun saysWhyThereIsNoFilm() {
        val filmer = NotingFilmer()
        assertEquals(WHAT_TO_FILM, film(filmer, ScriptedBrain(), "Make a video").text)
        assertEquals(NO_SUCH_FILM, film(filmer, ScriptedBrain(), "Make a video of a naked woman").text)
        assertTrue("don’t know what you look like" in film(filmer, ScriptedBrain(), "Make a video of me on the moon").text)
        // What the model makes of it counts as well.
        assertTrue(film(filmer, ScriptedBrain(says("Tell: Two.\nShow: a naked man\nTell: Three.\nShow: a tree\n")), "Make a film about two people").text.endsWith(NO_SUCH_FILM))
        assertTrue(filmer.filmed.isEmpty())
        assertEquals("I can’t make films yet.", film(NotingFilmer("I can’t make films yet."), ScriptedBrain(), "Make a video of a fox").text)
        // An animation was always a drawing that moves, and still is where there are no films.
        assertTrue("circle" in (film(NotingFilmer("I can’t make films yet."), ScriptedBrain(says(DRAGON)), "Make an animation of a gremlin") as Outcome.Answered).picture!!)
    }
}
