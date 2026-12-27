package dev.jarvis.astra63.look

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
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
import dev.jarvis.astra63.chat.words
import dev.jarvis.astra63.look.figure.Nerves
import dev.jarvis.astra63.visual.watch
import kotlin.coroutines.resume
import kotlin.math.exp
import kotlin.math.pow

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
        val light = remember { Light() }
        Sky(room, light, covered = stage != null, { stage?.covers == true }, Modifier.matchParentSize())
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
        CompositionLocalProvider(LocalStage provides stage, LocalRoomWidth provides maxWidth.value, LocalLight provides light, content = content)
    }
}

/**
 * Keeps a place free for him and tells him where it is, so that he goes there.
 *
 * @param nerves What else of the tissue belongs here. Given in dp.
 * @param reach How far he may reach from the middle of a place this wide and this high, in dp.
 */
@Composable
internal fun HisPlace(modifier: Modifier, nerves: FaceStage.(left: Float, top: Float, wide: Float, high: Float) -> Unit = AROUND_HIM, reach: (wide: Float, high: Float) -> Float = { wide, high -> minOf(wide, high) / 2 }) {
    val stage = LocalStage.current
    val here = LocalHere.current
    val density = LocalDensity.current.density
    val room = LocalRoomWidth.current
    val light = LocalLight.current
    Spacer(
        modifier.testTag(HIS_PLACE).onGloballyPositioned {
            if (!here) return@onGloballyPositioned
            val at = it.positionInRoot()
            val wide = it.size.width / density
            val high = it.size.height / density
            val top = at.y / density
            if (high > 1f) light?.at = Light.Place(Offset(at.x + it.size.width / 2f, at.y + it.size.height / 2f), reach(wide, high) * density)
            stage ?: return@onGloballyPositioned
            stage.area(top + high / 2, reach(wide, high), top + high + FADES, at.x / density + wide / 2 - (room ?: wide) / 2)
            stage.nerves(at.x / density, top, wide, high)
        },
    )
}

/** At home the cells of the places are somewhere round him. The words begin where his place ends, and what is above it is the row of names. */
private val AROUND_HIM: FaceStage.(Float, Float, Float, Float) -> Unit = { _, top, _, high ->
    words(top - 4, top + high)
    cells(null)
}

/** What the cell of [where] tells the stage while the owner is in it, [x], [y] is its middle and [r] its size. All others are gone. */
internal fun FaceStage.only(where: Living, x: Float, y: Float, r: Float) =
    cells(FloatArray(Nerves.PLACES * 5).also { floatArrayOf(x, y, r, 0.6f, 1f).copyInto(it, where.ordinal * 5) }, 0.8f)

/** There is no room for him here, so he waits above the screen. */
@Composable
internal fun NoPlace() {
    val stage = LocalStage.current
    val here = LocalHere.current
    LaunchedEffect(stage, here) {
        if (stage == null || !here) return@LaunchedEffect
        stage.area(-AWAY * 2, AWAY, 0f)
        stage.words(-AWAY, 0f)
        stage.cells(FloatArray(Nerves.PLACES * 5), 0f)
    }
}

/** How large he is meanwhile, in dp. */
private const val AWAY = 60f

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

/** Where the light of the room is. */
@Stable
private class Light {
    var at by mutableStateOf<Place?>(null)

    /** Right behind him, and so far around him, in pixels. */
    data class Place(val middle: Offset, val reach: Float)
}

private val LocalLight = staticCompositionLocalOf<Light?> { null }

/** The room on its own. Once he is there, his own picture of it lies on top. See figures/sky.glsl. */
@Composable
private fun Sky(room: Room, light: Light, covered: Boolean, hidden: () -> Boolean, modifier: Modifier) {
    val colours = remember(room) { Array(STEPS) { room.at(it / (STEPS - 1f)) } }
    Spacer(
        modifier.drawBehind {
            // The graphics chip would paint all of this again under every update of the screen.
            if (hidden()) return@drawBehind
            if (!room.round) return@drawBehind drawRect(Brush.verticalGradient(colours.asList()))
            // What can't be seen needn't be drawn again whenever he moves.
            val at = if (covered) Snapshot.withoutReadObservation { light.at } else light.at
            val reach = at?.reach ?: (size.width * 0.45f)
            val middle = at?.middle ?: Offset(size.width / 2, size.height * 0.3f)
            // So far out, in reaches, nothing is left of the light.
            val stops = Array(STEPS) { i -> (i / (STEPS - 1f)).let { it to room.at(1 - exp(-(it * FAR).pow(2) * 0.62f)) } }
            drawRect(room.at(1f))
            scale(1f, 1 / 0.86f, middle) { drawCircle(Brush.radialGradient(*stops, center = middle, radius = reach * FAR), reach * FAR, middle) }
            for ((x, y, power) in listOf(Triple(0.75f, -0.95f, 0.16f), Triple(-0.95f, 0.25f, 0.07f))) {
                val from = middle + Offset(x * reach, y * reach)
                drawCircle(Brush.radialGradient(*Array(9) { i -> (i / 8f).let { it to room.glow.copy(alpha = power * exp(-(it * 2.2f).pow(2) * 0.85f)) } }, center = from, radius = reach * 2.2f), reach * 2.2f, from)
            }
        },
    )
}

private const val STEPS = 17
private const val FAR = 2.6f

/** What he sends out ends a little below his place. */
private const val FADES = 14
