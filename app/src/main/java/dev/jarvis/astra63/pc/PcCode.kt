package dev.jarvis.astra63.pc

import android.content.Context
import android.graphics.ImageDecoder
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.LuminanceSource
import com.google.zxing.MultiFormatReader
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.GlobalHistogramBinarizer
import com.google.zxing.common.HybridBinarizer
import dev.jarvis.astra63.chat.cameraFile
import dev.jarvis.astra63.core.PartFailure
import java.io.IOException
import kotlin.math.roundToInt

/** Reads the PC's code from the photo that the owner has just taken of it. Throws [PartFailure]. Call it away from the main thread. */
internal fun codeInPhoto(context: Context): String {
    try {
        val source = ImageDecoder.createSource(context.contentResolver, cameraFile(context))
        // Large enough for each square of the code when it fills a third of the photo. A blurred one is easier to read smaller.
        for (longest in listOf(1_600, 900, 2_600)) {
            val bitmap = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val scale = longest.toFloat() / maxOf(info.size.width, info.size.height)
                if (scale < 1) decoder.setTargetSize((info.size.width * scale).roundToInt().coerceAtLeast(1), (info.size.height * scale).roundToInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
            val pixels = IntArray(bitmap.width * bitmap.height)
            bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
            codeIn(pixels, bitmap.width, bitmap.height)?.let { return it }
            bitmap.recycle()
        }
    } catch (failure: IOException) {
        throw PartFailure("I couldn’t open that photo. Take it again.", failure)
    }
    throw PartFailure("I can’t find the code in that photo. Go closer, so that it fills most of the picture, and hold still.")
}

/** The text of the QR code in a picture, or null when there is none to be read. */
internal fun codeIn(pixels: IntArray, wide: Int, high: Int): String? {
    val light: LuminanceSource = RGBLuminanceSource(wide, high, pixels)
    val hints = mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE), DecodeHintType.TRY_HARDER to true)
    for (picture in listOf(HybridBinarizer(light), GlobalHistogramBinarizer(light))) {
        try {
            return MultiFormatReader().decode(BinaryBitmap(picture), hints).text
        } catch (_: ReaderException) {
            // Perhaps the other way finds it.
        }
    }
    return null
}
