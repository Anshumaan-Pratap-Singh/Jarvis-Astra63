package dev.jarvis.astra63.core.visual

internal enum class Kind { Number, Word, Quote, Sign, End }

/** @property spaced Whether a space comes before it. */
internal class Token(
    val kind: Kind, val text: String, val start: Int, val end: Int, val spaced: Boolean, val value: Double = Double.NaN,
) {
    fun sign(vararg any: String) = kind == Kind.Sign && text in any
    fun word(vararg any: String) = kind == Kind.Word && text.lowercase() in any
}

private const val POWERS = "⁰¹²³⁴⁵⁶⁷⁸⁹"
private const val SUBSCRIPTS = "₀₁₂₃₄₅₆₇₈₉"
private val FRACTIONS = mapOf('½' to 0.5, '¼' to 0.25, '¾' to 0.75, '⅓' to 1 / 3.0, '⅔' to 2 / 3.0)
private val LETTERS = mapOf(
    'α' to "alpha", 'β' to "beta", 'γ' to "gamma", 'δ' to "delta", 'Δ' to "delta", 'ε' to "epsilon", 'θ' to "theta",
    'λ' to "lambda", 'μ' to "mu", 'µ' to "mu", 'π' to "pi", 'ρ' to "rho", 'σ' to "sigma", 'τ' to "tau", 'φ' to "phi",
    'ϕ' to "phi", 'ψ' to "psi", 'ω' to "omega", 'Ω' to "ohm",
)
private val SIGNS = listOf("-->", "...", "->", "=>", "**", "<=", ">=", "==", "!=", ":=", "&&", "||", "..")
private val SAME = mapOf(
    "×" to "*", "·" to "*", "⋅" to "*", "∙" to "*", "**" to "^", "÷" to "/", "∕" to "/", "−" to "-", "–" to "-", "—" to "-",
    "≤" to "<=", "≥" to ">=", "≠" to "!=", "→" to "->", "⟶" to "->", "➜" to "->", "➔" to "->", "⇒" to "->", "=>" to "->", "-->" to "->",
    "…" to "..", "..." to "..", "&&" to "and", "||" to "or", ":=" to "=",
)

/** One name for the ways of writing it: v₀, v_0 and v0, or θ and \theta. */
internal fun plainName(name: String) = buildString(name.length) {
    for (c in name) when {
        c == '_' || c == '\\' -> {}
        c in SUBSCRIPTS -> append('0' + SUBSCRIPTS.indexOf(c))
        c in LETTERS -> append(LETTERS[c])
        else -> append(c)
    }
}

internal fun isLetter(c: Char) = c.isLetter() || c in SUBSCRIPTS

/** Cuts a line into numbers, words, quoted words and signs. Anything is accepted. */
internal fun tokens(line: String): List<Token> {
    val found = ArrayList<Token>()
    var at = 0
    while (at < line.length) {
        val c = line[at]
        if (c.isWhitespace() || c == '\u200b' || c == '\ufeff') { at++; continue }
        val from = at
        val spaced = from > 0 && line[from - 1].isWhitespace()
        fun add(kind: Kind, text: String, value: Double = Double.NaN) {
            found += Token(kind, text, from, at, spaced && (found.isEmpty() || found.last().end < from), value)
        }
        val before = line.getOrNull(at - 1)
        val quoteEnd = if (c in "\"“”„«" || c in "'‘`" && (before == null || !before.isLetterOrDigit())) endOfQuote(line, at) else -1
        when {
            quoteEnd >= 0 -> {
                at = minOf(line.length, quoteEnd + 1)
                add(Kind.Quote, line.substring(from + 1, quoteEnd).replace("\\\"", "\"").trim())
            }
            c.isDigit() || c == '.' && line.getOrNull(at + 1)?.isDigit() == true -> {
                at = endOfNumber(line, at)
                add(Kind.Number, line.substring(from, at), line.substring(from, at).replace("_", "").toDoubleOrNull() ?: Double.NaN)
            }
            c in FRACTIONS -> { at++; add(Kind.Number, c.toString(), FRACTIONS.getValue(c)) }
            c in POWERS || c == '⁻' -> {
                while (at < line.length && (line[at] in POWERS || line[at] == '⁻')) at++
                val power = line.substring(from, at).map { if (it == '⁻') '-' else '0' + POWERS.indexOf(it) }.joinToString("")
                add(Kind.Sign, "^")
                add(Kind.Number, power, power.toDoubleOrNull() ?: Double.NaN)
            }
            c == '√' || c == '∛' -> { at++; add(Kind.Word, if (c == '√') "sqrt" else "cbrt") }
            c == '°' -> { at++; add(Kind.Word, "deg") }
            isLetter(c) || c == '_' || c == '\\' && line.getOrNull(at + 1)?.isLetter() == true -> {
                at++
                while (at < line.length && (isLetter(line[at]) || line[at].isDigit() || line[at] == '_' || inWord(line, at))) at++
                add(Kind.Word, line.substring(from, at))
            }
            else -> {
                val sign = SIGNS.firstOrNull { line.startsWith(it, from) } ?: c.toString()
                at += sign.length
                val same = SAME[sign] ?: sign
                if (c.isSurrogate() || c.code > 0x2190 && same == sign) {
                    while (at < line.length && (line[at].isSurrogate() || line[at].code in 0x200d..0x20ff || line[at].code >= 0xfe00)) at++
                    add(Kind.Word, line.substring(from, at))
                } else add(if (same == "and" || same == "or") Kind.Word else Kind.Sign, same)
            }
        }
    }
    return found
}

/** The apostrophe in Earth's, or the hyphen in north-east when it cannot be a minus. */
private fun inWord(line: String, at: Int) =
    line[at] in "'’" && line[at - 1].isLetter() && line.getOrNull(at + 1)?.isLetter() == true

private fun endOfQuote(line: String, from: Int): Int {
    val single = line[from] in "'‘`"
    for (i in from + 1 until line.length) {
        if (line[i] !in (if (single) "'’`" else "\"“”»") || line[i - 1] == '\\') continue
        // An apostrophe does not close a single quote.
        if (!single || line.getOrNull(i + 1)?.isLetterOrDigit() != true) return i
    }
    return if (single) -1 else line.length
}

private fun endOfNumber(line: String, from: Int): Int {
    var at = from
    fun digits() { while (at < line.length && (line[at].isDigit() || line[at] == '_' && line.getOrNull(at + 1)?.isDigit() == true)) at++ }
    digits()
    if (line.getOrNull(at) == '.' && line.getOrNull(at + 1) != '.' && line.getOrNull(at + 1)?.isLetter() != true) { at++; digits() }
    if (line.getOrNull(at) in setOf('e', 'E')) {
        val sign = if (line.getOrNull(at + 1) in setOf('-', '+')) 2 else 1
        if (line.getOrNull(at + sign)?.isDigit() == true) { at += sign; digits() }
    }
    return at
}
