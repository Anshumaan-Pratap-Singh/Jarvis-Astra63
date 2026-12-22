package dev.jarvis.astra63.look

import dev.jarvis.astra63.core.visual.Disc
import dev.jarvis.astra63.core.visual.Fill
import dev.jarvis.astra63.core.visual.Ink
import dev.jarvis.astra63.core.visual.Mark
import dev.jarvis.astra63.core.visual.Stroke
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * The outline in a picture that the line turns into: its longest curve, or else its largest circle or shape. Straight
 * lines are usually axes, so they don't count. Null when there is nothing worth tracing.
 */
internal fun traceOf(marks: List<Mark>): FloatArray? {
    val curve = marks.filterIsInstance<Stroke>().filter { !it.dashed && it.points.size >= 8 }
        .maxByOrNull { length(it.points) * if (it.ink == Ink.Line) 1.5f else 1f }
    if (curve != null) return spread(curve.points, curve.closed)
    val disc = marks.filterIsInstance<Disc>().filter { it.radius >= 24 }.maxByOrNull { it.radius }
    val shape = marks.filterIsInstance<Fill>().filter { it.points.size >= 6 }.maxByOrNull { length(it.points) }
    if (disc != null && (shape == null || 2 * PI * disc.radius > length(shape.points))) return circle(disc)
    return shape?.let { spread(it.points, closed = true) }
}

private fun circle(disc: Disc) = FloatArray(2 * LineMotion.COUNT) { i ->
    val a = PI / 2 - 2 * PI * (i / 2) / (LineMotion.COUNT - 1)
    if (i % 2 == 0) disc.x + disc.radius * cos(a).toFloat() else disc.y + disc.radius * sin(a).toFloat()
}

private fun length(points: FloatArray): Float {
    var sum = 0f
    for (i in 2 until points.size - 1 step 2) sum += hypot(points[i] - points[i - 2], points[i + 1] - points[i - 1])
    return sum
}

/** The same path with [LineMotion.COUNT] points at equal distances. */
private fun spread(points: FloatArray, closed: Boolean): FloatArray? {
    val path = if (closed) points + points[0] + points[1] else points
    val total = length(path)
    if (!total.isFinite() || total < 1f) return null
    val out = FloatArray(2 * LineMotion.COUNT)
    var from = 0
    var passed = 0f
    var step = hypot(path[2] - path[0], path[3] - path[1])
    for (i in 0 until LineMotion.COUNT) {
        val want = total * i / (LineMotion.COUNT - 1)
        while (passed + step < want && from + 5 < path.size) {
            passed += step
            from += 2
            step = hypot(path[from + 2] - path[from], path[from + 3] - path[from + 1])
        }
        val f = if (step > 0) ((want - passed) / step).coerceIn(0f, 1f) else 0f
        out[2 * i] = path[from] + (path[from + 2] - path[from]) * f
        out[2 * i + 1] = path[from + 1] + (path[from + 3] - path[from + 1]) * f
    }
    return out
}
