package dev.jarvis.astra63.visual

import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import dev.jarvis.astra63.core.visual.Disc
import dev.jarvis.astra63.core.visual.Ink
import dev.jarvis.astra63.core.visual.Picture
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment

/** Drives pictures with real touches and a real clock. */
class PictureTouchTest : PictureTest() {
    private fun described(title: String) =
        picture(title).fetchSemanticsNode().config[SemanticsProperties.ContentDescription].single()

    private fun said(label: String) =
        compose.onNodeWithContentDescription(label).fetchSemanticsNode().config.getOrNull(SemanticsProperties.StateDescription)

    private fun Int.dp() = this * compose.density.density

    private fun pass(ms: Long) = compose.mainClock.advanceTimeBy(ms)

    /** Lets time pass and draws every frame of it, like a phone. */
    private fun watch(ms: Int) {
        val view = compose.activity.window.decorView
        val canvas = Canvas(Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888))
        repeat(ms / 16) {
            compose.mainClock.advanceTimeByFrame()
            view.draw(canvas)
        }
    }

    @Test fun aFingerTracesAGraphEvenPastItsEdge() {
        val graph = cubic()
        show("touch-graph", { graph })
        assertEquals("x³ − 3x, {}", described("x³"))
        picture("x³").performTouchInput {
            down(Offset(width * 0.5f, height * 0.2f))
            repeat(5) { moveBy(Offset(width * 0.05f, 0f)) }
        }
        pass(32)
        val part = described("x³")
        assertTrue(part, part != "x³ − 3x, {}")
        picture("x³").performTouchInput {
            moveTo(Offset(width * 0.7f, -300f))
            moveTo(Offset(width * 1.5f, -900f))
            up()
        }
        pass(700)
        assertEquals("x³ − 3x, {x=2.2}", described("x³"))
        assertEquals("the page stayed where it was", 0, scroll.value)
        compose.onNodeWithContentDescription("At x = 2.2 the slope is 11.52.").assertIsDisplayed()
        assertTrue("$felt", felt.size in 3..20)
    }

    @Test fun aFlickUpAGraphScrollsThePage() {
        val graph = cubic()
        show("touch-flick", { graph })
        picture("x³").performTouchInput { swipe(Offset(width * 0.7f, height * 0.8f), Offset(width * 0.72f, height * 0.1f), 150) }
        pass(500)
        assertTrue(scroll.value > 200)
        assertEquals("x³ − 3x, {}", described("x³"))
    }

    @Test fun aHandleFollowsTheFingerAndEmptySpaceScrolls() {
        fun Map<String, Double>.at(name: String, start: Float) = (this[name] ?: start.toDouble()).toFloat()
        val dot = FakePicture(
            "A dot",
            touch = { m, x, y, down ->
                val near = hypot(x - m.values.at("x", 100f), y - m.values.at("y", 200f)) < 40
                if (near || !down) mapOf("x" to x.toDouble(), "y" to y.toDouble()) else emptyMap()
            },
        ) { m -> add(Disc(1, Ink.Line, m.values.at("x", 100f), m.values.at("y", 200f), 14f, handle = true)) }
        show("touch-dot", { dot })

        // It goes straight up with the finger, where the page would otherwise scroll.
        picture("A dot").performTouchInput {
            down(Offset(100.dp(), 200.dp()))
            repeat(5) { moveBy(Offset(0f, -10.dp())) }
            up()
        }
        pass(500)
        assertEquals(0, scroll.value)
        assertEquals("A dot, {x=100, y=150}", described("A dot").replace(Regex("\\d+\\.\\d+")) { "${it.value.toDouble().roundToInt()}" })

        val before = described("A dot")
        picture("A dot").performTouchInput { swipe(Offset(300.dp(), 300.dp()), Offset(300.dp(), 60.dp()), 200) }
        pass(500)
        assertTrue(scroll.value > 100)
        assertEquals(before, described("A dot"))
    }

    @Test fun aSliderFollowsTheFingerAndSettlesOnItsStep() {
        val wave = wave()
        show("touch-slider", { wave })
        assertEquals("2", said("Waves"))
        compose.onNodeWithContentDescription("Waves").performTouchInput {
            down(Offset(width * 0.2f, height * 0.7f))
            repeat(12) { moveBy(Offset(width * 0.05f, 0f)) }
        }
        pass(32)
        assertEquals("5", said("Waves"))
        compose.onNodeWithContentDescription("Waves").performTouchInput {
            repeat(10) { moveBy(Offset(width * 0.1f, -height.toFloat())) }
            up()
        }
        pass(700)
        assertEquals("6", said("Waves"))
        assertEquals(0, scroll.value)
        compose.onNodeWithContentDescription("It rises 1.2 m, 6 times.").assertExists()
        save("touch-slider-moved")
    }

    @Test fun aScreenReaderCanMoveASlider() {
        val wave = wave()
        show("touch-reader", { wave })
        assertEquals("−45°", said("Shift"))
        compose.onNodeWithContentDescription("Shift").performSemanticsAction(SemanticsActions.SetProgress) { it(92f) }
        pass(700)
        assertEquals("90°", said("Shift"))
        assertEquals("A wave, {c=90.0}", described("A wave"))
    }

    @Test fun aFlickOverASliderScrollsThePage() {
        val wave = wave()
        show("touch-slider-flick", { wave })
        compose.onNodeWithContentDescription("Height").performTouchInput { swipe(Offset(width * 0.7f, height * 0.7f), Offset(width * 0.7f, -900f), 200) }
        pass(500)
        assertTrue(scroll.value > 200)
        assertEquals("1.2\u00a0m", said("Height"))
    }

    @Test fun theHintGoesOnceTheOwnerKnows() {
        val hint = "Touch the picture to explore it."
        val pictures = List(6) { bars() }
        var shown by mutableStateOf(0)
        shoot("touch-hint") { Page(false) { key(shown) { PictureView(pictures[shown]) } } }
        repeat(3) {
            compose.onNodeWithText(hint).assertExists()
            shown++
            Snapshot.sendApplyNotifications()
            pass(100)
        }
        compose.onNodeWithText(hint).assertDoesNotExist()

        val notes = compose.activity.getSharedPreferences("pictures", 0)
        notes.edit().putInt("hints", 2).commit()
        shown++
        Snapshot.sendApplyNotifications()
        watch(100) // A finger can only choose what has been drawn.
        compose.onNodeWithText(hint).assertExists()
        picture("Hours").performTouchInput {
            down(center)
            up()
        }
        pass(600)
        compose.onNodeWithText(hint).assertDoesNotExist()
        assertEquals(0, notes.getInt("hints", 9))
    }

    @Test fun aHandleNeedsNoHint() {
        val graph = cubic()
        show("touch-no-hint", { graph })
        compose.onNodeWithText("Touch the picture to explore it.").assertDoesNotExist()
    }

    @Test fun timeRunsOnlyWhilePlayingAndInView() {
        val orbit = orbit()
        show("touch-time", { orbit })
        watch(500)
        val composed = orbit.measured
        orbit.frames.clear()
        watch(1_000)
        assertTrue("${orbit.frames.distinct().size} frames", orbit.frames.distinct().size in 50..63)
        assertEquals("nothing is composed again", composed, orbit.measured)

        compose.onNodeWithContentDescription("Pause").performClick()
        watch(300)
        orbit.frames.clear()
        watch(500)
        assertTrue(orbit.frames.distinct().size <= 1)
        compose.onNodeWithContentDescription("Play").performClick()
        watch(500)
        assertTrue(orbit.frames.distinct().size > 20)

        compose.runOnIdle { runBlocking { scroll.scrollTo(100_000) } }
        watch(100)
        orbit.frames.clear()
        watch(500)
        assertTrue("${orbit.frames.distinct().size} frames out of sight", orbit.frames.distinct().size <= 1)
    }

    @Test fun itDrawsHalfAsOftenWhileTheModelWrites() {
        val orbit = orbit()
        show("touch-writing", { orbit }, writing = { true })
        watch(1_000)
        orbit.frames.clear()
        watch(1_000)
        assertTrue("${orbit.frames.distinct().size} frames", orbit.frames.distinct().size in 25..34)
    }

    @Test fun withAnimationsOffItWaitsToBePlayed() {
        Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val orbit = orbit()
        show("touch-calm", { orbit }, writing = { true })
        orbit.frames.clear()
        watch(300)
        assertTrue(orbit.frames.distinct().size <= 1)
        compose.onNodeWithContentDescription("Play").performClick()
        watch(500)
        assertTrue(orbit.frames.distinct().size > 10)
        assertTrue("it goes on from the moment it showed", orbit.frames.min() >= 0.5)
    }

    @Test fun anEditKeepsTheSliders() {
        var shown: Picture by mutableStateOf(wave())
        show("touch-edit", { shown })
        compose.onNodeWithContentDescription("Waves").performSemanticsAction(SemanticsActions.SetProgress) { it(4f) }
        pass(500)
        shown = wave()
        Snapshot.sendApplyNotifications()
        pass(500)
        assertEquals("4", said("Waves"))
    }

    @Test fun turningThePhoneKeepsTheSlidersAndTheTime() {
        val orbit = orbit()
        val restore = StateRestorationTester(compose)
        compose.mainClock.autoAdvance = false
        restore.setContent { Page(false) { PictureView(orbit) } }
        watch(1_000)
        compose.onNodeWithContentDescription("Speed").performSemanticsAction(SemanticsActions.SetProgress) { it(2f) }
        watch(100)
        val time = orbit.frames.last()
        orbit.frames.clear()
        restore.emulateSavedInstanceStateRestore()
        watch(100)
        assertEquals("2×", said("Speed"))
        assertTrue("${orbit.frames.first()} after $time", orbit.frames.first() in time - 0.1..time + 0.3)
        assertNotEquals(0.0, time)
    }
}
