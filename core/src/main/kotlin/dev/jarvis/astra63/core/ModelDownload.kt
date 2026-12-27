package dev.jarvis.astra63.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import kotlin.coroutines.coroutineContext

data class ModelFile(val name: String, val url: String, val bytes: Long, val sha256: String) {
    init {
        require(name.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9._-]*")))
        require(URI(url).scheme == "https" && URI(url).host != null)
        require(bytes > 0 && sha256.matches(Regex("[a-f0-9]{64}")))
    }
}

sealed interface DownloadProgress {
    data class Transferring(val bytes: Long) : DownloadProgress
    data object Verifying : DownloadProgress
}

open class DownloadFailure(message: String) : IOException(message)

/** Only the connection was to blame, so it is worth trying again later. Everything that arrived is kept. */
class ConnectionLost(message: String) : DownloadFailure(message)

/** The connection broke or the server was busy, so trying again soon may work. */
private class Interrupted(message: String) : IOException(message)

/**
 * Downloads one pinned file, and carries on by itself when the connection breaks.
 *
 * @param patience How many times in a row to try again without a single new byte. The waits add up to about four minutes.
 */
class ModelDownload(
    directory: File,
    private val model: ModelFile,
    private val patience: Int = 12,
    private val wait: suspend (Long) -> Unit = { delay(it) },
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    private val folder = directory
    private val finalFile = File(directory, "${model.sha256}-${model.name}")
    private val partial = File(directory, "${finalFile.name}.part")
    private val mutex = Mutex()

    fun installed(): File? = finalFile.takeIf { it.isFile && it.length() == model.bytes }
    fun downloadedBytes(): Long = partial.length().coerceIn(0, model.bytes)

    /** Removes the installed file and any partial download. */
    suspend fun delete() = withContext(Dispatchers.IO) {
        mutex.withLock {
            for (file in listOf(finalFile, partial)) {
                if (file.exists() && !file.delete()) throw DownloadFailure("Saraswati couldn’t delete the model.")
            }
        }
    }

    suspend fun fetch(progress: (DownloadProgress) -> Unit): File = withContext(Dispatchers.IO) {
        mutex.withLock {
            installed()?.let { return@withLock it }
            if (!folder.isDirectory && !folder.mkdirs()) {
                throw DownloadFailure("Saraswati couldn’t create its model folder.")
            }
            if (partial.length() > model.bytes && !partial.delete()) {
                throw DownloadFailure("Saraswati couldn’t clear the incomplete download.")
            }
            carryOn(progress)
            verify(progress)
            if (!partial.renameTo(finalFile)) {
                throw DownloadFailure("Saraswati couldn’t save the verified model.")
            }
            finalFile
        }
    }

    /** Resumes until every byte is here. Any progress makes it patient again. */
    private suspend fun carryOn(progress: (DownloadProgress) -> Unit) {
        var furthest = partial.length()
        var failures = 0
        while (true) {
            val offset = partial.length()
            if (folder.usableSpace < model.bytes - offset) throw DownloadFailure("Free more space on your phone and try again.")
            if (offset == model.bytes) return
            try {
                return transfer(offset, progress)
            } catch (fatal: DownloadFailure) {
                throw fatal
            } catch (_: IOException) {
                // Also what Android throws when the Wi-Fi goes, or when nothing has arrived for a while.
                coroutineContext.ensureActive()
            }
            if (partial.length() > furthest) {
                furthest = partial.length()
                failures = 0
            }
            if (failures++ >= patience) throw ConnectionLost("The connection keeps breaking. Nothing is lost, and Saraswati tries again by itself.")
            wait((1_000L shl minOf(failures - 1, 5)).coerceAtMost(25_000))
        }
    }

    private suspend fun transfer(offset: Long, progress: (DownloadProgress) -> Unit) {
        val connection = connect(offset)
        try {
            val start = when (val status = connection.responseCode) {
                200 -> 0L
                206 -> {
                    val range = connection.getHeaderField("Content-Range")
                    if (range != "bytes $offset-${model.bytes - 1}/${model.bytes}") {
                        throw DownloadFailure("The server sent an unexpected download range.")
                    }
                    offset
                }
                408, 429, in 500..599 -> throw Interrupted("HTTP $status")
                else -> throw DownloadFailure("The model server returned HTTP $status. Try again later.")
            }
            val expected = model.bytes - start
            val contentLength = connection.getHeaderField("Content-Length")?.toLongOrNull()
            if (contentLength != null && contentLength != expected) {
                throw DownloadFailure("The download size did not match the model manifest.")
            }
            connection.inputStream.use { input ->
                FileOutputStream(partial, start > 0).use { output ->
                    val buffer = ByteArray(128 * 1024)
                    var total = start
                    var lastUpdate = System.nanoTime()
                    progress(DownloadProgress.Transferring(total))
                    while (true) {
                        coroutineContext.ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        if (count > model.bytes - total) {
                            throw DownloadFailure("The model server sent more data than expected.")
                        }
                        output.write(buffer, 0, count)
                        total += count
                        if (total == model.bytes || System.nanoTime() - lastUpdate >= 200_000_000L) {
                            progress(DownloadProgress.Transferring(total))
                            lastUpdate = System.nanoTime()
                        }
                    }
                    if (total != model.bytes) throw Interrupted("The connection closed early")
                    output.fd.sync()
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun connect(offset: Long): HttpURLConnection {
        var url = URI(model.url).toURL()
        repeat(6) {
            if (url.protocol != "https") throw DownloadFailure("The model server sent an insecure redirect.")
            val connection = open(url).apply {
                connectTimeout = 15_000
                readTimeout = 15_000
                instanceFollowRedirects = false
                setRequestProperty("Accept-Encoding", "identity")
                if (offset > 0) setRequestProperty("Range", "bytes=$offset-")
            }
            try {
                if (connection.responseCode !in setOf(301, 302, 303, 307, 308)) return connection
                val target = connection.getHeaderField("Location")
                    ?: throw DownloadFailure("The model server sent a redirect without a destination.")
                url = url.toURI().resolve(target).toURL()
            } catch (error: Exception) {
                connection.disconnect()
                throw error
            }
            connection.disconnect()
        }
        throw DownloadFailure("The model server sent too many redirects.")
    }

    private suspend fun verify(progress: (DownloadProgress) -> Unit) {
        progress(DownloadProgress.Verifying)
        val digest = MessageDigest.getInstance("SHA-256")
        partial.inputStream().use { input ->
            val buffer = ByteArray(128 * 1024)
            while (true) {
                coroutineContext.ensureActive()
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        val expected = model.sha256.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        if (!MessageDigest.isEqual(digest.digest(), expected)) {
            if (!partial.delete()) throw DownloadFailure("The checksum failed and Saraswati couldn’t clear the download.")
            throw DownloadFailure("The checksum failed. Download a fresh copy.")
        }
    }
}
