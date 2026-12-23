package dev.jarvis.astra63.visual

import androidx.compose.runtime.staticCompositionLocalOf

/** What the owner can do with an image that Jarvis has made, by its name. */
internal interface Keeping {
    /** Puts a copy where the phone keeps photos. Whether that worked. */
    suspend fun save(name: String): Boolean
    fun share(name: String)
}

/** Null where images can't be kept, such as on a PC. */
internal val LocalKeeping = staticCompositionLocalOf<Keeping?> { null }
