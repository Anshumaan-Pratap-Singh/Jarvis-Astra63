package dev.jarvis.astra63.chat

import android.widget.Button
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.look.HisPart
import dev.jarvis.astra63.look.HisPlace
import dev.jarvis.astra63.look.Living
import dev.jarvis.astra63.look.LivingPicture
import dev.jarvis.astra63.look.LocalArrival
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Mood
import dev.jarvis.astra63.look.mix
import dev.jarvis.astra63.look.rememberGlass
import dev.jarvis.astra63.look.rememberLife
import dev.jarvis.astra63.look.smooth
import dev.jarvis.astra63.look.travels
import kotlin.math.sin

/** What the owner can do in the menu. */
internal class MenuCalls(
    val back: () -> Unit = {},
    val open: (Living) -> Unit = {},
    val talk: () -> Unit = {},
    val write: () -> Unit = {},
)

/** How the name of a place is called on the way to it. */
internal val Living.key get() = name

/**
 * Everywhere else in the app: seven living pictures on a sheet of glass, which runs up out of the drop at the bottom. He
 * stays above it, and the word that is touched goes along and becomes the name of the place that it leads to.
 *
 * @param stands How it stands in some of these places, which a screen reader says.
 */
@Composable
internal fun MenuScreen(stands: Map<Living, String>, calls: MenuCalls) {
    HisPart("idle", Mood.Idle, aside = true)
    val time = rememberLife()
    BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        val wide = maxWidth > maxHeight * 1.2f && maxHeight < 520.dp
        val his = maxHeight * 0.35f
        val sheet: @Composable (Modifier) -> Unit = { Sheet(stands, time, calls, it) }
        val row: @Composable () -> Unit = {
            TalkRow({ Drop("Talk", calls.talk) }, "Write" to calls.write, "Close" to calls.back)
        }
        if (wide) Row(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                HisPlace(Modifier.fillMaxWidth().weight(1f)) { wide, high -> minOf(wide * 0.45f, high / 2.3f) }
                row()
            }
            sheet(Modifier.weight(1.7f).fillMaxHeight().padding(vertical = 8.dp))
        } else Column(Modifier.widthIn(max = 640.dp).fillMaxSize().align(Alignment.TopCenter)) {
            HisPlace(Modifier.fillMaxWidth().height(if (LocalDensity.current.fontScale > 1.45f) his * 0.6f else his).padding(top = 4.dp)) { wide, high -> minOf(wide * 0.45f, high / 2.3f) }
            sheet(Modifier.weight(1f).fillMaxWidth())
            row()
        }
    }
}

@Composable
private fun Sheet(stands: Map<Living, String>, time: FloatState, calls: MenuCalls, modifier: Modifier) {
    val glass = rememberGlass()
    val arrival = LocalArrival.current
    val still = Look.still
    val palette = Look.palette
    BoxWithConstraints(
        modifier.padding(horizontal = 10.dp).drawBehind {
            // Out of the drop, wide first and then up.
            val o = if (still) 1f else arrival.floatValue
            val half = mix(46.dp.toPx(), size.width / 2, smooth(0f, 0.55f, o))
            val top = mix(size.height + 40.dp.toPx(), 0f, smooth(0.12f, 1f, o))
            val bottom = mix(size.height + 100.dp.toPx(), size.height, smooth(0f, 0.7f, o))
            val round = 34.dp.toPx()
            glass?.run { sheet(center.x - half, top, center.x + half, bottom, round, smooth(0f, 0.12f, o)) }
            // A soft light that wanders over the glass.
            val at = 1.5f * sin(time.floatValue * 0.17f) - 0.15f
            val from = Offset(size.width * (0.5f + at * 0.5f - 0.4f), 0f)
            drawRoundRect(
                Brush.linearGradient(listOf(Color.Transparent, palette.main.copy(alpha = 0.11f), Color.Transparent), from, from + Offset(size.width * 0.8f, size.height * 0.35f)),
                Offset(center.x - half, top), Size(half * 2, bottom - top), CornerRadius(round), alpha = smooth(0.4f, 1f, o),
            )
        },
    ) {
        val all = Living.entries
        val each: @Composable (Int, Dp, Modifier) -> Unit = { i, r, place -> Way(all[i], stands[all[i]], i, r, time, calls.open, place) }
        val tall = maxHeight - 28.dp
        val across = maxWidth - 40.dp
        if (LocalDensity.current.fontScale > 1.45f || tall < 250.dp && maxWidth < 420.dp) {
            // Large words need the room of half the sheet each.
            Column(Modifier.fillMaxSize().padding(vertical = 14.dp, horizontal = 10.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                for (row in all.indices.chunked(2)) Row(Modifier.fillMaxWidth()) {
                    for (i in row) each(i, 38.dp, Modifier.weight(1f))
                    if (row.size < 2) Spacer(Modifier.weight(1f))
                }
            }
        } else Column(Modifier.fillMaxSize().padding(vertical = 14.dp, horizontal = 10.dp)) {
            Row(Modifier.weight(0.535f)) { for (i in 0..2) each(i, minOf(64.dp, across / 3 * 0.48f, tall * 0.535f * 0.33f), Modifier.weight(1f).fillMaxHeight()) }
            Row(Modifier.weight(0.465f)) { for (i in 3..6) each(i, minOf(48.dp, across / 4 * 0.48f, tall * 0.465f * 0.31f), Modifier.weight(1f).fillMaxHeight()) }
        }
    }
}

/** One of the pictures, with its name below it. */
@Composable
private fun Way(where: Living, stands: String?, order: Int, r: Dp, time: FloatState, open: (Living) -> Unit, modifier: Modifier) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val near by animateFloatAsState(if (pressed || focused) 1f else 0f, if (Look.still) snap() else Look.settle(), label = "near")
    val arrival = LocalArrival.current
    val still = Look.still
    val glow = lerp(Look.palette.main, Look.palette.second, 0.35f)
    Column(
        modifier.clickable(touch, null, role = Role.Button) { open(where) }.semantics(mergeDescendants = true) { contentDescription = listOfNotNull(where.name, stands).joinToString(", ") }
            .graphicsLayer {
                val late = if (still) arrival.floatValue else smooth(0.42f + order * 0.035f, 0.80f + order * 0.03f, arrival.floatValue)
                alpha = late
                if (!still) translationY = (1 - late) * 26.dp.toPx()
            }.drawBehind {
                if (near > 0f) (size.minDimension * 0.75f).let { drawCircle(Brush.radialGradient(listOf(glow.copy(alpha = 0.42f * near), Color.Transparent), center, it), it) }
            }.padding(vertical = 6.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        LivingPicture(where, time, Modifier.size(r * 2).graphicsLayer { (1 + 0.13f * near).let { scaleX = it; scaleY = it } })
        Text(where.name, Modifier.padding(top = 8.dp).travels(where.key), Look.line, style = MaterialTheme.typography.titleSmall, maxLines = 1, softWrap = false)
    }
}
