package dev.jarvis.astra63.desktop

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import com.google.zxing.qrcode.encoder.Encoder

/** [text] for a phone's camera, dark on a light plate, because many cameras can't read it the other way round. */
@Composable
internal fun Qr(text: String, dark: Color, modifier: Modifier = Modifier) {
    val dots = remember(text) { Encoder.encode(text, ErrorCorrectionLevel.L, mapOf(EncodeHintType.CHARACTER_SET to "UTF-8")).matrix }
    Spacer(
        modifier.aspectRatio(1f).semantics { contentDescription = "Code to connect your phone" }.drawBehind {
            drawRoundRect(Color.White, cornerRadius = CornerRadius(size.width * 0.07f))
            // The standard wants four empty dots round it.
            val step = size.width / (dots.width + 8)
            for (y in 0 until dots.height) {
                var x = 0
                while (x < dots.width) {
                    val from = x
                    while (x < dots.width && dots.get(x, y).toInt() == 1) x++
                    // In one piece, and a hair larger, so that no light lines appear between them.
                    if (x > from) drawRect(dark, Offset((from + 4) * step, (y + 4) * step), Size((x - from) * step + 0.4f, step + 0.4f)) else x++
                }
            }
        },
    )
}
