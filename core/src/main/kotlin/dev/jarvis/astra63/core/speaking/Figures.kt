package dev.jarvis.astra63.core.speaking

/** Holds the words together that are said for one word on the page, so that the lips and the words on the screen keep up. */
internal const val GLUE = '\u00A0'

/**
 * [text] with its figures, units and signs in words, as somebody in Britain reads them. The downloaded voices guess at them:
 * "5 km" came out as "five timer", "9:05" as "nine five", and "x ≥ 2" as "x two". Plain spaces stay where they were, and
 * new ones are [GLUE].
 */
internal fun figuresRead(text: String): String {
    val read = STEPS.fold(text) { now, step -> step(now) }
    return if (text.firstOrNull()?.isLetter() == false) read.replaceFirstChar(Char::uppercase) else read
}

private fun words(vararg parts: String) = parts.filter { it.isNotEmpty() }.joinToString(" ").replace(' ', GLUE)

private fun step(pattern: String, said: (MatchResult) -> String?): (String) -> String {
    val regex = Regex(pattern)
    return { text -> regex.replace(text) { said(it) ?: it.value } }
}

// ---- Numbers ----

private val ONES = "zero one two three four five six seven eight nine ten eleven twelve thirteen fourteen fifteen sixteen seventeen eighteen nineteen".split(' ')
private val TENS = "zero ten twenty thirty forty fifty sixty seventy eighty ninety".split(' ')
private val SIZES = listOf(1_000_000_000_000L to "trillion", 1_000_000_000L to "billion", 1_000_000L to "million", 1_000L to "thousand")
private const val TOO_LONG = 1_000_000_000_000_000L

private fun count(number: Long): String = when {
    number < 20 -> ONES[number.toInt()]
    number < 100 -> TENS[(number / 10).toInt()] + if (number % 10 > 0) "-${ONES[(number % 10).toInt()]}" else ""
    number < 1_000 -> "${count(number / 100)} hundred" + if (number % 100 > 0) " and ${count(number % 100)}" else ""
    else -> SIZES.first { number >= it.first }.let { (size, name) ->
        val rest = number % size
        "${count(number / size)} $name" + if (rest == 0L) "" else if (rest < 100) " and ${count(rest)}" else " ${count(rest)}"
    }
}

private fun oneByOne(digits: String) = digits.map { if (it == '0') "oh" else ONES[it - '0'] }.joinToString(" ")

/** 1066 as "ten sixty-six" and 1905 as "nineteen oh five". */
private fun year(number: Long) = when {
    number % 1_000 < 10 -> count(number)
    number % 100 == 0L -> "${count(number / 100)} hundred"
    number % 100 < 10 -> "${count(number / 100)} oh ${count(number % 100)}"
    else -> "${count(number / 100)} ${count(number % 100)}"
}

/** An amount, such as "1,250", "3.75" or "1889". */
private fun amount(digits: String): String {
    val whole = digits.substringBefore('.').replace(",", "")
    val after = digits.substringAfter('.', "").map { ONES[it - '0'] }
    val number = whole.toLongOrNull()
    val said = if (number == null || number >= TOO_LONG || whole.length > 1 && whole[0] == '0') oneByOne(whole) else count(number)
    return if (after.isEmpty()) said else "$said point ${after.joinToString(" ")}"
}

/** A number as people say it. Four digits from 1100 to 2099 are most likely a year. */
internal fun counted(digits: String): String {
    val number = digits.toLongOrNull()?.takeIf { digits.length == 4 }
    return if (number != null && (number in 1100..1999 || number in 2010..2099)) year(number) else amount(digits)
}

private val UNEVEN = mapOf("one" to "first", "two" to "second", "three" to "third", "five" to "fifth", "eight" to "eighth", "nine" to "ninth", "twelve" to "twelfth")

/** 22 as "twenty-second". */
private fun ordered(number: Long): String {
    val said = count(number)
    val last = said.takeLastWhile { it != ' ' && it != '-' }
    return said.dropLast(last.length) + (UNEVEN[last] ?: if (last.endsWith("y")) last.dropLast(1) + "ieth" else last + "th")
}

private fun plural(word: String) = if (word.endsWith("y")) word.dropLast(1) + "ies" else if (word.endsWith("x")) word + "es" else word + "s"

/** A number, with commas and a fraction or without. */
private const val N = """\d+(?:,\d{3})*(?:\.\d+)?"""

/** Nothing stands before a number that it belongs to. */
private const val APART = """(?<![\d\p{L}.,/:])"""

// ---- Money, times and dates ----

private val MONEY = mapOf("£" to ("pound" to "pence"), "$" to ("dollar" to "cents"), "€" to ("euro" to "cents"))
private val LARGE = mapOf("k" to "thousand", "m" to "million", "mn" to "million", "bn" to "billion", "b" to "billion", "tn" to "trillion", "t" to "trillion")
private const val SHORT = "(?:[kKmMbB]|mn|bn|tn|T)?"
private const val LONG = "(?: (?:thousand|million|billion|trillion)\\b)?"

private fun money(found: MatchResult): String {
    val (sign, digits, short, long) = found.destructured
    val (one, small) = MONEY.getValue(sign)
    val size = LARGE[short.lowercase()].orEmpty()
    val change = digits.substringAfter('.', "")
    if (size.isNotEmpty() || long.isNotEmpty() || change.length != 2) {
        return words(amount(digits), size) + long + GLUE + if (digits == "1" && size.isEmpty() && long.isEmpty()) one else one + "s"
    }
    val whole = digits.substringBefore('.')
    if (whole == "0") return words(count(change.toLong()), small)
    return words(amount(whole), if (whole == "1") one else one + "s", if (change == "00") "" else count(change.toLong()))
}

private const val MONTH = "January|February|March|April|May|June|July|August|September|October|November|December"
private val MONTHS = MONTH.split('|')

private fun date(day: String, month: String, year: String): String? {
    val name = MONTHS.getOrNull(month.toInt() - 1) ?: return null
    return if (day.toInt() in 1..31) words("the", ordered(day.toLong()), "of", name, counted(year)) else null
}

private const val HALF = """(?:[ap]\.m\.?|[AP]\.M\.?|[ap]m\b\.?|[AP]M\b\.?)"""

private fun time(found: MatchResult): String? {
    val (hours, minutes, space, half) = found.destructured
    val hour = hours.toLong()
    val minute = minutes.toLong()
    if (hour > 23 || minute > 59) return null
    val said = when {
        minute > 0 -> "${count(hour)} ${if (minute < 10) "oh " else ""}${count(minute)}"
        half.isNotEmpty() -> count(hour)
        hour == 0L -> "midnight"
        hour <= 12 -> "${count(hour)} o'clock"
        else -> "${count(hour)} hundred"
    }
    return words(said) + halfOfDay(space, half)
}

/** Without the dots, "eight a m" comes out as "eight em". */
private fun halfOfDay(space: String, half: String) = if (half.isEmpty()) space else space.ifEmpty { "$GLUE" } + half.take(1).lowercase() + ".m."

// ---- Units ----

private val UNITS = mapOf(
    "km" to "kilometre", "m" to "metre", "cm" to "centimetre", "mm" to "millimetre", "µm" to "micrometre", "μm" to "micrometre", "nm" to "nanometre", "mi" to "mile", "yd" to "yard",
    "kg" to "kilogram", "g" to "gram", "mg" to "milligram", "µg" to "microgram", "μg" to "microgram", "mcg" to "microgram", "lb" to "pound", "lbs" to "pound", "oz" to "ounce",
    "l" to "litre", "L" to "litre", "ml" to "millilitre", "mL" to "millilitre", "cl" to "centilitre", "dl" to "decilitre", "tbsp" to "tablespoon", "tsp" to "teaspoon",
    "W" to "watt", "kW" to "kilowatt", "MW" to "megawatt", "GW" to "gigawatt", "TW" to "terawatt", "Wh" to "watt-hour", "kWh" to "kilowatt-hour", "MWh" to "megawatt-hour",
    "V" to "volt", "mV" to "millivolt", "kV" to "kilovolt", "A" to "amp", "mA" to "milliamp", "Ah" to "amp-hour", "mAh" to "milliamp-hour", "J" to "joule", "kJ" to "kilojoule", "MJ" to "megajoule",
    "N" to "newton", "kN" to "kilonewton", "Pa" to "pascal", "kPa" to "kilopascal", "hPa" to "hectopascal", "MPa" to "megapascal", "Ω" to "ohm", "kΩ" to "kilohm",
    "KB" to "kilobyte", "kB" to "kilobyte", "MB" to "megabyte", "GB" to "gigabyte", "TB" to "terabyte", "PB" to "petabyte", "dB" to "decibel", "cal" to "calorie", "kcal" to "calorie",
    "h" to "hour", "hr" to "hour", "hrs" to "hour", "min" to "minute", "mins" to "minute", "s" to "second", "sec" to "second", "secs" to "second", "ms" to "millisecond",
)

/** These don't change with the number. */
private val EVEN = mapOf(
    "Hz" to "hertz", "kHz" to "kilohertz", "MHz" to "megahertz", "GHz" to "gigahertz", "THz" to "terahertz", "ft" to "feet", "psi" to "P S I", "mph" to "miles per hour", "kph" to "kilometres per hour",
    "kbps" to "kilobits per second", "Mbps" to "megabits per second", "Gbps" to "gigabits per second", "rpm" to "revolutions per minute", "fps" to "frames per second", "bpm" to "beats per minute", "ppm" to "parts per million",
    "°C" to "degrees Celsius", "°F" to "degrees Fahrenheit", "°" to "degrees", "K" to "kelvin", "%" to "percent",
)
private val UNIT = (UNITS.keys + EVEN.keys).sortedByDescending { it.length }.joinToString("|", "(?:", ")") { Regex.escape(it) }

/** Nobody takes these for a word or a letter, even without a number. */
private const val CLEAR = "(?:km|cm|kg|mg|ml|kWh|kW|MW|GW|mAh|kJ|kcal|Hz|kHz|MHz|GHz|mph|kph|Mbps|Gbps|dB|kPa|hPa|°C|°F)"

/** The signs may have become words already. */
private const val POWER = "(?:[²³]| squared| cubed)?"

/** Words after an amount that it doesn't describe. "A sixty watt bulb", but "a kilometre from here". */
private val LINKS = "of in on at to and or is was are were from for by with as than per a an the each every away ago off apart above below between more less long wide tall high deep thick heavy when if but so that which".split(' ').toSet()

private fun unit(name: String, one: Boolean): String = EVEN[name]?.let { if (one) it.replace("degrees", "degree") else it } ?: UNITS.getValue(name).let { if (one) it else plural(it) }

private fun measured(name: String, power: String, one: Boolean): String {
    if (power.isEmpty()) return words(unit(name, one))
    val square = power == "²" || power == " squared"
    // Seconds have a power, but no area.
    if (name == "s") return words(unit(name, one)) + gap(power) + if (square) "squared" else "cubed"
    return (if (square) "square" else "cubic") + gap(power) + words(unit(name, one))
}

private fun gap(before: String) = if (before.startsWith(' ')) ' ' else GLUE

private fun measure(found: MatchResult): String? {
    val (article, sign, digits, space, name, power, below, belowPower, next) = found.destructured
    // "A 4K film" and "the 1960s" are something else, and so is a capital A in most places.
    if (name == "K" && space.isEmpty() || name == "s" && space.isEmpty() && digits.endsWith("0") && digits != "10") return null
    if (name == "A" && next.isNotEmpty() && next !in setOf("fuse", "plug", "circuit", "supply", "charger", "current")) return null
    val one = digits == "1" || article.isNotEmpty() && next.isNotEmpty() && next !in LINKS
    val per = if (below.isEmpty()) "" else "${GLUE}per$GLUE${measured(below, belowPower, one = true)}"
    return article + words(if (sign.isEmpty()) "" else "minus", amount(digits)) + space.ifEmpty { "$GLUE" } + measured(name, power, one) + per
}

// ---- Fractions and ranges ----

private val PARTS = mapOf("½" to "a half", "¼" to "a quarter", "¾" to "three quarters", "⅓" to "a third", "⅔" to "two thirds", "⅛" to "an eighth")

private fun fraction(found: MatchResult): String? {
    val (above, below, stars) = found.destructured
    val top = above.toLongOrNull()
    val bottom = below.toLongOrNull() ?: return null
    return when {
        above == "24" && below == "7" || above == "9" && below == "11" -> words(count(top!!), count(bottom))
        top == null || stars.isNotEmpty() || bottom == 5L && top >= 5 || bottom == 10L || bottom == 100L -> words(amount(above), "out of", count(bottom))
        top == bottom -> words(count(top), count(bottom))
        bottom !in 2..10 || top > bottom -> words(count(top), "over", count(bottom))
        top == 1L -> words(when (below) { "2" -> "a half"; "4" -> "a quarter"; "8" -> "an eighth"; else -> "a ${ordered(bottom)}" })
        else -> words(count(top), if (below == "4") "quarters" else ordered(bottom) + "s")
    }
}

private fun range(found: MatchResult): String? {
    val (from, dash, to, after) = found.destructured
    val low = from.replace(",", "").toDoubleOrNull() ?: return null
    val high = to.replace(",", "").toDoubleOrNull() ?: return null
    val spaced = dash.startsWith(' ') && dash.endsWith(' ')
    val said = when {
        spaced && '-' in dash && after.isNotEmpty() -> "minus"
        // "1939–45"
        low < high || from.length == 4 && to.length == 2 && !spaced -> "to"
        spaced -> if ('-' in dash) "minus" else return null
        else -> ""
    }
    return words(counted(from)) + if (spaced) " $said " else if (said.isEmpty()) "$GLUE" else "$GLUE$said$GLUE"
}

// ---- Signs ----

private val FUNCTIONS = mapOf("sin" to "sine", "cos" to "cosine", "tan" to "tangent", "log" to "log", "ln" to "natural log", "exp" to "exponential")
private val COMPARED = mapOf(
    "=" to "equals", "≠" to "is not equal to", "≤" to "is at most", "≥" to "is at least", "≈" to "is about", "<" to "is less than", ">" to "is more than",
    "±" to "plus or minus", "+" to "plus", "−" to "minus", "×" to "times", "÷" to "divided by",
)
private val TYPED = listOf(">=" to "≥", "<=" to "≤", "!=" to "≠", "==" to "=", "+/-" to "±", "₀" to "0", "₁" to "1", "₂" to "2", "₃" to "3", "₄" to "4", "₅" to "5", "₆" to "6")
private const val GREEK_LETTERS = "αβγδεζηθικλμνξπρστφχψωΔΣΩΦΨΠΛΓ"
private val GREEK_NAMES = "alpha beta gamma delta epsilon zeta eta theta iota kappa lambda mu nu xi pi rho sigma tau phi chi psi omega delta sigma omega phi psi pi lambda gamma".split(' ')

/** A letter in a sum. The voices read most of them better as capitals, and some only in words. */
private fun letter(name: String) = mapOf("a" to "ay", "e" to "ee", "x" to "ex", "y" to "why")[name] ?: name.uppercase()

private const val RAISED = "⁰¹²³⁴⁵⁶⁷⁸⁹"

/** "to the power of ten", for 2¹⁰ and for 2^10. */
private fun power(raised: String): String? {
    val plain = raised.trim('^', '(', ')', '{', '}').map { if (it in RAISED) '0' + RAISED.indexOf(it) else if (it == 'ⁿ') 'n' else it }.joinToString("")
    if (plain == "2") return "${GLUE}squared"
    if (plain == "3") return "${GLUE}cubed"
    val digits = plain.trimStart('-', '−', '⁻')
    if (digits.length > 6) return null
    return GLUE + words("to the power of", if (digits == plain) "" else "minus", if (digits.first().isDigit()) amount(digits) else digits.uppercase())
}

/** What stands on both sides of a sign keeps its distance. */
private fun between(all: String, said: String) = "${if (all.startsWith(' ')) ' ' else GLUE}${words(said)}${if (all.endsWith(' ')) ' ' else GLUE}"

// ---- Kings, wars and short forms ----

private const val RULERS = "Henry|Louis|George|Edward|Elizabeth|Charles|James|William|Richard|Mary|Philip|Felipe|Napoleon|Nicholas|Alexander|Peter|Catherine|Ivan|Paul|Benedict|Pius|Leo|Gregory|Urban|Innocent|Clement|" +
    "Ramesses|Ramses|Rameses|Ptolemy|Cleopatra|Frederick|Friedrich|Wilhelm|Emmanuel|Gustav|Christian|Otto|Constantine|Darius|Xerxes|Mehmed|Selim|Murad|Suleiman|Thutmose|Amenhotep|Leopold|Ferdinand|Francis|Franz|Joseph|" +
    "Margrethe|Harald|Olav|Robert|David|Edmund|Justinian|Theodosius|Antiochus|Artaxerxes|Cyrus|Alam|Akbar|Shah|Rama|Umberto|Carlos|Alfonso|Pedro|Isabella|Haakon|Baldwin|Stephen"
private const val NUMBERED = "Part|Chapter|Book|Volume|Act|Scene|Phase|Stage|Class|Apollo|Rocky|Bowl|Fantasy|Section|Article|Level|Grade|Mark"

/** "Mary I was queen", but "Mary, I think" and "in Part I went". */
private const val NOT_ME = "(?!I\\b(?!$|['’]s|[.,;:!?)]| (?:was|were|is|of|and|or|began|ended|became|had|in|on|at|to|from|by|as|who|reigned|ruled|died|until)\\b))"
private val ROMAN = Regex("X{0,3}(?:IX|IV|V?I{0,3})")
private val VALUES = mapOf('I' to 1L, 'V' to 5L, 'X' to 10L)

private fun roman(letters: String): Long? {
    if (!ROMAN.matches(letters)) return null
    val each = letters.map(VALUES::getValue)
    return each.withIndex().sumOf { (i, value) -> if (value < (each.getOrNull(i + 1) ?: 0)) -value else value }
}

/** The order matters: whatever comes first has seen the figures as they were written. */
private val STEPS: List<(String) -> String> = listOf(
    { text -> TYPED.fold(text) { now, (typed, sign) -> now.replace(typed, sign) } },
    step("""\bDr\.?(?= [A-Z])""") { "Doctor" },
    step("""\bProf\.(?= [A-Z])""") { "Professor" },
    step("""(?<=\b(?!(?:In|At|Near|From|To|On|And|The|Of|By|For|With|Is|Was) )\p{Lu}[a-z]{1,20} )St(?:\.(?! [A-Z]|$)|(?=\.))""") { "Street" },
    step("""\bSt\.?(?= [A-Z])""") { "Saint" },
    step("""\bvs?\.(?= )|\bvs(?= )""") { "versus" },
    // A sentence that ends with it still ends there.
    step("""\betc(?:\.(?! [A-Z]|$)|(?=\.))""") { words("et cetera") },
    step("""\bapprox\.?(?= )""") { "approximately" },
    step("""\b[Nn]o\.(?= ?\d)""") { "number" },
    step("""\bincl\.(?= )""") { "including" },
    step("""\b($RULERS) $NOT_ME([IVX]+)\b(?!\.[A-Z])""") { found -> roman(found.groupValues[2])?.let { "${found.groupValues[1]} ${words("the", ordered(it))}" } },
    step("""\b((?:$NUMBERED)(?= $NOT_ME)|World War|Type) ([IVX]+)\b""") { found -> roman(found.groupValues[2])?.let { "${found.groupValues[1]} ${words(count(it))}" } },

    step("""([£$€])($N)($SHORT) ?[-–] ?(?:\1)?(?=\d)""") { found -> words(amount(found.groupValues[2]), LARGE[found.groupValues[3].lowercase()].orEmpty(), "to") + GLUE + found.groupValues[1] },
    step("""([£$€]) ?($N)($SHORT)\b($LONG)""", ::money),
    step("""$APART(480|720|1080|1440|2160)p\b""") { found -> words(count(found.groupValues[1].dropLast(2).toLong()), count(found.groupValues[1].takeLast(2).toLong()), "P") },
    step("""$APART(\d+)p\b""") { found -> words(amount(found.groupValues[1]), if (found.groupValues[1] == "1") "penny" else "pence") },
    step("""$APART($N)m(?= (?:people|users|customers|copies|views|downloads|homes|jobs|tonnes|viewers|followers|subscribers|players|years)\b)""") { found -> words(amount(found.groupValues[1]), "million") },

    step("""(?<=\d:\d{2})[-–](?=\d{1,2}:\d{2})|(?<=(?<![\d\p{L}.,/:])\d{1,2})[-–](?=\d{1,2}(?::\d{2})? ?$HALF)""") { "${GLUE}to$GLUE" },
    step("""$APART(\d{1,2}):(\d{2})( ?)($HALF)""", ::time),
    step("""$APART(\d{1,2}):(\d{2})()()(?![:\d])""", ::time),
    step("""$APART(\d{1,2})( ?)($HALF)""") { found -> words(count(found.groupValues[1].toLong())) + halfOfDay(found.groupValues[2], found.groupValues[3]) },
    step("""$APART(\d+):(\d+)(?![:\d])""") { found -> words(counted(found.groupValues[1]), "to", counted(found.groupValues[2])) },
    step("""$APART(\d{1,2})([/.])(\d{1,2})\2(\d{4})\b""") { found -> date(found.groupValues[1], found.groupValues[3], found.groupValues[4]) },
    step("""$APART(\d{4})-(\d{2})-(\d{2})\b(?!-)""") { found -> date(found.groupValues[3], found.groupValues[2], found.groupValues[1]) },
    step("""(\b[Tt]he )?$APART(\d{1,2})(?:st|nd|rd|th)? ($MONTH)\b""") { found ->
        val (the, day, month) = found.destructured
        if (day.toInt() !in 1..31) null else the + words(if (the.isEmpty()) "the" else "", ordered(day.toLong()), "of") + " $month"
    },
    step("""\b($MONTH) (\d{1,2})(?:st|nd|rd|th)?\b(?![:.,-]?\d| ?%)""") { found -> if (found.groupValues[2].toInt() !in 1..31) null else "${found.groupValues[1]} ${words("the", ordered(found.groupValues[2].toLong()))}" },
    // "Wait 30s", but "in his 30s" and "the 30s".
    step("""(?i)\b((?:for|after|every|about|around|within|wait|rest|hold|another|takes|lasts|only) )(\d0)s\b""") { it.groupValues[1] + words(count(it.groupValues[2].toLong()), "seconds") },
    step("""['’]?$APART(\d{2,4})['’]?s\b""") { found ->
        val digits = found.groupValues[1]
        if (!digits.endsWith("0") || digits == "10") null else words(plural(counted(digits)))
    },
    step("""\b([Ii]n|[Ss]ince|[Uu]ntil|[Bb]y|[Ff]rom|[Aa]fter|[Bb]efore|[Yy]ear) (10[1-9]\d)\b(?![.,]?\d| ?%| [a-z]{3,}s\b)""") { found -> "${found.groupValues[1]} ${words(year(found.groupValues[2].toLong()))}" },
    step("""$APART(\d+)(?:st|nd|rd|th)\b""") { found -> found.groupValues[1].toLongOrNull()?.takeIf { it in 1 until TOO_LONG }?.let { words(ordered(it)) } },
    step("""\b([Rr]oom|[Ff]light|[Rr]oute|[Gg]ate) (\d)(\d{2})\b""") { found ->
        val (what, first, rest) = found.destructured
        "$what ${words(count(first.toLong()), if (rest == "00") "hundred" else if (rest[0] == '0') oneByOne(rest) else count(rest.toLong()))}"
    },

    // Versions and addresses, and phone numbers, which come in groups and begin with a nought.
    step("""$APART(\d+(?:\.\d+){2,})(?![\d\p{L}])""") { found -> words(found.value.split('.').joinToString(" point ") { amount(it) }) },
    step("""$APART(0\d{2,4}(?: \d{3,4}){1,3})\b""") { found -> found.value.split(' ').joinToString(" ") { words(oneByOne(it)) } },
    step("""(?<![\d\p{L}.])\.(?=\d)""") { "0." },

    step("""$APART(\d)['′](\d{1,2})(?:["″”]|\b)""") { found -> words(count(found.groupValues[1].toLong()), "foot", count(found.groupValues[2].toLong())) },
    step("""$APART($N)( [-–] |[-–])(?=($N)(?![-\d])( ?=| equals)?)""", ::range),
    step("""(?<=\d) ?x ?(?=\d)""") { found -> between(found.value, "by") },
    step("""((?:\b[Aa]n? )?)(?<![\d\p{L}.,/:)])([-−]?)($N)( ?)($UNIT)($POWER)(?:/($UNIT)($POWER))?(?![\p{L}\d²³]|['’]s)(?=(?: ([a-z]+))?)""", ::measure),
    step("""(\bper )?(?<![\p{L}\d/])($CLEAR|[A-Za-z]{1,3}/(?:h|s|kg|m|l|ml))($POWER)(?![\p{L}\d/])""") { found ->
        val (per, name, power) = found.destructured
        val (above, below) = name.split('/').let { it[0] to it.getOrNull(1) }
        if (above !in UNITS && above !in EVEN) null
        else if (below == null) per + measured(above, power, one = per.isNotEmpty())
        else per + words(unit(above, one = false), "per") + GLUE + measured(below, power, one = true)
    },
    step("""(?<![\d/])(?<!\d )(?:1/2|½)(?= an? )""") { "half" },
    step("""(\d+)?([½¼¾⅓⅔⅛])""") { found -> words(if (found.groupValues[1].isEmpty()) "" else "${amount(found.groupValues[1])} and", PARTS.getValue(found.groupValues[2])) },
    step("""$APART(\d{1,3}) (?=[1-7]/[2348]\b)""") { found -> "${words(amount(found.groupValues[1]))} and$GLUE" },
    step("""$APART(\d+(?:\.\d+)?)/(\d+)(?![\d/])(?=( stars?)?)""", ::fraction),

    step("""\bd([a-z])/d([a-z])\b""") { found -> words("dee", letter(found.groupValues[1]), "by dee", letter(found.groupValues[2])) },
    step("""\b([fgh])\(([a-z])\)""") { found -> words(found.groupValues[1].uppercase(), "of", found.groupValues[2].uppercase()) },
    step("""\b(sin|cos|tan|log|ln|exp)\(([^()\s]{1,8})\)""") { found -> words(FUNCTIONS.getValue(found.groupValues[1]), "of", found.groupValues[2]) },
    step("""(?<=[\p{L}\d)])(?:⁻?[$RAISED]+|ⁿ|\^(?:[-−]?(?:\d+|[a-z]\b)|\([-−]?(?:\d+|[a-z])\)|\{[-−]?(?:\d+|[a-z])\}))""") { found -> power(found.value) },
    step("""(?<=\S)([²³])""") { found -> "$GLUE${if (found.value == "²") "squared" else "cubed"}" },
    // "E = mc²" is said letter by letter.
    step("""(?<== ?)([a-z]{2})(?=[$GLUE ](?:squared|cubed)|[.,;)]|$)""") { found -> words(found.value.toList().joinToString(" ") { letter("$it") }) },
    step("""(?<![\p{L}\p{M}])(\d*)([$GREEK_LETTERS])(\p{L}?)(?!\p{L})""") { found -> words(found.groupValues[1], GREEK_NAMES[GREEK_LETTERS.indexOf(found.groupValues[2])], found.groupValues[3].uppercase()) },
    // Alone, these are read as "uh", nothing and "ee".
    step("""(?<![\p{L}\p{M}\d'’])[aeAE](?= ?[=≠≤≥≈<>±+−×÷]| (?:squared|cubed|equals)\b|$GLUE(?:squared|cubed))|(?<=[=≠≤≥≈<>±+−×÷] ?)[aeAE](?![\p{L}\p{M}'’]| (?!(?:and|or|then|is|if|when|for|squared|cubed|plus|minus|times|equals)\b)[a-z]{2})""") { found -> letter(found.value.lowercase()) },
    step("""(?<![\p{L}\p{M}'’.])y(?= ?[=≠≤≥≈<>±+−×÷)]|[ -]ax[ei]s| (?:squared|cubed|equals)\b|$GLUE(?:squared|cubed))|(?<=[=≠≤≥≈<>±+−×÷(] ?|\d|\bx and |\bx or |\bx, ?)y(?![\p{L}\p{M}'’])""") { letter("y") },
    step("""(?<![\p{L}\d])([A-Za-z0-9]|ay|ee|why|\d+[a-z])( ?[=≠≤≥≈<>] ?)(?=[\p{L}\d(π√−±-])""") { found -> found.groupValues[1] + between(found.groupValues[2], COMPARED.getValue(found.groupValues[2].trim())) },
    step("""(?<=[\p{L}\d)%]) ?[=≠≤≥≈<>±+−×÷] ?(?=[\p{L}\d($√−±-])""") { found -> between(found.value, COMPARED.getValue(found.value.trim()).removePrefix("is ")) },
    step("""[≤≥≈<>±+] ?(?=[\d$√])""") { found -> words(COMPARED.getValue(found.value.trim()).removePrefix("is ")) + if (found.value.endsWith(' ')) ' ' else GLUE },
    step("""√ ?""") { words("the square root of") + GLUE },
    step("""∛ ?""") { words("the cube root of") + GLUE },
    step("∞") { "infinity" },
    step("""\bH2O\b""") { words("H two O") },
    step("""\bC\+\+""") { words("C plus plus") },
    step("""(?<=[\d\p{L}])\+(?![\p{L}\d+])""") { "${GLUE}plus" },
    step("""\b([A-G])#""") { found -> "${found.groupValues[1]}${GLUE}sharp" },
    step("""#(?=\d)""") { "number$GLUE" },
    step("""(?<= )&(?= )""") { "and" },
    step("""(?<=\b[A-Z])&(?=[A-Z]\b)""") { "${GLUE}and$GLUE" },
    step("""(?<=\w)@(?=\w)""") { "${GLUE}at$GLUE" },
    step("""(?<=[\p{L}\d])/(?=(?:second|minute|hour|day|night|week|month|year|person|student|page|word|token|unit|litre|mile)\b)""") { "${GLUE}per$GLUE" },
    step("""(?<=\p{L}{2})/(?=\p{L}{2})""") { "$GLUE" },
    step("""(?<![\d\p{L}.,)$GLUE])[-−](?=\d)""") { "minus$GLUE" },
    step("""$APART(\d+)x\b(?= (?:as|faster|slower|more|less|better|bigger|larger|smaller|cheaper|quicker|speed))""") { found -> words(amount(found.groupValues[1]), "times") },
    step("""$APART(\d+)([a-z])\b""") { found -> words(amount(found.groupValues[1]), found.groupValues[2]) },
    step("""(?<![\p{L}\d]|\d\.)($N)(?![\p{L}\d])""") { found -> words(counted(found.value)) },
)
