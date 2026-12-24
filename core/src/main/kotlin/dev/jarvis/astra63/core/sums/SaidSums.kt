package dev.jarvis.astra63.core.sums

import java.math.BigDecimal
import java.math.RoundingMode

// The many ways in which people ask for a sum aloud: "do 5 plus 4", "take 5 from 9", "a third of 90 pounds", "times that by 2".

private const val N = """(-?\d+(?:\.\d+)?)"""
private const val AND = """(?:,? and |, ?| plus )"""
private val LIST = """$N(?:$AND$N)+"""

/** What a number counts, as it was said or written. */
internal class Counted(private val sign: String, private val word: String) {
    fun on(value: Exact): String = on(value.decimal(12) ?: value.rounded(7), about = value.decimal(12) == null)

    private fun on(value: BigDecimal, about: Boolean): String {
        if (sign.isEmpty()) return (if (about) "about " else "") + written(value) + if (word.isEmpty()) "" else " $word"
        val pence = value.setScale(2, RoundingMode.HALF_UP)
        val money = if (pence.stripTrailingZeros().scale() <= 0) written(pence) else written(pence.setScale(1, RoundingMode.DOWN)).substringBefore('.') + "." + pence.toPlainString().substringAfter('.')
        return (if (about || pence.compareTo(value) != 0) "about " else "") + (if (money.startsWith("−")) "−$sign${money.drop(1)}" else sign + money)
    }

    /** Puts the sign for the money in front of each number of a sum, or the [only] one that had it. A word only stands after the answer. */
    fun inside(question: String, only: Int?): String {
        var at = 0
        return if (sign.isEmpty()) question else NUMBER.replace(question) { if (only == null || at++ == only) on(Exact.of(it.value.replace(",", ""))) else it.value }
    }

    companion object {
        val NOTHING = Counted("", "")
        private val NUMBER = Regex("""\d[\d,]*(?:\.\d+)?""")
    }
}

private val money = Regex("""([£$€]) ?(?=\d)""")
private val things = Regex(
    """(?<=\d) (pounds?|quid|dollars?|euros?|pence|kilos?|kilograms?|kg|grams?|g|ounces?|oz|stone|tons?|tonnes?|miles?|kilometres?|kilometers?|km|metres?|meters?|m|centimetres?|centimeters?|cm|millimetres?|mm|""" +
        """feet|foot|ft|inch(?:es)?|yards?|litres?|liters?|l|millilitres?|ml|pints?|hours?|minutes?|mins?|seconds?|days?|weeks?|months?|years?|calories)\b""",
)

/** A sum without what its numbers count, how many of its numbers said so, and whether the first one did. */
internal class Bare(val text: String, val counted: Counted, val times: Int, val first: Boolean)

private val andPence = Regex("""(\d+) (pounds?|quid|dollars?|euros?) (\d\d)\b""")

/** Null when it counts different things. */
internal fun bare(said: String): Bare? {
    val text = said.replace(andPence, "$1.$3 $2")
    val signs = money.findAll(text).map { it.groupValues[1] }.toList()
    val words = things.findAll(text).map { it.groupValues[1] }.toList()
    if (signs.isEmpty() && words.isEmpty()) return Bare(text, Counted.NOTHING, 0, false)
    if (signs.isNotEmpty() && words.isNotEmpty() || (signs + words.map { it.removeSuffix("s") }).distinct().size > 1) return null
    val plain = text.replace(money, "").replace(things, "")
    val first = if (signs.isNotEmpty()) text.trimStart('(', ' ').startsWith(signs[0]) else things.find(text)!!.range.first == Regex("""\d[\d.]*""").find(text)!!.range.last + 1
    val word = words.maxByOrNull { it.length }.orEmpty().let { if (words.size == 1 && it in ONE) it + "s" else it }
    return Bare(plain, Counted(signs.firstOrNull().orEmpty(), word), signs.size + words.size, first)
}

private val ONE = setOf("pound", "dollar", "euro", "kilo", "kilogram", "gram", "ounce", "ton", "tonne", "mile", "kilometre", "kilometer", "metre", "meter", "centimetre", "centimeter", "yard", "litre", "liter", "pint", "hour", "minute", "min", "second", "day", "week", "month", "year")

private fun numbers(text: String) = Regex(N).findAll(text).map { Exact.of(it.value) }.toList()

private val add = Regex("""(?:add|sum|(?:the )?(?:sum|total) of) ($LIST)(?: together| up)?""")
private val onto = Regex("""add $N (?:to|onto|with) $N""")
private val from = Regex("""(?:subtract|minus|take away|take|deduct) $N (?:away )?from $N""")
private val product = Regex("""(?:multiply|times|(?:the )?product of) $N(?:,? (?:by|with|and|times) |, ?)$N""")
private val more = Regex("""$N more than $N""")
private val less = Regex("""$N less than $N""")
private val into = Regex("""$N into $N""")
private val tables = Regex("""$N (twos|threes|fours|fives|sixes|sevens|eights|nines|tens|elevens|twelves)""")
private val TABLES = listOf("twos", "threes", "fours", "fives", "sixes", "sevens", "eights", "nines", "tens", "elevens", "twelves")
private val tax = Regex("""(?<=\d%) (?:vat|tax|extra|more)\b""")
private val shareOf = Regex("""divide $N by $N""")
private val double = Regex("""(?:double|twice) $N|$N doubled""")
private val triple = Regex("""triple $N|$N tripled""")
private val square = Regex("""square $N""")
private val cube = Regex("""cube $N""")
private val by = Regex("""$N by $N""")
private val pair = Regex(LIST)
private val added = Regex("""(?<=[\d%)]) (?:add|added to|and add) (?=[\d(-])""")
private val taken = Regex("""(?<=[\d%)]) (?:take away|takeaway|take|subtract|and take away) (?=[\d(-])""")

/**
 * The same sum with a sign between its numbers, or [text] as it is.
 *
 * @param what It was asked with "what's" or something like it, so that "5 and 4" can only be a sum.
 */
internal fun reworded(text: String, what: Boolean): String {
    fun Regex.of(sign: String) = matchEntire(text)?.let { match -> match.groupValues.drop(1).filter { it.isNotEmpty() }.let { (a, b) -> "$a $sign $b" } }
    add.matchEntire(text)?.let { match -> return numbersOf(match.groupValues[1]).joinToString(" + ") }
    onto.matchEntire(text)?.let { match -> return "${match.groupValues[2]} + ${match.groupValues[1]}" }
    from.matchEntire(text)?.let { match -> return "${match.groupValues[2]} - ${match.groupValues[1]}" }
    product.of("*")?.let { return it }
    shareOf.of("/")?.let { return it }
    more.matchEntire(text)?.let { match -> return "${match.groupValues[2]} + ${match.groupValues[1]}" }
    less.matchEntire(text)?.let { match -> return "${match.groupValues[2]} - ${match.groupValues[1]}" }
    into.matchEntire(text)?.let { match -> return "${match.groupValues[2]} / ${match.groupValues[1]}" }
    tables.matchEntire(text)?.let { match -> return "${match.groupValues[1]} * ${TABLES.indexOf(match.groupValues[2]) + 2}" }
    for ((asked, times) in listOf(double to 2, triple to 3)) asked.matchEntire(text)?.let { return "$times * ${numbersOf(it.value).first()}" }
    square.matchEntire(text)?.let { return "${it.groupValues[1]}^2" }
    cube.matchEntire(text)?.let { return "${it.groupValues[1]}^3" }
    if (what) {
        by.of("*")?.let { return it }
        if (pair.matches(text)) return numbersOf(text).joinToString(" + ")
    }
    return text.replace(added, " + ").replace(taken, " - ").replace(tax, "")
}

private fun numbersOf(text: String) = Regex(N).findAll(text).map { it.value }.toList()

private val shares = mapOf("half" to (1 to 2), "third" to (1 to 3), "quarter" to (1 to 4), "fifth" to (1 to 5), "sixth" to (1 to 6), "eighth" to (1 to 8), "tenth" to (1 to 10))
private val fraction = Regex("""(?:(a|an|1|2|3|4|5|7) )?(half|thirds?|quarters?|fifths?|sixths?|eighths?|tenths?) of $N|halve $N""")
private val middle = Regex("""(?:the )?(?:average|mean)(?: of| between)? ($LIST)""")
private val apart = Regex("""(?:the )?difference between $N and $N""")
private val goes = Regex("""(?:how many times (?:does|do|will|can) )?$N go(?:es)? into $N""")
private val tip = Regex("""(?:a |the )?$N% (?:tip|service charge)(?: (?:on|for|of|to))? $N|(?:a |the )?tip (?:on|for|of) $N (?:at|of) $N%""")
private val split = Regex("""(?:split|divide|share) $N (?:between|among|amongst|by|into|with|across) $N$PEOPLE?|(?:split|divide|share) $N $N$PEOPLE|$N (?:split|divided|shared)(?: up)? (?:between|among|amongst|into)? ?$N$PEOPLE""")
private const val PEOPLE = """(?: (?:people|persons|friends|ways|of us|of them|parts|equal parts))"""

/** Questions that aren't one sign between numbers. */
internal fun saidAnswer(text: String, of: Counted): String? {
    fraction.matchEntire(text)?.let { match ->
        val (many, share, all, halved) = match.groupValues.drop(1)
        if (halved.isNotEmpty()) return "Half of ${of.on(Exact.of(halved))} is ${of.on(Exact.of(halved) / Exact.of(2))}."
        val (_, under) = shares.getValue(share.removeSuffix("s"))
        val times = many.toLongOrNull() ?: 1
        val name = if (times == 1L) (if (share == "half") "Half" else "A ${share.removeSuffix("s")}") else "${COUNT.getValue(times)} ${share.removeSuffix("s")}s"
        return "$name of ${of.on(Exact.of(all))} is ${of.on(Exact.of(all) * Exact.of(times) / Exact.of(under.toLong()))}."
    }
    middle.matchEntire(text)?.let { match ->
        val all = numbers(match.groupValues[1])
        return "The average of ${all.map(of::on).inWords()} is ${of.on(all.reduce(Exact::plus) / Exact.of(all.size.toLong()))}."
    }
    apart.matchEntire(text)?.let { match ->
        val (a, b) = numbers(match.value)
        return "The difference between ${of.on(a)} and ${of.on(b)} is ${of.on(if (a < b) b - a else a - b)}."
    }
    goes.matchEntire(text)?.let { match ->
        val (a, b) = numbers(match.value)
        if (!a.whole || !b.whole || a.sign <= 0 || b.sign < 0) return null
        val (times, left) = b.over.divideAndRemainder(a.over)
        val often = when (times.toString()) { "0" -> return "${of.on(a)} is more than ${of.on(b)}."; "1" -> "once"; "2" -> "twice"; else -> "${written(times.toBigDecimal())} times" }
        return "${of.on(a)} goes into ${of.on(b)} $often${if (left.signum() == 0) "" else ", with ${of.on(Exact.of(left))} left over"}."
    }
    tip.matchEntire(text)?.let { match ->
        val given = match.groupValues.drop(1)
        val (percent, bill) = if (given[0].isNotEmpty()) given[0] to given[1] else given[3] to given[2]
        val more = Exact.of(bill) * Exact.of(percent) / Exact.of(100)
        return "A $percent% tip on ${of.on(Exact.of(bill))} is ${of.on(more)}, which makes ${of.on(Exact.of(bill) + more)}."
    }
    split.matchEntire(text)?.let { match ->
        val (all, ways) = match.groupValues.drop(1).filter { it.isNotEmpty() }.map { Exact.of(it) }
        if (!ways.whole || ways.sign <= 0) return null
        return "${of.on(all)} split ${written(ways.rounded(12))} ways is ${of.on(all / ways)} each."
    }
    return null
}

private val COUNT = mapOf(2L to "Two", 3L to "Three", 4L to "Four", 5L to "Five", 7L to "Seven")
private fun List<String>.inWords() = dropLast(1).joinToString(", ") + " and " + last()

// ---- Going on with the last answer ----

private val result = Regex("""^[^.!?\n]*(?:.\d+[^.!?\n]*)*(?:=| is| makes)(?: about)? ((?:−|-)?[£$€]?\d[\d,]*(?:\.\d+)?(?: [a-z]+)?)(?: each)?\.$""")

/** The number that the reply [said] ends with, when it only gives one. */
internal fun resultIn(said: String): String? =
    if (said.length > 160) null else result.matchEntire(said.trim())?.groupValues?.get(1)?.replace('−', '-')?.replace(Regex("""(?<=\d),(?=\d{3})"""), "")

private val that = Regex("""\b(?:that|it|this|the (?:answer|result|total|sum|number))\b""")
private val goesOn = Regex("""^(plus|add|minus|subtract|take away|take|times|multiplied by|multiply by|divided by|divide by|over|to the power of|squared|cubed)\b""")
private val signs = mapOf("add" to "plus", "subtract" to "minus", "take away" to "minus", "take" to "minus", "multiplied by" to "times", "multiply by" to "times", "divide by" to "divided by")

/** "times that by 2" or "plus 10", with the [last] result in its place. Null when it says nothing about that. */
internal fun goingOn(asked: String, last: String): String? {
    if (that.containsMatchIn(asked)) return that.replaceFirst(asked, Regex.escapeReplacement(last))
    val sign = goesOn.find(asked)?.value ?: return null
    return "$last ${signs[sign] ?: sign}${asked.substring(sign.length)}"
}
