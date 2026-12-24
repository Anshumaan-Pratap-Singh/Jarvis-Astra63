package dev.jarvis.astra63.core.hearing

import kotlinx.coroutines.CancellationException

/**
 * The names that the owner uses, from everything they wrote or had remembered. Nothing of it is kept anywhere else.
 *
 * @param changes Anything that is another one once there is something new to read.
 * @param hidden Whether anybody may be speaking, who must not learn whom the owner knows.
 * @param texts Everything there is to read.
 */
class OwnNames(private val changes: suspend () -> Any, private val hidden: () -> Boolean = { false }, private val texts: suspend () -> Sequence<String>) {
    @Volatile private var known = KnownNames.NONE
    @Volatile private var read: Any? = null

    /** For whoever speaks now. What a [refresh] finds later is in there too. */
    fun forNow(): () -> KnownNames = if (hidden()) ({ KnownNames.NONE }) else ({ known })

    /** Reads everything again if something changed. Without the names Jarvis still hears, so a failure can wait for the next time. */
    suspend fun refresh() {
        try {
            val now = changes()
            if (now == read) return
            known = KnownNames.of(texts())
            read = now
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
        }
    }
}
