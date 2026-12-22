package dev.jarvis.astra63.visual

import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.visual.Slider
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Saves what people look at to judge the pictures. */
class PictureScreensTest : PictureTest() {
    @Test fun moving() = orbit().let { show("picture-moving", { it }) }

    @Test fun movingInTheDark() = orbit().let { show("picture-moving-dark", { it }, dark = true, afterMs = 2_000) }

    @Test fun traced() = cubic().let { graph ->
        show("picture-graph", { graph })
        picture("x³").performTouchInput {
            down(Offset(width * 0.3f, height * 0.4f))
            repeat(8) { moveBy(Offset(width * 0.05f, 0f)) }
        }
        save("picture-graph-traced", 300)
    }

    @Test fun tracedInTheDark() = cubic().let { graph ->
        show("picture-graph-dark", { graph }, dark = true)
    }

    @Test fun chosenBar() = bars().let { bars ->
        show("picture-bars", { bars })
        picture("Hours").performTouchInput {
            down(Offset(width * 0.7f, height * 0.7f))
            up()
        }
        save("picture-bars-chosen", 300)
    }

    @Test fun diagram() = water().let { show("picture-diagram", { it }) }

    @Test fun threeSliders() = wave().let { show("picture-sliders", { it }) }

    @Test fun threeSlidersInTheDark() = wave().let { show("picture-sliders-dark", { it }, dark = true) }

    @Test fun largeText() = wave().let { show("picture-text-2", { it }, textScale = 2f) }

    @Test fun largeTextWhileMoving() = orbit(Slider("size", "Size of the Earth", 1.0, 9.0, 6.0, 1.0, "thousand km")).let {
        show("picture-moving-text-2", { it }, textScale = 2f)
    }

    @Test fun narrow() = orbit().let { show("picture-320", { it }, width = 320.dp) }

    @Test fun narrowSliders() = wave().let { show("picture-sliders-320", { it }, width = 320.dp) }

    @Test @Config(qualifiers = "w640dp-h1000dp-320dpi")
    fun wide() = wave().let { show("picture-640", { it }) }

    @Test fun halfDrawn() = cubic().let { show("picture-half-drawn", { it }, afterMs = 300, writing = { true }) }

    @Test fun halfDrawnDiagram() = water().let { show("picture-diagram-half-drawn", { it }, afterMs = 360, writing = { true }) }

    @Test fun paused() {
        Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val orbit = orbit()
        show("picture-paused", { orbit }, writing = { true }, afterMs = 100)
    }

    @Test fun everyColour() = colours().let { show("picture-colours", { it }) }

    @Test fun everyColourInTheDark() = colours().let { show("picture-colours-dark", { it }, dark = true) }

    @Test fun aCrowd() = crowd().let { show("picture-crowd", { it }) }

    @Test fun empty() = FakePicture("Nothing", tall = { 0f }) {}.let { show("picture-empty", { it }) }

    @Test fun itGrows() {
        var lines by mutableIntStateOf(2)
        val versions = List(5) { growing(it) }
        show("picture-growing-2", { versions[lines] }, writing = { true })
        lines = 3
        Snapshot.sendApplyNotifications()
        save("picture-growing-3a", 130)
        save("picture-growing-3b", 130)
        lines = 4
        Snapshot.sendApplyNotifications()
        save("picture-growing-4", 1_000)
    }
}
