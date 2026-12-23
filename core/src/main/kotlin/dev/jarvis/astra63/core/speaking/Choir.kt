package dev.jarvis.astra63.core.speaking

import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.tanh

/** Letters that only appear when a mantra or a verse is written out. */
private val sanskrit = Regex("[āīūṛṝḷṃṁḥṅñṭḍṇśṣ]", RegexOption.IGNORE_CASE)
// One piece of text, because the check with Android's engine reads only the first.
private val together = Regex(
    """\b(?:all (?:four|4|your|of your) (?:\w+ )?(?:heads|faces|mouths|voices)|(?:four|4) (?:heads|faces|mouths|voices)|(?:speak|talk|say (?:it|that|this)|sing|recite|answer)(?: \w+){0,3} (?:together|in unison|as one)|chant|mantra|recite the vedas?|sing (?:me )?(?:a |the )?hymn)\b""",
    RegexOption.IGNORE_CASE,
)

/** Whether Brahma answers with all four mouths: when he is asked to, and in a hymn. One head answers everything else. */
fun allFourSpeak(request: String, reply: String) = together.containsMatchIn(request) || sanskrit.containsMatchIn(reply)

/** Plays sound at another [pitch], from 0.5 to 2. It then lasts that many times shorter, so ask the engine for slower or faster speech. */
fun pitched(samples: ShortArray, pitch: Float): ShortArray {
    if (pitch == 1f || samples.isEmpty()) return samples
    return ShortArray((samples.size / pitch).toInt().coerceAtLeast(1)) { i ->
        val at = i * pitch.toDouble()
        val from = at.toInt().coerceAtMost(samples.lastIndex)
        fun sample(index: Int) = samples[index.coerceIn(0, samples.lastIndex)].toDouble()
        val t = at - from
        val (a, b, c, d) = listOf(sample(from - 1), sample(from), sample(from + 1), sample(from + 2))
        // A smooth curve through four samples, because straight lines between them would sound dull and gritty.
        (b + 0.5 * t * (c - a + t * (2 * a - 5 * b + 4 * c - d + t * (3 * (b - c) + d - a)))).toInt().coerceIn(-32_768, 32_767).toShort()
    }
}

/**
 * Makes one voice into four that speak together: himself, a slightly lower one, a slightly higher one and one an octave
 * below, each a moment apart as people are. The sound keeps its length, so that the words stay in step with the lips.
 */
class Choir(private val samplesPerSecond: Int) {
    /** @property ratio Its pitch next to the voice. [lateMs] is how far it lags. */
    private class Singer(val ratio: Double, val lateMs: Double, val gain: Double, var turn: Double)

    private val singers = listOf(Singer(1.0, 0.0, 0.62, 0.0), Singer(0.95, 14.0, 0.46, 0.2), Singer(1.045, 26.0, 0.38, 0.6), Singer(0.5, 6.0, 0.42, 0.4))
    private val window = samplesPerSecond * 0.055
    private val past = DoubleArray(samplesPerSecond / 5)
    private var at = 0L

    fun sing(samples: ShortArray) = ShortArray(samples.size) { i ->
        past[(at % past.size).toInt()] = samples[i] / 32_768.0
        var sum = 0.0
        for (singer in singers) {
            val late = singer.lateMs * samplesPerSecond / 1_000
            sum += singer.gain * if (singer.ratio == 1.0) before(late) else {
                // Two readers run through the last moments faster or slower than they were said, and fade over as each starts again.
                singer.turn = ((singer.turn + (1 - singer.ratio) / window) % 1.0 + 1.0) % 1.0
                val other = (singer.turn + 0.5) % 1.0
                before(late + singer.turn * window) * fade(singer.turn) + before(late + other * window) * fade(other)
            }
        }
        at++
        (tanh(sum * 1.05) * 32_000).toInt().toShort()
    }

    private fun fade(turn: Double) = sin(PI * turn).let { it * it }

    private fun before(delay: Double): Double {
        val whole = delay.toInt()
        if (at - whole - 1 < 0) return if (whole == 0) past[(at % past.size).toInt()] else 0.0
        val near = past[((at - whole) % past.size).toInt()]
        return near + (past[((at - whole - 1) % past.size).toInt()] - near) * (delay - whole)
    }
}
