package dev.jarvis.astra63.core.hearing

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import kotlin.math.abs

/**
 * What the voice filter knows about the owner's voice. It is worked out once from [LEARNT_FROM] samples of it, which are not
 * kept. [loudness] still says roughly what was spoken in them, so it stays on this phone like everything else.
 */
class OwnerVoice(val loudness: FloatArray, val manner: FloatArray) {
    fun save(file: File) {
        file.parentFile?.mkdirs()
        val fresh = File(file.path + ".new")
        DataOutputStream(fresh.outputStream().buffered()).use { out ->
            for (part in listOf(loudness, manner)) {
                out.writeInt(part.size)
                part.forEach(out::writeFloat)
            }
        }
        if (!fresh.renameTo(file)) throw IOException("The voice can't be saved")
    }

    companion object {
        /** Three seconds. The filter knows no other length. */
        const val LEARNT_FROM = 3 * SAMPLE_RATE

        /** Null without one, or when it is damaged. */
        fun load(file: File): OwnerVoice? = try {
            DataInputStream(file.inputStream().buffered()).use { given ->
                val parts = List(2) { FloatArray(given.readInt().also { if (it !in 1..2_000_000) throw IOException("damaged") }) { given.readFloat() } }
                OwnerVoice(parts[0], parts[1])
            }
        } catch (_: IOException) {
            null
        }

        /** The three seconds in [spoken] with the most voice in them, or null if there isn't that much. Loudness is brought to where the filter expects it. */
        fun sample(spoken: FloatArray): FloatArray? {
            if (spoken.size < LEARNT_FROM) return null
            var loudness = 0.0
            for (i in 0 until LEARNT_FROM) loudness += abs(spoken[i])
            var (best, at) = loudness to 0
            for (end in LEARNT_FROM until spoken.size) {
                loudness += abs(spoken[end]) - abs(spoken[end - LEARNT_FROM])
                if (loudness > best) {
                    best = loudness
                    at = end - LEARNT_FROM + 1
                }
            }
            return Loudness.even(spoken.copyOfRange(at, at + LEARNT_FROM))
        }
    }
}

/** Collects the owner's voice while they read something aloud, without the pauses. */
class VoiceLesson {
    private val spoken = ArrayList<FloatArray>()
    private var windows = 0

    /** How much of what is needed has been heard, from 0 to 1. */
    val heard get() = (spoken.size.toFloat() / ENOUGH).coerceAtMost(1f)

    /** @return Whether to go on listening. */
    fun accept(window: FloatArray, probability: Float): Boolean {
        if (probability >= 0.5f) spoken += window
        return spoken.size < ENOUGH && ++windows < MOST
    }

    /** What the filter learns from, or null if too little was said. */
    fun sample(): FloatArray? = OwnerVoice.sample(FloatArray(spoken.size * WINDOW_SAMPLES) { spoken[it / WINDOW_SAMPLES][it % WINDOW_SAMPLES] })

    private companion object {
        /** Four seconds of voice, and at most half a minute until it is there. */
        const val ENOUGH = 4 * SAMPLE_RATE / WINDOW_SAMPLES
        const val MOST = 30 * SAMPLE_RATE / WINDOW_SAMPLES
    }
}
