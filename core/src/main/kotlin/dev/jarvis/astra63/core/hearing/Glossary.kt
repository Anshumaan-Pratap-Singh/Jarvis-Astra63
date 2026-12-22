package dev.jarvis.astra63.core.hearing

/**
 * Puts right the words that a recogniser cannot know from their sound, or has never seen. The owner studies mathematics
 * and statistics, so "arc sign", "poison distribution" and "cochy sequence" have only one meaning. Each rule needs the
 * words around it, so that ordinary sentences stay as they are.
 */
internal object Glossary {
    private fun rule(heard: String, meant: String) = Regex(heard, RegexOption.IGNORE_CASE) to meant

    private const val ARC = "(?:arc|ark|arch)"
    private const val VARIABLE = "(?:\\d*x|ex|eggs|axe|theta|t|\\d+)"
    private const val GRAPH = "(?<=\\b(?:plot|graph|draw|of|sketch) )"

    private val rules = listOf(
        rule("\\b$ARC[- ]?(?:sign|sine|sin)\\b", "arcsine"),
        rule("\\barc(?:s[aeo]n|sun|s in|s an|s and|s n)(?= (?:of )?$VARIABLE\\b)", "arcsine"),
        rule("\\b$ARC[- ]?(?:cosine|co[- ]?sign|cosign|cos|cause)\\b", "arccosine"),
        rule("\\b$ARC[- ]?(?:tangent|tan|ton|ten|tin)\\b", "arctan"),
        rule("${GRAPH}arct(?:[aio]n[ei]x|onics|ics|ic x)\\b", "arctan x"),
        rule("\\b(?:co[- ]?sign|cosian|cosigned)(?= (?:of |squared )?(?:$VARIABLE|wave|curve|rule)\\b)", "cosine"),
        rule("\\b(?:sign|signed)(?= (?:of |squared )?(?:$VARIABLE|squared|wave|curve|rule)\\b)", "sine"),
        rule("(?<=\\b(?:sine|cosine|tan|arcsine|arccosine|arctan) (?:of )?)(?:ex|eggs|axe|ax)\\b", "x"),
        rule("\\b(?:co(?:ch|sh|t|ti|t ?t)[iy]e?|cauti|cauchi|kochi|koshi|cushy|culture)(?=[- ](?:sequences?|criterion|distribution|schwarz|product|integral|theorem|riemann)\\b)", "Cauchy"),
        rule("\\bpoison(?= (?:distribution|process|random variable|variable|rate)\\b)", "Poisson"),
        rule("\\bby ?nomial\\b", "binomial"),
        rule("\\b(?:base|bays|bay's|bass|bayes)(?= (?:theorem|rule|formula)\\b)", "Bayes’"),
        rule("\\bmark ?off(?= (?:chains?|process|property|inequality)\\b)", "Markov"),
        rule("\\b(?:reman|remand|ream an|rieman|ray man)(?= (?:sums?|integral|integrable|hypothesis|surface|zeta)\\b)", "Riemann"),
        rule("\\btailor(?='?s? (?:series|polynomials?|theorem|expansion|approximation)\\b)", "Taylor"),
        rule("\\b(?:lopital|l'?hopital|low pital|la pital|hospital)(?='?s? rule\\b)", "L’Hôpital"),
        rule("\\byou ?clid", "Euclid"),
        rule("\\bdemoivre|\\bde mov(?:e|er|re)(?='?s? (?:theorem|formula)\\b)", "de Moivre"),
    )

    fun fix(text: String): String = rules.fold(text) { fixed, (heard, meant) -> fixed.replace(heard, Regex.escapeReplacement(meant)) }
}
