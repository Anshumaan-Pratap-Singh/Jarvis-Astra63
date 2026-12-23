package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.core.looks.Look
import dev.jarvis.astra63.core.looks.blend
import dev.jarvis.astra63.core.speaking.Move
import dev.jarvis.astra63.core.things.Cloud
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Everything that the app has asked for. The app writes it at any time, and the stage reads it for each frame. */
internal class Wishes {
    @Volatile var who = ""

    /** idle, hear, think, search, speak or chant. */
    @Volatile var pose = "idle"
    @Volatile var still = false
    @Volatile var mood = 0

    /** Something else needs the phone more. */
    @Volatile var aside = false

    /** He holds still when he has nothing to do, because something else on the screen moves. */
    @Volatile var rests = false

    /** What the owner wants to draw him. */
    @Volatile var drawsOn = WorksOn.Automatic

    /** How much of him the owner wants to see, as a share of all his dots. */
    @Volatile var detail = 1f

    /** What each character should look like, by name. */
    @Volatile var looks = emptyMap<String, Look>()

    /** What his dots should be instead of him, if anything. */
    @Volatile var form: Cloud? = null

    /** In dp: the middle of his room from the top, how far he may reach, where he fades out, and how far right of the middle of the screen he is. */
    @Volatile var area: FloatArray? = null

    /** The colours of the background as [SKY] names them, each as red, green and blue from 0 to 1. */
    @Volatile var sky = FloatArray(SKY.size * 3)

    /** The light of the background is round him, or else it falls from above. */
    @Volatile var round = true

    /** The colours of the lines that stream past him, as [Air.DYES] names them. */
    @Volatile var air = FloatArray(Air.DYES.size * 3)

    /** The lines keep quiet above the first of these and below the second, in dp from the top, because there are words. */
    @Volatile var words = floatArrayOf(0f, 0f)

    /** The button to talk, round which lines part too: its middle from the top, half its width and half its height, in dp. */
    @Volatile var talk: FloatArray? = null

    /** Where the upper left corner of the picture is that he turns into. */
    @Volatile var there = FloatArray(2)
}

/** What a background is made of: where the light falls on it, its other end, the light from below, and what lies between the ends. */
internal val SKY = listOf("near", "far", "glow", "mid", "late")

/** What the stage learns from the phone that it runs on. */
internal interface House {
    val loudness: Float

    /** Six parts of a mouth, the stress of the word and the feeling, or null when nobody knows. */
    val mouth: FloatArray?

    /** The voice doesn't work where he is drawn. */
    val alone: Boolean
    fun tapped()
}

/**
 * The stage on which one of the characters lives. Everything here happens on one thread, which has the graphics chip for itself.
 *
 * He always has all of his dots, and they are always as sharp. On a phone that can't draw him in time he moves less often.
 *
 * @param later Does something on another thread, so that he can go on moving meanwhile.
 */
internal class Theatre(private val gl: Gl, private val files: Files, private val wishes: Wishes, private val house: House, private val later: (() -> Unit) -> Unit = { it() }) {
    private val cast = HashMap<String, Figure>()

    /** What each of them was last asked to look like. */
    private val fittings = HashMap<Figure, Fitting>()
    private var on: Figure? = null
    private var who = ""
    private var face = ""
    private val feel = Feel()
    private val eye = Eye()
    private val at = Place()
    private val sky = Shader(gl, files, "sky", "position")
    private val field = gl.layout(listOf(gl.floatSource(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f), "position" to 2)))
    private val light = Dials()
    private val air = Air(gl, files)
    private val swarm = Swarm(gl, files)
    private val shape = Shape(gl, files)
    private var formed: Cloud? = null
    private val tints = Tints(0xffffff, 0x58f2d4, 0xc9a2ff, 0xffe066, 0xffd9a0)
    private val tint = FloatArray(3)
    private val work = Work()

    private var wide = 1f
    private var high = 1f
    private var pixelsWide = 1
    private var pixelsHigh = 1
    private var now = 0f
    private var show = 0f
    private var fresh = true
    private var middle = 200f
    private var reach = 120f
    private var beside = 0f
    private var placed = false

    /** The time of the last frame and of the last thing that happened, in ms. */
    private var last = 0.0
    private var moved = 0.0
    private var steady = false

    /** How far a finger turns what he has become. Himself nobody turns. */
    private val push = FloatArray(2)

    /** Where the finger is from the middle of the screen, and how much it holds on. */
    private val held = FloatArray(3)
    private val words = FloatArray(2)
    private val talk = FloatArray(4)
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
     * Milliseconds from one frame to the next, when each takes [cost] to draw. A phone that needs longer than that rests
     * half of the time, so that the rest of it can still move.
     */
    fun gap(ms: Double, cost: Double = 0.0) = when {
        cost > 16 -> max(SLOW, cost * 2)
        work.calm || wishes.aside || gl.apart && (!house.alone && wishes.pose == "speak" || !busy() && ms - moved > QUIET_MS) -> SLOW
        else -> QUICK
    }

    /** Something else draws him now, so what is known about the pace no longer holds. */
    fun changed() = work.begin()

    /** After a few quiet minutes he holds still, and so he does when the phone shows no animations. */
    fun rests(ms: Double) = swarm.gone || !busy() && (wishes.still || wishes.rests || ms - moved > STILL_MS)

    private fun busy(): Boolean {
        val goal = wishes.area
        val dresses = on?.let { it.outfit.busy || (fittings[it]?.look ?: Look()) != (wishes.looks[who] ?: Look()) || fittings[it]?.coat != null } == true
        return finger || dresses || feel.acting.busy || swarm.flying || shape.flying || wishes.form !== formed || wishes.pose != "idle" || show < 0.98f || who != wishes.who || abs(push[0]) > 0.002f ||
            goal != null && abs(middle - goal[0]) + abs(reach - goal[1]) + abs(beside - goal[3]) > 1
    }

    /** Only the background, which is quick, so that nothing has to wait for him. */
    fun curtain() {
        settle(1f)
        gl.begin(pixelsWide, pixelsHigh)
        backdrop(1f)
        gl.end()
    }

    private fun backdrop(ease: Float) {
        val colours = wishes.sky
        for ((n, name) in SKY.withIndex()) {
            val to = light.of(name, 3)
            for (k in 0..2) to[k] += (colours[n * 3 + k] - to[k]) * ease
        }
        light.set("room", wide, high)
        light.set("amid", wide / 2 + beside, middle, reach.coerceAtLeast(40f), light.of("amid", 4)[3].let { it + ((if (wishes.round) 1 else 0) - it) * ease })
        gl.blend(false)
        gl.depth(test = false, write = false)
        sky.use(light, eye, at)
        gl.draw(Gl.Shape.Strip, field, 0, 4)
    }

    /** The lines behind him, and round the button to talk. */
    private fun stream(dt: Float, ease: Float, still: Boolean) {
        air.dyes(wishes.air, ease)
        val share = 0.3f + 0.7f * show
        air.move(dt, feel.level, feel.think + feel.search, still, if (face.isEmpty()) who else "Plato")
        air.begin(wide, high, pixelsWide / wide, held)
        val close = 1 - ramp(reach / (wide * HOME), 0.72f, 1f)
        air.behind(eye, at, beside, high / 2 - middle, reach * share, wide, close, high / 2 - words[1], high / 2 - words[0], share, now, feel.hear)
        if (talk[3] > 0.01f) air.round(eye, at, 0f, high / 2 - talk[0], talk[1], talk[2], wide, talk[3])
    }

    /** Moves everything by [ease] of its way to where the app wants it now. */
    private fun settle(ease: Float) {
        for (i in 0..1) words[i] += (wishes.words[i] - words[i]) * ease
        val to = wishes.talk
        // It fades where it is, and the next one comes out at its own place.
        for (i in 0..2) if (to != null) talk[i] += (to[i] - talk[i]) * if (talk[3] < 0.01f) 1f else ease
        talk[3] += ((if (to == null) 0 else 1) - talk[3]) * ease
    }

    /** Lets the character in whom the app wants to see now. Call it before each frame. */
    fun enter() {
        val name = wishes.who
        val whose = wishes.looks[name]?.face.orEmpty()
        if (name == who && whose == face) return
        // With somebody's face he is that head, whoever he was before.
        on = cast.getOrPut(whose.ifEmpty { name }) {
            Head.ALL[whose]?.let { PlatoFigure(gl, files, it) } ?: when (name) {
                "Iris" -> IrisFigure(gl, files)
                "Plato" -> PlatoFigure(gl, files)
                "Brahma" -> BrahmaFigure(gl, files)
                else -> return
            }
        }
        who = name
        face = whose
        show = if (wishes.still) 1f else 0f
        fresh = true
        work.begin()
        steady = false
    }

    /** Gives [figure] the look that the app wants him to have, as soon as it is worked out. */
    private fun dress(figure: Figure) {
        val look = wishes.looks[who] ?: Look()
        val sky = wishes.sky
        val ground = (0..2).fold(0) { all, k -> all shl 8 or ((sky[k] * NEAR + sky[3 + k] * (1 - NEAR)) * 255).toInt().coerceIn(0, 255) }
        val old = fittings[figure]
        if (old == null && look.plain) return
        val now = if (old != null && old.look == look && old.ground == ground) old else Fitting(look, ground).also { new ->
            fittings[figure] = new
            later { new.coat = figure.coat(look, ground) }
        }
        now.coat?.let {
            figure.outfit.wear(it, atOnce = wishes.still || show < 0.7f)
            now.coat = null
        }
    }

    /** A look on its way to someone. */
    private class Fitting(val look: Look, val ground: Int) {
        @Volatile var coat: Coat? = null
    }

    /** Where he is, on himself, what the screen has so far to the right and up of his middle, both as shares of his reach. */
    private fun onHim(right: Float, up: Float): Pair<Float, Float> {
        val outfit = on?.outfit ?: return right to up
        val a = cos(outfit.turned)
        val b = sin(outfit.turned)
        val high = up + outfit.down
        return (a * right + b * high) / outfit.across to (a * high - b * right) / outfit.up
    }

    /** Places all over him as they are on the screen now. See [Figure.dots]. */
    private fun dots(figure: Figure, many: Int): FloatArray {
        val outfit = figure.outfit
        val a = cos(outfit.turned)
        val b = sin(outfit.turned)
        return figure.dots(many).also {
            for (i in it.indices step Shape.SPOT) {
                val x = it[i] * outfit.across
                val y = -it[i + 1] * outfit.up
                it[i] = a * x - b * y
                it[i + 1] = outfit.down - b * x - a * y
            }
        }
    }

    /** Draws him as he is at [ms]. */
    fun frame(ms: Double, cost: Double = 0.0) {
        if (steady && show >= 0.98f) work.judge(ms - last - gap(ms, cost), cost)
        steady = true
        val dt = min(0.07, (ms - last) / 1000).coerceAtLeast(0.001).toFloat()
        last = ms
        val still = wishes.still
        fun ease(speed: Float) = if (still) 1f else 1 - exp(-dt * speed)
        if (!still) now += dt
        POSES.forEachIndexed { i, pose -> feel.does[i] += ((if (pose == wishes.pose) 1 else 0) - feel.does[i]) * ease(4.2f) }
        feel.chant += ((if (wishes.pose == "chant") 1 else 0) - feel.chant) * ease(4.2f)
        feel.acting.move(dt)
        listen(dt)
        for (i in 0..1) {
            push[i] *= exp(-dt * 3)
            held[i] = if (i == 0) fingerX - wide / 2 else high / 2 - fingerY
        }
        held[2] += ((if (finger) 1 else 0) - held[2]) * ease(9f)
        feel.poke[2] += ((if (finger && touches) 1 else 0) - feel.poke[2]) * ease(9f)

        // While he is a picture his old place stays, and on the way back he goes straight to the new one.
        val goal = wishes.area
        if (goal != null && !swarm.leaving) {
            val speed = if (!placed) 1f else ease(if (swarm.flying) 14f else 7f)
            middle += (goal[0] - middle) * speed
            reach += (goal[1] - reach) * speed
            beside += (goal[3] - beside) * speed
            settle(speed)
            placed = true
        }
        val form = wishes.form
        if (form !== formed && (form == null || show > 0.6f)) {
            formed = form
            form(form)
        }
        swarm.move(dt)
        shape.move(dt, push, finger, still)
        feel.whole = min(swarm.left, shape.left)
        feel.detail = wishes.detail
        show += (1 - show) * ease(4f)
        feel.floor = if (goal == null) -1f else 1 - 2 * goal[2] / high

        gl.begin(pixelsWide, pixelsHigh)
        backdrop(ease(6f))
        stream(dt, ease(6f), still)
        val figure = on
        val unit = 2 * Eye.FAR * Eye.HALF / high
        if (figure != null) {
            val size = reach * unit / figure.size * (0.3f + 0.7f * show) * (if (figure.shrinks) feel.whole.coerceAtLeast(0.001f) else 1f)
            dress(figure)
            val outfit = figure.outfit
            outfit.move(dt, still)
            at.set(beside * unit, (high / 2 - middle - outfit.down * reach) * unit, 0f, turnZ = outfit.turned, wide = size * outfit.across, tall = size * outfit.up, deep = size * outfit.deep)
            for (k in 0..2) feel.behind[k] = light.of("near", 3)[k] * NEAR + light.of("far", 3)[k] * (1 - NEAR)
            figure.move(dt, now, feel, fresh)
            fresh = false
            if (feel.whole > 0.01f) figure.draw(eye, at, unit / Eye.FAR, pixelsWide / wide)
        }
        tints.mix(feel.does, tint)
        shape.draw(eye, feel, now, tint, beside * unit, (high / 2 - middle) * unit, reach * unit * (0.3f + 0.7f * show), unit / Eye.FAR, pixelsWide / wide)
        swarm.draw(eye, at, wide, high, wide / 2 + beside, middle, reach, wishes.there, pixelsWide / wide)
        gl.end()
    }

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
        if (!wishes.still && show > 0.5f) swarm.leave(dots(figure, DOTS), packed)
    }

    fun perform(moves: List<Move>) = feel.acting.ask(moves)

    fun comeBack() = swarm.comeBack(wishes.still)

    /** His dots become [cloud], and stay it until they are told to be him again with null. */
    fun form(cloud: Cloud?) {
        val figure = on
        if (cloud == null || cloud.size == 0 || figure == null) shape.comeBack(wishes.still) else shape.become(cloud, dots(figure, FORMED), wishes.still)
    }

    // ---- Fingers, in dp ----

    fun down(x: Float, y: Float) {
        finger = true
        dragged = 0f
        push.fill(0f)
        air.drop(x - wide / 2, high / 2 - y)
        aim(x, y)
    }

    fun drag(x: Float, y: Float) {
        if (!finger) return
        dragged += abs(x - fingerX) + abs(y - fingerY)
        push[0] = (x - fingerX) * 0.0035f
        push[1] = (y - fingerY) * 0.0030f
        air.stroke(x - wide / 2, high / 2 - y, x - fingerX, fingerY - y)
        aim(x, y)
    }

    fun up(tap: Boolean) {
        if (finger && touches && dragged < 10 && tap) house.tapped()
        finger = false
    }

    /** Follows a finger with his eyes that touches something else on the screen, until it is lifted. */
    fun watch(x: Float, y: Float, down: Boolean) {
        finger = down
        if (!down) return
        aim(x, y)
        touches = true
    }

    private fun aim(x: Float, y: Float) {
        fingerX = x
        fingerY = y
        val size = on?.size ?: return
        val (right, up) = onHim((x - wide / 2 - beside) / reach, (middle - y) / reach)
        feel.poke[0] = right * size
        feel.poke[1] = up * size
        feel.gaze[0] = right.coerceIn(-1f, 1f)
        feel.gaze[1] = up.coerceIn(-1f, 1f)
        touches = hypot(right, up) < 1.1f
    }

    private companion object {
        val POSES = listOf("idle", "hear", "think", "search", "speak")
        const val QUICK = 16.6
        const val SLOW = 33.3
        const val QUIET_MS = 45_000
        const val STILL_MS = 180_000
        const val DOTS = 4_500

        /** At home he reaches this far to both sides, as a share of the width of the screen. */
        const val HOME = 0.455f

        /** So much of what is behind him has the first colour of the background. */
        const val NEAR = 0.7f

        /** From so many places on him the dots come that form something. */
        const val FORMED = 24_000
    }
}

/**
 * How often he can move on this phone. When frames keep coming late he moves half as often, because an even pace looks
 * better than an uneven one, and after a while he tries again. Nothing is ever taken away from him instead: up to
 * 0.4.6-preview7 a phone that was busy for a moment, as it is right after the app has opened, left him with a coarser
 * picture for good, and the owner saw that dots were missing.
 */
internal class Work {
    private var late = 0
    private var seen = 0
    private var good = 0
    private var patience = FIRST_PATIENCE

    var calm = false
        private set

    fun begin() {
        late = 0
        seen = 0
        good = 0
        calm = false
        patience = FIRST_PATIENCE
    }

    /** One frame came [ms] later than it should have, and each takes about [cost] to draw. */
    fun judge(ms: Double, cost: Double) {
        if (ms > 1000) return
        seen++
        if (ms > 12) late++
        if (seen < 60 && late < 15) return
        val part = late.toFloat() / seen
        late = 0
        seen = 0
        if (!calm) {
            if (part < 0.2f && cost < 13) return
            calm = true
            good = 0
        } else if (part > 0.05f || cost > 10) {
            good = 0
        } else if (++good >= patience) {
            calm = false
            // Each time that it was too early he waits longer.
            patience = min(patience * 2, 60)
        }
    }

    private companion object {
        /** In groups of 60 frames, which are two seconds each. */
        const val FIRST_PATIENCE = 3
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
        val n = mine.size / Shape.SPOT
        if (spots == 0 || n == 0) return
        val out = FloatArray(n * 12)
        for (i in 0 until n) {
            val k = (((i * 0.618034 + 0.3) % 1) * spots).toInt() * 8
            val m = i * Shape.SPOT
            out[i * 12] = mine[m]
            out[i * 12 + 1] = mine[m + 1]
            out[i * 12 + 2] = scattered(i, STEP_A, 0.0)
            out[i * 12 + 3] = picture.getShort(k) / 10f
            out[i * 12 + 4] = picture.getShort(k + 2) / 10f
            out[i * 12 + 5] = scattered(i, STEP_B, 0.0)
            for (c in 0..2) {
                out[i * 12 + 6 + c] = mine[m + 3 + c]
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

    fun draw(eye: Eye, place: Place, wide: Float, high: Float, across: Float, middle: Float, reach: Float, there: FloatArray, ratio: Float) {
        val see = if (way == 0) 0f else ramp(at, 0f, 0.07f) * (if (way > 0) 1 - ramp(at, 0.88f, 1f) else 1f)
        if (see <= 0) return
        dials.set("me", across, middle, reach)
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
