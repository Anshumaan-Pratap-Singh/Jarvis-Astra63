package dev.jarvis.astra63.visual

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.visual.pictureReader
import dev.jarvis.astra63.core.visual.readPicture
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Draws every example that the picture language has, so that people can look at them. */
class GalleryTest : PictureTest() {
    private val examples = File("../core/src/test/resources/pictures").listFiles().orEmpty().sortedBy { it.name }

    private fun example(name: String) = readPicture(examples.first { it.nameWithoutExtension == name }.readText())!!

    private fun gallery(kind: String, dark: Boolean = false, textScale: Float = 1f, width: Dp? = null, names: List<String>? = null) {
        val pictures = examples.map { it.nameWithoutExtension }.filter { names == null || it in names }.associateWith(::example)
        assertTrue(pictures.isNotEmpty())
        var shown by mutableStateOf(pictures.keys.first())
        shoot("gallery$kind-$shown", dark, textScale, 2_300) { Page(dark, width) { key(shown) { PictureView(pictures.getValue(shown)) } } }
        for (name in pictures.keys.drop(1)) {
            shown = name
            Snapshot.sendApplyNotifications()
            save("gallery$kind-$name", 2_300)
        }
    }

    @Test fun light() = gallery("")

    @Test fun dark() = gallery("-dark", dark = true, names = listOf("house", "moon", "heart", "market", "budget", "tea", "planets", "photosynthesis"))

    @Test fun largeText() = gallery("-large", textScale = 2f, names = listOf("clock", "projectile", "rainfall", "tea", "foodweb", "ww1"))

    @Test fun narrow() = gallery("-narrow", width = 320.dp, names = listOf("interest", "projectile", "languages", "law", "water"))

    private fun touched(name: String, x: Float, y: Float) {
        val picture = example(name)
        shoot("touched-$name-before") { Page(false) { PictureView(picture) } }
        picture(picture.title).performTouchInput {
            down(Offset(width * x, height * y))
            advanceEventTime(150)
            moveBy(Offset(1f, 0f))
        }
        save("touched-$name", 400)
    }

    @Test fun aGraph() = touched("cubic", 0.4f, 0.4f)

    @Test fun aBar() = touched("rainfall", 0.6f, 0.7f)

    @Test fun aSlice() = touched("budget", 0.65f, 0.4f)

    @Test fun aBox() = touched("foodweb", 0.5f, 0.5f)

    /** A picture arriving line by line. */
    @Test fun arriving() {
        val reader = pictureReader()
        val versions = examples.first { it.nameWithoutExtension == "spring" }.readLines()
            .mapNotNull { line -> if (reader.add(line + "\n")) reader.picture else null }.distinct()
        var shown by mutableStateOf(versions.first())
        shoot("arriving-0", afterMs = 160) { Page(false) { PictureView(shown, writing = true) } }
        save("arriving-0b", 320)
        versions.drop(1).forEachIndexed { i, next ->
            shown = next
            Snapshot.sendApplyNotifications()
            save("arriving-${i + 1}a", 160)
            save("arriving-${i + 1}b", 320)
        }
    }
}
