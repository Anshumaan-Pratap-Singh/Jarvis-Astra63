package dev.jarvis.astra63.core.knowledge

import java.text.Normalizer

/** What a request needs from outside the language model, decided by rules alone. */
internal enum class Need {
    /** Chat, commands, personal questions and sums. */
    None,

    /** A question about the world that an encyclopaedia could answer. */
    Fact,

    /** A question whose answer may have changed since the Wikipedia pack was made. */
    Recent,

    /** Something only the web can answer, such as today's weather. */
    Live,

    /** The owner asked for a web search. */
    Search,
}

/**
 * A request split into the parts that lookups use.
 *
 * @property topic The request without greetings, politeness or the instruction to search.
 */
internal class Question private constructor(val need: Need, val topic: String) {
    companion object {
        fun of(request: String): Question {
            var topic = request.take(MAX_REQUEST).replace('’', '\'').replace(SPACES, " ").trim()
            // "Hey Jarvis, could you please tell me …" can stack several openings.
            while (true) {
                val shorter = topic.replaceFirst(OPENING, "").trim()
                if (shorter == topic || shorter.isEmpty()) break
                topic = shorter
            }
            topic = topic.replace(ENDING, "").trim()

            // One sentence at a time, so that nothing said around the request is searched for.
            for (sentence in topic.split(SENTENCE) + topic) {
                val asked = sentence.replace(ENDING, "").trim()
                SEARCH.firstNotNullOfOrNull { it.matchEntire(asked) }?.let { match ->
                    return Question(Need.Search, match.groupValues[1].trim())
                }
            }
            val need = when {
                WeatherQuestion.of(topic) != null -> Need.Live
                !ASKS.containsMatchIn(topic) && !(request.trimEnd().endsWith('?') && ASKS_LATE.containsMatchIn(topic)) -> Need.None
                PERSONAL.containsMatchIn(topic) || NOT_FACTUAL.containsMatchIn(topic) -> Need.None
                LIVE.containsMatchIn(topic) -> Need.Live
                RECENT.containsMatchIn(topic) -> Need.Recent
                else -> Need.Fact
            }
            return Question(need, topic)
        }
    }
}

/** Lower case, without accents or punctuation, so that spoken words match written titles. */
internal fun normalise(text: String): String {
    val plain = if (text.all { it.code < 128 }) text else Normalizer.normalize(text, Normalizer.Form.NFKD)
    val result = StringBuilder(plain.length)
    for (char in plain) {
        when {
            char.isLetterOrDigit() -> result.append(char.lowercaseChar())
            char == '\'' || char == '’' || Character.getType(char) == Character.NON_SPACING_MARK.toInt() -> Unit
            char == '&' -> result.append(if (result.isEmpty() || result.last() == ' ') "and " else " and ")
            result.isNotEmpty() && result.last() != ' ' -> result.append(' ')
        }
    }
    return result.trimEnd().toString()
}

private const val MAX_REQUEST = 500
private val SPACES = Regex("""\s+""")
internal val SENTENCE = Regex("""(?<=[.?!])\s+""")

private fun words(pattern: String) = Regex(pattern.trimIndent().replace("\n", ""), RegexOption.IGNORE_CASE)

private val OPENING = words(
    """
    ^(?:(?:hey|hi|hello|ok|okay|so|well|um+|uh+|er+|right|now|and|but|also|please|actually|saraswati|jarvis)\b[,.! ]*
    |(?:can|could|would|will) you (?:please |just |quickly )?(?=tell|explain|describe|define|search|look|google|find|check|give)
    |do you (?:happen to )?know (?=who|what|when|where|which|why|how|about|anything about)
    |(?:tell|remind) me (?=who|what|when|where|which|why|how)
    |(?:i want to know|i'd like to know|i would like to know|i was wondering|i wonder|quick question)\b[,: ]*)
    """
)
private val ENDING = words("""[,. ]*\b(?:please|(?<=, )saraswati|jarvis|thanks|thank you|for me)\b[?.! ]*$|[?.! ]+$""")

private const val WEB = "(?:the )?(?:web|internet|online|google|brave|tavily)"
private const val FIND = "(?:search for|search up|look up|look for|find out|find|check|search)"
private val SEARCH = listOf(
    words("""(?:search|check|browse|look on|look at) $WEB(?: and (?:tell me|find out))?(?: for| about|,|:)? (.+)"""),
    words("""(?:do|run) an? (?:web|internet|online|google) search (?:for|on|about) (.+)"""),
    words("""google (?!'s\b|was\b|is\b|has\b|maps\b|drive\b|photos\b|play\b|pay\b|chrome\b)(.+)"""),
    words("""$FIND (.+?) (?:online|(?:on|using|from) $WEB)"""),
    words("""(?:search for|search up|web search) (?!my\b)(.+)"""),
    words("""((?:who|what|when|where|which|why|how)\b.+?)[,.?]? (?:search|check|look) (?:$WEB|it up(?: online)?)"""),
)

private val ASKS = words(
    """
    ^(?:who|whose|whom|what|whats|when|where|which|why|how|(?:in|on|at|from|for|by) (?:what|which|whom)
    |is|are|was|were|did|does|do|has|have|had|can|could|will
    |tell me (?:more )?about|tell me the|anything about|about|define|explain|describe|look up|name (?:the|a|an|one|two|three)
    |give me (?:a |an |some )?(?:summary|overview|explanation|facts?|information|definition)
    |(?:the )?(?:meaning|definition|capital|population|history) of)\b
    """
)

/** "In 2019, who won …?" Speech without a question mark needs one of the openings above. */
private val ASKS_LATE = words("""\b(?:who|whose|what|when|where|which|how (?:many|much|long|old|far|big|tall))\b""")

/** The owner, Jarvis, or something said earlier that a lookup can't know. */
private val PERSONAL = words(
    """
    (?:^|\b(?:do|did|am|was|can|could|should|shall|will|would|have|had|may|must|might|if|when|what|where|why|how|who|that|and|as|than|because) )i\b
    |\b(?:i'm|i've|i'd|i'll|im|my|myself|we|we're|our(?! (?:solar|galaxy|planet|sun|moon|universe|world|atmosphere))|ours|let's|you|you're|your|yours|yourself)\b
    |(?<!tell |give |near )\bme\b|\b(?:is|are|of) mine\b
    |^(?:who|what|where|when|why|how|which)(?:'s|s| is| was| are| were| did| does| do| about)? (?:he|she|it|they|them|him|her|this|that|these|those)\b
    |^(?:is|are|was|were|did|does|do|has|have|had|can|could|will) (?:he|she|they|it|this|that|these|those|someone|anyone|anybody)\b(?!.*\b(?:rain|snow|sunny|windy|cold|hot|warm))
    |^(?:tell me (?:more )?about|about|explain|define|describe) (?:it|this|that|them|him|her|these|those)$
    """
)

/** Clock, phone, small-talk, opinion and arithmetic questions. */
private val NOT_FACTUAL = words(
    """
    \b(?:what time is it|time is it|what (?:day|date|month|year) is it|date today|today's date)\b
    |^(?:what's|whats|what is|tell me) the (?:time|date|day)\b(?! of| that| when)
    |\b(?:timers?|alarms?|reminders?|calendar|torch|flashlight|playlist|volume|screenshot|battery|bluetooth|wi-?fi)\b.*\b(?:left|set|on|off|running|next|active)\b
    |\b(?:left|set|on|running|next)\b.*\b(?:timers?|alarms?|reminders?|calendar)\b
    |^(?:how|what)(?:'s|s| is| are)? (?:up|new|going on|happening|things|life|everything|next|wrong|the plan|the matter|for (?:dinner|lunch|breakfast|tea))$
    |^(?:who|whose|what|when|where|which|why|how|define|explain|describe)$|^(?:who (?:cares|knows)|why bother|which one|what for|how (?:so|much|many|long|far))$
    |^what an? |^about time\b|^how (?:come|about|lovely|nice|funny|sweet|cool|interesting|weird|strange|rude|dare)\b|^(?:what|why|how) (?:about|if|not|else|now)\b|^what(?: the)? (?:hell|heck)\b
    |\b(?:should|favou?rite|recommend)\b
    |^(?:what|which|who|where)(?:'s|s| is| are)? (?:the |a |an |some )?(?:best|good|better|nice|fun)\b(?![- ](?:selling|known))
    |^(?:what|how much)(?:'s|s| is| are)? (?:the (?:sum|product|square root|cube root|factorial) of )?(?!9/11|7/7)[-(]?\d[\d.,]*\s*(?:%|percent|plus|minus|times|divided|multiplied|over|squared|cubed|to the power|[-+*/x×÷^=)]|$)
    |^(?:is|are|do|does|did|can|could|will|has|have|was|were) (?:the )?(?:lights?|door|oven|heating|phone|app|music|microphone|mic)\b
    """
)

/** Answers that go out of date within a day. */
private val LIVE = words(
    """
    \b(?:the|today's|tomorrow's|tonight's) (?:weather|forecast)\b|\bweather (?:forecast (?:for|in)|in|for|like|near|today|tonight|tomorrow)\b
    |\b(?:headlines|(?:in|on) the news|(?:latest|breaking|today's) news|news (?:about|on|today))\b
    |\b(?:rain|raining|snow|snowing|sunny|windy|temperature|hot|cold|warm)\b.*\b(?:today|tonight|tomorrow|outside|now|this (?:morning|afternoon|evening|week|weekend))\b
    |^(?:is|will) it\b.*\b(?:rain|snow|sunny|windy|cold|hot|warm)
    |^what time (?:does|do|is|are|will)\b
    |\b(?:score|result|play|playing|won|win|lost|lose|beat)\b.*\b(?:today|tonight|yesterday|last night|this weekend|right now)\b
    |\b(?:share|stock) prices?\b|\bexchange rate\b|\b(?:bitcoin|ethereum|crypto) price\b|\bprice of (?:bitcoin|ethereum|gold|oil|petrol)\b
    |\b(?:traffic|roadworks|train times|bus times|cancelled|open (?:now|today|tomorrow|late)|opening (?:hours|times)|near me|nearby|in stock)\b
    """
)

private val RECENT = words(
    """
    \b(?:today|tonight|tomorrow|yesterday|currently|latest|newest|recent|recently|nowadays|at the moment|right now|these days|so far|up to date|upcoming
    |(?<!electric |electrical |alternating |direct |ocean |rip |eddy )current (?!in\b|flow)
    |this (?:week|weekend|month|year|season)|next (?:week|month|year|season)|last (?:night|week|month)|still alive
    |breakthroughs?|new (?:research|results?|papers?|work|theor(?:y|em)|proofs?|discover(?:y|ies)|book|album|films?|movies?|songs?|games?|phones?|models?|versions?|releases?|series))\b
    """
)
