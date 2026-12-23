package dev.jarvis.astra63.chat

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.look.Look
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/** A few fine lines that swing as loudly as the microphone or his voice is right now. In silence they lie still, and cost nothing. */
@Composable
internal fun Wave(loudness: () -> Float, colour: Color, modifier: Modifier = Modifier) {
    val read by rememberUpdatedState(loudness)
    val level = remember { mutableFloatStateOf(0f) }
    var time by remember { mutableFloatStateOf(0f) }
    val still = Look.still
    LaunchedEffect(still) {
        while (true) {
            val aim = sqrt(read().coerceIn(0f, 1f))
            val before = level.floatValue
            val now = before + (aim - before) * if (aim > before) 0.55f else 0.22f
            // What nobody can see isn't worth a new picture.
            if (abs(now - before) > 0.004f || now > 0.03f) {
                level.floatValue = now
                if (!still) time += PACE_MS / 1000f * (4 + 5 * now)
            }
            delay(PACE_MS)
            withFrameNanos {}
        }
    }
    val lines = remember { Array(LINES) { Path() } }
    Spacer(
        // Its own layer, so that nothing around it is drawn again with it.
        modifier.graphicsLayer().drawBehind {
            val middle = size.height / 2
            for ((i, line) in lines.withIndex()) {
                val share = 1 - i / LINES.toFloat()
                line.rewind()
                for (k in 0..POINTS) {
                    val x = k / POINTS.toFloat()
                    val rim = sin(x * PI.toFloat()).let { it * it }
                    val swing = sin(x * (9 + 2.6f * i) + time * (1 + 0.23f * i) + i) * (0.12f + level.floatValue) * share
                    val y = middle * (1 - swing * rim * 0.92f)
                    if (k == 0) line.moveTo(0f, y) else line.lineTo(x * size.width, y)
                }
                drawPath(line, colour, 0.35f + 0.65f * share, Stroke((0.9f + 0.9f * share).dp.toPx(), cap = StrokeCap.Round))
            }
        },
    )
}

private const val LINES = 4
private const val POINTS = 26

/** About 25 steps a second are enough for the eye, and cost the graphics chip next to nothing. */
private const val PACE_MS = 36L
