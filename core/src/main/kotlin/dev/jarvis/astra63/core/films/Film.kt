package dev.jarvis.astra63.core.films

import kotlin.math.max

/** What is seen in a film. Its frames are asked for one after another, by one thread. */
interface Footage {
    /** Each frame is so many points wide, and as many high. */
    val size: Int

    /** How long it lasts. */
    val seconds: Float
    val frames get() = (seconds * Film.RATE).toInt()

    /** Draws one frame into [into], which has [size] × [size] points as 0xAARRGGBB. */
    fun draw(frame: Int, into: IntArray)
}

/** Words that lie on a film for a while. [colours] has its rows from the top, as 0xAARRGGBB, for a picture of the film's own size. */
class Caption(val from: Float, val to: Float, val left: Int, val top: Int, val wide: Int, val high: Int, val colours: IntArray) {
    /** Lays the words over a frame [into] of [size] × [size] points, if it is their time. They come and go softly. */
    fun lay(second: Float, size: Int, into: IntArray) {
        if (second < from || second >= to) return
        val share = smooth(0f, SOFT, second - from) * smooth(0f, SOFT, to - second)
        for (y in 0 until high) for (x in 0 until wide) {
            val colour = colours[y * wide + x]
            val much = (colour ushr 24) / 255f * share
            val at = (top + y) * size + left + x
            if (much > 0 && at in into.indices) into[at] = mixed(into[at], colour, much)
        }
    }

    private companion object {
        const val SOFT = 0.25f
    }
}

/** Several places after one another, each going over into the next. */
class Film(private val takes: List<Take>, private val captions: List<Caption> = emptyList(), override val size: Int = SIZE) : Footage {
    private val starts = takes.runningFold(0f) { at, take -> at + take.seconds - OVER }

    override val seconds = starts.last() + OVER
    private val other = IntArray(size * size)

    override fun draw(frame: Int, into: IntArray) {
        val second = frame / RATE.toFloat()
        val n = takes.indices.last { it == 0 || second >= starts[it] }
        takes[n].draw(second - starts[n], size, into)
        takes.forEachIndexed { at, take -> if (at !in n - 1..n) take.rest() }
        val old = takes.getOrNull(n - 1)
        val into2 = smooth(0f, OVER, second - starts[n])
        if (old != null && into2 < 1) {
            old.draw(second - starts[n - 1], size, other)
            rows(size) { y -> for (at in y * size until (y + 1) * size) into[at] = mixed(other[at], into[at], into2) }
        }
        val light = smooth(0f, FADE, second) * smooth(0f, FADE, seconds - second)
        rows(size) { y ->
            val down = (y + 0.5f) / size - 0.5f
            for (x in 0 until size) {
                val across = (x + 0.5f) / size - 0.5f
                // A lens gives its corners a little less light.
                val far = across * across + down * down
                val share = light * (1 - 0.55f * max(0f, far - 0.12f))
                val at = y * size + x
                if (share < 0.998f) into[at] = mixed(0, into[at], share)
            }
        }
        for (caption in captions) caption.lay(second, size, into)
    }

    companion object {
        const val SIZE = 720
        const val RATE = 30

        /** So many seconds two places are seen at once. */
        const val OVER = 0.8f
        private const val FADE = 0.5f
    }
}
