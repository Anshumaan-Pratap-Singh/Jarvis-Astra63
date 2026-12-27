package dev.jarvis.astra63.look

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import dev.jarvis.astra63.core.looks.Dye
import dev.jarvis.astra63.core.looks.Part
import dev.jarvis.astra63.look.figure.SKY
import dev.jarvis.astra63.look.figure.contrast
import dev.jarvis.astra63.look.figure.light
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class RoomTest {
    private fun room(vararg colours: Int, who: Persona = Persona.Iris) = who.room(HisLook(mapOf(Part.Room to Dye(colours.toList()))))
    private fun contrast(a: Color, b: Color) = contrast(light(a.toArgb()), light(b.toArgb()))

    @Test fun `everybody keeps his own room until the owner asks for another`() {
        for (who in Persona.entries) assertSame(who.room, who.room(HisLook(mapOf(Part.All to Dye(0xFF0000)))))
        val numbers = room(0x2FAE4E).numbers()
        assertEquals(SKY.size * 3, numbers.size)
        assertEquals(SKY.size * 3, Persona.Plato.room.numbers().size)
        // What lies between the ends of two colours changes nothing.
        assertArrayEquals(FloatArray(3) { numbers[it] + (numbers[3 + it] - numbers[it]) * 2 / 3 }, numbers.copyOfRange(12, 15), 1e-6f)
    }

    @Test fun `one colour is there just as it was asked for`() {
        for (colour in listOf(0xFFFFFF, 0x000000, 0xFF0000, 0x2FAE4E, 0xFFDC32, 0x8C3CD8, 0x808080)) assertEquals("%06x".format(colour), colour, room(colour).near.toArgb() and 0xFFFFFF)
        assertTrue(room(0x000000).field.dark)
        assertTrue(!room(0xFFFFFF).field.dark)
    }

    @Test fun `words can be read on every room`() {
        val steps = listOf(0, 0x40, 0x80, 0xC0, 0xFF)
        val single = steps.flatMap { r -> steps.flatMap { g -> steps.map { b -> intArrayOf(r shl 16 or (g shl 8) or b) } } }
        val several = listOf(
            intArrayOf(0x000000, 0xFFFFFF), intArrayOf(0xE0202C, 0xFF8C1A, 0xFFDC32, 0x2FAE4E, 0x2F6CF0, 0x8C3CD8), intArrayOf(0xFF9A2E, 0xFFFFFF, 0x138808), intArrayOf(0x0000FF, 0xFFFF00),
        )
        for (who in Persona.entries) for (colours in single + several) {
            val room = room(*colours, who = who)
            val field = room.field
            for (ground in room.ways + field.ground) for (words in listOf(field.line, field.quiet)) {
                assertTrue("${colours.joinToString { "%06x".format(it) }}: ${contrast(words, ground)}", contrast(words, ground) >= 4.45f)
            }
            assertTrue("the button of ${colours[0].toString(16)}", contrast(field.on, field.main) >= 4.45f && contrast(field.main, field.ground) >= 1.75f)
        }
    }
}
