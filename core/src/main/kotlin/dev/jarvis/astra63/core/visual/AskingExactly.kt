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
    return curves(asked) ?: chance(asked) ?: scatter(asked) ?: years(asked) ?: arrows(asked) ?: chart(asked)
}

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
    """[\s,]*(?:please|for me|thanks|thank you|together|on (?:the )?(?:same|one|a|the) (?:graph|axes|axis|chart|plot|picture)|on a graph|as a graph|(?:against|versus|vs\.?) (?:x|ex|t)|in one (?:graph|picture)|looks? like|[?.!])\s*$""",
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
    if (curves.any { it.uses("sin", "cos", "tan") }) return "-2*pi" to "2*pi"
    val one = sliders.associateWith { 1.0 }
    val onlyPositive = curves.any { curve -> (1..8).all { curve.value(one + ("x" to -it / 2.0)).isNaN() } }
    if (onlyPositive) return "0" to "10"
    if (curves.any { it.uses("asin", "acos") }) return "-1" to "1"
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
        if (maths.uses("sin", "cos", "tan") || roots.size > 3 || turns.size > 2 || roots.isEmpty() && turns.isEmpty()) return null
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
