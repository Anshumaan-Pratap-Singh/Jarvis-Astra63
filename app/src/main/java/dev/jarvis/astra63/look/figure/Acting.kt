package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.core.speaking.Feeling
import dev.jarvis.astra63.core.speaking.Gesture
import dev.jarvis.astra63.core.speaking.Move
import dev.jarvis.astra63.core.speaking.PAUSE
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** What he was asked to do with his face, one thing after another, on top of what he does by himself. */
internal class Acting {
    private val next = ArrayDeque<Move>()
    private val kept = BooleanArray(Gesture.entries.size)
    private val weight = FloatArray(Gesture.entries.size)
    private var now: Move? = null

    /** What he does over and over until he is told to stop. */
    private var again: Move? = null
    private var at = 0f

    val busy get() = now != null || next.isNotEmpty() || weight.any { it > 0.01f }

    fun ask(moves: List<Move>) {
        again = null
        // What is left of a long order makes way for the next one.
        if (next.size > 3 || moves.firstOrNull()?.gesture == Gesture.Rest) next.clear()
        next += moves
    }

    fun move(dt: Float) {
        at += dt
        val was = now
        if (was != null && at >= was.seconds) now = null
        if (next.isEmpty()) again?.let(next::add)
        if (now == null && next.isNotEmpty() && (was == null || at >= was.seconds + PAUSE)) {
            val move = next.removeFirst()
            if (move.gesture == Gesture.Rest) kept.fill(false)
            // One face at a time.
            if (move.gesture in FACES) for (face in FACES) kept[face.ordinal] = false
            if (move.keep) if (move.gesture.quick) again = move else kept[move.gesture.ordinal] = true
            now = move
            at = 0f
        } else if (now == null && was != null && next.isNotEmpty()) {
            now = was.takeIf { at < was.seconds + PAUSE }
        }
        val doing = now?.takeIf { at < it.seconds }?.gesture
        for (gesture in Gesture.entries) {
            val i = gesture.ordinal
            val to = if (gesture == doing || kept[i] && !(doing in FACES && gesture in FACES)) 1 else 0
            weight[i] += (to - weight[i]) * (1 - exp(-dt * if (gesture.seconds < 1) 26 else 8))
        }
    }

    private operator fun get(gesture: Gesture) = weight[gesture.ordinal]

    /** From 0 to 1, how far both eyes are shut. */
    val shut get() = maxOf(this[Gesture.Blink], this[Gesture.Shut]).coerceAtMost(1f)

    /** -1 shuts the eye on the left of the screen, and 1 the other one. */
    val wink get() = this[Gesture.Wink] - this[Gesture.WinkOther]
    val wide get() = this[Gesture.Wide]
    val jaw get() = this[Gesture.Mouth]
    val pout get() = this[Gesture.Kiss]
    val smile get() = this[Gesture.Smile] - this[Gesture.Sad] * 0.6f
    val brow get() = this[Gesture.Brows] + this[Gesture.Wide] * 0.5f
    val frown get() = this[Gesture.Stern]
    val sad get() = this[Gesture.Sad]
    val surprised get() = this[Gesture.Surprised]
    val curious get() = this[Gesture.Curious]
    val dance get() = this[Gesture.Dance]
    val jump get() = this[Gesture.Jump]
    val spin get() = this[Gesture.Spin]
    val pitch get() = this[Gesture.Nod] * sin(at * 2 * PI.toFloat() / 0.85f) * 0.17f + (this[Gesture.Down] - this[Gesture.Up]) * 0.24f
    val yaw get() = this[Gesture.Shake] * sin(at * 2 * PI.toFloat() / 0.9f) * 0.30f + (this[Gesture.Right] - this[Gesture.Left]) * 0.42f
    val roll get() = this[Gesture.Tilt] * -0.24f

    /** Where he looks from side to side (0) or up and down (1), when he would look at [own] by himself. */
    fun look(way: Int, own: Float): Float {
        val aside = this[Gesture.Right] - this[Gesture.Left]
        val up = this[Gesture.Up] - this[Gesture.Down]
        val asked = (this[Gesture.Right] + this[Gesture.Left] + this[Gesture.Up] + this[Gesture.Down] + this[Gesture.AtYou]).coerceAtMost(1f)
        return own * (1 - asked) + if (way == 0) aside else up
    }

    /** The feeling that he was asked to show, as the place of a [Feeling]. */
    val mood: Int? get() {
        val doing = now?.gesture
        return (FEELINGS[doing] ?: FEELINGS.entries.firstOrNull { kept[it.key.ordinal] }?.value)?.ordinal
    }

    private companion object {
        val FEELINGS = mapOf(
            Gesture.Smile to Feeling.Happy, Gesture.Sad to Feeling.Sad, Gesture.Surprised to Feeling.Surprised,
            Gesture.Stern to Feeling.Serious, Gesture.Curious to Feeling.Curious,
        )
        val FACES = FEELINGS.keys
    }
}
