package dev.jarvis.astra63.visual

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier

/** What the owner can do with an image or a film that Jarvis has made, by its name. */
internal interface Keeping {
    /** Puts a copy where this device keeps photos. Whether that worked. */
    suspend fun save(name: String): Boolean

    /** Hands it to another app, or on a PC to the clipboard. */
    fun share(name: String)
}

/** Null where images can't be kept. */
internal val LocalKeeping = staticCompositionLocalOf<Keeping?> { null }

/** Plays the films that Jarvis has made. */
internal interface Cinema {
    fun has(name: String): Boolean

    /** The film itself, which lies on the image that stands for it. A new one begins by itself. */
    @Composable fun Show(name: String, modifier: Modifier)
}

/** Null where films can't be played, such as on a PC. */
internal val LocalCinema = staticCompositionLocalOf<Cinema?> { null }
