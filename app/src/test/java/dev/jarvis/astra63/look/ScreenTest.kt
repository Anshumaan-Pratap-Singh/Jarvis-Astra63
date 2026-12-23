package dev.jarvis.astra63.look

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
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
        }
    }
    val compose = createAndroidComposeRule<ComponentActivity>()

    @get:Rule val rules: RuleChain = RuleChain.outerRule(declared).around(compose)

    /** Pictures of the characters, such as Plato.png, for looking at whole screens. Without them only their place is empty. */
    private val figures = System.getenv("JARVIS_FIGURES")?.let(::File)
    private var place by mutableStateOf<Rect?>(null)

    /** The room that every screen lies in. He needs a graphics chip, so he is only there as a picture, and only if there is one. */
    @Composable
    protected fun InTheRoom(calm: Boolean = true, content: @Composable () -> Unit) = World(null, if (calm) Look.room.calm() else Look.room, watches = false) {
        val who = Look.who.name
        val picture = remember(who) { figures?.resolve("$who.png")?.takeIf { it.exists() }?.let { BitmapFactory.decodeFile(it.path).asImageBitmap() } }
        if (picture != null) Spacer(
            Modifier.fillMaxSize().drawBehind {
                val at = place ?: return@drawBehind
                // The pictures show him from the middle of his face, and so much around it.
                val tall = minOf(at.width, at.height) * 1.12f
                val wide = tall * picture.width / picture.height
                drawImage(
                    picture, dstOffset = IntOffset((at.center.x - wide / 2).toInt(), (at.center.y - tall / 2).toInt()), dstSize = IntSize(wide.toInt(), tall.toInt())
                )
            },
        )
        content()
    }

    /** Saves the screen as it looks [afterMs] milliseconds after it opens. Endless animations are fine. */
    protected fun shoot(name: String, dark: Boolean = false, textScale: Float = 1f, afterMs: Long = 1_000, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(if (dark) "+night" else "+notnight")
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, textScale), content)
        }
        save(name, afterMs)
    }

    /** Lets [afterMs] milliseconds pass and saves the screen again. */
    protected fun save(name: String, afterMs: Long = 0) {
        compose.mainClock.advanceTimeBy(afterMs)
        if (figures != null) {
            place = compose.onAllNodesWithTag(HIS_PLACE, useUnmergedTree = true).fetchSemanticsNodes().lastOrNull()?.boundsInRoot
            Snapshot.sendApplyNotifications()
            compose.mainClock.advanceTimeByFrame()
        }
        val view = compose.activity.window.decorView
        val picture = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(picture))
        val file = File("build/screens/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
