package dev.jarvis.astra63.core.visual

import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.acosh
import kotlin.math.asin
import kotlin.math.asinh
import kotlin.math.atanh
import kotlin.math.atan
import kotlin.math.cbrt
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.cosh
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.math.tanh

/** A formula the owner typed or said, such as "x squared minus three x". */
internal sealed interface Maths {
    data class Number(val value: Double) : Maths
    data class Letter(val name: String) : Maths
    data class Minus(val of: Maths) : Maths
    data class Pair(val sign: Char, val left: Maths, val right: Maths) : Maths
    data class Call(val name: String, val of: Maths) : Maths

    fun value(letters: Map<String, Double>): Double = when (this) {
        is Number -> value
        is Letter -> constants[name] ?: letters[name] ?: Double.NaN
        is Minus -> -of.value(letters)
        is Pair -> {
            val a = left.value(letters)
            val b = right.value(letters)
            when (sign) {
                '+' -> a + b
                '-' -> a - b
                '*' -> a * b
                '/' -> a / b
                else -> a.pow(b)
            }
        }
        is Call -> functions.getValue(name)(of.value(letters))
    }

    /** Every letter that is not a constant. */
    val letters: Set<String>
        get() = when (this) {
            is Number -> emptySet()
            is Letter -> if (name in constants) emptySet() else setOf(name)
            is Minus -> of.letters
            is Pair -> left.letters + right.letters
            is Call -> of.letters
        }

    /** As the picture language writes it. */
    fun formula(): String = when (this) {
        is Number -> plain(value)
        is Letter -> name
        is Minus -> "-" + of.formula(2)
        is Pair -> when (sign) {
            '+' -> "${left.formula()} + ${right.formula()}"
            '-' -> "${left.formula()} - ${right.formula(2)}"
            '*' -> "${left.formula(2)}*${right.formula(3)}"
            '/' -> "${left.formula(2)}/${right.formula(4)}"
            else -> "${left.formula(5)}^${right.formula(5)}"
        }
        is Call -> "$name(${of.formula()})"
    }

    /** As a book prints it: 2x² − 3x. */
    fun printed(): String = when (this) {
        is Number -> plain(value).replace('-', '−')
        is Letter -> symbols[name] ?: name
        is Minus -> "−" + of.printed(2)
        is Pair -> when (sign) {
            '+' -> "${left.printed()} + ${right.printed()}"
            '-' -> "${left.printed()} − ${right.printed(2)}"
            '*' -> {
                val a = left.printed(2)
                val b = right.printed(3)
                if (b.first().isDigit() || a.last().isLetterOrDigit() && b.first().isLetter() && (a.length > 1 && a.last().isLetter() || b.length > 1 && b[1].isLetter())) {
                    if (b.first().isDigit()) "$a × $b" else "$a $b"
                } else a + b
            }
            '/' -> "${left.printed(2)}/${right.printed(4)}"
            else -> {
                if (left is Call && right is Number) return "${left.name}${small(right.printed()) ?: "^${right.printed()}"} ${left.of.printed(3)}"
                val power = right.printed()
                left.printed(5) + (small(power) ?: "^${right.printed(5)}")
            }
        }
        is Call -> if (name == "sqrt") "√" + of.printed(5) else if (name == "abs") "|${of.printed()}|" else "${books[name] ?: name} " + of.printed(3).let { if (it.startsWith("−")) "($it)" else it }
    }

    /** As someone says it. */
    fun said(): String = when (this) {
        is Number -> plain(value).replace("-", "minus ")
        is Letter -> name
        is Minus -> "minus ${of.said()}"
        is Pair -> when (sign) {
            '+' -> "${left.said()} plus ${right.said()}"
            '-' -> "${left.said()} minus ${right.said()}"
            '*' -> if ((left is Number || left is Letter) && right !is Number) "${left.said()} ${right.said()}" else "${left.said()} times ${right.said()}"
            '/' -> "${left.said()} over ${right.said()}"
            else -> if (left is Call && right is Number && right.value in 2.0..3.0) "${spoken[left.name] ?: left.name} ${if (right.value == 2.0) "squared" else "cubed"} ${left.of.said()}" else when (right) {
                Number(2.0) -> "${left.said()} squared"
                Number(3.0) -> "${left.said()} cubed"
                is Number -> "${left.said()} to the power of ${right.said()}"
                else -> "${left.said()} to the ${right.said()}"
            }
        }
        is Call -> "${spoken[name] ?: name} ${of.said()}"
    }

    private val strength
        get() = when (this) {
            is Number -> if (value < 0) 1 else 6
            is Letter -> 6
            is Minus -> 1
            is Pair -> when (sign) {
                '+', '-' -> 1
                '*' -> 3
                '/' -> 2
                else -> 4
            }
            is Call -> 5
        }

    private fun formula(least: Int) = formula().let { if (strength < least) "($it)" else it }
    private fun printed(least: Int) = printed().let { if (strength < least) "($it)" else it }

    companion object {
        private const val SMALL_FROM = "0123456789−n"
        private const val SMALL = "⁰¹²³⁴⁵⁶⁷⁸⁹⁻ⁿ"
        private fun small(power: String) = if (power.all { it in SMALL_FROM }) power.map { SMALL[SMALL_FROM.indexOf(it)] }.joinToString("") else null
        internal val constants = mapOf("pi" to Math.PI, "e" to Math.E)
        private val symbols = mapOf("pi" to "π")
        private val spoken = mapOf(
            "sin" to "sine", "cos" to "cosine", "sqrt" to "the square root of", "cbrt" to "the cube root of", "abs" to "the size of", "tan" to "tan",
            "exp" to "e to the", "ln" to "the natural log of", "log" to "log",
            "asin" to "arcsine", "acos" to "arccosine", "atan" to "arctan", "sec" to "sec", "cosec" to "cosec", "cot" to "cot",
            "sinh" to "hyperbolic sine", "cosh" to "hyperbolic cosine", "tanh" to "hyperbolic tan",
            "asinh" to "inverse hyperbolic sine", "acosh" to "inverse hyperbolic cosine", "atanh" to "inverse hyperbolic tan",
            "sgn" to "the sign of", "floor" to "the floor of", "ceil" to "the ceiling of",
        )
        private val books = mapOf(
            "asin" to "arcsin", "acos" to "arccos", "atan" to "arctan", "asinh" to "arsinh", "acosh" to "arcosh", "atanh" to "artanh",
        )
        internal val functions: Map<String, (Double) -> Double> = mapOf(
            "sin" to ::sin, "cos" to ::cos, "tan" to ::tan, "asin" to ::asin, "acos" to ::acos, "atan" to ::atan,
            "sinh" to ::sinh, "cosh" to ::cosh, "tanh" to ::tanh, "exp" to ::exp, "ln" to ::ln, "log" to ::log10,
            "sqrt" to ::sqrt, "cbrt" to ::cbrt, "abs" to { x: Double -> abs(x) },
            "sec" to { x: Double -> 1 / cos(x) }, "cosec" to { x: Double -> 1 / sin(x) }, "cot" to { x: Double -> 1 / tan(x) },
            "asinh" to { x: Double -> asinh(x) }, "acosh" to { x: Double -> acosh(x) }, "atanh" to { x: Double -> atanh(x) },
            "sgn" to { x: Double -> sign(x) }, "floor" to { x: Double -> floor(x) }, "ceil" to { x: Double -> ceil(x) },
        )

        /** The formula that these words are, from the first to the last. Null if anything in them is not maths. */
        fun read(text: String): Maths? = MathsReader(mathsTokens(text) ?: return null).whole()

        /** The same for a formula that has a y and a z as well. */
        fun readInSpace(text: String): Maths? = MathsReader(mathsTokens(text, space = true) ?: return null).whole()
    }
}

/** 2.0 is written 2, and nothing gets a long tail of digits. */
internal fun plain(value: Double): String =
    if (abs(value) < 1e15 && value == Math.rint(value)) value.toLong().toString()
    else "%.4f".format(java.util.Locale.UK, value).trimEnd('0').trimEnd('.')

private val unicode = listOf(
    "²" to "^2", "³" to "^3", "⁴" to "^4", "**" to "^", "√" to " sqrt ", "π" to " pi ", "θ" to " theta ", "×" to "*", "·" to "*", "÷" to "/",
    "−" to "-", "–" to "-", "—" to "-", "’" to "'",
)

// Longest first. The right-hand sides are tokens separated by spaces. What a recogniser mishears is here too.
private val phrases: List<Pair<List<String>, String>> = listOf(
    "to the power of minus" to "^^ -", "to the power of" to "^^", "to the power" to "^^", "raised to the power of" to "^^", "raised to the" to "^^", "raised to" to "^^",
    "to the" to "^^",
    "square root of" to "root of", "the square root of" to "root of", "square root" to "sqrt", "the root of" to "root of", "root" to "sqrt", "route" to "sqrt",
    "cube root of" to "cbrt of", "the cube root of" to "cbrt of", "cube root" to "cbrt",
    "all over" to "//", "all divided by" to "//", "divided by" to "/", "over" to "/", "multiplied by" to "*", "times" to "*", "plus" to "+", "add" to "+", "minus" to "-", "negative" to "-", "take away" to "-",
    "squared" to "^ 2", "square" to "^ 2", "cubed" to "^ 3", "cube" to "^ 3",
    "secant" to "sec", "cosecant" to "cosec", "co secant" to "cosec", "csc" to "cosec", "cotangent" to "cot", "co tangent" to "cot",
    "signum" to "sgn", "ceiling" to "ceil",
    "sine" to "sin", "sines" to "sin", "sign" to "sin", "signs" to "sin", "signed" to "sin",
    "cosine" to "cos", "co sine" to "cos", "co sign" to "cos", "cosign" to "cos", "cause" to "cos", "coz" to "cos", "tangent" to "tan",
    "natural logarithm of" to "ln", "natural log of" to "ln", "the natural log of" to "ln", "natural log" to "ln", "logarithm of" to "log", "logarithm" to "log",
    "exponential of" to "exp", "the absolute value of" to "abs", "absolute value of" to "abs", "modulus of" to "abs", "mod" to "abs",
    "open brackets" to "(", "open bracket" to "(", "close brackets" to ")", "close bracket" to ")",
    "ex" to "x", "eggs" to "x", "axe" to "x", "ax" to "x", "ecks" to "x", "cosian" to "cos", "pie" to "pi", "theta" to "x", "a half" to "( 1 / 2 )", "half" to "( 1 / 2 )", "a third" to "( 1 / 3 )", "a quarter" to "( 1 / 4 )", "quarter" to "( 1 / 4 )",
    "two thirds" to "( 2 / 3 )", "three quarters" to "( 3 / 4 )",
).map { (words, tokens) -> words.split(' ') to tokens }.sortedByDescending { it.first.size }

private val sines = listOf("sine", "sin", "sign", "signs", "sines", "signed", "sighing")
private val cosines = listOf("cosine", "cos", "cosign", "co sine", "co sign", "cause", "coz", "coast")
private val tangents = listOf("tan", "tangent", "tam")

/** "Sine" and "sign" sound the same, and "arc sign" can only be the maths one. Here are all the ways to say an inverse. */
private val inverses: List<Pair<List<String>, String>> = buildList {
    for ((heard, name) in listOf(sines to "sin", cosines to "cos", tangents to "tan")) for (word in heard) {
        for (before in listOf("arc", "ark", "arch", "art", "inverse", "the inverse", "inverse of", "the inverse of", "ac")) add("$before $word" to "a$name")
        for (joined in listOf("arc", "ark", "arch")) if (' ' !in word) add("$joined$word" to "a$name")
        for (after in listOf("inverse", "to the minus one", "to the minus 1", "to the power of minus one", "to the power of minus 1")) add("$word $after" to "a$name")
        for (before in listOf("hyperbolic")) add("$before $word" to "${name}h")
        for (before in listOf("inverse hyperbolic", "arc hyperbolic")) add("$before $word" to "a${name}h")
    }
    for ((word, name) in listOf("shine" to "sinh", "sinch" to "sinh", "cosh" to "cosh", "tanch" to "tanh", "than" to "tanh")) add(word to name)
}.map { (words, name) -> words.split(' ') to name }.sortedByDescending { it.first.size }

private val small = listOf(
    "zero", "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "eleven", "twelve", "thirteen", "fourteen", "fifteen",
    "sixteen", "seventeen", "eighteen", "nineteen",
).withIndex().associate { it.value to it.index } + mapOf("nought" to 0, "oh" to 0, "won" to 1)
private val tens = listOf("twenty", "thirty", "forty", "fifty", "sixty", "seventy", "eighty", "ninety").withIndex().associate { it.value to (it.index + 2) * 10 }
private val powers = mapOf("fourth" to 4, "fifth" to 5, "sixth" to 6, "seventh" to 7, "eighth" to 8, "ninth" to 9, "tenth" to 10)

/** "two hundred and five", "minus three point five" and so on, turned into digits. Other words stay as they are. */
internal fun digits(words: List<String>): List<String> {
    val result = ArrayList<String>()
    var i = 0
    while (i < words.size) {
        var value = small[words[i]] ?: tens[words[i]]
        if (value == null) {
            result += words[i++]
            continue
        }
        fun unit() {
            val next = words.getOrNull(i)?.let { small[it] }?.takeIf { it in 1..9 } ?: return
            if (words[i - 1] in tens) { value = value!! + next; i++ }
        }
        i++
        unit()
        for ((name, size) in listOf("hundred" to 100, "thousand" to 1_000)) {
            if (words.getOrNull(i) != name) continue
            value = value!! * size
            i++
            val after = if (words.getOrNull(i) == "and") i + 1 else i
            val rest = words.getOrNull(after)?.let { small[it] ?: tens[it] } ?: continue
            value = value!! + rest
            i = after + 1
            unit()
            if (size == 100) continue
            if (words.getOrNull(i) == "hundred") { value = value!! - rest + rest * 100; i++ }
        }
        var text = value.toString()
        if (words.getOrNull(i) == "point") {
            val after = words.drop(i + 1).takeWhile { it in small && small.getValue(it) < 10 }
            if (after.isNotEmpty()) {
                text += "." + after.joinToString("") { small.getValue(it).toString() }
                i += 1 + after.size
            }
        }
        result += text
    }
    return result
}

private val token = Regex("""\d+(?:\.\d+)?|\.\d+|[a-z]+(?:'[a-z]+)?|\^|[-+*/()|]""")
private val names = Maths.functions.keys + setOf("pi", "^^", "of")

/** Null when a word is not maths. "^^" is a spoken power, which takes in more than a written one. */
private fun mathsTokens(text: String, space: Boolean = false): List<String>? {
    var plain = text.lowercase()
    if (space) plain = plain.replace(Regex("""\b(?:why|wye)\b"""), "y").replace(Regex("""\b(?:zed|zee|said)\b"""), "z").replace(Regex("""\b([yz])(\d)\b"""), "$1^$2")
    for ((from, to) in unicode) plain = plain.replace(from, to)
    plain = plain.replace(Regex("""\bx(\d)\b"""), "x^$1").replace(Regex("""\b(sin|cos|tan)\s*(?:\^\s*(?:\(\s*-\s*1\s*\)|-\s*1)|⁻¹)"""), "a$1")
    if (token.replace(plain, "").isNotBlank()) return null
    val words = digits(token.findAll(plain).map { it.value }.toList())
    val tokens = ArrayList<String>()
    var i = 0
    while (i < words.size) {
        val phrase = (inverses.asSequence() + phrases).firstOrNull { (say, _) -> i + say.size <= words.size && say.indices.all { words[i + it] == say[it] } }
        if (phrase != null) {
            tokens += phrase.second.split(' ')
            i += phrase.first.size
            continue
        }
        val word = words[i++]
        when {
            !word[0].isLetter() || word in names -> tokens += word
            word in powers && tokens.lastOrNull() == "^^" -> { tokens[tokens.lastIndex] = "^"; tokens += powers.getValue(word).toString() }
            word == "nth" && tokens.lastOrNull() == "^^" -> { tokens[tokens.lastIndex] = "^"; tokens += "n" }
            // "to x squared" is how a recogniser hears "two x squared".
            (word == "to" || word == "too") && tokens.lastOrNull().let { it == null || it in listOf("+", "-", "sin", "cos", "tan") } -> tokens += "2"
            word.length == 1 && (word !in setOf("i", "o", "y") || space && word == "y") -> tokens += word
            else -> tokens += run(word, space) ?: return null
        }
    }
    // t is the time in the picture language, so a graph against t is drawn against x.
    return if (space || "x" in tokens) tokens else tokens.map { if (it == "t") "x" else it }
}

/** "mx", "sinx" and "xcosx" without spaces. */
private fun run(word: String, space: Boolean): List<String>? {
    val parts = ArrayList<String>()
    var rest = word
    while (rest.isNotEmpty()) {
        val name = names.filter { it.length > 1 && rest.startsWith(it) && it != "of" }.maxByOrNull { it.length }
        val part = name ?: rest.take(1).takeIf { it in setOf("x", "a", "b", "c", "k", "m", "n") || space && it in setOf("y", "z") } ?: return null
        parts += part
        rest = rest.drop(part.length)
    }
    return parts.takeIf { "x" in it || space && ("y" in it || "z" in it) }
}

private class MathsReader(private val tokens: List<String>) {
    private var at = 0
    private val next get() = tokens.getOrNull(at)
    private fun take(token: String) = (next == token).also { if (it) at++ }

    fun whole(): Maths? = try {
        sum().takeIf { at == tokens.size }
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun sum(): Maths {
        var left = product()
        while (next == "+" || next == "-") left = Maths.Pair(tokens[at++][0], left, product())
        while (take("//")) left = Maths.Pair('/', left, product())
        return left
    }

    private fun product(): Maths {
        if (take("-")) return product().let { if (it is Maths.Number) Maths.Number(-it.value) else Maths.Minus(it) }
        var left = signed()
        while (true) {
            left = when {
                next == "*" || next == "/" -> Maths.Pair(tokens[at++][0], left, signed())
                startsFactor() -> Maths.Pair('*', left, power())
                else -> return left
            }
        }
    }

    /** Only something that can follow a factor without a sign between them, so not a number. */
    private fun startsFactor() = next.let { it != null && it != "of" && (it[0].isLetter() || it == "(") }

    private fun signed(): Maths = when {
        take("-") -> signed().let { if (it is Maths.Number) Maths.Number(-it.value) else Maths.Minus(it) }
        take("+") -> signed()
        else -> power()
    }

    private fun power(): Maths {
        val base = atom()
        return raised(base)
    }

    private fun raised(base: Maths): Maths = when {
        take("^") -> {
            // Nobody who types e^2x means e² times x.
            val wide = base == Maths.Letter("e") && next?.get(0)?.isDigit() == true && tokens.getOrNull(at + 1) == "x"
            Maths.Pair('^', base, if (wide) run() else signed())
        }
        take("^^") -> Maths.Pair('^', base, run(divides = true))
        else -> base
    }.let { if (it !== base && next == "^") raised(it) else it }

    /** Factors written side by side, as in "sine two x" or "e to the minus x over two". */
    private fun run(divides: Boolean = false): Maths {
        if (take("-")) return Maths.Minus(run(divides))
        var left = power()
        while (true) {
            left = when {
                next == "/" && divides -> { at++; Maths.Pair('/', left, power()) }
                next in Maths.functions || next == "root" -> return left
                startsFactor() -> Maths.Pair('*', left, power())
                else -> return left
            }
        }
    }

    private fun atom(): Maths {
        val token = requireNotNull(next)
        at++
        return when {
            token[0].isDigit() || token[0] == '.' -> Maths.Number(token.toDouble())
            token == "(" -> sum().also { require(take(")")) }
            token == "|" -> Maths.Call("abs", sum().also { require(take("|")) })
            // "The square root of x plus one" is nearly always one root.
            token == "root" -> { require(take("of")); Maths.Call("sqrt", sum()) }
            token in Maths.functions -> call(token)
            token[0].isLetter() && token != "of" -> Maths.Letter(token)
            else -> throw IllegalArgumentException()
        }
    }

    private fun call(name: String): Maths {
        // sin²x and "sine squared x".
        val power = if (next == "^" && tokens.getOrNull(at + 1)?.toDoubleOrNull() != null) { at += 2; Maths.Number(tokens[at - 1].toDouble()) } else null
        take("of")
        val call = Maths.Call(name, if (next == "(") bracket() else run())
        return if (power == null) call else Maths.Pair('^', call, power)
    }

    private fun bracket(): Maths {
        at++
        return sum().also { require(take(")")) }
    }
}
