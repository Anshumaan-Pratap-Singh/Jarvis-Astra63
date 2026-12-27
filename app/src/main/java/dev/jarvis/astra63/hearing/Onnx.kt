package dev.jarvis.astra63.hearing

import ai.onnxruntime.OnnxJavaType
import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer
import java.nio.LongBuffer
import kotlin.math.exp
import kotlin.math.ln

/** A model of the hearing in memory. What goes in and comes out is named the way its file names it. */
internal class OnnxModel(file: File, threads: Int) : AutoCloseable {
    private val session = OrtSession.SessionOptions().use { options ->
        options.setIntraOpNumThreads(threads)
        // Threads that spin while they wait would take the processor away from the characters and the language model.
        options.addConfigEntry("session.intra_op.allow_spinning", "0")
        onnx.createSession(file.path, options)
    }
    val takes: List<String> = session.inputNames.toList()

    /** What the input [name] is before anything was heard: zeros, for one sound at a time. */
    fun blank(name: String): OnnxTensor {
        val info = session.inputInfo.getValue(name).info as TensorInfo
        val shape = LongArray(info.shape.size) { info.shape[it].coerceAtLeast(1) }
        val size = shape.fold(1L, Long::times).toInt()
        return if (info.type == OnnxJavaType.INT64) tensor(LongArray(size), *shape) else tensor(FloatArray(size), *shape)
    }

    /** Runs it once. [work] gets the results, which are gone afterwards. */
    fun <T> run(given: Map<String, OnnxTensor>, work: (OrtSession.Result) -> T): T = session.run(given).use(work)

    /** The same for results that are needed again. Whoever asks closes them. */
    fun keep(given: Map<String, OnnxTensor>): OrtSession.Result = session.run(given)

    override fun close() = session.close()
}

internal val onnx: OrtEnvironment get() = OrtEnvironment.getEnvironment()

/** [values] in memory that the models can read where it is. */
internal fun direct(values: FloatArray): FloatBuffer =
    ByteBuffer.allocateDirect(values.size * Float.SIZE_BYTES).order(ByteOrder.nativeOrder()).asFloatBuffer().put(values).apply { rewind() }

internal fun tensor(values: FloatArray, vararg shape: Long): OnnxTensor = OnnxTensor.createTensor(onnx, direct(values), shape)
internal fun tensor(values: LongArray, vararg shape: Long): OnnxTensor = OnnxTensor.createTensor(onnx, LongBuffer.wrap(values), shape)
internal fun tensor(values: IntArray, vararg shape: Long): OnnxTensor = OnnxTensor.createTensor(onnx, IntBuffer.wrap(values), shape)

internal operator fun OrtSession.Result.invoke(name: String) = get(name).orElseThrow { IllegalStateException("The model gives no $name") } as OnnxTensor
internal fun OnnxTensor.floats(): FloatArray = floatBuffer.let { buffer -> FloatArray(buffer.remaining()).also(buffer::get) }

/** The likeliest of [scores] and the logarithm of how likely it is. */
internal fun likeliest(scores: FloatArray): Pair<Int, Float> {
    val best = scores.indices.maxBy { scores[it] }
    var sum = 0.0
    for (score in scores) sum += exp((score - scores[best]).toDouble())
    return best to -ln(sum).toFloat()
}
