package dev.jarvis.astra63.visual

import android.animation.ValueAnimator
import android.provider.Settings
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.jarvis.astra63.core.visual.Picture
import kotlin.math.max
import kotlinx.coroutines.delay

/**
 * An interactive picture, with its sliders and its pause button. It fills the width and takes the height it needs.
 * Give it the whole width of the screen: lines run from edge to edge, as in the design.
 *
 * @param writing The model is still adding to it.
 * @param edge The space on both sides of the words, sliders and buttons.
 * @param drawing For the drawing alone, without its words, sliders and buttons, such as to learn where it is.
 */
@Composable
internal fun PictureView(
    picture: Picture, modifier: Modifier = Modifier, writing: Boolean = false, edge: Dp = 24.dp, drawing: Modifier = Modifier,
) {
    val scene = rememberSaveable(saver = Scene.Saver) { Scene() }
    val colours = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge
    val measurer = rememberTextMeasurer(0)
    val density = LocalDensity.current
    val pen = remember(measurer, style, density, colours.background, colours.onBackground, colours.onSurfaceVariant) {
        Pen(measurer, style, density, colours.background, colours.onBackground, colours.onSurfaceVariant)
    }
    val calm = animationsAreOff()

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide = maxWidth
        scene.show(picture, pen, wide.value, writing, calm)
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
            Readout(scene, picture, writing, wide - edge * 2, Modifier.padding(horizontal = edge))
            Drawing(scene, scene.height.dp, drawing)
            Controls(scene, picture, wide - edge * 2, Modifier.padding(horizontal = edge))
        }
        Motion(scene, picture, writing)
    }
}

/** Asks for frames only while something changes by itself. */
@Composable
private fun Motion(scene: Scene, picture: Picture, writing: Boolean) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val runs = picture.moves && scene.playing && scene.onScreen && lifecycle.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(scene, picture, runs, writing) {
        // The language model shares the graphics chip. The margin allows for screens that aren't quite regular.
        val gap = (if (writing) 1_000_000_000L / 30 else 1_000_000_000L / 60) - 2_000_000L
        var last = 0L
        while (runs || scene.settling) {
            withFrameNanos { now ->
                if (last == 0L || now - last >= gap) {
                    scene.advance(now, if (runs && last != 0L) now - last else 0)
                    last = now
                }
            }
        }
    }
}

@Composable
private fun Drawing(scene: Scene, height: Dp, modifier: Modifier) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val shown = animateDpAsState(height, tween(300, easing = EaseOut), label = "height")
    Canvas(
        modifier
            .fillMaxWidth()
            .layout { measurable, constraints ->
                val tall = shown.value.roundToPx()
                val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, tall))
                layout(placeable.width, tall) { placeable.place(0, 0) }
            }
            .onGloballyPositioned { scene.onScreen = !it.boundsInWindow().isEmpty }
            .fingers(scene, haptics, scope)
            .semantics {
                role = Role.Image
                contentDescription = scene.describe()
            }
            // Its own layer, so that a new frame draws nothing else again.
            .graphicsLayer(),
    ) { scene.draw(this) }
}

/** What the picture says about the sliders or the finger, with room for its longest sentence so that nothing jumps. */
@Composable
private fun Readout(scene: Scene, picture: Picture, writing: Boolean, width: Dp, modifier: Modifier) {
    val said by remember(scene) { derivedStateOf { scene.readout } }
    val style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
    val measurer = rememberTextMeasurer(0)
    val density = LocalDensity.current
    val expected = remember(picture, writing, width, style, density) {
        val room = Constraints(maxWidth = with(density) { width.roundToPx() }.coerceAtLeast(1))
        // Looking must not hold up a screen refresh for long, least of all while the picture still grows.
        scene.sentences(if (writing) 3 else 10).maxOfOrNull { measurer.measure(it, style, constraints = room, density = density).size.height } ?: 0
    }
    var needed by remember(picture, width, style, density) { mutableIntStateOf(0) }
    if (expected == 0 && said == null) return

    // Only what holds still is read out, so that a finger or a clock doesn't talk without end.
    val moving = picture.moves && scene.playing
    var settled by remember { mutableStateOf(said) }
    LaunchedEffect(said, moving) {
        delay(600)
        settled = said
    }
    Box(modifier.fillMaxWidth().heightIn(min = with(density) { max(expected, needed).toDp() })) {
        val text = said
        if (text == null) {
            val hint = MaterialTheme.typography.bodyLarge
            if (!writing) Text("Touch the picture to explore it.", Modifier.clearAndSetSemantics {}, MaterialTheme.colorScheme.onSurfaceVariant, style = hint)
        } else {
            Text(
                text,
                Modifier.clearAndSetSemantics {
                    contentDescription = if (moving) text else settled ?: text
                    if (!moving) liveRegion = LiveRegionMode.Polite
                },
                MaterialTheme.colorScheme.onBackground,
                onTextLayout = { needed = max(needed, it.size.height) },
                style = style,
            )
        }
    }
}

/** Play or pause, and the sliders. Everything is as low and as wide as it can be, for one thumb. */
@Composable
private fun Controls(scene: Scene, picture: Picture, width: Dp, modifier: Modifier) {
    val sliders = picture.sliders
    if (sliders.isEmpty() && !picture.moves) return
    val room = width / LocalDensity.current.fontScale
    val beside = picture.moves && sliders.isNotEmpty() && room >= 320.dp
    val columns = if (sliders.size > 1 && room >= 520.dp) 2 else 1

    @Composable
    fun Sliders(modifier: Modifier) = Column(modifier, Arrangement.spacedBy(12.dp)) {
        for (row in sliders.chunked(columns)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(32.dp)) {
            for (slider in row) LineSlider(slider, { scene.value(slider) }, { scene.set(slider, it) }, Modifier.weight(1f))
            if (row.size < columns) Spacer(Modifier.weight(1f))
        }
    }

    if (beside) {
        Row(modifier.fillMaxWidth(), Arrangement.spacedBy(20.dp)) {
            // Level with the first slider's name and line together.
            PlayButton(scene.playing, scene::togglePlaying, Modifier.padding(top = 12.dp))
            Sliders(Modifier.weight(1f))
        }
    } else {
        Column(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
            if (picture.moves) PlayButton(scene.playing, scene::togglePlaying)
            if (sliders.isNotEmpty()) Sliders(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun PlayButton(playing: Boolean, toggle: () -> Unit, modifier: Modifier = Modifier) {
    val ink = MaterialTheme.colorScheme.onBackground
    val touches = remember { MutableInteractionSource() }
    val pressed by touches.collectIsPressedAsState()
    val size = animateFloatAsState(if (pressed) 0.94f else 1f, tween(if (pressed) 90 else 180, easing = EaseOut), label = "press")
    val shown = animateFloatAsState(if (playing) 1f else 0f, tween(180, easing = EaseOut), label = "icon")
    val triangle = remember { Path() }
    Canvas(
        modifier
            .size(56.dp)
            .graphicsLayer {
                scaleX = size.value
                scaleY = size.value
            }
            .border(2.dp, ink, CircleShape)
            .clickable(touches, null, role = Role.Button, onClick = toggle)
            .semantics { contentDescription = if (playing) "Pause" else "Play" },
    ) {
        val pause = shown.value
        val unit = 1.dp.toPx()
        val line = Stroke(4 * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (pause > 0) for (side in listOf(-1, 1)) {
            val x = center.x + side * 5.5f * unit
            drawLine(ink, Offset(x, center.y - 8 * unit), Offset(x, center.y + 8 * unit), line.width, StrokeCap.Round, alpha = pause)
        }
        if (pause < 1) {
            triangle.rewind()
            triangle.moveTo(center.x - 5.5f * unit, center.y - 8 * unit)
            triangle.lineTo(center.x + 8.5f * unit, center.y)
            triangle.lineTo(center.x - 5.5f * unit, center.y + 8 * unit)
            triangle.close()
            drawPath(triangle, ink, 1 - pause)
            drawPath(triangle, ink, 1 - pause, line)
        }
    }
}

/** Whether the owner switched animations off for the whole phone. Looks again whenever they come back to the app. */
@Composable
private fun animationsAreOff(): Boolean {
    val settings = LocalContext.current.contentResolver
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    return remember(settings, lifecycle) {
        !ValueAnimator.areAnimatorsEnabled() || Settings.Global.getFloat(settings, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}
