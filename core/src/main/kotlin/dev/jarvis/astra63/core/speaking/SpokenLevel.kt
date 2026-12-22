package dev.jarvis.astra63.core.speaking

import kotlin.math.min
import kotlin.math.sqrt

/**
 * The loudness of speech, from 0 to 1. An engine makes the sound before it is heard, so the loudness is
 * measured with [add] and read back with [at] once the sentence has [started]. Safe from any thread.
 */
class SpokenLevel {
    private class Sentence(val samplesPerStep: Int) {
        val steps = ArrayList<Float>()
        var energy = 0.0
        var samples = 0
        var startedAtMs = 0L
    }

    private val sentences = HashMap<String, Sentence>()
    private var current: Sentence? = null

    @Synchronized fun begin(id: String, samplesPerSecond: Int) {
        sentences[id] = Sentence((samplesPerSecond * STEP_MS / 1000).coerceAtLeast(1))
    }

    /** Adds 16-bit little-endian sound to a sentence. */
    @Synchronized fun add(id: String, pcm: ByteArray) {
        val sentence = sentences[id] ?: return
        for (i in 0 until pcm.size - 1 step 2) {
            val sample = ((pcm[i + 1].toInt() shl 8) or (pcm[i].toInt() and 0xff)) / 32768.0
            sentence.energy += sample * sample
            if (++sentence.samples < sentence.samplesPerStep) continue
            sentence.steps += min(1.0, LOUDNESS * sqrt(sentence.energy / sentence.samples)).toFloat()
            sentence.energy = 0.0
            sentence.samples = 0
        }
    }

    @Synchronized fun started(id: String, nowMs: Long) {
        current = sentences.remove(id)?.also { it.startedAtMs = nowMs }
    }

    @Synchronized fun at(nowMs: Long): Float =
        current?.let { it.steps.getOrNull(((nowMs - it.startedAtMs) / STEP_MS).toInt()) } ?: 0f

    @Synchronized fun clear() {
        sentences.clear()
        current = null
    }

    companion object {
        const val STEP_MS = 50

        /** Ordinary speech averages about a quarter of full scale at most, so this fills the 0 to 1 range. */
        private const val LOUDNESS = 4
    }
}
