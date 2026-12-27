package dev.jarvis.astra63.core.speaking

import dev.jarvis.astra63.core.language.surelyEnglish

/** A word or two that are heard at once, while the reply itself is still being thought of. They stand nowhere in the text. */
class Opening(val words: String, val sound: Utterance.Sound)

/** For a question, for something to do, and for something that the owner only tells. The voices say all of these clearly, which they don't do with "Hm". */
private val ASKED = listOf("Let's see.", "Well,", "Let me think.", "Let me see.")
private val TO_DO = listOf("Right,", "All right.")
private val TOLD = listOf("I see.", "Right,")

/** Everything that [openingFor] can choose, so that a voice can have it ready. */
val OPENINGS = (ASKED + TO_DO + TOLD).distinct()

private fun begins(words: String) = Regex("^\\W*(?:$words)\\b", RegexOption.IGNORE_CASE)

private val CALLED = Regex("^\\W*(?:(?:hey|hi|ok|okay|so|and|now|please)\\W+)*(?:(?:iris|plato|brahma|saraswati|jarvis)\\W+)?(?:please\\W+)?", RegexOption.IGNORE_CASE)

/** These get their answer at once, or one that an opening would spoil: "Let's see. I'm Plato." */
private val AT_ONCE = begins(
    "hello|hi|hey|good (?:morning|afternoon|evening|night)|thanks|thank you|cheers|bye|goodbye|see you|sorry|yes|yeah|no|nope|stop|cancel|never mind|forget it|undo|be quiet|shut up|wait|" +
        "how are you|who are you|what are you|what(?:['’]?s| is) your name|say|repeat|blink|smile|nod|wink|wake up|can you hear me|are you there|do you hear me",
)

/** To these "I see" would be cold. */
private val HEAVY = Regex(
    "\\b(?:died|dead|die|dying|death|passed away|funeral|kill\\w*|suicid\\w*|hurt\\w*|sad|depress\\w*|lonely|alone|scared|afraid|anxious|crying|cry|cancer|hospital|emergency|" +
        "divorce\\w*|broke up|heartbroken|grie\\w+|miss (?:him|her|them)|hate|awful|terrible)\\b",
    RegexOption.IGNORE_CASE,
)
private val PLEASE_DO = begins("(?:can|could|would|will) you|i(?:['’]d| would) like you to|i (?:want|need) you to")
private val QUESTION = begins(
    "what|who|whose|whom|where|when|why|which|how|is|isn['’]?t|are|aren['’]?t|am|do|does|don['’]?t|did|can|could|will|would|should|shall|has|have|had|was|were|may|might|" +
        "tell me|explain|describe|compare|suggest|recommend|give me",
)
private val SUM = Regex("\\b(?:plus|minus|times|divided by|multiplied by|squared|per ?cent of)\\b", RegexOption.IGNORE_CASE)
private val STATEMENT = begins("i|i['’]\\w+|my|we|we['’]\\w+|our|it|it['’]?s|the|that|that['’]?s|this|there|there['’]?s|he|she|they|you|your|today|yesterday|tomorrow|people|some|actually|maybe|because")

/**
 * What Jarvis can say at once after the spoken [request], or null when nothing fits. It has to suit whatever the answer
 * turns out to be, so it promises nothing.
 *
 * @param before What he said the last time, so that it isn't the same again.
 */
fun openingFor(request: String, before: String?): String? {
    val asked = request.replace(CALLED, "")
    if (asked.split(' ').count { word -> word.any(Char::isLetterOrDigit) } < 3 || AT_ONCE.containsMatchIn(asked) || HEAVY.containsMatchIn(asked) || !surelyEnglish(request)) return null
    val fitting = when {
        PLEASE_DO.containsMatchIn(asked) -> TO_DO
        QUESTION.containsMatchIn(asked) || SUM.containsMatchIn(asked) || asked.trimEnd().endsWith('?') -> ASKED
        STATEMENT.containsMatchIn(asked) -> TOLD
        else -> TO_DO
    }
    return fitting[(fitting.indexOf(before) + 1) % fitting.size]
}
