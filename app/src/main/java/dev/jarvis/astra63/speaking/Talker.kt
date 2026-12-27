package dev.jarvis.astra63.speaking

import dev.jarvis.astra63.core.speaking.Manner
import dev.jarvis.astra63.core.speaking.Opening
import dev.jarvis.astra63.core.speaking.SpeechEngine

/** A speech engine that is loaded and ready. Closing it frees its memory. */
internal interface Talker : SpeechEngine, AutoCloseable {
    val name: String

    /** Changes to these settings, or returns false if that needs another engine or this one has stopped. */
    fun use(manner: Manner, speed: Float): Boolean

    /** A new reply begins, which may be in another language. */
    fun begin()

    /** The sound of one of the [dev.jarvis.astra63.core.speaking.OPENINGS], if it is there already. */
    fun opening(words: String): Opening? = null
}
