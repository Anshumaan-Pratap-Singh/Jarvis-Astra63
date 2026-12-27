package dev.jarvis.astra63.core.films

import dev.jarvis.astra63.core.images.Brush
import dev.jarvis.astra63.core.visual.Pixels
import java.util.stream.IntStream
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** How the camera goes through a place. */
enum class Way { Into, Right, Out, Up, Left, Round }

/** Where the camera is: how far it went to the side and up, and how much nearer. In shares of the image. */
private class Eye(val x: Float, val y: Float, val closer: Float)

private fun Way.at(share: Float): Eye {
    // It is already moving when the scene begins, and slows down a little towards its end.
    val eased = share * 0.65f + share * share * (3 - 2 * share) * 0.35f
    val across = (eased - 0.5f) * 2
    return when (this) {
        Way.Into -> Eye(across * 0.012f, 0.008f * across, 0.30f * eased)
        Way.Out -> Eye(across * -0.012f, 0f, 0.30f * (1 - eased))
        Way.Right -> Eye(across * -0.055f, 0f, 0.06f)
        Way.Left -> Eye(across * 0.055f, 0f, 0.06f)
        Way.Up -> Eye(0f, across * 0.045f, 0.08f)
        Way.Round -> Eye(0.045f * cos(PI.toFloat() * eased), 0.03f * sin(PI.toFloat() * eased), 0.05f + 0.1f * eased)
    }
}

/**
 * One place, filmed with one movement of the camera.
 *
 * @param images The first is the place itself. The sky of each of the others is [far] cells further to the right.
 * @param near For each point of them how near it is.
 * @property seconds How long it lasts.
 */
class Take internal constructor(
    private val images: List<Pixels>, near: FloatArray, private val moving: Moving, private val far: Int, private val way: Way, private val air: Air?, val seconds: Float, private val seed: Long,
) {
    /** Only while it is being drawn, because they take much memory. */
    private var fine: List<Sharp>? = null

    // What is near reaches a little over what is behind it, so that its edge moves with it and not with the sky.
    private val near = blurred(grown(near, 5), 4)
    private val drifts = moving.drifts
    private val changes = moving.changes

    /** How much of the light of a lightning falls on a place. It is softer than the edge of the sky. */
    private val lit = if (air == Air.Storm) blurred(drifts, 24) else drifts
    private val moves = images.size > 1

    /** Forgets what is only needed to draw it. */
    fun rest() {
        fine = null
    }

    /** Draws what the camera sees after [second] into [into], which has [size] × [size] points as 0xAARRGGBB. */
    fun draw(second: Float, size: Int, into: IntArray) {
        val images = fine ?: images.map { finer(it) }.also { fine = it }
        val eye = way.at((second / seconds).coerceIn(0f, 1f))
        val across = (size + GRID - 1) / GRID + 1
        // For a grid of points: where in the image that point is seen, and how near what is there is.
        val seenX = FloatArray(across * across)
        val seenY = FloatArray(across * across)
        val seenNear = FloatArray(across * across)
        rows(across) { row -> for (column in 0 until across) look(eye, column * GRID.toFloat() / size - 0.5f, row * GRID.toFloat() / size - 0.5f, row * across + column, seenX, seenY, seenNear) }

        // The clouds go past once, and what changes in place goes round and round.
        val past = (second / seconds).coerceIn(0f, 1f) * (images.size - 1)
        val cloud = past.toInt().coerceAtMost(max(0, images.size - 2))
        val clouds = past - cloud
        val beat = second / if (moving.fire) 0.14f else 0.85f
        val wave = beat.toInt()
        val waves = beat - wave
        val flash = air?.flash(second, seed) ?: 0f
        val step = far * FINE * Brush.SIZE / Brush.SIDE.toFloat()
        rows(size) { y ->
            val sum = FloatArray(3)
            val row = y / GRID
            val b = (y - row * GRID) / GRID.toFloat()
            for (x in 0 until size) {
                val column = x / GRID
                val a = (x - column * GRID) / GRID.toFloat()
                val at = row * across + column
                fun of(what: FloatArray) = (what[at] * (1 - a) + what[at + 1] * a) * (1 - b) + (what[at + across] * (1 - a) + what[at + across + 1] * a) * b
                val fromX = of(seenX)
                val fromY = of(seenY)
                sum.fill(0f)
                if (!moves) images[0].add(fromX, fromY, 1f, sum) else {
                    val place = (fromY / FINE).toInt().coerceIn(0, Brush.SIZE - 1) * Brush.SIZE + (fromX / FINE).toInt().coerceIn(0, Brush.SIZE - 1)
                    val sky = drifts[place]
                    val alive = changes[place] * (1 - sky)
                    if (sky + alive < 0.995f) images[0].add(fromX, fromY, 1 - sky - alive, sum)
                    if (sky > 0.005f) {
                        images[cloud].add(fromX - clouds * step, fromY, sky * (1 - clouds), sum)
                        images[cloud + 1].add(fromX + (1 - clouds) * step, fromY, sky * clouds, sum)
                    }
                    if (alive > 0.005f) {
                        images[wave % images.size].add(fromX, fromY, alive * (1 - waves), sum)
                        images[(wave + 1) % images.size].add(fromX, fromY, alive * waves, sum)
                    }
                    // Lightning is in the clouds, and lights everything else from there.
                    if (flash > 0) for (part in 0..2) sum[part] += (255 - sum[part]) * flash * (0.25f + 0.5f * lit[place])
                }
                into[y * size + x] = 0xFF shl 24 or (byte(sum[0]) shl 16) or (byte(sum[1]) shl 8) or byte(sum[2])
            }
        }
        air?.draw(second, seed, size, into, { d -> eye.x * (d - STILL) }, { d -> eye.y * (d - STILL) }) { x, y -> seenNear[y / GRID * across + x / GRID] }
    }

    /** What is seen at a point is the nearest thing in the way, so look from near to far. */
    private fun look(eye: Eye, x: Float, y: Float, at: Int, seenX: FloatArray, seenY: FloatArray, seenNear: FloatArray) {
        var beforeGap = -1f
        var before = 1f
        var depth = 1f
        for (n in 0..LOOKS) {
            depth = 1 - n / LOOKS.toFloat()
            val gap = nearAt(eye.fromX(x, depth), eye.fromY(y, depth)) - depth
            if (gap >= 0) {
                // Between the last place in front of it and this one inside it.
                if (n > 0) depth = before + (depth - before) * (-beforeGap / (gap - beforeGap))
                break
            }
            beforeGap = gap
            before = depth
        }
        seenX[at] = eye.fromX(x, depth) * Brush.SIZE * FINE
        seenY[at] = eye.fromY(y, depth) * Brush.SIZE * FINE
        seenNear[at] = depth
    }

    private fun Eye.scale(depth: Float) = EDGE + closer * (0.2f + 0.8f * depth)
    private fun Eye.fromX(x: Float, depth: Float) = (x - this.x * (depth - STILL)) / scale(depth) + 0.5f
    private fun Eye.fromY(y: Float, depth: Float) = (y - this.y * (depth - STILL)) / scale(depth) + 0.5f
    private fun nearAt(x: Float, y: Float) = between(near, Brush.SIZE, Brush.SIZE, (x * Brush.SIZE).coerceIn(0f, Brush.SIZE - 1f), (y * Brush.SIZE).coerceIn(0f, Brush.SIZE - 1f))

    private companion object {
        const val GRID = 2
        const val LOOKS = 24

        /** The image is this much larger than what is seen of it, so that its edge never comes into view. */
        const val EDGE = 1.1f

        /** What is as near as this stays in its place when the camera goes to the side. */
        const val STILL = 0.35f
    }
}

/** So many times larger are the images that a film is made from, because the camera comes close to them. */
internal const val FINE = 2

internal inline fun rows(count: Int, crossinline act: (Int) -> Unit) = IntStream.range(0, count).parallel().forEach { act(it) }

private fun byte(value: Float) = (value + 0.5f).toInt().coerceIn(0, 255)

/** An image as a camera reads it. */
internal class Sharp(val side: Int, val colours: IntArray) {
    /** Adds the colour at a place to [sum], as much of it as [share] says. */
    fun add(x: Float, y: Float, share: Float, sum: FloatArray) {
        val atX = (x - 0.5f).coerceIn(0f, side - 1.001f)
        val atY = (y - 0.5f).coerceIn(0f, side - 1.001f)
        val left = atX.toInt()
        val top = atY.toInt()
        val a = atX - left
        val b = atY - top
        val at = top * side + left
        val one = colours[at]
        val two = colours[at + 1]
        val three = colours[at + side]
        val four = colours[at + side + 1]
        val w1 = (1 - a) * (1 - b) * share
        val w2 = a * (1 - b) * share
        val w3 = (1 - a) * b * share
        val w4 = a * b * share
        sum[0] += (one shr 16 and 255) * w1 + (two shr 16 and 255) * w2 + (three shr 16 and 255) * w3 + (four shr 16 and 255) * w4
        sum[1] += (one shr 8 and 255) * w1 + (two shr 8 and 255) * w2 + (three shr 8 and 255) * w3 + (four shr 8 and 255) * w4
        sum[2] += (one and 255) * w1 + (two and 255) * w2 + (three and 255) * w3 + (four and 255) * w4
    }
}

/** Twice as large, with its edges kept crisp. */
internal fun finer(image: Pixels): Sharp {
    val side = image.columns
    val large = side * FINE
    // Half-way points lie a quarter off, on one side or the other. Four neighbours keep an edge an edge.
    val near = floatArrayOf(-0.0234375f - 0.03f, 0.2265625f - 0.02f, 0.8671875f + 0.09f, -0.0703125f - 0.04f)
    fun weigh(n: Int, k: Int) = if (n % 2 == 0) near[k] else near[3 - k]
    fun first(n: Int) = if (n % 2 == 0) n / 2 - 2 else n / 2 - 1
    val across = Array(3) { FloatArray(large * side) }
    rows(side) { y ->
        for (x in 0 until large) for (part in 0..2) {
            var sum = 0f
            for (k in 0..3) sum += weigh(x, k) * (image.colours[y * side + (first(x) + k).coerceIn(0, side - 1)] shr (16 - 8 * part) and 255)
            across[part][y * large + x] = sum
        }
    }
    val colours = IntArray(large * large)
    rows(large) { y ->
        for (x in 0 until large) {
            var colour = 0xFF
            for (part in 0..2) {
                var sum = 0f
                for (k in 0..3) sum += weigh(y, k) * across[part][(first(y) + k).coerceIn(0, side - 1) * large + x]
                colour = colour shl 8 or byte(sum)
            }
            colours[y * large + x] = colour
        }
    }
    return Sharp(large, colours)
}

internal fun smooth(from: Float, to: Float, value: Float): Float = ((value - from) / (to - from)).coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

internal fun mixed(one: Int, two: Int, share: Float): Int {
    val s = (share.coerceIn(0f, 1f) * 256).toInt()
    val rb = ((one and 0xFF00FF) * (256 - s) + (two and 0xFF00FF) * s ushr 8) and 0xFF00FF
    val g = ((one and 0x00FF00) * (256 - s) + (two and 0x00FF00) * s ushr 8) and 0x00FF00
    return 0xFF shl 24 or rb or g
}

internal fun clamp(value: Float) = min(1f, max(0f, value))
