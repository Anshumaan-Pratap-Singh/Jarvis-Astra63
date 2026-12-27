package dev.jarvis.astra63.core.things

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class KeptTest {
    private fun named(words: String) = formNamed(words)?.let { found -> listOfNotNull(found.form.name, found.instead).joinToString(" for ") }

    @Test fun everyOneOpensAndFillsTheBall() {
        val all = KEPT.values.distinct()
        assertTrue("${all.size}", all.size > 1_000)
        for (kept in all) {
            val cloud = kept.cloud(24_000)
            assertTrue("${kept.names}: ${cloud.size}", cloud.size in 16_000..36_000)
            val far = (0 until cloud.size).maxOf { i -> sqrt((0..2).sumOf { (cloud.at[i * 3 + it] * cloud.at[i * 3 + it]).toDouble() }) }
            assertTrue("${kept.names}: $far", far in 0.93..1.06)
            for (i in 0 until cloud.size step 97) assertEquals(1.0, (0..2).sumOf { (cloud.ways[i * 3 + it] * cloud.ways[i * 3 + it]).toDouble() }, 0.01)
            assertNotNull(formNamed(kept.names.first(), near = false))
        }
    }

    @Test fun thereAreAsManyDotsAsWanted() {
        for (name in listOf("a lotus flower", "a tiger", "the Colosseum")) {
            val many = formNamed(name)!!.form.cloud(48_000).size
            assertTrue("$name: $many", many in 38_000..60_000)
        }
    }

    @Test fun namesAreWrittenAsTheyShouldBe() {
        for ((words, name) in listOf(
            "the colosseum" to "the Colosseum", "colosseum" to "the Colosseum", "coliseum" to "the Colosseum", "statue of liberty" to "the Statue of Liberty", "a german shepherd" to "a German shepherd", "ganesh" to "Ganesha", "lord ganesha" to "Ganesha", "mars" to "Mars", "the planet Mars" to "Mars",
            "killer whale" to "a killer whale", "an airplane" to "an airplane", "a ufo" to "a UFO", "bamboo" to "bamboo", "the taj mahal" to "the Taj Mahal", "a black hole" to "a black hole", "a christmas tree" to "a Christmas tree", "a unicorn" to "a unicorn", "an owl" to "an owl",
        )) assertEquals(words, name, named(words))
    }

    @Test fun aPhotographedThingTakesAnotherColourInAllItsShades() {
        for (name in listOf("tiger", "frog", "elephant")) {
            val plain = formNamed("a $name")!!.form.cloud(4_000); val blue = formNamed("a blue $name")!!.form.cloud(4_000)
            assertTrue("$name: ${blues(plain)} to ${blues(blue)}", blues(blue) > 0.35f && blues(blue) > blues(plain) + 0.3f)
            assertTrue(name, blue.colours.distinct().size > 20)
        }
    }

    @Test fun anotherColourIsForThePetalsAndNotForTheStem() {
        for (name in listOf("rose", "tulip")) {
            val plain = formNamed("a $name")!!.form.cloud(4_000); val blue = formNamed("a blue $name")!!.form.cloud(4_000)
            fun part(rgb: Int, k: Int) = rgb shr (16 - 8 * k) and 255
            val (petals, stem) = listOf(0 to 1, 1 to 0).map { (more, less) ->
                val these = plain.colours.indices.filter { part(plain.colours[it], more) > part(plain.colours[it], less) + 15 }
                assertTrue("$name: ${these.size}", these.size > 200)
                these.count { isBlue(blue.colours[it]) } / these.size.toFloat()
            }
            assertTrue("$name: petals $petals, stem $stem", petals > 0.7f && stem < 0.1f)
        }
    }

    private fun isBlue(rgb: Int) = (rgb and 255) > (rgb shr 16 and 255) + 20
    private fun blues(cloud: Cloud) = cloud.colours.count(::isBlue) / cloud.size.toFloat()

    @Test fun everyMakerIsNamed() {
        val makers = makersOfThings()
        assertTrue(makers.size > 1_000)
        for (line in makers) assertTrue(line, Regex("[^:]+: “.*” by .+, (?:CC BY 4\\.0|CC0 1\\.0), https://sketchfab\\.com/3d-models/[0-9a-f]{32}").matches(line))
    }
}
