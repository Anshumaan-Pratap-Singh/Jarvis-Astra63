package dev.jarvis.astra63.core.visual

import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Something wrong with one line, in words that help whoever wrote it. */
internal class Puzzled(message: String) : Exception(message, null, false, false)

/** A name that nothing has explained yet. A later line may. */
internal class Missing(val name: String, message: String) : Exception(message, null, false, false)

/** A formula as written. Names are looked up later, because a line may use a name before the line that explains it. */
internal sealed interface Node
internal class Constant(val value: Double) : Node
internal class Name(val name: String) : Node
internal class Call(val name: String, val of: List<Node>) : Node

/** What a formula works out to, for the numbers in [Double] slots. */
internal fun interface Code {
    fun at(slots: DoubleArray): Double
}

/**
 * A formula that is ready to use.
 *
 * @property cost About how many steps it takes, so that nothing can be written that is too slow to draw.
 * @property moves Whether it depends on time.
 * @property fixed Whether it is always the same number.
 */
internal class Formula(val code: Code, val cost: Int, val moves: Boolean, val fixed: Boolean) {
    fun at(slots: DoubleArray) = code.at(slots)

    companion object {
        fun of(value: Double) = Formula({ value }, 1, moves = false, fixed = true)
    }
}

private const val DEEPEST = 40
private const val DEEPEST_LET = 400

/** Words that end a formula, unless the picture has explained them as names. */
private val ENDINGS = setOf(
    "from", "to", "for", "start", "starting", "step", "when", "size", "at", "as", "with", "unit", "label", "between", "where", "in", "colour",
    "color", "fill", "radius", "turn", "then", "else", "and", "or", "until", "labelled", "labeled", "over", "by", "on",
)

/** Names that are usually a formula's own, so that 2 x means 2 times x. */
private val USUAL = setOf("x", "t", "s", "u", "i", "j", "k", "n", "r", "theta")

/** Reads one formula at a time from [tokens]. */
internal class FormulaReader(val tokens: List<Token>, private val known: Set<String>, var at: Int = 0) {
    private val end = Token(Kind.End, "", Int.MAX_VALUE, Int.MAX_VALUE, true)
    private var depth = 0
    private var brackets = 0

    /** Whether a space outside brackets separates two formulas, as in circle 0 0 2. */
    var spacesSeparate = false

    fun peek(ahead: Int = 0) = tokens.getOrElse(at + ahead) { end }
    val done get() = at >= tokens.size

    fun read(): Node = deeper { choice() }

    private inline fun <T> deeper(read: () -> T): T {
        if (++depth > DEEPEST) throw Puzzled("the formula has too many brackets inside each other")
        return read().also { depth-- }
    }

    private fun take(vararg signs: String) = peek().sign(*signs).also { if (it) at++ }
    private fun takeWord(vararg words: String) = peek().word(*words).also { if (it) at++ }

    private fun choice(): Node {
        val test = either()
        if (!take("?")) return test
        val yes = deeper { choice() }
        if (!take(":")) throw Puzzled("a ? b needs : c after it")
        return Call("if", listOf(test, yes, deeper { choice() }))
    }

    private fun either(): Node {
        var left = both()
        while (takeWord("or")) left = Call("or", listOf(left, both()))
        return left
    }

    private fun both(): Node {
        var left = compared()
        while (takeWord("and")) left = Call("and", listOf(left, compared()))
        return left
    }

    private fun compared(): Node {
        var not = false
        while (peek().word("not") || peek().sign("!")) { at++; not = !not }
        var left = sum()
        var all: Node? = null
        while (peek().sign("<", ">", "<=", ">=", "==", "=", "!=")) {
            val how = peek().text.let { if (it == "=") "==" else it }
            at++
            val right = sum()
            val test = Call(how, listOf(left, right))
            all = all?.let { Call("and", listOf(it, test)) } ?: test
            left = right
        }
        val found = all ?: left
        return if (not) Call("not", listOf(found)) else found
    }

    private fun sum(): Node {
        var left = product()
        while (peek().sign("+", "-") && !(separated() && !peek(1).spaced)) {
            val how = peek().text
            at++
            left = Call(how, listOf(left, product()))
        }
        return left
    }

    private fun product(): Node {
        var left = signed()
        while (true) left = when {
            peek().sign("*", "/") -> { val how = peek().text; at++; Call(how, listOf(left, signed())) }
            peek().sign("%") && startsValue(peek(1)) && (peek(1).kind != Kind.Word || meant(peek(1))) && !peek(1).word("of") -> { at++; Call("mod", listOf(left, signed())) }
            peek().word("mod") && startsValue(peek(1)) && !peek(1).sign("(") -> { at++; Call("mod", listOf(left, signed())) }
            joins() -> Call("*", listOf(left, power()))
            else -> return left
        }
    }

    /** Whether the next token follows a space that separates formulas. */
    private fun separated() = spacesSeparate && brackets == 0 && peek().spaced

    private fun startsValue(next: Token) = next.kind == Kind.Number || next.kind == Kind.Word || next.sign("(", "-")

    /** Whether the next token multiplies the last one without a sign, as in 2x and 3(x + 1). */
    private fun joins(): Boolean {
        val next = peek()
        if (separated()) return false
        if (next.sign("(", "{")) return at > 0 && (!next.spaced || brackets > 0 || !isTuple())
        if (next.kind != Kind.Word || ends(next)) return false
        return !next.spaced || meant(next)
    }

    private fun meant(next: Token) = plainName(next.text).let { it in USUAL || it in known || isFunction(it) || isConstant(it) }
    private fun ends(word: Token) = word.text.lowercase().let { (it in ENDINGS || it in COLOURS) && plainName(word.text) !in known }

    /** Whether the bracket that comes next holds several values, such as a position. */
    fun isTuple(): Boolean {
        var open = 0
        for (i in at until tokens.size) when {
            tokens[i].sign("(", "[", "{") -> open++
            tokens[i].sign(")", "]", "}") -> if (--open == 0) return false
            open == 1 && (tokens[i].sign(",", "..") || tokens[i].word("to", "from")) -> return true
        }
        return false
    }

    private fun signed(): Node {
        var minus = false
        while (peek().sign("-", "+")) { if (peek().text == "-") minus = !minus; at++ }
        val value = power()
        return if (minus) (value as? Constant)?.let { Constant(-it.value) } ?: Call("neg", listOf(value)) else value
    }

    private fun power(): Node {
        val base = value()
        return if (take("^")) Call("^", listOf(base, deeper { signedPower() })) else base
    }

    private fun signedPower(): Node = if (take("-")) Call("neg", listOf(deeper { signedPower() })) else power()

    private fun value(): Node {
        var found = first()
        while (true) found = when {
            peek().sign("!") && !separated() && !peek(1).sign("=") -> { at++; Call("fact", listOf(found)) }
            peek().sign("%") && !startsValue(peek(1)) -> { at++; Call("/", listOf(found, Constant(100.0))) }
            else -> return found
        }
    }

    private fun first(): Node {
        val token = peek()
        when {
            token.kind == Kind.Number -> { at++; return Constant(token.value) }
            token.sign("(", "[", "{") -> {
                at++
                brackets++
                val inside = deeper { choice() }
                if (!take(")", "]", "}") && !done) throw Puzzled("a bracket is not closed")
                brackets--
                return inside
            }
            token.sign("|") -> {
                at++
                brackets++
                val inside = deeper { choice() }
                if (!take("|")) throw Puzzled("a | is not closed")
                brackets--
                return Call("abs", listOf(inside))
            }
            token.sign("$") -> { at++; return deeper { first() } }
            token.kind != Kind.Word || ends(token) -> throw Puzzled(if (done) "a number is missing at the end" else "a number is missing before “${token.text}”")
        }
        at++
        // Models often write Math.sin or np.sin.
        if (token.word("math", "np", "numpy") && peek().sign(".") && peek(1).kind == Kind.Word) { at++; return deeper { first() } }
        val name = plainName(token.text)
        if (token.word("if") && name !in known) return condition()
        if (name in known || !isFunction(name)) {
            if (!peek().sign("(") || peek().spaced && spacesSeparate && brackets == 0) return Name(name)
            return Call(name, inBrackets())
        }
        if (peek().sign("(") || peek().sign("{")) return Call(name, inBrackets())
        if (peek().sign("^")) {
            at++
            val power = deeper { signedPower() }
            val inner = if (peek().sign("(")) inBrackets() else listOf(bare(name))
            if (power is Call && power.name == "neg" || power is Constant && power.value < 0) return Call("a$name", inner)
            return Call("^", listOf(Call(name, inner), power))
        }
        return Call(name, listOf(bare(name)))
    }

    /** What a function without brackets works on: sin 2x + 1 is sin(2x) + 1. */
    private fun bare(name: String): Node = deeper {
        if (done || !startsValue(peek())) throw Puzzled("$name needs a number in brackets, such as $name(x)")
        var minus = false
        while (take("-")) minus = !minus
        var found = power()
        while (joins() && !isFunction(plainName(peek().text)) && !peek().sign("(")) found = Call("*", listOf(found, power()))
        if (minus) Call("neg", listOf(found)) else found
    }

    private fun condition(): Node {
        val parts = if (peek().sign("(")) inBrackets() else listOf(deeper { either() })
        if (parts.size != 1) return Call("if", parts)
        takeWord("then")
        val yes = deeper { choice() }
        val no = if (takeWord("else")) deeper { choice() } else Constant(0.0)
        return Call("if", listOf(parts[0], yes, no))
    }

    private fun inBrackets(): List<Node> {
        at++
        brackets++
        val parts = ArrayList<Node>()
        while (!done && !peek().sign(")", "}")) {
            parts += deeper { choice() }
            if (!take(",") && !peek().sign(")", "}") && !done) throw Puzzled("there should be a comma or a closing bracket before “${peek().text}”")
        }
        if (!done) at++
        brackets--
        return parts
    }
}

/** Looks names up and turns formulas into [Code]. One for each picture. */
internal class Binder(private val named: Map<String, Let>) {
    /** A line such as let a = 2t, or let f(x) = x². A slider has no [body]. */
    class Let(val name: String, val inputs: List<String> = emptyList(), val body: Node? = null)

    private class Value(val slot: Int, val moves: Boolean)

    private val values = HashMap<String, Value>()
    private val steps = ArrayList<Pair<Int, Formula>>()
    private val busy = HashSet<String>()
    private var depth = 0
    private var work = 0
    var slots = 1
        private set

    /** Where time is. */
    val time = 0

    fun slot() = slots++.also { if (it > 4_000) throw Puzzled("the picture has too many names") }

    /** Where a slider's value goes. */
    fun slider(name: String): Int = values.getOrPut(name) { Value(slot(), false) }.slot

    /** Works out every let, in an order that suits them. */
    fun settle(slots: DoubleArray) { for ((slot, sum) in steps) slots[slot] = sum.at(slots) }

    /** @param own The names that belong to this formula, such as the x of a graph, and their slots. */
    fun bind(node: Node, own: Map<String, Int> = emptyMap()): Formula {
        depth = 0
        work = 0
        return turn(node, own)
    }

    private fun turn(node: Node, own: Map<String, Int>): Formula {
        if (++depth > DEEPEST_LET || ++work > 20_000) throw Puzzled("the formula is too long")
        val found = when (node) {
            is Constant -> Formula.of(node.value)
            is Name -> name(node.name, own)
            is Call -> call(node, own)
        }
        depth--
        if (found.cost > 100_000) throw Puzzled("the formula takes too long to work out")
        return found
    }

    /** Every name in [node] that is not a slider or a let, looking through lets. It includes t. */
    fun free(node: Node, into: MutableSet<String> = LinkedHashSet()): Set<String> {
        when (node) {
            is Constant -> {}
            is Name -> {
                val let = meaning(node.name)
                if (let != null) into += freeIn(let)
                else letters(node.name, emptyMap()).ifEmpty { listOf(node.name) }.forEach { if (it == node.name) into += it else free(Name(it), into) }
            }
            is Call -> {
                val let = if (isSign(node.name)) null else named[node.name] ?: if (isFunction(node.name)) null else meaning(node.name)
                if (let != null) into += freeIn(let) else if (!isFunction(node.name) && !isSign(node.name)) into += node.name
                val counter = if (node.name in SERIES) node.of.firstNotNullOfOrNull { (it as? Name)?.name } else null
                if (counter == null) for (part in node.of) free(part, into)
                else for (part in node.of) into += free(part) - counter
            }
        }
        return into
    }

    private val frees = HashMap<String, Set<String>>()

    private fun freeIn(let: Let): Set<String> {
        val body = let.body ?: return emptySet()
        frees[let.name]?.let { return it }
        frees[let.name] = emptySet()
        return (free(body) - let.inputs.toSet()).also { frees[let.name] = it }
    }

    /** The names in [node] that nothing explains. */
    fun unknown(node: Node): Set<String> = free(node).filterTo(LinkedHashSet()) { it != "t" && it != "time" && !isConstant(it) }

    /** The let or slider called [name], or the only one that differs in capitals alone. */
    private fun meaning(name: String): Let? = named[name]
        ?: if (name == "t" || name == "time" || isConstant(name)) null else named.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value

    /** Reads kx as k times x when both are names. */
    private fun letters(name: String, own: Map<String, Int>): List<String> {
        if (name.length !in 2..12 || name in own || meaning(name) != null || isConstant(name) || name == "time") return emptyList()
        val found = ArrayList<String>()
        var at = 0
        while (at < name.length) {
            val next = (name.length downTo at + 1).firstOrNull { to ->
                val part = name.substring(at, to)
                part != name && (part in own || part in named || part == "t" || part == "x" || part == "pi")
            } ?: return emptyList()
            found += name.substring(at, next)
            at = next
        }
        return found
    }

    private fun name(name: String, own: Map<String, Int>): Formula {
        own[name]?.let { return read(it, moves = false) }
        val let = meaning(name)
        if (let == null) {
            if (name == "t" || name == "time") return read(time, moves = true)
            constant(name)?.let { return Formula.of(it) }
            val parts = letters(name, own)
            if (parts.isNotEmpty()) return parts.map { turn(Name(it), own) }.reduce { a, b -> join(sign("*"), listOf(a, b)) }
            if (isFunction(name)) throw Puzzled("$name needs a number in brackets, such as $name(x)")
            throw Missing(name, "nothing explains “$name”. Add a line such as “let $name = 2” or “slider $name 0 to 10”")
        }
        values[let.name]?.let { if (own.isEmpty() || let.body == null) return read(it.slot, it.moves) }
        val body = let.body ?: return read(slider(let.name), moves = false)
        if (let.inputs.isNotEmpty()) throw Puzzled("${let.name} needs a number in brackets, such as ${let.name}(2)")
        if (!busy.add(let.name)) throw Puzzled("“${let.name}” is worked out from itself")
        try {
            // A let that uses a graph's x is worked out afresh for every x.
            if (freeIn(let).any { it in own }) return turn(body, own)
            values[let.name]?.let { return read(it.slot, it.moves) }
            val sum = turn(body, emptyMap())
            val slot = slot()
            steps += slot to sum
            values[let.name] = Value(slot, sum.moves)
            return read(slot, sum.moves)
        } finally {
            busy -= let.name
        }
    }

    /** Whether [node] uses [name], looking through lets. */
    fun uses(node: Node, name: String) = name in free(node)

    private fun read(slot: Int, moves: Boolean) = Formula({ it[slot] }, 1, moves, fixed = false)

    private fun call(call: Call, own: Map<String, Int>): Formula {
        val let = if (isSign(call.name)) null else named[call.name] ?: if (isFunction(call.name)) null else meaning(call.name)
        if (let != null && let.inputs.isEmpty() || let == null && !isFunction(call.name) && !isSign(call.name)) {
            // a(b + c) is a times (b + c).
            if (call.of.size != 1 || let == null && call.name !in own && call.name != "t" && !isConstant(call.name) && letters(call.name, own).isEmpty()) {
                throw Missing(call.name, "there is no function called “${call.name}”. Use one such as sin, sqrt, max or if(test, a, b)")
            }
            return join(sign("*"), listOf(name(call.name, own), turn(call.of[0], own)))
        }
        if (let != null) return own(let, call, own)
        if (call.name in SERIES) return series(call, own)
        if (call.name == "random" && call.of.size != 1) return random(call, own)
        val how = FUNCTIONS.getValue(call.name)
        if (call.of.size !in how.least..how.most) {
            val count = if (how.least == how.most) "${how.least}" else "${how.least} to ${how.most}"
            throw Puzzled("${call.name} works on $count ${if (how.most == 1) "number" else "numbers"}, not ${call.of.size}")
        }
        return join(how, call.of.map { turn(it, own) })
    }

    private fun own(let: Let, call: Call, own: Map<String, Int>): Formula {
        if (call.of.size != let.inputs.size) throw Puzzled("${let.name} works on ${let.inputs.size} numbers, not ${call.of.size}")
        if (!busy.add(let.name)) throw Puzzled("“${let.name}” is worked out from itself")
        try {
            val given = call.of.map { turn(it, own) }
            val inputs = let.inputs.map { slot() }.toIntArray()
            val body = turn(let.body!!, own + let.inputs.zip(inputs.asIterable()))
            val codes = Array(given.size) { given[it].code }
            return Formula({ slots ->
                for (i in codes.indices) slots[inputs[i]] = codes[i].at(slots)
                body.code.at(slots)
            }, 1 + body.cost + given.sumOf { it.cost }, body.moves || given.any { it.moves }, fixed = false)
        } finally {
            busy -= let.name
        }
    }

    /** sum(k, 1, 5, 1/k), with its parts in any sensible order. */
    private fun series(call: Call, own: Map<String, Int>): Formula {
        val help = "${call.name} needs four parts, such as ${call.name}(k, 1, 5, 1/k)"
        if (call.of.size != 4) throw Puzzled(help)
        val at = call.of.indexOfFirst { it is Name && it.name !in own && it.name !in named }.takeIf { it >= 0 } ?: throw Puzzled(help)
        val rest = call.of.filterIndexed { i, _ -> i != at }
        val slot = slot()
        val inside = own + ((call.of[at] as Name).name to slot)
        val from = turn(rest[if (at == 0) 0 else 1], own)
        val to = turn(rest[if (at == 0) 1 else 2], own)
        val term = turn(rest[if (at == 0) 2 else 0], inside)
        val adds = call.name == "sum"
        val most = if (from.fixed && to.fixed) (to.at(EMPTY) - from.at(EMPTY) + 1).coerceIn(1.0, 200.0).toInt() else 60
        return Formula({ slots ->
            val first = from.code.at(slots)
            val count = to.code.at(slots) - first
            var total = if (adds) 0.0 else 1.0
            if (count.isNaN()) total = Double.NaN
            for (i in 0..minOf(199.0, count + 1e-9).toInt()) {
                if (count < -1e-9) break
                slots[slot] = first + i
                val next = term.code.at(slots)
                if (adds) total += next else total *= next
            }
            total
        }, 2 + most * term.cost, from.moves || to.moves || term.moves, fixed = false)
    }

    /** random() and random(1, 6) differ at every place they are written, and for every turn of a repeat. */
    private fun random(call: Call, own: Map<String, Int>): Formula {
        if (call.of.size > 3) throw Puzzled("random works on up to 3 numbers, such as random(i) or random(1, 6)")
        val given = call.of.map { turn(it, own) }
        val place = slot().toDouble()
        val turns = own.values.toIntArray()
        val low = given.getOrNull(given.size - 2)?.code
        val high = given.lastOrNull()?.code
        val seed = if (given.size == 3) given[0].code else Code { slots -> turns.fold(place) { all, turn -> all * 31 + slots[turn] } }
        return Formula({ slots ->
            val part = chance(seed.at(slots))
            if (low == null || high == null) part else { val from = low.at(slots); from + (high.at(slots) - from) * part }
        }, 4 + given.sumOf { it.cost }, given.any { it.moves }, fixed = false)
    }

    private fun sign(name: String) = FUNCTIONS.getValue(name)

    private fun join(how: Function, of: List<Formula>): Formula {
        val code = how.build(of.map { it.code })
        if (of.isNotEmpty() && of.all { it.fixed }) return Formula.of(code.at(EMPTY))
        return Formula(code, 1 + of.sumOf { it.cost }, of.any { it.moves }, fixed = false)
    }
}

private val EMPTY = DoubleArray(0)
private val SERIES = setOf("sum", "product")

internal class Function(val least: Int, val most: Int, val build: (List<Code>) -> Code)

private inline fun one(crossinline sum: (Double) -> Double) = Function(1, 1) { (a) -> Code { sum(a.at(it)) } }
private inline fun two(crossinline sum: (Double, Double) -> Double) = Function(2, 2) { (a, b) -> Code { sum(a.at(it), b.at(it)) } }

/** The last number may be left out. */
private inline fun some(least: Int, most: Int, vararg missing: Double, crossinline sum: (Double, Double, Double) -> Double) = Function(least, most) { of ->
    val a = of[0]
    val b = of.getOrNull(1) ?: missing[1].let { value -> Code { value } }
    val c = of.getOrNull(2) ?: missing[2].let { value -> Code { value } }
    Code { sum(a.at(it), b.at(it), c.at(it)) }
}

private fun truth(value: Double) = value != 0.0 && !value.isNaN()
private fun number(value: Boolean) = if (value) 1.0 else 0.0

private val SIGN_NAMES = listOf("+", "-", "*", "/", "^", "neg", "<", ">", "<=", ">=", "==", "!=", "and", "or", "not")

private val FUNCTIONS: Map<String, Function> = buildMap {
    put("+", two { a, b -> a + b })
    put("-", two { a, b -> a - b })
    put("*", two { a, b -> a * b })
    put("/", two { a, b -> a / b })
    put("^", Function(2, 2) { (a, b) -> Code { power(a.at(it), b.at(it)) } })
    put("neg", one { -it })
    put("<", two { a, b -> number(a < b) })
    put(">", two { a, b -> number(a > b) })
    put("<=", two { a, b -> number(a <= b) })
    put(">=", two { a, b -> number(a >= b) })
    put("==", two { a, b -> number(abs(a - b) <= 1e-9 * maxOf(1.0, abs(a), abs(b))) })
    put("!=", two { a, b -> number(!(abs(a - b) <= 1e-9 * maxOf(1.0, abs(a), abs(b)))) })
    put("and", two { a, b -> number(truth(a) && truth(b)) })
    put("or", two { a, b -> number(truth(a) || truth(b)) })
    put("not", one { number(!truth(it)) })
    put("if", Function(2, 3) { of ->
        val no = of.getOrNull(2) ?: Code { 0.0 }
        Code { if (truth(of[0].at(it))) of[1].at(it) else no.at(it) }
    })
    put("sin", one { sin(it) })
    put("cos", one { kotlin.math.cos(it) })
    put("tan", one { kotlin.math.tan(it) })
    put("asin", one { kotlin.math.asin(it) })
    put("acos", one { kotlin.math.acos(it) })
    put("atan", Function(1, 2) { of -> if (of.size == 1) Code { kotlin.math.atan(of[0].at(it)) } else Code { kotlin.math.atan2(of[0].at(it), of[1].at(it)) } })
    put("atan2", two { a, b -> kotlin.math.atan2(a, b) })
    put("sec", one { 1 / kotlin.math.cos(it) })
    put("cosec", one { 1 / sin(it) })
    put("cot", one { 1 / kotlin.math.tan(it) })
    put("sinh", one { kotlin.math.sinh(it) })
    put("cosh", one { kotlin.math.cosh(it) })
    put("tanh", one { kotlin.math.tanh(it) })
    put("asinh", one { kotlin.math.asinh(it) })
    put("acosh", one { kotlin.math.acosh(it) })
    put("atanh", one { kotlin.math.atanh(it) })
    put("exp", one { exp(it) })
    put("ln", one { ln(it) })
    put("log", some(1, 2, 0.0, 10.0, 0.0) { a, b, _ -> if (b == 10.0) kotlin.math.log10(a) else ln(a) / ln(b) })
    put("log2", one { kotlin.math.log2(it) })
    put("log10", one { kotlin.math.log10(it) })
    put("sqrt", one { sqrt(it) })
    put("cbrt", one { Math.cbrt(it) })
    put("pow", two { a, b -> power(a, b) })
    put("hypot", two { a, b -> kotlin.math.hypot(a, b) })
    put("abs", one { abs(it) })
    put("sign", one { kotlin.math.sign(it) })
    put("floor", one { floor(it) })
    put("ceil", one { kotlin.math.ceil(it) })
    put("round", some(1, 2, 0.0, 0.0, 0.0) { a, places, _ -> val scale = 10.0.pow(places.coerceIn(0.0, 12.0)); floor(a * scale + 0.5) / scale })
    put("int", one { kotlin.math.truncate(it) })
    put("frac", one { it - floor(it) })
    put("min", Function(1, 20) { of -> val all = of.toTypedArray(); Code { slots -> var best = all[0].at(slots); for (i in 1 until all.size) best = minOf(best, all[i].at(slots)); best } })
    put("max", Function(1, 20) { of -> val all = of.toTypedArray(); Code { slots -> var best = all[0].at(slots); for (i in 1 until all.size) best = maxOf(best, all[i].at(slots)); best } })
    put("mod", two { a, b -> a - b * floor(a / b) })
    put("clamp", some(3, 3) { a, low, high -> if (a < low) low else if (a > high) high else a })
    put("mix", some(3, 3) { a, b, part -> a + (b - a) * part })
    put("fact", one { factorial(it) })
    put("choose", two { n, k -> choose(n, k) })
    put("normal", some(1, 3, 0.0, 0.0, 1.0) { x, mean, sd -> val z = (x - mean) / sd; exp(-z * z / 2) / (sd * sqrt(2 * PI)) })
    put("binomial", some(3, 3) { k, n, p -> if (k < -1e-9 || k > n + 1e-9) 0.0 else choose(n, k) * p.pow(k) * (1 - p).pow(n - k) })
    put("poisson", two { k, mean -> if (k < -1e-9) 0.0 else exp(k * ln(mean) - mean - logGamma(k + 1)) })
    put("random", one { chance(it) })
    put("noise", one { val low = floor(it); val part = it - low; mix(chance(low), chance(low + 1), part * part * (3 - 2 * part)) })
    put("walk", some(1, 2, 0.0, 0.0, 0.0) { steps, seed, _ -> walk(steps, seed) })
    // Handled by the binder, because they introduce a name.
    for (name in SERIES) put(name, Function(4, 4) { Code { 0.0 } })
    for ((other, name) in listOf(
        "arcsin" to "asin", "arccos" to "acos", "arctan" to "atan", "tg" to "tan", "csc" to "cosec", "root" to "sqrt", "sgn" to "sign",
        "signum" to "sign", "factorial" to "fact", "ceiling" to "ceil", "trunc" to "int", "lerp" to "mix", "minimum" to "min",
        "maximum" to "max", "ncr" to "choose", "comb" to "choose", "rand" to "random", "mean" to "avg", "gauss" to "normal", "log1" to "ln",
    )) this[name]?.let { put(other, it) }
}

private fun isSign(name: String) = name in SIGN_NAMES
internal fun isFunction(name: String) = name in FUNCTIONS && name !in SIGN_NAMES

private val CONSTANTS = mapOf(
    "pi" to PI, "tau" to 2 * PI, "e" to Math.E, "deg" to PI / 180, "degree" to PI / 180, "degrees" to PI / 180, "rad" to 1.0, "radians" to 1.0,
    "true" to 1.0, "false" to 0.0, "PI" to PI, "Pi" to PI,
    // Pictures of falling things often use it without saying so.
    "g" to 9.81,
)

internal fun isConstant(name: String) = name in CONSTANTS
private fun constant(name: String) = CONSTANTS[name]

private fun mix(a: Double, b: Double, part: Double) = a + (b - a) * part

private fun power(a: Double, b: Double) = when (b) {
    2.0 -> a * a
    3.0 -> a * a * a
    else -> a.pow(b)
}

/** A number from 0 to 1 that looks random and is always the same for the same [seed]. */
private fun chance(seed: Double): Double {
    var bits = (seed + 0.0).toRawBits() + -0x61c8864680b583ebL
    bits = (bits xor (bits ushr 30)) * -0x40a7b892e31b1a47L
    bits = (bits xor (bits ushr 27)) * -0x6b2fb644ecceee15L
    return ((bits xor (bits ushr 31)) ushr 11) * (1.0 / (1L shl 53))
}

private const val LONGEST_WALK = 2_000
private val walks = ConcurrentHashMap<Double, DoubleArray>()

/** Where somebody is who starts at 0 and steps up or down by 1 at random, [steps] times. */
private fun walk(steps: Double, seed: Double): Double {
    if (!(steps > 0)) return if (steps.isNaN()) steps else 0.0
    if (walks.size > 32) walks.clear()
    val path = walks.getOrPut(seed) {
        DoubleArray(LONGEST_WALK + 1).also { for (i in 1..LONGEST_WALK) it[i] = it[i - 1] + if (chance(seed * 7_919 + i) < 0.5) -1 else 1 }
    }
    val low = minOf(LONGEST_WALK - 1.0, floor(steps)).toInt()
    return mix(path[low], path[low + 1], minOf(1.0, steps - low))
}

private fun factorial(n: Double): Double {
    if (n < 0) return Double.NaN
    if (n > 170) return Double.POSITIVE_INFINITY
    if (n != floor(n)) return exp(logGamma(n + 1))
    var all = 1.0
    for (i in 2..n.toInt()) all *= i
    return all
}

private fun choose(n: Double, k: Double): Double {
    if (!(k > -1e-9 && k < n + 1e-9)) return 0.0
    val some = exp(logGamma(n + 1) - logGamma(k + 1) - logGamma(n - k + 1))
    return if (n == floor(n) && k == floor(k) && some < 1e9) floor(some + 0.5) else some
}

/** Lanczos's approximation. */
private fun logGamma(x: Double): Double {
    if (x < 0.5) return ln(PI / abs(sin(PI * x))) - logGamma(1 - x)
    var all = 0.99999999999980993
    for (i in LANCZOS.indices) all += LANCZOS[i] / (x + i)
    val t = x + LANCZOS.size - 1.5
    return 0.5 * ln(2 * PI) + (x - 0.5) * ln(t) - t + ln(all)
}

private val LANCZOS = doubleArrayOf(
    676.5203681218851, -1259.1392167224028, 771.32342877765313, -176.61502916214059, 12.507343278686905, -0.13857109526572012,
    9.9843695780195716e-6, 1.5056327351493116e-7,
)
