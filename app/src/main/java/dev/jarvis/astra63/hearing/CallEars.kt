package dev.jarvis.astra63.hearing

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtSession
import dev.jarvis.astra63.core.hearing.CallJudge
import dev.jarvis.astra63.core.hearing.LiveBands
import java.io.File

/**
 * Hears whether somebody calls. The small model that waits for spelled-out words turns the sound into numbers, a third of a
 * second at a time, and this app's own [CallJudge] decides by them. Not thread-safe.
 */
internal class CallEars(encoder: File, judge: ByteArray) : AutoCloseable {
    private val model = OnnxModel(encoder, 1)
    private val judge = CallJudge(judge)
    private var bands = LiveBands()
    private val frames = ArrayList<FloatArray>()

    /** What the model remembers of the sound so far, under the names that it takes it by. */
    private var memory: Memory? = null

    private class Memory(val parts: Map<String, OnnxTensor>, private val from: OrtSession.Result?) : AutoCloseable {
        override fun close() = from?.close() ?: parts.values.forEach(OnnxTensor::close)
    }

    /** Takes more sound and returns how sure the judge was about each callee, for each moment that is new. */
    fun accept(samples: FloatArray): List<FloatArray> {
        frames += bands.accept(samples)
        val out = ArrayList<FloatArray>()
        while (frames.size >= TAKES) {
            val before = memory ?: Memory((model.takes - SOUND).associateWith(model::blank), null)
            val sound = FloatArray(TAKES * LiveBands.BANDS) { frames[it / LiveBands.BANDS][it % LiveBands.BANDS] }
            val made = tensor(sound, 1, TAKES.toLong(), LiveBands.BANDS.toLong()).use { model.keep(before.parts + (SOUND to it)) }
            before.close()
            memory = Memory(before.parts.keys.associateWith { made("new_$it") }, made)
            val heard = made("encoder_out").floats()
            for (moment in 0 until heard.size / CallJudge.HEARD) out += judge.accept(heard.copyOfRange(moment * CallJudge.HEARD, (moment + 1) * CallJudge.HEARD))
            frames.subList(0, GOES_ON).clear()
        }
        return out
    }

    /** What comes next has nothing to do with what came before. */
    fun forget() {
        memory?.close()
        memory = null
        frames.clear()
        bands = LiveBands()
        judge.forget()
    }

    override fun close() {
        forget()
        model.close()
    }

    companion object {
        /** What the judge learned, among the app's own files. */
        const val JUDGE = "calls/judge.bin"
        private const val SOUND = "x"

        /** The model looks at so many frames of 10 ms at once, and then goes on by fewer. */
        private const val TAKES = 45
        private const val GOES_ON = 32
    }
}
