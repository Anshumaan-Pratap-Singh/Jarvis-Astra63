package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.images.imageWish
import dev.jarvis.astra63.core.images.isAbout
import dev.jarvis.astra63.core.visual.film
import dev.jarvis.astra63.core.visual.filmIn
import dev.jarvis.astra63.core.visual.filmedFrom
import dev.jarvis.astra63.core.visual.madeIn
import dev.jarvis.astra63.core.visual.painting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AskingFilmTest {
    private fun new(request: String) = filmWish(request) as FilmWish.New?

    @Test fun aFilmOfSomethingIsWhatWasAskedFor() {
        for ((request, of) in listOf(
            "Make me a video of a lighthouse in a storm" to "a lighthouse in a storm",
            "make a film of a dragon over a castle" to "a dragon over a castle",
            "can you generate a video of a cat surfing" to "a cat surfing",
            "Create a cinematic video of a city at night" to "a city at night, cinematic",
            "show me a clip of whales jumping" to "whales jumping",
            "I want a video of the northern lights" to "the northern lights",
            "a video of a horse on a beach please" to "a horse on a beach",
            "film a fox in the snow" to "a fox in the snow",
            "generate a short video with a robot in a garden" to "a robot in a garden",
            "make a timelapse of a flower opening" to "a flower opening",
        )) assertEquals(request, FilmWish.New(of, told = false), new(request))
    }

    @Test fun whatIsAboutSomethingIsTold() {
        for ((request, of) in listOf(
            "make a short film about a lonely robot" to "a lonely robot",
            "Make a movie about a pirate who can't swim" to "a pirate who can't swim",
            "create a video about the history of Rome" to "the history of Rome",
            "make me a film where a girl finds a door in a tree" to "a girl finds a door in a tree",
            "make a trailer for a film about space pirates" to "a film about space pirates",
            "make a video of the story of Icarus" to "the story of Icarus",
        )) assertEquals(request, FilmWish.New(of, told = true), new(request))
    }

    @Test fun howLongIsUnderstood() {
        for ((request, seconds) in listOf(
            "make a 30 second video of a waterfall" to 30, "make a 10-second film of a waterfall" to 10, "make me a one minute video of a waterfall" to 60, "make a video of a waterfall for twenty seconds" to 20,
            "make a five minute video of a waterfall" to 60, "make a half a minute video of a waterfall" to 30, "make a 20 seconds long video of a waterfall" to 20,
        )) assertEquals(request, FilmWish.New("a waterfall", told = false, seconds), new(request))
    }

    @Test fun whatHasToBeRightIsDrawn() {
        for (request in listOf(
            "make an animation of a sine wave", "show me an animation of the solar system", "animate y = sin(x)", "make an animation of how a pump works", "show me how a volcano works", "animate a pendulum",
        )) assertNull(request, filmWish(request))
        assertEquals(FilmWish.New("a dancing penguin, animated film", told = false, sure = false), new("make an animation of a dancing penguin"))
    }

    @Test fun otherWishesStayWhatTheyAre() {
        for (request in listOf(
            "play a video", "what is the best film of all time", "who made the film Alien", "remind me to watch the film about Rome", "Have you seen the film Inception?", "make me an image of a cat", "record a voice note", "write a story about a dragon",
            "tell me a story", "what films are on tonight", "how do I make a video", "recommend a film about space", "make it night", "another one", "how long is a video on TikTok",
        )) assertNull(request, filmWish(request))
    }

    @Test fun anImageComesAlive() {
        val showing = painting("1-5", "a cat on a wall")
        for (request in listOf("animate it", "bring it to life", "make it move", "turn it into a video", "make a video of it", "now a video of that", "Animate this image", "turn this picture into a film", "make it come alive")) {
            assertEquals(request, FilmWish.Alive, filmWish(request, showing))
            assertTrue(request, isAbout(request, showing))
        }
        assertNull(filmWish("make it night", showing))
        assertNull(filmWish("animate it", "title A cat\ncircle 0, 0, 2"))
    }

    @Test fun aFilmCanBeChanged() {
        val showing = film("1-5", "a cat on a \"wall\"", told = true)
        assertEquals("1-5" to ("a cat on a 'wall'" to true), filmIn(showing) to filmedFrom(showing))
        assertEquals("1-5", madeIn(showing))
        assertEquals(FilmWish.Change("make it night"), filmWish("make it night", showing))
        assertEquals(FilmWish.Again, filmWish("another one", showing))
        assertEquals(FilmWish.Lasting(30), filmWish("make it longer", showing))
        assertEquals(FilmWish.Lasting(20), filmWish("make it 20 seconds long", showing))
        assertEquals(FilmWish.New("a dog", told = false), filmWish("make a video of a dog", showing))
        for (request in listOf("make it night", "another one", "make it longer")) assertTrue(request, isAbout(request, showing))
        for (request in listOf("set a timer for 20 seconds", "what is a cat", "make a video of a dog", "thanks")) assertFalse(request, isAbout(request, showing))
        assertNull(filmWish("set a timer for 20 seconds", showing))
        assertNull(imageWish("what is a cat", showing))
    }

    @Test fun whatTheOwnerSaysNextIsWhatItShows() {
        assertEquals("", new("make me a video")?.of)
        assertEquals(FilmWish.New("a sunset over the sea", told = false), filmWish("a sunset over the sea", before = WHAT_TO_FILM))
        assertNull(filmWish("never mind", before = WHAT_TO_FILM))
    }

    @Test fun whatWasJustSaidBecomesAFilm() {
        assertEquals(FilmWish.FromChat("make a video of that", null), filmWish("make a video of that"))
        assertEquals(FilmWish.FromChat("make a film about it", null), filmWish("make a film about it"))
    }

    @Test fun aFilmIsAsLongAsItShouldBe() {
        for (seconds in listOf(3, 6, 12, 20, 30, 45, 60)) {
            val script = Script.of("a waterfall", 5, seconds)
            assertEquals(seconds.toFloat(), script.shots.sumOf { it.seconds.toDouble() }.toFloat() - (script.shots.size - 1) * Film.OVER, 0.01f)
            assertEquals("a waterfall", script.shots.first().see)
            assertEquals(5L, script.shots.first().seed)
            assertFalse(script.told)
        }
        assertEquals(2, Script.of("a waterfall", 5, null).shots.size)
    }

    @Test fun aStoryIsRead() {
        val wrote = "Sure! Here is it.\n\n1. **Tell:** Once there was a robot.\n   **Show:** a rusty robot in a field, sunrise.\n\nTell: It was alone.\nShow: \"a rusty robot under the stars\"\nTell: The end."
        val script = Script.from(wrote, 7)!!
        assertEquals(listOf("Once there was a robot." to "a rusty robot in a field, sunrise", "It was alone." to "a rusty robot under the stars"), script.shots.map { it.say to it.see })
        assertTrue(script.told)
        assertNull(Script.from("I can’t write a film.", 7))
        assertNull(Script.from("Tell: One.\nShow: one place", 7))
    }
}
