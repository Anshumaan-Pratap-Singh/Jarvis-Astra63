package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.memory.mustKnow
import dev.jarvis.astra63.core.memory.terms
import dev.jarvis.astra63.core.notes.brief
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.withTimeoutOrNull

/*
 * Search by meaning also brings memories that only sound like the request, and a small model mentions whatever it is
 * given. So it is first asked about each of those by itself, which it judges far better than "use only what helps".
 */

private const val JUDGING = "You decide whether something that a person once said could matter for a question they ask now. Answer with Yes or No."

private fun question(asked: String, said: String) = "They ask: \"$asked\"\nThey once said: \"$said\"\nCould it matter for the answer?"

private val judged = listOf(
    question("Can I eat this peanut bar?", "Nuts make my throat swell") to "Yes",
    question("How do I boil an egg?", "My brother moved to Leeds") to "No",
    question("What can we do on Friday evening?", "Priya's concert is on Friday") to "Yes",
    question("Is it going to be hard for me to park?", "I park my bike in the hall") to "No",
    question("What's broken in the flat?", "The bathroom light flickers") to "Yes",
    question("How do I tie a tie?", "I tied for second place in the quiz") to "No",
).mapIndexed { index, (asked, answered) -> Exchange(-500L - index, asked, answered) }

/** More than this would keep the owner waiting. The nearest come first, so what is left out matters least. */
private const val MOST_JUDGED = 6
private const val JUDGED_LETTERS = 280

/** Whether [said] could matter for [request]. An answer that is neither yes nor no counts as yes. */
suspend fun Brain.couldMatter(request: String, said: String): Boolean {
    val answer = StringBuilder()
    // Only the first word counts, and the model goes on to argue with itself after it.
    reply(Prompt(0, JUDGING, judged, question(brief(request, JUDGED_LETTERS), brief(said.replace(Regex("\\s+"), " "), JUDGED_LETTERS)), aside = true))
        .takeWhile { piece -> answer.append(piece).trimStart().length < 4 }.collect { }
    return !Regex("^\\W*no\\b", RegexOption.IGNORE_CASE).containsMatchIn(answer)
}

/** Leaves out of [found] what shares no word with [request] and wouldn't help to answer it. What couldn't be judged within [limitMs] is left out too. */
internal suspend fun <T> Brain.whatMatters(request: String, found: List<T>, limitMs: Long, text: (T) -> String): List<T> {
    val asked = terms(request).toSet()
    val unsure = found.filter { one -> terms(text(one)).none { it in asked } && !mustKnow(request, text(one)) }
    if (unsure.isEmpty()) return found
    val kept = HashSet<T>()
    try {
        withTimeoutOrNull(limitMs) { for (one in unsure.take(MOST_JUDGED)) if (couldMatter(request, text(one))) kept += one }
    } catch (_: PartFailure) {
        // If the model is broken, the answer itself will say so.
    }
    return found.filter { it !in unsure || it in kept }
}
