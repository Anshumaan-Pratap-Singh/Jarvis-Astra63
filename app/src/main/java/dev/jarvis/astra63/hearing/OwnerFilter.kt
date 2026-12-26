package dev.jarvis.astra63.hearing

import ai.onnxruntime.OnnxTensor
import dev.jarvis.astra63.core.hearing.FilterFiles
import dev.jarvis.astra63.core.hearing.Loudness
import dev.jarvis.astra63.core.hearing.OwnerVoice
import dev.jarvis.astra63.core.hearing.VoiceFilter

/**
 * VoxLock, which takes everything out of a turn that isn't in the voice it was shown. It goes through the turn in chunks of
 * 0.8 seconds while the owner is still speaking, and remembers what came before.
 */
internal class OwnerFilter(files: FilterFiles, voice: OwnerVoice, threads: Int) : VoiceFilter, AutoCloseable {
    private val model = OnnxModel(files.filter, threads)
    private val loudness = tensor(voice.loudness, 1, BINS, voice.loudness.size / BINS)
    private val manner = tensor(voice.manner, 1, MANNER, voice.manner.size / MANNER)

    /** The turn so far, after the silence that the first frame reaches back into. */
    private var sound = FloatArray(LEAD)
    private var length = LEAD

    /** The frames that are done, added up where they overlap, and what the model remembers of them. */
    private var done = FloatArray(0)
    private var frames = 0
    private var memory = Memory(FloatArray(STATE), FloatArray(STATE))

    /** What makes this turn about as loud as the filter is used to. The first word decides. */
    private var gain = 0f

    private class Memory(val hidden: FloatArray, val cell: FloatArray)

    override fun begin() {
        length = LEAD
        sound = FloatArray(LEAD + 10 * SECOND)
        done = FloatArray(0)
        frames = 0
        memory = Memory(FloatArray(STATE), FloatArray(STATE))
        gain = 0f
    }

    override fun follow(samples: FloatArray) {
        if (gain == 0f) gain = Loudness.gain(samples)
        if (length + samples.size > sound.size) sound = sound.copyOf((length + samples.size) * 2)
        for (i in samples.indices) sound[length + i] = samples[i] * gain
        length += samples.size
        while (length >= (frames + CHUNK - 1) * HOP + FRAME) {
            done = done.copyOf((frames + CHUNK) * HOP + FRAME)
            memory = through(sound.copyOfRange(frames * HOP, (frames + CHUNK - 1) * HOP + FRAME), done, frames, memory)
            frames += CHUNK
        }
    }

    override fun kept(): FloatArray {
        // The last frames reach past the end, into silence. The owner may go on, so this isn't remembered.
        val rest = (length + HOP - 1) / HOP - frames
        val all = done.copyOf(maxOf(done.size, (frames + rest) * HOP + FRAME))
        if (rest > 0) through(sound.copyOfRange(frames * HOP, length).copyOf((rest - 1) * HOP + FRAME), all, frames, memory)
        return FloatArray(length - LEAD) { all[LEAD + it] / gain }
    }

    /** Filters [part], adds it to [out] from the frame [first] on, and returns what to remember. */
    private fun through(part: FloatArray, out: FloatArray, first: Int, before: Memory): Memory {
        val hidden = tensor(before.hidden, *SHAPE)
        val cell = tensor(before.cell, *SHAPE)
        val given = tensor(part, 1, part.size.toLong())
        try {
            return model.run(mapOf("wav" to given, "enroll_mag" to loudness, "context" to manner, "h" to hidden, "c" to cell)) { results ->
                val made = results("frames").floats()
                for (frame in 0 until made.size / FRAME) {
                    val at = (first + frame) * HOP
                    for (i in 0 until FRAME) out[at + i] += made[frame * FRAME + i] * GAIN
                }
                Memory(results("h_out").floats(), results("c_out").floats())
            }
        } finally {
            listOf<OnnxTensor>(hidden, cell, given).forEach(OnnxTensor::close)
        }
    }

    override fun close() {
        model.close()
        loudness.close()
        manner.close()
    }

    companion object {
        private const val SECOND = 16_000
        private const val FRAME = 512
        private const val HOP = 128
        private const val LEAD = FRAME - HOP
        private const val CHUNK = 100
        private const val BINS = 257L
        private const val MANNER = 512L
        private val SHAPE = longArrayOf(6, 32, 256)
        private const val STATE = 6 * 32 * 256

        /** The file asks for -0.5, and four Hann windows that overlap add up to 1.5 once squared. */
        private const val GAIN = -0.5f / 1.5f

        /** What the filter has to know about the voice in [sample], which holds three seconds of it. The sample itself isn't needed any more. */
        fun learn(files: FilterFiles, sample: FloatArray): OwnerVoice = OnnxModel(files.learner, 2).use { model ->
            tensor(sample, 1, sample.size.toLong()).use { given -> model.run(mapOf("enroll" to given)) { OwnerVoice(it("enroll_mag").floats(), it("context").floats()) } }
        }
    }
}
