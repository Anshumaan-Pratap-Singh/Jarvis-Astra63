package dev.jarvis.astra63.look

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LifecycleStartEffect

/** Jarvis himself, behind everything else on the main screen. Without a [stage] only his place is empty. */
@Composable
internal fun Face(stage: FaceStage?, who: Persona, pose: String, mood: Mood, aside: Boolean, modifier: Modifier = Modifier) {
    if (stage == null) return
    val still = Look.still
    LaunchedEffect(stage, who) { stage.show(who) }
    LaunchedEffect(stage, pose) { stage.pose(pose) }
    LaunchedEffect(stage, mood) { stage.mood(mood) }
    LaunchedEffect(stage, aside) { stage.aside(aside) }
    LaunchedEffect(stage, still) { stage.still(still) }
    LifecycleStartEffect(stage) {
        stage.resume()
        onStopOrDispose { stage.pause() }
    }
    AndroidView({ stage.view() }, modifier.clearAndSetSemantics {})
}

/** The background that he stands before. Where he is, the graphics chip draws the same one behind him. */
@Composable
internal fun Sky(who: Persona, modifier: Modifier = Modifier) = Spacer(modifier.drawBehind {
    drawRect(Brush.linearGradient(listOf(who.near, who.far), Offset(size.width * 0.25f, 0f), Offset(size.width * 0.75f, size.height)))
    // An oval of light, which a gradient can only do as a circle that is drawn squashed.
    scale(1f, 0.6f * size.height / (0.9f * size.width), Offset(size.width * 0.34f, size.height * 0.22f)) {
        val r = size.width * 0.9f
        val middle = Offset(size.width * 0.34f, size.height * 0.22f)
        drawCircle(Brush.radialGradient(0f to who.near, 0.75f to who.near.copy(alpha = 0f), center = middle, radius = r), r, middle)
    }
    scale(1f, 0.38f * size.height / (0.8f * size.width), Offset(size.width / 2, size.height * 0.97f)) {
        val r = size.width * 0.4f
        val middle = Offset(size.width / 2, size.height * 0.97f)
        drawCircle(Brush.radialGradient(listOf(who.glow.copy(alpha = 0.34f), Color.Transparent), middle, r), r, middle)
    }
})
