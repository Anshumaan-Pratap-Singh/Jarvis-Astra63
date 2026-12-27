package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.chat.Speech
import dev.jarvis.astra63.core.images.isAbout
import dev.jarvis.astra63.core.visual.drawnIn
import dev.jarvis.astra63.core.visual.film
import dev.jarvis.astra63.core.visual.filmIn
import dev.jarvis.astra63.core.visual.filmOfDrawing
import dev.jarvis.astra63.core.visual.filmOfSpeech
import dev.jarvis.astra63.core.visual.filmedFrom
import dev.jarvis.astra63.core.visual.painting
import dev.jarvis.astra63.core.visual.spokenIn
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskingFilmedTest {
    private val graph = "say This is a parabola.\ntitle A parabola\nplot x^2"

    @Test fun theDrawingOnTheScreenIsFilmed() {
        for (request in listOf(
            "make a video of it", "Make a video of that please", "turn it into a video", "turn that graph into a short video", "save it as a video", "export this as a gif", "film it", "can I have it as a video", "make me a video of the graph",
            "a video of this", "now a gif of that", "record the diagram", "Can you make a clip out of that?", "send me that as an mp4",
        )) {
            assertEquals(request, FilmWish.Drawn(null, null), filmWish(request, graph))
            assertTrue(request, isAbout(request, graph))
        }
        assertEquals(FilmWish.Drawn(null, 20), filmWish("make a 20 second video of it", graph))
        // These change the drawing itself, as they always did.
        for (request in listOf("animate it", "make it move", "make it red", "make it into a pie chart", "what is it")) assertNull(request, filmWish(request, graph))
        assertEquals(FilmWish.Alive, filmWish("make a video of it", painting("1-5", "a cat")))
        assertNull(filmWish("film it"))
    }

    @Test fun whatHasToBeRightIsDrawnForTheFilm() {
        for ((request, of) in listOf(
            "make a video of the graph of y = sin(x)" to "the graph of y = sin(x)", "make a video of a rotating cube" to "a rotating cube", "create a video explaining how a pump works" to "how a pump works", "make a video about how rainbows form" to "how rainbows form",
            "show me a video of the Mandelbrot set" to "the Mandelbrot set", "make a video of the solar system" to "the solar system", "make a clip of a 3D surface plot of x squared plus y squared" to "a 3D surface plot of x squared plus y squared",
            "make a video of a pie chart of my spending" to "a pie chart of my spending", "generate a video about the water cycle" to "the water cycle", "make a video of a double pendulum" to "a double pendulum",
            "make a video of the graph of x squared minus 3" to "the graph of x squared minus 3",
        )) assertEquals(request, FilmWish.Drawn(of, null), filmWish(request))
        for (request in listOf(
            "make a video of a volcano", "make a video of a cat on a table", "make a video of a map of an old pirate", "make a video of ice cubes in a glass", "make a film about a lonely robot", "make a video of the history of Rome", "make a video of a storm in the Atlantic", "make a video of a dragon",
        )) assertTrue(request, filmWish(request) is FilmWish.New)
    }

    @Test fun somebodySaysWhatHeShould() {
        fun words(request: String, before: String? = null) = (filmWish(request, before = before) as FilmWish.Spoken).let { it.who to it.words }
        assertEquals(null to "Happy birthday Mum.", words("make a video of yourself saying happy birthday Mum"))
        assertEquals("Plato" to "Know yourself.", words("Make a video of Plato saying “know yourself”"))
        assertEquals("Brahma" to "Good night, everyone.", words("record Brahma saying good night, everyone!"))
        assertEquals(null to "I'm running late.", words("make a video message for Sam saying I'm running late"))
        assertEquals(null to "I'm running late.", words("record a video for Sam that says I'm running late"))
        assertEquals(null to "Water boils at 100 degrees.", words("say that in a video", before = "Water boils at 100 degrees."))
        assertEquals("Iris" to "Water boils at 100 degrees.", words("make a video of Iris saying that", before = "Water boils at 100 degrees."))
        assertEquals(null to "Hello world.", words("say hello world on camera"))
        assertEquals("Plato" to "Know thyself, my friend, for it is the work of a lifetime.", words("make a video of Plato saying know thyself, my friend, for it is the work of a lifetime"))
    }

    @Test fun orWhatHeThinksOfHimself() {
        for ((request, wish) in listOf(
            "make a video of you telling a joke" to FilmWish.Spoken(null, null, "telling a joke", null),
            "film yourself explaining why the sky is blue" to FilmWish.Spoken(null, null, "explaining why the sky is blue", null),
            "make a 30 second video of Plato talking about justice" to FilmWish.Spoken("Plato", null, "talking about justice", 30),
            "make a video where you introduce yourself" to FilmWish.Spoken(null, null, "introduce yourself", null),
            "make a clip of Brahma saying something kind about my sister" to FilmWish.Spoken("Brahma", null, "saying something kind about my sister", null),
            "make a video of yourself saying happy birthday to my brother" to FilmWish.Spoken(null, null, "saying happy birthday to my brother", null),
            "make a birthday video for my mum" to FilmWish.Spoken(null, null, "leaving a warm video message for my mum", null),
            "record a video message to Sam" to FilmWish.Spoken(null, null, "leaving a warm video message for Sam", null),
        )) assertEquals(request, wish, filmWish(request))
        for (request in listOf("make a video of Plato walking through Athens", "make a video of you as a pirate", "make a video of a man reading a book", "make a video of Plato reading a scroll by the sea")) assertTrue(request, filmWish(request) is FilmWish.New)
        for (request in listOf("say hello", "tell me a joke", "read my emails", "record a voice note", "say that again", "send a message to Sam", "send Sam a video", "introduce yourself")) assertNull(request, filmWish(request))
    }

    @Test fun aDebateIsFilmed() {
        val debate = "Plato: Tea is better.\n\nBrahma: Coffee is.\n\nIris: Plato won."
        for (request in listOf("film that debate", "make a video of the debate", "turn that debate into a video")) assertEquals(request, FilmWish.Spoken(null, null, "", null, debate = true), filmWish(request, before = debate))
        assertFalse(filmWish("make a video of the debate", before = "It was a good one.").let { it is FilmWish.Spoken && it.debate })
    }

    @Test fun theFilmKeepsWhatItIsMadeOf() {
        val drawn = filmOfDrawing("1-5", graph, "a \"parabola\"", "A parabola")
        assertEquals("1-5", filmIn(drawn))
        assertEquals(graph, drawnIn(drawn))
        assertNull(spokenIn(drawn))
        assertEquals("a 'parabola'" to false, filmedFrom(drawn))
        val said = listOf(Speech("Plato", "Know: yourself.\nAlways."), Speech("Iris", "Yes."))
        val spoken = filmOfSpeech("1-6", said, "saying it", "Plato")
        assertEquals(listOf(Speech("Plato", "Know: yourself. Always."), Speech("Iris", "Yes.")), spokenIn(spoken))
        assertNull(drawnIn(spoken))
        val told = film("1-7", "a robot", told = true)
        assertTrue(drawnIn(told) == null && spokenIn(told) == null)
        assertTrue(drawnIn(null) == null && drawnIn(graph) == null)
    }

    @Test fun whatIsFilmedCanBeChanged() {
        val drawn = filmOfDrawing("1-5", graph, "a parabola", "A parabola")
        assertEquals(FilmWish.Lasting(20), filmWish("make it 20 seconds long", drawn))
        assertEquals(FilmWish.Change("make it red"), filmWish("make it red", drawn))
        assertTrue(isAbout("make it red", drawn))
        assertFalse(isAbout("make a video of Plato telling a joke", drawn))
        val spoken = filmOfSpeech("1-6", listOf(Speech("Plato", "A joke.")), "telling a joke", "Plato")
        assertEquals(FilmWish.Again, filmWish("another one", spoken))
        assertEquals(FilmWish.Lasting(6), filmWish("make it shorter", spoken))
        assertEquals(FilmWish.Change("make it funnier"), filmWish("make it funnier", spoken))
    }

    @Test fun onlyWhatIsSaidIsLeft() {
        assertEquals("Hello Sam. Happy birthday!", speechIn("**Plato:**\n\"Hello Sam. (smiles) *waves* Happy birthday!\"", null))
        assertEquals("One two three four.", speechIn("One two three four. Five six seven eight nine ten.", 2))
        assertNull(speechIn(" \n", null))
        assertTrue(speechIn("This is a sentence of eight words, you see. ".repeat(40), null)!!.split(' ').size in 120..175)
        val prompt = speechPrompt(1, "Plato", "telling a joke", 20)
        assertTrue("You are Plato" in prompt.system && "telling a joke" in prompt.message && "about 46 words" in prompt.message)
    }
}
