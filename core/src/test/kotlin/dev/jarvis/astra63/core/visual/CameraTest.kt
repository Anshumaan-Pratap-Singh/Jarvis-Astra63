package dev.jarvis.astra63.core.visual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CameraTest {
    @Test fun theQuickWayAgreesWithThePlainWay() {
        val camera = Camera(0.7, -0.4, Spot3(1.0, 2.0, -1.0), 180.0, 120.0, 14.0, 6.0)
        val x = FloatArray(1); val y = FloatArray(1); val near = DoubleArray(1)
        for (at in listOf(Spot3(3.0, -1.0, 2.0), Spot3(-4.0, 5.0, 0.5))) {
            val seen = camera.place(at)
            camera.place(at.x, at.y, at.z, 0, x, y, near)
            assertEquals(seen.x, x[0], 1e-3f)
            assertEquals(seen.y, y[0], 1e-3f)
            assertEquals(seen.near, near[0], 1e-9)
            val way = at.unit
            assertEquals(lit(camera.seen(way)), camera.light(way.x, way.y, way.z), 1e-5f)
        }
    }

    @Test fun smallThingsHaveFewSides() {
        val camera = Camera(0.0, 0.3, Spot3(0.0, 0.0, 0.0), 180.0, 120.0, 10.0, 10.0)
        val sides = listOf(0.1, 0.3, 1.0, 5.0, 50.0).map { camera.sides(Spot3(0.0, 0.0, 0.0), it, 30) }
        assertEquals(sides.sorted(), sides)
        assertTrue("$sides", sides[1] in 4..8 && sides.last() == 30)
    }
}
