package dev.jarvis.astra63.core.memory

import dev.jarvis.astra63.core.notes.editCommand
import dev.jarvis.astra63.core.notes.noteCommand

// Understands what the owner wants from memory, without the language model.

internal sealed interface MemoryCommand {
    data class Remember(val statement: String) : MemoryCommand

    /** "Remember that", about what the owner just said. */
    data object RememberLast : MemoryCommand
    data class Forget(val topic: String) : MemoryCommand
    data object ForgetLast : MemoryCommand
    data object ForgetEverything : MemoryCommand
    data object AboutMe : MemoryCommand

    /** @property onlyMemory Whether the owner asked about memory itself, not the wider world. */
    data class About(val topic: String, val onlyMemory: Boolean) : MemoryCommand
    data object DontSave : MemoryCommand
}

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

internal val opening = pattern(
    "^(?:(?:hey|hi|ok|okay|oh|and|so|well|right|please|saraswati|jarvis|now|actually|also|just|then|" +
        "(?:can|could|would|will) you(?: please| just)?|i(?:'d| would) like you to|i want you to|i need you to|you (?:can|should|need to|must))[ ,]+)+",
)
internal val closing = pattern("(?:[ ,]+(?:please|(?<=, )saraswati|jarvis|thanks|thank you|for me|ok|okay|would you|will you|can you))+$")

private val politeOrder = pattern("^(?:(?:hey|hi|ok|okay|so|and|saraswati|jarvis|please)[ ,]+)*(?:can|could|will|would) you\\b")

/** The request without greetings, politeness or a final full stop. */
private fun bare(text: String): String {
    val plain = tidy(text).trimEnd('.', '!', '?', ' ')
    return closing.replace(opening.replace(plain, ""), "").trim(' ', ',')
}

private val remember = pattern(
    "^(?:do not forget|don't forget|never forget|remember|memori[sz]e|make a (?:mental )?note(?: of)?|take a note|note down|note|jot down|keep in mind|" +
        "bear in mind|save|store|commit to memory|add to (?:your )?memory|put in (?:your )?memory)\\b[ ,:]*(.*)$",
)
private val linking = pattern("^(?:(?:this|that|the fact that|down|for (?:later|me|the future|next time)|to (?:your )?memory|in (?:your )?memory)(?:[ ,:]+|$))+")
private val aStatement = pattern(
    "\\b(?:is|are|was|were|am|has|have|had|'s|'m|'re|'ve|'ll|like|likes|love|loves|hate|hates|prefer|prefers|live|lives|work|works|need|needs|want|wants|" +
        "go|goes|cannot|can't|can|don't|doesn't|will|takes?|gets?|keeps?|put|left|lent|owes?|bought|met|parked|moved|starts?|ends?|costs?|means|" +
        "comes?|leaves?|eats?|drinks?|plays?|drives?|runs?|wears?|supports?|speaks?|collects?|\\w+ed)\\b|'(?:s|m|re|ve|ll)\\b",
)
private val notStatement = pattern("^(?:to|when|how|why|what|where|who|which|if|whether|the time|me|us|you|yourself|not to)\\b")
private val forget = pattern(
    "^(?:forget|unremember|stop remembering|(?:delete|remove|erase|wipe|clear|scrub)(?=.*\\b(?:memory|memories|remember|you know|you've (?:saved|stored)|i (?:told|said))\\b))\\b[ ,:]*(.*)$",
)
private val forgetWords = pattern(
    "^(?:(?:everything|anything|whatever|all|all of it|what)(?: that)? (?:you know|you remember|you've (?:saved|stored)|you have|i(?:'ve)? (?:told you|said)|there is) (?:about|on)|" +
        "the (?:memory|fact|bit|thing|memories|one)(?:s)?(?: (?:about|that|where|of))?|(?:my|your|the|any|all|all your|all my) memor(?:y|ies) (?:about|of|that)|" +
        "what i (?:said|told you) about|all about|about|that|the fact that|from (?:your )?memory)\\b[ ,:]*",
)
private val fromMemory = pattern("[ ,]*(?:from|in|out of) (?:your |the )?memory$")
private val everything = pattern(
    "^(?:(?:absolutely )?everything(?: (?:you(?:'ve)? (?:know|remember|have|saved|stored|learn(?:ed|t))|i(?:'ve)? (?:ever )?(?:told you|said))(?: (?:about|on) me)?)?|" +
        "(?:all )?(?:of )?(?:your|my|the) (?:whole |entire )?memor(?:y|ies)|all memories|all of it|about me|me|everything about me|all about me)$",
)
private val aboutMe = pattern(
    "^(?:what (?:do|have) you (?:actually )?(?:know|remember|remembered|learn(?:ed|t)|saved|stored|got|have)(?: (?:saved|stored|remembered))?(?: (?:about|on) (?:me|myself|us))?(?: so far)?|" +
        "what(?:'s| is) in (?:your|my) memory|(?:tell|show|give) me (?:everything|what|all) (?:that )?you (?:know|remember|have)(?: (?:about|on) me)?|" +
        "(?:list|show|read|read out|tell me)(?: me)? (?:all )?(?:my|your) memories|(?:do you know|do you remember|have you (?:learn(?:ed|t)|saved|remembered)) anything about me|" +
        "what (?:things |facts )?(?:do you know|have you (?:saved|learn(?:ed|t)|remembered)) about me)$",
)
private val aboutTopic = pattern(
    "^(?:what (?:do|have|did) you (know|remember|remembered|saved|stored|got saved|learn(?:ed|t)|got)(?: (?:saved|stored))?|tell me (?:everything|what) you (know|remember)|" +
        "do you (remember|know) anything|what(?:'s| is) in your (memory)|what have i told you()|what did i (?:tell|say to) you())(?: (?:about|on|regarding)) (.+)$",
)

internal fun memoryCommand(ownerText: String): MemoryCommand? {
    withoutDontSave(ownerText)?.let { return if (it.isEmpty()) MemoryCommand.DontSave else null }
    // "Note this" keeps a note, which is not the same as a fact about the owner.
    if (noteCommand(ownerText) != null || editCommand(ownerText) != null) return null
    val text = bare(ownerText)
    if (aboutMe.matches(text)) return MemoryCommand.AboutMe
    aboutTopic.find(text)?.let { match ->
        val topic = match.groupValues.last()
        if (Regex("^(?:me|myself|us)$", RegexOption.IGNORE_CASE).matches(topic)) return MemoryCommand.AboutMe
        val verb = match.groupValues[1] + match.groupValues[2] + match.groupValues[3]
        return MemoryCommand.About(topic, onlyMemory = !verb.startsWith("know", ignoreCase = true))
    }
    // The question mark matters here: "Remember when we went to Rome?" is chat.
    if (tidy(ownerText).endsWith("?") && !politeOrder.containsMatchIn(tidy(ownerText))) return null
    remember.find(text)?.let { return rememberCommand(text, it.groupValues[1]) }
    forget.find(text)?.let { return forgetCommand(it.groupValues[1]) }
    return null
}

private fun rememberCommand(text: String, rest: String): MemoryCommand? {
    val link = linking.find(rest)?.value.orEmpty()
    val statement = rest.drop(link.length).trim(' ', ',', ':')
    val verb = text.substringBefore(' ').lowercase()
    // "Save the photo" and "note to self" belong to someone else.
    if (verb in setOf("save", "store", "note", "put", "add") && link.isEmpty()) return null
    if (statement.isEmpty()) return if (link.isNotEmpty()) MemoryCommand.RememberLast else null
    if (notStatement.containsMatchIn(statement)) return null
    if (!aStatement.containsMatchIn(statement) && link.isEmpty()) return null
    return MemoryCommand.Remember(statement)
}

private fun forgetCommand(rest: String): MemoryCommand? {
    val asked = fromMemory.replace(rest, "").trim(' ', ',')
    if (everything.matches(asked)) return MemoryCommand.ForgetEverything
    if (Regex("^(?:it|about it|to|this|about this|the (?:timer|alarm|reminder|music))\\b.*$", RegexOption.IGNORE_CASE).matches(asked) || asked.isEmpty()) {
        return if (asked.isEmpty() || !asked.lowercase().startsWith("this")) null else MemoryCommand.ForgetLast
    }
    if (Regex("^(?:about )?(?:that|the last (?:one|thing|bit|memory)|what i just (?:said|told you)|that last (?:one|bit|thing))$", RegexOption.IGNORE_CASE).matches(asked)) {
        return MemoryCommand.ForgetLast
    }
    var topic = asked
    while (true) {
        val shorter = forgetWords.replaceFirst(topic, "")
        if (shorter == topic || shorter.isBlank()) break
        topic = shorter
    }
    return MemoryCommand.Forget(topic.trim(' ', ',', ':'))
}

/** How a request wants to use older memory. */
internal enum class Need { NOTHING, FACT, PERSONAL }

private val askingMe = pattern(
    "^(?:(?:please|saraswati|jarvis|hey saraswati|hey jarvis|ok|okay|so|and|well|right|now|hey|hi)[ ,]+)*(?:(?:can|could|would|will) you (?:please )?(?:tell me|remind me|check|let me know|say)|tell me|remind me(?! to)|" +
        "do you (?:know|remember|recall|happen to know)|(?:i )?can't remember|i(?:'ve)? forgot(?:ten)?|i want to know|i'd like to know|i was wondering|let me know|any idea)[ ,]+",
)
private val orders = pattern(
    "^(?:set|start|stop|pause|play|resume|turn|switch|open|launch|close|cancel|delete|dismiss|snooze|call|ring|text|send|email|mute|unmute|skip|next|previous|increase|" +
        "decrease|raise|lower|volume|remind me to|wake me|add|create|search|google|look up|translate|calculate|convert|define|spell|sing|read|take|show|find|" +
        "speak|say|repeat|go|navigate|enable|disable|louder|quieter|shut|lock|unlock|record|write|draw|make|explain|describe|give|help|let's|recommend|suggest)\\b",
)
private val toJarvis = pattern(
    "^(?:(?:are|were|can|could|will|would|did) you|do you (?!remember|know|recall)|who (?:made|built|created) you|what(?:'s| is| are|'re)? (?:your|you)|" +
        "what (?:can|do|are|would|did) you|how (?:are|do|old are|were) you|where are you|why (?:are|do|did|can't) you|you)\\b",
)
private val generalAdvice = pattern(
    "^(?:how (?:do|can|could|should|would|might|must) i\\b(?! (?:like|usually|normally|take|commute|get to work|know|feel))|" +
        "(?:what|where|when|which|who|how) (?:\\w+ ){0,3}?(?:can|could|should|would|might|must) i\\b|(?:what|where|when|which|who|how) (?:\\w+ ){0,3}?do i (?:need|have to|do (?:if|when|about|with))\\b|" +
        "(?:could|should|may|shall|must|would(?! i rather)) i\\b|can i (?!eat|drink|have)|do i (?:need|have to|really need|look|sound)\\b|am i (?:allowed|supposed|able|right|wrong)\\b|" +
        "(?:what(?:'s| is| are)|which is) (?:the |a )?(?:best|good|easiest|quickest|right) (?:way|ways|time|place) (?:to|of)\\b|why (?:do|does|am|is|are|can't) (?:i|my)\\b)",
)

/** The clock, the calendar and the weather. */
private val seasonsAndSkies = pattern(
    "^(?:(?:is|will|does|did|was|isn't|won't) it |how(?:'s| is| are) (?:it|things|life) ?(?:going)?$|what (?:time|day|date) is it\\b|what(?:'s| is) the (?:time|date)\\b|when(?:'s| is| was) (?:easter|christmas|ramadan|eid|diwali|hanukkah|new year|pancake day|bonfire night|halloween)\\b|.*\\bweather\\b)",
)

/** "What is a …", "do cats …" and "where is Peru" ask about the world, not about the owner's things. */
private val generalKnowledge = pattern(
    "^(?:(?:what|who|whats|whos|what's|who's)(?: is| are| was| were| does| do)? an? |(?:do|does|did|are|is|can|was|were) (?!the |that |we |our |my |i |it |there )\\w+ |" +
        "how (?:\\w+ )?(?:do|does|did|are|is|can|to) (?!the |that |we |our |my |i )|where (?:is|are|was|do|does|did) (?!the |that |those |we |our |my |i |all )\\w+(?: \\w+)?$|" +
        "(?:how|what|where|when|why) (?:\\w+ )?(?:do|does|can|would|should) (?:you|people|one) |about |.*\\b(?:are|is) there\\b|(?:what|who) (?:is|are) (?!the |that |those |we |our |my |in |on |under )\\w+$)",
)
private val asking = pattern("^(?:who|what|whats|what's|when|whens|where|wheres|why|how|which|whose|whos|is|are|am|was|were|do|does|did|have|has|had|can|will|would|should|could)\\b|\\?$")
private val mine = pattern("\\b(?:my|mine|our|ours)\\b")
private val aboutOwner = pattern("\\b(?:i|me|we|us|myself|i'm|i've|i'd|we're|we've)\\b")
private val recalling = pattern("\\b(?:i (?:told|said|mentioned|asked)|did i (?:tell|say|mention)|have i (?:told|mentioned)|we (?:talked|spoke|discussed|agreed|decided)|last time|remember)\\b")

/**
 * Decides from the wording alone whether older memory could help.
 *
 * @param knows Whether a word is the name of someone in memory. The flag allows for mishearing.
 */
internal fun needFor(request: String, knows: (String, Boolean) -> Boolean): Need {
    val text = tidy(request)
    val asked = askingMe.replace(text, "")
    val prompted = asked.length != text.length
    if (orders.containsMatchIn(asked) && !(prompted && asking.containsMatchIn(asked))) {
        // "Write a birthday message for my sister" is an order that memory still helps with.
        if (!Regex("^(?:write|make|give|suggest|recommend|help|find)\\b", RegexOption.IGNORE_CASE).containsMatchIn(asked) || !mine.containsMatchIn(asked)) return Need.NOTHING
    }
    if (recalling.containsMatchIn(asked)) return Need.PERSONAL
    if (toJarvis.containsMatchIn(asked) || seasonsAndSkies.containsMatchIn(asked.trimEnd('?', '.', '!', ' '))) return Need.NOTHING
    val advice = generalAdvice.containsMatchIn(asked) && !mine.containsMatchIn(asked)
    if (plainWords(asked).any { it !in emptyWords && it.length > 2 && knows(it, !advice) }) return Need.PERSONAL
    if (!asking.containsMatchIn(asked) && !prompted) return if (mine.containsMatchIn(asked)) Need.FACT else Need.NOTHING
    if (generalAdvice.containsMatchIn(asked)) return if (mine.containsMatchIn(asked)) Need.FACT else Need.NOTHING
    if (!mine.containsMatchIn(asked) && !aboutOwner.containsMatchIn(asked) && generalKnowledge.containsMatchIn(asked.trimEnd('?', '.', '!', ' '))) return Need.NOTHING
    return if (mine.containsMatchIn(asked) || aboutOwner.containsMatchIn(asked)) Need.PERSONAL else Need.FACT
}

/**
 * Whether a question that [needFor] takes for one about the world may still lean on something the owner told, such as
 * "What should I order here?". Only search by meaning is precise enough for these.
 */
internal fun mayBeOwn(request: String): Boolean {
    val asked = askingMe.replace(tidy(request), "")
    return !orders.containsMatchIn(asked) && !toJarvis.containsMatchIn(asked) && !seasonsAndSkies.containsMatchIn(asked.trimEnd('?', '.', '!', ' ')) &&
        (aboutOwner.containsMatchIn(asked) || mine.containsMatchIn(asked))
}

/** An order or a word to Jarvis himself. For anything else, something that lies far ahead of the rest may help, such as for "How do you calm an infant?". */
internal fun needsNothingToldBefore(request: String): Boolean {
    val asked = askingMe.replace(tidy(request), "")
    return orders.containsMatchIn(asked) || toJarvis.containsMatchIn(asked) && asked.count { it == ' ' } < 4
}

private val food = pattern(
    "\\b(?:eat|eating|cook|cooking|bake|baking|recipes?|meals?|dinner|lunch|breakfast|brunch|supper|tea time|snacks?|dish(?:es)?|food|menus?|restaurants?|caf[eé]s?|takeaways?|take-?away|starters?|desserts?|puddings?|" +
        "drinks?|smoothies?|cakes?|sandwich(?:es)?|toasties?|curry|curries|pizzas?|soups?|salads?|ingredients?|groceries|shopping list|picnic|barbecue|bbq|hungry|order (?:here|in))\\b",
)
private val medicine = pattern("\\b(?:medicines?|medications?|tablets?|pills?|painkillers?|antibiotics?|ibuprofen|paracetamol|aspirin|penicillin|vaccines?|jabs?|prescriptions?|supplements?|vitamins?|antihistamines?|dose)\\b")
private val choosing = pattern(
    "^(?:suggest|recommend|give|find|plan|pick|choose|help|make|write|order)\\b|\\b(?:should|could|can|may|shall) (?:i|we)\\b|\\b(?:safe|ideas?|suggestions?|recommend\\w*|suggest)\\b|\\b(?:for me|for us)\\b|\\bwhat(?:'s| is) for\\b",
)

private val mustAvoid = pattern(
    "\\b(?:allerg(?:y|ies|ic)|intoleran(?:t|ce)|coeliac|celiac|anaphyla\\w+|ulcers?|diabet(?:es|ic)|pregnant|(?:kidney|liver|heart) (?:disease|condition|failure)|blood thinners?|(?:makes?|made) me (?:ill|sick)|upsets? my stomach)\\b",
)
private val diet = pattern("\\b(?:vegetarian|vegan|pescatarian|teetotal|halal|kosher|gluten|dairy|(?:do not|don't|don’t|can't|can’t|cannot|never|gave up|given up|stopped) (?:eat(?:ing)?|drink(?:ing)?|have|having|meat|alcohol|sugar))\\b")

/** Whether [said] must be known to answer [request] safely: what the owner can't or won't have, for anything about food or medicine. No search may miss it, and no model may wave it away. */
internal fun mustKnow(request: String, said: String): Boolean = when {
    choosesFood(request) -> mustAvoid.containsMatchIn(said) && !medicine.containsMatchIn(said) || diet.containsMatchIn(said)
    medicine.containsMatchIn(request) -> mustAvoid.containsMatchIn(said)
    else -> false
}

/** Whether [mustKnow] can be true of anything for [request]. */
internal fun needsCare(request: String): Boolean = choosesFood(request) || medicine.containsMatchIn(request)

private fun choosesFood(request: String) = food.containsMatchIn(request) && choosing.containsMatchIn(askingMe.replace(tidy(request), ""))

private val whichThing = pattern("^(?:what(?:'s|s)?|which|where(?:'s|s)?|when(?:'s|s)?|who(?:'s|s)?|whose|how (?:far|much|many|often|long|old|tall|big|fast|heavy)|did i|do i|have i|had i|was i|were we|did we|have we)\\b")

private val aboutAnyone = pattern("\\b(?:means?|called|bones?|muscles?|teeth|body|blood|organs?|brain|heart)\\b")

/** Whether nobody but the owner can know the answer, as with "Where are my keys?". Without a memory of it, a small model makes one up. */
fun onlyOwnerKnows(request: String): Boolean {
    val asked = askingMe.replace(tidy(request), "")
    return whichThing.containsMatchIn(asked) && !aboutAnyone.containsMatchIn(asked) && !generalAdvice.containsMatchIn(asked) && needFor(request) { _, _ -> false } == Need.PERSONAL
}

private val wide = pattern(
    "\\b(?:everything|all (?:of )?(?:my|the|our)|every (?:note|memory|one of my)|overview|summ?ari[sz]e|sum up|summary of my|compare|" +
        "go through|look through|read through|across my|what (?:have|do) (?:my notes|i have|you have|you know|you remember)|how (?:do|are) (?:my|these|those).{0,40} (?:connect|relate|linked)|" +
        "connections? between|what links|patterns? in my|themes? in my|in full|in detail)\\b",
)

/** Whether a request asks about much of what the owner told or noted at once, instead of one thing. */
fun asksWidely(request: String): Boolean = wide.containsMatchIn(request) && (mine.containsMatchIn(request) || aboutOwner.containsMatchIn(request) || Regex("\\b(?:notes?|memor(?:y|ies))\\b", RegexOption.IGNORE_CASE).containsMatchIn(request))

private val ordinals = listOf(
    "first|1st|number one|1|one", "second|2nd|number two|2|two", "third|3rd|number three|3|three",
    "fourth|4th|number four|4|four", "fifth|5th|number five|5|five",
).map { pattern("^(?:the )?(?:$it)(?: one)?$") }
private val yes = pattern("^(?:yes|yep|yeah|yup|sure|correct|right|that's right|that's the one|that one|do it|go ahead|please do|confirm|definitely|yes please)(?:[ ,]+.*)?$")
private val no = pattern("^(?:no|nope|nah|none|neither|cancel|stop|never ?mind|don't|do not|leave (?:it|them)|forget it|keep (?:it|them)|not (?:that|those|any)|none of (?:them|those))(?:[ ,]+.*)?$")
private val all = pattern("^(?:all|both|every(?:thing| one)|all of (?:them|those|it)|both of (?:them|those)|the lot|all \\w+|(?:forget|delete) (?:them )?(?:all|both)(?: of them)?)$")

internal sealed interface Choice {
    data class At(val index: Int) : Choice
    data object All : Choice
    data object None : Choice
}

/** From so many on, nothing is deleted before the owner has said yes to exactly that, whoever asks for it. */
const val MANY_DELETED = 5

/** Reads the answer to "which one?". Null when the owner has moved on to something else. */
internal fun choiceFrom(answer: String, options: List<String>): Choice? {
    val text = bare(answer).ifEmpty { tidy(answer).trimEnd('.', '!') }
    if (no.matches(text)) return Choice.None
    if (all.matches(text)) return Choice.All
    ordinals.indexOfFirst { it.matches(text) }.takeIf { it in options.indices }?.let { return Choice.At(it) }
    if (Regex("^(?:the )?last(?: one)?$", RegexOption.IGNORE_CASE).matches(text)) return Choice.At(options.lastIndex)
    if (yes.matches(text)) return if (options.size == 1) Choice.At(0) else null
    if (tidy(answer).endsWith("?")) return null
    val wanted = terms(pattern("^(?:the (?:one|bit)|forget|delete|just)\\b(?: (?:about|that|where|with|the))*").replace(text, "")).toSet()
    if (wanted.isEmpty()) return null
    val matches = options.indices.filter { terms(options[it]).toSet().containsAll(wanted) }
    return matches.singleOrNull()?.let { Choice.At(it) }
}
