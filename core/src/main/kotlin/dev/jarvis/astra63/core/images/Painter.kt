package dev.jarvis.astra63.core.images

/** Makes images on this device. */
interface Painter {
    /** What to tell the owner when it can't make one now, or null when it can. */
    fun unable(): String?

    /**
     * Makes the image called [name] from a [description] in English, and keeps it.
     *
     * @param seed The same one with a slightly different description makes a similar image.
     * @param show Is called each time there is more to see under this name. What there is stays when the owner stops it.
     */
    suspend fun paint(name: String, description: String, seed: Long, show: () -> Unit)
}
