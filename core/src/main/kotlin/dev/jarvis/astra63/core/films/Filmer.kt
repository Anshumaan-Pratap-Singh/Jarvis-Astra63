package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.chat.Speech

/** Makes films on this device. */
interface Filmer {
    /** What to tell the owner when it can't make one now, or null when it can. */
    fun unable(): String?

    /** What to tell the owner while no films are made at all, not even of a drawing. */
    val resting: String? get() = null

    /**
     * Makes the film called [name] from a [script], and keeps it together with an image from it under the same name.
     *
     * @param show Is called with the number of the place that is being made, each time there is more of it to see, and with null
     * once all of them are there and the film is put together.
     */
    suspend fun film(name: String, script: Script, show: (place: Int?) -> Unit)

    /**
     * Makes the film called [name] of a drawing in the same way. It needs no images, so it works also when there are none.
     *
     * @param show Is called with how much of it is done, in percent, each time there is more of it to see.
     */
    suspend fun film(name: String, drawing: Drawn, show: (percent: Int) -> Unit)

    /** The same for a film in which the characters say [speeches], one after another. Returns false when there is no voice for it. */
    suspend fun film(name: String, speeches: List<Speech>, show: (percent: Int) -> Unit): Boolean
}
