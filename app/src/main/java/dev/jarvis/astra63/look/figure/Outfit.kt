package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.core.looks.Look
import dev.jarvis.astra63.core.looks.Wear
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos

/** The colours of some dots as the shaders get them. Another coat comes over them from the top down. Those that are not [there] only come with a coat. */
internal class Paint(private val gl: Gl, private val many: Int, each: Int = 1, there: Boolean = true) {
    private val step = each * Colours.BYTES
    private val now: ByteBuffer = ByteBuffer.allocateDirect(many * step).put(Colours.plain(many, each, there).bytes).apply { flip() }
    private val buffer = gl.buffer(now)
    private var next: Colours? = null
    private var done = 0
    private var turned = 0

    /** To put beside the other numbers of the dots. With [copies] they are for each copy of something. */
    fun source(copies: Boolean = false) = Source(buffer, step, NAMES.take(step / Colours.BYTES).mapIndexed { i, name -> Input(name, 4, Input.Kind.UByte, i * Colours.BYTES, true) }, copies)

    fun take(colours: Colours) {
        next = colours
        done = 0
    }

    /** Lets them come down to [height], and moves on those that never rest. [time] goes round once for each 1. */
    fun move(height: Float, time: Float) {
        val next = next ?: return
        val from = done
        while (done < next.many && next.heights[done] > height) copy(next, next.down[done++])
        var changed = done > from
        if (next.turns && done > 0) {
            // A few of them each time, so that it costs next to nothing. The eye sees a flow.
            repeat(done / SHARE + 1) {
                turned = (turned + 1) % done
                val i = next.down[turned]
                for (k in 0 until next.each) next.turn(i * next.each + k, time)
                copy(next, i)
            }
            changed = true
        }
        if (changed) gl.change(buffer, now)
    }

    private fun copy(from: Colours, i: Int) {
        for (k in i * step until (i + 1) * step) now.put(k, from.bytes[k])
    }

    /** The colour that dot [i] has instead of its own, or null when it has that. */
    fun over(i: Int, colour: FloatArray, light: Float = 1f) {
        val amount = ((now.get(i * step + 3).toInt() and 255) - 1).coerceAtLeast(0) / 254f
        for (k in 0..2) colour[k] += ((now.get(i * step + k).toInt() and 255) / 255f * light - colour[k]) * amount
    }

    /** Dot [i] isn't there. */
    fun gone(i: Int) = now.get(i * step + 3).toInt() == 0

    companion object {
        private val NAMES = listOf("dye", "dye2")
        private const val SHARE = 24
    }
}

/**
 * What someone has on, and how large he is. Nothing about it jumps: colours come over him from the top down, clothes gather
 * from the air around him, and sizes change softly. A new wish halfway goes on from what there is.
 */
internal class Outfit(private val gl: Gl, files: Files, private val body: Body, private val paints: List<Paint>) {
    private val shader by lazy { Shader(gl, files, "form", *Shape.INPUTS.map { it.name }.toTypedArray()) }
    private val dials = Dials()
    private val slots = ArrayList<Slot>()
    private val place = Place()
    private val part = Place()

    /** What he was given last. */
    var look = Look()
        private set

    /** Where the colours have come to, from 1 at the top to -1 at the bottom. */
    private var height = DONE
    private var time = 0f

    private val dots = Limb(5f, 1f)
    private val bright = Limb(5f)
    private val clear = Limb(5f)
    private val size = Limb(5f, 1f)
    private val wide = Limb(5f, 1f)
    private val tall = Limb(5f, 1f)
    private val roll = Limb(4.2f)
    private val above = Limb(5f)
    private val dense = Limb(5f)
    private var high = 1f
    private var light = false

    /** How much larger than ever his nose and ears are. */
    private val nose = Limb(6f)
    private val ears = Limb(6f)

    /** How wide his dots are, as a share of what they always were, and how large he is that way: to each side, upwards and to the front. */
    val fill get() = dots.at
    val across get() = size.at * wide.at * fits
    val up get() = size.at * tall.at * fits
    val deep get() = size.at * fits

    /** How much he stands before something light, where the gaps between dots are seen more. */
    val pale get() = dense.at

    /** How much of what is behind him shows through him. */
    val clearer get() = clear.at

    /** How far he is turned round, up to standing on his head. */
    val turned get() = roll.at

    /** He gets smaller and goes down a little when he wears something high, so that all of it can be seen. */
    private val fits get() = 2 / (2 + above.at)
    val down get() = above.at / 2 * fits * cos(roll.at)

    /** Something about him is changing. Colours that never rest don't count, so he still holds still after a while. */
    val busy get() = height > DONE || slots.any { it.flying } || !settled()
    val dressed get() = slots.any { it.at > 0 }

    private fun goals() = listOf(
        dots to look.dots, bright to look.shine - 1, clear to 1 - (if (light) look.cover.coerceAtLeast(SEEN) else look.cover), size to look.size, wide to look.wide, tall to look.tall,
        roll to if (look.flipped) PI.toFloat() else 0f, above to (high - FREE).coerceAtLeast(0f), nose to look.nose - 1, ears to look.ears - 1, dense to if (light) 1f else 0f,
    )

    private fun settled() = goals().all { (limb, goal) -> abs(limb.at - goal) < 0.003f }

    /** Puts [coat] on him. It comes at once when nobody would see it change. */
    fun wear(coat: Coat, atOnce: Boolean) {
        look = coat.look
        high = coat.high
        light = coat.light
        paints.zip(coat.colours) { paint, colours -> paint.take(colours) }
        height = if (atOnce) DONE else -DONE
        for (slot in slots) slot.stays = coat.worn.any { it.wear == slot.worn?.wear }
        for (worn in coat.worn) {
            val same = slots.find { it.stays && it.worn?.wear == worn.wear }
            // What he has on already stays, but more or less of it may lie under something else now.
            if (same != null) same.take(worn, same.at) else (slots.find { !it.stays && it.at <= 0 } ?: Slot().also { slots += it }).take(worn, if (atOnce) 1f else 0f)
        }
        if (atOnce) {
            for (slot in slots) if (!slot.stays) slot.at = 0f
            for ((limb, goal) in goals()) limb.at = goal
            for (paint in paints) paint.move(height, time)
        }
    }

    fun move(dt: Float, still: Boolean) {
        if (!still) time += dt * ROUNDS
        if (height > DONE) height = if (still) DONE else (height - dt * SWEEP).coerceAtLeast(DONE)
        for (paint in paints) paint.move(height, time)
        for ((limb, goal) in goals()) if (still) limb.at = goal else limb.go(goal, dt)
        for (slot in slots) slot.move(dt, still)
    }

    /** What the shaders of his own dots have to know. */
    fun tell(dials: Dials) {
        dials.set("brighter", bright.at)
        dials.set("clearer", clearer)
        dials.set("dense", dense.at)
        dials.set("nosed", nose.at)
        dials.set("eared", ears.at)
    }

    /** Draws what he wears on his head, which is at [head]. [there] is how much of him there is, and [sinks] how far his jaw has gone down and from where, in his own units. */
    fun draw(eye: Eye, head: Place, there: Float, now: Float, detail: Float, sinks: Float, lips: Float, pixel: Float, ratio: Float) {
        if (!dressed || there <= 0) return
        tell(dials)
        dials.set("t", now)
        dials.set("pixel", pixel)
        dials.set("ratio", ratio)
        dials.set("beam", 99f)
        dials.set("w", 0f, 0f, 0f, 0f)
        dials.of("tint", 3)
        dials.set("pose", 1f, 0f, 1f, 0f)
        place.set(head, part.set(0f, 0f, 0f, wide = body.reach))
        gl.blend(true)
        gl.depth(test = true, write = true)
        for (slot in slots) {
            val worn = slot.worn ?: continue
            val be = slot.at * ramp(there, 0.45f, 1f)
            if (be <= 0) continue
            dials.set("gather", 0.3f * ramp(be, 0f, 0.12f))
            dials.set("be", be)
            dials.set("fill", worn.apart * WIDTH * (1 + 0.35f * dense.at) * wider(detail) * dots.at.coerceIn(0.7f, 1.2f))
            dials.set("sinks", if (worn.talks) sinks / body.reach else 0f, lips / body.reach)
            shader.use(dials, eye, place)
            gl.draw(Gl.Shape.Points, slot.layout, 0, (worn.many * detail).toInt())
        }
    }

    /** Room for one garment. It is used again for another one. */
    private inner class Slot {
        var worn: Worn? = null
        var layout = 0
        var stays = false
        var at = 0f
        private var buffer = 0
        val flying get() = if (stays) at < 1 else at > 0

        fun take(worn: Worn, at: Float) {
            val old = this.worn
            this.worn = worn
            this.at = at
            stays = true
            if (old?.wear == worn.wear && old.many == worn.many) return
            if (layout == 0) {
                buffer = gl.buffer(worn.bytes)
                layout = gl.layout(listOf(Source(buffer, Shape.STRIDE, Shape.INPUTS)))
            } else gl.change(buffer, worn.bytes)
        }

        fun move(dt: Float, still: Boolean) {
            at = if (still) (if (stays) 1f else 0f) else (at + (if (stays) dt / COMES else -dt / GOES)).coerceIn(0f, 1f)
        }
    }

    private companion object {
        const val DONE = -1.6f

        /** How far the colours come down in a second. */
        const val SWEEP = 3.4f

        /** How often colours that move go round in a second. */
        const val ROUNDS = 0.10f

        /** So far up he may reach before he has to make room. */
        const val FREE = 1.1f

        /** At least so much of him stays before something light. Of a ghost made of light dots nothing would be left there. */
        const val SEEN = 0.45f

        /** How wide the dots of clothes are, as a share of the way to the next one. They touch each other, so that he can hardly be seen through them. */
        const val WIDTH = 1.3f
        const val COMES = 0.95f
        const val GOES = 0.55f
    }
}
