package dev.jarvis.astra63.core.hearing

import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.ModelDownload
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class HearingModelsTest {
    @get:Rule
    val folder = TemporaryFolder()

    private val requested = mutableListOf<String>()
    private var offline = false

    /** Serves small stand-in files, one per pinned file, each with its own content. */
    private fun models() = HearingModels(folder.root) { pinned ->
        val content = ByteArray(10 + HearingModels.files.indexOf(pinned)) { pinned.name[0].code.toByte() }
        val hash = MessageDigest.getInstance("SHA-256").digest(content).joinToString("") { "%02x".format(it) }
        ModelDownload(folder.root, pinned.copy(bytes = content.size.toLong(), sha256 = hash), patience = 0) { url ->
            if (offline) throw IOException("offline")
            requested += pinned.name
            object : HttpURLConnection(url) {
                override fun connect() = Unit
                override fun disconnect() = Unit
                override fun usingProxy() = false
                override fun getResponseCode() = 200
                override fun getHeaderField(name: String): String? = null
                override fun getInputStream() = ByteArrayInputStream(content)
            }
        }
    }

    @Test
    fun everyFileIsPinned() {
        assertEquals(171_432_056L, HearingModels.totalBytes)
        assertEquals(5, HearingModels.files.map { it.sha256 }.toSet().size)
        for (file in HearingModels.files) {
            assertTrue(file.name, Regex("/[0-9a-f]{40}/").containsMatchIn(file.url))
            assertTrue(file.name, file.url.endsWith("/" + file.name))
        }
    }

    @Test
    fun theOtherHearingsArePinnedAndShareNoFile() {
        assertEquals(682_215_356L, WorldHearingModels.totalBytes)
        val all = HearingModels.files + SecondHearingModels.files + CheckingModels.files + FilterModels.files + WorldHearingModels.files
        assertEquals(all.size, all.map { it.sha256 }.toSet().size)
        for (file in all) assertTrue(file.name, Regex("/[0-9a-f]{40}/").containsMatchIn(file.url))
    }

    @Test
    fun downloadsMapsAndDeletesEveryFile() = runBlocking<Unit> {
        val models = models()
        assertNull(models.installed())
        assertEquals(0, models.downloadedBytes())

        val files = models.download { }
        assertEquals(files, models.installed())
        assertEquals(HearingModels.files.map { it.name }, requested)
        val installed = listOf(files.encoder, files.decoder, files.joiner, files.tokens, files.detector)
        assertEquals(HearingModels.files.map { it.name }, installed.map { it.name.substringAfter('-') })

        models.delete()
        assertNull(models.installed())
        assertEquals(0, folder.root.listFiles()!!.size)
    }

    @Test
    fun skipsFilesThatAreAlreadyThere() = runBlocking<Unit> {
        models().download { }
        requested.clear()
        assertNotNull(models().installed())
        models().download { }
        assertTrue(requested.isEmpty())
    }

    @Test
    fun oneMissingFileMeansNotInstalled() = runBlocking<Unit> {
        models().download { }.tokens.delete()
        assertNull(models().installed())
        requested.clear()
        models().download { }
        assertEquals(listOf("tokens.txt"), requested)
    }

    @Test
    fun aFailedDownloadIsReportedAndCanBeRetried() {
        offline = true
        assertThrows(IOException::class.java) { runBlocking { models().download { } } }
        offline = false
        runBlocking { assertNotNull(models().download { }) }
    }

    @Test
    fun progressNeverGoesBackwards() = runBlocking<Unit> {
        // Finished files count at their pinned size, so only the order matters here.
        val seen = mutableListOf<DownloadProgress>()
        models().download { seen += it }
        val bytes = seen.filterIsInstance<DownloadProgress.Transferring>().map { it.bytes }
        assertEquals(bytes.sorted(), bytes)
        assertEquals(5, seen.count { it == DownloadProgress.Verifying })
    }
}
