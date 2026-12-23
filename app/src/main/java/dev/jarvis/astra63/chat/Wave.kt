package dev.jarvis.astra63.chat

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.look.Look
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/** What the microphone or the voice has been doing in the last seconds. The newest is at the right side. */
@Composable
internal fun Wave(loudness: () -> Float, colour: Color, modifier: Modifier = Modifier) {
    val read by rememberUpdatedState(loudness)
    val past = remember { FloatArray(MOST) }
    var step by remember { mutableIntStateOf(0) }
    val still = Look.still
    LaunchedEffect(still) {
        while (!still) {
            past[step % MOST] = read()
            step++
            // About 20 steps a second are enough for the eye, and cost the graphics chip next to nothing.
            delay(PACE_MS)
            withFrameNanos {}
        }
    }
    Spacer(
        // Its own layer, so that nothing around it is drawn again with it.
        modifier.graphicsLayer().drawBehind {
            val wide = 3.dp.toPx()
            val apart = wide + 2.dp.toPx()
            val bars = (size.width / apart).toInt().coerceAtMost(MOST - 1)
            val now = step
            for (i in 0 until bars) {
                val level = if (now - 1 - i < 0) 0f else past[(now - 1 - i) % MOST]
                val high = (sqrt(level.coerceIn(0f, 1f)) * size.height).coerceAtLeast(wide)
                drawRect(colour, Offset(size.width - i * apart - wide, (size.height - high) / 2), Size(wide, high))
            }
        },
    )
}

private const val MOST = 160
private const val PACE_MS = 45L
