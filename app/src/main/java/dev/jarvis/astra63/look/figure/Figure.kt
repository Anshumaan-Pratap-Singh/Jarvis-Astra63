package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.core.looks.Look
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin

/** What he does and feels at this moment. Everything in it changes softly. */
internal class Feel {
    /** How much he waits, hears, thinks, searches and speaks. Together they are 1. */
    val does = FloatArray(5).also { it[0] = 1f }
    val idle get() = does[0]
    val hear get() = does[1]
    val think get() = does[2]
    val search get() = does[3]
    val speak get() = does[4]
    var chant = 0f

    /** How much he waits for what he thinks with to load. He is idle otherwise meanwhile. */
    var load = 0f
    var level = 0f

    /** How loud it was in the last second and a half, the newest first. */
    val heard = FloatArray(BallFigure.HEARD)

    /** Jaw, wide, round, pressed, lip bitten, tongue. */
    val mouth = FloatArray(6)

    /** Calm, happy, sad, surprised, grave, curious, and asleep. */
    val mood = FloatArray(7).also { it[0] = 1f }
    val happy get() = mood[1]
    val sad get() = mood[2]
    val wow get() = mood[3]
    val grave get() = mood[4]
    val curious get() = mood[5]
    val asleep get() = mood[6]
    var stress = 0f

    /** What he was asked to do. */
    val acting = Acting()

    /** 1 is all of him, and 0 is nobody because he is a picture now. */
    var whole = 1f

    /** How many of his dots or fibres the owner wants to see, as a share of all. */
    var detail = 1f
    val gaze = FloatArray(2)

    /** Where a finger touches him, in his own units, and how much. */
    val poke = floatArrayOf(9f, 9f, 0f)

    /** Where he fades out, from -1 at the bottom of the screen to 1 at its top. */
    var floor = -1f

    /** The colour behind him: red, green and blue. */
    val behind = FloatArray(3)
}

/** Someone who can be on the stage. */
internal interface Figure {
    /** How far he reaches from his middle, in his own units. */
    val size: Float

    /** He gets smaller while he comes apart. */
    val shrinks: Boolean get() = false

    /** What he has on. */
    val outfit: Outfit

    /** Works out what he looks like in [look] before something of the colour [ground]. Another thread may ask that while he is being drawn. */
    fun coat(look: Look, ground: Int): Coat

    fun move(dt: Float, now: Float, feel: Feel, fresh: Boolean)

    /** [at] is his middle on the stage. [pixel] is how wide a dp is there for each unit away, and [ratio] how many dots of the screen that is. */
    fun draw(eye: Eye, at: Place, pixel: Float, ratio: Float)

    /** Places and colours all over him, to come apart into: x to the right, y down and z to the owner as shares of his size, then red, green and blue. */
    fun dots(many: Int): FloatArray
}

/** How much wider dots are when only a [share] of them is there, so that he is as bright, and they still stand apart. */
internal fun wider(share: Float) = share.pow(-0.36f)

/** One part of him that moves by itself towards where it should be. */
internal class Limb(private val speed: Float, var at: Float = 0f) {
    fun go(to: Float, dt: Float): Float {
        at += (to - at) * (1 - exp(-dt * speed))
        return at
    }
}

/** Eyes that shut for a moment now and then. */
internal class Blink(private var next: Float, private val least: Float, private val more: Float, private val pace: Float) {
    private var way = 1f

    /** How far they are shut. */
    fun go(dt: Float, now: Float): Float {
        next -= dt
        if (next < 0) {
            next = least + abs(sin(now * 7.7f)) * more
            way = 0f
        }
        way = (way + dt * pace).coerceAtMost(1f)
        return sin(Math.PI.toFloat() * way)
    }
}

/** Mixes one colour for each thing that he can do. */
internal class Tints(vararg colours: Int) {
    private val parts = FloatArray(15) { ((colours[it / 3] shr (16 - it % 3 * 8)) and 255) / 255f }

    fun mix(does: FloatArray, to: FloatArray) {
        for (k in 0..2) {
            to[k] = 0f
            for (i in 0..4) to[k] += parts[i * 3 + k] * does[i]
        }
    }
}
