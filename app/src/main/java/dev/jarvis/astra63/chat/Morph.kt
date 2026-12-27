package dev.jarvis.astra63.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import dev.jarvis.astra63.core.visual.Picture
import dev.jarvis.astra63.look.FaceStage
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.visual.Readout
import kotlinx.coroutines.delay

/** The character comes apart into dots, which become a solid picture. When the picture goes they become him again. */
@Stable
internal class Morph(private val stage: FaceStage?) {
    /** He is a picture now, so he needs no room of his own. */
    var away by mutableStateOf(false)
        private set
    private val shown = Animatable(1f)
    private var place = 0f to 0f

    /** How much of the picture can be seen, from 0 to 1. */
    val seen get() = shown.value

    /** Where the picture's upper left corner is now, in dp. */
    fun moved(x: Float, y: Float) {
        if (away) stage?.there(x, y)
        place = x to y
    }

    suspend fun become(readout: Readout) {
        shown.snapTo(0f)
        // The picture has to be measured before anyone knows where its dots are.
        var dots = ByteArray(0)
        var tries = 0
        while (dots.isEmpty() && tries++ < 12) {
            withFrameNanos {}
            readout.hold(true)
            dots = readout.dots(DOTS)
        }
        away = stage?.become(dots) == true
        if (away) {
            stage?.there(place.first, place.second)
            delay(ASSEMBLED_MS)
        }
        readout.hold(false)
        shown.animateTo(1f, tween(280, easing = Look.easeOut))
    }

    suspend fun comeBack() {
        if (away) stage?.comeBack()
        away = false
        shown.snapTo(1f)
    }

    private companion object {
        const val DOTS = 4_500

        /** The dots reach the picture just before they fade. */
        const val ASSEMBLED_MS = 960L
    }
}

/** Follows the [picture] on the main screen. Flat graphs, and phones without animations, leave him as he is. */
@Composable
internal fun rememberMorph(stage: FaceStage?, picture: Picture?, readout: Readout): Morph {
    val morph = remember(stage) { Morph(stage) }
    val solid = stage != null && picture?.turns == true && !Look.still
    LaunchedEffect(morph, solid, readout) { if (solid) morph.become(readout) else morph.comeBack() }
    return morph
}
