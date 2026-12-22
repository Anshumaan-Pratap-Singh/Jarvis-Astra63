package dev.jarvis.astra63.visual

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.jarvis.astra63.core.visual.Picture

/**
 * An interactive picture, with its sliders and its pause button. It fills the width and takes the height it needs.
 *
 * @param writing The model is still adding to it.
 */
@Composable
internal fun PictureView(picture: Picture, modifier: Modifier = Modifier, writing: Boolean = false) {
    Box(modifier)
}
