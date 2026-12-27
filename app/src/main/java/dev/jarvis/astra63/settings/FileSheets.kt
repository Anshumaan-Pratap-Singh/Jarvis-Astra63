package dev.jarvis.astra63.settings

import android.app.Application
import android.content.ActivityNotFoundException
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import dev.jarvis.astra63.chat.copyFrom
import dev.jarvis.astra63.chat.nameOf
import dev.jarvis.astra63.chat.pdfWords
import dev.jarvis.astra63.chat.readable
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.sharing.FileShelf
import dev.jarvis.astra63.core.sharing.OwnFile
import dev.jarvis.astra63.core.sharing.OwnFiles
import dev.jarvis.astra63.look.ChoicePlate
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.News
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.ProgressPlate
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Stuff
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.io.File
import java.io.IOException
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The files that the owner uploaded. */
internal data object FileSheet : MemorySheet

/** A file that the owner chose but hasn't said yes to. @property size Null when the app that it comes from doesn't say. */
internal data class PickedFile(val uri: Uri, val name: String, val size: Long?)

/** A file on its way. @property up To the server, and not from it. @property number Which one it is, of [of]. */
internal data class MovingFile(val name: String, val up: Boolean, val done: Float = 0f, val number: Int = 1, val of: Int = 1)

/**
 * @property on Whether there is a server to keep files on.
 * @property all What is there, or null until it has answered.
 * @property picked What waits for the owner's yes. Nothing of it has left the phone.
 */
internal data class FilesState(val on: Boolean = true, val all: OwnFiles? = null, val picked: List<PickedFile> = emptyList(), val moving: MovingFile? = null, val message: String? = null)

internal class FileCalls(
    val look: () -> Unit = {},
    /** Lets the owner choose files. */
    val choose: () -> Unit = {},
    /** The owner says yes to what is picked. */
    val upload: () -> Unit = {},
    /** The owner doesn't want what is picked, or closes the page. */
    val leave: () -> Unit = {},
    val stop: () -> Unit = {},
    val open: (OwnFile) -> Unit = {},
    val save: (OwnFile) -> Unit = {},
    val ask: (OwnFile) -> Unit = {},
    val delete: (OwnFile) -> Unit = {},
)

/** Uploads what the owner said yes to, and nothing else. [upload] is only called by the button under the names of the files. */
internal class FilesModel(private val app: Application, private val scope: CoroutineScope, private val shelf: FileShelf) {
    private val current = MutableStateFlow(FilesState())
    val state = current.asStateFlow()
    private var moving: Job? = null
    private val folder = File(app.cacheDir, "files")

    fun look() {
        scope.launch {
            withContext(Dispatchers.IO) {
                // Another app may still be reading what was opened a moment ago.
                for (old in folder.listFiles().orEmpty()) if (System.currentTimeMillis() - old.lastModified() > DAY_MS) old.deleteRecursively()
            }
            refresh()
        }
    }

    private suspend fun refresh() {
        val on = withContext(Dispatchers.IO) { shelf.isOn }
        current.update { it.copy(on = on) }
        if (on) try {
            val all = shelf.all()
            current.update { it.copy(all = all) }
        } catch (failure: PartFailure) {
            current.update { it.copy(message = failure.message) }
        }
    }

    /** Only remembers which ones they are. */
    fun pick(files: List<Uri>) {
        scope.launch {
            // A path could point into Jarvis's own storage.
            val fine = withContext(Dispatchers.IO) { files.filter { it.scheme == ContentResolver.SCHEME_CONTENT }.distinct().take(MOST_AT_ONCE).map { PickedFile(it, nameOf(app.contentResolver, it).ifEmpty { "File" }, sizeOf(it)) } }
            current.update { it.copy(picked = fine, message = if (files.size > MOST_AT_ONCE) "That is more than $MOST_AT_ONCE files, so these are the first $MOST_AT_ONCE." else null) }
        }
    }

    fun leave() = current.update { it.copy(picked = emptyList(), message = null) }

    private fun sizeOf(uri: Uri): Long? = try {
        app.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else null }
    } catch (_: RuntimeException) {
        null
    }

    fun upload() {
        val picked = current.value.picked
        if (picked.isEmpty() || moving?.isActive == true) return
        current.update { it.copy(picked = emptyList(), message = null) }
        moving = scope.launch {
            var sent = 0
            val problems = mutableListOf<String>()
            try {
                for ((index, file) in picked.withIndex()) try {
                    current.update { it.copy(moving = MovingFile(file.name, true, 0f, index + 1, picked.size)) }
                    send(file)
                    sent++
                } catch (failure: PartFailure) {
                    problems += "${file.name}: ${failure.message}"
                }
            } finally {
                val uploaded = if (sent == 0) null else if (sent == 1) "One file is uploaded." else "$sent files are uploaded."
                current.update { it.copy(moving = null, message = (listOfNotNull(uploaded) + problems).joinToString("\n").ifEmpty { "Nothing was uploaded." }) }
                scope.launch { refresh() }
            }
        }
    }

    private suspend fun send(file: PickedFile) {
        folder.mkdirs()
        // The file may change or go while it is on its way, so what is sent is a copy.
        val copy = withContext(Dispatchers.IO) { File.createTempFile("sending", null, folder) }
        try {
            val words = withContext(Dispatchers.IO) {
                try {
                    copyFrom(app.contentResolver, file.uri, copy)
                } catch (failure: IOException) {
                    throw PartFailure("I couldn’t open it. It may have moved or been damaged.", failure)
                } catch (failure: SecurityException) {
                    throw PartFailure("Android didn’t let me open it. Choose it again.", failure)
                }
                if (copy.length() == 0L) throw PartFailure("It is empty.")
                if (type(file).equals("application/pdf", ignoreCase = true)) pdfWords(copy) else null
            }
            copy.inputStream().use { content -> shelf.upload(file.name, type(file), copy.length(), content, words) { done -> current.update { it.copy(moving = it.moving?.copy(done = done)) } } }
        } finally {
            copy.delete()
        }
    }

    private fun type(file: PickedFile): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.name.substringAfterLast('.', "").lowercase()) ?: app.contentResolver.getType(file.uri) ?: "application/octet-stream"

    /** So that other AIs can read it. A locked or damaged one is uploaded all the same. */
    private fun pdfWords(copy: File): String? = try {
        PDFBoxResourceLoader.init(app)
        pdfWords(copy, app.cacheDir).replace('\u000C', '\n').trim()
    } catch (_: IOException) {
        null
    } catch (_: RuntimeException) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }

    fun stop() {
        moving?.cancel()
    }

    /** Opens a file in whatever app the owner has for it. */
    fun open(file: OwnFile) = fetched(file) { address ->
        val show = Intent(Intent.ACTION_VIEW).setDataAndType(address, file.type).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            app.startActivity(show)
        } catch (_: ActivityNotFoundException) {
            throw PartFailure("There is no app on this phone that opens this file. You can still save it.")
        }
    }

    fun ask(file: OwnFile, take: (Uri) -> Unit) = fetched(file, take)

    private fun fetched(file: OwnFile, then: (Uri) -> Unit) = bring(file) {
        val place = File(folder, file.id.filter { it.isLetterOrDigit() || it == '-' }.ifEmpty { "file" })
        val here = File(place, file.name.replace(Regex("""[/\\:*?"<>|\x00-\x1f]"""), "_").trim('.', ' ').ifEmpty { "file" })
        if (here.length() != file.size) {
            place.mkdirs()
            val part = File(place, "part")
            part.outputStream().use { out -> shelf.fetch(file, out, ::told) }
            if (!part.renameTo(here)) throw IOException()
        }
        withContext(Dispatchers.Main) { then(FileProvider.getUriForFile(app, "${app.packageName}.camera", here)) }
    }

    /** Puts a copy where the owner said. */
    fun save(file: OwnFile, to: Uri) = bring(file, "${file.name} is saved.") {
        (app.contentResolver.openOutputStream(to, "wt") ?: throw IOException()).use { out -> shelf.fetch(file, out, ::told) }
    }

    private fun told(done: Float) = current.update { it.copy(moving = it.moving?.copy(done = done)) }

    private fun bring(file: OwnFile, said: String? = null, work: suspend () -> Unit) {
        if (moving?.isActive == true) return
        moving = scope.launch {
            var message: String? = null
            current.update { it.copy(moving = MovingFile(file.name, false), message = null) }
            try {
                withContext(Dispatchers.IO) { work() }
                message = said
            } catch (failure: PartFailure) {
                message = failure.message
            } catch (_: IOException) {
                message = "I couldn’t write ${file.name}. The phone may be full."
            } finally {
                current.update { it.copy(moving = null, message = message) }
            }
        }
    }

    fun delete(file: OwnFile) {
        scope.launch {
            try {
                shelf.delete(file)
                current.update { it.copy(message = "${file.name} is deleted.") }
            } catch (failure: PartFailure) {
                current.update { it.copy(message = failure.message) }
            }
            refresh()
        }
    }

    private companion object {
        const val MOST_AT_ONCE = 50
        const val DAY_MS = 24 * 3_600_000L
    }
}

/** @param ask Takes a file to the chat. */
@Composable
internal fun fileCalls(model: FilesModel, ask: (Uri) -> Unit): FileCalls {
    val choosing = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) model.pick(it) }
    var saving by remember { mutableStateOf<OwnFile?>(null) }
    val place = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { to ->
        val file = saving
        if (to != null && file != null) model.save(file, to)
        saving = null
    }
    return remember(model, ask) {
        FileCalls(model::look, { choosing.launch(arrayOf("*/*")) }, model::upload, model::leave, model::stop, model::open, { saving = it; place.launch(it.name) }, { model.ask(it, ask) }, model::delete)
    }
}

internal fun sized(bytes: Long): String = when {
    bytes < 1_000 -> if (bytes == 1L) "1 byte" else "$bytes bytes"
    bytes < 1_000_000 -> "${bytes / 1_000}\u00A0kB"
    bytes < 1_000_000_000 -> String.format(Locale.UK, "%.1f\u00A0MB", bytes / 1e6)
    else -> String.format(Locale.UK, "%.1f\u00A0GB", bytes / 1e9)
}

@Composable
internal fun Files(state: FilesState, calls: FileCalls) {
    LaunchedEffect(Unit) { calls.look() }
    var chosen by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    if (!state.on) return ReadingPlate {
        Heading("Files need your server")
        Quiet("They are kept on the server that shares your memory. Switch it on in the settings, under “Other AIs”, and come back.")
    }
    val moving = state.moving
    if (moving != null) {
        ProgressPlate((if (moving.up) "Uploading " else "Fetching ") + moving.name, if (moving.of > 1) "${moving.number} of ${moving.of}" else "${(moving.done * 100).toInt()}%", moving.done, Modifier.fillMaxWidth())
        if (moving.up) Quiet("Keep the app open until this is done.")
        Plate("Stop", calls.stop, Modifier.fillMaxWidth())
    } else if (state.picked.isNotEmpty()) {
        val largest = state.all?.largest ?: 0
        val tooLarge = state.picked.any { largest > 0 && (it.size ?: 0) > largest }
        ReadingPlate {
            Heading(if (state.picked.size == 1) "Upload this file?" else "Upload these ${state.picked.size} files?")
            for (file in state.picked) Quiet(file.name + (file.size?.let { ", ${sized(it)}" } ?: ""))
            Quiet(if (tooLarge) "A file can’t be larger than ${sized(largest)}, so not all of these will go." else "They are stored locked on your memory server. AIs that you gave a key can read them when you ask.")
        }
        Plates {
            Plate("Cancel", calls.leave)
            Plate("Upload", calls.upload, stuff = Stuff.Live)
        }
    } else Plate("Choose files to upload", calls.choose, Modifier.fillMaxWidth(), Stuff.Solid)
    state.message?.let { News(it) }
    val all = state.all ?: return if (state.message == null) Quiet("Looking for your files.") else Unit
    if (all.files.isEmpty()) return Quiet("No files yet. Only what you choose here, or on your brain page, is ever uploaded.")
    for (file in all.files) {
        val open = chosen == file.id
        ChoicePlate(file.name, open, { chosen = file.id.takeIf { !open }; deleting = false }, "${sized(file.size)}, ${day(file.addedAtMs)}")
        if (!open) continue
        val free = moving == null
        if (deleting) {
            Quiet("Delete it for good? There is no other copy in the app.")
            Plates {
                Plate("Keep it", { deleting = false })
                Plate("Delete", { deleting = false; chosen = null; calls.delete(file) }, stuff = Stuff.Live)
            }
        } else {
            Plates {
                Plate("Open", { calls.open(file) }, enabled = free)
                Plate("Save to phone", { calls.save(file) }, enabled = free)
            }
            Plates {
                if (readable(file.name)) Plate("Ask about it", { calls.ask(file) }, enabled = free)
                Plate("Delete", { deleting = true }, enabled = free)
            }
        }
    }
    Quiet("${sized(all.used)} of ${sized(all.room)} used.")
}
