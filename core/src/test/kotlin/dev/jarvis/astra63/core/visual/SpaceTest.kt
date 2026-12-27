package dev.jarvis.astra63.core.visual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SpaceTest {
    private fun drawn(request: String) = exactPicture(request)?.lines()?.filter { !it.startsWith("say ") && !it.startsWith("title ") }?.joinToString("\n")

    private fun frame(source: String, values: Map<String, Double> = emptyMap(), seconds: Double = 0.0, deep: Boolean = true) =
        readPicture(source)!!.let { it.frame(moment(393f, it.height(393f), values, seconds, deep = deep)) }

    private val saddle = "title A saddle\nsurface x^2 - y^2 from -2 to 2"

    @Test fun readsEverySolid() {
        val reader = pictureReader()
        reader.add(
            """
            space spin tilt 20
            axes "x" "y" "z"
            ball 0, 0, 0, 2 blue "Ball"
            block 4, 0, 0, 1, 2, 3 red
            cube -4, 0, 0, 1 green
            rod 0, 0, 0, 3, 4, 5 orange
            vector (0, 0, 0), (1, 2, 3) "v"
            cylinder 0, 4, 0, 1, 2
            cone 0, -4, 0, 1, 2
            torus 4, 4, 0, 1, 0.3
            pyramid -4, -4, 0, 2, 2
            ring 0, 0, 0, 5 quiet
            disc 0, 0, -3, 5 faint
            face 0, 0, 0, 1, 0, 0, 0, 1, 1
            note 0, 0, 4 "Hello"
            repeat k from 1 to 5: ball k, k, k, 0.2
            curve cos(s), sin(s), s/3 for s from 0 to 9
            """.trimIndent(),
        )
        reader.finish()
        assertEquals(emptyList<String>(), reader.problems)
        val picture = reader.picture!!
        assertTrue(picture.turns && picture.moves)
        assertTrue(picture.describe(), "Ball" in picture.describe() && "three dimensions" in picture.describe())
        assertEquals(picture.source, readPicture(picture.source)!!.source)
    }

    @Test fun aFingerTurnsAScene() {
        val before = frame(saddle)
        val down = before.touch(200f, 150f, true)
        val held = frame(saddle, down)
        assertEquals(before.marks.filterIsInstance<Mesh>().first().points.toList(), held.marks.filterIsInstance<Mesh>().first().points.toList())
        val turned = down + held.touch(300f, 150f, false)
        assertNotEquals(before.marks.filterIsInstance<Mesh>().first().points.toList(), frame(saddle, turned).marks.filterIsInstance<Mesh>().first().points.toList())
        assertTrue(turned.getValue(TURNED) > down.getValue(TURNED))
    }

    @Test fun aSurfaceSaysItsHeightWhereItIsTouched() {
        val before = frame(saddle)
        val said = frame(saddle, before.touch(200f, 180f, true)).readout
        assertNotNull(said)
        val (x, y, z) = Regex("""[−\d.]*\d""").findAll(said!!).map { it.value.replace('−', '-').toDouble() }.toList()
        assertEquals(said, x * x - y * y, z, 0.08)
    }

    @Test fun nearThingsHideFarOnes() {
        // The red ball is nearer to the owner, whichever was written first.
        for (order in listOf("ball 0, -3, 0, 1 red\nball 0, 3, 0, 1 blue", "ball 0, 3, 0, 1 blue\nball 0, -3, 0, 1 red")) {
            val balls = frame("space turn 0 tilt 0\n$order").marks.filterIsInstance<Disc>()
            assertEquals(listOf(Ink.Blue, Ink.Red), balls.map { it.ink })
            assertTrue(balls[1].radius > balls[0].radius)
        }
    }

    @Test fun drawingsStandOutUnlessTheyAreFlat() {
        val face = "circle 0, 0, 5 yellow\ncircle -2, 1, 0.5 black\nbox 0, -2, 3, 1 red"
        assertTrue(readPicture(face)!!.turns)
        assertTrue(frame(face).marks.any { it is Mesh })
        assertTrue(frame(face).marks.any { it is Disc && it.ball && it.ink == Ink.Black })
        assertTrue(frame(face, deep = false).marks.none { it is Mesh || it is Disc && it.ball })
        assertFalse(readPicture("$face\nflat")!!.turns)
        assertTrue(frame("$face\nflat").marks.none { it is Mesh })
        for (graph in listOf("plot x^2 from -2 to 2", "bars \"A\" 3, \"B\" 5", "points 1 2, 3 4, 5 6", "steps \"A\" -> \"B\"")) {
            assertFalse(graph, readPicture(graph)!!.turns)
            assertTrue(graph, frame(graph).marks.none { it is Mesh })
        }
    }

    /** In a drawing that stands out, a finger still finds what it sees. */
    @Test fun aTurnedDrawingIsTouchedWhereItIsSeen() {
        val source = "circle -4, 0, 1 red \"One\"\ncircle 4, 0, 1 blue \"Two\""
        val turned = mapOf(TURNED to 0.6, TILTED to 0.3)
        val two = frame(source, turned).marks.filterIsInstance<Disc>().first { it.ink == Ink.Blue }
        val chosen = turned + frame(source, turned).touch(two.x, two.y, true)
        assertEquals("Two.", frame(source, chosen).readout)
    }

    @Test fun surfacesPlanesAndSolidsNeedNoModel() {
        assertEquals("surface x^2 + y^2 for x from -3 to 3 for y from -3 to 3", drawn("plot z = x^2 + y^2"))
        assertEquals("surface sin(x)*cos(y) for x from -3 to 3 for y from -3 to 3", drawn("draw sin x cos y in 3D"))
        assertEquals("surface x^2 - y^2 for x from -3 to 3 for y from -3 to 3", drawn("show me a saddle"))
        assertEquals("surface x*y for x from -1 to 1 for y from -1 to 1", drawn("plot z = xy from -1 to 1"))
        assertTrue(drawn("draw the plane x + 2y + 3z = 6")!!.contains("surface (6 - (1)*x - (2)*y)/(3)"))
        assertTrue(drawn("plot x^2 + y^2 + z^2 = 9")!!.contains("ball 0, 0, 0, 3 blue faint"))
        assertEquals("space\ncube 0, 0, 0, 3 red", drawn("draw a red cube"))
        assertTrue(drawn("draw a cube, a sphere and a cone")!!.lines().size == 7)
        assertTrue(drawn("draw the vectors (1, 2, 3) and (0, 1, -2)")!!.contains("vector 0, 0, 0, 0, 1, -2 blue"))
        assertTrue(exactPicture("show me the cross product of (1,0,0) and (0,1,0)")!!.contains("(0, 0, 1)"))
        assertEquals(20, drawn("draw an icosahedron")!!.lines().count { it.startsWith("face") })
        assertEquals("plot x^2 from -5 to 5 blue", drawn("plot x^2"))
        assertNull(drawn("draw a box in the attic"))
        for (request in listOf("plot z = x^2 + y^2", "draw a tetrahedron", "draw the plane x + 2y + 3z = 6", "plot x^2 + y^2 + z^2 = 9", "draw a triangular prism", "show me the vectors (1,2,3) and (3,0,1)", "draw a helix")) {
            assertEquals(request, Wish.New, pictureWish(request))
            val reader = pictureReader()
            reader.add(exactPicture(request)!!)
            reader.finish()
            assertEquals(request, emptyList<String>(), reader.problems)
        }
    }

    @Test fun changesHowItIsSeen() {
        val cube = exactPicture("draw a cube")!!
        for ((request, line) in listOf("show it from above" to "space tilt 90", "from the side" to "space turn 90 tilt 8", "make it spin" to "space spin", "spin it" to "space spin")) {
            assertEquals(request, Wish.Change, pictureWish(request, cube))
            assertTrue(request, line in exactChange(request, cube)!!.lines())
        }
        val face = "say A face.\ntitle A face\ncircle 0, 0, 5 yellow"
        val flat = exactChange("make it flat", face)!!
        assertFalse(readPicture(flat)!!.turns)
        assertTrue(readPicture(exactChange("make it 3D", flat)!!)!!.turns)
    }

    @Test fun flatThingsStayFlat() {
        for (request in listOf("draw a triangle", "draw the flag of France", "a 2D picture of a house", "draw a right angle")) assertTrue(request, wantsFlat(request))
        for (request in listOf("draw a house", "draw an atom", "draw a 3D triangle", "draw a dog")) assertFalse(request, wantsFlat(request))
    }

    /** One frame has to be ready well within a screen refresh, even on a phone that is several times slower. */
    @Test fun isQuick() {
        val picture = readPicture(saddle)!!
        val height = picture.height(393f)
        repeat(60) { picture.frame(moment(393f, height, mapOf(TURNED to it * 0.1), deep = true)) }
        val start = System.nanoTime()
        repeat(60) { picture.frame(moment(393f, height, mapOf(TURNED to it * 0.1), deep = true)) }
        val each = (System.nanoTime() - start) / 60 / 1e6
        println("A surface takes $each ms")
        assertTrue("$each ms", each < 12)
    }
}
