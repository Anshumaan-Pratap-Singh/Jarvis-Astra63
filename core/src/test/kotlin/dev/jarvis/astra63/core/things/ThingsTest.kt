package dev.jarvis.astra63.core.things

import dev.jarvis.astra63.core.looks.dyeSaid
import dev.jarvis.astra63.core.visual.dots
import dev.jarvis.astra63.core.visual.exactPicture
import dev.jarvis.astra63.core.visual.readPicture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.sqrt

class ThingsTest {
    private fun named(words: String) = formNamed(words)?.let { found -> listOfNotNull(found.form.name, found.instead).joinToString(" for ") }

    @Test fun findsWhatIsMeant() {
        for ((words, name) in listOf(
            "a dragon" to "a dragon", "dragons" to "a dragon", "the Eiffel Tower" to "the Eiffel Tower", "Eiffel Tower" to "the Eiffel Tower", "a giant scary dragon in 3D" to "a dragon", "a 3D model of a cat" to null, "butterflies" to "a butterfly", "an elephant" to "an elephant",
            "a blue dragon" to "a blue dragon", "a red and gold dragon" to "a red and gold dragon", "a dragon made of gold" to "a dragon made of gold", "a dark green car" to "a dark green car", "an orange cat" to "an orange cat", "a polar bear" to "a polar bear", "DNA" to "DNA", "a UFO" to "a UFO",
            "a wolf" to "a wolf", "Big Ben" to "Big Ben", "a grey wolf" to "a grey wolf", "a pirate ship" to "a pirate ship", "a unicorn" to "a unicorn", "a hot dog" to "a hot dog", "a doctor of time" to null, "nothing" to null, "" to null,
        )) assertEquals(words, name, named(words))
        assertNull(formNamed("a werewolf hunter", near = false))
    }

    @Test fun theKindBehindANameChangesNothing() {
        for ((words, name) in listOf(
            "a lotus flower" to "a lotus flower", "a beautiful lotus flower" to "a lotus flower", "a blue lotus flower" to "a blue lotus flower", "a rose flower" to "a rose flower", "a cherry blossom" to "a cherry blossom", "a lion animal" to "a lion",
            "a wedding cake" to "a wedding cake", "a moon cake" to "a cake for a moon cake", "a cat on a car" to null,
        )) assertEquals(words, name, named(words))
    }

    @Test fun everyNearThingIsThere() {
        for (thing in Things.all) assertNotNull(thing.name, formNamed(thing.name, near = false))
        for (words in listOf("bull", "triceratops", "werewolf", "motorbike", "sphinx", "ruby", "raven", "tennis ball", "golden retriever", "throne")) assertTrue(words, formNamed(words)!!.form.cloud(400).size > 200)
    }

    @Test fun coloursAreTheOnesAskedFor() {
        val plain = Things.all.first { it.name == "dragon" }.cloud(4_000); val blue = plain.recoloured(checkNotNull(dyeSaid("blue")))
        assertEquals(plain.size, blue.size)
        val share = blue.colours.count { (it and 255) > (it shr 16 and 255) + 40 } / blue.size.toFloat()
        assertTrue("$share", share > 0.4f)
        // Its horns and eyes keep theirs.
        assertTrue(blue.colours.indices.any { blue.colours[it] == plain.colours[it] })
    }

    @Test fun solidPicturesBecomeDotsToo() {
        val cube = readPicture(exactPicture("draw a cube in 3D")!!)!!.dots(6_000)!!
        assertTrue("${cube.size}", cube.size in 5_900..6_000)
        // All on the outside, and as many on each side.
        val far = (0 until cube.size).maxOf { i -> sqrt((0..2).sumOf { (cube.at[i * 3 + it] * cube.at[i * 3 + it]).toDouble() }) }
        assertEquals(1.0, far, 0.01)
        assertEquals(6, (0 until cube.size).groupBy { i -> (0..2).map { Math.round(cube.ways[i * 3 + it] * 10) } }.also { sides -> for (side in sides.values) assertTrue("${side.size}", abs(side.size - 1000) < 60) }.size)
        for (i in 0 until cube.size) assertTrue((0..2).sumOf { (cube.at[i * 3 + it] * cube.ways[i * 3 + it]).toDouble() } > 0)
        val ball = readPicture(exactPicture("draw a sphere in 3D")!!)!!.dots(3_000)!!
        for (i in 0 until ball.size) assertTrue((0..2).sumOf { (ball.at[i * 3 + it] * ball.ways[i * 3 + it]).toDouble() } > 0.9)
        assertNull(readPicture(exactPicture("plot sin x")!!)!!.dots(100))
    }
}
