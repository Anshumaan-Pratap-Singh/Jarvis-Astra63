package dev.jarvis.astra63.visual

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.visual.Disc
import dev.jarvis.astra63.core.visual.Frame
import dev.jarvis.astra63.core.visual.Moment
import dev.jarvis.astra63.core.visual.Words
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

    private fun touched(name: String, find: (Frame) -> Offset) {
        val picture = example(name)
        val height = picture.height(393f, 1f)
        val at = find(picture.frame(Moment(393f, height) { text, size, _ -> text.length * size * 0.5f }))
        shoot("touched-$name-before") { Page(false) { PictureView(picture) } }
        picture(picture.title).performTouchInput {
            down(at * density)
            advanceEventTime(150)
            moveBy(Offset(1f, 0f))
        }
        save("touched-$name", 400)
    }

    /** Where some words are, or else the middle of what they name. */
    private fun word(text: String) = { frame: Frame -> frame.marks.first { it is Words && it.text == text }.let { it as Words; Offset(it.x, it.y) } }

    @Test fun aGraph() = touched("cubic") { Offset(150f, 170f) }

    @Test fun aBar() = touched("rainfall", word("Fri"))

    @Test fun aSlice() = touched("budget", word("Food"))

    @Test fun aBox() = touched("foodweb", word("Tadpole"))

    @Test fun aDotAmongData() = touched("scatter") { frame -> frame.marks.first { it is Disc && it.handle }.let { it as Disc; Offset(it.x, it.y) } }

    /** The reply gives its place to what the picture says, once there is a finger on it. */
    @Test fun wordsElsewhere() {
        val picture = example("cubic")
        val readout = Readout()
        shoot("elsewhere-before") {
            Page(false) {
                val style = MaterialTheme.typography.headlineMedium
                Box(Modifier.padding(horizontal = 24.dp).heightIn(min = 96.dp)) {
                    if (readout.touched) ReadoutText(readout, style = style)
                    else Text("This curve turns twice, at −1 and at 1. Follow it with your finger to see its slope.", style = style)
                }
                PictureView(picture, readout = readout)
            }
        }
        picture(picture.title).performTouchInput {
            down(Offset(width * 0.6f, height * 0.5f))
            advanceEventTime(150)
            moveBy(Offset(1f, 0f))
        }
        save("elsewhere", 400)
        compose.onNodeWithText("This curve turns twice", substring = true).assertDoesNotExist()
    }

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
