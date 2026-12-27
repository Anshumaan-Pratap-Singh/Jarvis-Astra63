package dev.jarvis.astra63.images

import android.graphics.BitmapFactory
import dev.jarvis.astra63.core.visual.Pixels
import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class ImageStoreTest {
    @get:Rule val folder = TemporaryFolder()
    private val files get() = folder.root.list().orEmpty().sorted()
    private fun pixels(shade: Int) = Pixels(8, 8, IntArray(64) { 0xFF shl 24 or (shade + it) })

    @Test fun keepsWhatWasShownLast() {
        val store = ImageStore(folder.root)
        store.show("1-5", pixels(10))
        assertTrue(files.isEmpty())
        store.show("1-5", pixels(90))
        store.keep("1-5")
        assertEquals(listOf("1-5.png"), files)
        // Also after the app was closed.
        assertArrayEquals(pixels(90).colours, ImageStore(folder.root).find("1-5")!!.colours)
        assertNull(store.find("2-5"))
        assertNull("Only names that Saraswati gives", store.find("../1-5"))
    }

    @Test fun deletesWhatTheChatNoLongerShows() {
        val store = ImageStore(folder.root)
        for (name in listOf("1-5", "2-5", "3-5")) { store.show(name, pixels(1)); store.keep(name) }
        // The chat hears of the newest one a moment after it was made.
        store.keepOnly(setOf("2-5"))
        assertEquals(listOf("2-5.png", "3-5.png"), files)
        store.keepOnly(setOf("2-5", "3-5"))
        store.keepOnly(setOf("2-5"))
        assertEquals(listOf("2-5.png"), files)
        assertNull(store.find("3-5"))
        store.keepOnly(emptySet())
        assertTrue(files.isEmpty())
    }

    @Test fun aCopyForOthersSaysWhatMadeIt() {
        val context = RuntimeEnvironment.getApplication()
        val store = ImageStore(folder.root)
        store.show("1-5", pixels(40))
        val address = runCatching { store.address(context, "1-5") }
        val copy = File(context.cacheDir, "images/Jarvis.jpg")
        assertEquals(8, BitmapFactory.decodeFile(copy.path).width)
        assertTrue("made by Saraswati with SD-Turbo" in String(copy.readBytes(), Charsets.ISO_8859_1))
        assertNotNull(address)
    }

    @Test fun aFilmIsKeptWithItsImageAndGoesWithIt() {
        val context = RuntimeEnvironment.getApplication()
        val store = ImageStore(folder.root)
        assertEquals("image/jpeg", store.type("1-5"))
        store.keepFilm("1-5") { it.writeText("a film") }
        store.show("1-5", pixels(40))
        store.keep("1-5")
        assertEquals(listOf("1-5.mp4", "1-5.png"), files)
        assertEquals("video/mp4", store.type("1-5"))
        runCatching { store.address(context, "1-5") }
        assertEquals("a film", File(context.cacheDir, "images/Jarvis AI film.mp4").readText())
        assertNull(store.film("../1-5"))
        // One that was stopped half-way leaves nothing.
        assertTrue(runCatching { store.keepFilm("2-5") { it.writeText("half"); error("Stopped") } }.isFailure)
        assertEquals(listOf("1-5.mp4", "1-5.png"), files)
        store.show("3-5", pixels(1))
        store.keepOnly(emptySet())
        assertTrue(files.isEmpty())
    }
}
