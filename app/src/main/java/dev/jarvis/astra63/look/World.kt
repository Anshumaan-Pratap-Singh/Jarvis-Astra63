package dev.jarvis.astra63.look

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.jarvis.astra63.visual.watch
import kotlin.coroutines.resume

// There is one room, and he never leaves it. The places of the app are only where the owner stands in it.

/** The character that lives behind everything, or null where he can't be drawn, as in tests. */
internal val LocalStage = staticCompositionLocalOf<FaceStage?> { null }

/** This place is the one that the owner is in or on the way to, and not one that is on its way out. */
internal val LocalHere = staticCompositionLocalOf { true }

/**
 * The room with the character in it, and the place that the owner is in before them.
 *
 * @param room What it looks like in this place.
 * @param watches He follows a finger with his eyes, wherever it is.
 */
@Composable
internal fun World(stage: FaceStage?, room: Room, watches: Boolean, content: @Composable () -> Unit) {
    val who = Look.who
    val density = LocalDensity.current.density
    val watching by rememberUpdatedState(watches)
    BoxWithConstraints(
        Modifier.fillMaxSize().then(
            if (stage == null) Modifier else Modifier.pointerInput(stage) {
                awaitPointerEventScope {
                    while (true) {
                        val finger = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull() ?: continue
                        if (watching) stage.watch(finger.position.x / density, finger.position.y / density, finger.pressed)
                    }
                }
            },
        ),
    ) {
        Sky(room, Modifier.matchParentSize())
        if (stage != null) {
            val still = Look.still
            LaunchedEffect(stage, who, room) { stage.show(who, room) }
            LaunchedEffect(stage, still) { stage.still(still) }
            LifecycleStartEffect(stage) {
                stage.resume()
                onStopOrDispose { stage.pause() }
            }
            AndroidView({ stage.view() }, Modifier.fillMaxSize().clearAndSetSemantics {})
        }
        CompositionLocalProvider(LocalStage provides stage, LocalRoomWidth provides maxWidth.value, content = content)
    }
}

/**
 * Keeps a place free for him and tells him where it is, so that he goes there.
 *
 * @param reach How far he may reach from the middle of a place this wide and this high, in dp.
 */
@Composable
internal fun HisPlace(modifier: Modifier, reach: (wide: Float, high: Float) -> Float = { wide, high -> minOf(wide, high) / 2 }) {
    val stage = LocalStage.current
    val here = LocalHere.current
    val density = LocalDensity.current.density
    val room = LocalRoomWidth.current
    Spacer(
        modifier.testTag(HIS_PLACE).onGloballyPositioned {
            if (stage == null || !here) return@onGloballyPositioned
            val at = it.positionInRoot()
            val wide = it.size.width / density
            val high = it.size.height / density
            val top = at.y / density
            stage.area(top + high / 2, reach(wide, high), top + high + FADES, at.x / density + wide / 2 - (room ?: wide) / 2)
        },
    )
}

/** What tests call the place that he has. */
internal const val HIS_PLACE = "his place"

/** How wide the whole screen is, in dp. */
internal val LocalRoomWidth = staticCompositionLocalOf<Float?> { null }

/**
 * What he does while the owner is in this place.
 *
 * @param aside He is small or half hidden, so he needn't hurry.
 * @param rests Something else moves here and needs what the phone can do, so he holds still.
 */
@Composable
internal fun HisPart(pose: String, mood: Mood, aside: Boolean, rests: Boolean = false) {
    val stage = LocalStage.current ?: return
    if (!LocalHere.current) return
    LaunchedEffect(stage, pose) { stage.pose(pose) }
    LaunchedEffect(stage, mood) { stage.mood(mood) }
    LaunchedEffect(stage, aside, rests) { stage.aside(aside, rests) }
}

/** The room on its own. Where he is, the graphics chip draws the same one behind him. */
@Composable
private fun Sky(room: Room, modifier: Modifier) = Spacer(modifier.drawBehind { sky(room) })

private fun DrawScope.sky(room: Room) {
    drawRect(Brush.linearGradient(room.ways, Offset(size.width * 0.25f, 0f), Offset(size.width * 0.75f, size.height)))
    // An oval of light, which a gradient can only do as a circle that is drawn squashed.
    scale(1f, 0.6f * size.height / (0.9f * size.width), Offset(size.width * 0.34f, size.height * 0.22f)) {
        val r = size.width * 0.9f
        val middle = Offset(size.width * 0.34f, size.height * 0.22f)
        drawCircle(Brush.radialGradient(0f to room.near, 0.75f to room.near.copy(alpha = 0f), center = middle, radius = r), r, middle)
    }
    scale(1f, 0.38f * size.height / (0.8f * size.width), Offset(size.width / 2, size.height * 0.97f)) {
        val r = size.width * 0.4f
        val middle = Offset(size.width / 2, size.height * 0.97f)
        drawCircle(Brush.radialGradient(listOf(room.glow.copy(alpha = 0.34f), Color.Transparent), middle, r), r, middle)
    }
}

/** His hair and halo end a little below his place. */
private const val FADES = 14
