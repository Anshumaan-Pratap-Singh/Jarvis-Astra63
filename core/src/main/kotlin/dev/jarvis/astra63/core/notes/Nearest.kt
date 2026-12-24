package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.memory.Place
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.ensureActive

/**
 * Which two lie nearest in meaning to each note. Comparing thousands with each other takes seconds, so this keeps what it
 * found, and compares only what is new or changed. Not safe to use from two threads at once.
 */
internal class Nearest(private val alike: Double) {
    private class Known(val id: String, val place: Place) {
        var first: Known? = null
        var second: Known? = null
        var firstClose = 0.0
        var secondClose = 0.0

        fun offer(other: Known, close: Double) {
            if (close > firstClose || first == null) {
                second = first
                secondClose = firstClose
                first = other
                firstClose = close
            } else if (close > secondClose || second == null) {
                second = other
                secondClose = close
            }
        }

        fun reset() {
            first = null
            second = null
            firstClose = 0.0
            secondClose = 0.0
        }
    }

    private var known = LinkedHashMap<String, Known>()

    /** The pairs among [places], lower id first. */
    suspend fun pairs(places: Map<String, ByteArray>): List<Pair<String, String>> {
        val before = known
        // Cancelled halfway, it starts again from nothing.
        known = LinkedHashMap()
        val now = LinkedHashMap<String, Known>(places.size * 2)
        for ((id, numbers) in places) now[id] = before[id]?.takeIf { it.place.numbers.contentEquals(numbers) } ?: Known(id, Place(numbers))
        val (old, new) = now.values.partition { before[it.id] === it }
        fun Known?.left() = this != null && now[id] !== this
        for (one in old) if (one.first.left() || one.second.left()) {
            coroutineContext.ensureActive()
            one.reset()
            for (other in old) if (other !== one) one.place.closeness(other.place, alike).let { if (it >= alike) one.offer(other, it) }
        }
        for ((index, one) in new.withIndex()) {
            coroutineContext.ensureActive()
            fun compare(other: Known) = one.place.closeness(other.place, alike).let {
                if (it >= alike) {
                    one.offer(other, it)
                    other.offer(one, it)
                }
            }
            for (other in old) compare(other)
            for (i in index + 1 until new.size) compare(new[i])
        }
        known = now
        return now.values.flatMap { one -> listOfNotNull(one.first, one.second).map { if (one.id < it.id) one.id to it.id else it.id to one.id } }.distinct()
    }

    fun clear() = known.clear()
}
