package dev.jarvis.astra63.core.speaking

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlinx.coroutines.flow.flowOf

/** All that somebody said, together with what his face does meanwhile, for a film. [samples] is 16-bit sound on one channel. */
class Recital internal constructor(val samples: ShortArray, val samplesPerSecond: Int, private val mouth: Mouth) {
    val seconds get() = samples.size / samplesPerSecond.toFloat()

    /** Loudness from 0 to 1 at a [second], as a face hears it. */
    fun loudness(second: Float): Float {
        val step = samplesPerSecond / 20
        val from = max(0, (second * samplesPerSecond).toInt() / step * step)
        val to = min(from + step, samples.size)
        if (second < 0 || from >= to) return 0f
        var energy = 0.0
        for (at in from until to) energy += (samples[at] / 32768.0).let { it * it }
        return min(1.0, LOUDNESS * sqrt(energy / (to - from))).toFloat()
    }

    /** See [Mouth.now]. */
    fun mouth(second: Float): FloatArray? = if (second < 0 || second > seconds) null else mouth.at((second * samplesPerSecond).toLong(), samplesPerSecond)
}

/**
 * Says [text] with [engine] as it would be spoken aloud, but nobody hears it. So it is said in whole sentences, however long
 * they take. Between two of them the engine can do something else. Throws as [Narrator.speak] does.
 */
suspend fun recite(engine: SpeechEngine, text: String): Recital {
    val mouth = LastingMouth()
    val parts = ArrayList<ShortArray>()
    var rate = 1
    Narrator(engine, { samplesPerSecond -> rate = samplesPerSecond; Recorder(parts) }, PATIENCE_MS, mouth = mouth, hurries = false).speak(flowOf(text))
    val all = ShortArray(parts.sumOf { it.size })
    parts.fold(0) { at, part -> part.copyInto(all, at); at + part.size }
    return Recital(all, rate, mouth)
}

/** For one sentence of a voice that is slower than speech and that also has a reply to speak. */
private const val PATIENCE_MS = 120_000L

/** It remembers all it has said. */
private class LastingMouth : Mouth() {
    override fun rest() = Unit
}

/** Keeps what it should play, and has always played everything. */
private class Recorder(private val parts: MutableList<ShortArray>) : Loudspeaker {
    private var played = 0L

    override fun play(samples: ShortArray) {
        parts += samples
        played += samples.size
    }

    override fun heard() = played

    /** Nothing is over yet, or the mouth would forget it. */
    override fun sounding() = 0L
    override fun close() = Unit
}
