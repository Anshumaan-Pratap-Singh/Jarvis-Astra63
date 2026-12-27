package dev.jarvis.astra63.core.visual

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class PaintingsTest {
    private val pixels = Pixels(4, 4, IntArray(16) { it })

    @Before fun make() { Paintings.find = { name -> pixels.takeIf { name == "12-5" } } }
    @After fun forget() { Paintings.find = { null } }

    private fun frame(source: String, values: Map<String, Double> = emptyMap()) = readPicture(source)!!.let { it.frame(moment(360f, it.height(360f), values)) }

    @Test fun showsAnImageByItsName() {
        val source = painting("12-5", "a \"wild\" fox")
        val picture = readPicture(source)!!
        assertEquals(source, picture.source)
        assertEquals("12-5" to "a 'wild' fox", paintingIn(source) to paintedFrom(source))
        assertEquals(5L, seedOf(paintingIn(source)))
        assertTrue(picture.turns && !picture.moves && picture.sliders.isEmpty())
        assertTrue("a 'wild' fox" in picture.describe(emptyMap()))
        val raster = frame(source).marks.filterIsInstance<Raster>().single()
        assertTrue(raster.colours === pixels.colours && raster.width == raster.height && raster.share == 1f)
    }

    @Test fun twoFingersComeCloserAndOneMovesIt() {
        val source = painting("12-5", "a fox")
        val close = frame(source, mapOf(ZOOM to 2.0)).marks.filterIsInstance<Raster>().single()
        assertEquals(listOf(0.5f, 1f, 1f), listOf(close.share, close.fromX, close.fromY))
        // It never shows anything beyond its edges.
        val corner = frame(source, mapOf(ZOOM to 2.0, TURNED to 9.0, TILTED to 9.0)).marks.filterIsInstance<Raster>().single()
        assertEquals(listOf(2f, 0f), listOf(corner.fromX, corner.fromY))
    }

    @Test fun nothingIsShownForAnImageThatIsGone() {
        assertNull(readPicture(painting("99-1", "a fox")))
        assertNull(paintingIn("title A cat\ncircle 0, 0, 2"))
        assertNull(paintingIn(null))
    }
}
