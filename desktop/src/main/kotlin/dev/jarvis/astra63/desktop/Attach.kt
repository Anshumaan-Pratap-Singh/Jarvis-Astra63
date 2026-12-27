package dev.jarvis.astra63.desktop

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Attached
import java.io.File
import java.io.IOException
import java.nio.charset.CharacterCodingException
import kotlin.math.max
import kotlin.math.roundToInt
import org.apache.pdfbox.io.MemoryUsageSetting
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.encryption.InvalidPasswordException
import org.apache.pdfbox.text.PDFTextStripper
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect

private const val MB = 1024 * 1024
private const val LARGEST_TEXT = 2 * MB
private const val LARGEST_PDF = 100 * MB
private const val LARGEST_PHOTO = 40 * MB
private const val MOST_CHARACTERS = 1_000_000
private const val MOST_PAGES = 600

/** The longest side of a photo for the model, which shrinks larger ones anyway. */
private const val PHOTO_SIDE = 896f

internal val PHOTOS = setOf("jpg", "jpeg", "png", "webp", "bmp", "gif")
internal val TEXTS = setOf("txt", "md", "markdown", "text", "csv", "tsv", "json", "log", "xml", "html", "htm", "yaml", "yml", "ini", "srt")

/** Reads a photo or file that the owner chose or dropped on the window. Throws [PartFailure] when it can't be used. */
internal fun readAttached(file: File, scratch: File): Attached {
    val name = file.name.replace(Regex("\\s+"), " ").trim().take(80)
    val ending = file.extension.lowercase()
    fun atMost(most: Int) {
        if (file.length() > most) throw PartFailure("That file is too large. The most I can open is ${most / MB} MB.")
    }
    try {
        if (!file.isFile) throw PartFailure("I can only open files, one at a time.")
        return when (ending) {
            in PHOTOS -> atMost(LARGEST_PHOTO).let { photo(name, file.readBytes()) }
            "pdf" -> atMost(LARGEST_PDF).let { pdf(name, file, scratch) }
            in TEXTS -> atMost(LARGEST_TEXT).let { paper(name, words(file.readBytes())) }
            else -> throw PartFailure("I can read photos, PDFs, and text or Markdown files, but not ${if (ending.isEmpty()) "that one" else ".$ending files"}.")
        }
    } catch (failure: IOException) {
        throw PartFailure("I couldn’t open $name. It may have moved or been damaged.", failure)
    } catch (failure: OutOfMemoryError) {
        throw PartFailure("That file is too large for me to open.", failure)
    }
}

/** Drawn again at the size that the model wants, which also leaves out where and when it was taken. */
private fun photo(name: String, bytes: ByteArray): Attached.Photo {
    val image = try {
        Image.makeFromEncoded(bytes)
    } catch (failure: IllegalArgumentException) {
        throw PartFailure("I couldn’t open $name. It may be damaged.", failure)
    }
    val scale = (PHOTO_SIDE / max(image.width, image.height)).coerceAtMost(1f)
    val wide = (image.width * scale).roundToInt().coerceAtLeast(1)
    val high = (image.height * scale).roundToInt().coerceAtLeast(1)
    val small = Bitmap().apply { allocN32Pixels(wide, high, false) }
    Canvas(small).drawImageRect(
        image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), Rect.makeWH(wide.toFloat(), high.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true,
    )
    return Attached.Photo(name, checkNotNull(Image.makeFromBitmap(small).encodeToData(EncodedImageFormat.PNG)).bytes)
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

private fun pdf(name: String, file: File, scratch: File): Attached.Paper {
    scratch.mkdirs()
    val text = StringBuilder()
    try {
        PDDocument.load(file, MemoryUsageSetting.setupMixed(64L * MB).setTempDir(scratch)).use { document ->
            val stripper = PDFTextStripper()
            stripper.sortByPosition = true
            for (page in 1..minOf(document.numberOfPages, MOST_PAGES)) {
                if (page > 1) text.append('\u000C')
                stripper.startPage = page
                stripper.endPage = page
                text.append(stripper.getText(document).replace('\u000C', ' '))
                if (text.length > MOST_CHARACTERS) break
            }
        }
    } catch (failure: InvalidPasswordException) {
        throw PartFailure("$name is locked with a password, so I can’t read it.", failure)
    } catch (failure: RuntimeException) {
        // A damaged file can fail anywhere inside the library.
        throw IOException(failure)
    }
    if (text.count(Char::isLetterOrDigit) < 20) throw PartFailure("$name has no text in it, only pictures of pages. Give me a picture of the page you need instead.")
    return paper(name, text.toString())
}
