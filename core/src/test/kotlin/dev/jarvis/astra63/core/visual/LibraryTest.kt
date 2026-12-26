package dev.jarvis.astra63.core.visual

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryTest {
    @Test fun everyPictureIsUnderstoodWhole() {
        val wrong = Library.mapNotNull { example ->
            val reader = pictureReader()
            example.source.chunked(7).forEach { reader.add(it) }
            reader.finish()
            val picture = reader.picture
            when {
                reader.problems.isNotEmpty() -> "${example.names[0]}: ${reader.problems}"
                picture == null || picture.title.isBlank() || reader.say.isBlank() -> "${example.names[0]}: no words"
                listOf(0.0, 3.3).any { picture.frame(moment(393f, picture.height(393f), emptyMap(), it, deep = true)).marks.isEmpty() } -> "${example.names[0]}: empty"
                else -> null
            }
        }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
        assertTrue("${Library.size}", Library.size >= 200)
    }

    @Test fun everyNameFindsItsOwnPicture() {
        val names = (Examples + Library).flatMap { example -> example.names.map { it to example } }
        // Two pictures with one name would hide each other.
        val shared = names.groupBy { stems(it.first) }.filter { (_, all) -> all.map { it.second }.distinct().size > 1 }.map { (_, all) -> all.map { "${it.first} (${it.second.names[0]})" } }
        assertEquals(shared.joinToString("\n"), 0, shared.size)
    }

    @Test fun politeAndDescribingWordsDoNotMatter() {
        for (request in listOf(
            "draw a detailed picture of an animal cell", "show me a labelled diagram of a plant cell", "show me how a virus works in 3D", "draw the Monty Hall problem",
            "visualise Bayes' theorem", "show me the structure of a virus", "draw me an accurate 3D model of a water molecule", "explain the central limit theorem with a picture",
        )) assertNotNull(request, readyPicture(request.asked()))
        for (request in listOf("draw an animal cell dividing", "draw a virus attacking a cell", "show me the life of Bayes", "draw a red water molecule")) assertNull(request, readyPicture(request.asked()))
    }
}
