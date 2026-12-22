package dev.jarvis.astra63.core.visual

import kotlin.math.cos
import kotlin.math.sin

// Small models place things well but cannot build a car or a cat out of circles and boxes, so these are ready-made.

/**
 * How to draw one everyday thing. In its own units it is 1 high, or 1 long when it is longer than it is high.
 *
 * @property standing 0, 0 is where it stands. Otherwise it is the middle.
 * @property ink What takes the owner's colour, written as "*" in [shapes].
 */
private class ReadyMade(names: String, val standing: Boolean, val ink: String, val shapes: List<String>) {
    val names = names.split(' ')
}

private fun thing(names: String, ink: String, shapes: String, standing: Boolean = true) = ReadyMade(names, standing, ink, shapes.trimIndent().lines())

private fun around(count: Int, shape: (cos: Double, sin: Double) -> String) =
    (0 until count).joinToString("\n") { i -> (i * 2 * Math.PI / count).let { shape(cos(it), sin(it)) } }

private fun r(value: Double) = plain(Math.rint(value * 1000) / 1000)

private val things: List<ReadyMade> = listOf(
    thing(
        "person man woman boy girl child human figure stickman", "",
        """
        circle 0, 0.87, 0.13 *
        line 0, 0.74, 0, 0.36 thick *
        line -0.2, 0.44, 0, 0.66, 0.2, 0.44 thick *
        line -0.16, 0, 0, 0.36, 0.16, 0 thick *
        """,
    ),
    thing(
        "tree oak bush", "green",
        """
        box 0, 0.2, 0.11, 0.4 brown
        circle -0.17, 0.55, 0.2 *
        circle 0.17, 0.55, 0.2 *
        circle 0, 0.74, 0.26 *
        """,
    ),
    thing(
        "house home cottage building", "orange",
        """
        box 0, 0.3, 0.9, 0.6 *
        polygon -0.55, 0.6, 0.55, 0.6, 0, 1 red
        box 0, 0.17, 0.19, 0.34 brown
        box -0.28, 0.38, 0.17, 0.17 white
        box 0.28, 0.38, 0.17, 0.17 white
        """,
    ),
    thing(
        "car taxi vehicle", "red",
        """
        polygon -0.32, 0.28, -0.2, 0.47, 0.14, 0.47, 0.29, 0.28 *
        polygon -0.25, 0.3, -0.17, 0.43, -0.04, 0.43, -0.04, 0.3 white
        polygon 0.01, 0.3, 0.01, 0.43, 0.12, 0.43, 0.22, 0.3 white
        box 0, 0.2, 1, 0.19 *
        circle -0.27, 0.1, 0.1 black
        circle 0.27, 0.1, 0.1 black
        circle -0.27, 0.1, 0.04 grey
        circle 0.27, 0.1, 0.04 grey
        """,
    ),
    thing(
        "bus coach", "red",
        """
        box 0, 0.3, 1, 0.42 *
        box -0.34, 0.38, 0.17, 0.15 white
        box -0.12, 0.38, 0.17, 0.15 white
        box 0.1, 0.38, 0.17, 0.15 white
        box 0.34, 0.31, 0.14, 0.29 white
        circle -0.28, 0.09, 0.09 black
        circle 0.28, 0.09, 0.09 black
        """,
    ),
    thing(
        "train locomotive", "green",
        """
        box 0.1, 0.27, 0.7, 0.22 *
        box -0.32, 0.36, 0.28, 0.4 *
        box -0.32, 0.43, 0.15, 0.13 white
        box 0.3, 0.45, 0.08, 0.16 black
        circle -0.33, 0.08, 0.08 black
        circle -0.05, 0.08, 0.08 black
        circle 0.15, 0.08, 0.08 black
        circle 0.35, 0.08, 0.08 black
        """,
    ),
    thing(
        "bicycle bike", "blue",
        """
        ring -0.3, 0.2, 0.2 black thick
        ring 0.3, 0.2, 0.2 black thick
        line -0.3, 0.2, -0.13, 0.46, 0.2, 0.46, 0, 0.2, -0.3, 0.2 thick *
        line 0, 0.2, -0.15, 0.53 thick *
        line 0.3, 0.2, 0.18, 0.58, 0.28, 0.6 thick *
        line -0.21, 0.54, -0.09, 0.54 black thick
        """,
    ),
    thing(
        "boat ship yacht sailboat dinghy", "brown",
        """
        line 0, 0.2, 0, 1 thick
        polygon 0.04, 0.27, 0.04, 0.96, 0.42, 0.27 orange
        polygon -0.04, 0.27, -0.04, 0.8, -0.32, 0.27 yellow
        polygon -0.5, 0.21, 0.5, 0.21, 0.34, 0, -0.34, 0 *
        """,
    ),
    thing(
        "fish", "orange",
        """
        polygon -0.26, 0, -0.5, 0.18, -0.5, -0.18 *
        polygon -0.06, 0.16, 0.1, 0.16, -0.08, 0.29 *
        ellipse 0.05, 0, 0.36, 0.19 *
        circle 0.24, 0.05, 0.035 black
        line 0.1, 0.08, 0.06, 0, 0.1, -0.08 thin
        """,
        standing = false,
    ),
    thing(
        "bird", "blue",
        """
        polygon -0.22, 0.04, -0.52, 0.14, -0.48, -0.08 *
        ellipse 0, 0, 0.3, 0.17 *
        circle 0.27, 0.15, 0.13 *
        polygon 0.38, 0.19, 0.38, 0.09, 0.53, 0.13 orange
        circle 0.3, 0.18, 0.025 black
        polygon -0.12, 0.06, 0.12, 0.06, -0.16, 0.38 * faint
        """,
        standing = false,
    ),
    thing(
        "cat kitten", "orange",
        """
        curve 0.24 + 0.16*sin(s), 0.08 + 0.13*s for s from 0 to pi thick *
        ellipse 0, 0.27, 0.25, 0.27 *
        polygon -0.21, 0.72, -0.19, 1, -0.03, 0.86 *
        polygon 0.21, 0.72, 0.19, 1, 0.03, 0.86 *
        circle 0, 0.7, 0.22 *
        circle -0.08, 0.74, 0.03 black
        circle 0.08, 0.74, 0.03 black
        polygon -0.03, 0.67, 0.03, 0.67, 0, 0.63 pink
        line 0.08, 0.64, 0.3, 0.67 thin
        line 0.08, 0.61, 0.3, 0.58 thin
        line -0.08, 0.64, -0.3, 0.67 thin
        line -0.08, 0.61, -0.3, 0.58 thin
        """,
    ),
    thing(
        "dog puppy", "brown",
        """
        line -0.38, 0.52, -0.52, 0.72 thick *
        box -0.3, 0.16, 0.09, 0.32 *
        box -0.16, 0.16, 0.09, 0.32 *
        box 0.12, 0.16, 0.09, 0.32 *
        box 0.25, 0.16, 0.09, 0.32 *
        ellipse -0.03, 0.43, 0.37, 0.18 *
        circle 0.35, 0.68, 0.18 *
        ellipse 0.5, 0.63, 0.13, 0.08 *
        circle 0.61, 0.66, 0.035 black
        circle 0.4, 0.74, 0.027 black
        ellipse 0.25, 0.66, 0.06, 0.15 black faint
        """,
    ),
    thing(
        "flower rose daisy tulip", "pink",
        "line 0, 0, 0, 0.7 green thick\nellipse 0.1, 0.25, 0.1, 0.045 green turn 30 deg\n" +
            around(7) { c, s -> "circle ${r(0.17 * c)}, ${r(0.77 + 0.17 * s)}, 0.09 *" } + "\ncircle 0, 0.77, 0.1 yellow",
    ),
    thing(
        "cloud", "grey",
        """
        box 0, -0.1, 0.62, 0.2 *
        circle -0.31, -0.04, 0.16 *
        circle 0.31, -0.04, 0.16 *
        circle -0.11, 0.09, 0.2 *
        circle 0.13, 0.05, 0.17 *
        """,
        standing = false,
    ),
    thing(
        "sun sunshine", "yellow",
        "circle 0, 0, 0.3 *\n" + around(10) { c, s -> "line ${r(0.37 * c)}, ${r(0.37 * s)}, ${r(0.5 * c)}, ${r(0.5 * s)} thick *" },
        standing = false,
    ),
    thing(
        "moon", "grey",
        """
        circle 0, 0, 0.5 *
        circle -0.17, 0.15, 0.1 white faint
        circle 0.18, 0.05, 0.07 white faint
        circle -0.02, -0.22, 0.12 white faint
        """,
        standing = false,
    ),
    thing(
        "saturn", "orange",
        """
        circle 0, 0, 0.3 *
        ellipse 0, 0, 0.5, 0.12 outline thick turn 15 deg
        """,
        standing = false,
    ),
    thing(
        "mountain hill volcano", "grey",
        """
        polygon -0.7, 0, 0.7, 0, 0, 1 *
        polygon -0.175, 0.75, -0.06, 0.68, 0, 0.75, 0.08, 0.67, 0.175, 0.75, 0, 1 white
        """,
    ),
    thing(
        "rocket spaceship", "grey",
        """
        polygon -0.08, 0.2, 0.08, 0.2, 0, 0 orange
        polygon -0.12, 0.42, -0.12, 0.2, -0.28, 0.16 red
        polygon 0.12, 0.42, 0.12, 0.2, 0.28, 0.16 red
        box 0, 0.46, 0.25, 0.52 *
        polygon -0.125, 0.72, 0.125, 0.72, 0, 1 red
        circle 0, 0.56, 0.07 blue
        """,
    ),
    thing(
        "plane aeroplane airplane jet", "blue",
        """
        polygon -0.44, 0.02, -0.28, 0.03, -0.5, 0.27 *
        ellipse 0, 0, 0.5, 0.09 *
        polygon -0.08, -0.01, 0.12, -0.01, -0.16, -0.27 * faint
        circle 0.12, 0.03, 0.02 white
        circle 0.22, 0.03, 0.02 white
        circle 0.32, 0.02, 0.02 white
        """,
        standing = false,
    ),
    thing(
        "robot", "grey",
        """
        line 0, 0.93, 0, 1 thick
        circle 0, 1.01, 0.03 red
        box 0, 0.82, 0.32, 0.24 *
        circle -0.08, 0.84, 0.035 yellow
        circle 0.08, 0.84, 0.035 yellow
        line -0.07, 0.75, 0.07, 0.75
        box 0, 0.49, 0.42, 0.38 *
        circle 0, 0.52, 0.06 red
        box -0.28, 0.5, 0.09, 0.33 *
        box 0.28, 0.5, 0.09, 0.33 *
        box -0.11, 0.14, 0.12, 0.28 *
        box 0.11, 0.14, 0.12, 0.28 *
        """,
    ),
    thing(
        "apple", "red",
        """
        circle -0.12, -0.03, 0.27 *
        circle 0.12, -0.03, 0.27 *
        line 0, 0.18, 0.05, 0.42 brown thick
        ellipse 0.17, 0.36, 0.11, 0.05 green turn 20 deg
        """,
        standing = false,
    ),
    thing(
        "cup mug", "blue",
        """
        ring 0.32, 0.36, 0.16 thick *
        box 0, 0.35, 0.6, 0.7 *
        curve -0.12 + 0.04*sin(6*s), 0.76 + 0.2*s for s from 0 to 1 quiet
        curve 0.12 + 0.04*sin(6*s), 0.76 + 0.2*s for s from 0 to 1 quiet
        """,
    ),
    thing(
        "bulb lightbulb lamp", "yellow",
        """
        circle 0, 0.66, 0.33 *
        box 0, 0.27, 0.24, 0.16 *
        box 0, 0.12, 0.22, 0.16 grey
        line -0.08, 0.5, -0.05, 0.68, 0.05, 0.68, 0.08, 0.5
        """,
    ),
    thing(
        "computer laptop screen monitor", "black",
        """
        box 0, 0.62, 1, 0.7 *
        box 0, 0.62, 0.9, 0.6 blue
        box 0, 0.18, 0.12, 0.2 *
        box 0, 0.04, 0.44, 0.07 *
        """,
    ),
)

private val byName = things.flatMap { thing -> thing.names.map { it to thing } }.toMap()
/** Whether there is a ready-made drawing of this, and whether it stands on the ground. Null when there is none. */
internal fun standing(name: String): Boolean? = byName[name.lowercase()]?.standing

private val start = Regex("""^(?:(?:draw|add|put|place)\s+)?(?:(?:a|an|the)\s+)?(\p{L}+?)(s?)\b(?!\s*=)\s*(.*)$""", RegexOption.IGNORE_CASE)
private val quote = Regex("[\"“”]([^\"“”]*)[\"“”]")
private val colour = Regex("""\b(?:light |dark )?(${(inkNames + "gray").joinToString("|")})\b""", RegexOption.IGNORE_CASE)
private val key = Regex("""\b(?:x|y|size|height|width|scale|at|colou?r|label)\s*[=:]?\s+(?=[-\d(])|\b(?:x|y|size|height|width|scale|colou?r|label)\s*=\s*""", RegexOption.IGNORE_CASE)

/**
 * The shapes for a line such as `car 3*t, 0, 2 red "Taxi"`: what it is, where, how big, then a colour and a label.
 * Add `left` to turn it round. Null when the line is something else.
 */
internal fun readyMade(line: String): List<String>? {
    val match = start.matchEntire(line.trim()) ?: return null
    val name = match.groupValues[1].lowercase()
    val thing = byName[name + match.groupValues[2].lowercase()] ?: byName[name] ?: return null
    var rest = match.groupValues[3]
    val label = quote.find(rest)?.groupValues?.get(1)?.trim().orEmpty()
    rest = quote.replace(rest, " ")
    val left = Regex("""\b(?:facing |turned )?left\b""", RegexOption.IGNORE_CASE).containsMatchIn(rest)
    val ink = colour.find(rest)?.groupValues?.get(1)?.lowercase()
    rest = colour.replace(rest, " ").replace(Regex("""\b(?:facing |turned )?(?:left|right)\b""", RegexOption.IGNORE_CASE), " ").replace(key, "").trim().trim(',', ' ')
    if (rest.startsWith("(") && rest.endsWith(")") && split(rest).size == 1) rest = rest.substring(1, rest.length - 1)
    val at = split(rest).ifEmpty { listOf("0", "0") }
    // "Cat sat on the mat" is not a picture of a cat.
    if (at.size < 2 || at.any { part -> part.none { it.isLetterOrDigit() } }) return null
    val x = at[0]
    val y = at[1]
    val size = at.getOrNull(2) ?: "4"

    fun place(from: String, by: Double): String = if (by == 0.0) from else {
        val step = size.toDoubleOrNull()?.let { it * by }
        val start = from.toDoubleOrNull()
        when {
            step != null && start != null -> plain(start + step)
            step != null -> "$from ${if (step < 0) "-" else "+"} ${plain(kotlin.math.abs(step))}"
            else -> "$from ${if (by < 0) "-" else "+"} ${plain(kotlin.math.abs(by))}*($size)"
        }
    }
    fun long(by: Double) = size.toDoubleOrNull()?.let { plain(it * by) } ?: "${plain(by)}*($size)"

    val drawn = thing.shapes.map { shape ->
        val command = shape.substringBefore(' ')
        val body = shape.substring(command.length).replace("*", if (command == "curve") "*" else ink ?: thing.ink)
        if (command == "curve") return@map curve(body, ink ?: thing.ink, x, y, size, left)
        val end = Regex("""\s+[a-z]""").find(body)?.range?.first ?: body.length
        val numbers = body.substring(0, end).split(',').map { it.trim().toDouble() }
        // After the first pair come sizes, except for the shapes that are made of corners.
        val corners = command == "line" || command == "polygon"
        val placed = numbers.mapIndexed { i, n ->
            when {
                !corners && i >= 2 -> long(n)
                i % 2 == 0 -> place(x, if (left) -n else n)
                else -> place(y, n)
            }
        }
        "$command ${placed.joinToString(", ")}${body.substring(end)}".let { if (left) it.replace(Regex("""turn (\d+) deg"""), "turn -$1 deg") else it }.trimEnd()
    }
    return if (label.isEmpty()) drawn else drawn + "text $x, ${place(y, if (thing.standing) -0.12 else -0.62)} \"$label\""
}

private fun curve(body: String, ink: String, x: String, y: String, size: String, left: Boolean): String {
    val (path, tail) = body.split(" for ")
    val (u, v) = split(path)
    val looks = tail.replace("thick *", "thick $ink").trimEnd('*', ' ')
    return "curve ${x} ${if (left) "-" else "+"} ($size)*($u), $y + ($size)*($v) for $looks".trimEnd()
}

/** Splits at commas outside brackets, or at spaces when plain numbers have no commas. */
private fun split(text: String): List<String> {
    val parts = ArrayList<String>()
    var depth = 0
    var from = 0
    for ((i, c) in text.withIndex()) when (c) {
        '(' -> depth++
        ')' -> depth--
        ',' -> if (depth == 0) { parts += text.substring(from, i).trim(); from = i + 1 }
    }
    parts += text.substring(from).trim()
    val whole = parts.filter { it.isNotEmpty() }
    val numbers = Regex("""-?\d+(?:\.\d+)?(?:\s+-?\d+(?:\.\d+)?)+""")
    return whole.flatMap { if (numbers.matches(it)) it.split(Regex("""\s+""")) else listOf(it) }
}
