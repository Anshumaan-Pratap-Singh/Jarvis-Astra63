package dev.jarvis.astra63.core.visual

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The pictures that people really ask for. They are also what the model learns from. */
internal fun examples(): List<File> = File(PictureReader::class.java.getResource("/pictures")!!.toURI()).listFiles()!!.filter { it.extension == "txt" }.sorted()

class ExamplesTest {
    @Test
    fun `every example is understood whole`() {
        assertTrue(examples().size >= 25)
        for (file in examples()) {
            val reader = pictureReader()
            // In small pieces, as a model writes.
            file.readText().chunked(7).forEach { reader.add(it) }
            reader.finish()
            assertEquals(file.name, emptyList<String>(), reader.problems)
            val picture = reader.picture
            assertNotNull(file.name, picture)
            assertTrue(file.name, reader.say.length > 20 && picture!!.title.isNotEmpty())
            assertTrue(file.name, picture!!.frame(moment()).marks.isNotEmpty())
            assertTrue(file.name, picture.describe().length > 20)
        }
    }

    @Test
    fun `a saved picture reads back the same`() {
        for (file in examples()) {
            val picture = readPicture(file.readText())!!
            val again = readPicture(picture.source)!!
            assertEquals(file.name, picture.source, again.source)
            assertEquals(file.name, picture.describe(), again.describe())
            assertEquals(file.name, picture.height(345f), again.height(345f))
        }
    }
}
