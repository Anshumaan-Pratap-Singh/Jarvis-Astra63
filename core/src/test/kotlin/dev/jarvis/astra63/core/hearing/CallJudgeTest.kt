package dev.jarvis.astra63.core.hearing

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class CallJudgeTest {
    private class Numbers {
        private val out = ByteBuffer.allocate(300_000).order(ByteOrder.LITTLE_ENDIAN)

        fun add(count: Int, value: (Int) -> Float) {
            val values = FloatArray(count, value)
            val scale = (values.maxOf { abs(it) } / Short.MAX_VALUE).takeIf { it > 0 } ?: 1f
            out.putFloat(scale)
            for (one in values) out.putShort((one / scale).toInt().toShort())
        }

        val bytes get() = out.array().copyOf(out.position())
    }

    /** Its first number is what was heard first. The first step adds a half of it from [back] moments ago, and the rest do nothing. */
    private fun Numbers.judge(back: Int, times: Float) {
        add(CallJudge.HEARD * 32) { if (it == 0) 1f else 0f }
        add(32) { 0f }
        for (step in 1..3) {
            add(5 * 32 * 32) { if (step == 1 && it == (4 - back) * 32 * 32) 0.5f else 0f }
            add(32) { 0f }
        }
        add(32 * 4) { if (it == 2) times else 0f }
        add(4) { -1f }
    }

    private fun heard(value: Float) = FloatArray(CallJudge.HEARD) { if (it == 0) value else 0f }

    @Test fun `two of three must agree, though not at the same moment`() {
        val judge = CallJudge(Numbers().apply { judge(0, 1f); judge(2, 2f); judge(4, 0f) }.bytes)
        // The first judge is at 1.5 - 1 at once. The second is at 2 - 1, and two moments later at 1 - 1.
        assertArrayEquals(floatArrayOf(-1f, -1f, 0.5f, -1f), judge.accept(heard(1f)), 0.01f)
        assertEquals("It remembers the last 0.8 seconds", 0.5f, (1 until 20).map { judge.accept(heard(0f)) }.last()[2], 0.01f)
        assertEquals("And nothing before", -1f, judge.accept(heard(0f))[2], 0.01f)
        judge.accept(heard(1f))
        judge.forget()
        assertEquals(-1f, judge.accept(heard(0f))[2], 0.01f)
    }

    @Test fun `a file of another size is refused`() {
        assertThrows(IllegalArgumentException::class.java) { CallJudge(Numbers().apply { repeat(4) { judge(0, 1f) } }.bytes) }
    }
}
