package dev.jarvis.astra63.core.knowledge

import dev.jarvis.astra63.core.ConnectionLost
import dev.jarvis.astra63.core.DownloadFailure
import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.ModelDownload
import dev.jarvis.astra63.core.ModelFile
import dev.jarvis.astra63.core.Passage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.util.Properties
import kotlin.coroutines.coroutineContext

/**
 * One Wikipedia pack that Kiwix currently publishes.
 *
 * @property mirrors Other secure addresses for the same file, from Kiwix. The checksum covers them all.
 */
data class PackOffer(val file: ModelFile, val mirrors: List<String> = emptyList()) {
    private val parts = requireNotNull(PACK_NAME.matchEntire(file.name)) { "Not a Wikipedia pack" }.groupValues

    /** Whole articles without pictures, rather than introductions only. */
    val fullArticles get() = parts[1] == "nopic"

    /** When Kiwix made the pack, as "2026-12". */
    val month get() = parts[2]
}

/**
 * The optional Wikipedia pack: finding, downloading, checking, searching and removing it. One pack is kept at a time.
 *
 * Kiwix replaces its packs every few months and deletes old ones, so nothing is pinned in the app. Instead [offers]
 * asks Kiwix which packs exist and reads the size and SHA-256 that Kiwix publishes for each. Those come only from
 * kiwix.org over HTTPS. The pack itself may come from a mirror, but it is never opened unless it matches them.
 *
 * Keep one instance for each [directory], and run one of [install] and [remove] at a time. Searches are safe meanwhile.
 */
class WikipediaPacks(
    private val directory: File,
    private val unzstd: Unzstd,
    /** How many times to try again when the connection breaks. */
    private val patience: Int = 12,
    private val open: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) {
    private class Opened(val zim: ZimFile, val finder: ArticleFinder)

    private val mutex = Mutex()
    private var opened: Opened? = null

    /** The pack in use, or null. */
    fun installed(): PackOffer? = record(INSTALLED)?.takeIf { download(it.file).installed() != null }

    /** A pack whose download was started and can be resumed, or null. */
    fun unfinished(): PackOffer? = record(UNFINISHED)
    fun downloadedBytes(offer: PackOffer): Long = download(offer.file).downloadedBytes()

    /** The newest full and introductions-only packs, largest first. Show the size before calling [install]. */
    suspend fun offers(): List<PackOffer> = withContext(Dispatchers.IO) {
        // Only names are taken from the catalogue. The addresses are always Kiwix's own.
        val newest = PACK_NAME.findAll(text(CATALOGUE) ?: throw DownloadFailure(NOT_LISTED))
            .groupBy({ it.groupValues[1] }, { it.value })
            .map { (_, names) -> names.max() }
        newest.mapNotNull { published(it) }.sortedByDescending { it.file.bytes }
            .ifEmpty { throw DownloadFailure(NOT_LISTED) }
    }

    /**
     * Downloads or resumes [offer], checks it, prepares its title index, then removes any older pack.
     * Throws [DownloadFailure] with a message for the owner.
     */
    suspend fun install(offer: PackOffer, progress: (DownloadProgress) -> Unit) = withContext(Dispatchers.IO) {
        val current = published(offer.file.name)
        if (current == null || current.file.sha256 != offer.file.sha256 || current.file.bytes != offer.file.bytes) {
            if (installed()?.file?.sha256 != offer.file.sha256) download(offer.file).delete()
            file(UNFINISHED).delete()
            throw DownloadFailure("Kiwix has replaced that Wikipedia pack. Check again to see the newest one.")
        }
        save(UNFINISHED, current)
        val pack = fetch(current, progress)
        val context = coroutineContext
        progress(DownloadProgress.Verifying)
        try {
            ZimFile(pack, unzstd).use { zim ->
                TitleIndex.build(zim, index(pack)) { context.ensureActive() }
            }
        } catch (_: IOException) {
            throw DownloadFailure("Saraswati couldn’t read that Wikipedia pack. Free some space, then try again.")
        }
        mutex.withLock {
            closePack()
            save(INSTALLED, current)
            val keep = setOf(pack, index(pack), file(INSTALLED))
            directory.listFiles().orEmpty().filter { it !in keep }.forEach { it.delete() }
        }
    }

    /** Deletes the pack, its index and any partial download. */
    suspend fun remove() = withContext(Dispatchers.IO) {
        mutex.withLock {
            closePack()
            if (!directory.listFiles().orEmpty().map { it.delete() }.all { it }) {
                throw DownloadFailure("Saraswati couldn’t delete the Wikipedia pack.")
            }
        }
    }

    /** Passages for [topic], or none without a pack. Throws [IOException] when the pack can't be read. */
    internal suspend fun search(topic: String): List<Passage> = withContext(Dispatchers.IO) {
        mutex.withLock {
            val pack = opened ?: openPack()?.also { opened = it }
            val context = coroutineContext
            pack?.finder?.passages(topic) { context.ensureActive() }.orEmpty()
        }
    }

    /** Lets go of the pack's file. A later search opens it again. */
    suspend fun close() = mutex.withLock { closePack() }

    private fun closePack() {
        opened?.zim?.close()
        opened = null
    }

    private suspend fun openPack(): Opened? {
        val pack = installed()?.let { download(it.file).installed() } ?: return null
        val context = coroutineContext
        val zim = ZimFile(pack, unzstd)
        try {
            val titles = TitleIndex.open(zim, index(pack)) ?: run {
                TitleIndex.build(zim, index(pack)) { context.ensureActive() }
                TitleIndex.open(zim, index(pack)) ?: throw BadPack("The title index can't be read")
            }
            return Opened(zim, ArticleFinder(zim, titles))
        } catch (error: Throwable) {
            zim.close()
            throw error
        }
    }

    /** Tries each address until one starts sending, so a mirror that is down doesn't block the download. */
    private suspend fun fetch(offer: PackOffer, progress: (DownloadProgress) -> Unit): File {
        val addresses = listOf(offer.file.url) + offer.mirrors
        for ((position, address) in addresses.withIndex()) {
            // Another mirror is a better answer than waiting long for this one.
            val download = download(offer.file.copy(url = address), if (position == addresses.lastIndex) patience else minOf(patience, 1))
            val before = download.downloadedBytes()
            var moved = false
            try {
                return download.fetch {
                    if (it !is DownloadProgress.Transferring || it.bytes > before) moved = true
                    progress(it)
                }
            } catch (error: IOException) {
                if (moved || position == addresses.lastIndex) throw error
            }
        }
        error("Unreachable")
    }

    private fun download(file: ModelFile, patience: Int = 0) = ModelDownload(directory, file, patience, open = open)
    private fun index(pack: File) = File(directory, "${pack.name}.titles")
    private fun file(name: String) = File(directory, name)

    /** What Kiwix publishes about [name], or null when it no longer offers that pack. */
    private suspend fun published(name: String): PackOffer? {
        val text = text("$DOWNLOADS$name.meta4") ?: return null
        val listed = FILE_NAME.find(text)?.groupValues?.get(1)
        val bytes = FILE_SIZE.find(text)?.groupValues?.get(1)?.toLongOrNull()
        val sha256 = FILE_SHA256.find(text)?.groupValues?.get(1)?.lowercase()
        if (listed != name || bytes == null || bytes <= 0 || sha256 == null) {
            throw DownloadFailure("Kiwix’s checksum for the Wikipedia pack was missing. Try again later.")
        }
        val mirrors = FILE_MIRROR.findAll(text).map { it.groupValues[1] }
            .filter { it.endsWith("/$name") && runCatching { URI(it).host }.getOrNull() != null }
        return PackOffer(ModelFile(name, DOWNLOADS + name, bytes, sha256), mirrors.take(MAX_MIRRORS).toList())
    }

    /** A small text file from kiwix.org itself, or null when it doesn't exist. Never follows a redirect elsewhere. */
    private suspend fun text(address: String): String? {
        var url = URI(address).toURL()
        repeat(MAX_REDIRECTS) {
            coroutineContext.ensureActive()
            val host = url.host.lowercase()
            if (url.protocol != "https" || (host != "kiwix.org" && !host.endsWith(".kiwix.org"))) {
                throw DownloadFailure("Kiwix sent Saraswati to an unexpected address.")
            }
            var connection: HttpURLConnection? = null
            try {
                connection = open(url).apply {
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    instanceFollowRedirects = false
                }
                when (val status = connection.responseCode) {
                    200 -> return connection.inputStream.use { String(it.readUpTo(MAX_TEXT), Charsets.UTF_8) }
                    404, 410 -> return null
                    301, 302, 303, 307, 308 -> url = url.toURI().resolve(
                        connection.getHeaderField("Location") ?: throw ConnectionLost(UNAVAILABLE),
                    ).toURL()
                    else -> throw DownloadFailure("Kiwix returned HTTP $status. Try again later.")
                }
            } catch (failure: DownloadFailure) {
                throw failure
            } catch (_: IOException) {
                throw ConnectionLost(UNAVAILABLE)
            } catch (_: IllegalArgumentException) {
                throw ConnectionLost(UNAVAILABLE)
            } finally {
                connection?.disconnect()
            }
        }
        throw ConnectionLost(UNAVAILABLE)
    }

    private fun save(name: String, offer: PackOffer) {
        if (!directory.isDirectory && !directory.mkdirs()) {
            throw DownloadFailure("Saraswati couldn’t create its Wikipedia folder.")
        }
        val record = Properties()
        record["name"] = offer.file.name
        record["bytes"] = offer.file.bytes.toString()
        record["sha256"] = offer.file.sha256
        record["mirrors"] = offer.mirrors.joinToString(" ")
        val partial = file("$name.part")
        partial.outputStream().use { record.store(it, null) }
        if (!partial.renameTo(file(name))) throw DownloadFailure("Saraswati couldn’t save the Wikipedia pack’s details.")
    }

    private fun record(name: String): PackOffer? = try {
        val record = Properties().apply { file(name).inputStream().use(::load) }
        val pack = record.getProperty("name")
        PackOffer(
            ModelFile(pack, DOWNLOADS + pack, record.getProperty("bytes").toLong(), record.getProperty("sha256")),
            record.getProperty("mirrors").split(' ').filter { it.isNotEmpty() },
        )
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        // A half-written or edited record counts as missing.
        null
    }

    private companion object {
        /** Kiwix's documented public catalogue, and its own download server. */
        const val CATALOGUE = "https://opds.library.kiwix.org/catalog/v2/entries?name=wikipedia_en_top&count=20"
        const val DOWNLOADS = "https://download.kiwix.org/zim/wikipedia/"
        const val INSTALLED = "installed.properties"
        const val UNFINISHED = "unfinished.properties"
        const val NOT_LISTED = "Kiwix isn’t listing the Wikipedia packs right now. Try again later."
        const val UNAVAILABLE = "Saraswati couldn’t reach Kiwix. Check your connection and try again."
        const val TIMEOUT_MS = 15_000
        const val MAX_TEXT = 4 * 1024 * 1024
        const val MAX_REDIRECTS = 4
        const val MAX_MIRRORS = 5

        val FILE_NAME = Regex("""<file name="([^"]{1,200})">""")
        val FILE_SIZE = Regex("""<size>(\d{1,15})</size>""")
        val FILE_SHA256 = Regex("""<hash type="sha-256">\s*([0-9a-fA-F]{64})\s*</hash>""")
        val FILE_MIRROR = Regex("""<url[^>]{0,200}>\s*(https://[^<\s]{1,500})\s*</url>""")
    }
}

private val PACK_NAME = Regex("""wikipedia_en_top_(nopic|mini)_(\d{4}-\d{2})\.zim""")

/** At most [limit] bytes. Throws when there are more. */
internal fun InputStream.readUpTo(limit: Int): ByteArray {
    val result = ByteArrayOutputStream()
    val buffer = ByteArray(16 * 1024)
    while (true) {
        val count = read(buffer)
        if (count < 0) return result.toByteArray()
        if (result.size() + count > limit) throw IOException("The reply was too large")
        result.write(buffer, 0, count)
    }
}
