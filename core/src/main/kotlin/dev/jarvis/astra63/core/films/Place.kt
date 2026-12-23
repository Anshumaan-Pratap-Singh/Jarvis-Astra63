package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.images.Brush
import dev.jarvis.astra63.core.images.Motion
import dev.jarvis.astra63.core.images.Workshop
import dev.jarvis.astra63.core.visual.Pixels
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

// What an image shows as a place that a camera can move in: how far away everything is, and what moves by itself.

private const val SIZE = Brush.SIZE
private const val SIDE = Brush.SIDE
private const val CELL = SIZE / SIDE

/** How far away everything in an image is, worked out by Depth Anything V2. */
class Distance(private val workshop: Workshop) {
    /** For each point of [image] how near it is. Nothing is 0 but the sky, and about 1 is the nearest. */
    fun of(image: Pixels): FloatArray {
        val given = FloatArray(3 * HIGH * WIDE)
        for (y in 0 until HIGH) for (x in 0 until WIDE) {
            // The model wants another shape than the image has.
            val fromX = ((x + 0.5f) * image.columns / WIDE - 0.5f).coerceIn(0f, image.columns - 1f)
            val fromY = ((y + 0.5f) * image.rows / HIGH - 0.5f).coerceIn(0f, image.rows - 1f)
            val colour = image.at(fromX, fromY)
            for (part in 0..2) given[part * HIGH * WIDE + y * WIDE + x] = ((colour shr (16 - 8 * part) and 255) / 255f - USUAL[part]) / SPREAD[part]
        }
        val found = workshop.run(FILE, "serving_default", listOf(mapOf("args_0" to given)), mapOf("output_0" to HIGH * WIDE)).single().getValue("output_0")
        val most = found.copyOf().apply { sort() }[found.size * 99 / 100].coerceAtLeast(1e-3f)
        return FloatArray(image.columns * image.rows) { at ->
            val x = ((at % image.columns + 0.5f) * WIDE / image.columns - 0.5f).coerceIn(0f, WIDE - 1f)
            val y = ((at / image.columns + 0.5f) * HIGH / image.rows - 0.5f).coerceIn(0f, HIGH - 1f)
            (between(found, WIDE, HIGH, x, y) / most).coerceIn(0f, 1f)
        }
    }

    companion object {
        const val FILE = "depth_anything_v2_small_wi8_afp32.tflite"
        private const val WIDE = 686
        private const val HIGH = 518
        private val USUAL = floatArrayOf(0.485f, 0.456f, 0.406f)
        private val SPREAD = floatArrayOf(0.229f, 0.224f, 0.225f)
    }
}

/** The number at a place between those that [of] has, which has [wide] of them in each row. */
internal fun between(of: FloatArray, wide: Int, high: Int, x: Float, y: Float): Float {
    val left = x.toInt().coerceIn(0, wide - 1)
    val top = y.toInt().coerceIn(0, high - 1)
    val right = min(left + 1, wide - 1)
    val below = min(top + 1, high - 1) * wide
    val a = x - left
    val b = y - top
    return (of[top * wide + left] * (1 - a) + of[top * wide + right] * a) * (1 - b) + (of[below + left] * (1 - a) + of[below + right] * a) * b
}

/** The colour at a place between the points of an image. */
private fun Pixels.at(x: Float, y: Float): Int {
    val left = x.toInt().coerceIn(0, columns - 1)
    val top = y.toInt().coerceIn(0, rows - 1)
    val right = min(left + 1, columns - 1)
    val below = min(top + 1, rows - 1)
    val a = x - left
    val b = y - top
    fun part(shift: Int): Int {
        fun of(x: Int, y: Int) = (colours[y * columns + x] shr shift and 255).toFloat()
        return ((of(left, top) * (1 - a) + of(right, top) * a) * (1 - b) + (of(left, below) * (1 - a) + of(right, below) * a) * b + 0.5f).toInt()
    }
    return part(16) shl 16 or (part(8) shl 8) or part(0)
}

/**
 * What moves by itself in an image, point by point.
 *
 * @property drifts The sky, which goes past.
 * @property changes Water and fire, which stay where they are and never look the same.
 * @property fire It flickers, which is much faster than waves.
 */
internal class Moving(val drifts: FloatArray, val changes: FloatArray, val fire: Boolean) {
    val any = drifts.average() > 0.04 || changes.average() > 0.01

    /** The same for the places that the image model works with. */
    fun motion(far: Int): Motion {
        fun small(of: FloatArray) = FloatArray(SIDE * SIDE) { at ->
            var sum = 0f
            for (y in 0 until CELL) for (x in 0 until CELL) sum += of[((at / SIDE) * CELL + y) * SIZE + (at % SIDE) * CELL + x]
            sum / (CELL * CELL)
        }
        return Motion(small(drifts), small(changes), far, if (fire) 0.8 else 0.5)
    }

    /** The [images] as light as the first of them where something moves, or the sky would flicker. */
    fun even(images: List<Pixels>): List<Pixels> {
        fun light(image: Pixels, where: FloatArray) = FloatArray(3) { part ->
            var sum = 0.0
            var all = 1e-6
            for (at in where.indices) if (where[at] > 0) {
                sum += where[at] * (image.colours[at] shr (16 - 8 * part) and 255)
                all += where[at]
            }
            (sum / all).toFloat()
        }
        val masks = listOf(drifts, changes)
        val wanted = masks.map { light(images[0], it) }
        return images.mapIndexed { n, image ->
            if (n == 0) return@mapIndexed image
            val off = masks.mapIndexed { m, mask -> light(image, mask).let { has -> FloatArray(3) { wanted[m][it] - has[it] } } }
            Pixels(image.columns, image.rows, IntArray(image.colours.size) { at ->
                val sky = drifts[at]
                var colour = 0xFF
                for (part in 0..2) colour = colour shl 8 or ((image.colours[at] shr (16 - 8 * part) and 255) + off[0][part] * sky + off[1][part] * (1 - sky) * changes[at] + 0.5f).toInt().coerceIn(0, 255)
                colour
            })
        }
    }

    companion object {
        private val water = Regex("""\b(?:sea|seas|ocean|waves?|water|lake|river|pond|stream|harbou?r|beach|coast|shore|bay|flood|underwater|swimming|sailing|canal|surf(?:ing|er)?)\b""", RegexOption.IGNORE_CASE)
        private val falling = Regex("""\b(?:waterfalls?|fountain|cascade)\b""", RegexOption.IGNORE_CASE)
        private val burning = Regex("""\b(?:fire|campfire|bonfire|fireplace|flames?|burning|candles?|torch(?:es)?|lava|volcano|erupt\w*|blaz(?:e|ing))\b""", RegexOption.IGNORE_CASE)

        /** Looks for it in the [image] that was made from [description], where everything is as [near] as this. */
        fun of(description: String, image: Pixels, near: FloatArray): Moving {
            // A distant wall or wood is nearly as far, but only the sky is so far that most of it has no nearness at all.
            val open = near.count { it < 1e-4f } > near.count { it < FAR } * 0.4f
            val sky = FloatArray(SIZE * SIZE) { if (open && near[it] < SKY && it / SIZE < SIZE * 0.8f) 1f else 0f }
            val changes = FloatArray(SIZE * SIZE)
            if (water.containsMatchIn(description)) ground(near)?.let { (height, slope) ->
                for (at in changes.indices) {
                    val y = (at / SIZE).toFloat() / SIZE
                    if (y > height && abs(near[at] - (slope * (y - height)).coerceAtMost(1f)) < FLAT) changes[at] = 1f
                }
            }
            val fire = burning.containsMatchIn(description)
            val falls = falling.containsMatchIn(description)
            if (fire || falls) for (at in changes.indices) {
                val colour = image.colours[at]
                val red = colour shr 16 and 255
                val blue = colour and 255
                val green = colour shr 8 and 255
                if (fire && red > 190 && red - blue > 90 && green > 70) changes[at] = 1f
                if (falls && min(red, min(green, blue)) > 150 && max(red, max(green, blue)) - min(red, min(green, blue)) < 50 && sky[at] == 0f) changes[at] = 1f
            }
            // What stands still keeps a margin, so that nothing of the other images shows around it.
            return Moving(blurred(calmer(shrunk(grown(sky, 2), 6)), 3), blurred(if (fire) grown(changes, 6) else changes, 5), fire)
        }

        /**
         * Clouds far away hardly move, so the [sky] stands still where it meets the ground. That also holds what is too far
         * away or too thin to be told from it, such as distant mountains or the top of a tower.
         */
        private fun calmer(sky: FloatArray): FloatArray {
            // Where the ground ends in each column, as if there were no towers.
            val ends = IntArray(SIZE) { x -> (SIZE - 1 downTo 0).firstOrNull { sky[it * SIZE + x] > 0f }?.plus(1) ?: 0 }
            fun around(x: Int) = max(0, x - TOWER)..min(SIZE - 1, x + TOWER)
            val low = IntArray(SIZE) { x -> around(x).maxOf { ends[it] } }
            val ground = IntArray(SIZE) { x -> around(x).minOf { low[it] } }
            val all = FloatArray(sky.size)
            for (x in 0 until SIZE) {
                var above = SIZE
                for (y in SIZE - 1 downTo 0) {
                    above = if (sky[y * SIZE + x] == 0f) 0 else above + 1
                    all[y * SIZE + x] = min(smooth(TOWER / 2f, TOWER * 1.5f, above.toFloat()), smooth(HORIZON / 5f, HORIZON.toFloat(), (ground[x] - y).toFloat()))
                }
            }
            return all
        }

        /** Where flat ground begins and how fast it comes nearer from there down, or null when there is none. */
        private fun ground(near: FloatArray): Pair<Float, Float>? {
            var best: Pair<Float, Float>? = null
            var most = SIDE * SIDE / 12
            for (h in 4..17) for (s in 2..20) {
                val height = h / 20f
                val slope = s / 6f
                var fits = 0
                for (y in 0 until SIDE) {
                    val down = (y + 0.5f) / SIDE - height
                    if (down <= 0) continue
                    val flat = (slope * down).coerceAtMost(1f)
                    for (x in 0 until SIDE) if (abs(near[(y * CELL + CELL / 2) * SIZE + x * CELL + CELL / 2] - flat) < FLAT) fits++
                }
                if (fits > most) {
                    most = fits
                    best = height to slope
                }
            }
            return best
        }

        /** So near is what is a long way off, and so near is only the sky. */
        private const val FAR = 0.035f
        private const val SKY = 0.002f

        /** So many points above the ground the sky is as free as further up. */
        private const val HORIZON = 80

        /** What is less than twice as wide as this is a tower. */
        private const val TOWER = 24
        private const val FLAT = 0.07f
    }
}

private fun shrunk(of: FloatArray, by: Int) = spread(of, by) { a, b -> min(a, b) }
internal fun grown(of: FloatArray, by: Int) = spread(of, by) { a, b -> max(a, b) }

private inline fun spread(of: FloatArray, by: Int, pick: (Float, Float) -> Float): FloatArray {
    val across = FloatArray(of.size)
    for (y in 0 until SIZE) for (x in 0 until SIZE) {
        var best = of[y * SIZE + x]
        for (n in max(0, x - by)..min(SIZE - 1, x + by)) best = pick(best, of[y * SIZE + n])
        across[y * SIZE + x] = best
    }
    val all = FloatArray(of.size)
    for (y in 0 until SIZE) for (x in 0 until SIZE) {
        var best = across[y * SIZE + x]
        for (n in max(0, y - by)..min(SIZE - 1, y + by)) best = pick(best, across[n * SIZE + x])
        all[y * SIZE + x] = best
    }
    return all
}

/** Softened over [by] points to each side, twice, which comes close to a soft lens. */
internal fun blurred(of: FloatArray, by: Int): FloatArray {
    var now = of
    repeat(2) {
        for (step in listOf(1, SIZE)) {
            val next = FloatArray(now.size)
            for (line in 0 until SIZE) {
                val start = if (step == 1) line * SIZE else line
                var sum = 0f
                for (n in -by..by) sum += now[start + n.coerceIn(0, SIZE - 1) * step]
                for (n in 0 until SIZE) {
                    // What was added and taken away again leaves a crumb, which may be less than nothing.
                    next[start + n * step] = clamp(sum / (2 * by + 1))
                    sum += now[start + min(n + by + 1, SIZE - 1) * step] - now[start + max(n - by, 0) * step]
                }
            }
            now = next
        }
    }
    return now
}
