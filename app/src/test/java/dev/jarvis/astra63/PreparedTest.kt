package dev.jarvis.astra63

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class PreparedTest {
    @get:Rule val folder = TemporaryFolder()
    private val cache get() = File(folder.root, "cache")
    private val kept get() = File(folder.root, "kept")

    private fun put(root: File, name: String, text: String) = File(root, name).apply { parentFile?.mkdirs() }.writeText(text)

    @Test fun takesAlongWhatEarlierVersionsPrepared() {
        put(cache, "litert/gemma/GPU/weights", "gemma")
        put(cache, "meaning/weights", "meaning")
        put(cache, "camera/photo.jpg", "photo")
        keep(cache, kept)
        assertEquals("gemma", File(kept, "litert/gemma/GPU/weights").readText())
        assertEquals("meaning", File(kept, "meaning/weights").readText())
        assertEquals(listOf("camera"), cache.list().orEmpty().toList())
    }

    @Test fun keepsWhatIsThereAlready() {
        put(cache, "litert/gemma/GPU/weights", "old")
        put(kept, "litert/gemma/GPU/weights", "new")
        keep(cache, kept)
        assertEquals("new", File(kept, "litert/gemma/GPU/weights").readText())
        assertFalse(File(cache, "litert").exists())
    }

    @Test fun hasNothingToDoOnANewPhone() {
        keep(cache, kept)
        assertFalse(kept.exists())
        assertTrue(folder.root.list().orEmpty().isEmpty())
    }
}
