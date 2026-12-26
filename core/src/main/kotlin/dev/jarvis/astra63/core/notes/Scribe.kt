package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.chat.Brain
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.memory.terms
import dev.jarvis.astra63.core.memory.tidy
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.withTimeout

/*
 * Makes a tidy note of what the owner said without stopping to think. The rules pick out what there is to do and what was
 * decided, because a small model forgets some of it. The model shortens the rest, a few sentences at a time, and what it
 * writes only counts when it is about the same things.
 */

/** @property points What was said, in short. */
data class Scribed(val title: String, val points: List<String>, val todos: List<String>, val decisions: List<String>) {
    fun note(): String = buildString {
        append("# ").append(title)
        fun part(name: String, lines: List<String>, mark: String) {
            if (lines.isNotEmpty()) append("\n\n").append(if (name.isEmpty()) "" else "## $name\n").append(lines.joinToString("\n") { "$mark$it" })
        }
        part("", points, "- ")
        part("Decided", decisions, "- ")
        part("To do", todos, "- [ ] ")
    }
}

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

private val fillers = pattern("(?<![\\p{L}'’])(?:u+m+|u+h+|e+r+m*|hmm+|mm+)(?![\\p{L}'’])[,.…]*\\s*|,\\s*(?:you know|i mean|like|sort of|kind of)\\s*,\\s*")
private val twice = pattern("\\b(\\p{L}+)(?:[,.…-]*\\s+\\1\\b)+")
private const val LEAD = "^(?:(?:and|so|also|then|oh|but|yeah|yes|right|okay|ok|well|now|anyway|plus|actually|basically|because|i think|i guess|i suppose|obviously)\\b[, ]*)*"
private val lead = pattern(LEAD)
private val duty = pattern("$LEAD(?:(?:i|we)(?:['’]ll|['’]ve)? (?:really |also |still |definitely |probably |just )*(?:need to|have to|must|got to|gotta|should(?! have\\b)|ought to|want to remember to|mustn['’]t forget to|can['’]t forget to)|(?:don['’]t (?:let me )?forget|remember|make sure|remind me)(?: that)?(?: (?:i|we) (?:need to|have to))?(?: to)?|(?:to do|to-do|todo)\\s*:?)\\s+(?:also |really )?(.+)")
private val notADuty = pattern("^(?:say|admit|mention|be honest|confess|when|how|the time)\\b")
private val choice = pattern("$LEAD(?:(?:i|we)(?:['’]ve| have)? (?:now |finally |just |also )*(?:decided|agreed|settled|chosen|made up (?:my|our) minds?)\\b.+|(?:i|we)(?:['’]m|['’]re| am| are) (?:definitely |just )?going (?:to go )?with .+|let['’]s go with .+|(?:the |my |our )?decision(?: is|:) .+)")

/** What was said, sentence by sentence, without its "um"s. */
internal fun sentencesOf(said: String): List<String> = tidy(fillers.replace(said, " "))
    .split(Regex("(?<=[.!?…])\\s+(?=[\\p{Lu}\\d\"“'])|(?<=[.!?])\\s+(?=(?:and|so|but|then|also)\\b)|\\s*;\\s*"))
    // Some hearing writes no full stops, and then a sentence goes on for ever.
    .flatMap { if (it.count(Char::isWhitespace) < 40) listOf(it) else it.split(Regex("\\s+(?=(?:and then|and i|so i|but i|then i|also i|and we|so we)\\b)", RegexOption.IGNORE_CASE)) }
    .map { twice.replace(tidy(it), "$1").trim(' ', ',') }.filter { terms(it).isNotEmpty() }

private fun String.written() = trim(' ', ',').trimEnd('.', ' ').replaceFirstChar(Char::uppercase)

/** What there is to do in a sentence, or null. */
internal fun dutyIn(sentence: String): String? = duty.find(sentence)?.groupValues?.get(1)?.takeIf { !notADuty.containsMatchIn(it) && !sentence.trimEnd().endsWith('?') && terms(it).isNotEmpty() }?.written()

/** What was decided in a sentence, or null. */
internal fun choiceIn(sentence: String): String? = if (choice.containsMatchIn(sentence) && !sentence.trimEnd().endsWith('?')) lead.replace(sentence, "").written() else null

private const val SHORTEN = "You turn what a person said aloud into short notes for them. Write one note for each thing they said, each on its own line that begins with \"- \". " +
    "Keep every name, number, date and reason. Leave out what is said twice. Write \"I\" for the person. Add nothing of your own."
private val shortenExamples = listOf(
    "So I went to see the flat on Mill Road today. It's nice, it's really nice actually, it's got two bedrooms and a little balcony. The rent is 1,150 a month which is a bit more than I wanted. And the agent, she's called Priya, she said somebody else is looking at it on Thursday." to
        "- Saw the flat on Mill Road today: two bedrooms and a small balcony\n- The rent is 1,150 a month, a bit more than I wanted\n- The agent, Priya, said somebody else is seeing it on Thursday",
    "The meeting was fine. Tom thinks the launch should wait until March because the testing isn't done. I don't really agree but he has a point about the payment page." to
        "- Tom thinks the launch should wait until March, because the testing isn't done\n- I don't really agree, but he has a point about the payment page",
).asExamples()

private const val TOPIC = "You name a person's own note. Write only a title of two to six words that says what it is about."
private val topicExamples = listOf(
    "- Saw the flat on Mill Road today: two bedrooms and a small balcony\n- The rent is 1,150 a month" to "The flat on Mill Road",
    "- Tom thinks the launch should wait until March\n- He has a point about the payment page" to "When to launch",
).asExamples()

/** A tidy note of what the owner [said]. [done] tells how much of it is through, from 0 to 1. */
suspend fun Brain.scribe(said: String, done: (Float) -> Unit = {}): Scribed {
    val sentences = sentencesOf(said)
    if (sentences.isEmpty()) throw PartFailure("There are no words to tidy up yet.")
    val todos = sentences.mapNotNull(::dutyIn).distinct()
    val decisions = sentences.mapNotNull(::choiceIn).distinct()
    val rest = sentences.filter { dutyIn(it) == null && choiceIn(it) == null }
    val pieces = ArrayList<MutableList<String>>()
    for (sentence in rest) if (pieces.isEmpty() || pieces.last().sumOf { it.length } + sentence.length > PIECE) pieces += mutableListOf(sentence) else pieces.last() += sentence
    val points = pieces.flatMapIndexed { index, piece ->
        done(index.toFloat() / (pieces.size + 1))
        shortened(piece)
    }.distinctBy { terms(it).toSet() }
    done(pieces.size.toFloat() / (pieces.size + 1))
    val all = points + decisions + todos
    val title = try {
        line(TOPIC, topicExamples, all.take(14).joinToString("\n") { "- $it" }, 80).trim('.', ':', '-', ' ').split(' ').take(8).joinToString(" ").takeIf { isAbout(it, all.joinToString(" "), 0.3) }
    } catch (_: TimeoutCancellationException) {
        null
    } ?: beginningOf(all.first())
    done(1f)
    return Scribed(title.replaceFirstChar(Char::uppercase), points, todos, decisions)
}

private suspend fun Brain.shortened(piece: List<String>): List<String> {
    val words = piece.joinToString(" ")
    val plain = piece.map { lead.replace(it, "").ifBlank { it }.written() }
    // There is nothing to shorten in one short sentence.
    if (words.length < SHORT) return plain
    val answer = StringBuilder()
    try {
        withTimeout(SCRIBING_MS) {
            awaitReady()
            reply(Prompt(0, SHORTEN, shortenExamples, words, aside = true)).takeWhile { answer.length < words.length * 2 }.collect(answer::append)
        }
    } catch (_: TimeoutCancellationException) {
        return plain
    } catch (_: PartFailure) {
        return plain
    }
    return faithful(answer.toString(), words) ?: plain
}

/** The first words of [line] that can stand alone as a title. */
internal fun beginningOf(line: String): String {
    val some = line.split(' ')
    if (some.size <= 7) return line.trimEnd(',', '.')
    val kept = some.take(7).toMutableList()
    // A title that ends in "this" or "after" sounds broken off.
    while (kept.size > 2 && terms(kept.last()).isEmpty()) kept.removeAt(kept.lastIndex)
    return kept.joinToString(" ").trimEnd(',', '.', ';', ':')
}

/** Whether at least [share] of what [line] says comes from [words], and every number in it. */
private fun isAbout(line: String, words: String, share: Double = 0.6): Boolean {
    val own = terms(words).toSet()
    val its = terms(line).toSet()
    val numbers = number.findAll(words).map { it.value }.toSet()
    return its.isNotEmpty() && its.count { it in own } >= its.size * share && number.findAll(line).all { it.value in numbers }
}

/** The lines of [answer] when they say what [words] say, with nothing made up and little left out, or null. */
internal fun faithful(answer: String, words: String): List<String>? {
    val own = terms(words).toSet()
    val numbers = number.findAll(words).map { it.value }.toSet()
    val lines = answer.lines().map { it.trim().removePrefix("-").removePrefix("•").removePrefix("*").trim() }.filter { it.isNotEmpty() }
    val right = lines.filter { isAbout(it, words) }
    if (right.isEmpty() || right.size < lines.size - 1) return null
    val said = terms(right.joinToString(" ")).toSet()
    // Every number stays, and most of the words that carry meaning.
    if (numbers.any { it !in number.findAll(right.joinToString(" ")).map { found -> found.value }.toSet() }) return null
    return right.takeIf { own.count { it in said } >= own.size * 0.45 }?.map { it.written() }
}

private val number = Regex("\\d+(?:[.,:]\\d+)*")
private const val PIECE = 600
private const val SHORT = 90
private const val SCRIBING_MS = 120_000L

private val scribing = pattern("^(?:(?:please )?scribe(?: this)?|(?:please )?(?:tidy|clean) (?:this|that|it) up(?: into| as| for)?(?: a| my)? ?notes?|(?:please )?(?:make|write|turn) (?:this |that )?(?:up )?(?:into |up as )?a tidy note(?: (?:of|out of|from) this)?)\\s*[:,.]\\s*(.+)$")

/** What the owner wants made into a tidy note: "Scribe this: so today I…". */
fun toScribe(request: String): String? = scribing.find(tidy(request))?.groupValues?.get(1)?.takeIf { it.length >= SHORT }
