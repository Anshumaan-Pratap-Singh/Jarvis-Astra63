package dev.jarvis.astra63.core.images

import dev.jarvis.astra63.core.visual.Pixels
import java.io.Closeable
import java.util.Random
import java.util.stream.IntStream
import kotlin.coroutines.coroutineContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.ensureActive

/** Runs the files of the image model. */
interface Workshop : Closeable {
    /**
     * Runs one file for each of the [inputs], which takes less than running it for one after the other.
     *
     * @param inputs By the names that the file has for them, floats or longs.
     * @param outputs How many numbers each output has that is wanted, by its name.
     * @param same Outputs that are nothing but an input handed on, with the name of that input.
     */
    fun run(file: String, signature: String, inputs: List<Map<String, Any>>, outputs: Map<String, Int>, same: Map<String, String> = emptyMap()): List<Map<String, FloatArray>>
}

/**
 * What moves in an image by itself, for each of the [Brush.SIDE] × [Brush.SIDE] places that the model works with.
 *
 * @property drifts How much of a place goes to the right with the clouds, from 0 to 1.
 * @property changes How much of it changes without going anywhere, as water and fire do.
 * @property far How many places the clouds go from one image to the next.
 * @property much How different the images are where they change, as an angle. At 0.5 the waves are others, and still in the same sea.
 */
class Motion(val drifts: FloatArray, val changes: FloatArray, val far: Int = 1, val much: Double = 0.5)

/**
 * Makes an image from a description with SD-Turbo. It starts from nothing but noise, and in each step the model says what in
 * it is noise. That is taken away and a little less new noise is put in, so the image becomes clearer step by step.
 */
class Brush(private val plan: Plan, private val words: ClipWords, private val workshop: Workshop) {
    /** An image on its way: what the model knows about it, and what it is so far. */
    private class Canvas(val known: HashMap<String, Any>, var image: FloatArray)

    /**
     * The same [seed] and [description] always make the same image, and the same seed with a slightly different description
     * a similar one.
     *
     * @param show Gets the image after each step, and whether it is done. The first ones are rough.
     */
    suspend fun paint(description: String, seed: Long, steps: Int = STEPS, show: suspend (image: Pixels, done: Boolean) -> Unit) {
        paint(description, seed, steps, { _, _ -> }, show)
    }

    /**
     * Makes the image that [paint] makes, and then [count] more that follow it. They show the same place a little later,
     * because they start from what it was after half of its steps.
     *
     * @param motion Looks at the first image and says what moves in it, or null when nothing does. Then there is only the first.
     * @param together So many are in memory at once. More take less time.
     * @param show Gets the first image as [paint] does.
     */
    suspend fun film(description: String, seed: Long, count: Int, together: Int, motion: (Pixels) -> Motion?, show: suspend (image: Pixels, done: Boolean) -> Unit): List<Pixels> {
        var half: Canvas? = null
        // What was put in at each step: how much of it, and the noise itself.
        val fresh = ArrayList<Pair<Float, FloatArray?>>()
        var first: Pixels? = null
        val described = paint(description, seed, STEPS, { canvas, put -> fresh += put; if (fresh.size == HALF) half = Canvas(HashMap(), canvas.image.copyOf()) }) { image, done ->
            if (done) first = image
            show(image, done)
        }
        val moves = motion(checkNotNull(first)) ?: return listOf(first!!)

        // The first two steps decide what is where, so they stay as they were and only move along with the clouds.
        val random = Random(seed xor OTHER)
        fun noise() = FloatArray(SIDE * SIDE * DEPTH) { random.nextGaussian().toFloat() }
        val from = checkNotNull(half).image
        val (much, put) = fresh[HALF - 1]
        val clear = FloatArray(from.size) { from[it] - much * put!![it] }
        val sky = behind(clear, moves.drifts)
        val others = fresh.map { (_, noise) -> noise?.let { noise() to noise() } }
        /** The noise [put] in step [n] for the image after [later] others. */
        fun later(n: Int, put: FloatArray, later: Int): FloatArray {
            // Round a circle that goes through the first noise, so that the last image is as close to the first as to the one before it.
            val (a, b) = others[n]!!
            val turn = 2 * PI * later / (count + 1)
            val c = cos(moves.much)
            val s = sin(moves.much)
            return FloatArray(put.size) { at ->
                val place = at % (SIDE * SIDE)
                val gone = put[shifted(at, later * moves.far)]
                val round = c * (c * put[at] + s * a[at]) + s * (cos(turn) * (s * put[at] - c * a[at]) + sin(turn) * b[at])
                val drifts = moves.drifts[place]
                val changes = moves.changes[place] * (1 - drifts)
                (sqrt((1 - drifts - changes).coerceAtLeast(0f)) * put[at] + sqrt(drifts) * gone + sqrt(changes) * round).toFloat()
            }
        }
        val all = ArrayList<Pixels>().apply { add(first!!) }
        for (group in (1..count).chunked(together.coerceAtLeast(1))) {
            val canvases = group.map { later ->
                val noise = later(HALF - 1, put!!, later)
                Canvas(HashMap(described), FloatArray(clear.size) { at ->
                    val drifts = moves.drifts[at % (SIDE * SIDE)]
                    clear[at] * (1 - drifts) + sky[shifted(at, later * moves.far)] * drifts + much * noise[at]
                })
            }
            for (step in HALF until STEPS) {
                val left = step(canvases, step, STEPS) { n -> fresh[step].second?.let { later(step, it, group[n]) } }
                if (step == STEPS - 1) for (clearest in left) all += develop(clearest)
            }
        }
        return all
    }

    /**
     * What goes past in an image, also where something stands before it. Otherwise a tower would go past with the clouds, and
     * a second one would stand beside it.
     *
     * @param drifts How much of a place goes past.
     */
    private fun behind(image: FloatArray, drifts: FloatArray): FloatArray {
        // Something reaches a little further than it can be seen.
        val open = BooleanArray(SIDE * SIDE) { at -> (max(0, at % SIDE - 1)..min(SIDE - 1, at % SIDE + 1)).all { drifts[at - at % SIDE + it] > 0.9f } }
        val all = image.copyOf()
        for (row in 0 until SIDE) {
            val seen = (0 until SIDE).filter { open[row * SIDE + it] }
            // Low above the ground there may be nothing free, and then it looks as it does a little higher.
            if (seen.isEmpty()) {
                if (row > 0) for (layer in 0 until DEPTH) ((layer * SIDE + row) * SIDE).let { start -> all.copyInto(all, start, start - SIDE, start) }
                continue
            }
            for (column in 0 until SIDE) if (!open[row * SIDE + column]) {
                val left = seen.lastOrNull { it < column } ?: seen.first()
                val right = seen.firstOrNull { it > column } ?: seen.last()
                val share = if (right > left) ((column - left) / (right - left).toFloat()).coerceIn(0f, 1f) else 0f
                for (layer in 0 until DEPTH) {
                    val start = (layer * SIDE + row) * SIDE
                    all[start + column] = image[start + left] * (1 - share) + image[start + right] * share
                }
            }
        }
        return all
    }

    /** The place that lies [by] places to the left. What leaves on one side comes in on the other. */
    private fun shifted(at: Int, by: Int): Int {
        val column = at % SIDE
        return at - column + Math.floorMod(column - by, SIDE)
    }

    /** Returns what the model knows about the description. [put] hears what the image is after each step, and which noise went into it. */
    private suspend fun paint(
        description: String, seed: Long, steps: Int, put: (Canvas, Pair<Float, FloatArray?>) -> Unit, show: suspend (image: Pixels, done: Boolean) -> Unit,
    ): Map<String, Any> {
        val known = HashMap<String, Any>()
        known[plan.words] = words.read(description)
        run(plan.reading, listOf(known))
        val described = HashMap(known)

        val random = Random(seed)
        fun noise() = FloatArray(SIDE * SIDE * DEPTH) { random.nextGaussian().toFloat() }
        val canvas = Canvas(known, noise().also { for (i in it.indices) it[i] *= NOISE[times(steps)[0]] })
        var shown = 0L
        for (step in 0 until steps) {
            val began = System.nanoTime()
            val more = if (step == steps - 1) null else noise()
            val clear = step(listOf(canvas), step, steps) { more }.single()
            put(canvas, fresh(step, steps) to more)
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
        return described
    }

    private fun times(steps: Int) = List(steps) { (1_000 - it * 1_000.0 / steps).roundToInt() - 1 }

    /** How much new noise goes in after a step. Most of what is left in is new, which lets the model correct what it has done. */
    private fun fresh(step: Int, steps: Int): Float {
        val times = times(steps)
        val much = NOISE[times[step]]
        val less = times.getOrNull(step + 1)?.let { NOISE[it] } ?: return 0f
        return min(less, sqrt(less * less * (much * much - less * less)) / much)
    }

    /** One step for all the [canvases]. Returns what the model takes each image to be without its noise. [more] is the new noise for each. */
    private suspend fun step(canvases: List<Canvas>, step: Int, steps: Int, more: (Int) -> FloatArray?): List<FloatArray> {
        val time = times(steps)[step]
        val much = NOISE[time]
        val less = times(steps).getOrNull(step + 1)?.let { NOISE[it] } ?: 0f
        val calm = 1 / sqrt(much * much + 1)
        for (canvas in canvases) {
            canvas.known[plan.time] = floatArrayOf(time.toFloat())
            canvas.known[plan.canvas] = FloatArray(canvas.image.size) { canvas.image[it] * calm }
        }
        run(plan.looking, canvases.map { it.known })
        val fresh = fresh(step, steps)
        val old = sqrt(less * less - fresh * fresh)
        return canvases.mapIndexed { n, canvas ->
            val image = canvas.image
            val found = canvas.known.getValue(plan.noise) as FloatArray
            canvas.known.keys.retainAll(kept)
            val new = more(n)
            val clear = FloatArray(image.size) { image[it] - much * found[it] }
            canvas.image = FloatArray(image.size) { clear[it] + old * found[it] + if (new == null) 0f else fresh * new[it] }
            clear
        }
    }

    /** What stays for the next step: the description as the model understood it. */
    private val kept = plan.looking.flatMapTo(HashSet()) { part -> part.inputs.map { it.tensor } } - plan.looking.flatMapTo(HashSet()) { part -> part.outputs.map { it.tensor } }

    private suspend fun run(parts: List<Part>, known: List<HashMap<String, Any>>) {
        for ((n, part) in parts.withIndex()) {
            coroutineContext.ensureActive()
            val same = part.outputs.filter { it.same != null }
            val made = workshop.run(
                part.file, part.signature, known.map { one -> part.inputs.associate { it.name to one.getValue(it.tensor) } },
                part.outputs.filter { it.same == null }.associate { it.name to it.size }, same.associate { it.name to it.same!! },
            )
            // What nobody needs any more makes room.
            val later = parts.drop(n + 1).flatMapTo(HashSet()) { next -> next.inputs.map { it.tensor } }
            for ((one, given) in known.zip(made)) {
                for (port in part.outputs) one[port.tensor] = given[port.name] ?: one.getValue(part.inputs.first { it.name == port.same }.tensor)
                for (input in part.inputs) if (input.tensor !in later && input.tensor !in kept) one.remove(input.tensor)
            }
        }
    }

    /** Turns what the model works with, which is eight times smaller, into an image that people can see. */
    private suspend fun develop(clear: FloatArray): Pixels {
        coroutineContext.ensureActive()
        // The model has its four layers one after the other, and this file has them side by side for each point.
        val points = FloatArray(clear.size)
        for (layer in 0 until DEPTH) for (i in 0 until SIDE * SIDE) points[i * DEPTH + layer] = Developer.held(clear[layer * SIDE * SIDE + i])
        val light = workshop.run(Developer.FILE, Developer.SIGNATURE, listOf(mapOf(Developer.IN to points)), mapOf(Developer.OUT to SIZE * SIZE * 3)).single().getValue(Developer.OUT)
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
        const val SIDE = SIZE / 8
        private const val DEPTH = 4

        /** After so many steps it is settled what is where in an image. */
        private const val HALF = 2
        private const val OTHER = 0x5DEECE66DL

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
