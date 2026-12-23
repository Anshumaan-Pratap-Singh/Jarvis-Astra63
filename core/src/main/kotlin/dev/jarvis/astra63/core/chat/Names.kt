package dev.jarvis.astra63.core.chat

private const val NAMES = "iris|plato|brahma"

// "Plato was Greek" is about someone, and "Plato, set a timer" is not, so a name only counts as calling a character
// after a greeting, before a comma that doesn't begin a list, or before the start of an order or a question.
private val greeted = Regex("""^(\W*(?:hey|hi|hello|ok|okay|oi|thanks|thank you)),?\s+(?:$NAMES)(?=\s*(?:[,.!?]|$|(?:$STARTS)\b))""", RegexOption.IGNORE_CASE)
private val called = Regex("""^\W*(?:$NAMES)(?:\s*[,:!]\s*(?=(?:$STARTS)\b|(?!.*\b(?:and|or)\b))(?!(?:$NAMES|who|which)\b)|\s+(?=(?:$STARTS)\b))(?=\S)""", RegexOption.IGNORE_CASE)
private val after = Regex(""",\s*(?:$NAMES)(?=\s*[.!?]*$)""", RegexOption.IGNORE_CASE)
private val list = Regex(""",.*\b(?:and|or)\b|,.*,""", RegexOption.IGNORE_CASE)

/** How orders and questions begin. */
internal const val STARTS = "please|can you|could you|will you|would you|set|start|cancel|stop|open|turn|remind|remember|forget|note|link|find|show me|draw|tell me|" +
    "what|what['’]s|how|when|where|why|who|who['’]s|do you|are you|i"

private val claimed = Regex("""\b(I['’]m|I am|my name is|my name['’]s|call me)\s+(?:$NAMES|jarvis)\b(?!['’]s)""", RegexOption.IGNORE_CASE)
private val whoAreYou = Regex(
    """^\W*(?:(?:hey|hi|hello|ok|okay|so|and|wait|sorry|but),?\s+)*(?:who are you|who['’]re you|who is this|who am i (?:talking|speaking) (?:to|with)|what are you called|what['’]s your name|what is your name|(?:tell me|say) your name|do you have a name|what (?:should|do|can) i call you|introduce yourself)(?:\s+(?:please|then|again|exactly|now))*\W*$""",
    RegexOption.IGNORE_CASE,
)
private val areYou = Regex("""^\W*(?:(?:hey|hi|hello|ok|okay|so|and|wait|sorry|but),?\s+)*(?:are you|you['’]re|you are|aren['’]t you|is your name|your name is)\s+($NAMES|jarvis)(?:,? right|,? aren['’]t you|\s+now|\s+or\s+(?:$NAMES))?\W*$""", RegexOption.IGNORE_CASE)

/**
 * What a character called [name] says when he is asked who he is, or null. A small model would get it wrong now and
 * then, above all when it reads what another character said earlier in the same chat.
 */
internal fun whoAnswers(request: String, name: String): String? {
    val asked = areYou.find(request)?.groupValues?.get(1)
    if (asked == null && !whoAreYou.containsMatchIn(request)) return null
    val start = if (asked == null) "" else if (asked.equals(name, ignoreCase = true)) "Yes, " else "No, "
    return "${start}I’m $name, your private assistant. I live on this phone."
}

/** The same exchanges, as if [name] had said all the replies. The three characters share one chat, and a model goes on as whoever it was before. */
internal fun List<Exchange>.saidBy(name: String) = map { exchange ->
    val reply = claimed.replace(exchange.reply) { "${it.groupValues[1]} $name" }
    if (reply == exchange.reply) exchange else exchange.copy(reply = reply)
}

/** The request without the name of the character that it is said to, whichever one is on screen. */
internal fun withoutName(request: String): String {
    val start = called.replace(greeted.replace(request) { it.groupValues[1] }, "")
    val plain = if (list.containsMatchIn(start)) start else after.replace(start, "")
    return plain.ifBlank { request }
}
