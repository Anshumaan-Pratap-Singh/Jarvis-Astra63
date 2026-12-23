package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.core.looks.Dye
import dev.jarvis.astra63.core.looks.Garment
import dev.jarvis.astra63.core.looks.Look
import dev.jarvis.astra63.core.looks.Part
import dev.jarvis.astra63.core.looks.Pattern
import dev.jarvis.astra63.core.looks.Spot as WornOn
import dev.jarvis.astra63.core.looks.Wear
import dev.jarvis.astra63.core.looks.blend
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Where on someone a garment belongs: the middle of its spot, and how long the units of the garment are there. */
internal class Fit(val x: Float, val y: Float, val z: Float, val wide: Float, val tall: Float = wide, val deep: Float = wide)

/**
 * What a tailor has to know about someone.
 *
 * @property ears How far his ears are from the middle, in the units of his eyes.
 * @property reach So many of his own units are 1 for what he wears.
 * @property scalp The top of his bare head, or null when it is as wide as a hat.
 * @property skull What nobody can look through, though he is only made of dots.
 */
internal class Body(val fits: Map<WornOn, Fit>, val ears: Double, val reach: Float, private val skull: Fit, private val scalp: Fit? = null) {
    fun fit(garment: Garment) = scalp?.takeIf { garment === Garment.BALD || garment === Garment.UNDER_CROWN } ?: fits.getValue(garment.spot)

    /** Whoever looks at a surface at [at] that faces [way] would have to look through his head. */
    fun hides(at: FloatArray, way: FloatArray): Boolean {
        val x = (at[0] - skull.x) / skull.wide
        val y = (at[1] - skull.y) / skull.tall
        val z = (at[2] - skull.z) / skull.deep
        val a = way[0] / skull.wide
        val b = way[1] / skull.tall
        val c = way[2] / skull.deep
        val out = x * x + y * y + z * z - 1
        val towards = a * x + b * y + c * z
        return out < 0 || towards < 0 && towards * towards > out * (a * a + b * b + c * c)
    }
}

/**
 * What someone looks like in a [look], worked out for each of his own dots. That takes longer than a frame, so another
 * thread does it, and the stage puts it on him when it is ready.
 *
 * @property high How far up he reaches with all that he wears, where 1 is as far as he does without it.
 * @property light He stands before something light.
 */
internal class Coat(val look: Look, val colours: List<Colours>, val worn: List<Worn>, val high: Float, val light: Boolean) {
    constructor(look: Look, ground: Int, colours: List<Colours>, worn: List<Worn>, high: (Float) -> Float) :
        this(look, colours, worn, worn.maxOfOrNull { high(it.high) } ?: 1f, light(ground) > PALE)

    companion object {
        /** What is brighter than this is a light background. */
        const val PALE = 0.30f
    }
}

/** One garment on someone, as the shader "form" reads it. [talks] says that its lower part goes with his jaw. */
internal class Worn(val wear: Wear, val bytes: ByteBuffer, val many: Int, val apart: Float, val high: Float, val talks: Boolean)

/** One dot while its colour is worked out. */
internal class Dab {
    /** Where it is, as shares of his size. */
    var x = 0f
    var y = 0f

    /** How bright its own colour is, when 1 is usual for its part. */
    var shade = 1f

    /** What of him it belongs to, or null when it keeps its colour whatever he looks like. */
    var part: Part? = Part.All

    /** False when it is taken off, or lies under something that he wears. */
    var there = true

    fun anew() {
        shade = 1f
        part = Part.All
        there = true
    }
}

/** The colours of some dots, [each] for every one of them. Each colour is four bytes: red, green, blue, and how much of it there is. 0 means that the dot is gone, and 1 that it has the colour that it always had. */
internal class Colours(val many: Int, val each: Int = 1) {
    val bytes = ByteArray(many * each * BYTES)

    /** The dots from the top down, and how high each of these is. */
    var down = IntArray(0)
    var heights = FloatArray(0)

    /** What it takes to move the colours on, if they move: for each dot which of the [dyes] it has, and x, y, luck and shade. */
    private var dyes = emptyList<Dye>()
    private var which = ByteArray(0)
    private var places = FloatArray(0)

    /** How far each dye reaches: from left to right, and from bottom to top. */
    private var edges = emptyMap<Part, FloatArray>()
    val turns get() = which.isNotEmpty()

    /** Gives dot [i] the colour that it has at [time], where once round is 1. */
    fun turn(i: Int, time: Float) {
        val dye = dyes.getOrNull(which[i].toInt()) ?: return
        put(i, dye.at(places[i * 4], places[i * 4 + 1], places[i * 4 + 2], time), places[i * 4 + 3])
    }

    private fun put(i: Int, rgb: Int, shade: Float) {
        for (k in 0..2) bytes[i * BYTES + k] = ((rgb shr (16 - 8 * k) and 255) * shade).toInt().coerceIn(0, 255).toByte()
        bytes[i * BYTES + 3] = -1
    }

    companion object {
        const val BYTES = 4

        /** All of them as they always were, or not [there] at all. */
        fun plain(many: Int, each: Int = 1, there: Boolean = true) = Colours(many, each).also { if (there) for (i in 0 until many * each) it.bytes[i * BYTES + 3] = 1 }

        /**
         * Colours [many] dots as [look] wants them. [read] says about each what there is to know. The colours of a [Dye] go
         * over all the dots that have it, or as far as they do in [like]. [ground] is what is behind him, from which he has
         * to stand out.
         */
        fun of(look: Look, many: Int, ground: Int, each: Int = 1, like: Colours? = null, read: (Int, Dab) -> Unit): Colours {
            val out = Colours(many, each)
            val all = many * each
            val keys = look.dyes.keys.toList()
            // Eyes, teeth and the background only change when they are spoken of.
            val of = Part.entries.map { part -> keys.indexOf(part).let { if (it >= 0 || part in OWN) it else keys.indexOf(Part.All) } }
            val dyes = keys.map { part -> look.dyes.getValue(part).clear(ground).let { if (part == Part.Eyes && it.colours.size == 2 && it.pattern == Pattern.Mixed) it.copy(pattern = Pattern.Halves) else it } }
            val which = ByteArray(all)
            val places = FloatArray(all * 4)
            val edges = keys.map { like?.edges?.get(it) ?: floatArrayOf(9f, -9f, 9f, -9f) }
            val dab = Dab()
            val heights = FloatArray(many)
            for (i in 0 until all) {
                dab.anew()
                read(i, dab)
                if (i % each == 0) heights[i / each] = dab.y
                val part = dab.part
                val dye = if (!dab.there) GONE else if (part == null) -1 else of[part.ordinal]
                which[i] = dye.toByte()
                places[i * 4] = dab.x
                places[i * 4 + 1] = dab.y
                places[i * 4 + 2] = scattered(i, STEP_B, 0.41)
                places[i * 4 + 3] = dab.shade
                if (dye < 0 || like?.edges?.containsKey(keys[dye]) == true) continue
                val edge = edges[dye]
                edge[0] = min(edge[0], dab.x); edge[1] = max(edge[1], dab.x); edge[2] = min(edge[2], dab.y); edge[3] = max(edge[3], dab.y)
            }
            out.edges = keys.zip(edges).filter { (_, edge) -> edge[0] <= edge[1] }.toMap()
            out.dyes = dyes
            out.which = which
            out.places = places
            for (i in 0 until all) {
                val dye = which[i].toInt()
                if (dye < 0) {
                    out.bytes[i * BYTES + 3] = if (dye == GONE) 0 else 1
                    continue
                }
                val edge = edges[dye]
                for (k in 0..1) places[i * 4 + k] = (places[i * 4 + k] * 2 - edge[k * 2] - edge[k * 2 + 1]) / max(edge[k * 2 + 1] - edge[k * 2], 1e-6f)
                out.turn(i, 0f)
            }
            if (!look.turns) {
                out.dyes = emptyList()
                out.which = ByteArray(0)
                out.places = FloatArray(0)
            }
            val order = LongArray(many) { (((2 - heights[it]) * 1e6f).toLong().coerceIn(0, 1L shl 24) shl 26) or it.toLong() }
            order.sort()
            out.down = IntArray(many) { (order[it] and 0x3ffffff).toInt() }
            out.heights = FloatArray(many) { heights[out.down[it]] }
            return out
        }

        private const val GONE = -2
        private val OWN = setOf(Part.Eyes, Part.Teeth, Part.Room)
    }
}

/** The same colours, each as far from the [ground] behind him as it takes to see him at all. */
private fun Dye.clear(ground: Int): Dye {
    val behind = light(ground)
    return copy(colours = colours.map { colour ->
        // Before white nothing can be lighter, and before black nothing darker.
        val end = if (light(colour) >= behind && contrast(1f, behind) >= LEAST || contrast(0f, behind) < LEAST) 0xFFFFFF else 0
        var share = 0f
        var now = colour
        while (share < 0.6f && contrast(light(now), behind) < LEAST) {
            share += 0.05f
            now = blend(colour, end, share)
        }
        now
    })
}

/** So much brighter than what is behind it, or as much darker, a colour has to be. */
internal const val LEAST = 2.1f

/** How much light a colour sends, from 0 to 1, as the eye counts it. */
internal fun light(rgb: Int): Float {
    fun part(shift: Int) = ((rgb shr shift and 255) / 255f).let { if (it <= 0.04045f) it / 12.92f else ((it + 0.055f) / 1.055f).pow(2.4f) }
    return 0.2126f * part(16) + 0.7152f * part(8) + 0.0722f * part(0)
}

internal fun contrast(a: Float, b: Float) = (max(a, b) + 0.05f) / (min(a, b) + 0.05f)

/** His own dots are finer than those that a garment needs to be known, so it gets so many times more. */
private const val FINE = 2.4f

/** Makes what is in [wear] fit [body]. Nothing of it is seen that lies [under] something else. */
internal fun sewn(wear: Wear, body: Body, under: Under? = null): Worn {
    val garment = wear.garment
    val fit = body.fit(garment)
    val cloud = garment.cloud(wear.dye, body.ears, FINE)
    val out = ByteBuffer.allocateDirect(cloud.size * Shape.STRIDE).order(ByteOrder.nativeOrder())
    val middle = floatArrayOf(fit.x, fit.y, fit.z)
    val long = floatArrayOf(fit.wide, fit.tall, fit.deep)
    val at = FloatArray(3)
    val from = FloatArray(3)
    val way = FloatArray(3)
    var high = -9f
    var many = 0
    for (i in 0 until cloud.size) {
        var size = 0f
        for (k in 0..2) {
            at[k] = middle[k] + cloud.at[i * 3 + k] * long[k]
            way[k] = cloud.ways[i * 3 + k] / long[k]
            size += way[k] * way[k]
        }
        if (body.hides(at, way) || under?.hides(at[0], at[1], at[2]) == true) continue
        for (k in 0..2) at[k] /= body.reach
        size = sqrt(size).coerceAtLeast(1e-9f)
        val luck = scattered(i, STEP_A, 0.17)
        for (k in 0..2) {
            way[k] /= size
            // It gathers from the air around him.
            from[k] = at[k] * (1.25f + 0.35f * luck) + way[k] * 0.12f
        }
        from[1] += 0.18f
        high = max(high, at[1])
        Shape.put(out, many++, at, from, way, cloud.colours[i], cloud.colours[i])
    }
    out.limit(many * Shape.STRIDE)
    return Worn(wear, out, many, cloud.apart * (fit.wide + fit.tall + fit.deep) / 3 / body.reach, high * body.reach, garment.spot == WornOn.Mouth)
}

/** Says of each place on [body] whether something that he wears lies over it. */
internal class Under(wears: List<Wear>, private val body: Body) {
    private val covers = wears.map { body.fit(it.garment) to it.garment.cover(body.ears) }

    private val brim = body.fits.getValue(WornOn.Head).takeIf { wears.any { it.garment.closed } }

    /** It lies under a hat, as his hair does when it stands out farther than the hat is wide. */
    private fun tucked(x: Float, y: Float, z: Float) = brim != null && y > brim.y && hypot((x - brim.x) / brim.wide, (z - brim.z) / brim.deep) < 1.35f

    fun hides(x: Float, y: Float, z: Float) = tucked(x, y, z) || covers.any { (fit, cover) -> cover.over(((x - fit.x) / fit.wide).toDouble(), ((y - fit.y) / fit.tall).toDouble(), ((z - fit.z) / fit.deep).toDouble()) }
}
