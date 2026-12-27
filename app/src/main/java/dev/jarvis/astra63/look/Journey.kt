@file:OptIn(ExperimentalSharedTransitionApi::class)

package dev.jarvis.astra63.look

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * The way through the places of the app. Nothing slides across the screen, because the owner stays in the same room: the
 * words of one place go down behind their edges, those of the next one come up, and the word that was chosen travels to
 * where it stands as the name of the new place. Going back is the same way round. A back gesture moves along it under the
 * finger, and can be taken back.
 *
 * @param path Where the owner came through, with the place that is showing last.
 */
@Composable
internal fun <T : Any> Journey(path: List<T>, canLeave: Boolean, back: () -> Unit, content: @Composable (T) -> Unit) {
    val place = path.last()
    val scope = rememberCoroutineScope()
    val seek = remember { SeekableTransitionState(place) }
    LaunchedEffect(place) { seek.animateTo(place) }
    PredictiveBackHandler(path.size > 1 && canLeave) { gesture ->
        val before = path[path.size - 2]
        try {
            gesture.collect { seek.seekTo(it.progress * PULLED, before) }
            back()
        } catch (cancelled: CancellationException) {
            scope.launch { seek.animateTo(place) }
            throw cancelled
        }
    }
    val still = Look.still
    SharedTransitionLayout {
        val travels = this
        rememberTransition(seek, "journey").AnimatedContent(
            Modifier.fillMaxSize(),
            transitionSpec = { if (still) fadeIn(tween(160)) togetherWith fadeOut(tween(120)) else EnterTransition.None togetherWith ExitTransition.None },
        ) { shown ->
            val arrival = if (still) arrived() else transition.animateFloat(
                { if (targetState == EnterExitState.Visible) tween(COMES_MS, 70, LinearEasing) else tween(GOES_MS, easing = LinearEasing) }, "arrival",
            ) { if (it == EnterExitState.Visible) 1f else 0f }.asFloatState()
            CompositionLocalProvider(
                LocalArrival provides arrival,
                LocalHere provides (transition.targetState == EnterExitState.Visible),
                LocalTravels provides Travels(travels, this),
            ) {
                // Fading each thing by itself saves the graphics chip two copies of the whole screen for every picture.
                // What doesn't come up line by line is there quickly, and gone just as quickly.
                Box(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.ModulateAlpha; alpha = (arrival.floatValue * 5).coerceIn(0f, 1f) }) { content(shown) }
            }
        }
    }
}

private fun State<Float>.asFloatState(): FloatState {
    val from = this
    return object : FloatState {
        override val floatValue get() = from.value
    }
}

private class Travels(val shared: SharedTransitionScope, val place: AnimatedVisibilityScope)

private val LocalTravels = staticCompositionLocalOf<Travels?> { null }

/** The words with the same [key] in two places are one thing, which goes from the one place to the other. */
@Composable
internal fun Modifier.travels(key: String): Modifier {
    val travels = LocalTravels.current ?: return this
    if (Look.still) return this
    return with(travels.shared) {
        this@travels.sharedBounds(
            rememberSharedContentState(key), travels.place, enter = fadeIn(tween(180, 60)), exit = fadeOut(tween(180, 60)),
            boundsTransform = BoundsTransform { _, _ -> tween(COMES_MS - 200, 110, Look.easeOut) },
            resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(ContentScale.FillHeight, Alignment.CenterStart),
        )
    }
}

/** Whether this is a place on a journey, so that the words that travel need no entrance of their own. */
internal val onAJourney: Boolean
    @Composable get() = LocalTravels.current != null && !Look.still

private const val COMES_MS = 680
private const val GOES_MS = 170

/** So far a back gesture goes along the way before the finger is lifted. */
private const val PULLED = 0.45f
