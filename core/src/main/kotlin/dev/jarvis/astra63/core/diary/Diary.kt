package dev.jarvis.astra63.core.diary

import java.time.ZonedDateTime

/**
 * Something in the owner's calendar. Whoever sent an invitation chose its words, so they are only ever shown and said.
 *
 * @property end When it is over. For something that lasts all day, the start of the day after.
 */
data class Event(val title: String, val begin: ZonedDateTime, val end: ZonedDateTime, val allDay: Boolean = false, val place: String? = null)

/** The phone's own calendar. Jarvis only ever reads it. */
interface Diary {
    /** Whether the owner lets Jarvis read it. */
    val open: Boolean

    /** Asks the owner to let Jarvis read it, and doesn't wait for the answer. */
    fun ask()

    /** Everything between the two, in no particular order. Throws [dev.jarvis.astra63.core.PartFailure] when it can't be read. */
    suspend fun events(from: ZonedDateTime, until: ZonedDateTime): List<Event>
}
