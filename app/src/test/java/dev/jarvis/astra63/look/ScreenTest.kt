package dev.jarvis.astra63.look

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import dev.jarvis.astra63.chat.THE_DROP
import java.io.File
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Draws a screen without a phone and saves it as a PNG in build/screens, so that people can look at every state.
 * Call [shoot] once per test. It also proves that the screen can be drawn at all.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "w393dp-h873dp-440dpi")
abstract class ScreenTest {
    private val declared = object : ExternalResource() {
        override fun before() {
            val app = ApplicationProvider.getApplicationContext<Application>()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
            // It is there from the first moment, because nobody waits for it here.
            Glass.atOnce = true
        }
    }
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(declared).around(compose)

    /** Leaves out the room and says where he would be, so that a picture of him in it can be laid behind the screen. */
    private val apart = System.getenv("JARVIS_APART") != null

    /** The room that every screen lies in. He needs a graphics chip, so he isn't there. */
    @Composable
    protected fun InTheRoom(calm: Boolean = true, content: @Composable () -> Unit) {
        val own = if (calm) Look.room.calm() else Look.room
        World(null, if (apart) Room(List(2) { Color.Transparent }, Color.Transparent, own.field, own.palette, round = false) else own, watches = false) {
            who = Look.who
            content()
        }
    }

    private var who = Persona.Iris

    /** Saves the screen as it looks [afterMs] milliseconds after it opens. Endless animations are fine. */
    protected fun shoot(name: String, dark: Boolean = false, textScale: Float = 1f, afterMs: Long = 1_000, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(if (dark) "+night" else "+notnight")
        compose.mainClock.autoAdvance = false
        if (apart) compose.runOnUiThread { compose.activity.window.setBackgroundDrawable(null) }
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, textScale), content)
        }
        save(name, afterMs)
    }

    /** Lets [afterMs] milliseconds pass and saves the screen again. */
    protected fun save(name: String, afterMs: Long = 0) {
        compose.mainClock.advanceTimeBy(afterMs)
        val view = compose.activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        val file = File("build/screens/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!apart) return
        fun place(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().lastOrNull()?.boundsInRoot
        val dp = view.resources.displayMetrics.density
        File("build/screens/$name.txt").writeText(listOf(who.name, view.width / dp, view.height / dp).joinToString(" ") + listOf(HIS_PLACE, THE_DROP).joinToString("") { tag -> place(tag).let { " " + if (it == null) "- - - -" else "${it.left / dp} ${it.top / dp} ${it.right / dp} ${it.bottom / dp}" } })
    }
}
