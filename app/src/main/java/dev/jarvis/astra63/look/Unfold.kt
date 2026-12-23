package dev.jarvis.astra63.look

import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/** Gives a row, and the page that it opens, the same place while one becomes the other. */
@OptIn(ExperimentalSharedTransitionApi::class)
internal class Unfold<T>(private val shared: SharedTransitionScope, private val scope: AnimatedContentScope, private val opens: Boolean) {
    /** For the row or the page of [one], before its background. */
    @Composable
    fun Modifier.unfolds(one: T): Modifier = with(shared) {
        this@unfolds.sharedBounds(
            rememberSharedContentState("page" to one), scope,
            // Whatever grows covers what it grows over at once, and stays until it is small again.
            enter = if (opens) fadeIn(tween(90)) else fadeIn(tween(120, 210)), exit = if (opens) fadeOut(tween(70)) else fadeOut(tween(110, 230)),
            boundsTransform = { _, _ -> tween(380, easing = Look.easeOut) },
            resizeMode = SharedTransitionScope.ResizeMode.ScaleToBounds(ContentScale.FillWidth, Alignment.TopCenter),
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(Spot.OUTER)),
        )
    }
}

/**
 * A page of rows, each of which opens into a page of its own: the row that was pressed grows until it is that page, and
 * the page shrinks back into its row. A back gesture draws it back under the finger, and can be taken back.
 *
 * @param open Whose page is open, or null for the rows.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun <T : Any> Unfolding(open: T?, canLeave: Boolean, close: () -> Unit, content: @Composable Unfold<T>.(T?) -> Unit) {
    val scope = rememberCoroutineScope()
    val seek = remember { SeekableTransitionState(open) }
    LaunchedEffect(open) { seek.animateTo(open) }
    PredictiveBackHandler(open != null && canLeave) { gesture ->
        try {
            gesture.collect { seek.seekTo(it.progress * 0.3f, null) }
            close()
        } catch (cancelled: CancellationException) {
            scope.launch { seek.animateTo(open) }
            throw cancelled
        }
    }
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        rememberTransition(seek, "unfold").AnimatedContent(
            Modifier.fillMaxSize(),
            transitionSpec = { fadeIn(tween(240, easing = Look.easeOut)) togetherWith fadeOut(tween(240, 60, Look.easeOut)) },
        ) { shown -> Unfold<T>(this@SharedTransitionLayout, this, open != null).content(shown) }
    }
}
