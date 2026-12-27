package dev.jarvis.astra63.core.memory

import dev.jarvis.astra63.core.notes.withoutLinks

private fun phrase(text: String) = Regex("\\b(?:$text)\\b", RegexOption.IGNORE_CASE)

private val secretWords = phrase(
    "pass ?(?:word|code|phrase|key)s?|pins?(?: (?:code|number)s?)?|cvv2?|cvc|security (?:code|number|answer|question)s?|" +
        "(?:card|account|sort|iban|national insurance|social security|ni|passport|driving licen[cs]e|tax|nhs) ?(?:number|code|no)s?|" +
        "iban|(?:credit|debit|bank) (?:card|details?)s?|(?:api|secret|private|encryption|licen[cs]e|recovery|backup) (?:key|code|token)s?|" +
        "seed phrase|recovery phrase|access token|auth(?:entication|enticator)? code|verification code|one[- ]time (?:code|password)|otp|2fa|" +
        "memorable (?:word|information|date)|log ?in (?:details|is|code)|" +
        "(?:door|gate|alarm|safe|entry|key ?pad|padlock|lock|access|unlock|garage|building|voicemail) (?:code|combination|combo)s?|" +
        "combination (?:to|for|is|of)|mother's maiden name|mum's maiden name",
)
private val cardDigits = Regex("(?<![\\d+])(?:\\d[ -]?){12,18}\\d(?!\\d)")
private val spokenDigits = phrase("(?:(?:oh|zero|one|two|three|four|five|six|seven|eight|nine|double|triple)[ ,-]+){7,}\\w+")

/** Eight or more characters mixing letters, digits and symbols, such as "Tr0ub4dor&3". */
private val generatedPassword = Regex("(?<!\\S)(?=\\S*[A-Za-z])(?=\\S*\\d)(?=\\S*[!#$%^&*_=+?~|\\\\<>{}\\[\\]])\\S{8,}(?!\\S)")
/** A key that says whose it is, such as "sk-…" or "ghp_…". The same rules are in `shared-memory/lib/secrets.js`. */
private val namedKey = Regex("\\b(?:sk|pk|rk|xox[a-z]|gh[a-z]|github|glpat)[-_](?=[\\w-]*\\d)[\\w-]{12,}", RegexOption.IGNORE_CASE)
private val longToken = Regex("\\b(?=\\w*[A-Za-z])(?=\\w*\\d)\\w{20,}\\b")

/** Passwords, PINs, card numbers and the like. These are never stored, even when the owner asks. */
internal fun holdsSecret(text: String): Boolean {
    val plain = tidy(text)
    return listOf(secretWords, cardDigits, spokenDigits, generatedPassword, namedKey, longToken).any { it.containsMatchIn(plain) }
}

private val notSecret = phrase("(?:linear |convex |affine |good |best )?combination of")
private val formula = Regex("\\S*[()=^{}<>|\\\\]\\S*")

/** [holdsSecret] for notes, where "P(A|B)=0.5" and "a linear combination of vectors" are mathematics. */
internal fun noteHoldsSecret(text: String): Boolean {
    // The brackets of a link would make "[[Exam 2026]]" look like a password.
    val plain = notSecret.replace(tidy(withoutLinks(text)), "")
    return holdsSecret(plain) && holdsSecret(formula.replace(plain, "x"))
}

private val dontSave = Regex(
    "\\b(?:do not|don't|dont|never|please don't|no need to|you needn't) " +
        "(?:save|store|remember|record|keep|log|memori[sz]e|note|learn|write down)(?: (?:this|that|it|anything|any of (?:this|that|it)|" +
        "what i(?:'m about to| just|'ve just)? (?:said|say|told you|tell you)|(?:this|that|the) (?:one|bit|part|next bit|conversation)))" +
        "(?: (?:down|either|though|please|to memory|in your memory|from this|i say|i just said|i said))*|" +
        "\\b(?:this is|that's|that was|strictly)? ?off the record\\b|\\bforget (?:that )?i (?:just )?(?:said|mentioned|told you) (?:that|this|it|anything)\\b",
    RegexOption.IGNORE_CASE,
)

/** What is left of a request once "don't save this" is taken out, or null when it was never said. */
internal fun withoutDontSave(text: String): String? {
    val plain = tidy(text)
    val asked = dontSave.find(plain) ?: return null
    return plain.removeRange(asked.range).trim(' ', ',', '.', ':', ';', '-', '!')
        .replace(Regex("^(?:and|but|so|because|please|ok(?:ay)?|saraswati|jarvis|hey saraswati|hey jarvis)\\b[ ,]*|[ ,]*\\b(?:please|(?<=, )saraswati|jarvis|ok(?:ay)?)$", RegexOption.IGNORE_CASE), "")
        .trim(' ', ',', '.', ':')
}
