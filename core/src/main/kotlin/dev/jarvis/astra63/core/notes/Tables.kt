package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.memory.closing
import dev.jarvis.astra63.core.memory.opening
import dev.jarvis.astra63.core.memory.spokenBack
import dev.jarvis.astra63.core.memory.tidy
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * Tables made from the notes, asked for in plain words: "my books with author and started, sorted by started". A saved one is a
 * note with those words between ```table and ```, so it is worked out again whenever it is looked at.
 */

/** @property notes The note that each row is about, or null, in the order of [rows]. */
data class LiveTable(val columns: List<String>, val rows: List<List<String>>, val notes: List<String?>)

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

/** A line such as "**Author:** Le Guin", "Rating:: 8" or "- Time: 40 minutes". */
private val fieldLine = Regex("^\\s*(?:[-*+]\\s+)?(?:\\*\\*([^*:|\\[\\]]{1,30}?)\\s*:\\*\\*|\\*\\*([^*:|\\[\\]]{1,30}?)\\*\\*\\s*:|([\\p{L}][\\p{L}\\d /'’-]{0,29}?)\\s*::?(?=\\s))\\s*(.+?)\\s*$")

/** What a note says about itself, line by line, by its name in small letters. */
fun fieldsOf(note: Note): Map<String, String> = if (note.fact || note.file != null) emptyMap() else buildMap {
    for (line in note.text.lineSequence()) {
        if (tick.matches(line)) continue
        val found = fieldLine.matchEntire(line) ?: continue
        val name = found.groupValues.subList(1, 4).first { it.isNotEmpty() }.trim()
        if (name.split(' ').size > 4) continue
        putIfAbsent(name.lowercase(), runs(found.groupValues[4]).plain())
    }
}

private class Row(val note: Note?, val cells: Map<String, String>, val sorts: Map<String, Comparable<*>> = emptyMap())

private const val SPLIT = "(?: (?:with|showing|and show|and their|with their|with the|listing)(?: the)?(?: columns?)? | columns )"
private val sorted = pattern("[, ]+(?:sorted|ordered|sort|order|ranked) by (?:the )?(.+?)(?:[, ]+(descending|highest first|newest first|latest first|largest first|biggest first|best first|backwards|z to a|ascending|lowest first|oldest first|smallest first))?$")
private val newestFirst = pattern("[, ]+(newest|oldest|latest) first$")
private val limits = pattern("^(?:the |my )?(?:(?:last|latest|newest|top|first) )?(\\d{1,3}) ")
private val wherever = pattern("[, ]+(?:where|whose|that have|when) (?:the )?(.+?) (is not|isn't|is|are|equals|=|over|above|more than|at least|greater than|>=|>|under|below|less than|at most|<=|<|contains?|includes?|has|mentions?)(?: (over|above|more than|at least|under|below|less than|at most|not))? (.+?)$")
private val withDone = pattern("^(?:all |of |my |the |every )*(?:(open|unfinished|done|finished|completed|overdue|late|doing) )?(?:tasks|to-?dos)(?: (?:that are )?(open|done|overdue|finished))?(?: (?:due|for|from|in|on|of) (.+))?$")
private val sourceProjects = pattern("^(?:all |of |my |the |current )*projects$")
private val sourcePeople = pattern("^(?:all |of |my |the |upcoming |everyone's |people's )*birthdays(?: i know)?$")
private val sourceSpecial = pattern("^(?:all |of |my |the |open )*(decisions|questions)(?: (?:from|in|during) (.+))?$")
private val sourceNotes = pattern("^(?:all |of |my |the |every )*(?:notes?)(?: (?:in|under|on|from|about|tagged|with the tag|made|written|for) (?:the |my )?(.+))?$")
private val day = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.UK)

/**
 * The table that [words] ask for, or null when they name nothing in these notes. "The planets" is for the world to answer.
 *
 * @param sure The words stand in a saved table, so a plain name is looked for in every way.
 */
fun NoteMap.table(words: String, now: ZonedDateTime, sure: Boolean = false): LiveTable? {
    var text = words.trim().trimEnd('.', '?').replace('’', '\'').replace(Regex("\\s+"), " ")
    var by: String? = null
    var down = false
    sorted.find(text)?.let { found ->
        by = found.groupValues[1].lowercase()
        down = Regex("^(?:desc|high|new|latest|large|big|best|back|z)", RegexOption.IGNORE_CASE).containsMatchIn(found.groupValues[2])
        text = text.removeRange(found.range)
    } ?: newestFirst.find(text)?.let { found -> by = "kept"; down = !found.groupValues[1].equals("oldest", true); text = text.removeRange(found.range) }
    val conditions = ArrayList<(Row) -> Boolean>()
    wherever.find(text)?.let { found ->
        val (field, first, second, value) = found.destructured
        val name = field.lowercase().removePrefix("the ").trim()
        val how = (second.ifEmpty { first }).lowercase()
        val number = amount(value)
        conditions += { row ->
            val cell = row.cell(name)
            val here = cell?.let(::amount)
            when (how) {
                "over", "above", "more than", "greater than", ">" -> here != null && number != null && here > number
                "at least", ">=" -> here != null && number != null && here >= number
                "under", "below", "less than", "<" -> here != null && number != null && here < number
                "at most", "<=" -> here != null && number != null && here <= number
                "is not", "isn't", "not" -> cell != null && !same(cell, value)
                "is", "are", "equals", "=" -> cell != null && same(cell, value)
                else -> cell != null && cell.contains(value.trim(), ignoreCase = true)
            }
        }
        text = text.removeRange(found.range)
    }
    val most = limits.find(text)?.let { found -> text = "my " + text.removeRange(found.range); found.groupValues[1].toInt() }
    val cut = Regex(SPLIT, RegexOption.IGNORE_CASE).find(text)
    val asked = cut?.let { text.substring(it.range.last + 1).split(Regex("\\s*,\\s*(?:and )?| and ")).map { name -> name.trim().lowercase().removePrefix("the ").removePrefix("their ") }.filter(String::isNotEmpty) }.orEmpty()
    val source = (if (cut == null) text else text.substring(0, cut.range.first)).trim(' ', ',')
    val (usual, rows) = rows(source, now, sure) ?: return null
    // The fields that the most of them have, when the owner names none.
    val columns = asked.ifEmpty { usual ?: rows.flatMap { row -> row.cells.keys - KNOWN }.groupingBy { it }.eachCount().filter { it.value * 2 >= rows.size }.entries.sortedByDescending { it.value }.take(3).map { it.key }.ifEmpty { listOf("kept") } }
    val left = rows.filter { row -> conditions.all { it(row) } }.let { some ->
        val name = by ?: return@let some
        val (known, unknown) = some.partition { it.cell(name) != null }
        val inOrder = known.sortedWith { one, other -> compare(one.sort(name), other.sort(name)) }
        (if (down) inOrder.asReversed() else inOrder) + unknown
    }.let { if (most == null) it else it.take(most) }
    val head = rows.firstOrNull()?.cells?.keys?.firstOrNull() ?: "note"
    return LiveTable((listOf(head) + (columns - head)).map { it.replaceFirstChar(Char::uppercase) }, left.map { row -> listOf(row.cells[head].orEmpty()) + (columns - head).map { row.cell(it).orEmpty() } }, left.map { it.note?.id })
}

private val KNOWN = setOf("note", "kept", "changed", "links", "category", "words")
private fun same(cell: String, value: String) = shelfKey(cell) == shelfKey(value)

/** By its name, or by one that means the same: "author" finds "By". */
private fun Row.cell(name: String): String? = cells[name] ?: cells.entries.firstOrNull { (key, _) -> key.trimEnd('s') == name.trimEnd('s') }?.value
    ?: ALIKE.firstOrNull { name in it }?.firstNotNullOfOrNull { cells[it] } ?: cells.entries.firstOrNull { (key, _) -> key.split(' ').contains(name) }?.value

private val ALIKE = listOf(setOf("author", "by", "writer"), setOf("date", "when", "day", "on", "kept", "created", "written", "made"), setOf("changed", "updated", "edited"), setOf("rating", "score", "stars"), setOf("next", "next step"), setOf("deadline", "due", "due date"), setOf("started", "begun"), setOf("topic", "category", "categories"), setOf("state", "status"), setOf("title", "name", "note"))

private fun Row.sort(name: String): Comparable<*> = sorts[name] ?: ALIKE.firstOrNull { name in it }?.firstNotNullOfOrNull { sorts[it] } ?: cell(name).orEmpty().let { cell -> amount(cell) ?: cell.lowercase() }

@Suppress("UNCHECKED_CAST")
private fun compare(one: Comparable<*>, other: Comparable<*>): Int =
    if (one::class == other::class) (one as Comparable<Any>).compareTo(other) else if (one is Double) -1 else if (other is Double) 1 else one.toString().compareTo(other.toString())

private fun amount(text: String): Double? = Regex("-?\\d+(?:,\\d{3})*(?:\\.\\d+)?").find(text)?.value?.replace(",", "")?.toDoubleOrNull()

/** What to show when no columns are named, and the rows. */
private fun NoteMap.rows(source: String, now: ZonedDateTime, sure: Boolean): Pair<List<String>?, List<Row>>? {
    val today = now.toLocalDate()
    fun keptOn(note: Note) = Instant.ofEpochMilli(note.createdAtMs).atZone(now.zone).toLocalDate()
    fun shown(date: LocalDate) = date.format(day)
    withDone.find(source)?.let { found ->
        val state = (found.groupValues[1] + found.groupValues[2]).lowercase()
        val where = found.groupValues[3]
        val shelf = shelves.called(where.removeSuffix(" project").removePrefix("project "))
        val days = if (where.isEmpty() || shelf != null) null else when (where.lowercase()) {
            "this week" -> today..next(java.time.DayOfWeek.SUNDAY, today)
            "next week" -> next(java.time.DayOfWeek.SUNDAY, today).let { it.plusDays(1)..it.plusDays(7) }
            "this month" -> today..today.withDayOfMonth(today.lengthOfMonth())
            else -> dueFrom(where, now)?.day?.let { it..it } ?: rangeOf(where, now) ?: return null
        }
        val tasks = (if (shelf == null) tasks() else tasksOn(shelf)).filter { task ->
            when (state) {
                "" -> true
                "open", "unfinished" -> !task.done
                "doing" -> task.state == TaskState.DOING
                "overdue", "late" -> !task.done && task.due != null && task.due.day < today
                else -> task.done
            } && (days == null || task.due != null && task.due.day in days)
        }
        return listOf("due", "state") to tasks.map { task ->
            Row(task.note, linkedMapOf("task" to task.words, "due" to task.due?.said(today).orEmpty(), "state" to task.state.words, "repeats" to task.repeat?.toString().orEmpty(), "note" to nameOf(task.note), "done" to task.doneOn?.let(::shown).orEmpty()).filterValues { it.isNotEmpty() },
                buildMap { task.due?.let { put("due", it) }; put("state", task.state.ordinal.toDouble()); task.doneOn?.let { put("done", it) } })
        }
    }
    if (sourceProjects.matches(source)) return listOf("next step", "deadline", "progress") to projects().map { project ->
        val due = project.shelf.dueDay()
        Row(null, linkedMapOf("project" to project.shelf.name, "goal" to project.shelf.goal.orEmpty(), "next step" to project.next.orEmpty(), "deadline" to due?.let(::shown).orEmpty(), "progress" to project.progress?.let { "${(it * 100).toInt()}%" }.orEmpty(), "stuck" to project.stuck(this, today).orEmpty(), "open" to "${project.open.size}").filterValues { it.isNotEmpty() },
            buildMap { due?.let { put("deadline", it) } })
    }.ifEmpty { return null }
    if (sourcePeople.matches(source)) return listOf("birthday", "turns") to birthdays(today).map { one ->
        val next = one.next(today)
        Row(notes.find { it.id == one.note }, linkedMapOf("who" to one.who.replaceFirstChar(Char::uppercase), "birthday" to shown(next), "turns" to one.turns(next)?.toString().orEmpty()).filterValues { it.isNotEmpty() }, mapOf("birthday" to next))
    }.ifEmpty { return null }

    fun rowsOf(some: List<Note>) = some.asReversed().map { note ->
        val on = shelves.filter { note.id in it.members }.joinToString(", ") { it.name }
        val title = Regex("^\\p{L}+: (?=\\S)").replace(nameOf(note), "")
        Row(note, linkedMapOf("note" to brief(if (note.fact) spokenBack(note.text) else title, 80)) + fieldsOf(note) + mapOf("kept" to shown(keptOn(note)), "changed" to shown(Instant.ofEpochMilli(note.updatedAtMs).atZone(now.zone).toLocalDate()), "links" to "${links.count { note.id == it.first || note.id == it.second }}") + if (on.isEmpty()) emptyMap() else mapOf("category" to on),
            mapOf("kept" to note.createdAtMs.toDouble(), "changed" to note.updatedAtMs.toDouble()))
    }
    sourceSpecial.find(source)?.let { found ->
        val days = found.groupValues[2].ifEmpty { null }?.let { rangeOf(it, now) ?: return null }
        return listOf("kept") to rowsOf(notes.filter { (if (found.groupValues[1].equals("decisions", true)) it.isDecision() else it.isOpenQuestion()) && (days == null || keptOn(it) in days) })
    }
    val named = sourceNotes.find(source)
    if (named != null && named.groupValues[1].isEmpty()) return null to rowsOf(notes.filter { !it.fact && it.file == null })
    val name = (named?.groupValues?.get(1) ?: source.replace(pattern("^(?:all |of |the )*(?:my )?"), "")).trim()
    val own = named != null || sure || pattern("^(?:all )?(?:of )?my ").containsMatchIn(source)
    if (named != null) rangeOf(name, now)?.let { days -> return listOf("kept") to rowsOf(notes.filter { !it.fact && keptOn(it) in days }) }
    if (name.startsWith("#")) return null to rowsOf(notes.filter { name.drop(1).lowercase() in tagsOf(it) })
    shelves.called(name)?.takeIf { own || shelfKey(it.name) == shelfKey(name) }?.let { shelf -> return null to rowsOf(on(shelf)) }
    if (!own) return null
    // Notes that begin with "Book: …", as a template does.
    val kind = name.lowercase().let { if (it.endsWith("ies")) it.dropLast(3) + "y" else it.removeSuffix("s") }
    val begun = notes.filter { !it.fact && it.file == null && nameOf(it).lowercase().let { title -> title.startsWith("$kind:") || title.startsWith("$kind on ") } }
    if (begun.isNotEmpty()) return null to rowsOf(begun)
    val tagged = notes.filter { note -> tagsOf(note).any { it == name.lowercase() || it == kind } }
    if (tagged.isNotEmpty()) return null to rowsOf(tagged)
    val shelfLike = shelves.find { shelfKey(it.name).trimEnd('s') == shelfKey(name).trimEnd('s') }
    if (shelfLike != null) return null to rowsOf(on(shelfLike))
    return if (named == null) null else listOf("kept") to rowsOf(notes.filter { it.text.contains(name, ignoreCase = true) }).ifEmpty { return null }
}

/** As Markdown, with at most [most] rows. */
fun LiveTable.markdown(most: Int = Int.MAX_VALUE): String {
    fun cell(text: String) = text.replace("|", "\\|").replace('\n', ' ')
    return (listOf(columns, columns.map { "---" }) + rows.take(most)).joinToString("\n") { row -> "| " + row.joinToString(" | ", transform = ::cell) + " |" }
}

private val askedFor = pattern("^(?:(?:make|show|give|create|draw|build|get|i want|read)(?: me)? )?(?:a |the |another )?table (?:of|with|for|from|showing|listing) (.+)$|^(?:show|list|put)(?: me)? (.+?) (?:as|in) a table$")
private val saveIt = pattern("^(?:save|keep|pin) (?:that|the|this|it as a|that as a)(?: last)? ?table(?: (?:as|called|named|under) (.+))?$|^(?:save|keep) it as a (?:live )?table(?: (?:called|named) (.+))?$")
private val open = pattern("^(?:show|open|read|update)(?: me)? (?:my |the )?(?:saved )?(.+?) table$|^(?:show|open)(?: me)? (?:my |the )?table (?:called |named )?(.+)$")

internal class TableDesk(private val notes: LinkedNotes) : Desk {
    /** The words of the last table, so that the owner can keep it. */
    @Volatile private var last: String? = null

    override suspend fun command(ownerText: String): Outcome? {
        val text = closing.replace(tidy(opening.replace(ownerText.replace('’', '\'').trim(), "").trimEnd('.', '!', '?', ' ')), "").trim(' ', ',')
        saveIt.find(text)?.let { found ->
            val words = last ?: return Outcome.NeedsClarification("Which table? Say, for example, “make a table of my books with author and started”.")
            val name = found.groupValues.drop(1).firstOrNull { it.isNotBlank() }?.replaceFirstChar(Char::uppercase) ?: words.replace(pattern("^(?:my|the|all) "), "").substringBefore(" with ").replaceFirstChar(Char::uppercase)
            return try {
                notes.add("# $name\n\n```table\n$words\n```")
                Outcome.Succeeded("Saved as the note “$name”. The table in it stays up to date by itself.")
            } catch (failure: PartFailure) {
                Outcome.Failed(failure.message.orEmpty())
            }
        }
        askedFor.find(text)?.let { found ->
            val words = found.groupValues.drop(1).first { it.isNotBlank() }
            val table = notes.map().table(words, notes.now()) ?: return null
            last = words
            return told(table, "Say “save that table” to keep it, and it stays up to date.")
        }
        open.find(text)?.let { found ->
            val name = found.groupValues.drop(1).first { it.isNotBlank() }
            val map = notes.map()
            val kept = map.notes.lastOrNull { tableWords(it.text) != null && shelfKey(nameOf(it)) == shelfKey(name) } ?: return null
            return map.table(tableWords(kept.text)!!, notes.now(), sure = true)?.let { told(it, null) }
        }
        return null
    }

    private fun told(table: LiveTable, more: String?): Outcome {
        if (table.rows.isEmpty()) return Outcome.Answered("Nothing in your notes fits that table.")
        val rest = table.rows.size - SHOWN
        return Outcome.Answered(listOfNotNull(table.markdown(SHOWN), "There are $rest more rows.".takeIf { rest > 0 }, more).joinToString("\n\n"))
    }

    private companion object {
        const val SHOWN = 20
    }
}

private val inFence = Regex("(?m)^\\s*```\\s*(?:table|dataview)\\s*\\n([\\s\\S]*?)\\n\\s*```")

/** What a saved table in [text] asks for. */
internal fun tableWords(text: String): String? = inFence.find(text)?.groupValues?.get(1)?.trim()?.ifEmpty { null }
