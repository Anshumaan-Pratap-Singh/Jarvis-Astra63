package dev.jarvis.astra63.look

import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult

// Words don't fade in. Each line comes up from behind an edge of its own, one after the other, and goes back down the same way.

/** How far the place around this has arrived, from 0 to 1. It is read while drawing, so nothing is composed again for it. */
internal val LocalArrival = staticCompositionLocalOf<FloatState> { mutableFloatStateOf(1f) }

/** The part of [whole] that belongs to the piece with this [order], eased. Later pieces start later, and all of them are there at 1. */
internal fun turn(whole: Float, order: Int): Float {
    val start = (order * APART).coerceAtMost(LATEST)
    return Look.easeOut.transform(((whole - start) / LONG).coerceIn(0f, 1f))
}

/**
 * Comes up from behind its own lower edge with the place that it is in.
 *
 * @param order Its turn among everything in that place.
 * @param lines The lines of its words, when there are several, so that each comes up by itself.
 */
@Composable
internal fun Modifier.rises(order: Int, lines: () -> TextLayoutResult? = { null }): Modifier {
    val arrival = LocalArrival.current
    val still = Look.still
    return drawWithContent { rising(arrival.floatValue, order, still, lines()) }
}

/** The same for words that come by themselves. */
internal fun Modifier.rises(progress: () -> Float, still: Boolean, lines: () -> TextLayoutResult? = { null }) =
    drawWithContent { rising(progress(), 0, still, lines()) }

private fun ContentDrawScope.rising(whole: Float, order: Int, still: Boolean, lines: TextLayoutResult?) {
    if (whole >= 1f) return drawContent()
    if (still) {
        drawContext.canvas.fading(size.width, size.height, whole) { drawContent() }
        return
    }
    val rows = lines?.lineCount ?: 1
    for (row in 0 until rows) {
        val top = lines?.getLineTop(row) ?: 0f
        val bottom = lines?.getLineBottom(row) ?: size.height
        val here = turn(whole, order + row)
        if (here <= 0f) continue
        // A little more than its height, so that the longest letters are gone too.
        clipRect(-size.width, top, size.width * 2, bottom) { translate(top = (1 - here) * (bottom - top) * 1.1f) { this@rising.drawContent() } }
    }
}

private inline fun Canvas.fading(wide: Float, high: Float, share: Float, draw: () -> Unit) {
    saveLayer(Rect(Offset.Zero, Offset(wide, high)), Paint().apply { alpha = share.coerceIn(0f, 1f) })
    draw()
    restore()
}

private const val APART = 0.055f
private const val LATEST = 0.45f
private const val LONG = 0.55f

/** Everything in it is there already, whatever happens around it. */
@Composable
internal fun arrived(): FloatState = remember { mutableFloatStateOf(1f) }
