package dev.jarvis.astra63.core.looks

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/** How the colours of a [Dye] lie over what they colour. */
enum class Pattern(val words: String) {
    Plain("plain"),

    /** From one colour to the next, from top to bottom. */
    Down("fading"),

    /** The same from left to right. */
    Across("sideways"),

    /** The same from the middle outwards. */
    Rings("rings"),

    /** Upright stripes, one colour after another. */
    Stripes("stripes"),

    /** Stripes that lie, once through the colours like a flag, or again and again when there are only two. */
    Bars("bars"),

    /** One colour on each side. */
    Halves("halves"),

    /** Spots of the later colours on the first. */
    Spots("spots"),

    /** Each dot has one of the colours. */
    Mixed("mixed"),
}

/** One or more [colours], each as 0xRRGGBB, and how they lie. */
data class Dye(val colours: List<Int>, val pattern: Pattern = if (colours.size > 1) Pattern.Mixed else Pattern.Plain) {
    constructor(colour: Int) : this(listOf(colour))

    /**
     * The colour of a place: [x] to the right and [y] up, both from -1 to 1 over all that is coloured. [luck] is from 0 to 1
     * and another one for each dot. [time] moves the colours on, and once round is 1.
     */
    fun at(x: Float, y: Float, luck: Float, time: Float = 0f): Int {
        val many = colours.size
        if (many == 1) return colours[0]
        fun step(share: Float) = colours[floor((share + time - floor(share + time)) * many).toInt().coerceIn(0, many - 1)]
        // Rough edges, because a sharp line needs more dots than he has.
        val rough = (luck - 0.5f) * 0.05f
        return when (pattern) {
            Pattern.Plain -> if (time == 0f) colours[0] else along(time, true)
            Pattern.Down -> along((1 - y) / 2 + rough + time, time != 0f)
            Pattern.Across -> along((x + 1) / 2 + rough + time, time != 0f)
            Pattern.Rings -> along(hypot(x, y) * 1.6f + rough + time, true)
            Pattern.Stripes -> step(x * 5f / many + 0.5f / many + rough / many + 8)
            Pattern.Bars -> if (many < 3) step((1 - y) * 5f / many + rough / many) else step(min((1 - y) / 2 + rough / many, 0.9999f).coerceAtLeast(0f))
            Pattern.Halves -> step(min((x + 1) / 2 + rough / 4, 0.9999f).coerceAtLeast(0f))
            Pattern.Spots -> spot(x, y)
            Pattern.Mixed -> step(luck * 0.9999f)
        }
    }

    /** A colour on the way through all of them. [round] comes back to the first after the last. */
    private fun along(share: Float, round: Boolean): Int {
        val at = if (round) (share - floor(share)) * colours.size else share.coerceIn(0f, 1f) * (colours.size - 1)
        val i = at.toInt().coerceIn(0, colours.size - 1)
        return blend(colours[i], colours[if (round) (i + 1) % colours.size else min(i + 1, colours.size - 1)], at - i)
    }

    /** One spot in each square of a net, not quite in its middle. */
    private fun spot(x: Float, y: Float): Int {
        val u = x * SPOTS; val v = y * SPOTS
        for (i in -1..1) for (j in -1..1) {
            val a = floor(u) + i; val b = floor(v) + j
            val near = sin(a * 127.1f + b * 311.7f) * 43758.547f; val other = sin(a * 269.5f + b * 183.3f) * 43758.547f
            val p = near - floor(near); val q = other - floor(other)
            if (hypot(u - a - 0.25f - p * 0.5f, v - b - 0.25f - q * 0.5f) < 0.24f + 0.12f * abs(p - q)) return colours[1 + (p * 7919 % (colours.size - 1)).toInt().coerceIn(0, colours.size - 2)]
        }
        return colours[0]
    }

    override fun toString() = (listOfNotNull(pattern.words.takeIf { pattern != Pattern.Plain }) + colours.map { String.format(java.util.Locale.ROOT, "#%06x", it) }).joinToString(" ")

    companion object {
        private const val SPOTS = 3.4f

        /** Reads what [toString] wrote, or null. */
        fun read(text: String): Dye? {
            val words = text.trim().split(' ')
            val pattern = Pattern.entries.find { it.words == words[0] }
            val colours = (if (pattern == null) words else words.drop(1)).map { it.removePrefix("#").toIntOrNull(16)?.takeIf { rgb -> rgb in 0..0xFFFFFF } ?: return null }
            return if (colours.isEmpty() || colours.size > MOST) null else if (pattern == null) Dye(colours) else Dye(colours, pattern)
        }

        const val MOST = 9
    }
}

/** Between two colours. */
fun blend(a: Int, b: Int, share: Float): Int {
    fun part(shift: Int): Int { val from = a shr shift and 255; return (from + ((b shr shift and 255) - from) * share).toInt().coerceIn(0, 255) shl shift }
    return part(16) or part(8) or part(0)
}

/** How bright a colour looks, from 0 to 1. */
fun brightness(rgb: Int) = (0.299f * (rgb shr 16 and 255) + 0.587f * (rgb shr 8 and 255) + 0.114f * (rgb and 255)) / 255
