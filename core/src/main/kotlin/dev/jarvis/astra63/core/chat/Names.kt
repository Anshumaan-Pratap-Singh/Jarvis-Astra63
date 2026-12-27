package dev.jarvis.astra63.core.chat

/** The name, a common spelling of it, and the one before it, which the owner may still say out of habit. */
private const val NAMES = "(?:saraswath?i|jarvis)"

/** He is asked about these too, because he can speak with their voices. */
private const val VOICES = "iris|plato|brahma"

// "Jarvis is a butler" is about someone, and "Jarvis, set a timer" is not, so a name only counts as calling him
// after a greeting, before a comma that doesn't begin a list, or before the start of an order or a question.
private val greeted = Regex("""^(\W*(?:hey|hi|hello|ok|okay|oi|thanks|thank you)),?\s+(?:$NAMES)(?=\s*(?:[,.!?]|$|(?:$STARTS)\b))""", RegexOption.IGNORE_CASE)
private val called = Regex("""^\W*(?:$NAMES)(?:\s*[,:!]\s*(?=(?:$STARTS)\b|(?!.*\b(?:and|or)\b))(?!(?:$NAMES|who|which)\b)|\s+(?=(?:$STARTS)\b))(?=\S)""", RegexOption.IGNORE_CASE)
private val after = Regex(""",\s*(?:$NAMES)(?=\s*[.!?]*$)""", RegexOption.IGNORE_CASE)
private val list = Regex(""",.*\b(?:and|or)\b|,.*,""", RegexOption.IGNORE_CASE)

/** How orders and questions begin. */
internal const val STARTS = "please|can you|could you|will you|would you|set|start|cancel|stop|open|turn|remind|remember|forget|note|link|find|show me|draw|tell me|" +
    "what|what['’]s|how|when|where|why|who|who['’]s|do you|are you|i"

private const val BEFORE = """^\W*(?:(?:hey|hi|hello|ok|okay|so|and|wait|sorry|but|well|no|right|oh|um|uh|please|yo),?\s+)*(?:$NAMES,?\s+)?"""
private const val AFTER = """(?:,?\s+(?:please|then|again|exactly|now|anyway|by the way|mate|buddy|really|actually|today))*\W*$"""
private const val YOUR = "(?:your|ur|youre|you['’]re)"
private const val MAY = "(?:can|could|will|would|may|might) (?:you|i|we|u) (?:please )?"

private val nameAsked = Regex(
    BEFORE + """(?:what(?:['’]?s| is| was|s) $YOUR (?:(?:own|real|first|full|actual|proper|current) )?name|(?:$MAY|do you )?(?:tell me|say|state|give me|know|have|get|ask|remember|remind me of)(?: again)? (?:what )?$YOUR (?:own )?name(?: is)?|""" +
        """do you have (?:a|your own) name|have you (?:got )?a name|(?:and )?$YOUR name(?: is)?|what do (?:i|we|they|people|you) call (?:you|yourself)|what (?:should|do|can|shall|could|may) (?:i|we) call you|what are you called|what do you go by|what name do you (?:go by|have|use)|""" +
        """(?:i asked|i meant|i was asking|i(?:['’]m| am) asking)(?: for| about)? (?:what )?$YOUR name(?: is)?|i(?:['’]d| would)? (?:want|like) to know (?:what )?$YOUR name(?: is)?|i (?:don['’]?t know|forgot|['’]?ve forgotten) (?:what )?$YOUR name(?: is)?)""" + AFTER,
    RegexOption.IGNORE_CASE,
)
private val whoAreYou = Regex(
    BEFORE + """(?:who (?:exactly )?(?:are|r) (?:you|u)|who['’]re you|who is this|who['’]?s this|who am i (?:talking|speaking) (?:to|with)|who is (?:speaking|talking)|(?:tell me )?who you are|do you know who you are|introduce yourself(?: to me)?)""" + AFTER,
    RegexOption.IGNORE_CASE,
)
private val areYou = Regex(BEFORE + """(?:are you|you['’]re|you are|aren['’]t you|is your name|your name is|i thought you were)\s+($NAMES|$VOICES)(?:,? right|,? aren['’]t you|\s+now|\s+or\s+(?:$NAMES|$VOICES))?\W*$""", RegexOption.IGNORE_CASE)

private val andYours = Regex("""\bmy (?:\w+ )?name(?: is|['’]?s)\b.*\b(?:what(?:['’]?s| is)|and|what about) yours\W*$""", RegexOption.IGNORE_CASE)
private val home = Regex(BEFORE + """(?:where (?:do|r|are) you (?:live|living|based|from|staying)|where (?:is|['’]?s) (?:your )?(?:home|house)|where are you)""" + AFTER, RegexOption.IGNORE_CASE)

/**
 * What he says under his [name] when he is asked who he is, or null. A small model would get it wrong now and then, above
 * all when it reads what the owner is called.
 */
internal fun whoAnswers(request: String, name: String): String? {
    val asked = areYou.find(request)?.groupValues?.get(1)
    return when {
        asked != null -> if (asked.equals(name, ignoreCase = true)) "Yes, I’m $name." else "No, I’m $name."
        nameAsked.containsMatchIn(request) || andYours.containsMatchIn(request) -> "I’m $name."
        // A small model gives the owner's home as its own.
        home.containsMatchIn(request) -> "I live on this phone."
        whoAreYou.containsMatchIn(request) -> "I’m $name, and I live on this phone."
        else -> null
    }
}

/**
 * The same exchanges, as if [name] had said all the replies. In older chats there were three
 * characters, and a model goes on as whoever it was before. It also goes on introducing itself when it reads that it did so.
 */
internal fun List<Exchange>.saidBy(name: String, owner: List<String> = emptyList()) = map { exchange ->
    val reply = withoutIntroductions(exchange.reply, exchange.request, name, owner).replace(", your private assistant. I live on this phone.", ".").ifEmpty { "I’m here." }
    if (reply == exchange.reply) exchange else exchange.copy(reply = reply)
}

/** The request without his name, when it is said to him. */
internal fun withoutName(request: String): String {
    val start = called.replace(greeted.replace(request) { it.groupValues[1] }, "")
    val plain = if (list.containsMatchIn(start)) start else after.replace(start, "")
    return plain.ifBlank { request }
}
