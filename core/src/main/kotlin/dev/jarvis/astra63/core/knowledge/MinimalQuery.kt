package dev.jarvis.astra63.core.knowledge

/**
 * The few words to send to a search engine. Keeps only the question itself and removes contact details, addresses,
 * long numbers and phrases about the owner. It can't recognise every private detail, such as a friend's name on its own.
 */
internal fun minimalQuery(topic: String): String {
    val sentences = topic.split(SENTENCE).filter { it.isNotBlank() }.map { it.replaceFirst(INSTRUCTION, "").ifBlank { it } }
    var query = sentences.firstOrNull { !ABOUT_OWNER.containsMatchIn(it) } ?: sentences.firstOrNull().orEmpty()
    for (pattern in PRIVATE) query = query.replace(pattern, " ")
    return inert(query, MAX_REQUEST_CHARS).split(' ')
        .map { word -> word.trim { !it.isLetterOrDigit() && it !in "%£$€+#" } }
        .filter { it.isNotEmpty() }
        .take(MAX_QUERY_WORDS).joinToString(" ").take(MAX_QUERY_CHARS).trim()
}

private const val MAX_REQUEST_CHARS = 500
private const val MAX_QUERY_WORDS = 16
private const val MAX_QUERY_CHARS = 120

/** "Tell me more about": words for Jarvis, not for a search engine. */
private val INSTRUCTION = Regex(
    "^(?:(?:tell|give|show|teach|find) me|let me know|what do you know|explain|describe)" +
        "(?: (?:(?:some|a (?:little|bit|lot)|anything|something|everything|all|more|an?|the|brief|short|quick|further) )*" +
        "(?:(?:information|info|facts?|details?|summary|overview|explanation) )?(?:about|on|of))? +|^about +",
    RegexOption.IGNORE_CASE,
)

private fun private(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

private val ABOUT_OWNER = private("""\b(?:i|i'm|i've|i'd|i'll|im|me|my|mine|we|we're|our)\b(?<!near me)""")
private const val RELATION = "(?:my|our)"
private val PRIVATE = listOf(
    private("""\S+@\S+"""),
    private("""(?:https?://|www\.)\S+"""),
    // Phone, card and account numbers.
    private("""\+?\d(?:[\s().-]?\d){6,}"""),
    // UK postcodes and street addresses.
    private("""\b[a-z]{1,2}\d[a-z\d]? ?\d[a-z]{2}\b"""),
    private("""\b\d{1,4}[a-z]? (?:[a-z']+ ){1,2}(?:street|st|road|rd|avenue|ave|lane|ln|close|drive|way|court|crescent|terrace|place)\b"""),
    // Reasons and asides about the owner: "because I'm seeing Sam".
    private("""[,;]? ?\b(?:because|cause|since|as|and|so|but|if|when|while) (?:i|i'm|i've|i'd|i'll|we|we're|$RELATION)\b.*$"""),
    private("""\b(?:my name is|i am|i'm|i live (?:in|at|on)|call me) [\w']+"""),
    // "for my sister Anna's birthday". Case matters for the name, so it is matched separately.
    Regex("""\b(?:(?:[Ff]or|[Ww]ith|[Tt]o|[Aa]t|[Nn]ear|[Ff]rom|[Oo]f|[Ii]n) )?(?:[Mm]y|[Oo]ur) [\w'’]+(?: [A-Z][\w'’]+)*"""),
    private("""\b(?:near me|around here|for me|to me)\b"""),
)
