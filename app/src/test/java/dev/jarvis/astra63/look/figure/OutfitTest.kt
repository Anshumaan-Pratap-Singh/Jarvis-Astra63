package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.core.looks.Dye
import dev.jarvis.astra63.core.looks.FACES
import dev.jarvis.astra63.core.looks.Garment
import dev.jarvis.astra63.core.looks.Look
import dev.jarvis.astra63.core.looks.Part
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the characters look like when the owner has asked for something else. */
class OutfitTest {
    private val files: Files = { name ->
        val bytes = File("src/main/assets/figures/$name").readBytes()
        ByteBuffer.allocateDirect(bytes.size).order(ByteOrder.nativeOrder()).put(bytes).apply { flip() }
    }
    private val blue = 0x2A46BE

    private fun look(vararg lines: String) = Look.read(lines.joinToString("\n"))

    /** Dots of him by colour: those that keep their own, those that aren't there, and the rest. */
    private fun Colours.counted(): Triple<Int, Int, Int> {
        val amounts = (0 until many * each).map { bytes[it * Colours.BYTES + 3].toInt() and 255 }
        return Triple(amounts.count { it == 1 }, amounts.count { it == 0 }, amounts.count { it > 1 })
    }

    private fun Colours.first() = (0..2).fold(0) { all, k -> all shl 8 or (bytes[k].toInt() and 255) }

    @Test fun `each of them can be purple, but for the eyes and the inside of the mouth`() {
        for (figure in listOf(PlatoFigure(Still(), files), BrahmaFigure(Still(), files), IrisFigure(Still(), files))) {
            val coat = figure.coat(look("all: #8a2be2"), blue)
            val own = coat.colours.sumOf { it.counted().first }
            val dyed = coat.colours.sumOf { it.counted().third }
            assertTrue("$figure: $dyed of ${own + dyed}", dyed > 9 * own && own > 0 || figure is IrisFigure && dyed > 0)
            assertEquals(emptyList<Worn>(), coat.worn)
        }
    }

    @Test fun `a colour that can't be seen before what is behind him gives way`() {
        val figure = PlatoFigure(Still(), files)
        for (ground in listOf(0x000000, 0xFFFFFF, blue, 0x8A2BE2)) for (asked in listOf("#000000", "#ffffff", "#2a46be", "#8a2be2")) {
            val colour = figure.coat(look("all: $asked"), ground).colours[0].first()
            assertTrue("%s before %06x became %06x".format(asked, ground, colour), contrast(light(colour), light(ground)) >= LEAST * 0.95f)
        }
        assertEquals("white is seen well on blue", 0xFFFFFF, figure.coat(look("all: #ffffff"), blue).colours[0].first())
    }

    @Test fun `white stone gets dark before something light`() {
        val figure = PlatoFigure(Still(), files)
        assertEquals(0, figure.coat(look("size: 0.8"), blue).colours[0].counted().third)
        val coat = figure.coat(look("size: 0.8"), 0xF4F0E8)
        assertTrue(coat.light)
        assertEquals(0, coat.colours[0].counted().first)
        assertTrue(light(coat.colours[0].first()) < 0.1f)
    }

    @Test fun `what lies under a hat isn't drawn, and room is made for it`() {
        for (figure in listOf(PlatoFigure(Still(), files), BrahmaFigure(Still(), files))) {
            val coat = figure.coat(look("wear: top hat"), blue)
            assertTrue(coat.colours[0].counted().second > 1_000)
            assertTrue("a hat has many dots", coat.worn.first().many > 5_000)
            // His crown was higher than that.
            assertEquals("it is ${coat.high} high", figure is PlatoFigure, coat.high > 1.1f)
            assertTrue("glasses need no room", figure.coat(look("wear: sunglasses"), blue).high <= 1.1f)
        }
    }

    @Test fun `Brahma has hair where his crown was`() {
        val figure = BrahmaFigure(Still(), files)
        val coat = figure.coat(look("without: crown"), blue)
        assertTrue(coat.worn.any { it.wear.garment === Garment.UNDER_CROWN })
        assertTrue(coat.colours[0].counted().second > 5_000)
        val bald = figure.coat(look("without: crown", "wear: bald cap"), blue)
        assertFalse(bald.worn.any { it.wear.garment === Garment.UNDER_CROWN })
    }

    @Test fun `under his beard and his crown Brahma has skin`() {
        val figure = BrahmaFigure(Still(), files)
        fun skin(vararg lines: String) = figure.coat(look(*lines), blue).colours[4].let { it.many * it.each - it.counted().second }
        assertEquals("nobody would see it", 0, skin("beard: #22cc88"))
        val shaven = skin("without: beard", "without: moustache")
        val bald = skin("without: crown", "wear: bald cap")
        assertTrue("$shaven and $bald", shaven > 1_000 && bald > 1_000)
        assertEquals(shaven + bald, skin("without: beard", "without: moustache", "without: crown", "wear: bald cap"))
        assertTrue("a cap of cloth would stand off his head", figure.coat(look("without: crown", "wear: bald cap"), blue).worn.isEmpty())
    }

    @Test fun `every famous face can be drawn, and all it is made of can have a colour`() {
        assertEquals(FACES.map { it.id }.toSet(), Head.ALL.keys)
        for (face in FACES) {
            val figure = PlatoFigure(Still(), files, Head.ALL.getValue(face.id))
            for (part in face.parts - setOf(Part.All, Part.Room, Part.Eyes, Part.Teeth)) {
                val dyed = figure.coat(look("face: ${face.id}", "${part.word}: #22cc88"), blue).colours[0].counted().third
                assertTrue("${face.id} has $dyed dots of ${part.word}", dyed > if (part == Part.Lips || part == Part.Brows) 50 else 100)
            }
            assertTrue(face.id, figure.coat(look("face: ${face.id}", "wear: top hat"), blue).colours[0].counted().second > 1_000)
        }
    }

    @Test fun `he can't vanish before something light`() {
        val figure = PlatoFigure(Still(), files)
        val ghost = look("solid: 0.2")
        for ((ground, clear) in listOf(blue to 0.8f, 0xF4F0E8 to 0.55f)) {
            figure.outfit.wear(figure.coat(ghost, ground), atOnce = true)
            assertEquals("%06x".format(ground), clear, figure.outfit.clearer, 0.01f)
        }
    }

    @Test fun `colours come down over him, and clothes gather`() {
        val gl = Still()
        val figure = PlatoFigure(gl, files)
        val outfit = figure.outfit
        val before = gl.changes
        outfit.wear(figure.coat(look("all: #8a2be2", "wear: top hat", "size: 0.7"), blue), atOnce = false)
        assertTrue(outfit.busy)
        assertEquals("nothing jumps", 1f, outfit.across, 0f)
        repeat(20) { outfit.move(0.016f, still = false) }
        assertTrue("some of the way", outfit.busy && outfit.across in 0.6f..0.99f)
        assertTrue(outfit.dressed)

        // Another wish halfway goes on from there.
        val there = outfit.across
        outfit.wear(figure.coat(Look(), blue), atOnce = false)
        assertEquals(there, outfit.across, 0f)
        repeat(300) { outfit.move(0.016f, still = false) }
        assertFalse("he comes to rest", outfit.busy)
        assertFalse("the hat is gone", outfit.dressed)
        assertEquals(1f, outfit.across, 0.01f)
        val rests = gl.changes
        assertTrue(rests > before)
        repeat(10) { outfit.move(0.016f, still = false) }
        assertEquals("nothing is sent while nothing changes", rests, gl.changes)
    }

    @Test fun `without animations a new look is there at once`() {
        val figure = IrisFigure(Still(), files)
        figure.outfit.wear(figure.coat(look("all: #8a2be2", "wear: crown", "upside down: yes"), blue), atOnce = true)
        assertFalse(figure.outfit.busy)
        assertTrue(figure.outfit.dressed)
        assertEquals(Math.PI.toFloat(), figure.outfit.turned, 0.001f)
    }

    @Test fun `moving colours never stop, but he can still come to rest`() {
        val gl = Still()
        val figure = PlatoFigure(gl, files)
        figure.outfit.wear(figure.coat(look("all: rings #ff0000 #0000ff", "moving colours: yes"), blue), atOnce = true)
        assertFalse(figure.outfit.busy)
        val before = gl.changes
        figure.outfit.move(0.016f, still = false)
        assertTrue(gl.changes > before)
    }

    @Test fun `parts keep to themselves`() {
        val coat = BrahmaFigure(Still(), files).coat(Look(mapOf(Part.Beard to Dye(0x22CC88))), blue)
        val (own, gone, dyed) = coat.colours[0].counted()
        assertTrue("$own, $gone and $dyed", dyed in 3_000..own && gone == 0)
    }

    /** Draws nothing, and counts how often numbers are sent. */
    private class Still : Gl {
        var changes = 0
        private var made = 0
        override fun program(name: String, vertex: String, fragment: String, inputs: List<String>) = ++made
        override fun place(program: Int, name: String) = ++made
        override fun use(program: Int) = Unit
        override fun set(place: Int, values: FloatArray) = Unit
        override fun buffer(bytes: ByteBuffer, corners: Boolean) = ++made
        override fun change(buffer: Int, bytes: ByteBuffer) { changes++ }
        override fun layout(sources: List<Source>, corners: Int) = ++made
        override fun draw(shape: Gl.Shape, layout: Int, first: Int, count: Int) = Unit
        override fun corners(layout: Int, count: Int, copies: Int) = Unit
        override fun blend(on: Boolean) = Unit
        override fun depth(test: Boolean, write: Boolean) = Unit
        override fun begin(width: Int, height: Int) = Unit
        override fun end() = Unit
    }
}
