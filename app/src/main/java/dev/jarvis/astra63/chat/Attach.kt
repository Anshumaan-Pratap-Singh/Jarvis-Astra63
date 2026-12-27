package dev.jarvis.astra63.chat

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.text.PDFTextStripper
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Attached
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import kotlin.math.max
import kotlin.math.roundToInt

private const val MB = 1024 * 1024
private const val LARGEST_TEXT = 2 * MB
private const val LARGEST_PDF = 100 * MB
private const val LARGEST_PHOTO = 40 * MB

/** About a whole novel. Later text is left out, because Jarvis reads only parts of anything this long. */
private const val MOST_CHARACTERS = 1_000_000
private const val MOST_PAGES = 600

/** The longest side of a photo for the model, which shrinks larger ones anyway. */
private const val PHOTO_SIDE = 896

private val pictures = setOf("jpg", "jpeg", "png", "webp", "heic", "heif", "bmp", "gif")
private val texts = setOf("txt", "md", "markdown", "text", "csv", "tsv", "json", "log", "xml", "html", "htm", "yaml", "yml", "ini", "srt")

/** Whether [readAttached] can read a file with this name. */
internal fun readable(name: String) = name.substringAfterLast('.', "").lowercase().let { it == "pdf" || it in pictures || it in texts }

/** What the file picker offers. Some apps give Markdown no type of its own. */
internal val FILE_TYPES = arrayOf("application/pdf", "text/*", "application/json", "application/octet-stream")

/** Where the camera app puts a photo. The file is deleted as soon as Jarvis has read it. */
internal fun cameraFile(context: Context): Uri {
    val file = File(context.cacheDir, "camera/photo.jpg")
    file.parentFile?.mkdirs()
    return FileProvider.getUriForFile(context, "${context.packageName}.camera", file)
}

internal fun forgetCameraFile(context: Context) = File(context.cacheDir, "camera").deleteRecursively()

/**
 * Reads a photo or file that the owner chose. Throws [PartFailure] when it can't be used. Call it away from the main thread.
 *
 * @param scans Whether a PDF may be only pictures of pages. Then its text is empty.
 */
internal fun readAttached(context: Context, uri: Uri, scans: Boolean = false): Attached {
    val resolver = context.contentResolver
    // Only what another app shares. A path could point into Jarvis's own storage.
    if (uri.scheme != ContentResolver.SCHEME_CONTENT) throw PartFailure("I can’t open that file. Add it from Files instead.")
    val type = resolver.getType(uri).orEmpty()
    val name = nameOf(resolver, uri)
    val ending = name.substringAfterLast('.', "").lowercase()
    try {
        return when {
            type.startsWith("image/") || ending in pictures -> photo(resolver, uri, if (uri == cameraFile(context)) "Photo" else name.ifEmpty { "Photo" })
            type == "application/pdf" || ending == "pdf" -> pdf(context, uri, name.ifEmpty { "PDF" }, scans)
            type.startsWith("text/") || type == "application/json" || ending in texts -> text(resolver, uri, name.ifEmpty { "File" })
            else -> throw PartFailure("I can read photos, PDFs, and text or Markdown files, but not ${if (ending.isEmpty()) "that one" else ".$ending files"}.")
        }
    } catch (failure: PartFailure) {
        throw failure
    } catch (failure: IOException) {
        throw PartFailure("I couldn’t open $name. It may have moved or been damaged.", failure)
    } catch (failure: SecurityException) {
        throw PartFailure("Android didn’t let me open that file. Add it again from Files.", failure)
    } catch (failure: OutOfMemoryError) {
        throw PartFailure("That file is too large for me to open.", failure)
    }
}

internal fun nameOf(resolver: ContentResolver, uri: Uri): String = try {
    resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
} catch (_: RuntimeException) {
    null
}.orEmpty().replace(Regex("\\s+"), " ").trim().take(80)

private fun open(resolver: ContentResolver, uri: Uri): InputStream = resolver.openInputStream(uri) ?: throw IOException("Nothing to read")

private fun photo(resolver: ContentResolver, uri: Uri, name: String): Attached.Photo {
    val bytes = open(resolver, uri).use { it.upTo(LARGEST_PHOTO) }
    // Turns the photo the right way up, too.
    val bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(ByteBuffer.wrap(bytes))) { decoder, info, _ ->
        val scale = PHOTO_SIDE.toFloat() / max(info.size.width, info.size.height)
        if (scale < 1) decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }
    val out = ByteArrayOutputStream()
    // Drawing it again leaves out where and when it was taken.
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    bitmap.recycle()
    return Attached.Photo(name, out.toByteArray())
}

private fun text(resolver: ContentResolver, uri: Uri, name: String): Attached.Paper {
    val bytes = open(resolver, uri).use { it.upTo(LARGEST_TEXT) }
    return paper(name, words(bytes))
}

/** UTF-8, UTF-16 with its mark, or else the old Windows set, in which nothing is invalid. */
internal fun words(bytes: ByteArray): String {
    fun starts(vararg mark: Int) = bytes.size >= mark.size && mark.indices.all { bytes[it] == mark[it].toByte() }
    return when {
        starts(0xEF, 0xBB, 0xBF) -> bytes.decodeToString(3)
        starts(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
        starts(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
        else -> try {
            bytes.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            String(bytes, charset("windows-1252"))
        }
    }
}

private fun paper(name: String, text: String): Attached.Paper {
    if (text.count { it == '\u0000' } > text.length / 100) throw PartFailure("$name isn’t a text file, so I can’t read it.")
    if (text.isBlank()) throw PartFailure("$name is empty.")
    return Attached.Paper(name, text.take(MOST_CHARACTERS))
}

private fun pdf(context: Context, uri: Uri, name: String, scans: Boolean): Attached.Paper {
    PDFBoxResourceLoader.init(context.applicationContext)
    val copy = File.createTempFile("paper", ".pdf", context.cacheDir)
    try {
        copyFrom(context.contentResolver, uri, copy)
        val words = pdfWords(copy, context.cacheDir)
        if (words.count(Char::isLetterOrDigit) < 20) if (scans) return Attached.Paper(name, "") else throw PartFailure("$name has no text in it, only pictures of pages. Take a photo of the page you need instead.")
        return paper(name, words)
    } catch (_: InvalidPasswordException) {
        throw PartFailure("$name is locked with a password, so I can’t read it.")
    } catch (failure: PartFailure) {
        throw failure
    } catch (failure: RuntimeException) {
        // A damaged file can fail anywhere inside the library.
        throw IOException(failure)
    } finally {
        copy.delete()
    }
}

/** The words of every page, with a form feed between pages. */
internal fun pdfWords(file: File, scratch: File): String =
    PDDocument.load(file, MemoryUsageSetting.setupMixed(16L * MB).setTempDir(scratch)).use { document ->
        val stripper = PDFTextStripper()
        stripper.sortByPosition = true
        val text = StringBuilder()
        for (page in 1..minOf(document.numberOfPages, MOST_PAGES)) {
            if (page > 1) text.append('\u000C')
            stripper.startPage = page
            stripper.endPage = page
            text.append(stripper.getText(document).replace('\u000C', ' '))
            if (text.length > MOST_CHARACTERS) break
        }
        text.toString()
    }

/** Copies what the owner chose to [to]. Throws [PartFailure] when it is too large. */
internal fun copyFrom(resolver: ContentResolver, from: Uri, to: File) = open(resolver, from).use { input -> to.outputStream().use { input.copyUpTo(it, LARGEST_PDF) } }

private fun InputStream.upTo(most: Int): ByteArray = ByteArrayOutputStream().also { copyUpTo(it, most) }.toByteArray()

private fun InputStream.copyUpTo(out: java.io.OutputStream, most: Int) {
    val buffer = ByteArray(64 * 1024)
    var total = 0L
    while (true) {
        val read = read(buffer)
        if (read < 0) return
        total += read
        if (total > most) throw PartFailure("That file is too large. The most I can open is ${most / MB} MB.")
        out.write(buffer, 0, read)
    }
}
