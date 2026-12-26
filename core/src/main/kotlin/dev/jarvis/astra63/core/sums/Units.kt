package dev.jarvis.astra63.core.sums

// Conversions between units. The sizes are the legal definitions, so the answers are exact.

private enum class Kind { Length, Weight, Volume, Area, Speed, Time, Temperature, Energy, Power, Pressure, Data, Angle, Fuel }

/** @property size How many of the first unit of its [kind] it is. */
private class Unit(val kind: Kind, val size: Exact, val one: String, val many: String, val note: String = "")

private val units: Map<String, Unit> = buildMap {
    /** The first two names are what Jarvis says for one of it and for more. */
    fun put(kind: Kind, size: String, names: String, note: String = "") {
        val all = names.split(',').map { it.trim() }
        val parts = size.split('/')
        val unit = Unit(kind, Exact.of(parts[0]).let { if (parts.size > 1) it / Exact.of(parts[1]) else it }, all[0], all[1], note)
        for (name in all) put(name, unit)
    }
    put(Kind.Length, "1", "metre,metres,m,meter,meters")
    put(Kind.Length, "1000", "kilometre,kilometres,km,kms,kilometer,kilometers,k m")
    put(Kind.Length, "0.01", "centimetre,centimetres,cm,cms,centimeter,centimeters")
    put(Kind.Length, "0.001", "millimetre,millimetres,mm,millimeter,millimeters")
    put(Kind.Length, "0.000001", "micrometre,micrometres,micron,microns,micrometer,micrometers,µm")
    put(Kind.Length, "0.000000001", "nanometre,nanometres,nm,nanometer,nanometers")
    put(Kind.Length, "1609.344", "mile,miles,mi")
    put(Kind.Length, "0.9144", "yard,yards,yd,yds")
    put(Kind.Length, "0.3048", "foot,feet,ft")
    put(Kind.Length, "0.0254", "inch,inches,in,ins")
    put(Kind.Length, "1852", "nautical mile,nautical miles")
    put(Kind.Length, "9460730472580800", "light year,light years,light-year,light-years,lightyear,lightyears")
    put(Kind.Length, "149597870700", "astronomical unit,astronomical units,au")
    put(Kind.Weight, "1", "gram,grams,g,gramme,grammes")
    put(Kind.Weight, "1000", "kilogram,kilograms,kg,kgs,kilo,kilos,kilogramme,kilogrammes")
    put(Kind.Weight, "0.001", "milligram,milligrams,mg")
    put(Kind.Weight, "0.000001", "microgram,micrograms,µg,mcg")
    put(Kind.Weight, "1000000", "tonne,tonnes,metric ton,metric tons")
    put(Kind.Weight, "1016046.9088", "imperial ton,imperial tons,ton,tons", "That’s the British ton. An American one is 2,000 pounds, and a tonne is 1,000 kilograms.")
    put(Kind.Weight, "453.59237", "pound,pounds,lb,lbs")
    put(Kind.Weight, "28.349523125", "ounce,ounces,oz")
    put(Kind.Weight, "6350.29318", "stone,stone,stones,st")
    put(Kind.Volume, "1", "millilitre,millilitres,ml,milliliter,milliliters,cc,cubic centimetre,cubic centimetres,cubic centimeters")
    put(Kind.Volume, "1000", "litre,litres,l,liter,liters")
    put(Kind.Volume, "10", "centilitre,centilitres,cl")
    put(Kind.Volume, "1000000", "cubic metre,cubic metres,cubic meter,cubic meters,m³")
    put(Kind.Volume, "28316.846592", "cubic foot,cubic feet")
    put(Kind.Volume, "568.26125", "pint,pints", "That’s the British pint. An American one is about 473 ml.")
    put(Kind.Volume, "473.176473", "us pint,us pints,american pint,american pints")
    put(Kind.Volume, "4546.09", "gallon,gallons", "That’s the British gallon. An American one is about 3.785 litres.")
    put(Kind.Volume, "3785.411784", "us gallon,us gallons,american gallon,american gallons")
    put(Kind.Volume, "28.4130625", "fluid ounce,fluid ounces,fl oz", "That’s the British fluid ounce. An American one is about 29.57 ml.")
    put(Kind.Volume, "5", "teaspoon,teaspoons,tsp")
    put(Kind.Volume, "15", "tablespoon,tablespoons,tbsp")
    put(Kind.Volume, "250", "cup,cups", "That’s a metric cup of 250 ml. An American one is about 237 ml.")
    put(Kind.Area, "1", "square metre,square metres,square meter,square meters,m²,sqm")
    put(Kind.Area, "1000000", "square kilometre,square kilometres,square kilometer,square kilometers,km²")
    put(Kind.Area, "0.0001", "square centimetre,square centimetres,square centimeters,cm²")
    put(Kind.Area, "2589988.110336", "square mile,square miles")
    put(Kind.Area, "0.09290304", "square foot,square feet,sq ft")
    put(Kind.Area, "0.83612736", "square yard,square yards")
    put(Kind.Area, "0.00064516", "square inch,square inches")
    put(Kind.Area, "4046.8564224", "acre,acres")
    put(Kind.Area, "10000", "hectare,hectares,ha")
    put(Kind.Speed, "1", "metre per second,metres per second,m/s,meters per second")
    put(Kind.Speed, "1000/3600", "kilometre per hour,kilometres per hour,km/h,kph,kmh,kilometers per hour,km per hour,kilometres an hour")
    put(Kind.Speed, "0.44704", "mile per hour,miles per hour,mph,miles an hour")
    put(Kind.Speed, "1852/3600", "knot,knots")
    put(Kind.Speed, "299792458", "speed of light,times the speed of light")
    put(Kind.Time, "1", "second,seconds,sec,secs,s")
    put(Kind.Time, "0.001", "millisecond,milliseconds,ms")
    put(Kind.Time, "60", "minute,minutes,min,mins")
    put(Kind.Time, "3600", "hour,hours,hr,hrs")
    put(Kind.Time, "86400", "day,days")
    put(Kind.Time, "604800", "week,weeks")
    put(Kind.Time, "1209600", "fortnight,fortnights")
    put(Kind.Time, "31536000", "year,years", "That’s a year of 365 days.")
    put(Kind.Temperature, "1", "°C,°C,celsius,c,centigrade,degrees celsius,degrees c,degrees centigrade")
    put(Kind.Temperature, "2", "°F,°F,fahrenheit,f,degrees fahrenheit,degrees f")
    put(Kind.Temperature, "3", "K,K,kelvin,k,kelvins,degrees kelvin")
    put(Kind.Energy, "1", "joule,joules,j")
    put(Kind.Energy, "1000", "kilojoule,kilojoules,kj")
    put(Kind.Energy, "4184", "kilocalorie,kilocalories,kcal,calorie,calories,kcals", "Food calories are really kilocalories.")
    put(Kind.Energy, "3600000", "kilowatt hour,kilowatt hours,kwh,kilowatt-hours")
    put(Kind.Power, "1", "watt,watts,w")
    put(Kind.Power, "1000", "kilowatt,kilowatts,kw")
    put(Kind.Power, "745.69987158227022", "horsepower,horsepower,hp,bhp")
    put(Kind.Pressure, "1", "pascal,pascals,pa")
    put(Kind.Pressure, "1000", "kilopascal,kilopascals,kpa")
    put(Kind.Pressure, "100", "millibar,millibars,mbar,hectopascals,hpa")
    put(Kind.Pressure, "100000", "bar,bar,bars")
    put(Kind.Pressure, "101325", "atmosphere,atmospheres,atm")
    put(Kind.Pressure, "4448.2216152605/0.64516", "psi,psi,pounds per square inch")
    put(Kind.Data, "1", "byte,bytes")
    put(Kind.Data, "1/8", "bit,bits")
    put(Kind.Data, "1000", "kilobyte,kilobytes,kb")
    put(Kind.Data, "1000000", "megabyte,megabytes,mb")
    put(Kind.Data, "1000000000", "gigabyte,gigabytes,gb,gig,gigs")
    put(Kind.Data, "1000000000000", "terabyte,terabytes,tb")
    put(Kind.Data, "1024", "kibibyte,kibibytes,kib")
    put(Kind.Data, "1048576", "mebibyte,mebibytes,mib")
    put(Kind.Data, "1073741824", "gibibyte,gibibytes,gib")
}

private val names = units.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) }
private const val AMOUNT = """(minus |-)?(\d+(?:\.\d+)?(?:/\d+)?|an?|one|half an?|a half)"""
private const val START = """^(?:(?:what's|whats|what is|what are|convert|change|turn|how much is|how much are|how long is|how far is|how heavy is|how tall is|how hot is|how cold is|how big is|calculate|work out|tell me|give me)\s+)?"""

private val first = Regex("""$START$AMOUNT\s*°?\s*(?:degrees\s+)?($names)(?:\s*(?:and\s+)?(\d+(?:\.\d+)?)\s*($names)?)?\s+(?:to|in|into|as|equals? how many|is how many|=)\s+(?:degrees\s+)?($names)$""")
private val second = Regex("""^how (?:many|much)\s+($names)\s+(?:are|is|in|are there in|is there in|are in|is in|make|makes|make up|to)\s+(?:the )?$AMOUNT\s*°?\s*(?:degrees\s+)?($names)(?:\s*(?:and\s+)?(\d+(?:\.\d+)?)\s*($names)?)?$""")

internal fun conversion(asked: String): String? {
    var text = asked.replace(Regex("""(?<=\d),(?=\d{3}(?!\d))"""), "").replace('−', '-').replace(Regex("""(\d+)['′]\s*(\d+)["″]?"""), "$1 feet $2 inches").replace(Regex("""\s+"""), " ").trim()
    text = spelled(text)
    first.matchEntire(text)?.let { match ->
        val (minus, amount, from, more, small, to) = match.destructured
        return converted(minus, amount, from, more, small, to)
    }
    second.matchEntire(text)?.let { match ->
        val (to, minus, amount, from, more, small) = match.destructured
        return converted(minus, amount, from, more, small, to)
    }
    return null
}

/** Digits for number words, but "a" and "one mile" stay. */
private fun spelled(text: String): String = dev.jarvis.astra63.core.visual.digits(text.split(' ')).joinToString(" ")
    .replace(Regex("""(\d+(?:\.\d+)?) million\b""")) { (Exact.of(it.groupValues[1]) * Exact.of(1_000_000)).rounded(30).toPlainString() }
    .replace(Regex("""(\d+) and a half\b"""), "$1.5")

private fun converted(minus: String, amount: String, from: String, more: String, small: String, to: String): String? {
    val source = units.getValue(from)
    val target = units.getValue(to)
    if (source === target) return null
    if (source.kind != target.kind) return "${source.many.sentence()} and ${target.many} measure different things, so I can’t turn one into the other."
    var value = when {
        amount == "a" || amount == "an" || amount == "one" -> Exact.of(1)
        "half" in amount -> Exact.of("0.5")
        '/' in amount -> amount.split('/').let { (a, b) -> if (b.toLong() == 0L) return null else Exact.of(a) / Exact.of(b) }
        else -> Exact.of(amount)
    }
    if (minus.isNotEmpty()) value = Exact.of(0) - value
    if (source.kind == Kind.Temperature) return temperature(value, source, target)
    if (value.sign < 0) return null
    var said = measured(value, source)
    if (more.isNotEmpty()) {
        // "5 foot 11" means inches, and "11 stone 4" means pounds.
        val rest = if (small.isNotEmpty()) units.getValue(small) else when (source.one) { "foot" -> units.getValue("inch"); "stone" -> units.getValue("pound"); "pound" -> units.getValue("ounce"); else -> return null }
        if (rest.kind != source.kind || rest.size >= source.size) return null
        val extra = Exact.of(more)
        said += " " + measured(extra, rest)
        value += extra * rest.size / source.size
    }
    val answer = value * source.size / target.size
    val note = listOf(target.note, source.note).firstOrNull { it.isNotEmpty() && !(it.startsWith("That’s a year") && target.kind == Kind.Time && source.one != "year" && target.one != "year") }.orEmpty()
    return "$said is ${figure(answer)} ${if (answer.compareTo(Exact.of(1)) == 0) target.one else target.many}${split(answer, target)}.${if (note.isEmpty()) "" else " $note"}"
}

private fun measured(value: Exact, unit: Unit) = "${written(value.decimal(20) ?: value.rounded(6))} ${if (value.compareTo(Exact.of(1)) == 0) unit.one else unit.many}"

private fun figure(value: Exact): String = value.decimal(9)?.let(::legible) ?: "about ${legible(value.rounded(if (value >= Exact.of(100_000)) 9 else 6))}"

/** Nobody says 5.905512 feet. */
private fun split(value: Exact, unit: Unit): String {
    val (parts, small) = when (unit.one) { "foot" -> 12 to "inches"; "stone" -> 14 to "pounds"; "hour" -> 60 to "minutes"; else -> return "" }
    if (value.whole || value >= Exact.of(1000) || value < Exact.of(1)) return ""
    val all = (value * Exact.of(parts.toLong())).rounded(20).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
    return ", or ${if ((value * Exact.of(parts.toLong())).whole) "" else "about "}${all / parts} ${if (all / parts == 1L) unit.one else unit.many} ${all % parts} ${if (all % parts == 1L) small.dropLast(if (small == "inches") 2 else 1) else small}"
}

private fun temperature(value: Exact, from: Unit, to: Unit): String? {
    val nine = Exact.of(9) / Exact.of(5)
    val celsius = when (from.many) { "°C" -> value; "°F" -> (value - Exact.of(32)) / nine; else -> value - Exact.of("273.15") }
    if (celsius < Exact.of("-273.15")) return "Nothing can be that cold. Absolute zero is −273.15 °C."
    val answer = when (to.many) { "°C" -> celsius; "°F" -> celsius * nine + Exact.of(32); else -> celsius + Exact.of("273.15") }
    val shown = answer.decimal(6)?.let(::written) ?: "about ${written(answer.rounded(20).setScale(1, java.math.RoundingMode.HALF_UP))}"
    return "${written(value.decimal(20) ?: value.rounded(6))} ${from.many} is $shown ${to.many}."
}

private fun String.sentence() = replaceFirstChar { it.uppercaseChar() }
