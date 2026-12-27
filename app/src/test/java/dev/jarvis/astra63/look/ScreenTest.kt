package dev.jarvis.astra63.look

import android.app.Application
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.test.core.app.ApplicationProvider
import dev.jarvis.astra63.look.figure.Hand
import dev.jarvis.astra63.look.figure.HandGl
import dev.jarvis.astra63.look.figure.House
import dev.jarvis.astra63.look.figure.Theatre
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.util.ReflectionHelpers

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

    /**
     * What draws the character on the processor, built for this computer from cpp/face.cpp. With it the pictures show the
     * whole screen, and without it only what lies before the character.
     */
    private val hand = System.getenv("JARVIS_FACE")
    private var stage: FaceStage? = null

    /** The room that every screen lies in. */
    @Composable
    protected fun InTheRoom(calm: Boolean = true, content: @Composable () -> Unit) {
        val stage = if (hand == null) null else remember { FaceStage(compose.activity, { 0f }, { null }).also { stage = it } }
        World(stage, if (calm) Look.room.calm() else Look.room, watches = false, content = content)
    }

    /** Saves the screen as it looks [afterMs] milliseconds after it opens. Endless animations are fine. */
    protected fun shoot(name: String, dark: Boolean = false, textScale: Float = 1f, afterMs: Long = 1_000, content: @Composable () -> Unit) {
        RuntimeEnvironment.setQualifiers(if (dark) "+night" else "+notnight")
        compose.mainClock.autoAdvance = false
        if (hand != null) compose.runOnUiThread { compose.activity.window.setBackgroundDrawable(null) }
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
        val stage = stage
        if (stage == null) view.draw(Canvas(picture)) else {
            behind(stage, picture)
            val before = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            opened(view)
            view.draw(Canvas(before))
            Canvas(picture).drawBitmap(before, 0f, 0f, null)
        }
        val file = File("build/screens/$name.png")
        file.parentFile?.mkdirs()
        file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Has the layer of the character leave a hole in [view], as it does on a phone once something is drawn there. */
    private fun opened(view: View) {
        if (view is SurfaceView) ReflectionHelpers.setField(SurfaceView::class.java, view, "mDrawFinished", true)
        if (view is ViewGroup) for (i in 0 until view.childCount) opened(view.getChildAt(i))
    }

    /** Lays the character and the nerves into [picture] as they are a few seconds after the screen has opened. */
    private fun behind(stage: FaceStage, picture: Bitmap) {
        System.load(hand!!)
        val density = compose.activity.resources.displayMetrics.density
        val quiet = object : House {
            override val loudness = 0f
            override val mouth: FloatArray? = null
            override val alone = true
            override fun tapped() = Unit
        }
        HandGl(4).use { gl ->
            val theatre = Theatre(gl, figures(compose.activity), stage.wishes, quiet)
            theatre.size(picture.width, picture.height, picture.width / density, picture.height / density)
            val pixels = ByteBuffer.allocateDirect(picture.width * picture.height * 4).order(ByteOrder.nativeOrder())
            repeat(180) {
                theatre.enter()
                theatre.frame(1_000 + it * 16.6)
                Hand.pixels(gl.self, pixels)
            }
            // Here a bitmap keeps blue first, and the character is drawn with red first.
            for (i in 0 until pixels.capacity() step 4) {
                val red = pixels.get(i)
                pixels.put(i, pixels.get(i + 2)).put(i + 2, red)
            }
            pixels.rewind()
            picture.copyPixelsFromBuffer(pixels)
        }
    }
}
