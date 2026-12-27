package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.images.Brush
import dev.jarvis.astra63.core.images.ImitationWorkshop
import dev.jarvis.astra63.core.images.imitationBrush
import dev.jarvis.astra63.core.visual.Pixels
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

private const val SIDE = Brush.SIZE

class FilmsTest {
    @get:Rule val folder = TemporaryFolder()

    // ---- What is told ----

    private val robot = """
        Here is your film:
        **Tell:** A small robot lived alone on a hill of old machines.
        **Show:** a small rusty robot on a hill of scrap metal, grey sky, storybook illustration

        2. Tell: "One day a bird sat down on its shoulder."
        2. Show: "a small rusty robot with a blue bird on its shoulder, sunrise, oil painting."
        Show: a picture that nobody tells anything about
        Tell: And it never was alone again.
    """.trimIndent()

    @Test fun readsTheStoryThatAModelWrote() {
        val script = Script.from(robot, 5)!!
        assertTrue(script.told)
        assertEquals(listOf("A small robot lived alone on a hill of old machines.", "One day a bird sat down on its shoulder."), script.shots.map { it.say })
        // All of it is painted in the way that it began with.
        assertEquals(listOf("a small rusty robot on a hill of scrap metal, grey sky, storybook illustration", "a small rusty robot with a blue bird on its shoulder, sunrise, storybook illustration"), script.shots.map { it.see })
        assertEquals(2, script.shots.map { it.seed }.toSet().size)
        assertNull(Script.from("I can’t write films.", 5))
        assertNull(Script.from("Tell: Only one.\nShow: one place", 5))
        assertEquals(Script.MOST, Script.from((1..9).joinToString("\n") { "Tell: Part $it.\nShow: place $it" }, 5)!!.shots.size)
    }

    @Test fun aFilmWithoutAStoryIsAsLongAsItShouldBe() {
        for (seconds in listOf(3, 6, 12, 20, 45, 60)) {
            val script = Script.of("a fox", 7, seconds)
            assertFalse(script.told)
            assertEquals(seconds.toFloat(), script.shots.sumOf { it.seconds.toDouble() }.toFloat() - (script.shots.size - 1) * Film.OVER, 0.01f)
            assertTrue(script.shots.all { it.seconds < 9 && it.see.startsWith("a fox") } && script.shots.map { it.see }.toSet().size == script.shots.size)
        }
        assertEquals(2, Script.of("a fox", 7, null).shots.size)
        assertEquals(listOf("a fox" to 7L), Script.of("a fox", 7).shots.map { it.see to it.seed })
    }

    @Test fun asksForAsManyPartsAsFitIntoTheTime() {
        fun parts(seconds: Int?) = Regex("in (\\d) parts").find(scriptPrompt(1, "a robot", seconds).message)!!.groupValues[1].toInt()
        assertEquals(listOf(4, 2, 5, 6), listOf(null, 12, 30, 60).map { parts(it) })
    }

    @Test fun nobodyHasToReadMuchAtOnce() {
        val told = "When she was about to give up, she heard a sound like the breathing of a giant, somewhere far behind the last of the hills."
        val parts = glances(told)
        assertEquals(told, parts.joinToString(" "))
        assertTrue(parts.all { it.length in 15..60 })
        assertEquals("When she was about to give up,", parts.first())
        assertEquals(listOf("And it never was alone again."), glances(" And it never was alone again. "))
        assertEquals(130, glances("a".repeat(130)).sumOf { it.length })
    }

    // ---- What moves ----

    private fun image(colour: (x: Int, y: Int) -> Int = { _, _ -> 0x808080 }) = Pixels(SIDE, SIDE, IntArray(SIDE * SIDE) { colour(it % SIDE, it / SIDE) })
    private fun near(of: (x: Float, y: Float) -> Float) = FloatArray(SIDE * SIDE) { of((it % SIDE) / SIDE.toFloat(), (it / SIDE) / SIDE.toFloat()) }
    private fun FloatArray.at(x: Double, y: Double) = this[(y * SIDE).toInt() * SIDE + (x * SIDE).toInt()]

    @Test fun onlyARealSkyGoesPast() {
        val sky = Moving.of("a house on a hill", image(), near { _, y -> if (y < 0.5f) 0f else 0.6f })
        assertTrue(sky.any)
        assertEquals(1f, sky.drifts.at(0.5, 0.2), 0.01f)
        assertEquals(0f, sky.drifts.at(0.5, 0.52), 0.01f)
        // A thin tower keeps its top, which may be too thin to be seen as something near, and the sky beside it goes past.
        val tower = Moving.of("a lighthouse", image(), near { x, y -> if (y > 0.7f || y > 0.4f && abs(x - 0.5f) < 0.02f) 0.6f else 0f })
        assertEquals(0f, tower.drifts.at(0.5, 0.385), 0.05f)
        assertEquals(1f, tower.drifts.at(0.5, 0.2), 0.01f)
        assertEquals(1f, tower.drifts.at(0.56, 0.42), 0.05f)
        assertEquals(0f, tower.drifts.at(0.56, 0.69), 0.05f)
        // A wood in the distance is nearly as far, and stays where it is.
        assertFalse(Moving.of("a path in a forest", image(), near { _, y -> if (y < 0.5f) 0.02f else 0.6f }).any)
    }

    @Test fun theSkyKeepsItsLight() {
        val sky = Moving.of("a house on a hill", image(), near { _, y -> if (y < 0.5f) 0f else 0.6f })
        val (first, second) = sky.even(listOf(image(), image { _, _ -> 0xB09070 }))
        assertEquals(0xFF808080.toInt(), second.colours[100 * SIDE + 100])
        assertEquals(first.colours[100 * SIDE + 100] and 0xFFFFFF, second.colours[100 * SIDE + 100] and 0xFFFFFF)
        // The ground isn’t taken from it.
        assertEquals(0xB09070, second.colours[400 * SIDE + 100] and 0xFFFFFF)
    }

    @Test fun waterAndFireChangeWhereTheyAre() {
        val flat = near { _, y -> if (y < 0.4f) 0f else (y - 0.4f) * 1.5f }
        val sea = Moving.of("a lighthouse by the sea", image(), flat)
        assertEquals(1f, sea.changes.at(0.5, 0.8), 0.01f)
        assertEquals(0f, sea.changes.at(0.5, 0.2), 0.01f)
        assertFalse(sea.fire)
        // The same shape is a field when nobody spoke of water.
        assertEquals(0f, Moving.of("a tractor on a field", image(), flat).changes.max(), 0f)
        val fire = Moving.of("a campfire", image { x, y -> if (x in 200..300 && y in 200..300) 0xFFA020 else 0x202020 }, near { _, _ -> 0.5f })
        assertTrue(fire.fire && fire.changes.at(0.5, 0.5) > 0.9f && fire.changes.at(0.1, 0.1) == 0f)
        val motion = fire.motion(1)
        assertEquals(64 * 64, motion.changes.size)
        assertTrue(motion.changes[31 * 64 + 31] > 0.9f)
    }

    @Test fun theAirIsAsTheDescriptionSays() {
        for ((see, air) in listOf("a lighthouse in a storm" to Air.Storm, "a fox in the snow" to Air.Snow, "a rainbow over a field" to null, "a rainy street" to Air.Rain, "a campfire" to Air.Embers, "a coral reef" to Air.Bubbles, "a red car" to null)) assertEquals(see, air, Air.of(see))
        assertEquals(0f, Air.Rain.flash(3f, 1), 0f)
        assertTrue((0..200).any { Air.Storm.flash(it / 20f, 1) > 0.5f })
    }

    // ---- The whole film ----

    private fun make(script: Script, workshop: ImitationWorkshop, shown: ArrayList<Int>, captions: ArrayList<Triple<String, Float, Float>>, voice: (String) -> Said?) = runBlocking {
        Studio(imitationBrush(folder.root, workshop), workshop, together = 2, { voice(it) }, { words, from, to ->
            captions += Triple(words, from, to)
            Caption(from, to, 100, 600, 4, 4, IntArray(16) { 0xFFFFFFFF.toInt() })
        }).make(script) { place, _ -> shown += place }
    }

    /** A sky above ground that comes nearer. */
    private fun outside(file: String, size: Int) = if (file == Distance.FILE) FloatArray(size) { if (it < size / 2) 0f else (it - size / 2f) / size * 2 } else null

    @Test fun eachPlaceIsSeenForAsLongAsSomebodyTellsAboutIt() {
        val workshop = ImitationWorkshop(::outside)
        val shown = ArrayList<Int>()
        val captions = ArrayList<Triple<String, Float, Float>>()
        val script = Script(listOf(Shot("hi", "A short one.", 1, 5f), Shot("hi", "And then there was a much longer one, which took its time.", 2, 5f)))
        val reel = make(script, workshop, shown, captions) { said -> Said(ShortArray(22_050 * if (said.startsWith("And")) 8 else 2) { if (it % 40 < 20) 9_000 else -9_000 }, 22_050) }
        // 5 seconds, then 0.7 + 8 + 0.9, and 0.8 of them at once.
        assertEquals(13.8f, reel.film.seconds, 0.01f)
        assertEquals((reel.film.seconds * Reel.RATE).toInt() * 2, reel.sound.size)
        assertEquals(shown.sorted(), shown)
        assertEquals(setOf(1, 2), shown.toSet())
        assertEquals(listOf("A short one."), captions.filter { it.second < 4 }.map { it.first })
        assertEquals("And then there was a much longer one, which took its time.", captions.drop(1).joinToString(" ") { it.first })
        assertEquals(0.7f, captions[0].second, 0.01f)
        assertEquals(4.2f + 0.7f, captions[1].second, 0.01f)
        assertEquals(4.2f + 0.7f + 8, captions.last().third, 0.01f)

        val frame = IntArray(Film.SIZE * Film.SIZE)
        fun light() = frame.sumOf { (it shr 8 and 255).toLong() } / frame.size
        reel.film.draw(0, frame)
        assertEquals(0L, light())
        reel.film.draw(40, frame)
        assertTrue(light() > 60)
        assertEquals(0xFFFFFF, frame[602 * Film.SIZE + 102] and 0xFFFFFF)
        // While one place goes over into the next.
        reel.film.draw(135, frame)
        assertTrue(light() > 60)
        reel.film.draw(reel.film.frames - 1, frame)
        assertTrue(light() < 10)
    }

    @Test fun withoutAVoiceTheWordsStayAsLongAsTheyTakeToRead() {
        val captions = ArrayList<Triple<String, Float, Float>>()
        val told = "This sentence is long enough that nobody could read it in five seconds, however hard they tried to do it."
        val reel = make(Script(listOf(Shot("hi", told, 1, 5f), Shot("hi", "And this one isn’t.", 2, 5f))), ImitationWorkshop(::outside), ArrayList(), captions) { null }
        assertTrue(reel.film.seconds > 11)
        assertTrue(captions.size >= 3 && captions.zipWithNext().all { (one, next) -> one.third <= next.second + 0.01f })
    }

    @Test fun whereNothingMovesOneImageIsEnough() {
        val workshop = ImitationWorkshop { file, size -> if (file == Distance.FILE) FloatArray(size) { 0.5f } else null }
        make(Script.of("hi", 3), workshop, ArrayList(), ArrayList()) { null }
        assertEquals(4, workshop.tried.count { it.file == "unet-0.tflite" })
        val outdoors = ImitationWorkshop(::outside)
        make(Script.of("hi", 3), outdoors, ArrayList(), ArrayList()) { null }
        assertEquals(4 + 4 * 2, outdoors.tried.count { it.file == "unet-0.tflite" })
    }

    // ---- What is heard ----

    private fun loud(sound: ShortArray, from: Float, to: Float) = sqrt((from * Reel.RATE).toInt().let { start -> (start until (to * Reel.RATE).toInt()).sumOf { sound[it * 2].toDouble() * sound[it * 2] } / ((to - from) * Reel.RATE) })

    @Test fun knowsWhatAPlaceSoundsLike() {
        for ((see, noises) in listOf(
            "a lighthouse in a storm" to setOf(Noise.Rain, Noise.Thunder, Noise.Wind, Noise.Waves), "a fox in the snow" to setOf(Noise.Wind), "a coral reef under water" to setOf(Noise.Deep),
            "a campfire at night" to setOf(Noise.Fire, Noise.Crickets), "a forest in spring" to setOf(Noise.Birds), "an old library" to emptySet(), "a busy city street" to setOf(Noise.Street), "an astronaut under the stars" to emptySet(),
        )) assertEquals(see, noises, Noise.of(see).toSet())
    }

    @Test fun everyPlaceIsHeardAndNoneIsTooLoud() {
        for (see in listOf("a lighthouse in a storm", "a river", "a campfire", "a forest", "a field at night", "a coral reef", "a city street", "an old library")) {
            val sound = Soundtrack(listOf(Heard(see, 0f, 6f, 5)), 6f, told = false).make()
            assertEquals(6 * Reel.RATE * 2, sound.size)
            assertTrue(see, loud(sound, 1f, 4.5f) > 150)
            assertTrue(see, sound.maxOf { abs(it.toInt()) } <= 32_000)
            // It comes and goes softly, and isn’t the same in both ears.
            assertTrue(see, abs(sound[0].toInt()) < 50 && abs(sound.last().toInt()) < 50)
            assertTrue(see, (0 until sound.size / 2).any { sound[it * 2] != sound[it * 2 + 1] })
        }
    }

    @Test fun everythingElseIsQuieterWhileSomebodySpeaks() {
        // A voice that says nothing, so that only the rest is heard.
        val sound = Soundtrack(listOf(Heard("rain", 0f, 10f, 5, Said(ShortArray(16_000 * 4), 16_000), before = 3f)), 10f, told = false).make()
        assertTrue(loud(sound, 3.5f, 6.5f) < loud(sound, 1f, 2.4f) * 0.6)
        assertTrue(loud(sound, 7.8f, 8.7f) > loud(sound, 3.5f, 6.5f) * 1.5)
        // However quietly it was made, a voice is as loud as a voice.
        fun spoken(level: Int) = Soundtrack(listOf(Heard("a red car", 0f, 4f, 5, Said(ShortArray(16_000 * 2) { if (it % 40 < 20) level.toShort() else (-level).toShort() }, 16_000), before = 1f)), 4f, told = false).make()
        assertEquals(loud(spoken(20_000), 1.2f, 2.8f), loud(spoken(1_000), 1.2f, 2.8f), 200.0)
    }

    @Test fun theSameFilmSoundsTheSame() {
        fun make() = Soundtrack(listOf(Heard("a dark forest", 0f, 5f, 8)), 5f, told = true).make()
        assertArrayEquals(make(), make())
    }
}
