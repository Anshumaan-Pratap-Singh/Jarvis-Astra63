package dev.jarvis.astra63.memory

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import dev.jarvis.astra63.chat.copyFrom
import dev.jarvis.astra63.core.backup.Snapshots
import java.io.File
import java.io.IOException
import java.io.InputStream

/**
 * The PDFs and pictures that notes were read from. Only their words are searched. The
 * AIs that the owner has let in can look at smaller copies, see [SeenByOthers]. Android backs up only what is in
 * [dev.jarvis.astra63.settings.CloudCopy].
 */
internal class NoteFiles(private val context: Context, private val snapshots: Snapshots) {
    private val folder = File(context.filesDir, "notes")

    /** Keeps a copy, because the owner may delete or move the first one. */
    fun keep(note: String, from: Uri) {
        folder.mkdirs()
        val type = context.contentResolver.getType(from)
        val ending = MimeTypeMap.getSingleton().getExtensionFromMimeType(type) ?: "file"
        copyFrom(context.contentResolver, from, File(folder, "$note.$ending"))
    }

    /** Writes [words] into a file of Jarvis's own, such as a sketch. */
    fun keep(name: String, ending: String, words: String) {
        folder.mkdirs()
        val fresh = File(folder, "$name.$ending.part")
        fresh.writeText(words)
        if (!fresh.renameTo(File(folder, "$name.$ending"))) throw IOException("Can't keep $name")
    }

    fun of(note: String): File? = folder.listFiles { file -> file.nameWithoutExtension == note }?.firstOrNull()

    /** An address that another app may open once the owner has chosen it. */
    fun address(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.camera", file)
    fun type(file: File): String = MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension) ?: "application/octet-stream"

    fun all(): List<File> = folder.listFiles().orEmpty().toList()

    /** Puts back a file from a backup, unless it is here. */
    fun putBack(name: String, content: InputStream) {
        folder.mkdirs()
        val place = File(folder, name)
        if (place.exists()) return
        val part = File(folder, "$name.part")
        try {
            part.outputStream().use { content.copyTo(it) }
            part.renameTo(place)
        } finally {
            part.delete()
        }
    }

    /** The note that a new sketch is for may still be written. */
    private fun File.waits() = name.startsWith("sketch-") && System.currentTimeMillis() - lastModified() < 7 * 24 * 3_600_000L

    /** Lets go of the files of notes that are gone, however they went, and fetches those of notes that came back. */
    fun keepOnly(notes: Set<String>) {
        for (file in all()) if (file.nameWithoutExtension !in notes && !file.waits()) snapshots.letGo(file.nameWithoutExtension, file)
        for (file in snapshots.waiting()) if (file.nameWithoutExtension in notes) {
            folder.mkdirs()
            file.renameTo(File(folder, file.name))
        }
    }
}
