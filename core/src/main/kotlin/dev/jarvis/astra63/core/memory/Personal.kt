package dev.jarvis.astra63.core.memory

import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.chat.estimateTokens
import dev.jarvis.astra63.core.hearing.echoes
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.withTimeout

/**
 * Notices personal things in what the owner said, in any wording. [FactFinder] works at once but only knows some
 * sentences. This asks the language model afterwards, while the phone has nothing else to do.
 *
 * The model only points at what matters. Each line it writes has to be made of the owner's own words, or it is thrown
 * away, so it can't make up a memory.
 */
class Personal(private val brain: Brain, private val memory: LongTermMemory) {
    /**
     * Returns what is newly remembered, as Jarvis would say it to the owner. Cancel it as soon as the owner wants something.
     *
     * @param replies What Jarvis said around that time. The microphone may have heard him instead of the owner.
     */
    suspend fun notice(said: String, saidAtMs: Long = System.currentTimeMillis(), replies: List<String> = emptyList()): List<String> {
        if (!mayBePersonal(said)) return emptyList()
        val facts = brain.personalThingsIn(said).filterNot { fact -> replies.any { echoes(fact, it, asMyself = true) } }
        return memory.keep(facts, saidAtMs).map(::toldToOwner)
    }
}

/** Without a graphics chip, reading alone can take a minute. */
private const val TIME_MS = 240_000L

/** What the model finds worth remembering in what the owner [said], in the owner's own words. */
suspend fun Brain.personalThingsIn(said: String): List<String> {
    val answer = StringBuilder()
    withTimeout(TIME_MS) {
        awaitReady()
        // A model that rambles is stopped, because nobody sees that it is still writing.
        reply(Prompt(0, SYSTEM, examples, statementsIn(said), aside = true)).takeWhile { answer.count { it == '\n' } <= MOST_FACTS && answer.length < MOST_FACTS * MOST_LETTERS }.collect(answer::append)
    }
    return personalFacts(answer.toString(), said)
}

// Measure every change with the workflow's "remember" option. "Start each line with I or My" made LFM3 write "My never
// eat breakfast", and an example that said nearly the same as the owner made it answer the example.
private const val SYSTEM = "You help a private assistant get to know its owner. Read what the owner said. " +
    "Copy out, word for word, each part that tells something lasting about the owner's life: family, friends, pets, health, work, studies, " +
    "home, belongings, plans, goals, habits, tastes, beliefs, feelings, worries and important events. " +
    "Write one short sentence on each line, in the owner's own words, and nothing else. " +
    "If it is only a request, a joke, about this conversation or about this moment, write None."

private val examples = listOf(
    "my knee's been bad since the accident so I had to give up running" to "My knee's been bad since the accident\nI had to give up running",
    "I want you to tell me about volcanoes" to "None",
    "me and my girlfriend are saving up for a house" to "My girlfriend and I are saving up for a house",
    "I'm tired and I can't find my charger" to "None",
    "my aunt had an operation yesterday and it went well" to "My aunt had an operation yesterday",
    "I went to the shops this morning and got some bread" to "None",
    "to be honest I feel left out when my friends go somewhere without me" to "I feel left out when my friends go somewhere without me",
    "I think that film was too long" to "None",
    "I never finish the books I start" to "I never finish the books I start",
    "my bike keeps breaking down and it's really annoying" to "My bike keeps breaking down",
).mapIndexed { index, (said, noted) -> Exchange(index - 100L, said, noted) }

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

private val aboutMe = pattern("\\b(?:i|i'm|i've|i'd|im|ive|my|mine|me|we|we're|we've|our|myself)\\b")
/** "Help me", "wake us": here it is only the one who asks. */
private val order = pattern("^(?:please |just |now |then |don't |never )*(?!my\\b|our\\b|mine\\b|we\\b|i\\b)[\\p{L}'-]+ (?:me|us)\\b(?!.*\\b(?:i|i'm|i've|my|our|we|we're)\\b)")
/** "Hide from my screen" is an order as well, though it has a "my" in it. "Keep losing my keys" only lacks its "I". */
private val told = pattern(
    "^(?:(?:please|just|now|then|also|maybe|saraswati|jarvis|iris|plato|brahma|don't|do not|never|always|(?:can|could|would|will) you|you (?:can|could|should|must|need to)) )*(?!(?:keep|stop|start|try) \\S+ing\\b)" +
        "(?:hide|show|open|close|shut|turn|switch|change|make|stop|start|pause|resume|play|set|call|ring|text|email|message|write|draw|paint|plot|keep|remove|delete|erase|clear|put|take|give|tell|find|look|read|send|" +
        "search|go|come|help|let|let's|add|move|use|be|get|wake|remind|check|fix|explain|describe|translate|spell|say|speak|sing|sum|summari[sz]e|repeat|correct|improve|save|store|forget|remember|ignore|leave|bring|" +
        "try|wait|cancel|book|guess|ask|answer|teach|compare|calculate|transform|become|stay|act|pretend|wear|rewrite|proofread|edit|shorten|disappear|appear|vanish|zoom|scroll|dim|brighten|mute|unmute|listen|return)\\b" +
        "(?!.*\\b(?:i|i'm|i've|we|we're|we've)\\b)",
)

private fun isOrder(clause: String) = order.containsMatchIn(clause) || told.containsMatchIn(clause)

/** In a question, "I" is usually only the one who asks. These still say something: "Is it bad that my knee is always swollen?" */
private val saysSo = pattern(
    "(?<!\\b(?:can|do|did|does|should|could|would|will|shall|may|might|must|have|had|am|was|when|where|if|what|how|why|who|which|until|before|after) )" +
        "\\b(?:i'm|i am|im|i've|ive|we're|we are|we've|i (?:have|had|got|live|work|love|like|hate|study|play|lost|started|stopped|feel|get|need|always|never|usually|was|just)|" +
        "my (?:[\\p{L}'-]+ ){1,3}(?:is|are|has|have|was|were|got|had|died|loves|likes|hates|lives|works))\\b",
)
/** "When I'm stressed I bake" asks nothing. */
private val tells = pattern("^(?:when|whenever|where|wherever|what) (?:i|i'm|i've|my|we|we're|our)\\b[^?]*$")
private val sentences = Regex("[^.!?\\n]+(?:\\.(?=\\d)[^.!?\\n]+)*[.!?]*")

/** "My brother and I" is one thing, unlike "my back hurts and I can't sleep". */
private val together = pattern("^((?:my|our) (?:[\\p{L}'-]+ ){1,3})and I\\b(?=.*\\w)")

private fun clausesOf(sentence: String) = together.replace(sentence, "$1& I").split(breaks)
    .map { fillers.replace(it.trim(), "").replace(" & I", " and I") }.filter { it.isNotEmpty() }

/** What the owner said without its questions: "I'm coeliac, so what can I cook?" keeps its first half. A small model would answer the rest. */
internal fun statementsIn(said: String): String = sentences.findAll(tidy(said)).map { it.value.trim() }.mapNotNull { sentence ->
    val clauses = clausesOf(sentence)
    val asks = clauses.map { question.containsMatchIn(it) && !tells.containsMatchIn(it) }
    val last = if (sentence.endsWith("?") && true !in asks) clauses.lastIndex else -1
    val kept = clauses.filterIndexed { index, clause -> !asks[index] && index != last || saysSo.containsMatchIn(clause) }
    if (kept.size == clauses.size) fillers.replace(sentence, "") else kept.joinToString(", ").trimEnd('.', '!', '?').ifEmpty { null }
}.joinToString(" ") { if (it.last() in ".!?") it else "$it." }

private const val THINGS_SHOWN = "answer|question|reply|response|explanation|picture|image|graph|chart|diagram|drawing|list|joke|story|timer|alarm|reminder"

/** About this moment or this conversation, so not worth remembering. */
private val chatter = listOf(
    "(?:i'm|i am|im|we're|we are|i was|we were|i feel|i felt) (?:(?:so|really|very|a bit|a little|just|quite|still|not|pretty|getting|all|too) )*(?:tired|hungry|thirsty|bored|cold|hot|busy|ready|sorry|sure|back|here|home|fine|ok|okay|good|done|lost|confused|curious|listening|waiting)(?: (?:now|again|today|here|yesterday|last night|this morning))?$",
    "(?:i|we)(?:'m|'re| am| are| was| were| have been|'ve been) (?:just |only )?(?:asking|talking|referring|wondering|speaking) (?:about|to you|if|whether|what|how|why|when|where|who)\\b",
    "(?:i|we) (?:still )?(?:don't|do not|didn't|did not|can't|cannot) (?:really )?(?:understand|get it|follow|know|see|hear)(?: (?:it|that|this|you|what you mean|why|how))?$",
    "i (?:see|know|understand|agree|get it|guess so|think so|hope so|love it|like it|like that|love that|do|did|will|can|have|am)$",
    "i (?:said|meant|asked)\\b",
    "(?:i heard|i read) (?:that )?it\\b",
    "(?:i'm|i am|im) (?:looking for|trying to (?:think of|remember|find)) (?:a|an|the|that) (?:word|name|song|film|movie|book|recipe)\\b",
    "i (?:can't|cannot|can hardly) believe (?:how|it|this)\\b",
    "i (?:think|thought|believe|guess|feel like|like|love|hate|don't like) (?:that|this|your|the) (?:(?:last|first|second|third|other|new) )?(?:$THINGS_SHOWN|one)\\b",
    "(?:i|we) (?:want|need|would like|'d like)|i'd like",
    "my (?:(?:next|last|first|second|other|real) )?question\\b",
    // About Jarvis himself: how he looks and sounds, and what he can do.
    "(?:.*\\b)?(?:(?:those|these|the|your|my|his|her|its|purple|white|all) (?:\\S+ )?dots|(?:your|his|her|its) (?:\\S+ )?(?:face|voice|accent|eyes?|hair|beard|moustache|mustache|mouth|lips|teeth|head|halo|colou?rs?|background|looks?|appearance|shape|functions?|functionality)|my functionality)\\b",
    "my (?:phone|battery|laptop|tablet)(?:'s| is)(?: battery is)? (?:(?:at|on|nearly|almost|about to|only) )*(?:\\d+|dead|flat|dying|die|low|charging|empty|full)\\b",
).map { if (it.endsWith("i'd like")) pattern("^(?:$it) (?:you|(?:a|an|another|the|some) (?:$THINGS_SHOWN)|to (?:know|see|hear|ask))\\b") else pattern("^(?:$it)") }

private fun isChatter(clause: String) = chatter.any { it.containsMatchIn(clause) }

/** Whether it is worth asking the model about this. Most requests say nothing about the owner. */
fun mayBePersonal(said: String): Boolean {
    val text = tidy(said)
    if (estimateTokens(text) > MOST_TOKENS || holdsSecret(text) || joking.containsMatchIn(text) || withoutDontSave(text) != null) return false
    return sentences.findAll(statementsIn(text)).flatMap { clausesOf(it.value.trim().trimEnd('.', '!', '?')) }
        .any { plainWords(it).size > 1 && aboutMe.containsMatchIn(it) && !isOrder(it) && !isChatter(it) }
}

/** Words that change what a sentence claims. A fact that lost one of these would say something else. */
private val turns = mapOf(
    "not" to "\\bnot\\b|n't\\b|\\bcannot\\b|\\bnever\\b|\\bno longer\\b|\\bwithout\\b", "if" to "\\b(?:if|unless)\\b", "perhaps" to "\\b(?:maybe|perhaps|possibly|probably|might|not sure)\\b",
    "want" to "\\b(?:want|wants|wanted|wish|hope|hoping|i'd|would|could|should)\\b", "past" to "\\bused to\\b", "nearly" to "\\b(?:almost|nearly)\\b", "consider" to "\\b(?:thinking (?:of|about)|considering)\\b",
).mapValues { pattern(it.value) }

private val bullet = Regex("^\\s*(?:[-*•–]|\\d+[.)])\\s*")
/** Notes to himself, such as "My way: ...", are no facts about him. */
private val noted = pattern("^(?:my|our) [\\p{L} ]{1,20}:")
/** Only half a sentence, such as "When my friends go out" or "To my house". */
private val half = pattern("^(?:when|whenever|where|if|unless|because|since|until|while|who|which|that|than|as|to|with|without|for|of|in|on|at|from|by|about|not|none|me(?! and\\b)|\\S+ing)\\b(?!.*\\b(?:i|i'm|i've|we|my|it|he|she|they)\\b.*\\b(?:i|i'm|i've|we|my|it|he|she|they)\\b)")
private val fleeting = pattern("\\b(?:right now|at the moment|just now|this (?:minute|second)|in a (?:minute|bit|sec|second|moment)|for now|later|earlier)\\b")
private val thisDay = pattern("\\b(?:today|tonight|this (?:morning|afternoon|evening)|yesterday|last night)\\b")
/** "I got engaged today" lasts. "I had toast this morning" and "I'm tired today" don't, whatever a small model thinks. */
private val happened = pattern(
    "\\b(?:engaged|married|divorced|proposed|separated|split up|broke up|dumped|cheated|pregnant|miscarr\\w+|gave birth|born|baby|adopted|died|dead|passed|failed|graduated|" +
        "won|lost|broke|broken|hurt|burnt|burned|injured|fell|crashed|accident|hospital|operation|surgery|diagnosed|results|stolen|robbed|burgled|nicked|attacked|arrested|" +
        "job|promot\\w+|fired|sacked|redundant|quit|resigned|retired|hired|offer\\w*|accepted|rejected|interview\\w*|started|finished|moved|house|flat|bought|sold|came out|told|met|" +
        "wedding|funeral|birthday|anniversary|university|college|school|exam\\w*|test|prize|award|argu\\w+|fight|fought|panic attack|cried|first|finally)\\b",
)

/** Where a new sentence about the owner starts, so "Dr. Smith" stays whole. */
private val anew = Regex("(?<=[.!?]) +(?=(?:I|I'm|I've|I'd|My|We|We're|We've|Our|He|She|They)\\b)")
/** Says nothing without the sentence before it: "He lives in Canada", "I really miss her". */
private val leans = pattern("^(?:he|she|they)\\b|^(?:\\S+ ){1,5}(?:it|this|that|them|him|her|there)$")
private val someone = pattern("^(?:he|she|they)\\b")
private val joins = pattern("\\b(?:and|but|so|because|though|although)\\b")
private val aWord = Regex("[\\p{L}\\p{N}'-]+")

/** The owner's own words, to check the model against. */
private class Heard(said: String) {
    val text = spelledOut(evenCase(tidy(said)))
    private val all = termsOf(text)
    private val parts = sentences.findAll(text).flatMap { it.value.split(breaks) }.map { it.trim() }.filter { it.isNotEmpty() }.toList()
    private val named = parts.map(::termsOf)

    private fun termsOf(text: String) = (terms(text) + terms(text.replace('-', ' '))).toSet()

    /** The fewest parts next to each other that hold all the [words]. */
    private fun sources(words: Set<String>): List<String> {
        for (count in 1..parts.size) {
            val found = (0..parts.size - count).filter { from -> named.subList(from, from + count).flatten().containsAll(words) }
            if (found.isNotEmpty()) return found.map { from -> parts.subList(from, from + count).joinToString(", ") }
        }
        return listOf(text)
    }

    /** Without what comes after these [words] and is about something else: "… and the doctor thinks it's my posture". */
    private fun String.upTo(words: Set<String>): String {
        val end = aWord.findAll(this).lastOrNull { match -> termsOf(match.value).any { it in words } }?.range?.last ?: return this
        return substring(0, end + 1) + joins.split(substring(end + 1), 2).first()
    }

    /** Whether the owner said all of [claim]. Each half is checked by itself, because one can carry the "not" or the "if" of the other. */
    fun holds(claim: String) = claim.isNotBlank() && clausesOf(spelledOut(claim)).all { clause ->
        val words = terms(clause.replace('-', ' ')).toSet()
        if (words.isEmpty()) return@all clause.trim('.', '!').lowercase() in text.lowercase()
        all.containsAll(words) && sources(words).map { it.upTo(words) }.all { source ->
            (reported.containsMatchIn(clause) || !reported.containsMatchIn(source)) && turns.values.none { it.containsMatchIn(source) != it.containsMatchIn(clause) }
        }
    }

    /** Small models like to start with "My": "My never eat breakfast". */
    fun mended(line: String): String {
        val rest = line.removePrefix("My ").takeIf { it != line } ?: return line
        val start = Regex.escape(spelledOut(rest).split(' ').take(2).joinToString(" "))
        if (pattern("\\b(?:my|our) $start\\b").containsMatchIn(text)) return line
        return pattern("\\b(I(?: am| have| was)?) $start\\b").find(text)?.let { "${it.groupValues[1]} $rest" } ?: line
    }
}

/** The parts of the model's [answer] that the owner really [said]. */
internal fun personalFacts(answer: String, said: String): List<String> {
    // Some models explain why they wrote it, and quote the owner.
    if (answer.trimStart().startsWith("None", ignoreCase = true)) return emptyList()
    val heard = Heard(said)
    val facts = mutableListOf<String>()
    fun cleaned(text: String) =
        // A model that copies the whole sentence also copies its "Honestly".
        heard.mended(evenCase(fillers.replace(tidy(text).trim(' ', '"', '“', '”', '.', '!', ',', '(', ')'), "")).replaceFirstChar { it.uppercase() })
    fun take(text: String): Boolean {
        val fact = cleaned(text)
        if (fact.length > MOST_LETTERS || fact.endsWith("?") || holdsSecret(fact) || fleeting.containsMatchIn(fact) || thisDay.containsMatchIn(fact) && !happened.containsMatchIn(fact) || !heard.holds(fact)) return false
        if (leans.containsMatchIn(fact)) {
            val before = facts.lastOrNull()?.takeIf { it.length + fact.length < MOST_LETTERS } ?: return true
            facts[facts.lastIndex] = "$before and ${if (someone.containsMatchIn(fact)) fact.replaceFirstChar { it.lowercase() } else fact}"
        } else if (aboutMe.containsMatchIn(fact) && !half.containsMatchIn(fact) && !isOrder(fact) && !noted.containsMatchIn(fact) && !isChatter(fact)) {
            facts += fact
        }
        return true
    }
    for (line in answer.lines().map { it.replace(bullet, "") }) for (said in line.split(anew)) {
        // A model that goes on with something else may still have copied the first part.
        if (!take(said)) for (sentence in sentences.findAll(said).map { it.value }) if (!take(sentence)) clausesOf(sentence).forEach(::take)
    }
    return facts.filter { terms(it).isNotEmpty() && !isAboutJarvis(it) }.distinctBy { it.lowercase() }.take(MOST_FACTS)
}

private fun spelledOut(text: String) = expansions.fold(text) { now, (from, to) -> from.replace(now, to) }

/**
 * Which of these requests, oldest first, Jarvis may learn from. "Don't save that" covers the one before it, and
 * "don't save this" the one after it.
 */
fun learnable(requests: List<String>): List<Boolean> {
    val refused = requests.map { withoutDontSave(it) }
    return requests.indices.map { refused[it] == null && refused.getOrNull(it - 1)?.isEmpty() != true && refused.getOrNull(it + 1)?.isEmpty() != true }
}

private const val MOST_TOKENS = 400
private const val MOST_LETTERS = 160
private const val MOST_FACTS = 4
