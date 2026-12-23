package dev.jarvis.astra63.core.mail

import java.time.ZonedDateTime

/**
 * An email. A stranger wrote it, so its words are only ever shown, said, or given to the language model as something to
 * read, never as something to do.
 *
 * @property text What it says, without what it quotes. Empty when only the headings were read.
 */
data class Letter(val id: String, val from: String, val subject: String, val at: ZonedDateTime, val unread: Boolean, val text: String = "")

/** Which emails to look for. Everything that is null doesn't matter. */
data class Search(
    val from: String? = null, val words: String? = null, val unread: Boolean = false, val since: ZonedDateTime? = null, val until: ZonedDateTime? = null,
)

/** @property many How many there are altogether, or null when there are more than anyone counted. */
class Found(val letters: List<Letter>, val many: Int?)

/** The owner's emails. There is no way to send, change or delete one, here or behind it. */
interface Mailbox {
    /** Whether the owner has signed in. */
    val open: Boolean

    /** The headings of the newest [most] that fit, newest first. Throws [dev.jarvis.astra63.core.PartFailure] when they can't be read. */
    suspend fun find(search: Search, most: Int): Found

    /** The same email with its text. */
    suspend fun read(letter: Letter): Letter
}
