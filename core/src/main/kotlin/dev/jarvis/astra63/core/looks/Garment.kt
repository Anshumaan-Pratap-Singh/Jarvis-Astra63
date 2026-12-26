package dev.jarvis.astra63.core.looks

import dev.jarvis.astra63.core.things.Cloud
import dev.jarvis.astra63.core.things.Model

/**
 * Where on a head something is worn. A garment is made for all heads alike: in the units of its place, with x to the
 * right, y up and z to the owner. Whoever wears it knows where that is on his own head and how large.
 */
enum class Spot {
    /** The band of a hat is a ring of radius 1 around 0, and the top of the head is 0.65 above. */
    Head,

    /** 0 is between the eyes, on their surface, and the eyes are 1 to each side. */
    Eyes,

    /** 0 is the tip of the nose, which is 1 wide to each side. */
    Nose,

    /** 0 is where the lips meet, on their surface, and the corners of the mouth are 1 to each side. */
    Mouth,

    /** The ears are 1 to each side. */
    Ears,

    /** 0 is under the chin or the beard, at its front. */
    Neck,
}

/**
 * Something to wear.
 *
 * @property names What it is called, its own name first.
 * @property main The colour that changes when the owner asks for another one.
 * @property pair It is spoken of like "glasses", without "a".
 * @property dots How many it is made of.
 */
class Garment internal constructor(
    vararg names: String, val spot: Spot, val main: Int, val pair: Boolean = false, val dots: Int = 6_000, private val build: Model.(main: Int, ears: Double) -> Unit,
) {
    val names = names.toList()
    val name get() = names.first()

    /** With its article, as in "an eye patch". */
    val spoken get() = if (pair) name else (if (name[0] in "aeiou") "an " else "a ") + name

    internal fun model(ears: Double) = Model { build(main, ears) }

    /** Its dots. [ears] is how far the ears are from the middle, in the units of the eyes. */
    fun cloud(dye: Dye?, ears: Double, share: Float = 1f): Cloud {
        val plain = model(ears).cloud((dots * share).toInt())
        return if (dye == null) plain else plain.dyed(main, dye)
    }

    /** Where it is on a head, so that nothing of that head sticks through it. */
    fun cover(ears: Double): Cover = model(ears).let { model -> Cover { x, y, z -> model.far(x, y, z) < CLOSE } }

    /** It covers the top of the head, so no hair is to be seen above its edge. */
    val closed by lazy { spot == Spot.Head && model(TYPICAL).let { model -> UPWARDS.all { (x, y, z) -> (5..16).any { model.far(x * it / 10, 0.1 + y * it / 10, z * it / 10) < 0 } } } }

    override fun toString() = name

    companion object {
        /** How far apart the ears of most heads are. */
        private const val TYPICAL = 2.8

        /** Straight up, and halfway up to each side. */
        private val UPWARDS = listOf(Triple(0.0, 1.0, 0.0), Triple(0.7, 0.7, 0.0), Triple(-0.7, 0.7, 0.0), Triple(0.0, 0.7, 0.7), Triple(0.0, 0.7, -0.7))

        /** So near to a garment the head under it isn't seen. */
        private const val CLOSE = 0.05

        /** The hair that Brahma has under his crown. Nobody asks for it: it shows when he takes the crown off. */
        val UNDER_CROWN = Garment("hair", spot = Spot.Head, main = 0xEFEBE2, dots = 9_000) { main, _ -> hair(main) }

        /** The top of a head without hair. */
        val BALD by lazy { GARMENTS.first { it.name == "bald cap" } }
    }
}

/** Says of a place, in the units of a garment's spot, whether the garment is there. */
fun interface Cover {
    fun over(x: Double, y: Double, z: Double): Boolean
}

/** The same with [dye] in place of the colour [main], and of all that is nearly that. */
internal fun Cloud.dyed(main: Int, dye: Dye): Cloud {
    if (size == 0) return this
    var reach = 1e-6f; var low = Float.MAX_VALUE; var high = -Float.MAX_VALUE
    for (i in 0 until size) { reach = maxOf(reach, kotlin.math.abs(at[i * 3])); low = minOf(low, at[i * 3 + 1]); high = maxOf(high, at[i * 3 + 1]) }
    val tall = maxOf(high - low, 1e-6f)
    var seed = 7
    return Cloud(at, ways, IntArray(size) { i ->
        seed = seed * 1103515245 + 12345
        val old = colours[i]
        val far = maxOf(kotlin.math.abs((old shr 16 and 255) - (main shr 16 and 255)), kotlin.math.abs((old shr 8 and 255) - (main shr 8 and 255)), kotlin.math.abs((old and 255) - (main and 255)))
        val share = (1 - (far - 18) / 40f).coerceIn(0f, 1f)
        if (share == 0f) old else blend(old, dye.at(at[i * 3] / reach, 2 * (at[i * 3 + 1] - low) / tall - 1, (seed ushr 8 and 0xffff) / 65536f), share)
    }, apart)
}
