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
import dev.jarvis.astra63.core.visual.Pixels
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** The images that Jarvis has made. They belong to the chat: they are only in the app's private storage, and go when it goes. */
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

    @Throws(IOException::class)
    fun keep(name: String) {
        val pixels = newest.get(name) ?: return
        folder.mkdirs()
        val part = File(folder, "$name.part")
        part.outputStream().use { bitmap(pixels).compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (!part.renameTo(file(name))) throw IOException("No room for the image")
    }

    /** Deletes every image that the chat, which has [names], doesn't show any more. */
    fun keepOnly(names: Set<String>) {
        if (latest in names) latest = null
        folder.listFiles().orEmpty().forEach { file -> if (file.nameWithoutExtension.let { it !in names && it != latest }) file.delete() }
        newest.snapshot().keys.forEach { if (it !in names && it != latest) newest.remove(it) }
    }

    /** Puts a copy into the phone's photos, where every app can find it. */
    @Throws(IOException::class)
    fun save(context: Context, name: String) {
        val copy = copy(context, name)
        val photos = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "Jarvis ${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss"))}.jpg")
            put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Jarvis")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
        val place = photos.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: throw IOException("The phone has no place for photos")
        try {
            (photos.openOutputStream(place) ?: throw IOException("The new photo can’t be opened")).use { out -> copy.inputStream().use { it.copyTo(out) } }
            photos.update(place, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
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

    /** A JPEG that says what made it, because nobody should take it for a real photo. */
    private fun copy(context: Context, name: String): File {
        val pixels = find(name) ?: throw IOException("The image is gone")
        val file = File(context.cacheDir, "images/Jarvis.jpg")
        file.parentFile?.mkdirs()
        file.outputStream().use { bitmap(pixels).compress(Bitmap.CompressFormat.JPEG, 95, it) }
        ExifInterface(file).run {
            setAttribute(ExifInterface.TAG_SOFTWARE, "AI image, made by Jarvis with SD-Turbo")
            saveAttributes()
        }
        return file
    }

    private fun ContentResolver.remove(place: Uri) = delete(place, null, null)

    private fun bitmap(pixels: Pixels) = Bitmap.createBitmap(pixels.colours, pixels.columns, pixels.rows, Bitmap.Config.ARGB_8888)

    /** A picture that a model wrote could name anything, so only names like those that Jarvis gives are looked for. */
    private fun read(name: String): Pixels? {
        if (!NAMES.matches(name)) return null
        val image = BitmapFactory.decodeFile(file(name).path) ?: return null
        val colours = IntArray(image.width * image.height)
        image.getPixels(colours, 0, image.width, 0, 0, image.width, image.height)
        return Pixels(image.width, image.height, colours)
    }

    private fun file(name: String) = File(folder, "$name.png")

    private companion object {
        val NAMES = Regex("""\d+-\d+""")
    }
}
