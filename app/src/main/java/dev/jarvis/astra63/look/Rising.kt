package dev.jarvis.astra63.look

import android.widget.Button
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** What lies behind plates that have risen: it steps back, and a screen reader stays away from it. */
@Composable
internal fun Behind(covered: Boolean, content: @Composable BoxScope.() -> Unit) =
    Box(if (covered) Modifier.fillMaxSize().clearAndSetSemantics {} else Modifier.fillMaxSize(), content = content)

/**
 * Plates that come up from the bottom of the screen, where the thumb is, one after the other. A pull down, a touch
 * anywhere else or going back puts them away. They follow the finger all the time, also while they are still coming.
 *
 * @param title What a screen reader calls them.
 */
@Composable
internal fun BoxScope.Rising(open: Boolean, title: String, close: () -> Unit, content: @Composable () -> Unit) {
    val shown = remember { Animatable(0f) }
    val pull = remember { Pull() }
    var there by remember { mutableStateOf(open) }
    if (open) there = true
    val still = Look.still
    LaunchedEffect(open) {
        if (open) {
            launch { pull.back(0f) }
            shown.animateTo(1f, tween(if (still) 1 else RISE_MS))
        } else {
            shown.animateTo(0f, tween(if (still) 1 else (FALL_MS * shown.value).roundToInt().coerceAtLeast(1)))
            pull.by = 0f
            there = false
        }
    }
    if (!there) return

    val scope = rememberCoroutineScope()
    val leave by rememberUpdatedState(close)
    PredictiveBackHandler(open) { gesture ->
        try {
            gesture.collect { pull.by = it.progress * pull.tall * 0.3f }
            leave()
        } catch (cancelled: CancellationException) {
            scope.launch { pull.back(0f) }
            throw cancelled
        }
    }
    val shade = Look.shade
    Spacer(
        Modifier.matchParentSize().graphicsLayer { alpha = shown.value * (1 - 0.6f * (pull.by / pull.tall).coerceIn(0f, 1f)) }.background(shade.copy(alpha = 0.62f))
            .clickable(remember { MutableInteractionSource() }, null, enabled = open, onClickLabel = "Close", role = Role.Button, onClick = close).clearAndSetSemantics {},
    )
    pull.leave = { leave() }
    BoxWithConstraints(Modifier.matchParentSize().windowInsetsPadding(WindowInsets.safeDrawing), Alignment.BottomCenter) {
        val most: Dp = maxHeight * 0.86f
        Box(
            Modifier.widthIn(max = 620.dp).fillMaxWidth().padding(Look.rim).heightIn(max = most).graphicsLayer { translationY = pull.by }
                .semantics { paneTitle = title; isTraversalGroup = true }.nestedScroll(pull).verticalScroll(rememberScrollState()),
        ) { Stack({ shown.value }, { pull.tall = it }, content) }
    }
}

/** How far a finger has pulled the plates down. Pulling up brings them back before anything on them scrolls. */
private class Pull : NestedScrollConnection {
    var by by mutableFloatStateOf(0f)

    /** How tall the plates are together. */
    var tall = 1f
    var leave = {}

    suspend fun back(speed: Float) = animate(by, 0f, speed, Look.settle()) { now, _ -> by = now }

    private fun move(way: Float): Offset {
        val before = by
        by = (before + way).coerceAtLeast(0f)
        return Offset(0f, by - before)
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource) = if (available.y < 0 && by > 0) move(available.y) else Offset.Zero

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource) =
        if (available.y > 0 && source == NestedScrollSource.UserInput) move(available.y) else Offset.Zero

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (by <= 0f) return Velocity.Zero
        if (available.y > FLUNG * tall || by > tall * 0.35f && available.y >= 0) leave() else back(available.y)
        return available
    }
}

/** Puts its plates below each other. Until they have arrived they are still below the screen, the lowest nearest to its place. */
@Composable
private fun Stack(shown: () -> Float, height: (Float) -> Unit, content: @Composable () -> Unit) = Layout(content, Modifier.fillMaxWidth()) { plates, limits ->
    val gap = Look.gap.roundToPx()
    val placed = plates.map { it.measure(limits.copy(minHeight = 0)) }
    val tall = placed.sumOf { it.height } + gap * (placed.size - 1).coerceAtLeast(0)
    height(tall.toFloat().coerceAtLeast(1f))
    layout(limits.maxWidth, tall) {
        var y = 0
        placed.forEachIndexed { i, plate ->
            val here = y
            plate.placeWithLayer(0, y) {
                val away = 1 - turn(shown(), i)
                translationY = away * (tall - here + 60.dp.toPx())
            }
            y += plate.height + gap
        }
    }
}

/** Asks before something that can't be undone. */
@Composable
internal fun BoxScope.Ask(open: Boolean, question: String, text: String, yes: String, close: () -> Unit, then: () -> Unit) = Rising(open, question, close) {
    ReadingPlate(stuff = Stuff.Solid) {
        Text(question, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        Quiet(text)
    }
    Plates {
        Plate("Keep", close, tall = High)
        Plate(yes, { close(); then() }, stuff = Stuff.Live, tall = High)
    }
}

private const val RISE_MS = 560
private const val FALL_MS = 260

/** Heights a second at which letting go counts as putting them away. */
private const val FLUNG = 1.6f
