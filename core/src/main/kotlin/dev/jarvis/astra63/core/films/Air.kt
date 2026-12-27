package dev.jarvis.astra63.core.films

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** What is in the air of a place, between the camera and what is further away. */
enum class Air(private val count: Int, words: String) {
    Storm(520, "thunder\\w*|lightning|(?:rain ?|sea )?storm\\w*|tempest|hurricane"),
    Snow(420, "snow\\w*|blizzard|winter|arctic|antarctic\\w*|north pole|christmas"),
    Rain(420, "rain(?!bow)\\w*|drizzle|downpour|monsoon"),
    Embers(150, "camp ?fire|bonfire|flames?|burning|on fire|lava|volcan\\w+|dragons?|forge|erupt\\w*"),
    Petals(70, "blossoms?|petals?|cherry trees?|sakura"),
    Leaves(60, "autumn|falling leaves|fall forest"),
    Bubbles(80, "under ?water|coral|reef|aquarium|submarine|deep sea|seabed"),
    Fireflies(60, "firefl(?:y|ies)|enchanted|magic\\w*|fairy|fairies|(?:forest|meadow|garden|woods?) at night|glowing mushrooms"),
    Dust(130, "sunbeams?|sun ?rays?|library|attic|desert|dusty|cave|temple|ruins?|barn|cathedral|golden hour|sunlight|sunny forest|room|workshop");

    private val words = Regex("\\b(?:$words)\\b", RegexOption.IGNORE_CASE)

    /** How bright lightning is after [second], from 0 to 1. */
    internal fun flash(second: Float, seed: Long): Float {
        if (this != Storm) return 0f
        var most = 0f
        for (at in strikes(seed)) {
            val since = second - at
            // It strikes twice, as real lightning mostly does.
            if (since >= 0) most = max(most, max(exp(-since * 9f), if (since > 0.16f) 0.75f * exp(-(since - 0.16f) * 5f) else 0f))
        }
        return if (most < 0.02f) 0f else most
    }

    /**
     * Draws it into a finished picture.
     *
     * @param aside How far something as near as that is moved by the camera.
     * @param near How near the thing is that is seen at a point.
     */
    internal fun draw(second: Float, seed: Long, size: Int, into: IntArray, aside: (Float) -> Float, up: (Float) -> Float, near: (Int, Int) -> Float) {
        val brush = Speck(size, into, near)
        for (n in 0 until count) {
            fun some(k: Int) = chance(seed, n * 16 + k)
            val depth = 0.15f + 0.85f * sqrt(some(0))
            val large = 0.35f + 0.65f * depth
            val sideways = aside(depth)
            val upwards = up(depth)
            /** From 0 to 1 and round again, with a margin on both sides. */
            fun round(value: Float) = (value - kotlin.math.floor(value)) * 1.2f - 0.1f
            when (this) {
                Rain, Storm -> {
                    val x = round(some(1) + second * (if (this == Storm) 0.35f else 0.08f) * large) + sideways
                    val y = round(some(2) + second * (1.5f + 0.5f * some(3)) * large) + upwards
                    val length = 0.035f + 0.045f * large
                    brush.streak(x, y, x + length * (if (this == Storm) 0.22f else 0.05f), y + length, 0.0011f * (0.5f + large), depth, 0xD6E4F2, 0.13f + 0.22f * large)
                }
                Snow -> {
                    val x = round(some(1) + second * 0.02f + 0.02f * sin(second * (0.6f + some(4)) + some(5) * 6.3f)) + sideways
                    val y = round(some(2) + second * (0.07f + 0.10f * some(3)) * (0.5f + large)) + upwards
                    brush.flake(x, y, 0.0010f + 0.0052f * large * large * large, depth, 0xF8FBFF, 0.3f + 0.6f * large)
                }
                Embers -> {
                    val age = (some(2) + second * (0.12f + 0.2f * some(3))) % 1f
                    val x = round(some(1) + 0.03f * sin(second * (0.8f + 1.4f * some(4)) + some(5) * 6.3f)) + sideways
                    val glow = (1 - age) * (0.6f + 0.4f * sin(second * (7 + 9 * some(6)) + n))
                    brush.glow(x, 1.05f - 0.95f * age + upwards, 0.0012f + 0.0022f * large, depth, 0xFF9A3C, glow)
                }
                Petals, Leaves -> {
                    val x = round(some(1) + second * (0.03f + 0.03f * some(3)) + 0.04f * sin(second * (0.7f + some(4)) + some(5) * 6.3f)) + sideways
                    val y = round(some(2) + second * (0.05f + 0.06f * some(6)) * (0.5f + large)) + upwards
                    val turn = second * (1.2f + 2 * some(7)) + n
                    val colour = if (this == Petals) listOf(0xFFD3E0, 0xFFC0D4, 0xFFE9EF)[n % 3] else listOf(0xD9792B, 0xB8451F, 0xE0A93A)[n % 3]
                    brush.leaf(x, y, (if (this == Petals) 0.006f else 0.009f) * (0.5f + large), turn * 0.6f, 0.25f + 0.75f * abs(sin(turn)), depth, colour, 0.9f)
                }
                Bubbles -> {
                    val x = round(some(1) + 0.012f * sin(second * (1.5f + some(4)) + some(5) * 6.3f)) + sideways
                    val y = 1.1f - (some(2) + second * (0.06f + 0.09f * some(3))) % 1f * 1.2f + upwards
                    brush.ring(x, y, 0.002f + 0.007f * large * some(6), depth, 0xDDF6FF, 0.55f)
                }
                Fireflies -> {
                    val x = some(1) + 0.06f * sin(second * (0.3f + 0.4f * some(3)) + some(4) * 6.3f) + sideways
                    val y = 0.3f + 0.65f * some(2) + 0.04f * cos(second * (0.4f + 0.4f * some(5)) + some(6) * 6.3f) + upwards
                    brush.glow(x, y, 0.0022f + 0.003f * large, depth, 0xE8FF8A, clamp(sin(second * (0.7f + some(7)) + n) * 1.3f))
                }
                Dust -> {
                    val x = round(some(1) + second * 0.008f + 0.015f * sin(second * 0.4f + some(4) * 6.3f)) + sideways
                    val y = round(some(2) - second * 0.006f + 0.012f * cos(second * 0.5f + some(5) * 6.3f)) + upwards
                    brush.disc(x, y, 0.0009f + 0.0018f * large, depth, 0xFFF3D9, 0.10f + 0.28f * (0.5f + 0.5f * sin(second * (0.5f + some(6)) + n)))
                }
            }
        }
    }

    companion object {
        /** What is in the air of the place that [description] tells of. */
        fun of(description: String): Air? = entries.find { it.words.containsMatchIn(description) }

        /** When lightning strikes in a scene. */
        internal fun strikes(seed: Long): List<Float> = List(4) { 0.9f + it * 3.7f + 1.6f * chance(seed, 9_000 + it) }
    }
}

/** A number from 0 to 1 that is always the same for the same [seed] and [n]. */
internal fun chance(seed: Long, n: Int): Float {
    var mixed = seed * 0x5DEECE66DL + n * -0x61c8864680b583ebL
    mixed = (mixed xor (mixed ushr 30)) * -0x40a7b892e31b1a47L
    mixed = (mixed xor (mixed ushr 27)) * -0x6b2fb644ecceee15L
    return ((mixed xor (mixed ushr 31)) ushr 40).toFloat() / (1 shl 24)
}

/** Puts small things into a picture, where nothing nearer is in the way. Places and sizes are shares of its side. */
private class Speck(private val size: Int, private val into: IntArray, private val near: (Int, Int) -> Float) {
    private inline fun each(left: Float, top: Float, right: Float, bottom: Float, depth: Float, act: (at: Int, x: Float, y: Float) -> Unit) {
        val middleX = ((left + right) / 2 * size).toInt()
        val middleY = ((top + bottom) / 2 * size).toInt()
        if (middleX !in 0 until size || middleY !in 0 until size || near(middleX, middleY) > depth + 0.05f) return
        for (y in max(0, (top * size).toInt() - 1)..min(size - 1, (bottom * size).toInt() + 1))
            for (x in max(0, (left * size).toInt() - 1)..min(size - 1, (right * size).toInt() + 1)) act(y * size + x, (x + 0.5f) / size, (y + 0.5f) / size)
    }

    private fun lay(at: Int, colour: Int, share: Float) {
        if (share > 0.004f) into[at] = mixed(into[at], colour, share)
    }

    /** How much of a point lies inside, when its edge is [by] away. */
    private fun edge(by: Float) = clamp(by * size + 0.5f)

    fun disc(x: Float, y: Float, radius: Float, depth: Float, colour: Int, share: Float) =
        each(x - radius, y - radius, x + radius, y + radius, depth) { at, px, py -> lay(at, colour, share * edge(radius - hypot(px - x, py - y))) }

    /** Softer than a disc, because it is out of the camera's focus. */
    fun flake(x: Float, y: Float, radius: Float, depth: Float, colour: Int, share: Float) =
        each(x - radius, y - radius, x + radius, y + radius, depth) { at, px, py -> lay(at, colour, share * smooth(0f, 1f, 1.15f - hypot(px - x, py - y) / radius) * min(1f, radius * size / 0.9f)) }

    fun ring(x: Float, y: Float, radius: Float, depth: Float, colour: Int, share: Float) = each(x - radius, y - radius, x + radius, y + radius, depth) { at, px, py ->
        val from = hypot(px - x, py - y)
        val shine = clamp(1 - hypot(px - x + radius * 0.35f, py - y + radius * 0.35f) / (radius * 0.4f))
        lay(at, colour, share * max(edge(radius - from) * edge(from - radius * 0.72f), shine))
    }

    /** A small light, with its shine around it. */
    fun glow(x: Float, y: Float, radius: Float, depth: Float, colour: Int, share: Float) {
        if (share <= 0) return
        val wide = radius * 5
        each(x - wide, y - wide, x + wide, y + wide, depth) { at, px, py ->
            val from = hypot(px - x, py - y) / radius
            val light = share * (exp(-from * from * 1.2f) + 0.30f * exp(-from * from * 0.12f))
            var sum = 0xFF
            for (shift in intArrayOf(16, 8, 0)) sum = sum shl 8 or min(255, (into[at] shr shift and 255) + ((colour shr shift and 255) * light).toInt())
            into[at] = sum
        }
    }

    fun leaf(x: Float, y: Float, radius: Float, turn: Float, narrow: Float, depth: Float, colour: Int, share: Float) = each(x - radius, y - radius, x + radius, y + radius, depth) { at, px, py ->
        val along = (px - x) * cos(turn) + (py - y) * sin(turn)
        val across = (py - y) * cos(turn) - (px - x) * sin(turn)
        val from = hypot(along, across / (0.55f * narrow))
        lay(at, mixed(colour, 0x3A1C10, 0.25f * (1 - narrow)), share * edge((radius - from) * 0.6f))
    }

    fun streak(x: Float, y: Float, toX: Float, toY: Float, wide: Float, depth: Float, colour: Int, share: Float) = each(min(x, toX), y, max(x, toX), toY, depth) { at, px, py ->
        val along = clamp((py - y) / (toY - y))
        val from = abs(px - (x + (toX - x) * along))
        lay(at, colour, share * edge(wide - from) * sin(along * PI.toFloat()))
    }
}
