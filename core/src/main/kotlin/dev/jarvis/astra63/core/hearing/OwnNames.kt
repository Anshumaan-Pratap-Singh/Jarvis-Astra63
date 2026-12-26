package dev.jarvis.astra63.core.hearing

import kotlinx.coroutines.CancellationException

/**
 * The names that the owner uses, from everything they wrote or had remembered. Nothing of it is kept anywhere else. What
 * they put right themselves counts more.
 *
 * @param changes Anything that is another one once there is something new to read.
 * @param hidden Whether anybody may be speaking, who must not learn whom the owner knows.
 * @param famous The names that everybody may know. They are read once, and the owner's own ones come first.
 * @param texts Everything there is to read.
 */
class OwnNames(
    private val changes: suspend () -> Any, private val hidden: () -> Boolean = { false }, private val corrections: Corrections? = null, private val famous: (suspend () -> FamousNames)? = null,
    private val texts: suspend () -> Sequence<String>,
) {
    @Volatile private var known = KnownNames.NONE
    @Volatile private var others: FamousNames? = null
    @Volatile private var read: Any? = null

    /** Writes a text as the owner would, for whoever speaks now. It also knows what a [refresh] finds later. */
    fun forNow(): (String) -> String = if (hidden()) ({ it }) else ({ text -> known.fix(text).let { corrections?.fix(it) ?: it } })

    /** The same with the names that everybody may know, which takes a few milliseconds for each sentence. */
    fun forNowWithFamous(): (String) -> String = if (hidden()) ({ others?.fix(it) ?: it }) else ({ text ->
        val own = known.fix(text)
        (others?.fix(own, known::has) ?: own).let { corrections?.fix(it) ?: it }
    })

    /** Reads everything again if something changed. Without the names Jarvis still hears, so a failure can wait for the next time. */
    suspend fun refresh() {
        try {
            if (others == null) others = famous?.invoke()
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
