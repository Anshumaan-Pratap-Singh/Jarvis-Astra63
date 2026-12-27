package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.actions.Settled
import dev.jarvis.astra63.core.actions.Spoken
import dev.jarvis.astra63.core.actions.SpokenWhen
import dev.jarvis.astra63.core.actions.Use
import dev.jarvis.astra63.core.actions.dates
import dev.jarvis.astra63.core.actions.settle
import dev.jarvis.astra63.core.actions.whenAt
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/*
 * Every box in a note is a task. When it is due and how it repeats stand in the same line, with the marks that Obsidian's
 * Tasks plugin uses, so the notes stay plain text: "- [ ] Water the plants 🔁 every week 📅 2027-01-03 09:30".
 */

enum class TaskState(val words: String) { TO_DO("To do"), DOING("Doing"), DONE("Done") }

/** @property time Null when only the day is known. */
data class Due(val day: LocalDate, val time: LocalTime? = null) : Comparable<Due> {
    override fun compareTo(other: Due) = compareValuesBy(this, other, { it.day }, { it.time ?: LocalTime.MAX })

    /** When it rings. */
    fun rings(): LocalDateTime = day.atTime(time ?: MORNING)

    companion object {
        /** When something without a time is mentioned. */
        val MORNING: LocalTime = LocalTime.of(9, 0)
    }
}

/** "every 2 weeks", or every one of [on]. */
data class Repeat(val every: Int, val unit: Unit, val on: Set<DayOfWeek> = emptySet()) {
    enum class Unit(val word: String) { DAY("day"), WEEK("week"), MONTH("month"), YEAR("year") }

    fun after(day: LocalDate): LocalDate = when {
        on.isNotEmpty() -> generateSequence(day.plusDays(1)) { it.plusDays(1) }.first { it.dayOfWeek in on }
        unit == Unit.DAY -> day.plusDays(every.toLong())
        unit == Unit.WEEK -> day.plusWeeks(every.toLong())
        unit == Unit.MONTH -> day.plusMonths(every.toLong())
        else -> day.plusYears(every.toLong())
    }

    override fun toString() = "every " + when {
        on == WEEKDAYS -> "weekday"
        on.isNotEmpty() -> on.sorted().joinToString(" and ") { it.name.lowercase().replaceFirstChar(Char::uppercase) }
        every == 1 -> unit.word
        else -> "$every ${unit.word}s"
    }

    companion object {
        internal val WEEKDAYS = DayOfWeek.entries.filter { it < DayOfWeek.SATURDAY }.toSet()
    }
}

/** @property line The line of [note] that it is on. @property doneOn The day that it was ticked, when that is known. */
data class Task(val note: Note, val line: Int, val words: String, val state: TaskState, val due: Due?, val repeat: Repeat?, val doneOn: LocalDate? = null) {
    val done get() = state == TaskState.DONE

    /** Stays the same while the task says the same. */
    val key get() = "${note.id}|${words.hashCode()}|$due"
}

private val dueMark = Regex("\\s*(?:📅|🗓️?|\\bdue:)\\s*(\\d{4}-\\d{2}-\\d{2})(?:[ T](\\d{1,2}:\\d{2}))?")
private val repeatMark = Regex("\\s*🔁\\s*(every [\\p{L}\\d ]+?)(?=\\s*(?:📅|🗓|✅|➕|⏳|🛫|\\bdue:|$))")
private val doneMark = Regex("\\s*✅\\s*(\\d{4}-\\d{2}-\\d{2})")

private const val DAY_NAMES = "monday|tuesday|wednesday|thursday|friday|saturday|sunday"
private val spokenRepeat = Regex(
    "(?:^|[\\s,]+)(?:(?:repeat(?:s|ing)? )?(every (?:other |second |\\d{1,2} )?(?:days?|weeks?|months?|years?)|every weekday|every (?:$DAY_NAMES)s?(?:(?:,| and) (?:$DAY_NAMES)s?)*|daily|weekly|monthly|yearly))\\b", RegexOption.IGNORE_CASE,
)

internal fun repeatFrom(words: String): Repeat? {
    val text = words.lowercase().trim().replace(Regex("\\s+"), " ")
    when (text) {
        "daily" -> return Repeat(1, Repeat.Unit.DAY)
        "weekly" -> return Repeat(1, Repeat.Unit.WEEK)
        "monthly" -> return Repeat(1, Repeat.Unit.MONTH)
        "yearly" -> return Repeat(1, Repeat.Unit.YEAR)
        "every weekday" -> return Repeat(1, Repeat.Unit.WEEK, Repeat.WEEKDAYS)
    }
    val days = DayOfWeek.entries.filter { it.name.lowercase() in text }
    if (days.isNotEmpty()) return Repeat(1, Repeat.Unit.WEEK, days.toSet())
    val found = Regex("^every (?:(other|second|\\d{1,2}) )?(day|week|month|year)s?$").find(text) ?: return null
    val every = when (val count = found.groupValues[1]) { "" -> 1; "other", "second" -> 2; else -> count.toInt() }
    return if (every == 0) null else Repeat(every, Repeat.Unit.entries.first { it.word == found.groupValues[2] })
}

private fun dueFrom(found: MatchResult): Due? = try {
    Due(LocalDate.parse(found.groupValues[1]), found.groupValues.getOrNull(2)?.ifEmpty { null }?.let { LocalTime.parse(it.padStart(5, '0')) })
} catch (_: DateTimeException) {
    null
}

/** The tasks in [note], from top to bottom. */
fun tasksIn(note: Note): List<Task> {
    if (note.fact || note.file != null || '[' !in note.text) return emptyList()
    var code = false
    return note.text.lines().mapIndexedNotNull { line, text ->
        if (text.trimStart().startsWith("```")) code = !code
        val found = if (code) null else tick.matchEntire(text) ?: return@mapIndexedNotNull null
        val words = found?.groupValues?.get(4) ?: return@mapIndexedNotNull null
        val plain = withoutTaskMarks(words)
        // An empty box is only waiting for its words.
        if (plain.isBlank()) return@mapIndexedNotNull null
        Task(note, line, runs(plain).plain(), stateOf(found.groupValues[3]), dueMark.find(words)?.let(::dueFrom), repeatMark.find(words)?.let { repeatFrom(it.groupValues[1]) }, doneMark.find(words)?.let(::dueFrom)?.day)
    }
}

private fun stateOf(sign: String) = when (sign) { " " -> TaskState.TO_DO; "/" -> TaskState.DOING; else -> TaskState.DONE }
private fun signOf(state: TaskState) = when (state) { TaskState.TO_DO -> " "; TaskState.DOING -> "/"; TaskState.DONE -> "x" }

internal fun withoutTaskMarks(words: String) = doneMark.replace(dueMark.replace(repeatMark.replace(words, ""), ""), "").trim()

/** All tasks: what is due first, and then what has no day, the newest first. */
fun NoteMap.tasks(): List<Task> = notes.asReversed().flatMap(::tasksIn).sortedWith(compareBy(nullsLast()) { it.due })

/** The tasks of everything on [shelf]. */
fun NoteMap.tasksOn(shelf: Shelf): List<Task> = on(shelf).mapTo(HashSet()) { it.id }.let { ids -> tasks().filter { it.note.id in ids } }

/** Where [task] is in [text] now, which may have changed since. */
private fun lineOf(text: String, task: Task): Int? {
    val now = tasksIn(task.note.copy(text = text))
    return (now.find { it.line == task.line && it.words == task.words } ?: now.find { it.words == task.words && it.due == task.due } ?: now.find { it.words == task.words })?.line
}

/**
 * [text] with [task] in another [state]. One that repeats comes again above the line when it is done, due the next time
 * after [today]. Null when it isn't there any more.
 */
fun withState(text: String, task: Task, state: TaskState, today: LocalDate): String? {
    val line = lineOf(text, task) ?: return null
    val lines = text.lines().toMutableList()
    val old = lines[line]
    val found = tick.matchEntire(old) ?: return null
    if (stateOf(found.groupValues[3]) == state) return text
    val box = found.groups[3]!!.range.first
    val bare = doneMark.replace(old, "")
    lines[line] = bare.replaceRange(box, box + 1, signOf(state)) + if (state == TaskState.DONE) " ✅ ${today.format(iso)}" else ""
    if (state == TaskState.DONE && task.repeat != null) {
        var next = task.repeat.after(task.due?.day ?: today)
        while (next <= today && task.due != null) next = task.repeat.after(next)
        val fresh = bare.replaceRange(box, box + 1, " ")
        lines.add(line, markedWith(fresh, Due(next, task.due?.time), task.repeat))
    }
    return lines.joinToString("\n")
}

/** [text] with another day for [task]. Null as [due] takes it away. */
fun withDue(text: String, task: Task, due: Due?, repeat: Repeat? = task.repeat): String? {
    val line = lineOf(text, task) ?: return null
    return text.lines().toMutableList().also { it[line] = markedWith(it[line], due, repeat) }.joinToString("\n")
}

/** [text] with other words for [task], or without it when they are blank. */
fun withWords(text: String, task: Task, words: String): String? {
    val line = lineOf(text, task) ?: return null
    val lines = text.lines().toMutableList()
    if (words.isBlank()) lines.removeAt(line) else {
        val found = tick.matchEntire(lines[line]) ?: return null
        lines[line] = markedWith(lines[line].substring(0, found.groups[4]!!.range.first) + words.trim().replace('\n', ' '), task.due, task.repeat)
    }
    return lines.joinToString("\n")
}

private val iso = DateTimeFormatter.ISO_LOCAL_DATE
private fun Due.mark() = "📅 ${day.format(iso)}" + (time?.let { " %02d:%02d".format(Locale.ROOT, it.hour, it.minute) } ?: "")

private fun markedWith(line: String, due: Due?, repeat: Repeat?): String =
    dueMark.replace(repeatMark.replace(line, ""), "").trimEnd() + (repeat?.let { " 🔁 $it" } ?: "") + (due?.let { " " + it.mark() } ?: "")

/** A line for [words], such as "call Mum tomorrow at 5", as a new task. */
fun taskLine(words: String, now: ZonedDateTime): String = "- [ ] " + pinned(words.trim().replace('\n', ' '), now).replaceFirstChar(Char::uppercase)

/**
 * Turns "due Friday" and "every week" in the boxes of [text] into marks with a real date, because a note is read long after
 * it was written. Lines that were there [before] stay as they are.
 */
internal fun pinTasks(text: String, before: String?, now: ZonedDateTime): String {
    if ('[' !in text) return text
    val old = before?.lines()?.toSet().orEmpty()
    return text.lines().joinToString("\n") { line ->
        val found = if (line in old) null else tick.matchEntire(line)
        val words = found?.groups?.get(4)
        // What is done needs no day.
        if (words == null || found.groupValues[3] !in setOf(" ", "/") || words.value.isBlank()) line else line.substring(0, words.range.first) + pinned(words.value, now)
    }
}

private fun pinned(words: String, now: ZonedDateTime): String {
    if (dueMark.containsMatchIn(words)) return words
    var text = words
    val repeat = repeatMark.find(text)?.let { found -> repeatFrom(found.groupValues[1])?.also { text = text.removeRange(found.range) } }
        ?: spokenRepeat.find(text)?.let { found -> repeatFrom(found.groupValues[1])?.also { text = text.removeRange(found.range).trim() } }
    val (rest, due) = dueAtEnd(text, now) ?: (text to null)
    val today = now.toLocalDate()
    val day = due ?: repeat?.let { Due(if (it.on.isEmpty()) today else (0L..6).map(today::plusDays).first { day -> day.dayOfWeek in it.on }) }
    if (rest.isBlank() || day == null) return words
    return markedWith(rest.trimEnd(' ', ',', ';'), day, repeat)
}

/** "from yesterday" and "since Friday" say nothing about when something must be done. */
private val otherwise = setOf("from", "since", "of", "until", "till", "after", "about", "during", "between", "version", "chapter", "page", "question", "exercise", "part")
private val beforeDue = Regex("[\\s,;(]+(?:(?:is |it's )?due|by|on|at|before|for|in|no later than|until|deadline|due (?:by|on|at|in|before))$|^(?:due|by|on)$", RegexOption.IGNORE_CASE)

/** What stands before a time at the end of [words], and that time. */
internal fun dueAtEnd(words: String, now: ZonedDateTime): Pair<String, Due>? {
    val year = Regex("[ ,]+(20\\d\\d)[.)]?$").find(words)
    val text = (if (year == null) words else words.removeRange(year.range)).trimEnd('.', ')', ' ')
    val spoken = Spoken.of(text)
    for (from in 0 until spoken.size) {
        if (spoken.tokens[from] in otherwise || from > 0 && spoken.tokens[from - 1] in otherwise) continue
        val found = spoken.tokens.whenAt(from) ?: continue
        if (found.end != spoken.size) continue
        // "Buy 2 eggs" and "at 5" alone: a plain number is no day.
        val due = found.value.asDue(now, year?.groupValues?.get(1)?.toInt()) ?: continue
        if (from == 0) return "" to due
        val before = spoken.slice(0, from).original()
        val end = text.indexOf(before).takeIf { it >= 0 } ?: return null
        var rest = text.substring(0, end + before.length)
        while (true) rest = beforeDue.replace(rest, "").takeIf { it != rest } ?: break
        return rest.trimEnd(' ', '(', ',', ';', '–', '-') to due
    }
    return null
}

/** The time that [text] says and nothing else, such as "next Friday at 5". */
internal fun dueFrom(text: String, now: ZonedDateTime): Due? {
    Regex("^\\d{4}-\\d{2}-\\d{2}$").find(text.trim())?.let { return try { Due(LocalDate.parse(it.value)) } catch (_: DateTimeException) { null } }
    return dueAtEnd(text.trim().replace(Regex("^(?:by|on|due|before|until|for) ", RegexOption.IGNORE_CASE), ""), now)?.takeIf { it.first.isBlank() }?.second
}

private fun SpokenWhen.asDue(now: ZonedDateTime, year: Int?): Due? {
    after?.let { span -> return now.plusDays(span.days).plusSeconds(span.seconds).let { Due(it.toLocalDate(), if (span.seconds == 0L) null else it.toLocalTime().withSecond(0).withNano(0)) } }
    val today = now.toLocalDate()
    val dates = day?.dates(today, now)?.ifEmpty { return null }
    val on = dates?.first()?.let { date -> if (year == null) date else try { date.withYear(year) } catch (_: DateTimeException) { date } }
    if (clock == null && part == null) return on?.let { Due(it) }
    val at = when (val settled = settle(Use.Reminder, now)) {
        is Settled.At -> settled.time
        // Someone who works at five means the afternoon.
        is Settled.Either -> settled.options.firstOrNull { it.hour in 8..20 } ?: settled.options.first()
        is Settled.Unclear -> return on?.let { Due(it) }
    }
    return Due(if (year != null && on != null) on else at.toLocalDate(), at.toLocalTime().withSecond(0).withNano(0))
}

private val dayMonth = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.UK)
private val dayMonthYear = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)

/** "today", "Friday 8 January, 5 pm" or "yesterday". */
fun Due.said(today: LocalDate): String {
    val name = when (day) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        today.minusDays(1) -> "yesterday"
        else -> day.format(if (day.year == today.year || day > today && day < today.plusMonths(6)) dayMonth else dayMonthYear)
    }
    return if (time == null) name else "$name, ${dev.jarvis.astra63.core.actions.timeName(time)}"
}

/** The marks of a task as words, for reading. */
internal fun readableTask(words: String): String = doneMark.replace(
    dueMark.replace(repeatMark.replace(words) { ", " + it.groupValues[1] }) { found ->
        val due = dueFrom(found) ?: return@replace found.value
        ", due ${due.day.format(DateTimeFormatter.ofPattern("EEE d MMM yyyy", Locale.UK))}" + (due.time?.let { " at " + dev.jarvis.astra63.core.actions.timeName(it) } ?: "")
    }, "",
)

/** What is due on a day before [today] and isn't done. */
fun List<Task>.overdue(today: LocalDate) = filter { !it.done && it.due != null && it.due.day < today }
fun List<Task>.dueIn(days: ClosedRange<LocalDate>) = filter { !it.done && it.due != null && it.due.day in days }

/** The next [day] of the week from [today] on. */
internal fun next(day: DayOfWeek, today: LocalDate): LocalDate = today.with(TemporalAdjusters.nextOrSame(day))
