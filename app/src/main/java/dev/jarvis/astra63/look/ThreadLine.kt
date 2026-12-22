package dev.jarvis.astra63.look

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min
import kotlinx.coroutines.delay

/** Where the line may move, in pixels from the top of its canvas. The layout writes it, and the line follows. */
@Stable
internal class LineSpace {
    var top by mutableFloatStateOf(0f)
    var bottom by mutableFloatStateOf(0f)
}

/**
 * The one line that shows what Jarvis is doing.
 *
 * Only drawing happens for each frame: the clock writes the shape into arrays that are used again, and nothing is
 * composed or laid out. The clock stops when nothing moves, and Compose pauses it while the app is hidden.
 *
 * @param level Loudness from 0 to 1, read for every frame.
 * @param calm Leaves more of the graphics chip to the language model, by drawing about 30 times a second.
 * @param slide How far the page it belongs to was pushed down, in pixels. At the bottom the line lies flat.
 * @param trace The curve it turns into for [LineMode.Picture], in dp.
 * @param emerges It begins inside the screen, so its start fades in from the ground instead of being cut off.
 */
@Composable
internal fun ThreadLine(
    mode: LineMode,
    space: LineSpace,
    modifier: Modifier = Modifier,
    level: () -> Float = { 0f },
    calm: Boolean = false,
    slide: () -> Float = { 0f },
    trace: FloatArray? = null,
    emerges: Boolean = false,
) {
    val still = Look.still
    val colour = Look.line
    val ground = Look.ground
    val density = LocalDensity.current.density
    val pen = remember { Pen() }
    var width by remember { mutableIntStateOf(0) }
    // Goes up once a frame. Only drawing reads it.
    val frame = remember { mutableIntStateOf(0) }
    val loudness by rememberUpdatedState(level)

    LaunchedEffect(mode, trace, still, calm, width, space.top, space.bottom, density) {
        if (width == 0 || space.bottom <= 0f) return@LaunchedEffect
        val wide = width / density
        val top = space.top / density
        // Long words can leave it no room. It still has to finish turning into the picture, or it stays there as a stray curve.
        val bottom = max(space.top, space.bottom) / density
        if (still) {
            // No travel: the old shape fades out and the new one fades in.
            val swap = pen.shown != null && pen.shown != mode
            while (swap && pen.veil > 0f) {
                val from = withFrameNanos { it }
                pen.veil = max(0f, pen.veil - withFrameNanos { it - from } / 90e6f)
                frame.intValue++
            }
            pen.motion.settle(mode, 0.6f, wide, top, bottom, trace)
            pen.shown = mode
            frame.intValue++
            while (pen.veil < 1f) {
                val from = withFrameNanos { it }
                pen.veil = min(1f, pen.veil + withFrameNanos { it - from } / 150e6f)
                frame.intValue++
            }
            return@LaunchedEffect
        }
        pen.veil = 1f
        val pause = if (calm || mode == LineMode.Idle || mode == LineMode.Loading) 26L else 9L
        var last = 0L
        while (true) {
            val moving = withFrameNanos { now ->
                val ms = if (last == 0L) 16f else (now - last) / 1e6f
                last = now
                pen.shown = mode
                pen.motion.step(ms, mode, loudness(), wide, top, bottom, trace).also { frame.intValue++ }
            }
            if (!moving) break
            delay(pause)
        }
    }

    Spacer(
        // A layer of its own, so that a new frame draws nothing but the line again.
        modifier.onSizeChanged { width = it.width }.graphicsLayer {}.drawWithCache {
            val from = Brush.horizontalGradient(listOf(ground, ground.copy(alpha = 0f)), 0f, 72.dp.toPx())
            onDrawBehind {
                if (frame.intValue > 0) pen.draw(this, slide(), space.bottom, colour)
                if (emerges && mode != LineMode.Picture) {
                    drawRect(from, Offset(-40.dp.toPx(), space.top), Size(112.dp.toPx(), space.bottom - space.top))
                }
            }
        }
    )
}

private class Pen {
    val motion = LineMotion()
    var shown: LineMode? = null
    var veil = 1f
    private val path = Path()
    private val paint = Paint().apply {
        style = PaintingStyle.Stroke
        strokeCap = StrokeCap.Round
        strokeJoin = StrokeJoin.Round
    }

    fun draw(scope: DrawScope, slide: Float, bottom: Float, colour: Color) = with(scope) {
        val middle = motion.middle * density
        val floor = bottom - FLOOR * density
        // 1 where it belongs, and 0 once it rests at the bottom as a plain dividing line.
        val free = if (slide <= 0f || floor <= middle) 1f else ((floor - middle - slide) / (floor - middle)).coerceIn(0f, 1f)
        val y = if (free == 1f) middle else min(middle + slide, floor)
        val alpha = (motion.alpha * free + (1 - free)) * veil
        if (alpha <= 0f) return@with
        paint.color = colour
        paint.alpha = alpha
        paint.strokeWidth = (motion.weight * free + THIN * (1 - free)) * density
        path.rewind()
        for (i in 0 until LineMotion.COUNT) {
            val px = motion.x[i] * density
            val py = y + motion.y[i] * free * density
            if (i == 0 || (motion.broken && i == LineMotion.MIDDLE + 1)) path.moveTo(px, py) else path.lineTo(px, py)
        }
        drawIntoCanvas { it.drawPath(path, paint) }
    }

    private companion object {
        const val FLOOR = 6f
        const val THIN = 2.5f
    }
}
