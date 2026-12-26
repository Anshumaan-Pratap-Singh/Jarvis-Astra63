package dev.jarvis.astra63.films

import android.app.Application
import dev.jarvis.astra63.core.films.Course
import dev.jarvis.astra63.core.films.Drawn
import dev.jarvis.astra63.core.films.Film
import dev.jarvis.astra63.core.visual.readPicture
import dev.jarvis.astra63.look.Persona
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class)
class DrawnFootageTest {
    private fun filmed(picture: String, told: String? = null) =
        DrawnFootage(RuntimeEnvironment.getApplication(), Drawn(readPicture(picture)!!, told, null), if (told == null) 0f else 4f, Persona.Plato.room, SIZE)

    private fun DrawnFootage.at(second: Float) = IntArray(size * size).also { draw((second * Film.RATE).toInt(), it) }

    /** How many points something is drawn on, from one share of the height to another. */
    private fun IntArray.drawn(from: Float = 0f, to: Float = 1f): Int {
        val ground = this[0]
        return ((from * SIZE).toInt() * SIZE until (to * SIZE).toInt() * SIZE).count { this[it] != ground }
    }

    @Test fun everyKindOfPictureDrawsItselfAndIsTold() {
        val examples = File("../core/src/test/resources/pictures").listFiles().orEmpty()
        assertTrue(examples.size > 30)
        for (file in examples) {
            val film = filmed(file.readText(), "This is what somebody says about it, in a sentence or two.")
            val name = file.name
            assertTrue(name, film.tells)
            val first = film.at(0f)
            val told = film.at(3.5f)
            assertTrue("$name draws itself", first.drawn() < told.drawn() * 0.7f)
            assertTrue("$name is told", told.drawn(from = 0.8f) > SIZE)
            // Its last frame can be made, and everything is still there.
            assertTrue("$name stays", film.at(film.seconds - 0.1f).drawn(to = 0.8f) > told.drawn(to = 0.8f) / 4)
        }
    }

    @Test fun whatIsNotToldHasNoSubtitles() {
        val film = filmed("title How it is done\nsteps \"First\" -> \"Second\" -> \"Third\"")
        assertFalse(film.tells)
        assertEquals(0, film.at(Course.BEFORE + 2).drawn(from = 0.97f))
    }

    @Test fun aLongListIsReadFromItsTopToItsEnd() {
        val film = filmed("title How it is done\nsteps " + (1..14).joinToString(" -> ") { "\"Step number $it\" \"Something that has to be done now\"" })
        val early = film.at(3.5f)
        val late = film.at(film.seconds - 0.1f)
        assertTrue(early.drawn() > SIZE && late.drawn() > SIZE)
        val rows = (SIZE * 0.25f).toInt() until (SIZE * 0.75f).toInt()
        assertTrue(rows.sumOf { y -> (0 until SIZE).count { x -> early[y * SIZE + x] != late[y * SIZE + x] } } > SIZE)
        // Its title doesn't go away.
        assertEquals(early.drawn(to = 0.15f), late.drawn(to = 0.15f))
    }

    private companion object {
        const val SIZE = 360
    }
}
