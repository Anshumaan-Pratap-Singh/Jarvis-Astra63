package dev.jarvis.astra63.pc

import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PcCodeTest {
    /** As long as the real ones are. */
    private val code = "JARVIS-PC:" + "endpointa".repeat(18) + "." + "aB3_x-9".repeat(4)

    /** What a phone's camera makes of a screen: turned, seen from the side, not quite even in its light, and grainy. */
    private fun photo(turned: Double, aside: Double, wide: Int = 1_200, high: Int = 1_600): IntArray {
        val dots = Encoder.encode(code, ErrorCorrectionLevel.L, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")).matrix
        val random = Random(1)
        return IntArray(wide * high) { i ->
            val x = (i % wide - wide / 2) / 800.0
            val y = (i / wide - high / 2) / 800.0
            val deep = 1 + aside * x
            val across = ((x * cos(turned) + y * sin(turned)) / deep + 0.5) * (dots.width + 8) - 4
            val down = ((y * cos(turned) - x * sin(turned)) / deep + 0.5) * (dots.height + 8) - 4
            val dark = across >= 0 && down >= 0 && across < dots.width && down < dots.height && dots.get(across.toInt(), down.toInt()).toInt() == 1
            val plate = across > -4 && down > -4 && across < dots.width + 4 && down < dots.height + 4
            val light = ((if (dark || !plate) 38 else 205) + 30 * x + random.nextInt(-14, 14)).toInt().coerceIn(0, 255)
            0xff shl 24 or (light shl 16) or (light shl 8) or light
        }
    }

    @Test fun `reads the code from a photo of the screen`() {
        for ((turned, aside) in listOf(0.0 to 0.0, 0.1 to 0.0, -0.2 to 0.12, 1.57 to 0.0, 0.05 to -0.2)) assertEquals("$turned $aside", code, codeIn(photo(turned, aside), 1_200, 1_600))
    }

    @Test fun `finds nothing where there is nothing`() = assertNull(codeIn(IntArray(300 * 300) { -it }, 300, 300))
}
