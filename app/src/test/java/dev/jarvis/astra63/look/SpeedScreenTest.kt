package dev.jarvis.astra63.look

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import dev.jarvis.astra63.core.Delay
import dev.jarvis.astra63.core.Frames
import dev.jarvis.astra63.core.Hindrances
import dev.jarvis.astra63.core.Step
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
            Stretch("Home", smooth, false, 3.1, page, 0.42, 0.21),
            Stretch("Loading", Frames(29.9, 9.4, 71.0, 0.02), false, 9.1, page, 2.47, 0.34, found = "language model 11.8 s, voice 2.4 s, hearing 1.9 s, reading my orders 0.6 s", chipGuessed = true, lowest = 22.0, delays = listOf(Delay("other work kept the processor from me", 288.0, 4))),
            Stretch("Hearing", smooth, false, 3.3, page, 2.12, 0.22, found = "every word right, 0.7 s after the last one"),
            Stretch("Thinking", Frames(29.6, 18.4, 71.0, 0.18), true, null, page, 2.93, 0.97, 11.7, found = "first word after 1.2 s", chipGuessed = true, fine = 0.72, lowest = 24.0, delays = listOf(Delay("the processor took too long to draw me", 71.0, 26))),
            Stretch("Speaking", smooth, false, 3.3, page, 2.47, 0.41, found = "speech made 1.9 times as fast as spoken, pauses: 0.2 s for the voice, 0.0 s for the words", chipGuessed = true),
            Stretch("Menu", smooth, false, 3.9, page, 0.5, 0.26),
            Stretch("Pages", smooth, false, 3.7, page, 0.91, 0.48),
            Stretch("Scrolling", smooth, false, 2.4, page.copy(perSecond = 71.0, late = 0.24, work = 13.2, worst = 58.0), 1.12, 0.51, delays = listOf(Delay("putting the page together took too long", 58.0, 31))),
            Stretch("Memories", smooth, false, 3.3, page, 1.31, 0.77),
        ),
        Hindrances(saving = true, hot = true),
        steps = listOf(
            Step("being sure you had finished", 0.5), Step("working out your words", 0.4), Step("thinking until my first word", 1.4), Step("writing enough to say", 0.6),
            Step("turning it into speech", 1.1), Step("waiting so that no pause follows", 0.3), Step("reaching the loudspeaker", 0.2),
        ),
        facts = listOf(
            "Saraswati 0.4.6-preview37. Xiaomi 25000XYZ, SM7635, Android 16.",
            "Screen 1280 by 2772 at 120 Hz, can do 60, 90, 120. Ball 860 by 1862 points.",
            "Battery 36.4 °C, heat 61% of the limit, 812 mA, 934 MB of memory, cores at 1.8/2.1/2.7 of 1.8/2.4/2.7 GHz.",
            "Busiest: Face 61%, RenderThread 22%, main 18%, hand 12%, Chrome_InProcGp 9%.",
        ),
    )

    @Test fun before() = shoot("speed-before") { JarvisTheme { InTheRoom { SpeedScreen(null, {}, {}) } } }

    @Test fun during() = shoot("speed-during") {
        JarvisTheme { InTheRoom { Box(Modifier.fillMaxSize()) { Testing(SpeedState("Pages", 6, 9)) {} } } }
    }

    @Test fun after() {
        shoot("speed-after") { JarvisTheme { InTheRoom { SpeedScreen(result, {}, {}) } } }
        compose.onNodeWithText("Busiest", substring = true).assertIsDisplayed()
    }

    /** On a slow phone every step has a cause to tell. */
    @Test fun afterEverythingWasSlow() {
        val late = Frames(16.2, 19.4, 167.0, 0.49)
        val slow = result.seen.map { it.copy(ball = late, page = late, fine = 0.6, lowest = 9.0, chipGuessed = true, delays = listOf(Delay("the page waited for the graphics chip", 235.0, 112))) }
        shoot("speed-after-slow", afterMs = 2_000) { JarvisTheme { InTheRoom { SpeedScreen(SpeedResult(slow, result.hindrances, result.facts, result.steps), {}, {}) } } }
        compose.onNodeWithText("Busiest", substring = true).assertIsDisplayed()
    }

    @Test fun afterWithLargeLetters() {
        shoot("speed-after-large", textScale = 1.15f) { JarvisTheme { InTheRoom { SpeedScreen(result, {}, {}) } } }
        compose.onNodeWithText("Busiest", substring = true).assertIsDisplayed()
    }
}
