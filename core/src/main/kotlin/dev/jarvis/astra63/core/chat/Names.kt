package dev.jarvis.astra63.core.chat

private const val NAMES = "iris|plato|brahma"

// "Plato was Greek" is about someone, and "Plato, set a timer" is not, so a name only counts as calling a character
// after a greeting, before a comma that doesn't begin a list, or before the start of an order or a question.
private val greeted = Regex("""^(\W*(?:hey|hi|hello|ok|okay|oi|thanks|thank you)),?\s+(?:$NAMES)(?=\s*(?:[,.!?]|$|(?:$STARTS)\b))""", RegexOption.IGNORE_CASE)
private val called = Regex("""^\W*(?:$NAMES)(?:\s*[,:!]\s*(?=(?:$STARTS)\b|(?!.*\b(?:and|or)\b))(?!(?:$NAMES|who|which)\b)|\s+(?=(?:$STARTS)\b))(?=\S)""", RegexOption.IGNORE_CASE)
private val after = Regex(""",\s*(?:$NAMES)(?=\s*[.!?]*$)""", RegexOption.IGNORE_CASE)
private val list = Regex(""",.*\b(?:and|or)\b|,.*,""", RegexOption.IGNORE_CASE)

private const val STARTS = "please|can you|could you|will you|would you|set|start|cancel|stop|open|turn|remind|remember|forget|note|link|find|show me|draw|tell me|" +
    "what|what['’]s|how|when|where|why|who|who['’]s|do you|are you|i"

/** The request without the name of the character that it is said to, whichever one is on screen. */
internal fun withoutName(request: String): String {
    val start = called.replace(greeted.replace(request) { it.groupValues[1] }, "")
    val plain = if (list.containsMatchIn(start)) start else after.replace(start, "")
    return plain.ifBlank { request }
}
