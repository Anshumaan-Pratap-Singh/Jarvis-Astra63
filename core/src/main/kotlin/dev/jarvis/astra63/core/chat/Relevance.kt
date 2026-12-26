package dev.jarvis.astra63.core.chat

import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.memory.mustKnow
import dev.jarvis.astra63.core.memory.terms
import dev.jarvis.astra63.core.notes.brief
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.withTimeoutOrNull

/*
 * Search by meaning also brings memories that only sound like the request, and a small model mentions whatever it is
 * given. So it is first asked about each of those by itself, which it judges far better than "use only what helps".
 */

private const val JUDGING = "A person asks a question about their own life. You see one thing they once told you. " +
    "Say Yes if it answers the question or helps to answer it. Say No if it is only about something similar, or if it leaves the question open."

private fun question(asked: String, said: String) = "They ask: \"$asked\"\nThey once said: \"$said\"\nDoes it help to answer that?"

/** The refusals share their subject with the question, because that is what a search by meaning gets wrong. */
private val judged = listOf(
    question("Can I eat this peanut bar?", "Nuts make my throat swell") to "Yes",
    question("What's my brother's job?", "My brother moved to Leeds") to "No",
    question("What can we do on Friday evening?", "Priya's concert is on Friday") to "Yes",
    question("How old is my bike?", "I park my bike in the hall") to "No",
    question("What's broken in the flat?", "The bathroom light flickers") to "Yes",
    question("What's my favourite tie?", "I tied for second place in the quiz") to "No",
    question("Which pet do I have?", "Our hamster sleeps in the airing cupboard") to "Yes",
    question("Which vet do I use?", "Our hamster sleeps in the airing cupboard") to "No",
).mapIndexed { index, (asked, answered) -> Exchange(-500L - index, asked, answered) }

/** More than this would keep the owner waiting. The nearest come first, so what is left out matters least. */
private const val MOST_JUDGED = 6
private const val JUDGED_LETTERS = 280

/** Gets ready to judge memories, so that the first question about them is answered as soon as the others. */
internal suspend fun Brain.practiseJudging() = practise(JUDGING, judged)

/**
 * Asks about one thing after another in the same conversation, so that the model reads the examples only once. With what
 * else was found before its eyes it also judges better: 11 of 12 that help instead of 9, and 22 of 24 that don't.
 */
class Judge(private val brain: Brain, private val request: String) {
    private val asked = ArrayList(judged)

    /** Whether [said] helps with the request. An answer that is neither yes nor no counts as yes. */
    suspend fun couldMatter(said: String): Boolean {
        val answer = StringBuilder()
        val question = question(brief(request, JUDGED_LETTERS), brief(said.replace(Regex("\\s+"), " "), JUDGED_LETTERS))
        val id = ids.decrementAndGet()
        brain.reply(Prompt(id, JUDGING, asked.toList(), question, aside = true, brief = true)).collect(answer::append)
        asked += Exchange(id, question, answer.toString())
        return !Regex("^\\W*no\\b", RegexOption.IGNORE_CASE).containsMatchIn(answer)
    }

    private companion object {
        /** Never the same twice, because that is how a model knows that it has read what came before. */
        val ids = AtomicLong(-1_000)
    }
}

/**
 * Leaves out of [found] what shares no word with [request] and wouldn't help to answer it. What couldn't be judged within [limitMs] is left out too.
 *
 * @param sure Stands out so much that it needs no judging. The model turns down one in five things that would have helped.
 */
internal suspend fun <T> Brain.whatMatters(request: String, found: List<T>, limitMs: Long, sure: (T) -> Boolean = { false }, text: (T) -> String): List<T> {
    val asked = terms(request).toSet()
    val unsure = found.filter { one -> !sure(one) && terms(text(one)).none { it in asked } && !mustKnow(request, text(one)) }
    if (unsure.isEmpty()) return found
    val kept = HashSet<T>()
    try {
        val judge = Judge(this, request)
        withTimeoutOrNull(limitMs) { for (one in unsure.take(MOST_JUDGED)) if (judge.couldMatter(text(one))) kept += one }
    } catch (_: PartFailure) {
        // If the model is broken, the answer itself will say so.
    }
    return found.filter { it !in unsure || it in kept }
}
