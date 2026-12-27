package dev.jarvis.astra63.look

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import dev.jarvis.astra63.core.Frames
import dev.jarvis.astra63.core.Hindrances
import dev.jarvis.astra63.core.Stretch
import dev.jarvis.astra63.speed.SpeedResult
import dev.jarvis.astra63.speed.SpeedScreen
import dev.jarvis.astra63.speed.SpeedState
import dev.jarvis.astra63.speed.Testing
import org.junit.Test

/** The speed test before, while and after it runs. Its result has to fit on one screenshot. */
class SpeedScreenTest : ScreenTest() {
    private val smooth = Frames(59.8, 3.4, 21.0, 0.002)
    private val page = Frames(118.6, 5.1, 25.0, 0.021)
    private val result = SpeedResult(
        listOf(
            Stretch("Home", smooth, false, 3.1, null, 0.42, 0.21),
            Stretch("Speaking", smooth, false, 3.3, null, 0.47, 0.22),
            Stretch("Thinking", Frames(29.6, 18.4, 71.0, 0.18), true, null, null, 2.93, 0.99, 11.7),
            Stretch("Menu", smooth, false, 3.9, null, 0.5, 0.26),
            Stretch("Pages", smooth, false, 3.7, page, 0.91, 0.48),
            Stretch("Scrolling", smooth, false, 2.4, page.copy(perSecond = 71.0, late = 0.24, work = 13.2, worst = 58.0), 1.12, 0.51),
            Stretch("Memories", null, false, null, page, 1.31, 0.77),
        ),
        Hindrances(saving = true, hot = true),
        listOf(
            "Jarvis 0.4.6-preview37. Xiaomi 25000XYZ, SM7635, Android 16.",
            "Screen 1280 by 2772 at 120 Hz, can do 60, 90, 120. Ball 860 by 1862 points.",
            "Battery 36.4 °C, heat 61% of the limit, 812 mA, 934 MB of memory, cores at 1.8/2.1/2.7 of 1.8/2.4/2.7 GHz.",
            "Busiest: Face 61%, RenderThread 22%, main 18%, hand 12%, Chrome_InProcGp 9%.",
        ),
    )

    @Test fun before() = shoot("speed-before") { JarvisTheme { InTheRoom { SpeedScreen(null, {}, {}) } } }

    @Test fun during() = shoot("speed-during") {
        JarvisTheme { InTheRoom { Box(Modifier.fillMaxSize()) { Testing(SpeedState("Pages", 4, 7)) {} } } }
    }

    @Test fun after() {
        shoot("speed-after") { JarvisTheme { InTheRoom { SpeedScreen(result, {}, {}) } } }
        compose.onNodeWithText("Busiest", substring = true).assertIsDisplayed()
    }

    @Test fun afterWithLargeLetters() {
        shoot("speed-after-large", textScale = 1.15f) { JarvisTheme { InTheRoom { SpeedScreen(result, {}, {}) } } }
        compose.onNodeWithText("Busiest", substring = true).assertIsDisplayed()
    }
}
