package dev.jarvis.astra63.core.visual

import dev.jarvis.astra63.core.things.Cloud
import dev.jarvis.astra63.core.things.fitted
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/** What a picture shows in space, as [many] dots spread evenly over it, or null when it is flat. It is as it is before it moves. */
fun Picture.dots(many: Int): Cloud? = (this as? Drawing)?.blocks?.firstNotNullOfOrNull { it as? Space }?.dots(many)

/** A colour of its own for each ink, because the light and the background of the stage are always the same. */
private val DOTS = Ink.entries.map { ink -> when (ink) { Ink.Line -> 0xF2F0F6; Ink.Quiet -> 0x98A0B4; Ink.Grey -> 0xB0B4C0; Ink.Black -> 0x34323C; Ink.Ground -> 0x5A6078; else -> ink.shade(true) and 0xFFFFFF } }

/** One piece of a surface: how large it is, and where a place on it is, given two numbers from 0 to 1. */
private class Patch(val size: Double, val colour: Int, val at: (u: Double, v: Double, put: (Spot3, Spot3) -> Unit) -> Unit)

private fun Space.dots(many: Int): Cloud? {
    val patches = ArrayList<Patch>()
    for ((index, shot) in shots().withIndex()) {
        val (camera, pile) = shot
        val grow = 1 / camera.scale
        fun place(x: Double, y: Double, near: Double) = camera.back(x * grow, -y * grow, near)
        pile.each { corners, (ink, next, mix), alpha ->
            val a = place(corners[0], corners[1], corners[2]); val b = place(corners[3], corners[4], corners[5]); val c = place(corners[6], corners[7], corners[8])
            val across = (b - a) cross (c - a)
            // A sheet has no inside, so each of its faces is seen from here and from the other side.
            val way = across.unit.let { if (camera.seen(it).z < 0) it * -1.0 else it }
            val colour = blend(DOTS[ink.ordinal], DOTS[next.ordinal], mix)
            if (across.real && across.size > 0) patches += Patch(across.size / 2 * (if (alpha < 0.5f) 0.25 else 1.0), colour) { u, v, put ->
                val (s, t) = if (u + v > 1) 1 - u to 1 - v else u to v
                put(a + (b - a) * s + (c - a) * t, way)
            }
        }
        // Balls and lines are the same from both sides.
        if (index == 0) pile.eachMark { mark, near ->
            val colour = DOTS[mark.ink.ordinal]
            when (mark) {
                is Disc -> {
                    val middle = place(mark.x.toDouble(), mark.y.toDouble(), near); val radius = mark.radius * grow
                    patches += Patch(4 * PI * radius * radius * (if (mark.alpha < 0.5f) 0.25 else 1.0), colour) { u, v, put ->
                        val up = 1 - 2 * u; val out = sqrt(1 - up * up)
                        val way = Spot3(out * cos(2 * PI * v), out * sin(2 * PI * v), up)
                        put(middle + way * radius, way)
                    }
                }
                is Stroke -> for (i in 0 until mark.points.size / 2 - 1) {
                    val p = mark.points
                    val a = place(p[2 * i].toDouble(), p[2 * i + 1].toDouble(), near); val b = place(p[2 * i + 2].toDouble(), p[2 * i + 3].toDouble(), near)
                    patches += Patch(hypot((p[2 * i + 2] - p[2 * i]).toDouble(), (p[2 * i + 3] - p[2 * i + 1]).toDouble()) * mark.width * 1.4 * grow * grow, colour) { u, _, put -> put(a + (b - a) * u, Spot3(0.0, -0.6, 0.8)) }
                }
                else -> Unit
            }
        }
    }
    val all = patches.sumOf { it.size }
    if (!(all > 0)) return null
    val at = FloatArray(many * 3); val ways = FloatArray(many * 3); val colours = IntArray(many)
    var n = 0; var sum = 0.0
    for (patch in patches) {
        sum += patch.size
        val end = floor(sum / all * many + 1e-6).toInt().coerceAtMost(many)
        while (n < end) {
            // These two numbers never come close to one another, so no two dots do.
            val u = (0.5 + n * 0.7548776662466927) % 1; val v = (0.5 + n * 0.5698402909980532) % 1
            patch.at(u, v) { spot, way ->
                at[n * 3] = spot.x.toFloat(); at[n * 3 + 1] = spot.z.toFloat(); at[n * 3 + 2] = -spot.y.toFloat()
                ways[n * 3] = way.x.toFloat(); ways[n * 3 + 1] = way.z.toFloat(); ways[n * 3 + 2] = -way.y.toFloat()
            }
            colours[n++] = patch.colour
        }
    }
    val whole = if (n == many) Cloud(at, ways, colours, sqrt(all / many).toFloat()) else Cloud(at.copyOf(n * 3), ways.copyOf(n * 3), colours.copyOf(n), sqrt(all / many).toFloat())
    return whole.fitted(-24.0)
}
