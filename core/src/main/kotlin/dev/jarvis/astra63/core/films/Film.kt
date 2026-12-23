package dev.jarvis.astra63.core.films

import kotlin.math.max

/** Words that lie on a film for a while. [colours] has its rows from the top, as 0xAARRGGBB, for a picture of the film's own size. */
class Caption(val from: Float, val to: Float, val left: Int, val top: Int, val wide: Int, val high: Int, val colours: IntArray)

/** Several places after one another, each going over into the next. */
class Film(private val takes: List<Take>, private val captions: List<Caption> = emptyList(), val size: Int = SIZE) {
    private val starts = takes.runningFold(0f) { at, take -> at + take.seconds - OVER }

    /** How long it lasts. */
    val seconds = starts.last() + OVER
    val frames = (seconds * RATE).toInt()
    private val other = IntArray(size * size)

    /** Draws one frame into [into], which has [size] × [size] points as 0xAARRGGBB. */
    fun draw(frame: Int, into: IntArray) {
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
        for (caption in captions) if (second >= caption.from && second < caption.to) lay(caption, smooth(0f, 0.25f, second - caption.from) * smooth(0f, 0.25f, caption.to - second), into)
    }

    private fun lay(caption: Caption, share: Float, into: IntArray) {
        for (y in 0 until caption.high) for (x in 0 until caption.wide) {
            val colour = caption.colours[y * caption.wide + x]
            val much = (colour ushr 24) / 255f * share
            val at = (caption.top + y) * size + caption.left + x
            if (much > 0 && at in into.indices) into[at] = mixed(into[at], colour, much)
        }
    }

    companion object {
        const val SIZE = 720
        const val RATE = 30

        /** So many seconds two places are seen at once. */
        const val OVER = 0.8f
        private const val FADE = 0.5f
    }
}
