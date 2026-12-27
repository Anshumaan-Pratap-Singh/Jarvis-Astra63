package dev.jarvis.astra63.settings

import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.ParcelFileDescriptor
import dev.jarvis.astra63.core.PartFailure
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * What a new installation needs to go on where the last one was: memories, notes with their files, and the key to the owner's
 * server. It lies in the only [place] that Android may back up to the owner's Google account, and Android puts it back
 * before the new Jarvis starts for the first time. The chat isn't in it, and neither are models and settings.
 *
 * @param mine Exists once this installation has looked at [place], and is never backed up. So whatever is there without it
 *   came from the backup.
 */
internal class CloudCopy(
    private val place: File,
    private val mine: File,
    private val backup: Backup,
    private val files: () -> List<File>,
    private val putFile: (String, InputStream) -> Unit,
    /** What the phone needs to go on with the server, or null while nothing is shared. */
    private val server: suspend () -> String?,
    private val goOn: suspend (String) -> Unit,
    /** Changes with everything that is kept here. */
    private val stamp: suspend () -> Any,
    private val mostBytes: Long = MOST_BYTES,
) {
    private val lock = Mutex()
    private val words = File(place, "memories.jarvis")
    private val key = File(place, "server.json")
    private val beside = File(place, "files")
    private var kept: Any? = null
    private var news: String? = null

    /** Brings back what Android restored, once. Call it before the memory is shared, because the server is only asked for everything after this. */
    suspend fun comeBack(): Unit = lock.withLock { bringBack() }

    /** What to tell the owner when something came back, once. */
    suspend fun news(): String? = lock.withLock {
        bringBack()
        news.also { news = null }
    }

    /** Writes down what has changed, for the next time that Android makes a backup. */
    suspend fun keep(): Unit = lock.withLock {
        bringBack()
        val now = stamp()
        if (now == kept) return@withLock
        val shared = server()
        // An installation that has nothing yet must not replace the backup of one that had something.
        if (!words.exists() && shared == null && backup.nothing()) return@withLock
        put(words) { file -> file.outputStream().use { backup.writeWords(it) } }
        if (shared == null) key.delete() else put(key) { it.writeText(shared) }
        keepFiles()
        kept = now
    }

    private suspend fun bringBack() {
        if (mine.exists()) return
        if (words.exists() || key.exists()) {
            var said: String? = null
            if (words.exists()) try {
                words.inputStream().use { backup.read(it, "") }
                said = "Your memories and notes are back, from your Google backup."
            } catch (_: PartFailure) {
                // It will never open, and must not keep Jarvis from remembering. The server may still have everything.
                words.renameTo(File(mine.path + "-broken"))
            }
            for (file in beside.listFiles().orEmpty()) file.inputStream().use { putFile(file.name, it) }
            if (key.exists()) {
                goOn(key.readText())
                if (said == null) said = "I’m connected to your server again, and I’m fetching your memories."
            }
            news = said
        }
        mine.parentFile?.mkdirs()
        mine.writeText("")
    }

    /** Copies the newest PDFs and pictures as long as there is room, because Android backs up nothing at all when it is too much. */
    private fun keepFiles() {
        var left = mostBytes - words.length()
        val chosen = files().filter { it.extension != "part" }.sortedByDescending { it.lastModified() }.filter { file -> (file.length() <= left).also { if (it) left -= file.length() } }
        val names = chosen.mapTo(HashSet()) { it.name }
        for (old in beside.listFiles().orEmpty()) if (old.name !in names) old.delete()
        for (file in chosen) {
            val copy = File(beside, file.name)
            if (copy.length() == file.length() && copy.lastModified() == file.lastModified()) continue
            put(copy) { file.copyTo(it, overwrite = true) }
            copy.setLastModified(file.lastModified())
        }
    }

    /** Never leaves half a file, which could be what Android backs up. */
    private inline fun put(file: File, write: (File) -> Unit) {
        val part = File(mine.path + "-part").also { it.parentFile?.mkdirs() }
        write(part)
        file.parentFile?.mkdirs()
        if (!part.renameTo(file)) throw IOException("Can't keep ${file.name}")
    }

    companion object {
        const val PLACE = "cloud"

        /** In a folder that Android never backs up. */
        const val MINE = "cloud-mine"
        const val TAKEN = "cloud-taken"

        /** Android allows 25 MB. */
        const val MOST_BYTES = 20_000_000L
    }
}

/** Lets Android do its backup as always, and only notes when, so that the settings can say whether it ever happens. */
class CloudAgent : BackupAgent() {
    override fun onFullBackup(data: FullBackupDataOutput) {
        super.onFullBackup(data)
        if (data.transportFlags and FLAG_CLIENT_SIDE_ENCRYPTION_ENABLED != 0) File(noBackupFilesDir, CloudCopy.TAKEN).writeText("${System.currentTimeMillis()}")
    }

    // These two are for a kind of backup that Jarvis doesn't use.
    override fun onBackup(old: ParcelFileDescriptor?, data: BackupDataOutput?, new: ParcelFileDescriptor?) = Unit
    override fun onRestore(data: BackupDataInput?, version: Int, new: ParcelFileDescriptor?) = Unit
}
