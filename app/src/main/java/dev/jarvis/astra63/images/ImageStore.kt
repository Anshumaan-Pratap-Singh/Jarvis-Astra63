package dev.jarvis.astra63.images

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.util.LruCache
import androidx.core.content.FileProvider
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.visual.Pixels
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The images and films that Jarvis has made. They belong to the chat: they are only in the app's private storage, and go when it goes. */
internal class ImageStore(private val folder: File) {
    private val newest = LruCache<String, Pixels>(6)

    /** Made just now, so the chat may not know it yet. */
    @Volatile private var latest: String? = null

    fun find(name: String): Pixels? = newest.get(name) ?: read(name)?.also { newest.put(name, it) }

    /** Shows what there is of an image that is still being made. */
    fun show(name: String, pixels: Pixels) {
        latest = name
        newest.put(name, pixels)
    }

    /** Shows an image that came as a file from the PC. */
    fun show(name: String, image: ByteArray) {
        show(name, pixels(BitmapFactory.decodeByteArray(image, 0, image.size) ?: return))
    }

    /** Keeps what was shown last under this name. Throws [PartFailure] in words for the owner. */
    suspend fun keepShown(name: String) = withContext(Dispatchers.IO) {
        try {
            keep(name)
        } catch (failure: IOException) {
            throw PartFailure("I couldn’t save it. Free some storage and try again.", failure)
        }
    }

    @Throws(IOException::class)
    fun keep(name: String) {
        val pixels = newest.get(name) ?: return
        folder.mkdirs()
        val part = File(folder, "$name.part")
        part.outputStream().use { bitmap(pixels).compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!part.renameTo(file(name))) throw IOException("No room for the image")
    }

    /** The film called [name], which has an image of the same name, or null when there is none. */
    fun film(name: String): File? = if (NAMES.matches(name)) File(folder, "$name.mp4").takeIf { it.isFile } else null

    /** Keeps the film that [write] puts into a file. One that is stopped half-way leaves nothing. */
    @Throws(IOException::class)
    fun keepFilm(name: String, write: (File) -> Unit) {
        folder.mkdirs()
        val part = File(folder, "$name.part")
        try {
            write(part)
            if (!part.renameTo(File(folder, "$name.mp4"))) throw IOException("No room for the film")
        } finally {
            part.delete()
        }
    }

    /** Deletes every image and film that the chat, which has [names], doesn't show any more. */
    fun keepOnly(names: Set<String>) {
        if (latest in names) latest = null
        folder.listFiles().orEmpty().forEach { file -> if (file.nameWithoutExtension.let { it !in names && it != latest }) file.delete() }
        newest.snapshot().keys.forEach { if (it !in names && it != latest) newest.remove(it) }
    }

    /** Puts a copy into the phone's photos, where every app can find it. A film goes among the videos there. */
    @Throws(IOException::class)
    fun save(context: Context, name: String) {
        val film = film(name) != null
        val copy = copy(context, name)
        val photos = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, "Saraswati ${if (film) "AI film " else ""}${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss"))}.${copy.extension}")
            put(MediaStore.MediaColumns.MIME_TYPE, type(name))
            put(MediaStore.MediaColumns.RELATIVE_PATH, "${if (film) Environment.DIRECTORY_MOVIES else Environment.DIRECTORY_PICTURES}/Saraswati")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val place = photos.insert(if (film) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw IOException("The phone has no place for photos")
        try {
            (photos.openOutputStream(place) ?: throw IOException("The new photo can’t be opened")).use { out -> copy.inputStream().use { it.copyTo(out) } }
            photos.update(place, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (failure: IOException) {
            photos.remove(place)
            throw failure
        } finally {
            copy.delete()
        }
    }

    /** Where another app may read a copy. */
    @Throws(IOException::class)
    fun address(context: Context, name: String): Uri = FileProvider.getUriForFile(context, "${context.packageName}.camera", copy(context, name))

    /** What kind of file another app gets. */
    fun type(name: String) = if (film(name) != null) "video/mp4" else "image/jpeg"

    /** The film, or a JPEG that says what made it, because nobody should take it for a real photo. */
    private fun copy(context: Context, name: String): File {
        film(name)?.let { film -> return film.copyTo(File(context.cacheDir, "images/Jarvis AI film.mp4"), overwrite = true) }
        val pixels = find(name) ?: throw IOException("The image is gone")
        val file = File(context.cacheDir, "images/Jarvis.jpg")
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap(pixels).compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file).run {
            setAttribute(ExifInterface.TAG_SOFTWARE, "AI image, made by Saraswati")
            saveAttributes()
        }
        return file
    }

    private fun ContentResolver.remove(place: Uri) = delete(place, null, null)

    private fun bitmap(pixels: Pixels) = Bitmap.createBitmap(pixels.colours, pixels.columns, pixels.rows, Bitmap.Config.ARGB_8888)

    /** A picture that a model wrote could name anything, so only names like those that Jarvis gives are looked for. */
    private fun read(name: String): Pixels? {
        if (!NAMES.matches(name)) return null
        return pixels(BitmapFactory.decodeFile(file(name).path) ?: return null)
    }

    private fun pixels(image: Bitmap): Pixels {
        val colours = IntArray(image.width * image.height)
        image.getPixels(colours, 0, image.width, 0, 0, image.width, image.height)
        return Pixels(image.width, image.height, colours)
    }

    private fun file(name: String) = File(folder, "$name.png")

    private companion object {
        val NAMES = Regex("""\d+-\d+""")
    }
}
