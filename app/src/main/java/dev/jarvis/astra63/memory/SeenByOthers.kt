package dev.jarvis.astra63.memory

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.Log
import dev.jarvis.astra63.core.NoteFile
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.notes.Dot
import dev.jarvis.astra63.core.notes.Form
import dev.jarvis.astra63.core.notes.SKETCH_COLOURS
import dev.jarvis.astra63.core.notes.Sketch
import dev.jarvis.astra63.core.notes.SketchMark
import dev.jarvis.astra63.core.notes.lines
import dev.jarvis.astra63.core.notes.sketchFiles
import dev.jarvis.astra63.core.sharing.Picture
import dev.jarvis.astra63.core.sharing.Pictures
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * What the pictures, PDFs and sketches in the notes look like, for the AIs that the owner has let in. Pictures go smaller than
 * they are here, and without where and when they were taken. Of a PDF the first pages go, each as a picture.
 */
internal class SeenByOthers(private val context: Context, private val files: NoteFiles, private val reader: PictureWords) : Pictures {
    /** How many pages a PDF has, by its state, so that it isn't opened each time. */
    private val pages = HashMap<String, Int>()

    override suspend fun all(map: NoteMap): List<Picture> = withContext(Dispatchers.IO) {
        val wanted = map.notes.filter { it.file == NoteFile.PDF || it.file == NoteFile.PICTURE }.associate { it.id to it.file } + map.sketchFiles().associateWith { null }
        files.all().filter { it.nameWithoutExtension in wanted && it.extension != "part" }.distinctBy { it.nameWithoutExtension }.sortedBy { it.name }.mapNotNull { file ->
            val state = "$LOOKS ${file.length()} ${file.lastModified()}"
            val count = if (wanted[file.nameWithoutExtension] != NoteFile.PDF) 1 else pages.getOrPut("${file.name} $state") { count(file) }
            if (count == 0) null else Picture(file.nameWithoutExtension, state, count)
        }
    }

    private fun count(file: File) = try {
        PdfPages(context, file, reader).use { it.count.coerceAtMost(MOST_PAGES) }
    } catch (_: PartFailure) {
        0
    } catch (_: RuntimeException) {
        0
    }

    override suspend fun page(picture: Picture, number: Int): ByteArray? = withContext(Dispatchers.IO) {
        val file = files.of(picture.id) ?: return@withContext null
        try {
            val bitmap = when {
                file.extension == "sketch" -> Sketch.of(file.readText())?.let(::drawn)
                file.extension.equals("pdf", ignoreCase = true) -> PdfPages(context, file, reader).use { it.picture(number, PAGE_WIDTH) }
                else -> photo(file)
            } ?: return@withContext null
            jpeg(bitmap)
        } catch (failure: PartFailure) {
            lost(failure)
        } catch (failure: IOException) {
            lost(failure)
        } catch (failure: RuntimeException) {
            // A damaged file can fail anywhere.
            lost(failure)
        } catch (failure: OutOfMemoryError) {
            lost(failure)
        }
    }

    private fun lost(failure: Throwable): ByteArray? {
        Log.w("Sharing", "A picture couldn't be drawn: ${failure.javaClass.simpleName}")
        return null
    }

    /** JPEG knows nothing that can be seen through, so white lies behind it. */
    private fun jpeg(bitmap: Bitmap): ByteArray {
        val flat = Bitmap.createBitmap(bitmap.width, bitmap.height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        Canvas(flat).drawBitmap(bitmap, 0f, 0f, null)
        bitmap.recycle()
        return ByteArrayOutputStream().also { flat.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }.toByteArray().also { flat.recycle() }
    }

    /** The right way up, too. */
    private fun photo(file: File): Bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
        val scale = LONGEST_SIDE.toFloat() / max(info.size.width, info.size.height)
        if (scale < 1) decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
    }

    /** As on the pad, on white paper. */
    private fun drawn(sketch: Sketch): Bitmap {
        val wide = SKETCH_WIDTH.toFloat()
        val bitmap = Bitmap.createBitmap(SKETCH_WIDTH, (wide * sketch.tall).roundToInt().coerceIn(1, SKETCH_WIDTH * 3), Bitmap.Config.ARGB_8888).apply { eraseColor(Color.WHITE) }
        val canvas = Canvas(bitmap)
        for (mark in sketch.marks) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor(SKETCH_COLOURS[mark.colour])
                style = Paint.Style.STROKE
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            when (mark) {
                is SketchMark.Pen -> {
                    paint.strokeWidth = mark.thick * wide
                    if (mark.dots.size == 1) canvas.drawPoint(mark.dots[0].x * wide, mark.dots[0].y * wide, paint) else canvas.drawPath(line(mark.dots, wide), paint)
                }
                is SketchMark.Figure -> {
                    paint.strokeWidth = mark.thick * wide
                    val area = RectF(minOf(mark.from.x, mark.to.x) * wide, minOf(mark.from.y, mark.to.y) * wide, maxOf(mark.from.x, mark.to.x) * wide, maxOf(mark.from.y, mark.to.y) * wide)
                    when (mark.form) {
                        Form.Box -> canvas.drawRect(area, paint)
                        Form.Oval -> canvas.drawOval(area, paint)
                        Form.Line, Form.Arrow -> for ((from, to) in mark.lines()) canvas.drawLine(from.x * wide, from.y * wide, to.x * wide, to.y * wide, paint)
                    }
                }
                is SketchMark.Words -> {
                    paint.style = Paint.Style.FILL
                    paint.textSize = mark.size * wide
                    mark.text.lines().forEachIndexed { index, words -> canvas.drawText(words, mark.at.x * wide, (mark.at.y + mark.size * (index * 1.25f + 0.95f)) * wide, paint) }
                }
            }
        }
        return bitmap
    }

    /** Curves through the middles, as on the pad. */
    private fun line(dots: List<Dot>, wide: Float) = Path().apply {
        moveTo(dots[0].x * wide, dots[0].y * wide)
        for (index in 1 until dots.lastIndex) {
            val here = dots[index]
            val next = dots[index + 1]
            quadTo(here.x * wide, here.y * wide, (here.x + next.x) / 2 * wide, (here.y + next.y) / 2 * wide)
        }
        lineTo(dots.last().x * wide, dots.last().y * wide)
    }

    private companion object {
        /** Goes up when the same file is drawn in another way, so that the server gets it again. */
        const val LOOKS = 1
        const val MOST_PAGES = 40
        const val PAGE_WIDTH = 1_200

        /** What AIs look at. They make anything larger smaller. */
        const val LONGEST_SIDE = 1_568
        const val SKETCH_WIDTH = 1_200
        const val QUALITY = 80
    }
}
