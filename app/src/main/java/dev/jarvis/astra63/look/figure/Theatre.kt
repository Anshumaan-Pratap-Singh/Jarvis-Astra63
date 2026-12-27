package dev.jarvis.astra63.look.figure

import dev.jarvis.astra63.WorksOn
import dev.jarvis.astra63.core.looks.Look
import dev.jarvis.astra63.core.looks.Part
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
import kotlin.math.roundToInt
import kotlin.math.sin

/** Everything that the app has asked for. The app writes it at any time, and the stage reads it for each frame. */
internal class Wishes {
    @Volatile var who = ""

    /** The two who argue and the one who sums up, in this order, while all of them are on the stage. [who] speaks. Otherwise empty. */
    @Volatile var company = emptyList<String>()

    /** idle, hear, think, search, speak or chant. */
    @Volatile var pose = "idle"
    @Volatile var still = false
    @Volatile var mood = 0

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

    /** The nerves keep quiet above the first of these and below the second, in dp from the top, because there are words. */
    @Volatile var words = floatArrayOf(0f, 0f)

    /** Where the cells of the seven places are: for each one its middle in dp, its size, how much it is lit up and how much of it there is. Null when they are only around him. */
    @Volatile var cells: FloatArray? = null

    /** How much of the fine web behind everything there is, from 0 to 1. */
    @Volatile var web = 1f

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

    /** A picture with fewer points than his place has is stretched to fill it. */
    val stretches: Boolean get() = false
    fun tapped()
}

/**
 * One of those who are on the stage.
 *
 * @param feel What he goes on with when he takes the place of another.
 */
private class Actor(val name: String, val face: String, val figure: Figure, val feel: Feel, tone: Int) {
    /** How far he has come in. */
    var show = 0f
    var fresh = true

    /** How far he is from the middle of the place for all of them, to the right and up in dp, his share of its size, and his share of the dots. */
    val seat = FloatArray(4)
    var seated = false

    /** The colour of his nerves, and how far they have grown. */
    val own = parts(tone)
    var arms = 0f
}

/**
 * The stage on which one of the characters lives, or all three while they argue. Everything here happens on one thread, which has the graphics chip for itself.
 *
 * He always has all of his dots, and they are always as sharp. On a phone that can't draw him in time he moves less often.
 *
 * @param later Does something on another thread, so that he can go on moving meanwhile.
 */
internal class Theatre(private val gl: Gl, private val files: Files, private val wishes: Wishes, private val house: House, private val later: (() -> Unit) -> Unit = { it() }) {
    private val cast = HashMap<Pair<String, String>, Figure>()

    /** What each of them was last asked to look like. */
    private val fittings = HashMap<Figure, Fitting>()

    /** Everybody who is here. The one who has the word comes last. */
    private val actors = ArrayList<Actor>()
    private val front get() = actors.lastOrNull()
    private val on get() = front?.figure
    private val who get() = front?.name.orEmpty()
    private val show get() = front?.show ?: 0f
    private val nobody = Feel()
    private val feel get() = front?.feel ?: nobody
    private val goal = FloatArray(4)
    private val eye = Eye()
    private val at = Place()
    private val sky = Shader(gl, files, "sky", "position")
    private val field = gl.layout(listOf(gl.floatSource(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f), "position" to 2)))
    private val light = Dials()
    private val nerves = Nerves(gl, files)
    private val swarm = Swarm(gl, files)
    private val shape = Shape(gl, files)
    private var formed: Cloud? = null
    private val tints = Tints(0xffffff, 0x9fe4ff, 0xc9a2ff, 0xffe066, 0xffe6c4)
    private val tint = FloatArray(3)
    private val work = Work()

    private var wide = 1f
    private var high = 1f
    /** The points of his layer, and those that are drawn. */
    private var fullWide = 1
    private var fullHigh = 1
    private var pixelsWide = 1
    private var pixelsHigh = 1
    private var now = 0f
    private var middle = 200f
    private var reach = 120f
    private var beside = 0f
    private var placed = false

    /** The time of the last frame, in ms. */
    private var last = 0.0
    private var steady = false

    /** How far a finger turns what he has become. Himself nobody turns. */
    private val push = FloatArray(2)

    private val words = FloatArray(2)

    /** How much of the web there is, and the colour of what is behind the nerves. */
    private var web = 0f
    private val behind = FloatArray(3)
    private val me = FloatArray(3)

    /** The moments since the loudness was written down last. */
    private var beat = 0f
    private var finger = false
    private var touches = false
    private var fingerX = 0f
    private var fingerY = 0f
    private var dragged = 0f

    fun size(pixelsWide: Int, pixelsHigh: Int, wide: Float, high: Float) {
        fullWide = pixelsWide
        fullHigh = pixelsHigh
        this.pixelsWide = pixelsWide
        this.pixelsHigh = pixelsHigh
        this.wide = wide
        this.high = high
        eye.shape(wide / high)
    }

    /** Something happened, so he moves again if he was still. */
    fun wake(ms: Double) {
        last = maxOf(last, ms - 33)
        steady = false
    }

    /**
     * Milliseconds from one frame to the next, when each takes [cost] to draw. He never moves less often than 60 times a
     * second, because the owner wants that whatever else goes on. See [Work] and [Turns] for what happens instead. Only what
     * would keep the processor busy all the time rests between two pictures, or nothing else would get anywhere.
     */
    fun gap(cost: Double = 0.0) = when {
        gl.apart && house.stretches -> if (cost > SLOW && work.coarsest) cost * 1.5 else QUICK
        cost > 16 -> max(SLOW, cost * 2)
        else -> QUICK
    }

    /** How fine he is, as a share of all the points of his layer in each direction. */
    val fine get() = if (!gl.apart || !house.stretches) 1f else if (!house.alone && wishes.pose == "speak") min(work.fine, Work.HALF) else work.fine

    /** Something else draws him now, so what is known about the pace no longer holds. */
    fun changed() = work.begin()

    /** He only holds still when the phone shows no animations. */
    fun rests() = swarm.gone || wishes.still && !busy()

    private fun busy(): Boolean {
        val area = wishes.area
        return finger || feel.acting.busy || swarm.flying || shape.flying || wishes.form !== formed || wishes.pose != "idle" || who != wishes.who || abs(push[0]) > 0.002f ||
            area != null && abs(middle - area[0]) + abs(reach - area[1]) + abs(beside - area[3]) > 1 ||
            actors.size != max(1, wishes.company.size) || actors.any(::changes)
    }

    /** He is still on his way to where he belongs, or to what he should look like. */
    private fun changes(actor: Actor): Boolean {
        val figure = actor.figure
        if (actor.show < 0.98f || figure.outfit.busy || (fittings[figure]?.look ?: Look()) != (wishes.looks[actor.name] ?: Look()) || fittings[figure]?.coat != null) return true
        place(actor)
        return abs(actor.seat[0] - goal[0]) + abs(actor.seat[1] - goal[1]) + abs(actor.seat[2] - goal[2]) * reach > 1
    }

    /** Works out the [goal] of [actor]: the middle and all of the room when he is alone. */
    private fun place(actor: Actor) {
        val place = wishes.company.indexOf(actor.name)
        if (place < 0 || wishes.company.size < 3) {
            goal.fill(1f)
            goal[0] = 0f
            goal[1] = 0f
            return
        }
        val across = min(wide - 2 * abs(beside), reach * 3.9f)
        val large = min(reach * 0.9f, across * 0.28f)
        val side = if (place == 0) -1 else 1
        val speaks = actor === front
        val sumsUp = front?.name == wishes.company[2]
        val size: Float
        when {
            // Those who argue stand side by side, and the one who listens steps back a little.
            place < 2 && !sumsUp -> {
                size = if (speaks) large else large * 0.8f
                goal[0] = side * across * if (speaks) 0.21f else 0.265f
                goal[1] = -reach * if (speaks) 0.08f else 0.06f
            }
            // The third one watches from above, between them, and comes down to the middle at the end.
            place == 2 && !sumsUp -> {
                size = min(reach * 0.32f, across * 0.105f)
                goal[0] = 0f
                goal[1] = min(reach * 1.02f - size, large * 0.95f)
            }
            place == 2 -> {
                size = min(reach * 0.78f, across * 0.235f)
                goal[0] = 0f
                goal[1] = 0f
            }
            else -> {
                size = min(reach * 0.6f, across * 0.17f)
                goal[0] = side * across * 0.375f
                goal[1] = 0f
            }
        }
        goal[2] = size / reach
        // Together they have about as many dots as one of them alone.
        goal[3] = if (speaks) 0.65f else if (place == 2) 0.2f else if (sumsUp) 0.35f else 0.5f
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

    /** The nerves behind everybody, and the cells of the places. */
    private fun tissue(dt: Float, still: Boolean) {
        val whom = front
        for (k in 0..2) behind[k] = light.of("mid", 3)[k] * 0.5f + light.of("late", 3)[k] * 0.5f
        nerves.begin(wide, high, pixelsWide / wide, now, whom?.feel ?: nobody, behind, words)
        me[0] = wide / 2 + beside
        me[1] = middle
        me[2] = reach / BALL
        // The words may lie beside him, where the screen is wide.
        nerves.move(dt, now, wishes.cells, max(beside * 2, 0f) to wide - 2 * abs(beside), words, floatArrayOf(me[0], me[1], reach), still)
        nerves.web(wide, high, now, whom?.own ?: KNOT, KNOT, web * 0.34f)
        // Among three there is no one for them to belong to.
        nerves.places(now, me, whom?.own ?: KNOT, whom?.feel ?: nobody, pixelsWide / wide, if (wishes.company.isEmpty() && whom?.figure is BallFigure) show else 0f)
    }

    /** Moves everything by [ease] of its way to where the app wants it now. */
    private fun settle(ease: Float) {
        for (i in 0..1) words[i] += (wishes.words[i] - words[i]) * ease
        web += (wishes.web - web) * ease
    }

    private fun faceOf(name: String) = wishes.looks[name]?.face.orEmpty()

    /** Lets the characters in whom the app wants to see now. Call it before each frame. */
    fun enter() {
        val name = wishes.who
        val company = wishes.company
        val old = front
        if (old?.name != name || old.face != faceOf(name)) {
            val next = actors.find { it.name == name && it.face == faceOf(name) } ?: actor(name, old?.feel.takeIf { company.isEmpty() }) ?: return
            // Whoever is alone here makes room at once. Of several, each goes on his way.
            if (company.isEmpty() && next !in actors) actors.clear()
            actors.remove(next)
            actors += next
            work.begin()
            steady = false
        }
        // One at a time, because it takes a moment to read what they are made of.
        val missing = company.find { one -> actors.none { it.name == one && it.face == faceOf(one) } } ?: return
        actors.add(0, actor(missing, null) ?: return)
        steady = false
    }

    private fun actor(name: String, feel: Feel?): Actor? {
        val whose = faceOf(name)
        // With somebody's face he is that head, whoever he was before.
        val figure = cast.getOrPut(name to whose) {
            Head.ALL[whose]?.let { HeadFigure(gl, files, it) } ?: BallFigure(gl, files, Temper.of(name) ?: return null)
        }
        return Actor(name, whose, figure, feel ?: Feel(), Temper.of(name)?.tone ?: 0x6fb2dc).also { if (wishes.still) it.show = 1f }
    }

    /** Gives [actor] the look that the app wants him to have, as soon as it is worked out. */
    private fun dress(actor: Actor) {
        val figure = actor.figure
        val look = wishes.looks[actor.name] ?: Look()
        val sky = wishes.sky
        val ground = (0..2).fold(0) { all, k -> all shl 8 or ((sky[k] * NEAR + sky[3 + k] * (1 - NEAR)) * 255).toInt().coerceIn(0, 255) }
        val old = fittings[figure]
        if (old == null && look.plain) return
        val now = if (old != null && old.look == look && old.ground == ground) old else Fitting(look, ground).also { new ->
            fittings[figure] = new
            later { new.coat = figure.coat(look, ground) }
        }
        now.coat?.let {
            figure.outfit.wear(it, atOnce = wishes.still || actor.show < 0.7f)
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
        if (gl.apart && steady && show >= 0.98f) work.judge(ms - last - gap(cost), cost)
        steady = true
        pixelsWide = (fullWide * fine).roundToInt()
        pixelsHigh = (fullHigh * fine).roundToInt()
        val dt = min(0.07, (ms - last) / 1000).coerceAtLeast(0.001).toFloat()
        last = ms
        val still = wishes.still
        fun ease(speed: Float) = if (still) 1f else 1 - exp(-dt * speed)
        if (!still) now += dt
        for (actor in actors) {
            // The others listen to the one who has the word.
            val does = if (actor === front || wishes.pose == "idle" || wishes.pose == "load") wishes.pose else "hear"
            val feel = actor.feel
            POSES.forEachIndexed { i, pose -> feel.does[i] += ((if (pose == does || i == 0 && does == "load") 1 else 0) - feel.does[i]) * ease(4.2f) }
            feel.load += ((if (does == "load") 1 else 0) - feel.load) * ease(3f)
            feel.chant += ((if (does == "chant") 1 else 0) - feel.chant) * ease(4.2f)
            feel.acting.move(dt)
            listen(actor, dt)
        }
        for (i in 0..1) push[i] *= exp(-dt * 3)
        for (actor in actors) if (actor === front) feel.poke[2] += ((if (finger && touches) 1 else 0) - feel.poke[2]) * ease(9f) else look(actor, ease(5f))

        // While he is a picture his old place stays, and on the way back he goes straight to the new one.
        val area = wishes.area
        if (area != null && !swarm.leaving) {
            val speed = if (!placed) 1f else ease(if (swarm.flying) 14f else 7f)
            middle += (area[0] - middle) * speed
            reach += (area[1] - reach) * speed
            beside += (area[3] - beside) * speed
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
        for (actor in actors) {
            val stays = actor === front || actor.name in wishes.company
            actor.show += ((if (stays) 1 else 0) - actor.show) * ease(if (stays) 4f else 7f)
            place(actor)
            if (stays) for (i in goal.indices) actor.seat[i] += (goal[i] - actor.seat[i]) * if (actor.seated) ease(3.6f) else 1f
            actor.seated = true
            val feel = actor.feel
            feel.whole = if (stays) min(swarm.left, shape.left) else ramp(actor.show, 0.05f, 0.8f)
            feel.detail = wishes.detail * actor.seat[3]
            feel.floor = if (area == null) -1f else 1 - 2 * area[2] / high
        }
        actors.removeAll { it !== front && it.name !in wishes.company && it.show < 0.05f }

        gl.begin(pixelsWide, pixelsHigh)
        backdrop(ease(6f))
        tissue(dt, still)
        for (actor in actors) grow(actor, dt, still)
        val unit = 2 * Eye.FAR * Eye.HALF / high
        // The one who sums up is before the others, whose light reaches far.
        val last = wishes.company.lastOrNull()
        for (actor in actors) if (actor.name != last) draw(actor, dt, still, unit)
        for (actor in actors) if (actor.name == last) draw(actor, dt, still, unit)
        val seat = front?.seat ?: FloatArray(4)
        val right = beside + seat[0]
        val down = middle - seat[1]
        val far = reach * seat[2]
        tints.mix(feel.does, tint)
        shape.draw(eye, feel, now, tint, right * unit, (high / 2 - down) * unit, far * unit * (0.3f + 0.7f * show), unit / Eye.FAR, pixelsWide / wide)
        swarm.draw(eye, at, wide, high, wide / 2 + right, down, far, wishes.there, pixelsWide / wide)
        gl.end()
    }

    /** The nerves of [actor], in the colour that he has now. They go into him while he is something else. */
    private fun grow(actor: Actor, dt: Float, still: Boolean) {
        val asked = wishes.looks[actor.name]?.dyes?.get(Part.All)?.colours?.firstOrNull() ?: Temper.of(actor.name)?.tone ?: return
        val ease = if (still) 1f else 1 - exp(-dt * 3)
        for (k in 0..2) actor.own[k] += ((asked shr (16 - 8 * k) and 255) / 255f - actor.own[k]) * ease
        val goes = if (actor.figure !is BallFigure || shape.there && actor === front || swarm.leaving) 0f else 1f
        actor.arms += (goes - actor.arms) * if (still) 1f else 1 - exp(-dt * if (goes == 0f) 6 else 3)
        me[0] = wide / 2 + beside + actor.seat[0]
        me[1] = middle - actor.seat[1]
        me[2] = reach * actor.seat[2] / BALL
        val others = if (wishes.company.isEmpty() || actor === front) 1f else 0.6f
        nerves.arms(now, me, actor.own, actor.feel, actor.arms, ramp(actor.show, 0.3f, 1f) * others * (1 - actor.figure.outfit.clearer))
    }

    private fun draw(actor: Actor, dt: Float, still: Boolean, unit: Float) {
        val figure = actor.figure
        val feel = actor.feel
        val reach = reach * actor.seat[2]
        val size = reach * unit / figure.size * (0.3f + 0.7f * actor.show) * (if (figure.shrinks) feel.whole.coerceAtLeast(0.001f) else 1f)
        dress(actor)
        val outfit = figure.outfit
        outfit.move(dt, still)
        at.set(
            (beside + actor.seat[0]) * unit, (high / 2 - middle + actor.seat[1] - outfit.down * reach) * unit, 0f,
            turnZ = outfit.turned, wide = size * outfit.across, tall = size * outfit.up, deep = size * outfit.deep,
        )
        for (k in 0..2) feel.behind[k] = light.of("near", 3)[k] * NEAR + light.of("far", 3)[k] * (1 - NEAR)
        figure.move(dt, now, feel, actor.fresh)
        actor.fresh = false
        if (feel.whole > 0.01f) figure.draw(eye, at, unit / Eye.FAR, pixelsWide / wide)
    }

    /** Whoever listens looks at the one who has the word. */
    private fun look(actor: Actor, ease: Float) {
        val to = front ?: return
        val across = to.seat[0] - actor.seat[0]
        val up = to.seat[1] - actor.seat[1]
        val far = hypot(across, up).coerceAtLeast(1f)
        val feel = actor.feel
        feel.gaze[0] += (across / far * 0.8f - feel.gaze[0]) * ease
        feel.gaze[1] += (up / far * 0.8f - feel.gaze[1]) * ease
        // Nothing touches him, only his eyes are led.
        feel.poke[0] = FAR_OFF
        feel.poke[1] = FAR_OFF
        feel.poke[2] += ((if (wishes.pose == "idle") 0 else 1) - feel.poke[2]) * ease
    }

    /** The app listens to the voice and knows the shape of the mouth for each sound. */
    private fun listen(actor: Actor, dt: Float) {
        val feel = actor.feel
        val level = if (actor === front) house.loudness else 0f
        val talks = actor === front && (wishes.pose == "speak" || wishes.pose == "chant")
        // He may also say a word while he still thinks.
        val said = if (actor === front) house.mouth else null
        for (i in 0..5) {
            // Before the sounds are known, the jaw at least follows the loudness.
            val to = if (said != null) said[i] * (if (i > 0) 1f else 0.55f + 0.45f * min(1f, level * 2.4f)) else if (talks && i == 0) min(0.7f, level * 0.9f) else 0f
            feel.mouth[i] += (to - feel.mouth[i]) * (1 - exp(-dt * (if (said != null) 60 else 14)))
        }
        feel.stress += ((said?.get(6) ?: 0f) - feel.stress) * (1 - exp(-dt * 12))
        val mood = feel.acting.mood ?: said?.get(7)?.toInt()?.takeIf { it > 0 } ?: wishes.mood
        for (i in feel.mood.indices) feel.mood[i] += ((if (i == mood) 1 else 0) - feel.mood[i]) * (1 - exp(-dt * 4))
        feel.level += (level - feel.level) * (1 - exp(-dt * (if (level > feel.level) 24 else 11)))
        // The others hear the one who has the word, who comes last.
        if (actor !== front) return front?.feel?.heard?.copyInto(feel.heard).let {}
        beat += dt
        while (beat > BEAT) {
            beat -= BEAT
            feel.heard.copyInto(feel.heard, 1, 0, feel.heard.size - 1)
            feel.heard[0] = min(1f, feel.level * 1.7f)
        }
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
        val actor = front ?: return
        fun far(whom: Actor) = (x - wide / 2 - beside - whom.seat[0]) / (reach * whom.seat[2]) to (middle - whom.seat[1] - y) / (reach * whom.seat[2])
        val (across, over) = far(actor)
        val (right, up) = onHim(across, over)
        feel.poke[0] = right * actor.figure.size
        feel.poke[1] = up * actor.figure.size
        feel.gaze[0] = right.coerceIn(-1f, 1f)
        feel.gaze[1] = up.coerceIn(-1f, 1f)
        touches = hypot(right, up) < 1.1f || actors.any { it !== actor && far(it).let { (a, b) -> hypot(a, b) < 1.1f } }
    }

    companion object {
        /** From one picture to the next, in ms. */
        const val QUICK = 16.6
        private val POSES = listOf("idle", "hear", "think", "search", "speak")
        private const val SLOW = 33.3
        private const val DOTS = 4_500

        /** A finger there touches nobody. */
        private const val FAR_OFF = 9f

        /** So much farther than the ball itself its nerves reach. See [BallFigure.size]. */
        private const val BALL = 1.42f

        /** So many seconds pass from one loudness that is written down to the next. */
        private const val BEAT = 1 / 34f
        private val KNOT = parts(0x6fb2dc)

        /** So much of what is behind him has the first colour of the background. */
        private const val NEAR = 0.7f

        /** From so many places on him the dots come that form something. */
        private const val FORMED = 24_000
    }
}

/**
 * How finely he can be drawn on the processor, so that there are 60 pictures of him in every second. When they come late, or
 * nearly do, the next ones have fewer points, and the screen stretches them. No dot is ever missing: up to 0.4.6-preview7 a phone
 * that was busy for a moment lost some for good, and the owner saw it. So he also gets finer again as soon as there is time
 * for it, and after a try that came too early only waits longer.
 */
internal class Work {
    private var step = 0
    private var late = 0
    private var seen = 0
    private var good = 0
    private var patience = FIRST_PATIENCE

    /** The share of all points in each direction. */
    val fine get() = STEPS[step]
    val coarsest get() = step == STEPS.lastIndex

    /** Something else has drawn him meanwhile. How fine he can be here is still the best guess. */
    fun begin() {
        late = 0
        seen = 0
        good = 0
    }

    /** One frame came [ms] later than it should have, and each takes about [cost] to draw. */
    fun judge(ms: Double, cost: Double) {
        if (ms > 1000) return
        seen++
        if (ms > 12) late++
        if (seen < GROUP && late < MOST_LATE) return
        val slow = late >= MOST_LATE || cost > MOST_MS
        val calm = late <= 1 && step > 0 && cost * (STEPS[step - 1] / fine).let { it * it } < MOST_MS * 0.9
        late = 0
        seen = 0
        if (slow) {
            // It was only just made finer, and that was too early.
            if (good < 0) patience = min(patience * 2, 60)
            good = 0
            if (!coarsest) step++
        } else if (!calm) good = 0
        else if (++good >= patience) {
            step--
            good = -patience
        }
    }

    companion object {
        private val STEPS = floatArrayOf(1f, 0.85f, 0.72f, 0.6f)

        /** Half of all points. */
        const val HALF = 0.72f

        /** Half a second of frames is looked at together, or fewer when these come late. */
        private const val GROUP = 30
        private const val MOST_LATE = 4

        /** In such groups. */
        private const val FIRST_PATIENCE = 6

        /** What is left of a sixtieth of a second belongs to the rest of the phone. */
        private const val MOST_MS = 12.0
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
