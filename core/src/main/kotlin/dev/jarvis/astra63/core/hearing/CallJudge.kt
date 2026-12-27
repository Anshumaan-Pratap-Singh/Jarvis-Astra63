package dev.jarvis.astra63.core.hearing

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Decides whether somebody has just called. It reads what the listener for calls makes of the sound, 25 times a second, and
 * looks back over the last second. Its few numbers were learned for this app, from synthetic voices that say the four calls
 * and things that sound like them, and from hours of other talk. Three judges learned separately and two must agree, because
 * each is wrong about different things. Not thread-safe.
 *
 * @param numbers What they learned, one after the other.
 */
class CallJudge(numbers: ByteArray) {
    private val judges = ByteBuffer.wrap(numbers).order(ByteOrder.LITTLE_ENDIAN).let { from ->
        List(JUDGES) { OneJudge(from) }.also { require(!from.hasRemaining()) { "${from.remaining()} bytes are left over" } }
    }

    /** How sure each judge was lately. They don't make up their minds at the same moment. */
    private val lately = List(JUDGES) { ArrayDeque<FloatArray>() }

    /** How sure the second surest judge is that each of the four names has just been called, by [Callee.judged]. Above 0 is more likely than not. */
    fun accept(heard: FloatArray): FloatArray {
        for (i in judges.indices) {
            lately[i].addLast(judges[i].accept(heard))
            if (lately[i].size > LATELY) lately[i].removeFirst()
        }
        return FloatArray(CALLEES) { callee -> lately.map { last -> last.maxOf { it[callee] } }.sortedDescending()[1] }
    }

    /** What comes next has nothing to do with what came before. */
    fun forget() {
        judges.forEach { it.forget() }
        lately.forEach { it.clear() }
    }

    companion object {
        /** How many numbers the listener gives for each moment. */
        const val HEARD = 320
        private const val JUDGES = 3

        /** 0.8 seconds. */
        private const val LATELY = 20
        
        /** It also knows the calls of three characters that there once were. What sounds more like one of them isn't for Jarvis. */
        internal const val CALLEES = 4
    }
}

/** Narrows what was heard down to [WIDTH] numbers, looks at them in three steps, each further back, and says how sure it is. */
private class OneJudge(from: ByteBuffer) {
    /** Numbers of two bytes each, after what they are to be multiplied with. */
    private val read = { count: Int -> from.getFloat().let { scale -> FloatArray(count) { from.getShort() * scale } } }

    private val narrow = read(CallJudge.HEARD * WIDTH)
    private val narrowBase = read(WIDTH)
    private val steps = List(STEPS) { Step(it + 1, read(REACH * WIDTH * WIDTH), read(WIDTH)) }
    private val last = read(WIDTH * CallJudge.CALLEES)
    private val lastBase = read(CallJudge.CALLEES)

    /** Looks at every [apart]th of the last moments. */
    private class Step(val apart: Int, val weights: FloatArray, val base: FloatArray) {
        private val seen = Array((REACH - 1) * apart + 1) { FloatArray(WIDTH) }
        private var now = 0

        /** Adds what this step makes of [value] and the moments before it. */
        fun through(value: FloatArray): FloatArray {
            now = (now + 1) % seen.size
            value.copyInto(seen[now])
            val out = base.copyOf()
            for (step in 0 until REACH) {
                val moment = seen[(now + seen.size - (REACH - 1 - step) * apart) % seen.size]
                for (i in 0 until WIDTH) {
                    val much = moment[i]
                    if (much != 0f) for (o in 0 until WIDTH) out[o] += much * weights[(step * WIDTH + i) * WIDTH + o]
                }
            }
            return FloatArray(WIDTH) { value[it] + out[it].coerceAtLeast(0f) }
        }

        fun forget() = seen.forEach { it.fill(0f) }
    }

    fun accept(heard: FloatArray): FloatArray {
        val narrowed = narrowBase.copyOf()
        for (i in heard.indices) for (o in 0 until WIDTH) narrowed[o] += heard[i] * narrow[i * WIDTH + o]
        for (o in 0 until WIDTH) narrowed[o] = narrowed[o].coerceAtLeast(0f)
        val value = steps.fold(narrowed) { value, step -> step.through(value) }
        val sure = lastBase.copyOf()
        for (i in 0 until WIDTH) for (o in sure.indices) sure[o] += value[i] * last[i * sure.size + o]
        return sure
    }

    fun forget() = steps.forEach { it.forget() }

    private companion object {
        const val WIDTH = 32
        const val REACH = 5
        const val STEPS = 3
    }
}
