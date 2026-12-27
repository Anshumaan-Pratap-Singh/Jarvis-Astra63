package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.actions.AlertBook
import dev.jarvis.astra63.core.actions.AlertKind
import java.io.File
import java.io.IOException
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** @property key Stays the same for as long as it is the same reminder. */
data class Bell(val key: String, val at: LocalDateTime, val label: String)

/** Everything in the notes that Jarvis should remind the owner of, the soonest first. */
fun NoteMap.bells(today: LocalDate): List<Bell> = buildList {
    for (task in tasks()) if (!task.done && task.due != null) add(Bell(task.key, task.due.rings(), task.words))
    for (project in projects()) {
        val due = project.shelf.dueDay() ?: continue
        val name = project.shelf.name
        val ends = "project|${project.shelf.id}|$due"
        add(Bell(ends, due.atTime(Due.MORNING), "The deadline of $name is today"))
        add(Bell("$ends|early", due.minusDays(7).atTime(Due.MORNING), "The deadline of $name is in a week"))
    }
    for (birthday in birthdays(today)) {
        val day = birthday.next(today)
        val key = "birthday|${birthday.who.hashCode()}|$day"
        val turning = birthday.turns(day)?.let { ", turning $it" }.orEmpty()
        add(Bell(key, day.atTime(Due.MORNING), "${birthday.whose()} birthday is today$turning"))
        add(Bell("$key|early", day.minusDays(7).atTime(Due.MORNING), "${birthday.whose()} birthday is in a week$turning"))
    }
}.distinctBy { it.key }.sortedBy { it.at }

/**
 * Rings for what is due in the notes, as reminders in Jarvis's own [AlertBook]. Only the nearest are set, because Android has
 * room for a limited number, and the rest follow as those go by.
 *
 * @param file Which reminder belongs to what. It holds no words of the owner's.
 */
class TaskBells(private val file: File) {
    private data class Set(val at: LocalDateTime, val alert: Long)

    @Synchronized fun sync(bells: List<Bell>, book: AlertBook, now: ZonedDateTime) {
        val here = now.toLocalDateTime()
        val before = read()
        val known = HashMap(before)
        val wanted = bells.associateBy { it.key }
        val gone = known.filterKeys { it !in wanted }
        if (gone.isNotEmpty()) {
            book.cancel(gone.map { it.value.alert })
            known -= gone.keys
        }
        // One that the owner cancelled, or that has rung, is not set again.
        for (bell in bells.filter { it.at > here }.take(MOST)) {
            if (bell.key in known) continue
            try {
                known[bell.key] = Set(bell.at, book.setAt(AlertKind.Reminder, bell.at.atZone(now.zone), bell.label).id)
            } catch (_: PartFailure) {
                // Android doesn't allow it yet, or has no room. The next time may be better.
                break
            }
        }
        known.entries.removeAll { it.value.at < here.minusDays(KEPT_DAYS) }
        if (known != before) write(known)
    }

    private fun read(): Map<String, Set> = try {
        if (!file.isFile) emptyMap() else file.readLines().mapNotNull { line ->
            val (at, alert, key) = line.split('\t', limit = 3).takeIf { it.size == 3 } ?: return@mapNotNull null
            try { key to Set(LocalDateTime.parse(at), alert.toLong()) } catch (_: DateTimeException) { null } catch (_: NumberFormatException) { null }
        }.toMap()
    } catch (_: IOException) {
        emptyMap()
    }

    private fun write(known: Map<String, Set>) {
        val fresh = File(file.path + ".new")
        fresh.writeText(known.entries.joinToString("\n") { "${it.value.at}\t${it.value.alert}\t${it.key}" })
        if (!fresh.renameTo(file)) fresh.copyTo(file, overwrite = true)
    }

    private companion object {
        const val MOST = 40
        const val KEPT_DAYS = 2L
    }
}

/** A topic in a category for projects, with the tasks on it. */
data class Project(val shelf: Shelf, val tasks: List<Task>) {
    val open get() = tasks.filter { !it.done }
    val done get() = tasks.count { it.done }

    /** From 0 to 1, or null when it has no tasks. */
    val progress: Float? get() = if (tasks.isEmpty()) null else done.toFloat() / tasks.size

    /** What to do next: what the owner said, or else what is being done, or the first task that is open. */
    val next: String? get() = shelf.nextStep ?: (open.firstOrNull { it.state == TaskState.DOING } ?: open.firstOrNull())?.words

    /** Why it doesn't get on, or null. */
    fun stuck(map: NoteMap, today: LocalDate): String? {
        val due = shelf.dueDay()
        val touched = map.on(shelf).maxOfOrNull { it.updatedAtMs }?.let { java.time.Instant.ofEpochMilli(it).atZone(java.time.ZoneId.systemDefault()).toLocalDate() }
        val late = open.overdue(today).size
        return when {
            tasks.isNotEmpty() && open.isEmpty() && shelf.nextStep == null -> null
            due != null && due < today -> "its deadline was ${ChronoUnit.DAYS.between(due, today).let { if (it == 1L) "yesterday" else "$it days ago" }}"
            late > 0 -> if (late == 1) "one task is overdue" else "$late tasks are overdue"
            next == null -> "it has no next step"
            touched != null && ChronoUnit.DAYS.between(touched, today) >= STILL_DAYS -> "nothing has changed for ${ChronoUnit.DAYS.between(touched, today)} days"
            else -> null
        }
    }

    private companion object {
        const val STILL_DAYS = 14L
    }
}

fun Shelf.dueDay(): LocalDate? = try { due?.let(LocalDate::parse) } catch (_: DateTimeException) { null }

/** What the owner is working on: every topic right under a category for projects. */
fun NoteMap.projects(): List<Project> {
    val all = tasks()
    return shelves.filter { it.parent == null && it.kind == ShelfKind.PROJECTS }.flatMap(shelves::inside).map { shelf ->
        val ids = on(shelf).mapTo(HashSet()) { it.id }
        Project(shelf, all.filter { it.note.id in ids })
    }
}
