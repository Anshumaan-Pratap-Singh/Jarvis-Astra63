package dev.jarvis.astra63.core.visual

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sqrt

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

/**
 * The picture for a request that says exactly what to draw, such as "plot x^2 - 3x" or "chart Monday 3, Tuesday 5",
 * in the picture language. Null when any part of the request is left to interpretation, so the model decides.
 */
fun exactPicture(request: String): String? {
    val asked = request.asked()
    return (read(asked) ?: asked.withoutRemark()?.let(::read))?.let { fitted(it, asked) }
}

private fun read(asked: String): String? =
    namedShape(asked) ?: sampleChart(asked) ?: space(asked) ?: curves(asked) ?: chance(asked) ?: scatter(asked) ?: years(asked) ?: arrows(asked) ?: chart(asked) ?: shapes(asked)

/** "Draw sine x again and remember to keep it short" asks for one picture. The rest is about how, so it can't be drawn. */
private val remark = pattern(
    """[\s,.;!]+(?:(?:and|but|then|so|also|please)\b[\s,]*)*\b(?:remember|never|don't|do not|always|from now on|next time|when(?:ever)? i|only (?:explain|show|draw|give)|just (?:the|show|draw|give)|""" +
        """no (?:need|expla|words|talking)|without|explain|tell me|keep (?:it|in mind)|make sure|this time|you don't|i (?:don't|only|just) ).*$""",
)

private fun String.withoutRemark(): String? = remark.find(this)?.let { substring(0, it.range.first) }?.asked()?.takeIf { it.isNotBlank() }

private fun picture(say: String, title: String, vararg lines: String) =
    (listOf("say $say", "title $title") + lines).joinToString("\n")

private fun quoted(text: String) = "\"" + text.replace('"', '”') + "\""

internal val inkNames = Ink.entries.map { it.name.lowercase() } - setOf("line", "quiet")
private val ink = inkNames.joinToString("|", "(?:", ")")

// ---- Curves ----

private val graphWord = pattern("""^\W*(?:plot|plots|plod|blot|graph|graphs|graft|graf|chart|draw|sketch|show|display|visuali[sz]e|see)\b|\b(?:graph|curve|plot|sketch) (?:of|for)\b|\blooks? like$""")
private val curvePrefixes = pattern(
    """^\W*(?:(?:please|just|plot|plots|plod|blot|graph|graphs|graft|graf|chart|draw|sketch|show|display|visuali[sz]e|see|make|give|create|what's|what|is|does|do|how|me|us|out|the|a|an|both|of|for|function|functions|equation|equations|curve|curves|line|lines|and|against)\b|(?:y|why|f\s*\(\s*x\s*\)|f of x|g\s*\(\s*x\s*\))\s*(?:=|equals?\b(?:\s+to\b)?|is\b)|looks? like\b|:)\s*""",
)
private val curveSuffixes = pattern(
    """[\s,]*(?:please|for me|thanks|thank you|together|on (?:the )?(?:same|one|a|the) (?:graph|axes|axis|chart|plot|picture)|on a graph|as a graph|again|once more|one more time|properly|correctly|instead|(?:against|versus|vs\.?) (?:x|ex|t)|in one (?:graph|picture)|looks? like|[?.!])\s*$""",
)
private val given = pattern("""^\W*(?:[a-z]+\W+){0,6}?(?:y|why|f\s*\(\s*x\s*\)|f of x)\s*(?:=|equals?\b)""")
private val fromTo = pattern("""[\s,]*(?:\b(?:for|with|where|when|and|as)\s+(?:x|ex|t|theta|θ)\s+)?(?:\b(?:goes|going|runs|running|is|ranges|ranging|in|for)\s+)?\b(?:from|between)\s+(.+?)\s+(?:to|and|up to|till|until)\s+(?!the\b)(.+?)\s*$""")
private val written = pattern("""[\s,]*(?:for\s+)?([^\s,<≤]+)\s*(?:<=?|≤)\s*x\s*(?:<=?|≤)\s*(\S+)\s*$""")
private val inColour = pattern("""[\s,]*\b(?:in\s+)?($ink)\b\s*$""")
private val between = pattern("""\s*(?:,|;|&|\band\b|\bwith\b|\bversus\b|\bvs\b\.?|\bcompared (?:with|to)\b|\bagainst\b)\s*""")

private val namedCurves = listOf(
    pattern("""(?:simple )?(?:sine|sign|sin) (?:wave|curve|function)""") to "sin(x)",
    pattern("""(?:simple )?(?:cosine|cos|co sign) (?:wave|curve|function)""") to "cos(x)",
    pattern("""(?:tan|tangent) (?:curve|function)""") to "tan(x)",
    pattern("""(?:simple )?(?:parabola|quadratic|quadratic curve)""") to "x^2",
    pattern("""(?:simple )?cubic(?: curve)?""") to "x^3",
    pattern("""(?:exponential|exponential (?:curve|function))""") to "e^x",
    pattern("""(?:hyperbola|reciprocal(?: curve| function)?)""") to "1/x",
)

private class Curve(val maths: Maths, val colour: String?)

private fun curves(asked: String): String? {
    if (!graphWord.containsMatchIn(asked) && !given.containsMatchIn(asked)) return null
    ring(asked)?.let { return it }
    var rest = asked.trimmedBy(curveSuffixes)
    var colour = inColour.find(rest)?.also { rest = rest.removeRange(it.range) }?.groupValues?.get(1)
    val range = (fromTo.find(rest) ?: written.find(rest))?.let { match ->
        val from = Maths.read(match.groupValues[1])?.takeIf { it.letters.isEmpty() }
        val to = Maths.read(match.groupValues[2])?.takeIf { it.letters.isEmpty() }
        if (from == null || to == null || from.value(emptyMap()) >= to.value(emptyMap())) return null
        rest = rest.removeRange(match.range).trimmedBy(curveSuffixes)
        from to to
    }
    if (colour == null) colour = inColour.find(rest)?.also { rest = rest.removeRange(it.range) }?.groupValues?.get(1)

    val pieces = between.split(rest).map { it.trim() }.filter { it.isNotEmpty() }
    val curves = pieces.map { piece ->
        var text = piece
        val own = inColour.find(text)?.also { text = text.removeRange(it.range) }?.groupValues?.get(1)
        // Try before each word is dropped, because the "a" of "a sin(bx)" is part of the formula.
        var maths = curve(text)
        while (maths == null) {
            val prefix = curvePrefixes.find(text)?.takeIf { it.value.isNotEmpty() } ?: return null
            text = text.removeRange(prefix.range)
            maths = curve(text)
        }
        Curve(maths, own?.lowercase())
    }.let { all ->
        // "Sine x in red and cosine x in blue": the last colour is for the last curve.
        if (all.size > 1 && colour != null && all.last().colour == null) all.dropLast(1) + Curve(all.last().maths, colour.lowercase()) else all
    }
    if (curves.isEmpty() || curves.size > 5) return null
    val clear = given.containsMatchIn(asked)
    if (!clear && curves.any { "x" !in it.maths.letters }) return null
    // "Draw x" more likely means the letter.
    if (!clear && curves.size == 1 && curves[0].maths is Maths.Letter && !pattern("""\b(?:plot|graph)\b""").containsMatchIn(asked)) return null
    val sliders = curves.flatMap { it.maths.letters }.distinct() - "x"
    if (sliders.size > 3) return null
    return drawCurves(curves, sliders, range, colour?.lowercase())
}

private fun curve(text: String): Maths? {
    val name = text.trim()
    return Maths.read(namedCurves.firstOrNull { it.first.matches(name) }?.second ?: name)
}

private val circleEquation = pattern("""^\D*?\bx\s*(?:\^\s*2|²|squared?)\s*(?:\+|plus)\s*y\s*(?:\^\s*2|²|squared?)\s*(?:=|equals?|is)\s*(\S+)$""")

private fun ring(asked: String): String? {
    val square = circleEquation.matchEntire(asked)?.let { Maths.read(it.groupValues[1]) as? Maths.Number }?.value?.takeIf { it > 0 } ?: return null
    val radius = sqrt(square)
    val r = plain(radius)
    return picture(
        "That’s a circle around the middle, with a radius of ${if (abs(r.toDouble() - radius) > 1e-9) "about " else ""}$r.", "x² + y² = ${plain(square)}",
        "ring 0, 0, $r blue", "line ${plain(-radius * 1.3)}, 0, ${plain(radius * 1.3)}, 0 quiet", "line 0, ${plain(-radius * 1.3)}, 0, ${plain(radius * 1.3)} quiet",
        "line 0, 0, $r, 0 orange", "text ${plain(radius / 2)}, ${plain(radius * 0.1)} \"$r\" orange",
    )
}

private val severalInks = listOf("blue", "orange", "green", "purple", "red")

private fun drawCurves(curves: List<Curve>, sliders: List<String>, range: Pair<Maths, Maths>?, colour: String?): String {
    val names = curves.map { it.maths.printed() }
    val facts = if (curves.size == 1 && sliders.isEmpty()) Facts.of(curves[0].maths, range) else null
    val ends = range?.let { it.first.formula() to it.second.formula() } ?: usualRange(curves.map { it.maths }, sliders, facts)
    val said = curves.map { it.maths.said() }.listed()
    val say = buildString {
        append(if (curves.size == 1) "Here’s $said." else "Here they are: $said.")
        facts?.said()?.let { append(' ').append(it) }
        if (sliders.isNotEmpty()) append(if (sliders.size == 1) " Slide ${sliders[0]} to change it." else " Slide ${sliders.joinToString(" and ")} to change it.")
    }
    val lines = sliders.map { "slider $it -5 to 5 start 1 \"$it\"" } + curves.mapIndexed { i, curve ->
        val ink = curve.colour ?: colour?.takeIf { curves.size == 1 } ?: if (curves.size == 1) "blue" else severalInks[i]
        "plot ${curve.maths.formula()} from ${ends.first} to ${ends.second} $ink" + if (curves.size > 1) " ${quoted(names[i])}" else ""
    }
    return picture(say, if (curves.size == 1) "y = ${names[0]}" else names.listed(), *lines.toTypedArray())
}

private fun Maths.uses(vararg names: String): Boolean = when (this) {
    is Maths.Call -> name in names || of.uses(*names)
    is Maths.Minus -> of.uses(*names)
    is Maths.Pair -> left.uses(*names) || right.uses(*names)
    else -> false
}

private fun usualRange(curves: List<Maths>, sliders: List<String>, facts: Facts?): Pair<String, String> {
    if (curves.any { it.uses("sin", "cos", "tan", "sec", "cosec", "cot") }) return "-2*pi" to "2*pi"
    val one = sliders.associateWith { 1.0 }
    val onlyPositive = curves.any { curve -> (1..8).all { curve.value(one + ("x" to -it / 2.0)).isNaN() } }
    if (onlyPositive) return "0" to "10"
    if (curves.any { it.uses("asin", "acos", "atanh") }) return "-1" to "1"
    val points = facts?.points.orEmpty()
    val dies = curves.any { it.hasPowerOfX() }
    if (facts != null && facts.turns.isNotEmpty() && points.max() > points.min() && !dies) {
        val margin = max(1.0, (points.max() - points.min()) / 2)
        return plain(floor(points.min() - margin)) to plain(ceil(points.max() + margin))
    }
    val far = points.maxOfOrNull { abs(it) } ?: 0.0
    if (far > 4) return plain(-ceil(far * 1.5)) to plain(ceil(far * 1.5))
    val steep = curves.any { it.uses("exp", "sinh", "cosh") }
    return if (steep || dies) "-3" to "3" else "-5" to "5"
}

private fun Maths.hasPowerOfX(): Boolean = when (this) {
    is Maths.Pair -> sign == '^' && "x" in right.letters || left.hasPowerOfX() || right.hasPowerOfX()
    is Maths.Minus -> of.hasPowerOfX()
    is Maths.Call -> of.hasPowerOfX()
    else -> false
}

/** Where a curve meets the axis and turns, worked out from the formula itself. */
private class Facts(val roots: List<Double>, val turns: List<Double>, private val maths: Maths) {
    val points get() = roots + turns + 0.0

    fun said(): String? {
        if (maths.uses("sin", "cos", "tan", "sec", "cosec", "cot", "floor", "ceil", "sgn") || roots.size > 3 || turns.size > 2 || roots.isEmpty() && turns.isEmpty()) return null
        val zeros = if (roots.isEmpty()) null else "crosses zero at " + roots.map(::near).listed()
        val turn = if (turns.isEmpty()) null else "turns at " + turns.map(::near).listed()
        // A curve that only touches zero does not cross it.
        if (roots.isNotEmpty() && turns.any { turn -> roots.any { abs(it - turn) < 1e-3 } }) return "It turns at ${turns.map(::near).listed()}."
        return "It " + listOfNotNull(zeros, turn).joinToString(" and ") + "."
    }

    private fun near(value: Double): String {
        val short = Math.rint(value * 100) / 100
        return (if (abs(short - value) > 1e-6) "about " else "") + plain(short).replace("-", "minus ")
    }

    companion object {
        fun of(maths: Maths, range: Pair<Maths, Maths>?): Facts {
            val from = range?.first?.value(emptyMap()) ?: -20.0
            val to = range?.second?.value(emptyMap()) ?: 20.0
            val y = { x: Double -> maths.value(mapOf("x" to x)) }
            val h = 1e-5
            return Facts(zeros(from, to, y), zeros(from, to) { (y(it + h) - y(it - h)) / (2 * h) }, maths)
        }

        private fun zeros(from: Double, to: Double, y: (Double) -> Double): List<Double> {
            // An odd number of steps, so that the curve is not sampled exactly on its whole-number zeros.
            val steps = 2_003
            val found = ArrayList<Double>()
            for (i in 0 until steps) {
                var a = from + (to - from) * i / steps
                var b = from + (to - from) * (i + 1) / steps
                val left = y(a)
                val right = y(b)
                if (!left.isFinite() || !right.isFinite() || left == 0.0 && right == 0.0 || left * right > 0) continue
                // Far out on a curve that dies away, only rounding is left.
                if (abs(left) + abs(right) < 1e-9) continue
                repeat(60) { val middle = (a + b) / 2; if (left * y(middle) <= 0) b = middle else a = middle }
                val at = (a + b) / 2
                // A jump, as in 1/x, changes sign without passing through zero.
                if (abs(y(at)) < 1e-3 && found.none { abs(it - at) < 1e-6 }) found += Math.rint(at * 1e6) / 1e6 + 0.0
                if (found.size > 8) break
            }
            return found
        }
    }
}

// ---- Chances ----

private val number = """(-?\d+(?:\.\d+)?)"""
private val drawVerb = """^(?:(?:plot|graph|chart|draw|sketch|show me|show|visuali[sz]e|display)\s+)(?:(?:the|a|an)\s+)?(?:(?:graph|plot|curve|chart|picture)\s+(?:of|for)\s+)?(?:(?:the|a|an)\s+)?"""
private val normalCurve = pattern("""$drawVerb(?:(?:standard\s+)?(?:normal|gaussian)(?:\s+(?:distribution|curve))?|bell(?:[- ]shaped)?\s+curve)(?:\s*,?\s*(?:with\s+)?(?:a\s+)?mean\s*(?:of|=)?\s*$number\s*,?\s*(?:and\s+)?(?:a\s+)?(?:standard deviation|sd|s\.d\.)\s*(?:of|=)?\s*$number)?[.?!]?$""")
private val binomialBars = pattern("""$drawVerb(?:binomial)(?:\s+distribution)?(?:\s*,?\s*(?:with\s+|for\s+|where\s+)?n\s*(?:=|is|equals|of)?\s*$number\s*,?\s*(?:and\s+)?p\s*(?:=|is|equals|of)?\s*$number)?[.?!]?$""")
private val poissonBars = pattern("""$drawVerb(?:poisson|poison)(?:\s+distribution)?(?:\s*,?\s*(?:with\s+)?(?:a\s+)?(?:mean|rate|lambda|λ)\s*(?:of|=|is)?\s*$number)?[.?!]?$""")
private val exponentialCurve = pattern("""${drawVerb}exponential distribution(?:\s*,?\s*(?:with\s+)?(?:a\s+)?(?:rate|lambda|λ)\s*(?:of|=|is)?\s*$number)?[.?!]?$""")

private fun MatchResult.numberAt(group: Int) = groupValues[group].toDoubleOrNull()

private fun chance(asked: String): String? {
    normalCurve.matchEntire(asked)?.let {
        val mean = it.numberAt(1) ?: 0.0
        val sd = it.numberAt(2) ?: 1.0
        if (sd <= 0) return null
        return picture(
            "Here’s the bell curve. Slide the mean to move it, and the standard deviation to widen it.", "Normal distribution",
            "slider mean ${plain(mean - 4 * sd)} to ${plain(mean + 4 * sd)} start ${plain(mean)} \"Mean\"",
            "slider sd ${plain(sd / 4)} to ${plain(sd * 3)} start ${plain(sd)} \"Standard deviation\"",
            "plot normal(x, mean, sd) from ${plain(mean - 6 * sd)} to ${plain(mean + 6 * sd)} blue",
        )
    }
    binomialBars.matchEntire(asked)?.let {
        val n = (it.numberAt(1) ?: 10.0).takeIf { n -> n in 1.0..20.0 && n % 1 == 0.0 }?.toInt() ?: return null
        val p = (it.numberAt(2) ?: 0.5).takeIf { p -> p in 0.0..1.0 } ?: return null
        val bars = (0..n).joinToString(", ") { k -> "\"$k\" choose($n, $k)*p^$k*(1 - p)^${n - k}" }
        return picture(
            "Here’s the chance of each number of successes in $n tries. Slide p to change the chance of each one.", "Binomial distribution, n = $n",
            "slider p 0 to 1 start ${plain(p)} \"p\"", "bars $bars",
        )
    }
    poissonBars.matchEntire(asked)?.let {
        val mean = (it.numberAt(1) ?: 3.0).takeIf { m -> m > 0 && m <= 12 } ?: return null
        val most = ceil(mean + 3.5 * sqrt(mean)).toInt().coerceIn(6, 24)
        val bars = (0..most).joinToString(", ") { k -> "\"$k\" exp(-m)*m^$k/fact($k)" }
        return picture(
            "Here’s the chance of each count when the average is ${plain(mean)}. Slide the mean to change it.", "Poisson distribution",
            "slider m 0.1 to ${plain(max(10.0, mean * 2))} start ${plain(mean)} \"Mean\"", "bars $bars",
        )
    }
    exponentialCurve.matchEntire(asked)?.let {
        val rate = (it.numberAt(1) ?: 1.0).takeIf { r -> r > 0 } ?: return null
        return picture(
            "Here’s the exponential distribution. Slide the rate to change how fast it falls.", "Exponential distribution",
            "slider rate ${plain(rate / 5)} to ${plain(rate * 4)} start ${plain(rate)} \"Rate\"", "plot rate*exp(-rate*x) from 0 to ${plain(5 / rate)} blue",
        )
    }
    return null
}

// ---- Points, dates and arrows ----

private val point = pattern("""\(\s*$number\s*,\s*$number\s*\)""")

private fun scatter(asked: String): String? {
    val points = point.findAll(asked).map { it.groupValues[1] to it.groupValues[2] }.toList()
    if (points.size < 2) return null
    val around = asked.replace(point, " ").replace(pattern("""[,;:.?!]|\b(?:and|the|a|of|for|with|me|points?|coordinates|graph|plot|chart|draw|show|scatter|diagram|please|these|at)\b"""), " ")
    if (around.isNotBlank()) return null
    return picture("Here are the ${points.size} points.", "${points.size} points", "points " + points.joinToString(", ") { "${it.first} ${it.second}" })
}

private val timelineWord = pattern("""^(?:(?:draw|make|show|show me|give me|create|do|build)\s+)?(?:me\s+)?(?:a\s+|the\s+)?time\s?line(?:\s+(?:of|for|with|showing|from))?\b\s*:?\s*""")
private val yearFirst = pattern("""^(?:in\s+)?(\d{3,4})\s*[:,–-]?\s+(.*\p{L}.*)$""")
private val yearLast = pattern("""^(.*\p{L}.*?)\s*[:,(]?\s*(?:in\s+)?(\d{3,4})\)?$""")

private fun years(asked: String): String? {
    val start = timelineWord.find(asked) ?: return null
    val (heading, body) = headed(asked.substring(start.range.last + 1))
    val events = items(body).map { item ->
        yearFirst.matchEntire(item)?.let { it.groupValues[1] to it.groupValues[2] }
            ?: yearLast.matchEntire(item)?.let { it.groupValues[2] to it.groupValues[1] } ?: return null
    }.map { (year, what) -> year.toInt() to what.trim().sentence() }.sortedBy { it.first }
    if (events.size < 2) return null
    return picture(
        "Here’s the timeline, from ${events.first().first} to ${events.last().first}.", heading?.sentence() ?: "Timeline",
        "timeline " + events.joinToString(", ") { "${it.first} ${quoted(it.second)}" },
    )
}

private val arrow = Regex("""\s*(?:-+>|=+>|→|➔|➡️?)\s*""")
private val arrowPrefix = pattern("""^(?:(?:draw|make|show|show me|give me|create|do|build|diagram)\s+)?(?:me\s+)?(?:(?:a|an|the)\s+)?(?:(?:flow\s?chart|flow diagram|diagram|cycle|chart|steps|picture)\s*)?(?:(?:of|for|with|showing|from)\s+)?:?\s*""")

private fun arrows(asked: String): String? {
    if (arrow.findAll(asked).count() < 2) return null
    val steps = asked.removePrefix(arrowPrefix.find(asked)?.value.orEmpty()).split(arrow).map { it.trim().trim('.', ',').sentence() }
    if (steps.size > 10 || steps.any { it.isBlank() || it.length > 40 }) return null
    val ring = steps.first().equals(steps.last(), ignoreCase = true) || pattern("""\bcycle\b""").containsMatchIn(asked)
    val shown = if (steps.first().equals(steps.last(), ignoreCase = true)) steps.dropLast(1) else steps
    return picture(
        "Here it is, from ${shown.first()} to ${shown.last()}" + if (ring) ", and round again." else ".",
        if (ring) "A cycle" else "${shown.first()} to ${shown.last()}",
        (if (ring) "cycle " else "steps ") + shown.joinToString(" -> ") { quoted(it) },
    )
}

// ---- Shapes and ready-made things ----

private val shapeWords = mapOf(
    "circle" to "circle", "dot" to "circle", "disc" to "circle", "ball" to "circle", "ring" to "ring", "square" to "box", "box" to "box", "rectangle" to "rectangle", "oval" to "oval",
    "triangle" to "triangle", "star" to "star", "heart" to "heart", "pentagon" to "pentagon", "hexagon" to "hexagon", "octagon" to "octagon",
)
private val drawPrefix = pattern("""^(?:draw|sketch|paint|doodle|show|show me|give me|make)\s+(?:me\s+)?(?:(?:a |the )?(?:picture|drawing|sketch) of\s+)?""")
private val oneThing = pattern("""^(?:(a|an|the|one|two|three|four|five|six|seven|eight|nine|ten|\d{1,2})\s+)?(?:(big|large|small|little|tiny)\s+)?(?:($ink)\s+)?(?:(big|large|small|little|tiny)\s+)?(\p{L}+)$""")
private val counts = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten").withIndex().associate { it.value to it.index + 1 }
private val placed = pattern("""^(.+?)\s+(inside|in|within|on top of|above|over|below|under|underneath|next to|beside|to the left of|to the right of)\s+(.+)$""")
private val holding = pattern("""^(.+?)\s+with\s+(.+?)\s+(?:inside(?: it)?|in it|in the middle)$""")
private val arranged = pattern("""^(.+?)\s+(?:in|on)\s+(?:a\s+)?(row|line|column|ring|circle)$""")

/** Some of one shape or thing, such as "three red apples". */
private class Some(val count: Int, val name: String, val colour: String?, val size: Double) {
    fun or(ink: String) = if (colour == null && name in shapeWords) Some(count, name, ink, size) else this

    val standing = standing(name)
    fun line(x: Double, y: Double, scale: Double): String {
        val s = size * scale
        val of = when (shapeWords[name]) {
            null -> "$name ${plain(x)}, ${plain(y)}, ${plain(s * 2)}"
            "circle", "ring" -> "${shapeWords[name]} ${plain(x)}, ${plain(y)}, ${plain(s)}"
            "box" -> "box ${plain(x)}, ${plain(y)}, ${plain(s * 1.8)}, ${plain(s * 1.8)}"
            "rectangle" -> "box ${plain(x)}, ${plain(y)}, ${plain(s * 2.4)}, ${plain(s * 1.5)}"
            "oval" -> "ellipse ${plain(x)}, ${plain(y)}, ${plain(s * 1.3)}, ${plain(s * 0.8)}"
            else -> "$name ${plain(x)}, ${plain(y)}, ${plain(s)}"
        }
        return if (colour == null) of else "$of $colour"
    }
}

private fun some(text: String): Some? {
    val match = oneThing.matchEntire(text.trim()) ?: return null
    val word = match.groupValues[5].lowercase()
    val name = sequenceOf(word, word.removeSuffix("s"), word.removeSuffix("es"), if (word == "people") "person" else if (word == "mice") "mouse" else word).firstOrNull { it in shapeWords || standing(it) != null } ?: return null
    val number = match.groupValues[1].lowercase()
    val count = counts[number] ?: number.toIntOrNull() ?: if (number.isEmpty() && word != name) return null else 1
    val size = when ((match.groupValues[2] + match.groupValues[4]).lowercase()) { "big", "large" -> 1.4; "small", "little" -> 0.6; "tiny" -> 0.35; else -> 1.0 }
    return if (count in 1..12) Some(count, name, match.groupValues[3].lowercase().ifEmpty { null }, size) else null
}

private fun shapes(asked: String): String? {
    val prefix = drawPrefix.find(asked) ?: return null
    var rest = asked.substring(prefix.range.last + 1).trim()
    val title = rest.replace(pattern("""^(?:the|a|an)\s+"""), "").sentence()
    fun drawn(vararg lines: String) = picture("Here${if (pattern("^(?:a|an|the|one)\\b").containsMatchIn(rest) && " and " !in rest) "’s" else " are"} ${rest.replaceFirstChar { it.lowercaseChar() }}.", title, *lines)

    val within = holding.matchEntire(rest)?.let { it.groupValues[2] to it.groupValues[1] } ?: placed.matchEntire(rest)?.takeIf { it.groupValues[2].lowercase() in setOf("inside", "in", "within") }?.let { it.groupValues[1] to it.groupValues[3] }
    if (within != null) {
        val inner = some(within.first)?.takeIf { it.count == 1 }
        val outer = some(within.second)?.takeIf { it.count == 1 && it.name in shapeWords }
        if (inner != null && outer != null) return drawn(outer.or("blue").line(0.0, 0.0, 5.0 / outer.size), inner.or("yellow").line(0.0, if (inner.standing == true) -2.0 else if (outer.name == "triangle") -0.6 else 0.0, (if (outer.name in setOf("triangle", "star")) 1.4 else 2.2) / inner.size))
        // "In a row" and "in a ring" are ways to arrange.
        if (inner != null || outer != null && arranged.matchEntire(rest) == null) return null
    }
    placed.matchEntire(rest)?.takeIf { within == null }?.let { match ->
        val one = some(match.groupValues[1])?.takeIf { it.count == 1 } ?: return null
        val other = some(match.groupValues[3])?.takeIf { it.count == 1 } ?: return null
        val (x, y) = when (match.groupValues[2].lowercase()) {
            "on top of", "above", "over" -> 0.0 to 4.5
            "below", "under", "underneath" -> 0.0 to -4.5
            "to the left of" -> -4.5 to 0.0
            else -> 4.5 to 0.0
        }
        return drawn(other.line(0.0, 0.0, 2.0), one.line(x, y, 2.0))
    }
    val way = arranged.matchEntire(rest)
    val list = (way?.groupValues?.get(1) ?: rest).split(pattern("""\s*,\s*(?:and\s+)?|\s+and\s+""")).map { some(it) ?: return null }
    val total = list.sumOf { it.count }
    if (total == 1) {
        val one = list[0]
        return drawn(one.line(0.0, 0.0, if (one.name == "dot") 0.5 else 3.0), *(if (one.standing == true) arrayOf("line -6, 0, 6, 0 green thick") else emptyArray()))
    }
    if (total > 12) return null
    val each = list.flatMap { some -> List(some.count) { some } }
    val arrangement = way?.groupValues?.get(2)?.lowercase()
    val grounded = each.any { it.standing == true } && arrangement == null
    val lines = each.mapIndexed { i, one ->
        val middle = (total - 1) / 2.0
        when (arrangement) {
            "column" -> one.line(0.0, (middle - i) * 2.6, 1.0)
            "ring", "circle" -> (90 - 360.0 * i / total).let { Math.toRadians(it) }.let { one.line(r(5 * kotlin.math.cos(it)), r(5 * kotlin.math.sin(it)), if (total > 8) 0.9 else 1.1) }
            else -> one.line(r((i - middle) * 4.4), if (one.standing == false && grounded) 5.0 else 0.0, if (one.standing == null && total > 1) 1.2 else 2.0)
        }
    }
    val half = r(total * 2.2 + 1)
    return drawn(*lines.toTypedArray(), *(if (grounded) arrayOf("line ${plain(-half)}, 0, ${plain(half)}, 0 green thick") else emptyArray()))
}

private fun r(value: Double) = Math.rint(value * 100) / 100

// ---- Charts ----

private val chartPrefix = pattern(
    """^(?:(?:draw|make|show|show me|give me|create|do|build|plot|put together|produce)\s+)?(?:me\s+)?(?:(?:a|an|the)\s+)?(?:(?:simple|quick|little|small|nice)\s+)?""" +
        """(?:(pie|donut|doughnut)(?:\s+(?:chart|graph))?|(line|trend)\s+(?:chart|graph)|(?:(?:bar|column)\s+(?:chart|graph)|bars|histogram|chart|graph))\b""" +
        """\s*:?\s*(?:(?:of|for|with|showing|that shows|where|comparing|from|using)\b)?\s*:?\s*""",
)
private val money = """[£$€]"""
private val amount = """($money)?\s?(-?\d+(?:\.\d+)?)\s?(%|percent\b|per cent\b)?"""
private val unitWord = """(?:\s*((?:\p{L}|°)[\p{L}°/]*(?:\s+(?:per|of|an|a)\s+\p{L}+)?))?"""
private val linking = """(?:\s*(?:=|:|-|–)\s*|\s+(?:is|was|are|were|at|has|had|gets|got|with|to|of|equals|=)\s+|\s+)"""
private val labelFirst = pattern("""^(.*\p{L}.*?|\d{4}|\d+(?:st|nd|rd|th)?)$linking$amount$unitWord$""")
private val amountFirst = pattern("""^$amount(?:\s*(\p{L}+))??\s+(?:on|in|for|of|to|from|at|is|was|by)\s+(.*\p{L}.*|\d{4})$""")
private val justAmount = pattern("""^$amount$""")

private class Bar(val label: String, val value: Double, val unit: String)

private fun chart(asked: String): String? {
    val start = chartPrefix.find(asked) ?: return null
    val kind = if (start.groupValues[1].isNotEmpty()) "pie" else if (start.groupValues[2].isNotEmpty()) "trend" else "bars"
    val (heading, body) = headed(asked.substring(start.range.last + 1).replace(Regex("""(\d),(\d{3})(?!\d)"""), "$1$2"))
    val bars = bars(body) ?: return null
    if (bars.size < 2 || bars.size > 24 || kind == "pie" && bars.any { it.value < 0 }) return null
    val unit = bars.map { it.unit }.filter { it.isNotEmpty() }.distinct().let { if (it.size > 1) return null else it.firstOrNull().orEmpty() }
    fun Double.shown() = if (unit in setOf("£", "$", "€")) unit + plain(this) else if (unit == "%") plain(this) + "%" else "${plain(this)} $unit".trim()
    val most = bars.maxOf { it.value }
    val top = bars.filter { it.value == most }
    val say = when {
        kind == "trend" -> "It starts at ${bars.first().value.shown()} and ends at ${bars.last().value.shown()}."
        top.size == bars.size -> "They are all the same, at ${most.shown()}."
        else -> "The ${if (kind == "pie") "largest" else "highest"} ${if (top.size == 1) "is" else "are"} ${top.map { it.label }.listed()}, at ${most.shown()}."
    }
    val values = bars.joinToString(", ") { "${quoted(it.label)} ${plain(it.value)}" }
    return picture(say, heading?.sentence() ?: "Your chart", "$kind $values" + if (unit.isEmpty()) "" else " ${quoted(unit)}")
}

private fun bars(body: String): List<Bar>? {
    val items = items(body)
    if (items.size >= 2) {
        if (items.size >= 3 && items.all { justAmount.matches(it) }) {
            return items.mapIndexed { i, item -> justAmount.matchEntire(item)!!.let { Bar("${i + 1}", it.groupValues[2].toDouble(), unit(it.groupValues[1], it.groupValues[3], "")) } }
        }
        return items.map { item ->
            labelFirst.matchEntire(item)?.let { Bar(it.groupValues[1].label(), it.groupValues[3].toDouble(), unit(it.groupValues[2], it.groupValues[4], it.groupValues[5])) }
                ?: amountFirst.matchEntire(item)?.let { Bar(it.groupValues[5].label(), it.groupValues[2].toDouble(), unit(it.groupValues[1], it.groupValues[3], it.groupValues[4])) }
                ?: return null
        }.takeIf { all -> all.none { it.label.isBlank() } }
    }
    // Speech has no commas: "Monday three Tuesday five Wednesday four".
    val bars = ArrayList<Bar>()
    val label = ArrayList<String>()
    for (word in digits(body.lowercase().split(Regex("""\s+""")).filter { it.isNotEmpty() })) {
        val value = word.toDoubleOrNull()
        if (value == null) label += word
        else {
            if (label.isEmpty() || label.size > 3) return null
            bars += Bar(label.joinToString(" ").label(), value, "")
            label.clear()
        }
    }
    return bars.takeIf { label.isEmpty() && it.none { bar -> bar.label.isBlank() } }
}

/** One or more labels and numbers, as in "Sunday, 7" or "Sunday 7 and Monday 8". */
internal fun chartEntries(text: String): List<Pair<String, String>>? {
    val one = pattern("""^([^,\d]*\p{L}[^,\d]*),?\s+[£$€]?(-?\d+(?:\.\d+)?)%?$""").matchEntire(text.trim())
    if (one != null) return listOf(one.groupValues[1].label() to one.groupValues[2])
    return bars(text)?.map { it.label to plain(it.value) }
}

private fun unit(money: String, percent: String, word: String) =
    money.ifEmpty { if (percent.isNotEmpty()) "%" else when (word.lowercase()) { "pounds", "pound", "quid" -> "£"; "dollars" -> "$"; "euros" -> "€"; else -> word } }

/** "my spending: rent 700, food 200" has a heading. */
private fun headed(text: String): Pair<String?, String> {
    val match = pattern("""^([^:,\d]*\p{L}[^:,\d]*?)\s*(?::|,?\s+\b(?:with|where|as follows)\b:?)\s*(.+)$""").matchEntire(text) ?: return null to text
    return match.groupValues[1].replace(pattern("""^my\b"""), "your") to match.groupValues[2]
}

private fun items(text: String): List<String> =
    text.trim().trimEnd('.', '?', '!').split(pattern("""\s*[,;\n]\s*(?:and\s+)?|\s+and\s+""")).map { it.trim() }.filter { it.isNotEmpty() }
        .map { item -> if (item.any { it.isDigit() }) item else digits(item.split(' ')).joinToString(" ") }

private fun String.label() = replace(pattern("""^(?:and|the|my|a|an|on|in|for|then)\s+"""), "").trim().sentence()

/** One, two and three. */
internal fun List<String>.listed() = if (size < 2) joinToString("") else dropLast(1).joinToString(", ") + " and " + last()

internal fun String.sentence() = trim().replaceFirstChar { it.uppercaseChar() }

private fun String.trimmedBy(end: Regex): String {
    var text = this
    while (true) text = end.find(text)?.takeIf { it.value.isNotEmpty() }?.let { text.removeRange(it.range) } ?: return text
}
