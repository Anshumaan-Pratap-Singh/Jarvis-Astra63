package dev.jarvis.astra63.core.images

import com.google.gson.JsonParser
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.tanh

/**
 * TAESD, which turns what the image model works with into an image. It only exists as a list of its numbers, so the app
 * brings [frame], the LiteRT file without them, and [places], which says where each of them belongs.
 */
class Developer(private val frame: ByteArray, places: String) {
    private val places = places.lines().filter { it.isNotBlank() }.map { line -> line.substringBefore(' ').toInt() to line.substringAfter(' ') }

    /** Writes the whole file to [to], unless it is there already. */
    fun build(numbers: File, to: File) {
        val bytes = ByteBuffer.wrap(numbers.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
        val long = bytes.getLong(0).toInt()
        val start = 8 + long
        val list = JsonParser.parseString(String(bytes.array(), 8, long)).asJsonObject
        val size = frame.size + (bytes.capacity() - start)
        if (to.length() == size.toLong()) return

        val out = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        var used = 0
        for ((at, name) in places) {
            val here = at - out.position()
            out.put(frame, used, here)
            used += here
            val one = list.getAsJsonObject(name)
            val shape = one.getAsJsonArray("shape").map { it.asInt }
            val from = start + one.getAsJsonArray("data_offsets")[0].asInt
            if (shape.size < 4) {
                out.put(bytes.array(), from, shape.fold(4) { all, side -> all * side })
                continue
            }
            // There the layers come before the points, and here after them.
            val (filters, layers, high, wide) = shape
            for (f in 0 until filters) for (y in 0 until high) for (x in 0 until wide) for (l in 0 until layers) {
                out.putInt(bytes.getInt(from + (((f * layers + l) * high + y) * wide + x) * 4))
            }
        }
        out.put(frame, used, frame.size - used)
        val part = File(to.path + ".part")
        part.writeBytes(out.array())
        check(part.renameTo(to))
    }

    companion object {
        const val FILE = "developer.tflite"
        const val SIGNATURE = "develop"
        const val IN = "latent"
        const val OUT = "image"

        /** It never learned larger numbers. */
        fun held(number: Float) = tanh(number / 3) * 3
    }
}
