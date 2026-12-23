package dev.jarvis.astra63.visual

import android.animation.ValueAnimator
import android.content.Context
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.core.visual.filmIn
import dev.jarvis.astra63.core.visual.madeIn
import dev.jarvis.astra63.core.visual.paintingIn
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.rememberGlass
import dev.jarvis.astra63.settings.describe
import kotlinx.coroutines.launch

/** How far a drawing keeps from the edges of its glass. */
private val INSET = 10.dp

/** How round an image is, as [Pen] draws it, and how far it keeps from the edges of the drawing. */
private val IMAGE_CORNER = 14.dp
private val IMAGE_EDGE = 4.dp

/**
 * An interactive picture on glass, with its sliders and its pause button below. It fills the width and takes the height it needs.
 *
 * @param writing The model is still adding to it.
 * @param drawing For the drawing alone, without its words and controls, such as to learn where it is.
 * @param readout Hand it one to show its sentence somewhere else.
 * @param close Puts it away. Without this there is no button for it.
 */
@Composable
internal fun PictureView(
    picture: Picture, modifier: Modifier = Modifier, writing: Boolean = false, drawing: Modifier = Modifier, readout: Readout? = null, close: (() -> Unit)? = null,
) {
    val scene = rememberSaveable(saver = Scene.Saver) { Scene() }
    scene.helper = rememberCoroutineScope()
    val colours = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.bodyLarge
    val measurer = rememberTextMeasurer(0)
    val density = LocalDensity.current
    val behind = Look.palette.sheet
    val glass = rememberGlass()
    val pen = remember(measurer, style, density, behind, colours.onBackground, colours.onSurfaceVariant) {
        Pen(measurer, style, density, behind, colours.onBackground, colours.onSurfaceVariant)
    }
    val calm = animationsAreOff()

    val says = readout ?: remember { Readout() }
    DisposableEffect(says) { onDispose { says.scene = null } }

    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide = maxWidth
        scene.show(picture, pen, (wide - INSET * 2).value, writing, calm)
        // Looking must not hold up a screen refresh for long, least of all while the picture still grows.
        val answers = remember(picture, pen, wide, writing) { scene.answers(if (writing) 3 else 10) }
        says.scene = scene
        says.examples = answers.sentences
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(Look.gap)) {
            Column(
                Modifier.fillMaxWidth().drawBehind {
                    // Nothing shines through it, because the shapes hide each other with the colour behind them.
                    drawRoundRect(behind, cornerRadius = CornerRadius(Look.round.toPx()))
                    glass?.run { sheet(corner = Look.round.toPx()) }
                }.clip(Look.corner).padding(vertical = 14.dp),
            ) {
                val sides = Modifier.padding(horizontal = Look.inset)
                if (readout == null) ReadoutText(says, sides.padding(bottom = 16.dp))
                val film = remember(picture) { filmIn(picture.source) }
                val cinema = LocalCinema.current.takeIf { film != null && !writing && it?.has(film) == true }
                Box {
                    Drawing(scene, scene.height.dp, Modifier.padding(horizontal = INSET).then(drawing))
                    val place = Modifier.matchParentSize().padding(horizontal = INSET + IMAGE_EDGE).clip(RoundedCornerShape(IMAGE_CORNER))
                    if (film != null && writing) Coming(picture.title, place) else if (film != null) cinema?.Show(film, place)
                }
                if (answers.needHint && !writing && cinema == null) Hint(scene, paintingIn(picture.source) != null, sides)
            }
            Controls(scene, picture, wide, close, writing)
        }
        Motion(scene, picture, writing)
    }
}

/** Asks for frames only while something changes by itself. */
@Composable
private fun Motion(scene: Scene, picture: Picture, writing: Boolean) {
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val runs = scene.runs && scene.onScreen && lifecycle.isAtLeast(Lifecycle.State.STARTED)
    LaunchedEffect(scene, picture, runs, writing, scene.held, scene.onScreen) {
        // The language model shares the graphics chip. The margin allows for screens that aren't quite regular.
        // A phone that keeps missing its frames shows half as many instead, because even steps look smoother than uneven ones.
        var fast = !writing
        var late = 0f
        var before = 0L
        var frame = 1_000_000_000L / 60
        var last = 0L
        while (runs || scene.settling) {
            withFrameNanos { now ->
                val since = now - before
                if (before != 0L && since in 4_000_000L..200_000_000L) {
                    frame = minOf(frame, since)
                    late += ((if (since > frame * 1.6f) 1f else 0f) - late) * 0.08f
                    if (late > 0.35f) fast = false
                }
                before = now
                val gap = 1_000_000_000L / (if (fast) 60 else 30) - 2_000_000L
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

/** How far a film is that is still being made, with a light that goes past below it for as long. */
@Composable
private fun Coming(stage: String, modifier: Modifier) {
    val light = Look.palette.main
    val along = rememberInfiniteTransition(label = "coming").animateFloat(0f, 1f, infiniteRepeatable(tween(1_800, easing = LinearEasing)), label = "along")
    Box(
        modifier.drawBehind {
            drawRect(Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.72f), startY = size.height * 0.66f))
            val high = 3.dp.toPx()
            val middle = size.width * (along.value * 1.6f - 0.3f)
            val half = size.width * 0.3f
            drawRect(Brush.horizontalGradient(0f to Color.Transparent, 0.5f to light, 1f to Color.Transparent, startX = middle - half, endX = middle + half), Offset(0f, size.height - high), Size(size.width, high))
        },
        Alignment.BottomCenter,
    ) { Text(stage, Modifier.padding(bottom = 18.dp), Color.White, style = MaterialTheme.typography.titleMedium) }
}

/** Tells the owner that a picture answers a finger, but only the first few times, and never once they know. */
@Composable
private fun Hint(scene: Scene, image: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val notes = remember(context) { context.getSharedPreferences("pictures", Context.MODE_PRIVATE) }
    val wanted = rememberSaveable { notes.getInt("hints", 3) > 0 }
    if (!wanted) return
    val knows by remember(scene) { derivedStateOf { scene.pointed } }
    LaunchedEffect(knows) { notes.edit().putInt("hints", if (knows) 0 else notes.getInt("hints", 3) - 1).apply() }
    AnimatedVisibility(!knows, exit = fadeOut(tween(120)) + shrinkVertically(tween(220, easing = EaseOut))) {
        Text(
            if (image) "Spread two fingers to come closer." else if (scene.turns) "Drag the picture to turn it. Spread two fingers to come closer." else "Touch the picture to explore it.", modifier.padding(top = 12.dp), MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodyLarge,
        )
    }
}

/** The sliders, and below them play or pause and the way out. Everything is as low and as wide as it can be, for one thumb. */
@Composable
private fun Controls(scene: Scene, picture: Picture, width: Dp, close: (() -> Unit)?, writing: Boolean) {
    val sliders = picture.sliders
    val columns = if (sliders.size > 1 && width / LocalDensity.current.fontScale >= 520.dp) 2 else 1
    for (row in sliders.chunked(columns)) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(Look.gap)) {
        for (slider in row) LineSlider(slider, { scene.value(slider) }, { scene.set(slider, it) }, Modifier.weight(1f))
        if (row.size < columns) Spacer(Modifier.weight(1f))
    }
    val image = remember(picture) { madeIn(picture.source) }.takeIf { !writing }
    val keeping = LocalKeeping.current.takeIf { image != null }
    if (picture.moves || close != null || keeping != null) Plates {
        if (picture.moves) Plate(if (scene.playing) "Pause" else "Play", scene::togglePlaying, stuff = if (scene.playing) Stuff.Soft else Stuff.Solid)
        if (image != null && keeping != null) {
            val scope = rememberCoroutineScope()
            var kept by remember(image) { mutableStateOf<Boolean?>(null) }
            Plate(when (kept) { null -> "Save"; true -> "Saved"; false -> "No room" }, { scope.launch { kept = keeping.save(image) } }, enabled = kept != true, says = if (kept == null) "Save to photos" else null)
            Plate("Share", { keeping.share(image) }, says = if (filmIn(picture.source) == null) "Share the image" else "Share the film")
        }
        if (close != null) Plate("Close", close, says = "Close the picture")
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
