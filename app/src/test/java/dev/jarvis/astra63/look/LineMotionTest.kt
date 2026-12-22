package dev.jarvis.astra63.look

import dev.jarvis.astra63.core.visual.Disc
import dev.jarvis.astra63.core.visual.Ink
import dev.jarvis.astra63.core.visual.Stroke
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.sin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LineMotionTest {
    private val line = LineMotion()

    private fun run(mode: LineMode, ms: Int, level: Float = 0f, trace: FloatArray? = null): Boolean {
        var moving = true
        repeat(ms / 16) { moving = line.step(16f, mode, level, 390f, 300f, 680f, trace) }
        return moving
    }

    private fun highest() = line.y.maxOf { abs(it) }

    @Test fun everyChangeStartsWhereTheLineIs() {
        for (from in LineMode.entries) for (to in LineMode.entries) for (after in listOf(48, 160, 900)) {
            if (from == to) continue
            val line = LineMotion()
            line.step(16f, from, 0.8f, 390f, 300f, 680f)
            repeat(after / 16) { line.step(16f, from, 0.8f, 390f, 300f, 680f) }
            val x = line.x.copyOf()
            val y = line.y.copyOf()
            line.step(16f, to, 0.8f, 390f, 300f, 680f)
            val farthest = x.indices.maxOf { hypot(line.x[it] - x[it], line.y[it] - y[it]) }
            assertTrue("$from to $to after $after ms jumped $farthest dp", farthest < 30)
        }
    }

    @Test fun stopsItsClockWhenNothingMoves() {
        run(LineMode.Speaking, 500, 0.9f)
        for (mode in listOf(LineMode.Muted, LineMode.Acting, LineMode.Error, LineMode.Picture)) assertFalse("$mode", run(mode, 3_000))
        for (mode in listOf(LineMode.Idle, LineMode.Listening, LineMode.Thinking, LineMode.Speaking, LineMode.Loading)) assertTrue("$mode", run(mode, 3_000))
    }

    @Test fun disappearsIntoThePictureEvenWithoutRoom() {
        run(LineMode.Speaking, 500, 0.9f)
        val trace = FloatArray(2 * LineMotion.COUNT) { it.toFloat() }
        var moving = true
        repeat(200) { moving = line.step(16f, LineMode.Picture, 0f, 390f, 300f, 300f, trace) }
        assertFalse(moving)
        assertEquals(0f, line.alpha, 0f)
    }

    @Test fun isAsLoudAsTheVoice() {
        fun height(mode: LineMode, level: Float): Float {
            run(mode, 1_500, level)
            return (0..60).maxOf { run(mode, 32, level); highest() }
        }
        assertTrue(height(LineMode.Speaking, 1f) > 2 * height(LineMode.Speaking, 0.1f))
        assertTrue(height(LineMode.Listening, 0.9f) > 2 * height(LineMode.Listening, 0f))
        assertTrue("The wave leaves its space", height(LineMode.Listening, 1f) < 190)
    }

    @Test fun aQuietRoomLeavesItSlack() {
        run(LineMode.Listening, 3_000, 0.15f)
        val sag = line.y[LineMotion.MIDDLE] - line.y[2]
        assertTrue("It sags by $sag dp", sag > 40)
    }

    @Test fun itsEndsAreNeverSeen() {
        for (mode in LineMode.entries - LineMode.Loading - LineMode.Picture) for (width in listOf(320f, 390f, 840f)) {
            line.settle(mode, 0.7f, width, 0f, 300f)
            assertTrue("$mode at $width", line.x.min() < 0 && line.x.max() > width)
        }
    }

    @Test fun shrinksToFitItsSpace() {
        for (mode in LineMode.entries - LineMode.Picture) for (tall in listOf(120f, 200f, 380f)) {
            line.settle(mode, 1f, 390f, 0f, tall)
            assertTrue("$mode in $tall dp", highest() + line.weight / 2 <= tall / 2 + 3)
        }
    }

    @Test fun breaksAtOnceAndHealsWhenItsEndsMeet() {
        run(LineMode.Idle, 300)
        run(LineMode.Error, 16)
        assertTrue(line.broken)
        run(LineMode.Error, 1_000)
        run(LineMode.Idle, 16)
        assertTrue("It closed the gap in one jump", line.broken)
        run(LineMode.Idle, 1_000)
        assertFalse(line.broken)
    }

    @Test fun laysItselfAlongAPictureThenLeaves() {
        val points = FloatArray(400) { if (it % 2 == 0) it * 0.9f else 200 + 90 * sin(it / 40f) }
        val trace = traceOf(listOf(Stroke(1, Ink.Quiet, floatArrayOf(0f, 200f, 390f, 200f), 2f), Stroke(2, Ink.Line, points, 5f)))!!
        run(LineMode.Speaking, 400, 0.8f)
        run(LineMode.Picture, 440, trace = trace)
        assertEquals("It must stay in sight until it arrives", 1f, line.alpha)
        assertTrue(line.y.indices.all { hypot(line.x[it] - trace[2 * it], line.y[it] + line.middle - trace[2 * it + 1]) < 12 })
        assertFalse(run(LineMode.Picture, 1_500, trace = trace))
        assertEquals(0f, line.alpha, 0f)
        run(LineMode.Idle, 200)
        assertEquals(1f, line.alpha)
    }

    @Test fun findsWhatToTrace() {
        val axis = Stroke(1, Ink.Line, floatArrayOf(0f, 0f, 390f, 0f), 2f)
        assertNull(traceOf(listOf(axis)))
        assertNotNull(traceOf(listOf(axis, Disc(2, Ink.Red, 100f, 100f, 40f))))
        assertNull(traceOf(listOf(Stroke(1, Ink.Line, FloatArray(8), 2f))))
    }
}
