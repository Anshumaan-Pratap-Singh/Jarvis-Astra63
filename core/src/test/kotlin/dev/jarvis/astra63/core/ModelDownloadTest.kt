package dev.jarvis.astra63.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

class ModelDownloadTest {
    @get:Rule val storage = TemporaryFolder()
    private val content = "synthetic model"
    private val bytes = content.toByteArray()
    private val model = ModelFile(
        "model.litertlm", "https://example.invalid/path", bytes.size.toLong(),
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) },
    )

    @Test fun interruptedTransferResumesFromSavedOffset() {
        val download = downloader(
            Response(200, content.take(6)),
            Response(206, content.drop(6), "bytes 6-${bytes.lastIndex}/${bytes.size}", "bytes=6-"),
        )
        assertThrows(DownloadFailure::class.java) { runBlocking { download.fetch {} } }
        assertEquals(6L, download.downloadedBytes())
        assertNull(download.installed())
        assertEquals(content, runBlocking { download.fetch {} }.readText())
        assertEquals(0L, download.downloadedBytes())
    }

    @Test fun serverIgnoringRangeRestartsWithoutAppending() {
        val download = downloader(Response(200, content.take(3)), Response(200, content, request = "bytes=3-"))
        assertThrows(DownloadFailure::class.java) { runBlocking { download.fetch {} } }
        assertEquals(content, runBlocking { download.fetch {} }.readText())
    }

    @Test fun badRangePreservesIncompleteFile() {
        val download = downloader(
            Response(200, content.take(3)),
            Response(206, content.drop(3), "bytes 2-${bytes.lastIndex}/${bytes.size}", "bytes=3-"),
        )
        assertThrows(DownloadFailure::class.java) { runBlocking { download.fetch {} } }
        assertThrows(DownloadFailure::class.java) { runBlocking { download.fetch {} } }
        assertEquals(3L, download.downloadedBytes())
        assertNull(download.installed())
    }

    @Test fun badChecksumNeverInstallsAndCanBeRetried() {
        val download = downloader(Response(200, "x".repeat(bytes.size)), Response(200, content))
        assertThrows(DownloadFailure::class.java) { runBlocking { download.fetch {} } }
        assertNull(download.installed())
        assertEquals(0L, download.downloadedBytes())
        assertEquals(content, runBlocking { download.fetch {} }.readText())
    }

    @Test fun deletingRemovesInstalledAndPartialFiles() {
        val download = downloader(Response(200, content), Response(200, content.take(4)))
        runBlocking { download.fetch {} }
        runBlocking { download.delete() }
        assertNull(download.installed())
        assertThrows(DownloadFailure::class.java) { runBlocking { download.fetch {} } }
        assertEquals(4L, download.downloadedBytes())
        runBlocking { download.delete() }
        assertEquals(0L, download.downloadedBytes())
        assertEquals(0, storage.root.listFiles()!!.size)
    }

    private fun downloader(vararg responses: Response): ModelDownload {
        val pending = responses.iterator()
        return ModelDownload(storage.root, model) { url ->
            val response = pending.next()
            object : HttpURLConnection(url) {
                override fun connect() = Unit
                override fun disconnect() = Unit
                override fun usingProxy() = false
                override fun getResponseCode(): Int {
                    assertEquals(response.request, getRequestProperty("Range"))
                    return response.status
                }
                override fun getInputStream() = response.body.byteInputStream()
                override fun getHeaderField(name: String) = if (name == "Content-Range") response.range else null
            }
        }
    }

    private data class Response(
        val status: Int,
        val body: String,
        val range: String? = null,
        val request: String? = null,
    )
}
