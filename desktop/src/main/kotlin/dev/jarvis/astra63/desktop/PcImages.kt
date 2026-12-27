package dev.jarvis.astra63.desktop

import com.sun.jna.platform.win32.KnownFolders
import com.sun.jna.platform.win32.Shell32Util
import com.sun.jna.platform.win32.Win32Exception
import dev.jarvis.astra63.core.visual.Pixels
import dev.jarvis.astra63.visual.Keeping
import java.awt.Image as Picture
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.image.BufferedImage
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/** The points of an image file, or null when [bytes] aren't one. */
internal fun pixelsOf(bytes: ByteArray): Pixels? = try {
    Image.makeFromEncoded(bytes).use { image ->
        val info = ImageInfo(image.width, image.height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
        org.jetbrains.skia.Bitmap().use { bitmap ->
            bitmap.allocPixels(info)
            if (!image.readPixels(bitmap)) return null
            val colours = IntArray(image.width * image.height)
            ByteBuffer.wrap(bitmap.readPixels()!!).order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(colours)
            Pixels(image.width, image.height, colours)
        }
    }
} catch (_: IllegalArgumentException) {
    null
}

/** A smaller file of the same image, for the way to a phone. */
internal fun jpegOf(bytes: ByteArray): ByteArray? = try {
    Image.makeFromEncoded(bytes).use { it.encodeToData(EncodedImageFormat.JPEG, 92)?.bytes }
} catch (_: IllegalArgumentException) {
    null
}

/** The images that he has made here. They belong to the chat: they are only in his own [folder], and go when it goes. */
internal class PcImages(private val folder: File) {
    private val newest = object : LinkedHashMap<String, Pixels>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: Map.Entry<String, Pixels>) = size > 6
    }

    /** Made just now, so the chat may not know it yet. */
    private var latest: String? = null

    @Synchronized fun find(name: String): Pixels? = newest[name] ?: file(name)?.takeIf { it.isFile }?.let { pixelsOf(it.readBytes()) }?.also { newest[name] = it }

    /** Shows what there is of an image that is still being made. */
    @Synchronized fun show(name: String, pixels: Pixels) {
        latest = name
        newest[name] = pixels
    }

    @Throws(IOException::class)
    fun keep(name: String, png: ByteArray) {
        val file = file(name) ?: return
        folder.mkdirs()
        val part = File(folder, "$name.part")
        part.writeBytes(png)
        if (!part.renameTo(file)) throw IOException("No room for the image")
    }

    /** Deletes every image that the chat, which has [names], doesn't show any more. */
    @Synchronized fun keepOnly(names: Set<String>) {
        if (latest in names) latest = null
        folder.listFiles().orEmpty().forEach { if (it.nameWithoutExtension !in names && it.nameWithoutExtension != latest) it.delete() }
        newest.keys.removeAll { it !in names && it != latest }
    }

    /** A picture that a model wrote could name anything, so only names like those that he gives are looked for. */
    fun file(name: String): File? = if (NAMES.matches(name)) File(folder, "$name.png") else null

    private companion object {
        val NAMES = Regex("""\d+-\d+""")
    }
}

/** Puts an image that the owner wants to keep among their pictures, or on the clipboard. */
internal class PcKeeping(private val images: PcImages, private val pictures: () -> File = ::pictures) : Keeping {
    override suspend fun save(name: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val image = images.file(name)?.takeIf { it.isFile } ?: return@withContext false
            val to = File(pictures(), "Saraswati").apply { mkdirs() }
            // Its name says what made it, because nobody should take it for a real photo.
            image.copyTo(File(to, "AI image ${LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH.mm.ss"))}.png"))
            true
        } catch (_: IOException) {
            false
        }
    }

    override fun share(name: String) {
        val pixels = images.find(name) ?: return
        val image = BufferedImage(pixels.columns, pixels.rows, BufferedImage.TYPE_INT_RGB).apply { setRGB(0, 0, pixels.columns, pixels.rows, pixels.colours, 0, pixels.columns) }
        try {
            Toolkit.getDefaultToolkit().systemClipboard.setContents(Copied(image), null)
        } catch (_: IllegalStateException) {
            // Another program is using the clipboard just now.
        }
    }

    private class Copied(private val image: Picture) : Transferable {
        override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor)
        override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.imageFlavor
        override fun getTransferData(flavor: DataFlavor): Any = image
    }
}

/** Where the owner's pictures are. Windows knows, because the folder may have been moved. */
private fun pictures(): File = try {
    if (onWindows) File(Shell32Util.getKnownFolderPath(KnownFolders.FOLDERID_Pictures)) else null
} catch (_: Win32Exception) {
    null
} catch (_: LinkageError) {
    null
} ?: File(System.getProperty("user.home"), "Pictures")
