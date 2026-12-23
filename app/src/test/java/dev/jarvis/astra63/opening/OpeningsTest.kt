package dev.jarvis.astra63.opening

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.ShortcutManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import dev.jarvis.astra63.R
import dev.jarvis.astra63.look.Persona
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = "w393dp-h873dp-440dpi")
class OpeningsTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test fun knowsWhatTheOwnerWants() {
        assertEquals(Opening.Talk, Opening.from(Intent(Intent.ACTION_ASSIST)))
        for (opening in Opening.entries) assertEquals(opening, Opening.from(opening.intent(context)))
        assertNull(Opening.from(Intent(Intent.ACTION_MAIN)))
        assertNull(Opening.from(null))
    }

    @Test fun offersShortcuts() {
        offerShortcuts(context)
        assertEquals(listOf("Talk", "Type"), context.getSystemService(ShortcutManager::class.java).dynamicShortcuts.sortedBy { it.rank }.map { it.shortLabel })
    }

    /** Draws the widget as the home screen would, for people to look at. */
    @Test fun widgetTakesTheColoursOfWhoeverIsOn() {
        val density = context.resources.displayMetrics.density
        for (who in Persona.entries) for (wide in listOf(180, 330)) {
            who.save(context.getSharedPreferences("settings", Context.MODE_PRIVATE))
            val view = JarvisWidget.strip(context).apply(context, FrameLayout(context))
            assertEquals("Ask ${who.name}", view.findViewById<TextView>(R.id.widget_ask).text.toString())
            val width = (wide * density).toInt()
            val height = (64 * density).toInt()
            view.measure(View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY))
            view.layout(0, 0, width, height)
            val picture = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(picture))
            val file = File("build/screens/widget-${who.name.lowercase()}-$wide.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { picture.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
