package dev.jarvis.astra63.core.knowledge

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random

class ZimFileTest {
    @get:Rule val storage = TemporaryFolder()

    private fun zim(bytes: ByteArray = tinyPack) =
        ZimFile(File(storage.root, "pack.zim").apply { writeBytes(bytes) }, zstd)

    @Test fun readsMetadataAndEveryArticleAndRedirect() = zim().use { zim ->
        assertEquals("2026-12-18", zim.metadata("Date"))
        assertEquals("Tiny test pack", zim.metadata("Title"))
        assertNull(zim.metadata("Missing"))
        val titles = mutableMapOf<String, Int>()
        zim.forEachArticle { index, title -> titles[title] = index }
        assertEquals(15, titles.size)
        assertTrue("style.css" !in titles)
        assertEquals("World_War_I", zim.article(titles.getValue("WWI"))!!.path)
        // One compressed and one uncompressed cluster.
        for ((title, words) in mapOf("Mars" to "Phobos and Deimos", "Ocean" to "body of salt water")) {
            val html = String(zim.read(zim.article(titles.getValue(title))!!, 100_000))
            assertTrue(html.startsWith("<!DOCTYPE html>") && html.trimEnd().endsWith("</html>"))
            assertTrue(words in html)
        }
    }

    @Test fun readsNoMoreThanAsked() = zim().use { zim ->
        zim.forEachArticle { index, _ -> assertEquals(10, zim.read(zim.article(index)!!, 10).size) }
    }

    @Test fun rejectsFilesThatAreNotSupportedPacks() {
        assertThrows(BadPack::class.java) { zim(ByteArray(0)) }
        assertThrows(BadPack::class.java) { zim("<html>Not found</html>".repeat(20).toByteArray()) }
        assertThrows(BadPack::class.java) { zim(patched { putShort(4, 5) }) }
    }

    @Test fun rejectsHeadersThatPointOutsideTheFile() {
        for (offset in listOf(32, 48, 56)) {
            for (value in listOf(0L, -1L, Long.MIN_VALUE, Long.MAX_VALUE, tinyPack.size.toLong(), tinyPack.size - 4L)) {
                assertThrows(BadPack::class.java) { zim(patched { putLong(offset, value) }).use { it.scan() } }
            }
        }
        for (offset in listOf(24, 28)) {
            for (value in listOf(0, -1, Int.MAX_VALUE, 1 shl 26)) {
                assertThrows(BadPack::class.java) { zim(patched { putInt(offset, value) }) }
            }
        }
    }

    @Test fun redirectLoopsEndWithoutAnArticle() {
        val index = zim().use { zim -> zim.find("WWI") }
        val entry = ByteBuffer.wrap(tinyPack).order(ByteOrder.LITTLE_ENDIAN).let { it.getLong(it.getLong(32).toInt() + index * 8) }
        zim(patched { putInt(entry.toInt() + 8, index) }).use { assertNull(it.article(index)) }
        zim(patched { putInt(entry.toInt() + 8, -5) }).use { zim -> assertThrows(BadPack::class.java) { zim.article(index) } }
    }

    @Test fun compressionBombsAreRefused() {
        val endless: Unzstd = { _ ->
            object : java.io.InputStream() {
                override fun read() = 0x20
            }
        }
        ZimFile(File(storage.root, "pack.zim").apply { writeBytes(tinyPack) }, endless).use { zim ->
            assertThrows(BadPack::class.java) { zim.read(zim.article(zim.find("Mars"))!!, 1000) }
        }
    }

    /** Whatever is wrong with the file, the only thing that may escape is an IOException. */
    @Test(timeout = 120_000) fun damagedFilesNeverCrashOrHang() {
        val random = Random(63)
        repeat(1_000) { round ->
            val damaged = when (round % 3) {
                0 -> tinyPack.copyOf(random.nextInt(tinyPack.size))
                1 -> tinyPack.copyOf().also { it[random.nextInt(it.size)] = random.nextInt().toByte() }
                // Pointers, counts and entries sit at the ends of the file, so aim more damage there.
                else -> tinyPack.copyOf().also { bytes ->
                    repeat(8) { bytes[if (random.nextBoolean()) random.nextInt(2048) else bytes.size - 1 - random.nextInt(2048)] = random.nextInt().toByte() }
                }
            }
            try {
                val (zim, finder) = openTiny(storage.root, damaged)
                zim.use { finder.passages("mars moons first world war ada lovelace ocean zorblax") }
            } catch (_: IOException) {
                // Refused, as it should be.
            }
        }
    }

    private fun patched(change: ByteBuffer.() -> Unit) =
        tinyPack.copyOf().also { ByteBuffer.wrap(it).order(ByteOrder.LITTLE_ENDIAN).change() }

    private fun ZimFile.find(title: String): Int {
        var found = -1
        forEachArticle { index, name -> if (name == title) found = index }
        return found
    }

    private fun ZimFile.scan() = forEachArticle { index, _ -> article(index)?.let { read(it, 100) } }
}
