package dev.jarvis.astra63.core.images

import dev.jarvis.astra63.core.visual.Pixels
import java.io.Closeable
import java.util.Random
import java.util.stream.IntStream
import kotlin.coroutines.coroutineContext
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.ensureActive

/** Runs the files of the image model. */
interface Workshop : Closeable {
    /**
     * Runs one file.
     *
     * @param inputs By the names that the file has for them, floats or longs.
     * @param outputs How many numbers each output has that is wanted, by its name.
     * @param same Outputs that are nothing but an input handed on, with the name of that input.
     */
    fun run(file: String, signature: String, inputs: Map<String, Any>, outputs: Map<String, Int>, same: Map<String, String> = emptyMap()): Map<String, FloatArray>
}

/**
 * Makes an image from a description with SD-Turbo. It starts from nothing but noise, and in each step the model says what in
 * it is noise. That is taken away and a little less new noise is put in, so the image becomes clearer step by step.
 */
class Brush(private val plan: Plan, private val words: ClipWords, private val workshop: Workshop) {
    /**
     * The same [seed] and [description] always make the same image, and the same seed with a slightly different description
     * a similar one.
     *
     * @param show Gets the image after each step, and whether it is done. The first ones are rough.
     */
    suspend fun paint(description: String, seed: Long, steps: Int = STEPS, show: suspend (image: Pixels, done: Boolean) -> Unit) {
        val known = HashMap<String, Any>()
        known[plan.words] = words.read(description)
        run(plan.reading, known)

        val random = Random(seed)
        fun noise() = FloatArray(SIDE * SIDE * DEPTH) { random.nextGaussian().toFloat() }
        val times = List(steps) { (1_000 - it * 1_000.0 / steps).roundToInt() - 1 }
        val image = noise().also { for (i in it.indices) it[i] *= NOISE[times[0]] }
        var shown = 0L
        for ((step, time) in times.withIndex()) {
            val began = System.nanoTime()
            val much = NOISE[time]
            val less = times.getOrNull(step + 1)?.let { NOISE[it] } ?: 0f
            val calm = 1 / sqrt(much * much + 1)
            known[plan.time] = floatArrayOf(time.toFloat())
            known[plan.canvas] = FloatArray(image.size) { image[it] * calm }
            run(plan.looking, known)
            val found = known.getValue(plan.noise) as FloatArray
            known.keys.retainAll(kept)

            // Most of what is left in is new noise, which lets the model correct what it has done.
            val fresh = if (less == 0f) 0f else min(less, sqrt(less * less * (much * much - less * less)) / much)
            val old = sqrt(less * less - fresh * fresh)
            val more = if (fresh == 0f) null else noise()
            val clear = FloatArray(image.size) { image[it] - much * found[it] }
            for (i in image.indices) image[i] = clear[i] + old * found[i] + if (more == null) 0f else fresh * more[i]
            val looked = System.nanoTime() - began

            // A phone that needs long to show one only shows the first, so that somebody sees soon what it becomes.
            val done = step == steps - 1
            if (done || step == 0 || shown < looked / 3) {
                val start = System.nanoTime()
                val pixels = develop(clear)
                shown = System.nanoTime() - start
                show(pixels, done)
            }
        }
    }

    /** What stays for the next step: the description as the model understood it. */
    private val kept = plan.looking.flatMapTo(HashSet()) { part -> part.inputs.map { it.tensor } } - plan.looking.flatMapTo(HashSet()) { part -> part.outputs.map { it.tensor } }

    private suspend fun run(parts: List<Part>, known: HashMap<String, Any>) {
        for ((n, part) in parts.withIndex()) {
            coroutineContext.ensureActive()
            val same = part.outputs.filter { it.same != null }
            val made = workshop.run(
                part.file, part.signature, part.inputs.associate { it.name to known.getValue(it.tensor) },
                part.outputs.filter { it.same == null }.associate { it.name to it.size }, same.associate { it.name to it.same!! },
            )
            for (port in part.outputs) known[port.tensor] = made[port.name] ?: known.getValue(part.inputs.first { it.name == port.same }.tensor)
            // What nobody needs any more makes room.
            val later = parts.drop(n + 1).flatMapTo(HashSet()) { next -> next.inputs.map { it.tensor } }
            for (input in part.inputs) if (input.tensor !in later && input.tensor !in kept) known.remove(input.tensor)
        }
    }

    /** Turns what the model works with, which is eight times smaller, into an image that people can see. */
    private suspend fun develop(clear: FloatArray): Pixels {
        coroutineContext.ensureActive()
        // The model has its four layers one after the other, and this file has them side by side for each point.
        val points = FloatArray(clear.size)
        for (layer in 0 until DEPTH) for (i in 0 until SIDE * SIDE) points[i * DEPTH + layer] = Developer.held(clear[layer * SIDE * SIDE + i])
        val light = workshop.run(Developer.FILE, Developer.SIGNATURE, mapOf(Developer.IN to points), mapOf(Developer.OUT to SIZE * SIZE * 3)).getValue(Developer.OUT)
        val colours = IntArray(SIZE * SIZE)
        IntStream.range(0, SIZE).parallel().forEach { row ->
            for (i in row * SIZE until (row + 1) * SIZE) {
                fun part(n: Int) = (light[i * 3 + n] * 255 + 0.5f).toInt().coerceIn(0, 255)
                colours[i] = 0xFF shl 24 or (part(0) shl 16) or (part(1) shl 8) or part(2)
            }
        }
        return Pixels(SIZE, SIZE, colours)
    }

    companion object {
        /** Four look much better than one, and more than four hardly change anything. */
        const val STEPS = 4
        const val SIZE = 512
        private const val SIDE = SIZE / 8
        private const val DEPTH = 4

        /** How much noise there is in an image at each of the 1,000 moments that the model learned. */
        private val NOISE = FloatArray(1_000).also { noise ->
            var left = 1.0
            for (i in noise.indices) {
                val step = sqrt(0.00085) + (sqrt(0.012) - sqrt(0.00085)) * i / 999
                left *= 1 - step.pow(2)
                noise[i] = sqrt((1 - left) / left).toFloat()
            }
        }
    }
}
