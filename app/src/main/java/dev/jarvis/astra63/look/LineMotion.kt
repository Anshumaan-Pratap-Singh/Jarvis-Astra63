package dev.jarvis.astra63.look

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/** What the line is doing. Each one has its own shape, so that a glance is enough. */
internal enum class LineMode {
    /** Slack, and breathing. */
    Idle,

    /** Slack while the room is quiet, and a standing wave as loud as the owner's voice. */
    Listening,

    /** A loop that travels along the line, as in a pushed elastic wire. */
    Thinking,

    /** A circle around a result. */
    Acting,

    /** A heavier, slower wave as loud as Jarvis's voice. */
    Speaking,

    /** Snapped in two. */
    Error,

    /** Thin and pulled straight. */
    Muted,

    /** Not whole yet: it comes in from one side and feels its way across. */
    Loading,

    /** The circle, struck like a bell. */
    Ringing,

    /** Laid along the main curve of a picture, and then gone. */
    Picture,
}

/**
 * The shape of the line: [COUNT] points in dp, with y measured from the middle of its space. Pure arithmetic on arrays
 * that are used again for every frame.
 *
 * A new mode starts from where the line is, at the speed it has. The points follow the new shape exactly, plus an
 * offset that a spring brings to zero, so the line can turn around at any moment and never trails what it follows.
 */
internal class LineMotion {
    val x = FloatArray(COUNT)
    val y = FloatArray(COUNT)

    var weight = 9f
        private set

    /** Below 1 only once a picture has taken over. */
    var alpha = 1f
        private set

    /** The line is in two pieces, with nothing between points [MIDDLE] and [MIDDLE] + 1. */
    var broken = false
        private set

    /** The middle of its space in dp, which follows the layout smoothly. */
    var middle = 0f
        private set

    private val goalX = FloatArray(COUNT)
    private val goalY = FloatArray(COUNT)
    private val offX = FloatArray(COUNT)
    private val offY = FloatArray(COUNT)
    private val velX = FloatArray(COUNT)
    private val velY = FloatArray(COUNT)
    private val speedX = FloatArray(COUNT)
    private val speedY = FloatArray(COUNT)
    private var mode: LineMode? = null
    private var traced: FloatArray? = null
    private var at = 0.0
    private var loud = 0f
    private var voiced = 0f
    private var scale = 1f

    /**
     * Moves on by [ms] milliseconds. Returns false once nothing is moving, so the caller can stop its clock.
     *
     * @param level Loudness from 0 to 1.
     * @param top Where the line's space starts and ends, in dp.
     * @param trace For [LineMode.Picture]: x0, y0, x1, y1 and so on, in the same dp as [top]. Without one it lies flat.
     */
    fun step(ms: Float, next: LineMode, level: Float, width: Float, top: Float, bottom: Float, trace: FloatArray? = null): Boolean {
        val middleGoal = (top + bottom) / 2
        val scaleGoal = scaleFor(bottom - top)
        if (mode == null) {
            settle(next, level, width, top, bottom, trace)
            return moves(next)
        }
        val dt = ms.coerceIn(1f, 64f)
        loud += (level - loud) * follow(dt, if (level > loud) 45f else 110f)
        val voice = ((level - 0.2f) / 0.35f).coerceIn(0f, 1f)
        voiced += (voice - voiced) * follow(dt, if (voice > voiced) 90f else 650f)
        middle += (middleGoal - middle) * follow(dt, 110f)
        scale += (scaleGoal - scale) * follow(dt, 110f)
        if (next != mode || trace !== traced) {
            mode = next
            traced = trace
            at = 0.0
            if (next == LineMode.Error) broken = true
            aim(next, 0.0, width, trace)
            for (i in 0 until COUNT) {
                offX[i] = x[i] - goalX[i]
                offY[i] = y[i] - goalY[i]
                velX[i] = speedX[i].coerceIn(-1f, 1f)
                velY[i] = speedY[i].coerceIn(-1f, 1f)
            }
        }
        at += dt
        aim(next, at, width, trace)

        val pull = pull(next)
        val drag = 2 * damping(next) * pull
        val steps = (dt / 8f).toInt() + 1
        val part = dt / steps
        var farthest = 0f
        for (i in 0 until COUNT) {
            val oldX = x[i]
            val oldY = y[i]
            var ox = offX[i]
            var oy = offY[i]
            var vx = velX[i]
            var vy = velY[i]
            repeat(steps) {
                vx += (-pull * pull * ox - drag * vx) * part
                vy += (-pull * pull * oy - drag * vy) * part
                ox += vx * part
                oy += vy * part
            }
            offX[i] = ox
            offY[i] = oy
            velX[i] = vx
            velY[i] = vy
            x[i] = goalX[i] + ox
            y[i] = goalY[i] + oy
            speedX[i] = (x[i] - oldX) / dt
            speedY[i] = (y[i] - oldY) / dt
            farthest = maxOf(farthest, abs(ox), abs(oy), abs(x[i] - oldX), abs(y[i] - oldY))
        }
        if (broken && next != LineMode.Error && hypot(x[MIDDLE + 1] - x[MIDDLE], y[MIDDLE + 1] - y[MIDDLE]) < 9f) broken = false
        val weightGoal = heft(next)
        weight += (weightGoal - weight) * follow(dt, 90f)
        val alphaGoal = if (next == LineMode.Picture && at > HANDED_OVER_MS) 0f else 1f
        alpha = if (alphaGoal > alpha) min(alphaGoal, alpha + dt / 120f) else maxOf(alphaGoal, alpha - dt / 240f)

        return moves(next) || farthest > 0.05f || abs(weight - weightGoal) > 0.02f || alpha != alphaGoal ||
            (next == LineMode.Picture && at <= HANDED_OVER_MS) || abs(middle - middleGoal) > 0.1f || abs(scale - scaleGoal) > 0.001f
    }

    /** Takes the shape of [next] at once. Used for the first frame, and always when animations are off. */
    fun settle(next: LineMode, level: Float, width: Float, top: Float, bottom: Float, trace: FloatArray? = null) {
        mode = next
        traced = trace
        scale = scaleFor(bottom - top)
        at = stillAt(next, width)
        loud = level
        voiced = ((level - 0.2f) / 0.35f).coerceIn(0f, 1f)
        middle = (top + bottom) / 2
        aim(next, at, width, trace)
        goalX.copyInto(x)
        goalY.copyInto(y)
        for (part in arrayOf(offX, offY, velX, velY, speedX, speedY)) part.fill(0f)
        weight = heft(next)
        broken = next == LineMode.Error
        alpha = if (next == LineMode.Picture) 0f else 1f
    }

    private fun moves(mode: LineMode) = when (mode) {
        LineMode.Acting, LineMode.Error, LineMode.Muted, LineMode.Picture -> false
        else -> true
    }

    // Radians per millisecond: how fast the old shape is given up, and how much it overshoots.
    private fun pull(mode: LineMode) = when (mode) {
        LineMode.Muted -> 0.025f
        LineMode.Picture -> 0.014f
        LineMode.Acting, LineMode.Ringing, LineMode.Thinking -> 0.0135f
        else -> 0.016f
    }

    private fun damping(mode: LineMode) = when (mode) {
        // Pulled tight, it rings for a moment like a plucked string.
        LineMode.Muted -> 0.30f
        LineMode.Error -> 0.42f
        LineMode.Acting, LineMode.Ringing, LineMode.Picture -> 1f
        else -> 0.82f
    }

    private fun heft(mode: LineMode): Float {
        val full = when (mode) {
            LineMode.Listening -> 9 + 6 * loud * voiced
            LineMode.Acting, LineMode.Ringing -> 11f
            LineMode.Speaking -> 12 + 12 * loud
            LineMode.Muted -> 4f
            else -> 9f
        }
        return if (mode == LineMode.Muted) full else full * (0.55f + 0.45f * scale)
    }

    /** Where every point of a shape belongs [t] milliseconds after it began. */
    private fun aim(mode: LineMode, t: Double, width: Float, trace: FloatArray?) {
        val span = width + 2 * OVER
        when (mode) {
            LineMode.Idle -> {
                val breath = 5 * sin(t / 700).toFloat()
                each { i, s -> set(i, -OVER + span * s, scale * slack(s, breath)) }
            }
            LineMode.Listening -> {
                val breath = 5 * sin(t / 700).toFloat()
                val l = (0.03f + 0.97f * voiced * loud) * 165
                val slow = turn(t / 130)
                val quick = turn(t / 90)
                each { i, s ->
                    val hold = sin(PI_F * s)
                    val wave = sin(PI_F * 5 * s + slow) * 0.62f + sin(PI_F * 9 * s - quick) * 0.38f
                    set(i, -OVER + span * s, scale * (slack(s, breath) * (1 - voiced) + hold * hold * l * wave))
                }
            }
            LineMode.Thinking -> {
                // Loops follow one another, so one is always in sight and thinking never looks like silence. Each one takes up 4a of its length.
                val a = 58 * scale
                val apart = span + 1.2f * a
                val start = apart / 2 - width / 2
                val centre = (((t * TRAVEL_SPEED + start) % apart) - apart / 2).toFloat()
                val length = span + 12 * a
                each { i, s ->
                    val u = (s - 0.5f) * length - centre
                    var px = width / 2 + centre + u
                    var py = 62 * scale
                    for (k in -1..1) {
                        val v = (u - k * (apart + 4 * a)) / a
                        px -= 2 * a * tanh(v)
                        py -= 2 * a / cosh(v)
                    }
                    set(i, px, py)
                }
            }
            LineMode.Acting, LineMode.Ringing -> {
                val r = min(128 * scale, width * 0.33f)
                val since = (t % STRIKE_MS).toFloat()
                val ring = if (mode == LineMode.Ringing) 0.055f * exp(-since / 260) * sin(since / 21) else 0f
                each { i, s ->
                    when {
                        s < 0.16f -> set(i, -OVER + span / 2 * (s / 0.16f), r)
                        s > 0.84f -> set(i, width / 2 + span / 2 * ((s - 0.84f) / 0.16f), r)
                        else -> {
                            val round = 2 * PI_F * ((s - 0.16f) / 0.68f)
                            val a = PI_F / 2 - round
                            // It stands on the line, so that point keeps still and the opposite one moves the most.
                            val reach = r * (1 + ring * cos(2 * a) * sin(round / 2))
                            set(i, width / 2 + reach * cos(a), reach * sin(a))
                        }
                    }
                }
            }
            LineMode.Speaking -> {
                val l = (0.22f + 0.78f * loud) * 128
                val phase = turn(t / 210)
                each { i, s -> set(i, -OVER + span * s, scale * sin(PI_F * s) * l * sin(PI_F * 3.1f * s - phase)) }
            }
            LineMode.Error -> each { i, s ->
                if (i <= MIDDLE) {
                    val k = s / 0.5f
                    set(i, -OVER + span * 0.469f * k, scale * (-24 + 150 * k.pow(2.4f)))
                } else {
                    val k = (1 - s) / 0.5f
                    set(i, width + OVER - span * 0.426f * k, scale * (-24 + 74 * k.pow(2.4f)))
                }
            }
            LineMode.Muted -> each { i, s -> set(i, -OVER + span * s, 0f) }
            LineMode.Loading -> {
                // It says only that something is on its way. It never pretends to know how much is left.
                val reach = width * (0.34f + 0.36f * (1 - exp(-t / 5000)).toFloat() + 0.02f * sin(t / 900).toFloat())
                val lift = 13 * sin(t / 620).toFloat()
                val ripple = turn(t / 410)
                each { i, s ->
                    val shape = -26 + 78 * sin(PI_F * 0.74f * s) - 34 * s * s * s
                    set(i, -OVER + (reach + OVER) * s, scale * (shape + lift * s * s + 5 * s * sin(ripple + 2.2f * s)))
                }
            }
            LineMode.Picture ->
                if (trace != null && trace.size >= 2 * COUNT) {
                    for (i in 0 until COUNT) set(i, trace[2 * i], trace[2 * i + 1] - middle)
                } else {
                    each { i, s -> set(i, -OVER + span * s, 0f) }
                }
        }
    }

    private fun set(i: Int, px: Float, py: Float) {
        goalX[i] = px
        goalY[i] = py
    }

    private fun slack(s: Float, breath: Float) = -26 + 256 * s * (1 - s) + breath * sin(PI_F * s)

    /** Kept small, so that hours of listening don't wear away the precision. */
    private fun turn(phase: Double) = (phase % (2 * PI)).toFloat()

    private inline fun each(place: (i: Int, s: Float) -> Unit) {
        for (i in 0 until COUNT) place(i, i / (COUNT - 1f))
    }

    /** The moment that shows each shape best when it can't move. */
    private fun stillAt(mode: LineMode, width: Float): Double = when (mode) {
        LineMode.Thinking -> width / 2 / TRAVEL_SPEED
        LineMode.Loading -> 4000.0
        LineMode.Speaking, LineMode.Listening -> 300.0
        LineMode.Picture -> HANDED_OVER_MS + 1.0
        else -> 0.0
    }

    companion object {
        const val COUNT = 241
        const val MIDDLE = COUNT / 2

        /** The space the shapes were drawn for. In less, they shrink. */
        private const val TALL = 380f

        /** How far the ends reach past the edges of the screen, so that they are never seen. */
        private const val OVER = 14f
        private const val PI_F = PI.toFloat()

        /** In dp per millisecond. */
        private const val TRAVEL_SPEED = 0.587

        /** The bell is struck in time with the phone's vibration. */
        private const val STRIKE_MS = 1200

        /** When the line has reached a picture's curve and may leave it to the picture. */
        const val HANDED_OVER_MS = 480f

        private fun follow(ms: Float, slowness: Float) = 1 - exp(-ms / slowness)

        private fun scaleFor(tall: Float) = (tall / TALL).coerceIn(0.12f, 1f)

    }
}
