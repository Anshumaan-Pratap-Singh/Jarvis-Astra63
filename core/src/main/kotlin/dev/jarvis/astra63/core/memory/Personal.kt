package dev.jarvis.astra63.core.memory

import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.chat.estimateTokens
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
    /** Returns what is newly remembered, as Jarvis would say it to the owner. Cancel it as soon as the owner wants something. */
    suspend fun notice(said: String): List<String> {
        if (!mayBePersonal(said)) return emptyList()
        return memory.keep(brain.personalThingsIn(said)).map(::toldToOwner)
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
        reply(Prompt(0, SYSTEM, examples, said.trim(), aside = true)).takeWhile { answer.count { it == '\n' } <= MOST_FACTS && answer.length < MOST_FACTS * MOST_LETTERS }.collect(answer::append)
    }
    return personalFacts(answer.toString(), said)
}

private const val SYSTEM = "You pick out what a private assistant should remember about its owner. Read what the owner said. " +
    "Write down each lasting fact about the owner or about the people, animals and things in the owner's life: family, friends, health, work, " +
    "studies, home, plans, goals, habits, tastes, beliefs, worries and important events. " +
    "Copy the owner's own words, one short sentence on each line, and start it with I or My. " +
    "Leave out questions, requests, jokes and whatever only matters today. If nothing is left, write None."

private val examples = listOf(
    "my knee's been bad since the accident so I had to give up running" to "My knee has been bad since the accident\nI had to give up running",
    "I want you to tell me about volcanoes" to "None",
    "me and my girlfriend are saving up for a house, how do mortgages work?" to "My girlfriend and I are saving up for a house",
    "I'm tired and I can't find my charger" to "None",
    "honestly I get really nervous before exams, and maths is the worst one" to "I get really nervous before exams",
    "I think that film was too long" to "None",
).mapIndexed { index, (said, noted) -> Exchange(index - 100L, said, noted) }

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

private val aboutMe = pattern("\\b(?:i|i'm|i've|i'd|im|ive|my|mine|we|we're|we've|our|myself)\\b")

/** In a question, "I" is usually only the one who asks. These still say something: "I'm coeliac, so what can I cook?" */
private val saysSo = pattern(
    "(?<!\\b(?:can|do|did|does|should|could|would|will|shall|may|might|must|have|had|am|was|when|where|if|what|how|why|who|which|until|before|after) )" +
        "\\b(?:i'm|i am|im|i've|ive|we're|we are|we've|i (?:have|had|got|live|work|love|like|hate|study|play|lost|started|stopped|feel|get|need|always|never|usually|was|just)|" +
        "my (?:[\\p{L}'-]+ ){1,3}(?:is|are|has|have|was|were|got|had|died|loves|likes|hates|lives|works))\\b",
)
private val sentences = Regex("[^.!?\\n]+[.!?]*")

/** Whether it is worth asking the model about this. Most requests say nothing about the owner. */
fun mayBePersonal(said: String): Boolean {
    val text = tidy(said)
    if (estimateTokens(text) > MOST_TOKENS || holdsSecret(text) || joking.containsMatchIn(text) || withoutDontSave(text) != null) return false
    return sentences.findAll(text).map { it.value.trim() }.any { sentence ->
        val asks = sentence.endsWith("?") || question.containsMatchIn(fillers.replace(sentence, ""))
        plainWords(sentence).size > 2 && (if (asks) saysSo else aboutMe).containsMatchIn(sentence)
    }
}

/** Words that change what a sentence claims. A fact that lost one of these would say something else. */
private val turns = mapOf(
    "not" to "\\bnot\\b|n't\\b|\\bcannot\\b|\\bnever\\b|\\bno longer\\b|\\bwithout\\b", "if" to "\\b(?:if|unless)\\b", "perhaps" to "\\b(?:maybe|perhaps|possibly|probably|might|not sure)\\b",
    "want" to "\\b(?:want|wants|wanted|wish|hope|hoping|i'd|would|could|should)\\b", "past" to "\\bused to\\b", "nearly" to "\\b(?:almost|nearly)\\b", "consider" to "\\b(?:thinking (?:of|about)|considering)\\b",
).mapValues { pattern(it.value) }

private val bullet = Regex("^\\s*(?:[-*•–]|\\d+[.)])\\s*")
/** Notes to himself, such as "My way: ...", are no facts about him. */
private val noted = pattern("^(?:my|our) [\\p{L} ]{1,20}:")
private val mine = pattern("^(?:I|I'm|I've|I'd|My|We|We're|We've|Our)\\b")

/** The lines of the model's [answer] that the owner really [said]. */
internal fun personalFacts(answer: String, said: String): List<String> {
    val text = spelledOut(evenCase(tidy(said)))
    val heard = terms(text).toSet()
    // Half a sentence can carry the "not" or the "if" of the other half.
    val parts = sentences.findAll(text).flatMap { it.value.split(breaks) }.map { it.trim() }.filter { it.isNotEmpty() }.toList()
    return answer.lines().mapNotNull { line ->
        // A model that copies the whole sentence also copies its "Honestly".
        val fact = evenCase(fillers.replace(tidy(line.replace(bullet, "")).trim(' ', '"', '“', '”', '.'), "")).replaceFirstChar { it.uppercase() }
        val words = terms(spelledOut(fact))
        if (!mine.containsMatchIn(fact) || noted.containsMatchIn(fact) || fact.length > MOST_LETTERS || fact.endsWith("?") || holdsSecret(fact) || passing.containsMatchIn(fact)) return@mapNotNull null
        if (words.isEmpty() || !heard.containsAll(words)) return@mapNotNull null
        val source = parts.maxByOrNull { part -> terms(part).toSet().let { own -> words.count { it in own } } }.orEmpty()
        if (reported.containsMatchIn(source)) return@mapNotNull null
        val plain = spelledOut(fact)
        if (turns.values.any { it.containsMatchIn(source) != it.containsMatchIn(plain) }) null else fact
    }.distinctBy { it.lowercase() }.take(MOST_FACTS)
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
