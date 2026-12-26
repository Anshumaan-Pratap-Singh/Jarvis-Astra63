package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * What one day holds.
 *
 * @property own The owner's note about the day itself, or null.
 * @property notes What was kept on it, the newest first.
 * @property tasks What was or is due on it.
 */
data class DayKept(val day: LocalDate, val own: Note? = null, val notes: List<Note> = emptyList(), val tasks: List<Task> = emptyList(), val birthdays: List<Birthday> = emptyList(), val deadlines: List<Shelf> = emptyList()) {
    val empty get() = own == null && notes.isEmpty() && tasks.isEmpty() && birthdays.isEmpty() && deadlines.isEmpty()
}

private val dayFormat = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK)

/** What a day is called at the top of its note. */
fun dayTitle(day: LocalDate): String = day.format(dayFormat)

/** The note that the owner began for [day]. */
fun NoteMap.dayNote(day: LocalDate): Note? = dayTitle(day).let { name -> notes.lastOrNull { it.file == null && !it.fact && (it.title ?: it.text.lineSequence().first()).trim(' ', '#').equals(name, ignoreCase = true) } }

/** Everything that belongs to a day of [month]. Days that hold nothing are left out. */
fun NoteMap.month(month: YearMonth, zone: ZoneId): Map<LocalDate, DayKept> {
    val days = month.atDay(1)..month.atEndOfMonth()
    val made = notes.asReversed().groupBy { Instant.ofEpochMilli(it.createdAtMs).atZone(zone).toLocalDate() }
    val due = tasks().filter { it.due != null }.groupBy { it.due!!.day }
    val born = birthdays(days.start).groupBy { it.next(days.start) }
    val ends = projects().map { it.shelf }.filter { it.dueDay() != null }.groupBy { it.dueDay()!! }
    val own = notes.filter { it.file == null && !it.fact }.associateBy { (it.title ?: it.text.lineSequence().first()).trim(' ', '#').lowercase() }
    return generateSequence(days.start) { it.plusDays(1).takeIf { next -> next in days } }.map { day ->
        val mine = own[dayTitle(day).lowercase()]
        DayKept(day, mine, made[day].orEmpty().filter { it.id != mine?.id }, due[day].orEmpty(), born[day].orEmpty(), ends[day].orEmpty())
    }.filter { !it.empty }.associateBy { it.day }
}
