package dev.jarvis.astra63.memory

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.notes.PageWord
import dev.jarvis.astra63.core.notes.Spot
import java.io.File
import java.io.IOException
import java.io.StringWriter
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** The pages of something that can be looked at and marked. They are counted from 0. */
internal interface Leaves : AutoCloseable {
    val count: Int
    suspend fun picture(page: Int, width: Int): Bitmap

    /** Empty for a page that is only a picture. */
    suspend fun words(page: Int): List<PageWord>

    /** Reads what is in a box on a page that is only a picture. Null when what that needs isn't here and [fetch] is false. */
    suspend fun read(page: Int, box: Spot, fetch: Boolean, fetched: (Float) -> Unit = {}): String?
}

/** The pages of a PDF. Throws [PartFailure] when it can't be opened. */
internal class PdfPages(private val context: Context, private val file: File, private val reader: PictureWords) : Leaves {
    // The renderer opens one page at a time, and neither library may be used by two threads.
    private val lock = Mutex()
    private val renderer = try {
        PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
    } catch (failure: IOException) {
        throw PartFailure("I couldn’t open that PDF.", failure)
    } catch (failure: SecurityException) {
        throw PartFailure("That PDF is locked with a password, so I can’t show it.", failure)
    }
    private var document: PDDocument? = null
    private var closed = false
    override val count = renderer.pageCount

    override suspend fun picture(page: Int, width: Int): Bitmap = use { draw(page, Spot(0f, 0f, 1f, 1f), width) }

    /** [part] of a page, so that it is [width] dots wide. */
    private fun draw(page: Int, part: Spot, width: Int): Bitmap = renderer.openPage(page).use { open ->
        val scale = width / (open.width * part.width)
        val high = (open.height * part.height * scale).roundToInt().coerceIn(1, MOST_DOTS / width)
        val bitmap = Bitmap.createBitmap(width, high, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        open.render(bitmap, null, Matrix().apply { setScale(scale, scale); postTranslate(-part.left * open.width * scale, -part.top * open.height * scale) }, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
    }

    override suspend fun words(page: Int): List<PageWord> = use {
        val open = document ?: run {
            PDFBoxResourceLoader.init(context.applicationContext)
            PDDocument.load(file, MemoryUsageSetting.setupMixed(16L shl 20).setTempDir(context.cacheDir)).also { document = it }
        }
        val sheet = open.getPage(page)
        val lies = sheet.rotation % 180 != 0
        val box = sheet.cropBox
        Words(if (lies) box.height else box.width, if (lies) box.width else box.height).apply {
            sortByPosition = true
            startPage = page + 1
            endPage = page + 1
            writeText(open, StringWriter())
        }.found
    }

    override suspend fun read(page: Int, box: Spot, fetch: Boolean, fetched: (Float) -> Unit): String? {
        if (!reader.ready) if (fetch) reader.fetch(fetched) else return null
        val part = use { draw(page, box, (READ_WIDTH * box.width).roundToInt().coerceAtLeast(320)) }
        return reader.read(sequenceOf(part))
    }

    private suspend fun <T> use(work: () -> T): T = withContext(Dispatchers.IO) {
        lock.withLock {
            if (closed) throw PartFailure("That PDF is closed.")
            try {
                work()
            } catch (failure: PartFailure) {
                throw failure
            } catch (failure: IOException) {
                throw PartFailure("I couldn’t read that page.", failure)
            } catch (failure: RuntimeException) {
                // A damaged file can fail anywhere inside the libraries.
                throw PartFailure("I couldn’t read that page.", failure)
            } catch (failure: OutOfMemoryError) {
                throw PartFailure("That page is too large to show.", failure)
            }
        }
    }

    /** Waits for a page that is still being drawn. */
    override fun close() = runBlocking {
        lock.withLock {
            if (closed) return@withLock
            closed = true
            renderer.close()
            document?.close()
        }
    }

    /** Collects every word with its place. */
    private class Words(private val width: Float, private val height: Float) : PDFTextStripper() {
        val found = ArrayList<PageWord>()

        override fun writeString(text: String, positions: List<TextPosition>) {
            val word = StringBuilder()
            var spot: Spot? = null
            fun end() {
                spot?.let { if (word.isNotBlank()) found += PageWord(word.toString(), it) }
                word.setLength(0)
                spot = null
            }
            for (letter in positions) {
                val shown = letter.unicode.orEmpty()
                if (shown.isBlank()) {
                    end()
                    continue
                }
                // The place of a letter is the line that it stands on.
                val high = letter.heightDir.coerceAtLeast(1f)
                val here = Spot(letter.xDirAdj / width, (letter.yDirAdj - high * 1.25f) / height, (letter.xDirAdj + letter.widthDirAdj) / width, (letter.yDirAdj + high * 0.35f) / height)
                spot = spot?.let { Spot(minOf(it.left, here.left), minOf(it.top, here.top), maxOf(it.right, here.right), maxOf(it.bottom, here.bottom)) } ?: here
                word.append(shown)
            }
            end()
        }
    }

    private companion object {
        const val MOST_DOTS = 24_000_000
        const val READ_WIDTH = 2_000
    }
}
