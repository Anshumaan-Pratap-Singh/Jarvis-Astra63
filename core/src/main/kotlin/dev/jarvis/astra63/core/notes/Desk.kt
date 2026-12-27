package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Outcome

/** Something that Jarvis does with the notes as a whole. Each one looks at what the owner said in turn. */
internal interface Desk {
    /** Null when it isn't for this one. */
    suspend fun command(ownerText: String): Outcome?
}
