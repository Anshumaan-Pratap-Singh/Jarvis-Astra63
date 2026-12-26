package dev.jarvis.astra63.core.things

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Something solid that dots can form. [names] are the words for it, the first of them its own. */
class Thing internal constructor(vararg names: String, private val turn: Double = 38.0, private val build: Model.() -> Unit) {
    val names = names.toList()
    val name get() = names.first()

    /** [many] dots all over it. It fills a ball of radius 1 around 0, and at first it is turned so that the most of it can be seen. */
    fun cloud(many: Int) = Model(build).cloud(many).fitted(turn)
}

/** The same, moved to the middle and as large as a ball of radius 1, turned by [turn] degrees about the upright. */
internal fun Cloud.fitted(turn: Double = 0.0): Cloud {
    if (size == 0) return this
    val low = FloatArray(3) { Float.MAX_VALUE }; val high = FloatArray(3) { -Float.MAX_VALUE }
    for (i in at.indices) { low[i % 3] = min(low[i % 3], at[i]); high[i % 3] = max(high[i % 3], at[i]) }
    val middle = FloatArray(3) { (low[it] + high[it]) / 2 }
    var reach = 1e-6f
    for (i in 0 until size) { val x = at[i * 3] - middle[0]; val y = at[i * 3 + 1] - middle[1]; val z = at[i * 3 + 2] - middle[2]; reach = max(reach, sqrt(x * x + y * y + z * z)) }
    val c = kotlin.math.cos(Math.toRadians(turn)).toFloat(); val s = kotlin.math.sin(Math.toRadians(turn)).toFloat()
    val to = FloatArray(at.size); val way = FloatArray(at.size)
    for (i in 0 until size) {
        val x = (at[i * 3] - middle[0]) / reach; val z = (at[i * 3 + 2] - middle[2]) / reach
        to[i * 3] = c * x + s * z; to[i * 3 + 1] = (at[i * 3 + 1] - middle[1]) / reach; to[i * 3 + 2] = -s * x + c * z
        way[i * 3] = c * ways[i * 3] + s * ways[i * 3 + 2]; way[i * 3 + 1] = ways[i * 3 + 1]; way[i * 3 + 2] = -s * ways[i * 3] + c * ways[i * 3 + 2]
    }
    return Cloud(to, way, colours, apart / reach)
}

/** All that dots can form without any help. */
object Things {
    val all: List<Thing> = BEASTS + NATURE + MAKES
}
