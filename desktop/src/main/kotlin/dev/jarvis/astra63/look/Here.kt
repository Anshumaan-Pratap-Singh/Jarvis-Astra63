package dev.jarvis.astra63.look

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

// What the shared files want from the phone's places, which a PC doesn't have.

/** This place is the one that the owner is in, and not one that is on its way out. */
internal val LocalHere = staticCompositionLocalOf { true }

/** Words begin a little further in than plates. */
internal fun Modifier.asWords() = padding(horizontal = Look.inset)

/** Words fade at an edge that they can move past. The room shows through. */
internal fun Modifier.edges(up: () -> Boolean, down: () -> Boolean) = graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
    drawContent()
    val long = 28.dp.toPx()
    if (up()) drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color.Black), 0f, long), size = Size(size.width, long), blendMode = BlendMode.DstIn)
    if (down()) {
        val top = size.height - long
        drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), top, size.height), Offset(0f, top), Size(size.width, long), blendMode = BlendMode.DstIn)
    }
}
