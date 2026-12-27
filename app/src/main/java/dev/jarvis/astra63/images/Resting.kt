package dev.jarvis.astra63.images

import dev.jarvis.astra63.core.chat.Speech
import dev.jarvis.astra63.core.films.Drawn
import dev.jarvis.astra63.core.films.Filmer
import dev.jarvis.astra63.core.films.Script
import dev.jarvis.astra63.core.images.Painter

/**
 * Whether he makes images and films. The owner doesn't want that for now. True brings all of it back: the requests in the
 * chat, the download in the settings and the emulator's tests of both.
 */
internal val MAKES_IMAGES = false

/** Says so to whoever asks for an image or a film while he makes none. Images and films from before are still shown. */
internal object Resting : Painter, Filmer {
    override val resting = "I don’t make videos at the moment. I can draw it for you instead, and many of my drawings move."

    override fun unable() = "I don’t make images at the moment. I can draw it for you instead, or turn into it myself."
    override suspend fun paint(name: String, description: String, seed: Long, show: () -> Unit) = error(unable())
    override suspend fun film(name: String, script: Script, show: (place: Int?) -> Unit) = error(resting)
    override suspend fun film(name: String, drawing: Drawn, show: (percent: Int) -> Unit) = error(resting)
    override suspend fun film(name: String, speeches: List<Speech>, show: (percent: Int) -> Unit) = error(resting)
}
