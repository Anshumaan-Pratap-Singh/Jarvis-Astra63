package dev.jarvis.astra63.core.sums

import dev.jarvis.astra63.core.visual.Maths
import dev.jarvis.astra63.core.visual.asked
import dev.jarvis.astra63.core.visual.digits
import java.math.BigDecimal
import java.math.BigInteger
import java.math.MathContext
import kotlin.math.abs

// Sums that say exactly what to work out, so that no model has to guess.

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

/**
 * The answer to a sum or a conversion of units, or null when [request] is anything else.
 *
 * @param before The last reply. When that was a sum too, "times that by two" goes on with its result.
 */
fun exactAnswer(request: String, before: String? = null): String? {
    if (request.length > 200) return null
    // A sign for money at the very beginning would be tidied away with the other marks.
    val sign = request.trimStart().take(1).takeIf { it in MONEY }.orEmpty()
    val asked = sign + request.asked().lowercase().trimEnd('?', '.', '!', '=', ' ').replace(leading, "")
    return answer(asked) ?: before?.let(::resultIn)?.let { goingOn(asked, it) }?.let(::answer)
}

private fun answer(asked: String): String? {
    if (asked.none { it.isDigit() } && numberWords.none { it in asked }) return conversion(asked)
    conversion(asked)?.let { return it }
    val question = asks.find(asked)
    val whole = (if (question == null) asked else asked.substring(question.range.last + 1)).replace(trailing, "").tidied()
    val sum = bare(whole) ?: return null
    val text = reworded(sum.text, what = question != null && question.value.startsWith("what") || question?.value?.startsWith("how much") == true)
    return special(text, sum.counted) ?: saidAnswer(text, sum.counted) ?: sum(text, sure = question != null || text != sum.text, sum)
}

private val MONEY = setOf("£", "$", "€")
private val numberWords = listOf("one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "hundred", "thousand", "million", "half", "third", "quarter", "twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety", "dozen")
private val leading = Regex("""^(?:(?:and|quick|quickly|also)\b[, ]*)+(?=.)""")
private val asks = pattern(
    """^(?:(?:so |and |then |now )?(?:what do (?:you|i|we) (?:get|have|make) (?:if|when|from|for|with)(?: (?:you|i|we))?|what happens (?:if|when) (?:you|i|we)|what if (?:you|i|we)|what about|what would|what will|""" +
        """what's|whats|what is|what are|what does|how about|how much is|how much are|how many is|calculate|compute|evaluate|work out|figure out|solve|tell me(?: what)?|give me|find|do you know what|i asked you to do|can you do|do|say)\b""" +
        """(?: the (?:answer to|value of|result of)\b)?)\s*:?\s*""",
)

/** "What would 5 plus 4 be", "5 plus 4 equals what". */
private val trailing = Regex("""(?: (?:is|are|be|equals?|equal to|equal|makes?|give|gives|comes? to|what|exactly|altogether|in total|then|again))+$""")

private val word = Regex("""[a-z']+|[^a-z'\s]+""")
private val sizes = listOf("trillion" to "1000000000000", "billion" to "1000000000", "million" to "1000000")

/** Digits for words, and one way of writing everything. */
private fun String.tidied(): String {
    var text = replace(Regex("""(?<=\d),(?=\d{3}(?!\d))"""), "").replace(Regex("""\ba (?=hundred|thousand|million|billion|trillion|dozen)"""), "one ").replace("per cent", "percent")
        .replace(Regex("""(\d)([a-z])"""), "$1 $2").replace(Regex("""([a-z])-(?=[a-z])"""), "$1 ")
    text = digits(word.findAll(text).map { it.value }.toList()).joinToString(" ").replace(Regex("""(?<=\d) \. (?=\d)"""), ".").replace(Regex("""(?<=\d) (?=, )"""), "")
        .replace(Regex("""(\d+) and (?:(?:a|1) (half|quarter)|3 (quarters))\b(?! of)""")) { it.groupValues[1] + when { it.groupValues[2] == "half" -> ".5"; it.groupValues[2] == "quarter" -> ".25"; else -> ".75" } }.replace(Regex("""\s+([%!)])"""), "$1")
    for ((name, size) in sizes) text = text.replace(Regex("""(\d+(?:\.\d+)?) $name\b""")) { Exact.of(it.groupValues[1]).let { n -> (n * Exact.of(size)).rounded(30).stripTrailingZeros().toPlainString() } }
    text = text.replace(Regex("""(\d+) thousand\b"""), "$1000").replace(Regex("""(\d+(?:\.\d+)?) dozen\b"""), "($1 * 12)").replace(Regex("""(\d) ?percent\b"""), "$1%")
    // "12 x 13" is a product, and so is "times by".
    return text.replace(Regex("""(?<=[\d)]) ?[x×] ?(?=[\d(])"""), " * ").replace("times by", "times").replace("multiplied with", "times").replace("subtract ", "minus ").replace(Regex("""\bto the (\d+)(?:st|nd|rd|th)?(?: power)?\b"""), "^ $1").trim()
}

// ---- Special questions ----

private const val N = """(-?\d+(?:\.\d+)?)"""
private const val WHOLE = """(\d{1,30})"""

private fun Regex.numbers(text: String) = matchEntire(text)?.groupValues?.drop(1)

private val percentOf = pattern("""$N% of $N""")
private val percentOff = pattern("""$N% off (?:of )?$N|$N (?:minus|less|with) $N%(?: off)?|(?:minus|take|take off|take away) $N% (?:from|off) $N""")
private val percentUp = pattern("""$N (?:plus|\+|add) $N%|(?:add|increase|put) $N% (?:to|on|onto) $N|increase $N by $N%""")
private val percentDown = pattern("""decrease $N by $N%|reduce $N by $N%""")
private val whatPercent = pattern("""(?:the )?(?:what )?(?:percent|percentage|%) of $N (?:is|are|makes?) $N|$N (?:as a|is what|out of what) (?:percent|percentage|%) of $N|$N out of $N as a (?:percent|percentage|%)|(?:percent|percentage|%) is $N (?:of|out of) $N""")
private val change = pattern("""(?:the )?(?:percent|percentage|%) (?:change|increase|decrease|difference) (?:from|between) $N (?:to|and) $N""")
private val remainder = pattern("""(?:the )?remainder (?:when|of|if|for) $N (?:is )?(?:divided by|/|over) $N|$N (?:mod|modulo) $N""")
private val factorial = pattern("""$WHOLE ?(?:!|factorial)|(?:the )?factorial of $WHOLE""")
private val choosing = pattern("""$WHOLE (?:choose|c) $WHOLE""")
private val shared = pattern("""(?:the )?(?:(?:greatest|highest) common (?:divisor|factor|denominator)|gcd|hcf) (?:of|for|between) $WHOLE(?: and |,? )$WHOLE""")
private val multiple = pattern("""(?:the )?(?:(?:least|lowest|smallest) common (?:multiple|denominator)|lcm) (?:of|for|between) $WHOLE(?: and |,? )$WHOLE""")
private val prime = pattern("""(?:is )?$WHOLE (?:is )?(?:an? )?prime(?: number)?""")
private val factors = pattern("""(?:the )?(?:prime factors|prime factori[sz]ation|factori[sz]ation) of $WHOLE|factori[sz]e $WHOLE""")

private fun List<String>.pair(): Pair<Exact, Exact> = filter { it.isNotEmpty() }.let { Exact.of(it[0]) to Exact.of(it[1]) }

private fun special(text: String, of: Counted): String? = percentages(text, of) ?: if (of === Counted.NOTHING) aboutNumbers(text) else null

private fun percentages(text: String, of: Counted): String? {
    val hundred = Exact.of(100)
    fun shown(value: Exact) = if (of === Counted.NOTHING) shown(value, "") else of.on(value)
    fun all(value: Exact) = if (of === Counted.NOTHING) n(value) else of.on(value)
    percentOf.numbers(text)?.pair()?.let { (p, n) -> return "${n(p)}% of ${all(n)} is ${shown(p * n / hundred)}." }
    percentOff.matchEntire(text)?.let { match ->
        val given = match.groupValues.drop(1)
        val (p, n) = if (given[2].isNotEmpty()) Exact.of(given[3]) to Exact.of(given[2]) else given.pair()
        return "${all(n)} with ${n(p)}% off is ${shown(n * (hundred - p) / hundred)}. You save ${shown(n * p / hundred)}."
    }
    percentUp.matchEntire(text)?.let { match ->
        val given = match.groupValues.drop(1)
        val (p, n) = if (given[2].isNotEmpty()) given.pair() else given.pair().let { (n, p) -> p to n }
        return "${all(n)} plus ${n(p)}% is ${shown(n * (hundred + p) / hundred)}."
    }
    percentDown.numbers(text)?.pair()?.let { (n, p) -> return "${all(n)} less ${n(p)}% is ${shown(n * (hundred - p) / hundred)}." }
    return null
}

private fun aboutNumbers(text: String): String? {
    val hundred = Exact.of(100)
    whatPercent.matchEntire(text)?.let { match ->
        val given = match.groupValues.drop(1)
        val (part, all) = if (given[0].isNotEmpty()) given.pair().let { (all, part) -> part to all } else given.pair()
        if (all.sign == 0) return null
        return "${n(part)} is ${shown(part * hundred / all, "%")} of ${n(all)}."
    }
    change.numbers(text)?.pair()?.let { (from, to) ->
        if (from.sign <= 0) return null
        val by = (to - from) * hundred / from
        return if (by.sign == 0) "There is no change." else "From ${n(from)} to ${n(to)} is ${if (by.sign > 0) "an increase" else "a decrease"} of ${shown(if (by.sign < 0) Exact.of(0) - by else by, "%")}."
    }
    remainder.numbers(text)?.pair()?.let { (a, b) ->
        if (b.sign <= 0) return null
        val times = Exact.of((a / b).let { it.over.subtract(it.over.mod(it.under)).divide(it.under) })
        return "${n(a)} divided by ${n(b)} is ${n(times)}, remainder ${shown(a - times * b)}."
    }
    factorial.numbers(text)?.first { it.isNotEmpty() }?.toInt()?.takeIf { it <= 170 }?.let { size ->
        return "$size! = ${long((1..size).fold(BigInteger.ONE) { all, i -> all * BigInteger.valueOf(i.toLong()) })}."
    }
    choosing.numbers(text)?.map { it.toBigInteger() }?.let { (n, k) ->
        if (n > BigInteger.valueOf(500) || k > n) return null
        var ways = BigInteger.ONE
        for (i in 1..k.toInt()) ways = ways * (n - BigInteger.valueOf(i - 1L)) / BigInteger.valueOf(i.toLong())
        return "There are ${long(ways)} ways to choose $k from $n."
    }
    shared.numbers(text)?.map { it.toBigInteger() }?.let { (a, b) -> return "The greatest common divisor of ${long(a)} and ${long(b)} is ${long(a.gcd(b))}." }
    multiple.numbers(text)?.map { it.toBigInteger() }?.let { (a, b) ->
        if (a.signum() == 0 || b.signum() == 0) return null
        return "The least common multiple of ${long(a)} and ${long(b)} is ${long(a / a.gcd(b) * b)}."
    }
    prime.numbers(text)?.first()?.takeIf { it.length <= 12 }?.toLong()?.let { n ->
        val parts = primes(n)
        return if (n < 2) "$n isn’t prime. The first prime is 2." else if (parts.size == 1) "Yes, ${n(Exact.of(n))} is prime." else "No, ${n(Exact.of(n))} = ${product(parts)}."
    }
    factors.numbers(text)?.first { it.isNotEmpty() }?.takeIf { it.length <= 12 }?.toLong()?.takeIf { it > 1 }?.let { n ->
        val parts = primes(n)
        return if (parts.size == 1) "${n(Exact.of(n))} is prime." else "${n(Exact.of(n))} = ${product(parts)}."
    }
    return null
}

private fun primes(number: Long): List<Long> {
    var left = number
    val found = ArrayList<Long>()
    var by = 2L
    while (by * by <= left) if (left % by == 0L) { found += by; left /= by } else by++
    if (left > 1) found += left
    return found
}

private fun product(primes: List<Long>) = primes.groupingBy { it }.eachCount().entries.joinToString(" × ") { (prime, times) -> n(Exact.of(prime)) + when (times) { 1 -> ""; 2 -> "²"; 3 -> "³"; else -> "^$times" } }

private fun n(value: Exact) = written(value.decimal(40) ?: value.rounded(12))
private fun long(value: BigInteger) = value.toString().let { if (it.length > 40) legible(BigDecimal(value)) else written(BigDecimal(value)) }

// ---- Sums ----

/** A number, exact as long as every step on the way was. */
private class Worked(val exact: Exact?, val about: Double) {
    constructor(exact: Exact) : this(exact, exact.toDouble())
}

private fun worked(maths: Maths, long: Map<String, Exact>): Worked = when (maths) {
    is Maths.Number -> Worked(Exact.of(BigDecimal.valueOf(maths.value).toPlainString()))
    is Maths.Letter -> long[maths.name]?.let(::Worked) ?: Worked(null, Maths.constants[maths.name] ?: throw IllegalArgumentException())
    is Maths.Minus -> worked(maths.of, long).let { Worked(it.exact?.let { exact -> Exact.of(0) - exact }, -it.about) }
    is Maths.Pair -> {
        val a = worked(maths.left, long)
        val b = worked(maths.right, long)
        val exact = if (a.exact == null || b.exact == null) null else when (maths.sign) {
            '+' -> a.exact + b.exact
            '-' -> a.exact - b.exact
            '*' -> a.exact * b.exact
            '/' -> a.exact / b.exact
            else -> if (b.exact.whole && b.exact.over.bitLength() < 16) a.exact.power(b.exact.over.toInt())
                else if (b.exact.over.bitLength() < 8 && b.exact.under.bitLength() < 5) a.exact.root(b.exact.under.toInt())?.power(b.exact.over.toInt()) else null
        }
        if (exact != null) Worked(exact) else Worked(null, Maths.Pair(maths.sign, Maths.Number(a.about), Maths.Number(b.about)).value(emptyMap()))
    }
    is Maths.Call -> {
        val of = worked(maths.of, long)
        val exact = of.exact?.let {
            when (maths.name) {
                "sqrt" -> it.root(2)
                "cbrt" -> it.root(3)
                "abs" -> if (it.sign < 0) Exact.of(0) - it else it
                else -> null
            }
        }
        exact?.let(::Worked) ?: Worked(null, clean(Maths.functions.getValue(maths.name)(of.about)))
    }
}

/** The sine of π is 0, not 1.2e-16. */
private fun clean(value: Double) = if (abs(value) < 1e-14) 0.0 else value

private val sign = Regex("""[-+*/^×÷−√!]|\b(?:plus|minus|times|over|divided|multiplied|squared?|cubed?|root|half|third|quarter|power|sin|cos|tan|sine|cosine|tangent|log|ln|logarithm)\b""")
private val aDate = Regex("""\d{1,2}/\d{1,2}(?:/\d{2,4})?|\d{4}\s*[-–]\s*\d{4}|(?:\d+-){2,}\d+|\d{3,}[- ]\d{3,}[- ]?\d*""")
private val turning = setOf("sin", "cos", "tan", "sec", "cosec", "cot")

/**
 * @param sure Whether it began with "what is" or something like it, so that a short sum is not taken for part of a sentence.
 * @param sum What its numbers count.
 */
private fun sum(text: String, sure: Boolean, sum: Bare): String? {
    if (!sign.containsMatchIn(text) || aDate.matches(text)) return null
    if (!sure && !Regex("""^(?:minus\b|-|\(|√|\d|(?:the )?(?:square|cube) root|sin|cos|tan|log|ln|half)""").containsMatchIn(text)) return null
    val inDegrees = Regex("""(?<=\d) ?(?:degrees?|°)""").containsMatchIn(text)
    var plain = text.removePrefix("the ").replace(Regex("""(\d+(?:\.\d+)?) ?(?:degrees?|°)"""), "($1*pi/180)").replace(Regex("""\bhalf of\b"""), "0.5 *").replace(Regex("""\b(?:a |one |1 )?third of\b"""), "(1/3) *").replace(Regex("""\b(?:a |one |1 )?quarter of\b"""), "0.25 *")
        .replace(Regex("""(\d+(?:\.\d+)?)%"""), "($1/100)")
    // Fifteen figures are all that a double can hold, so longer numbers go in as letters.
    val long = HashMap<String, Exact>()
    val spare = ArrayDeque(listOf("a", "b", "c", "k", "m", "n"))
    val lengthy = Regex("""\d[\d.]{14,}""")
    if (lengthy.findAll(plain).count() > spare.size) return null
    plain = lengthy.replace(plain) { match -> spare.removeFirst().also { long[it] = Exact.of(match.value.trimEnd('.')) } }
    val maths = Maths.read(plain) ?: return null
    if (maths is Maths.Number || maths is Maths.Letter || maths.letters.any { it !in long }) return null
    val counted = if (sum.counted === Counted.NOTHING) null else counts(maths, sum) ?: return null
    val answer = try {
        worked(maths, long)
    } catch (_: ArithmeticException) {
        return "You can’t divide by zero, so that has no answer."
    } catch (_: IllegalArgumentException) {
        return null
    }
    if (answer.about.isNaN()) return "That has no answer among the real numbers."
    val question = if (maths is Maths.Call && maths.name == "cbrt") maths.printed().replace("cbrt ", "∛") else if (long.isEmpty() && !inDegrees && '%' !in text) maths.printed() else text.replace(" * ", " × ").replace(Regex("""\bpi\b"""), "π").replace("degrees", "°").replace(" °", "°")
    val turned = turnedBy(maths)
    if (turned != null && !inDegrees && turned.exact != null && abs(turned.about) >= 10) {
        val degrees = Maths.functions.getValue((maths as Maths.Call).name)(Math.toRadians(turned.about))
        return "$question = ${about(clean(degrees))} in degrees. In radians it’s ${about(answer.about)}."
    }
    if (answer.exact == null) return if (answer.about.isInfinite()) "That is too large for me to work out." else "$question ${if (isRound(answer.about)) "=" else "is about"} ${about(answer.about)}."
    if (counted != null) return "${counted.inside(question.replace("/", " ÷ "), only = if (sum.times > 1) null else if (sum.first) 0 else 1)} ${equals(counted.on(answer.exact))}."
    val shares = maths is Maths.Pair && maths.sign == '/' && maths.left is Maths.Number && maths.right is Maths.Number
    val written = if (shares) question.replace("/", " ÷ ") else question
    val result = shown(answer.exact)
    // Nobody wants to hear that 100 divided by 7 is a hundred sevenths.
    return if (shares && result.startsWith("$question, ")) "$written is about ${result.substringAfter("is about ")}." else "$written ${equals(result)}."
}

private fun equals(result: String) = if (result.startsWith("about ")) "is $result" else "= $result"

/** What the result counts: pounds and pounds are pounds, and so are three times so many pounds. Null when it isn't clear. */
private fun counts(maths: Maths, sum: Bare): Counted? {
    fun signs(of: Maths): Set<Char> = if (of is Maths.Pair) signs(of.left) + signs(of.right) + of.sign else if (of is Maths.Minus) signs(of.of) else emptySet()
    val used = signs(maths)
    return when {
        used.isEmpty() -> null
        used.all { it == '+' || it == '-' } -> sum.counted
        maths is Maths.Pair && maths.left is Maths.Number && maths.right is Maths.Number && sum.times == 1 && (maths.sign == '*' || maths.sign == '/' && sum.first) -> sum.counted
        else -> null
    }
}

private fun turnedBy(maths: Maths) = (maths as? Maths.Call)?.takeIf { it.name in turning && it.of is Maths.Number }?.let { worked(it.of, emptyMap()) }

private fun isRound(value: Double) = abs(value * 1000 - Math.rint(value * 1000)) < 1e-9 && abs(value) < 1e9

private fun about(value: Double): String = legible(BigDecimal(value).round(MathContext(if (isRound(value)) 12 else 7)))

/** The whole number or decimal, or the fraction and about how much it is. */
internal fun shown(value: Exact, unit: String = ""): String {
    value.decimal(12)?.let { return legible(it).let { text -> if (value.whole && value.over.bitLength() > 130) text else written(it) } + unit }
    val near = legible(value.rounded(7))
    if (unit.isEmpty() && value.under.bitLength() <= 14 && value.over.bitLength() <= 17) return "${written(BigDecimal(value.over)).replace(",", "")}/${value.under}, which is about $near"
    return "about $near$unit"
}
