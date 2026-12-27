package dev.jarvis.astra63.memory

import android.graphics.Bitmap
import android.graphics.ImageDecoder
import dev.jarvis.astra63.core.DownloadProgress
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.notes.LetterFiles
import dev.jarvis.astra63.core.notes.LetterModels
import dev.jarvis.astra63.core.notes.LetterReader
import dev.jarvis.astra63.core.notes.Numbers
import dev.jarvis.astra63.core.notes.Pixels
import dev.jarvis.astra63.hearing.OnnxModel
import dev.jarvis.astra63.hearing.floats
import dev.jarvis.astra63.hearing.tensor
import ai.onnxruntime.OnnxTensor
import java.io.IOException
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Reads the words in pictures with two small models. They are only in memory while they read. */
internal class PictureWords(val models: LetterModels) {
    private val lock = Mutex()

    val ready get() = models.installed() != null

    /** Downloads the models. [fetched] tells how much is here, from 0 to 1. */
    suspend fun fetch(fetched: (Float) -> Unit) {
        models.download { progress -> if (progress is DownloadProgress.Transferring) fetched(progress.bytes.toFloat() / LetterModels.totalBytes) }
    }

    /** The words in the picture that [from] gives, "" when there are none, or null when the models aren't here. */
    suspend fun read(from: ImageDecoder.Source): String? {
        val files = models.installed() ?: return null
        return withContext(Dispatchers.Default) { read(files, sequenceOf(decoded(from))) }
    }

    /** The same for drawn pages, such as those of a scanned PDF. Each is let go once it is read. */
    suspend fun read(pages: Sequence<Bitmap>): String? {
        val files = models.installed() ?: return null
        return withContext(Dispatchers.Default) { read(files, pages) }
    }

    private suspend fun read(files: LetterFiles, pages: Sequence<Bitmap>): String = lock.withLock {
        val scope = currentCoroutineContext()
        try {
            OnnxModel(files.finder, THREADS).use { finder ->
                OnnxModel(files.reader, THREADS).use { reader ->
                    val letters = LetterReader(finder.numbers(), reader.numbers(), files.letters.readLines())
                    pages.takeWhile { scope.isActive }.joinToString("\n\n") { page ->
                        val dots = IntArray(page.width * page.height).also { page.getPixels(it, 0, page.width, 0, 0, page.width, page.height) }
                        val picture = Pixels(page.width, page.height, dots)
                        page.recycle()
                        letters.read(picture) { scope.isActive }
                    }.trim()
                }
            }
        } catch (failure: ai.onnxruntime.OrtException) {
            throw PartFailure("I couldn’t read the words in that picture.", failure)
        } catch (failure: OutOfMemoryError) {
            throw PartFailure("That picture is too large for me to read.", failure)
        }
    }

    private fun decoded(from: ImageDecoder.Source): Bitmap = try {
        // Turns a photo the right way up, too.
        ImageDecoder.decodeBitmap(from) { decoder, info, _ ->
            val scale = LONGEST_SIDE.toFloat() / max(info.size.width, info.size.height)
            if (scale < 1) decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }.let { if (it.config == Bitmap.Config.ARGB_8888) it else it.copy(Bitmap.Config.ARGB_8888, false) }
    } catch (failure: IOException) {
        throw PartFailure("I couldn’t open that picture.", failure)
    }

    /** Each of them has one input and one output. */
    private fun OnnxModel.numbers() = Numbers { values, shape ->
        tensor(values, *shape).use { given -> run(mapOf(takes.single() to given)) { found -> (found.get(0) as OnnxTensor).let { it.floats() to it.info.shape } } }
    }

    private companion object {
        /** Small print on a whole page is still sharp at this size. */
        const val LONGEST_SIDE = 2_400
        const val THREADS = 4
    }
}
