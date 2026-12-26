package dev.jarvis.astra63.films

import dev.jarvis.astra63.core.films.Film
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class LettererTest {
    @Test fun wordsStandAtTheFootOfAFilm() {
        val letters = Letterer(RuntimeEnvironment.getApplication())
        val short = letters.write("Hello.", 1f, 3f)
        assertEquals(1f to 3f, short.from to short.to)
        assertEquals(short.wide * short.high, short.colours.size)
        // White letters with something dark around them, so that they can be read on snow too.
        assertTrue(short.colours.any { it == -1 } && short.colours.any { it ushr 24 > 100 && it and 0xFFFFFF == 0 })
        val long = letters.write("When she was about to give up, she heard a sound like", 0f, 1f)
        assertTrue(long.high > short.high)
        for (caption in listOf(short, long)) assertTrue(caption.top > Film.SIZE * 2 / 3 && caption.top + caption.high <= Film.SIZE)
        // Nothing of them is cut off at the sides.
        assertTrue((0 until long.high).all { row -> long.colours[row * long.wide] == 0 && long.colours[row * long.wide + long.wide - 1] == 0 })
    }

    @Test fun aLargerFilmHasLargerLetters() {
        val app = RuntimeEnvironment.getApplication()
        val usual = Letterer(app).write("Good morning, my friend.", 0f, 1f)
        val large = Letterer(app, 1080).write("Good morning, my friend.", 0f, 1f)
        assertEquals(1080, large.wide)
        assertEquals(1.5f, large.high / usual.high.toFloat(), 0.05f)
        assertTrue(large.top > 1080 * 2 / 3 && large.top + large.high <= 1080)
    }
}
