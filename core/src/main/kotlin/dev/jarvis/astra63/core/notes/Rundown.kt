package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.memory.closing
import dev.jarvis.astra63.core.memory.opening
import dev.jarvis.astra63.core.memory.spokenBack
import dev.jarvis.astra63.core.memory.tidy
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * What the owner kept, decided and did in some days. It only counts and quotes, so nothing in it can be made up.
 *
 * @property done Tasks that were ticked then.
 * @property open Tasks that were due then and still aren't done.
 * @property about The topics that the most of it is about, with how much.
 */
data class Rundown(
    val days: ClosedRange<LocalDate>, val notes: List<Note>, val memories: List<Note>, val decisions: List<Note>, val questions: List<Note>, val done: List<Task>, val open: List<Task>, val about: List<Pair<String, Int>>,
)

fun NoteMap.rundown(days: ClosedRange<LocalDate>, zone: ZoneId): Rundown {
    val kept = notes.filter { !it.isPlace() && Instant.ofEpochMilli(it.createdAtMs).atZone(zone).toLocalDate() in days }.sortedByDescending { it.createdAtMs }
    val ids = kept.mapTo(HashSet()) { it.id }
    val tasks = tasks()
    val about = shelves.filter { (it.kind != ShelfKind.PEOPLE || it.parent != null) && it.kind != ShelfKind.PLACES }.map { shelf -> shelf.name to on(shelf).count { it.id in ids } }.filter { it.second > 1 }.sortedByDescending { it.second }
    val decisions = kept.filter { it.isDecision() }
    val questions = kept.filter { it.isOpenQuestion() }
    val lists = tasks.mapTo(HashSet()) { it.note.id }
    // A list of tasks is told by its tasks.
    val rest = kept.filter { it !in decisions && it !in questions && (it.id !in lists || it.title == null) }
    return Rundown(
        days, rest.filter { !it.fact }, rest.filter { it.fact }, decisions, questions,
        tasks.filter { it.doneOn != null && it.doneOn in days }.sortedByDescending { it.doneOn }, tasks.filter { !it.done && it.due != null && it.due.day in days }, about.take(4),
    )
}

private val asked = listOf(
    "^(?:(?:can i have|i want|i'd like|give me|show me|do|make(?: me)?|read me|tell me|get me) )?(?:a |the |my |another )?(?:quick |short |full )?(?:run-?\\s?down|round-?\\s?up|recap|review)(?: (?:of|for|on|about|from))?(?: (.+))?$",
    "^(?:recap|review|sum up|summari[sz]e|run (?:me )?through) (?:my )?((?:day|week|month|year)|(?:the )?(?:last|past|this) .+|(?:from|between|since) .+|today|yesterday)$",
    "^what (?:did i|have i) (?:do|done|been doing|been up to|get done|got done|work on|worked on|been working on) (.+)$",
    "^how (?:was|has) (my (?:day|week|month|year)|(?:last|this) (?:week|month|year))(?: (?:been|gone|going))?$",
).map { Regex(it, RegexOption.IGNORE_CASE) }

/** Tells the owner about any days, only when they ask for it. */
internal class RundownDesk(private val notes: LinkedNotes) : Desk {
    override suspend fun command(ownerText: String): Outcome? {
        val text = closing.replace(tidy(opening.replace(ownerText.replace('’', '\'').trim(), "").trimEnd('.', '!', '?', ' ')), "").trim(' ', ',')
        val found = asked.firstNotNullOfOrNull { it.find(text) } ?: return null
        // A bare "recap" is about the chat.
        if (found.groupValues[1].isBlank() && !Regex("run-?\\s?down|round-?\\s?up", RegexOption.IGNORE_CASE).containsMatchIn(text)) return null
        val now = notes.now()
        val whenever = found.groupValues[1].ifBlank { "my week" }.let { if (Regex("^(?:day|week|month|year)$", RegexOption.IGNORE_CASE).matches(it)) "my $it" else it }.removePrefix("the notes from ").removePrefix("my notes from ")
        // "Give me a rundown of the French Revolution" is about no days.
        val days = rangeOf(whenever, now) ?: return null
        return Outcome.Answered(told(notes.map().rundown(days, now.zone), now.toLocalDate()))
    }

    private fun told(run: Rundown, today: LocalDate): String {
        val many = run.notes.size + run.decisions.size + run.questions.size
        val head = "Your rundown of ${run.days.said()}."
        if (many + run.memories.size + run.done.size + run.open.size == 0) return "I kept nothing for you from ${run.days.said()}, and nothing was due."
        fun part(name: String, lines: List<String>, most: Int = 5) = if (lines.isEmpty()) null else "**$name**\n\n" + lines.take(most).joinToString("\n") { "- $it" } + if (lines.size > most) "\n- and ${lines.size - most} more" else ""
        fun List<Note>.lines() = map { brief(it.title ?: if (it.fact) spokenBack(it.text) else withoutMarks(it.text), 140) }
        val counts = listOfNotNull(
            many.takeIf { it > 0 }?.let { if (it == 1) "1 note" else "$it notes" }, run.done.size.takeIf { it > 0 }?.let { if (it == 1) "1 task done" else "$it tasks done" },
            run.memories.size.takeIf { it > 0 }?.let { if (it == 1) "1 thing I learned about you" else "$it things I learned about you" },
        ).joinToString(", ")
        return listOfNotNull(
            head + (if (counts.isEmpty()) "" else " $counts.") + if (run.about.isEmpty()) "" else " Most of it was about ${run.about.take(3).map { it.first }.let { if (it.size == 1) it[0] else it.dropLast(1).joinToString(", ") + " and " + it.last() }}.",
            part("Decided", run.decisions.lines()), part("Done", run.done.map { it.words }, 8), part("Was due, and still open", run.open.map { it.words + (it.due?.let { due -> ", ${due.said(today)}" } ?: "") }),
            part("Noted", run.notes.lines(), 8), part("Still an open question", run.questions.lines()), part("What I learned about you", run.memories.lines()),
        ).joinToString("\n\n")
    }
}
