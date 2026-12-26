package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.memory.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive

/**
 * Which two lie nearest in meaning to each note. Comparing thousands with each other takes long, so this keeps what it
 * found, and compares only what is new or changed. Not safe to use from two threads at once.
 *
 * @param before What [toKeep] gave the last time, from storage.
 */
internal class Nearest(private val alike: Double, before: List<Kept> = emptyList()) {
    /** @property mark Changes with the place of [id], so that nothing old is trusted. */
    data class Kept(val id: String, val mark: Long, val first: String?, val firstClose: Double, val second: String?, val secondClose: Double)

    private class Known(val id: String, val place: Place) {
        val mark = place.numbers.contentHashCode().toLong()
        val two = Two()
        fun kept() = Kept(id, mark, two.first?.id, two.firstClose, two.second?.id, two.secondClose)
    }

    /** The nearest two so far. */
    private class Two {
        var first: Known? = null
        var second: Known? = null
        var firstClose = 0.0
        var secondClose = 0.0

        fun offer(other: Known, close: Double) {
            if (first == null || close > firstClose) {
                second = first
                secondClose = firstClose
                first = other
                firstClose = close
            } else if (second == null || close > secondClose) {
                second = other
                secondClose = close
            }
        }

        fun offer(others: Two) {
            others.first?.let { offer(it, others.firstClose) }
            others.second?.let { offer(it, others.secondClose) }
        }

        fun reset() {
            first = null
            second = null
            firstClose = 0.0
            secondClose = 0.0
        }
    }

    private var stored: Map<String, Kept>? = before.associateBy { it.id }
    private var known = LinkedHashMap<String, Known>()

    /** The pairs among [places], lower id first. */
    suspend fun pairs(places: Map<String, Place>): List<Pair<String, String>> {
        val before = known
        val stored = stored.orEmpty()
        // Cancelled halfway, it starts again from nothing.
        known = LinkedHashMap()
        this.stored = null
        val now = LinkedHashMap<String, Known>(places.size * 2)
        val old = ArrayList<Known>(places.size)
        val new = ArrayList<Known>()
        for ((id, place) in places) {
            val same = before[id]?.takeIf { it.place === place || it.place.numbers.contentEquals(place.numbers) }
            val one = same ?: Known(id, place)
            now[id] = one
            (if (same != null || stored[id]?.mark == one.mark) old else new) += one
        }
        val left = HashSet<Known>()
        if (stored.isNotEmpty()) {
            val here = old.associateBy { it.id }
            for (one in old) {
                val was = stored[one.id] ?: continue
                for ((id, close) in listOf(was.first to was.firstClose, was.second to was.secondClose)) if (id != null) here[id]?.let { one.two.offer(it, close) } ?: left.add(one)
            }
        }
        for (one in old) if (one.two.first.let { it != null && now[it.id] !== it } || one.two.second.let { it != null && now[it.id] !== it }) left += one
        shared(left.size) { index, _ ->
            val one = left.elementAt(index)
            one.two.reset()
            for (other in old) if (other !== one) one.place.closeness(other.place, alike).let { if (it >= alike) one.two.offer(other, it) }
        }
        if (new.isNotEmpty()) {
            // Everything new against everything else, each pair once.
            val all = new + old
            val found = shared(new.size) { index, two ->
                val one = all[index]
                for (i in index + 1 until all.size) {
                    val other = all[i]
                    val close = one.place.closeness(other.place, alike)
                    if (close >= alike) {
                        two[index]?.offer(other, close) ?: Two().also { it.offer(other, close); two[index] = it }
                        two[i]?.offer(one, close) ?: Two().also { it.offer(one, close); two[i] = it }
                    }
                }
            }
            for (part in found) for ((index, two) in part) all[index].two.offer(two)
        }
        known = now
        return now.values.flatMap { one -> listOfNotNull(one.two.first, one.two.second).map { if (one.id < it.id) one.id to it.id else it.id to one.id } }.distinct()
    }

    /** Does [count] pieces of work, on several threads when there are many. Each thread has a map of its own for what it finds. */
    private suspend fun shared(count: Int, work: (index: Int, found: HashMap<Int, Two>) -> Unit): List<HashMap<Int, Two>> = coroutineScope {
        // The language model may want the rest.
        val threads = if (count < WORTH_SHARING) 1 else (Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)
        fun part(thread: Int) = HashMap<Int, Two>().also { found ->
            for (index in thread until count step threads) {
                ensureActive()
                work(index, found)
            }
        }
        if (threads == 1) listOf(part(0)) else (0 until threads).map { async(Dispatchers.Default) { part(it) } }.awaitAll()
    }

    /** What the next start of the app can go on from. */
    fun toKeep(): List<Kept> = known.values.map { it.kept() }

    private companion object {
        const val WORTH_SHARING = 200
    }
}
