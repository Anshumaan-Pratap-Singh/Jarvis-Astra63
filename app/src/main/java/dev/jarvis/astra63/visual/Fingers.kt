package dev.jarvis.astra63.visual

import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** What a finger that has just come down turns out to do. A second finger beside it makes a pinch, where that means something. */
internal enum class Finger { Tap, Drag, Scroll, Pinch }

/**
 * Waits to see whether a finger taps, moves sideways or scrolls the page. A finger that rests for [restMs] takes hold
 * as well. A finger that scrolls is left to the page.
 */
internal suspend fun AwaitPointerEventScope.watch(down: PointerInputChange, restMs: Long? = null, pinches: Boolean = false): Finger =
    if (restMs == null) decide(down, pinches) else withTimeoutOrNull(restMs) { decide(down, pinches) } ?: Finger.Drag

private suspend fun AwaitPointerEventScope.decide(down: PointerInputChange, pinches: Boolean): Finger {
    while (true) {
        val event = awaitPointerEvent()
        if (pinches && event.changes.count { it.pressed } > 1) return Finger.Pinch.also { event.changes.forEach { it.consume() } }
        val change = event.changes.firstOrNull { it.id == down.id }
        if (change == null || change.isConsumed) return Finger.Scroll
        val moved = change.position - down.position
        val finger = when {
            !change.pressed -> Finger.Tap
            moved.getDistance() <= viewConfiguration.touchSlop -> continue
            abs(moved.x) > abs(moved.y) -> Finger.Drag
            else -> return Finger.Scroll
        }
        change.consume()
        return finger
    }
}

/** Follows one finger until it lifts, wherever it goes, and keeps the page still meanwhile. */
internal suspend fun AwaitPointerEventScope.follow(down: PointerInputChange, move: (PointerInputChange) -> Unit) {
    currentEvent.changes.firstOrNull { it.id == down.id }?.let(move)
    while (true) {
        val event = awaitPointerEvent()
        val change = event.changes.firstOrNull { it.id == down.id }
        if (change != null && change.pressed) move(change)
        event.changes.forEach { it.consume() }
        if (change == null || !change.pressed) return
    }
}

/** Turns the picture with one finger and zooms with two, in any order, until every finger has gone. */
private suspend fun AwaitPointerEventScope.turn(scene: Scene) {
    var apart = 0f
    var held: PointerId? = null
    while (true) {
        val event = awaitPointerEvent()
        val fingers = event.changes.filter { it.pressed }
        event.changes.forEach { it.consume() }
        if (fingers.isEmpty()) return
        if (fingers.size > 1) {
            val now = (fingers[0].position - fingers[1].position).getDistance()
            if (apart > 0f && now > 0f) scene.zoom(now / apart)
            apart = now
            held = null
            continue
        }
        val x = fingers[0].position.x / density
        val y = fingers[0].position.y / density
        // The finger that stays after a pinch goes on from where it is, so that nothing jumps.
        if (apart > 0f && held != fingers[0].id) scene.take(scene.touch(x, y, true), x, y)
        apart = 0f
        held = fingers[0].id
        scene.take(scene.touch(x, y, false), x, y)
    }
}

/**
 * Lets a finger change the picture where the picture reacts. A handle is taken at once. Anywhere else, such as on a
 * graph, a quick stroke up or down still scrolls the page.
 */
internal fun Modifier.fingers(scene: Scene, haptics: HapticFeedback, scope: CoroutineScope): Modifier = pointerInput(scene, haptics) {
    awaitEachGesture {
        val down = awaitFirstDown()
        var x = down.position.x / density
        var y = down.position.y / density
        val changes = scene.touch(x, y, true)
        if (changes.isEmpty()) return@awaitEachGesture
        val finger = if (scene.handleNear(x, y)) Finger.Drag else watch(down, REST_MS, scene.turns)
        if (finger == Finger.Scroll) return@awaitEachGesture
        down.consume()
        scene.take(changes, x, y)
        haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
        if (finger == Finger.Tap) return@awaitEachGesture
        if (scene.turns && !scene.handleNear(x, y)) return@awaitEachGesture turn(scene)
        val ticks = Ticks(scene.values, x, y)
        scope.launch { scene.grip.animateTo(1f, spring(0.7f, 700f)) }
        try {
            follow(down) { change ->
                x = change.position.x / density
                y = change.position.y / density
                scene.take(scene.touch(x, y, false), x, y)
                if (ticks.due(scene.values, x, y)) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
        } finally {
            scope.launch { scene.grip.animateTo(0f, spring(0.7f, 700f)) }
        }
    }
}

/** Long enough that a finger which scrolls has moved by then, and short enough to feel immediate. */
private const val REST_MS = 120L
