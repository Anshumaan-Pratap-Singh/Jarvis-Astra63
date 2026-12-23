package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.core.speaking.Move
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min

/** Everything that the app has asked for. The app writes it at any time, and the stage reads it for each frame. */
internal class Wishes {
    @Volatile var who = ""

    /** idle, hear, think, search, speak or chant. */
    @Volatile var pose = "idle"
    @Volatile var still = false
    @Volatile var mood = 0

    /** Something else needs the phone more. */
    @Volatile var aside = false

    /** In dp: the middle of his room from the top, how far he may reach, and where he fades out. */
    @Volatile var area: FloatArray? = null

    /** Three colours of the background, each as red, green and blue from 0 to 1. */
    @Volatile var sky = FloatArray(9)

    /** Where the upper left corner of the picture is that he turns into. */
    @Volatile var there = FloatArray(2)
}

/** What the stage learns from the phone that it runs on. */
internal interface House {
    val loudness: Float

    /** Six parts of a mouth, the stress of the word and the feeling, or null when nobody knows. */
    val mouth: FloatArray?

    /** The share of his dots that this phone could draw last time, or 0. */
    fun known(who: String): Float
    fun learn(who: String, share: Float)

    /** How many dots of the screen there should be for each dp. */
    fun sharpen(ratio: Float)
    fun tapped()
}

/**
 * The stage on which one of the characters lives. Everything here happens on one thread, which has the graphics chip for itself.
 *
 * He always moves at full speed. A phone that can't draw him in time gives him fewer dots and then a coarser picture.
 */
internal class Theatre(private val gl: Gl, private val files: Files, private val wishes: Wishes, private val house: House) {
    private val cast = HashMap<String, Figure>()
    private var on: Figure? = null
    private var who = ""
    private val feel = Feel()
    private val eye = Eye()
    private val at = Place()
    private val sky = Shader(gl, files, "sky", "position")
    private val field = gl.layout(listOf(gl.floatSource(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f), "position" to 2)))
    private val light = Dials()
    private val swarm = Swarm(gl, files)
    private val work = Work(house)

    private var wide = 1f
    private var high = 1f
    private var pixelsWide = 1
    private var pixelsHigh = 1
    private var now = 0f
    private var show = 0f
    private var fresh = true
    private var middle = 200f
    private var reach = 120f
    private var placed = false

    /** The time of the last frame and of the last thing that happened, in ms. */
    private var last = 0.0
    private var moved = 0.0
    private var steady = false

    private val push = FloatArray(2)
    private var finger = false
    private var touches = false
    private var fingerX = 0f
    private var fingerY = 0f
    private var dragged = 0f

    fun size(pixelsWide: Int, pixelsHigh: Int, wide: Float, high: Float) {
        this.pixelsWide = pixelsWide
        this.pixelsHigh = pixelsHigh
        this.wide = wide
        this.high = high
        eye.shape(wide / high)
    }

    /** Something happened, so he moves again if he was still. */
    fun wake(ms: Double) {
        moved = ms
        last = maxOf(last, ms - 33)
        steady = false
    }

    /**
     * Milliseconds from one frame to the next, when each takes [cost] to draw. A phone that can't even draw the least in
     * time rests half of the time, so that the rest of it can still move.
     */
    fun gap(ms: Double, cost: Double = 0.0) = if (work.calm && cost > 16) cost * 2 else if (!swarm.flying && !finger && (work.calm || gl.apart && works() || wishes.aside || !busy() && ms - moved > QUIET_MS)) 33.3 else 16.6

    /** After a few quiet minutes he holds still, and so he does when the phone shows no animations. */
    fun rests(ms: Double) = swarm.gone || !busy() && (wishes.still || ms - moved > STILL_MS)

    private fun busy(): Boolean {
        val goal = wishes.area
        return finger || feel.acting.busy || swarm.flying || wishes.pose != "idle" || show < 0.98f || who != wishes.who || abs(push[0]) > 0.002f ||
            goal != null && abs(middle - goal[0]) + abs(reach - goal[1]) > 1
    }

    /** Only the background, which is quick, so that nothing has to wait for him. */
    fun curtain() {
        gl.begin(pixelsWide, pixelsHigh)
        backdrop(1f)
        gl.end()
    }

    private fun backdrop(ease: Float) {
        val colours = wishes.sky
        for ((n, name) in listOf("near", "far", "glow").withIndex()) {
            val to = light.of(name, 3)
            for (k in 0..2) to[k] += (colours[n * 3 + k] - to[k]) * ease
        }
        light.set("room", wide, high)
        gl.blend(false)
        gl.depth(test = false, write = false)
        sky.use(light, eye, at)
        gl.draw(Gl.Shape.Strip, field, 0, 4)
    }

    private fun enter() {
        val name = wishes.who
        if (name == who) return
        on = cast.getOrPut(name) {
            when (name) {
                "Iris" -> IrisFigure(gl, files)
                "Plato" -> PlatoFigure(gl, files)
                "Brahma" -> BrahmaFigure(gl, files)
                else -> return
            }
        }
        who = name
        show = if (wishes.still) 1f else 0f
        fresh = true
        feel.turn.fill(0f)
        work.begin(name)
        steady = false
    }

    /** Draws him as he is at [ms]. */
    fun frame(ms: Double, cost: Double = 0.0) {
        if (steady) work.judge(ms - last - gap(ms, cost), if (gl.apart) works() else thinks(), show >= 0.98f)
        steady = true
        val dt = min(0.07, (ms - last) / 1000).coerceAtLeast(0.001).toFloat()
        last = ms
        val still = wishes.still
        enter()
        fun ease(speed: Float) = if (still) 1f else 1 - exp(-dt * speed)
        if (!still) now += dt
        feel.share = work.share
        POSES.forEachIndexed { i, pose -> feel.does[i] += ((if (pose == wishes.pose) 1 else 0) - feel.does[i]) * ease(4.2f) }
        feel.chant += ((if (wishes.pose == "chant") 1 else 0) - feel.chant) * ease(4.2f)
        feel.acting.move(dt)
        listen(dt)
        for (i in 0..1) {
            feel.turn[i] += push[i]
            push[i] *= exp(-dt * 3)
            if (!finger) feel.turn[i] *= exp(-dt * 1.3f)
        }
        feel.poke[2] += ((if (finger && touches) 1 else 0) - feel.poke[2]) * ease(9f)

        // While he is a picture his old place stays, and on the way back he goes straight to the new one.
        val goal = wishes.area
        if (goal != null && !swarm.leaving) {
            val speed = if (!placed) 1f else ease(if (swarm.flying) 14f else 7f)
            middle += (goal[0] - middle) * speed
            reach += (goal[1] - reach) * speed
            placed = true
        }
        swarm.move(dt)
        feel.whole = swarm.left
        show += (1 - show) * ease(4f)
        feel.floor = if (goal == null) -1f else 1 - 2 * goal[2] / high

        gl.begin(pixelsWide, pixelsHigh)
        backdrop(ease(6f))
        val figure = on
        if (figure != null) {
            val unit = 2 * Eye.FAR * Eye.HALF / high
            val size = reach * unit / figure.size * (0.3f + 0.7f * show) * (if (figure.shrinks) feel.whole.coerceAtLeast(0.001f) else 1f)
            at.set(0f, (high / 2 - middle) * unit, 0f, wide = size)
            figure.move(dt, now, feel, fresh)
            fresh = false
            if (feel.whole > 0.01f) figure.draw(eye, at, unit / Eye.FAR, pixelsWide / wide)
        }
        swarm.draw(eye, at, wide, high, middle, reach, wishes.there, pixelsWide / wide)
        gl.end()
    }

    /** The model or the voice needs the processor more than he does. */
    private fun works() = thinks() || wishes.pose == "speak"
    private fun thinks() = wishes.pose == "think" || wishes.pose == "search"

    /** The app listens to the voice and knows the shape of the mouth for each sound. */
    private fun listen(dt: Float) {
        val level = house.loudness
        val talks = wishes.pose == "speak" || wishes.pose == "chant"
        val said = if (talks) house.mouth else null
        for (i in 0..5) {
            // Before the sounds are known, the jaw at least follows the loudness.
            val to = if (said != null) said[i] * (if (i > 0) 1f else 0.55f + 0.45f * min(1f, level * 2.4f)) else if (talks && i == 0) min(0.7f, level * 0.9f) else 0f
            feel.mouth[i] += (to - feel.mouth[i]) * (1 - exp(-dt * (if (said != null) 60 else 14)))
        }
        feel.stress += ((said?.get(6) ?: 0f) - feel.stress) * (1 - exp(-dt * 12))
        val mood = feel.acting.mood ?: said?.get(7)?.toInt()?.takeIf { it > 0 } ?: wishes.mood
        for (i in feel.mood.indices) feel.mood[i] += ((if (i == mood) 1 else 0) - feel.mood[i]) * (1 - exp(-dt * 4))
        feel.level += (level - feel.level) * (1 - exp(-dt * (if (level > feel.level) 24 else 11)))
    }

    /** Comes apart into the dots of a picture, as [dev.jarvis.astra63.visual.Scene.dots] gives them. */
    fun become(packed: ByteArray) {
        val figure = on ?: return
        if (!wishes.still && show > 0.5f) swarm.leave(figure.dots(DOTS), packed)
    }

    fun perform(moves: List<Move>) = feel.acting.ask(moves)

    fun comeBack() = swarm.comeBack(wishes.still)

    // ---- Fingers, in dp ----

    fun down(x: Float, y: Float) {
        finger = true
        dragged = 0f
        push.fill(0f)
        aim(x, y)
    }

    fun drag(x: Float, y: Float) {
        if (!finger) return
        dragged += abs(x - fingerX) + abs(y - fingerY)
        push[0] = (x - fingerX) * 0.0035f
        push[1] = (y - fingerY) * 0.0030f
        aim(x, y)
    }

    fun up(tap: Boolean) {
        if (finger && touches && dragged < 10 && tap) house.tapped()
        finger = false
    }

    private fun aim(x: Float, y: Float) {
        fingerX = x
        fingerY = y
        val size = on?.size ?: return
        val right = (x - wide / 2) / reach
        val up = (middle - y) / reach
        feel.poke[0] = right * size
        feel.poke[1] = up * size
        feel.gaze[0] = right.coerceIn(-1f, 1f)
        feel.gaze[1] = up.coerceIn(-1f, 1f)
        touches = hypot(right, up) < 1.1f
    }

    private companion object {
        val POSES = listOf("idle", "hear", "think", "search", "speak")
        const val QUIET_MS = 45_000
        const val STILL_MS = 180_000
        const val DOTS = 4_500
    }
}

/**
 * How much this phone can draw in time. Only frames that really came late count. The language model takes most of the
 * chip while it thinks, which says nothing about other times, so where he is drawn there too, only the pace changes then.
 */
internal class Work(private val house: House) {
    private var who = ""
    private var full = 1f
    private var most = 1f
    private var sharp = SHARP
    private var late = 0
    private var seen = 0
    private var thought = false

    /** With fewer dots Plato and Brahma have holes in their faces, which looks worse than moving less often. */
    private val least get() = if (who == "Iris") 0.6f else 1f

    /** Even the least was too much, so he moves at half the pace, which looks better than an uneven one. */
    var calm = false
        private set
    val share get() = full

    fun begin(name: String) {
        who = name
        full = house.known(name).let { if (it > 0) it.coerceIn(least, 1f) else 1f }
        most = 1f
        late = 0
        seen = 0
        calm = false
        if (sharp != SHARP) {
            sharp = SHARP
            house.sharpen(sharp)
        }
    }

    /** One frame came [ms] later than it should have. */
    fun judge(ms: Double, thinks: Boolean, whole: Boolean) {
        if (thinks != thought) {
            thought = thinks
            calm = false
            late = 0
            seen = 0
        }
        if (!whole || ms > 1000) return
        seen++
        if (ms > 12) late++
        if (seen < 60 && late < 15) return
        val part = late.toFloat() / seen
        late = 0
        seen = 0
        if (part > 0.2f) less(part, thinks) else if (part < 0.03f && !thinks && full < most) set(min(most, full * 1.12f))
    }

    private fun set(share: Float) {
        full = share
        house.learn(who, share)
    }

    private fun less(part: Float, thinks: Boolean) {
        if (thinks) calm = true
        else if (sharp > CRISP) {
            // Fewer points first, because that takes nothing away from him.
            sharp = CRISP
            house.sharpen(sharp)
        } else if (full > least) {
            // An amount that was once too much isn't tried again, so he doesn't go back and forth over the edge.
            most = (full * 0.9f).coerceAtLeast(least)
            set((full * (if (part > 0.7f) 0.45f else 0.7f)).coerceAtLeast(least))
        } else if (sharp > 1) {
            sharp = 1f
            house.sharpen(sharp)
        } else calm = true
    }

    companion object {
        /** Twice as many points as dp are as sharp as the eye can tell here. */
        const val SHARP = 2f
        private const val CRISP = 1.6f
    }
}

/** His dots while they are neither him nor the picture. */
private class Swarm(private val gl: Gl, files: Files) {
    private val shader = Shader(gl, files, "swarm", "from", "to", "one", "two")
    private val dials = Dials()
    private var buffer = 0
    private var layout = 0
    private var many = 0

    /** 1 while they leave him, -1 while they come back, and 0 when he is himself. */
    private var way = 0
    private var at = 0f

    val flying get() = way != 0 && !gone
    val leaving get() = way > 0

    /** All of them are the picture now, so there is nothing to draw. */
    val gone get() = way > 0 && at >= 1

    /** How much of him is left. */
    val left get() = if (way == 0) 1f else 1 - ramp(at, 0.02f, 0.34f)

    fun leave(mine: FloatArray, packed: ByteArray) {
        val picture = ByteBuffer.wrap(packed).order(ByteOrder.LITTLE_ENDIAN)
        val spots = packed.size / 8
        val n = mine.size / 5
        if (spots == 0 || n == 0) return
        val out = FloatArray(n * 12)
        for (i in 0 until n) {
            val k = (((i * 0.618034 + 0.3) % 1) * spots).toInt() * 8
            out[i * 12] = mine[i * 5]
            out[i * 12 + 1] = mine[i * 5 + 1]
            out[i * 12 + 2] = scattered(i, STEP_A, 0.0)
            out[i * 12 + 3] = picture.getShort(k) / 10f
            out[i * 12 + 4] = picture.getShort(k + 2) / 10f
            out[i * 12 + 5] = scattered(i, STEP_B, 0.0)
            for (c in 0..2) {
                out[i * 12 + 6 + c] = mine[i * 5 + 2 + c]
                out[i * 12 + 9 + c] = (packed[k + 4 + c].toInt() and 255) / 255f
            }
        }
        if (layout == 0) {
            val source = gl.floatSource(out, "from" to 3, "to" to 3, "one" to 3, "two" to 3)
            buffer = source.buffer
            layout = gl.layout(listOf(source))
        } else gl.change(buffer, floats(out))
        many = n
        way = 1
        at = 0f
    }

    fun comeBack(still: Boolean) {
        if (way == 0) return
        way = -1
        if (still) at = 0f
    }

    fun move(dt: Float) {
        if (way == 0) return
        at = (at + way * dt / 1.15f).coerceIn(0f, 1f)
        if (way < 0 && at <= 0) way = 0
    }

    fun draw(eye: Eye, place: Place, wide: Float, high: Float, middle: Float, reach: Float, there: FloatArray, ratio: Float) {
        val see = if (way == 0) 0f else ramp(at, 0f, 0.07f) * (if (way > 0) 1 - ramp(at, 0.88f, 1f) else 1f)
        if (see <= 0) return
        dials.set("me", wide / 2, middle, reach)
        dials.set("there", there[0], there[1])
        dials.set("room", wide, high)
        dials.set("at", at)
        dials.set("see", see)
        dials.set("ratio", ratio)
        gl.blend(true)
        gl.depth(test = false, write = false)
        shader.use(dials, eye, place)
        gl.draw(Gl.Shape.Points, layout, 0, many)
    }
}
