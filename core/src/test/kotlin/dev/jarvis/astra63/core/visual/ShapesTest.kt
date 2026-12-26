package dev.jarvis.astra63.core.visual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Fractals and well-known shapes, which are worked out and never left to a model. */
class ShapesTest {
    private fun frame(source: String, values: Map<String, Double> = emptyMap()) = readPicture(source)!!.let { picture ->
        picture.frame(Moment(360f, picture.height(360f), values, deep = true) { text, size, _ -> text.length * size * 0.5f })
    }

    private fun bodies(source: String) = frame("space\n$source").marks

    @Test fun drawsWhatTheOwnerNames() {
        for ((asked, wanted) in listOf(
            "show me the Mandelbrot set" to "fractal mandelbrot", "Draw a Julia set" to "fractal julia", "can you show me a fractal" to "fractal mandelbrot",
            "draw the sierpinski triangle" to "fractal sierpinski", "Sierpinski pyramid" to "sculpture sierpinski pyramid", "show me the mandelbrot set in 3d" to "sculpture mandelbulb", "draw the mandelbrot landscape" to "sculpture mandelbrot mountain",
            "show me a Klein bottle" to "sculpture klein bottle", "draw a figure eight knot" to "sculpture figure eight knot", "menger sponge" to "sculpture menger sponge",
        )) assertTrue("$asked gives ${exactPicture(asked)}", exactPicture(asked).orEmpty().lines().last().startsWith(wanted))
        for (asked in listOf("who was Mandelbrot", "why is it called a Klein bottle", "what do you know about knots")) assertNull(asked, exactPicture(asked))
    }

    @Test fun everyShapeHasSomethingToSeeInsideItsPlace() {
        for (shape in Sculpture.entries) {
            val picture = readPicture("title x\nspace\nsculpture ${shape.names[0]}")
            assertNotNull(shape.name, picture)
            val high = picture!!.height(360f)
            val meshes = frame(picture.source).marks.filterIsInstance<Mesh>()
            assertTrue("${shape.name} is empty", meshes.sumOf { it.corners } > 20)
            for (mesh in meshes) for (i in mesh.points.indices step 2) {
                assertTrue("${shape.name} at ${mesh.points[i]}, ${mesh.points[i + 1]}", mesh.points[i] in -4f..364f && mesh.points[i + 1] in -4f..high + 4)
            }
        }
    }

    @Test fun theMandelbrotSetIsRight() {
        val image = frame("fractal mandelbrot").marks.filterIsInstance<Raster>().single()
        // The middle of the view is -0.62, which never runs away, and the corners do so at once.
        val middle = image.colours[image.rows / 2 * image.columns + image.columns / 2]
        assertTrue((0..2).all { middle shr (8 * it) and 0xFF < 40 })
        assertTrue(image.colours[0] and 0xFF > 90)
        val all = image.colours.count { colour -> (0..2).all { colour shr (8 * it) and 0xFF < 24 } }.toDouble() / image.colours.size
        // Its area is 1.5066, and the view shows 3.2 by 2.5.
        assertEquals(1.5066 / (3.2 * 2.5), all, 0.03)
    }

    @Test fun twoFingersGoDeeperAndNothingIsWorkedOutTwice() {
        val picture = readPicture("fractal mandelbrot")!!
        assertTrue(picture.turns)
        fun image(values: Map<String, Double>) = picture.frame(Moment(360f, picture.height(360f), values, deep = true) { _, _, _ -> 1f }).marks.filterIsInstance<Raster>().single().colours
        val whole = image(emptyMap())
        assertTrue(whole === image(emptyMap()))
        assertTrue(!whole.contentEquals(image(mapOf(ZOOM to 3.0))))
    }

    @Test fun neverABallThatIsCalledACone() {
        assertTrue(bodies("ball 0, 0, 0, 2 orange").any { it is Disc && it.ball })
        for (name in listOf("Cone", "a cylinder", "Pyramid", "the cube", "Torus")) for (line in listOf("ball 0, 0, 0, 2 orange", "sphere 0, 0, 0, 2 orange")) {
            val marks = bodies("$line \"$name\"")
            assertTrue("$line $name", marks.none { it is Disc && it.ball } && marks.any { it is Mesh })
        }
        assertTrue(bodies("block 0, 0, 0, 3, 3, 3 \"Sphere\"").any { it is Disc && it.ball })
        // Those are names of things, not of shapes.
        for (name in listOf("Sun", "Traffic cone", "Ice cream cone")) assertTrue(name, bodies("ball 0, 0, 0, 2 \"$name\"").any { it is Disc && it.ball })
    }
}
