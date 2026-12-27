package dev.jarvis.astra63.core.backup

import dev.jarvis.astra63.core.PartFailure
import java.io.ByteArrayOutputStream
import java.util.Random
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ArchiveTest {
    @get:Rule val folder = TemporaryFolder()

    private val words = "{\"notes\": [\"Sam’s tea\"]}"

    /** Longer than two pieces, and as hard to squeeze as a photo. */
    private val photo = ByteArray(2_500_000).also(Random(7)::nextBytes)
    private val files by lazy { listOf(folder.newFile("a-1.jpg").apply { writeBytes(photo) }, folder.newFile("b.pdf").apply { writeText("Sam’s paper") }) }

    private fun packed(password: String) = ByteArrayOutputStream().also { writeArchive(it, words, files, password) }.toByteArray()
    private fun read(file: ByteArray, password: String): Pair<List<String>, Map<String, ByteArray>> = runBlocking {
        val told = mutableListOf<String>()
        val found = LinkedHashMap<String, ByteArray>()
        readArchive(file.inputStream(), password, { told += it }) { name, content -> found[name] = content.readBytes() }
        told to found
    }
    private fun why(file: ByteArray, password: String) = assertThrows(PartFailure::class.java) { read(file, password) }.message.orEmpty()

    @Test fun bringsBackWordsAndFiles() {
        for (password in listOf("", "correct horse")) {
            val file = packed(password)
            // Nothing shorter, because three letters turn up by chance in every seventh locked photo.
            assertEquals(password.isEmpty(), "files/b.pdf" in String(file, Charsets.ISO_8859_1))
            val (told, found) = read(file, password)
            assertEquals(listOf(words), told)
            assertEquals(listOf("a-1.jpg", "b.pdf"), found.keys.toList())
            assertArrayEquals(photo, found["a-1.jpg"])
            assertEquals("Sam’s paper", found.getValue("b.pdf").decodeToString())
        }
        assertFalse("Never the same twice", packed("x").contentEquals(packed("x")))
    }

    @Test fun readsBackupsFromBefore() {
        assertEquals(listOf(words) to emptyMap<String, ByteArray>(), read(sealed(words, "old"), "old"))
        assertEquals(listOf(words), read(sealed(words, ""), "").first)
        assertTrue("has a password" in why(sealed(words, "old"), ""))
    }

    @Test fun saysWhatIsWrong() {
        val file = packed("right")
        assertTrue("has a password" in why(file, ""))
        assertTrue("doesn’t open" in why(file, "wrong"))
        assertTrue("damaged" in why(file.copyOf(20), "right"))
        assertTrue("A piece is missing at the end", "damaged" in why(file.copyOf(file.size - 300_000), "right"))
        assertTrue("damaged" in why(file.copyOf().also { it[1_500_000] = (it[1_500_000] + 1).toByte() }, "right"))
    }

    @Test fun writesNothingOutsideItsPlace() {
        val file = ByteArrayOutputStream()
        ZipOutputStream(file).use { zip ->
            for (name in listOf("files/early.jpg", "jarvis.json", "../evil.jpg", "files/../evil.jpg", "files/a/b.jpg", "files/fine.jpg", "jarvis.json2")) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(words.toByteArray())
            }
        }
        val (told, found) = read(file.toByteArray(), "")
        assertEquals(1 to listOf("fine.jpg"), told.size to found.keys.toList())
        assertTrue("isn’t a Saraswati backup" in why(ByteArrayOutputStream().also { ZipOutputStream(it).use { zip -> zip.putNextEntry(ZipEntry("other")) } }.toByteArray(), ""))
    }
}
