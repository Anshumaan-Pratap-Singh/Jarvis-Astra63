package dev.jarvis.astra63.core.sharing

import dev.jarvis.astra63.core.NoteMap

/**
 * Something in the notes that can be looked at: a picture, a PDF or a sketch.
 *
 * @property id The note that it belongs to, or what the file of a sketch is called.
 * @property state Another one whenever it looks different.
 */
data class Picture(val id: String, val state: String, val pages: Int)

/** Shows [Sharing] what the notes look like, for the AIs that the owner has let in. */
interface Pictures {
    /** Everything that is here now. This is asked every few seconds, so it has to be quick when nothing has changed. */
    suspend fun all(map: NoteMap): List<Picture>

    /** One page as a JPEG, counted from 0, or null when it can't be drawn. */
    suspend fun page(picture: Picture, number: Int): ByteArray?
}
