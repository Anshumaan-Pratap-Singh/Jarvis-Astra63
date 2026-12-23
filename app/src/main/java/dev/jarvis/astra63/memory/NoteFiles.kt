package dev.jarvis.astra63.memory

import android.content.Context
import android.net.Uri
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import dev.jarvis.astra63.chat.copyFrom
import dev.jarvis.astra63.core.backup.Snapshots
import java.io.File
import java.io.InputStream

/**
 * The PDFs and pictures that notes were read from. They stay on the phone: only their words are searched and shared. Android
 * backs up nothing of Jarvis's.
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

    /** Lets go of the files of notes that are gone, however they went, and fetches those of notes that came back. */
    fun keepOnly(notes: Set<String>) {
        for (file in all()) if (file.nameWithoutExtension !in notes) snapshots.letGo(file.nameWithoutExtension, file)
        for (file in snapshots.waiting()) if (file.nameWithoutExtension in notes) {
            folder.mkdirs()
            file.renameTo(File(folder, file.name))
        }
    }
}
