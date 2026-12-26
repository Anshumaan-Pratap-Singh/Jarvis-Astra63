package dev.jarvis.astra63.core.notes

import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Outcome
import dev.jarvis.astra63.core.PartFailure
import dev.jarvis.astra63.core.memory.closing
import dev.jarvis.astra63.core.memory.opening
import dev.jarvis.astra63.core.memory.terms
import dev.jarvis.astra63.core.memory.tidy
import java.time.LocalDate
import java.time.ZonedDateTime

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

private const val LIST = "(?:to-?\\s?dos?(?:[ -]lists?)?|tasks?(?: list)?|list of (?:tasks|to-?\\s?dos))"
private const val MY = "(?:(?:my|the|a|an|our) )?"
private const val PROJECT = "(?: (?:for|on|to|in|under) $MY(?:project (.+?)|(.+?) project))"

private val addTo = pattern("^(?:add|put|write|stick) ([\\s\\S]+?) (?:to|on|onto|in|into) (?:my|the|our) $LIST(?:$PROJECT| for project (.+?))?$")
private val addTask = pattern("^(?:(?:add|make|create|start|set|give me|new|i have) )?(?:me )?(?:a |an |another )?(?:new )?(?:task|to-?\\s?do)(?: item)?$PROJECT?(?:\\s*[:,–—-]\\s*| (?:to|called|that says|saying) (?!my\\b))([\\s\\S]+)$")
private val showDue = pattern("^(?:(?:show|list|read|tell|give)(?: me)?|what(?:'s| is| are)?|which|do i have|have i got)(?: (?:all|any|open|still|of|my|the|our|on|in|for))* $LIST(?: (?:are|is|do i have|have i got|i have))?(?: (?:(?:still )?(?:open|left|to do|outstanding)|(?:(?:that are |that's |is |are )?(?:due|for|on|by) )?(.+?)))?$")
private val haveToDo = pattern("^(?:what (?:do|have) i (?:still )?(?:have |need |got )?(?:got )?to do|what (?:tasks|to-?\\s?dos) (?:do i have|are there|have i got)|what(?:'s| is) due|what(?:'s| is) on)(?: (?:for|on|by|due))?(?: (today|tomorrow|tonight|this week|next week|this month|(?:on |next |this )?(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday)))$|^what(?:'s| is) due$")
private val overdue = pattern("^(?:(?:what(?:'s| is| are)?|which|show(?: me)?|list|do i have|is|are)(?: (?:any|my|the|of|there|all|anything))* )(?:$LIST )?(?:is |are |that are |anything )?(?:overdue|late)(?: $LIST)?$")
private val tickOff = pattern("^(?:tick|check|cross)(?: off)? (?!in\\b|out\\b|for\\b|if\\b|whether\\b)(?:the |my )?(?:(?:task|to-?\\s?do) )?(.+?)(?: off)?(?: (?:on|from|in) my $LIST)?$")
private val mark = pattern("^(?:mark|set|move) (?:the |my )?(?:(?:task|to-?\\s?do) )?(.+?)(?: task)? (?:as|to|into|is|are) (?:to )?(done|finished|complete|completed|ticked|doing|in progress|started|to-?\\s?do|not done|undone|open)$")
private val finished = pattern("^(?:i(?:'ve| have)? (?:finished|done|completed)|i(?:'m| am) done with) (?:the |my )?(?:task|to-?\\s?do)(?: (?:to|about|of|called))? (.+)$")
private val began = pattern("^(?:i(?:'ve| have| am|'m)? )?(?:start(?:ed)?|begin|began|begun|working on) (?:the |my )?(?:task|to-?\\s?do)(?: (?:to|about|of|called))? (.+)$")
private val remove = pattern("^(?:delete|remove|drop|take) (?:(?:the |my )?(?:task|to-?\\s?do)(?: (?:to|about|called))? (.+)|(.+?) (?:off|from) my $LIST)$")
private val moveDue = pattern("^(?:move|push|postpone|reschedule|change|put off) (?:the |my )?(?:task|to-?\\s?do)(?: (?:to|about|called))? (.+?) (?:to|until|till|for|by) (.+)$")

private val projects = pattern("^(?:(?:what are|show(?: me)?|list|read|open) (?:all )?(?:of )?my (?:current )?projects(?: i'm (?:currently )?(?:pursuing|working on))?|(?:what|which|how many) projects (?:do i have|am i (?:currently )?(?:working on|pursuing|doing))|how are (?:all )?my projects(?: (?:going|doing|coming along))?)$")
private val stuck = pattern("^(?:what(?:'s| is| am i)|which (?:of my )?projects? (?:is|are)|is anything|am i|are any (?:of my )?projects|what projects are) (?:stuck(?: (?:on|with))?|stalled|blocked|not moving)(?: in my projects)?$")
private val goal = pattern("^(?:set )?(?:the |my )?(goal|aim|next step|deadline|due date) (?:of|for|on|in) $MY(?:project (.+?)|(.+?) project|(.+?)) (?:is|to|should be|as|:) ?(?:to )?(.+)$")
private val how = pattern("^(?:how (?:is|'s)|how's|how far (?:is|am i with)|how am i doing (?:with|on)|what(?:'s| is) (?:the )?(?:next step|progress|status|deadline|goal) (?:of|for|on|in|with)|where am i with) $MY(?:project (.+?)|(.+?) project|(.+?))(?: (?:going|doing|coming along|getting on|along|so far))?$")
private val birthdays = pattern("^(?:(?:whose|who's|which|what|when(?: are| is|'s)?|show(?: me)?|list|read|are there|do i have)(?: (?:all|any|the|my|people's|everyone's|is|are|next|upcoming|coming|soon))* birthdays?(?: (?:is|are|comes?|coming|next|up|soon|do i know|i know|this month|next month|this week))*|(?:who has|who's got|does anyone have) (?:a|the next|their) birthday(?: (?:next|soon|coming up|this week|this month|next month))*)$")

/** Tasks, projects and birthdays: what the owner asks in the chat, and what they change in the lists. */
class TaskDesk internal constructor(private val notes: LinkedNotes) : Desk {
    private fun now(): ZonedDateTime = notes.now()
    private fun today(): LocalDate = now().toLocalDate()

    /** Puts it at the end of the owner's list, or of that of a project. Returns the task as it was kept. */
    suspend fun add(words: String, project: String? = null): Task {
        val line = taskLine(words, now())
        val map = notes.map()
        val shelf = project?.let { id -> map.shelves.find { it.id == id } }
        val name = if (shelf == null) TO_DO else "${shelf.name}: to do"
        val list = map.notes.lastOrNull { it.title == name && !it.fact && it.file == null && (shelf == null || it in map.on(shelf)) }
        val id = if (list == null) notes.add(line, name).also { if (shelf != null) notes.putOn(it, shelf.id) }
        else list.id.also { id -> notes.change(id) { text -> text.trimEnd().removeSuffix("- [ ]").trimEnd().let { if (it.isEmpty()) line else "$it\n$line" } } }
        return tasksIn(notes.map().notes.single { it.id == id }).last()
    }

    /** False when the note has changed so much that the task isn't there any more. */
    suspend fun set(task: Task, state: TaskState): Boolean = notes.change(task.note.id) { withState(it, task, state, today()) }
    suspend fun due(task: Task, due: Due?, repeat: Repeat? = task.repeat): Boolean = notes.change(task.note.id) { withDue(it, task, due, repeat) }
    suspend fun word(task: Task, words: String): Boolean = notes.change(task.note.id) { withWords(it, task, words) }

    /** Changes all of it at once. @param repeat As the owner says it, such as "every week". */
    suspend fun change(task: Task, words: String, due: Due?, repeat: String): Boolean {
        val often = if (repeat.isBlank()) null else repeatFrom(repeat) ?: repeatFrom("every $repeat") ?: throw PartFailure("I didn’t understand how often “${repeat.trim()}” is. Try “every week” or “every 2 days”.")
        val day = due ?: often?.let { Due(it.on.let { on -> if (on.isEmpty()) today() else (0L..6).map(today()::plusDays).first { day -> day.dayOfWeek in on } }) }
        return notes.change(task.note.id) { text ->
            withDue(text, task, day, often)?.let { withWords(it, task.copy(due = day, repeat = often), words) }
        }
    }

    /** The day and time that [words] say, such as "Friday at 5", or null. */
    fun understood(words: String): Due? = dueFrom(words, now())

    override suspend fun command(ownerText: String): Outcome? {
        val said = opening.replace(ownerText.replace('’', '\'').trim(), "").trimEnd('.', '!', '?', ' ')
        val text = closing.replace(tidy(said), "").trim(' ', ',')
        fun List<String>.first() = drop(1).firstOrNull { it.isNotBlank() }?.trim()

        addTo.find(said)?.let { found -> return added(found.groupValues[1], found.groupValues.drop(1).first()) }
        addTask.find(said)?.let { found -> return added(found.groupValues[3], found.groupValues.take(3).first()) }
        if (overdue.matches(text)) return notes.map().tasks().overdue(today()).let { late -> Outcome.Answered(if (late.isEmpty()) "Nothing is overdue." else "${if (late.size == 1) "One task is" else "${late.size} tasks are"} overdue.\n\n${told(late)}") }
        haveToDo.find(text)?.let { return due(it.groupValues[1].ifEmpty { "today" }) }
        showDue.find(text)?.let { found ->
            val whenever = found.groupValues[1]
            if (whenever.isEmpty()) return open()
            if (days(whenever) != null) return due(whenever)
            return project(whenever.removePrefix("my ").removePrefix("the ").removeSuffix(" project").removePrefix("project "))?.let { of(it) }
        }
        mark.find(text)?.let { found ->
            val state = when (found.groupValues[2].lowercase().first()) {
                'f', 'c' -> TaskState.DONE
                'd' -> if (found.groupValues[2].equals("doing", true)) TaskState.DOING else TaskState.DONE
                'i', 's' -> TaskState.DOING
                't' -> if (found.groupValues[2].equals("ticked", true)) TaskState.DONE else TaskState.TO_DO
                else -> TaskState.TO_DO
            }
            return moved(found.groupValues[1], state, sure = false)
        }
        finished.find(text)?.let { return moved(it.groupValues[1], TaskState.DONE, sure = true) }
        began.find(text)?.let { return moved(it.groupValues[1], TaskState.DOING, sure = true) }
        tickOff.find(text)?.let { return moved(it.groupValues[1], TaskState.DONE, sure = text.contains("task", true) || text.startsWith("tick", true)) }
        remove.find(text)?.let { found ->
            val task = named(found.groupValues.first()!!) { true } ?: return none(found.groupValues.first()!!)
            return if (word(task, "")) Outcome.Succeeded("I took “${task.words}” off your list.") else gone()
        }
        moveDue.find(text)?.let { found ->
            val task = named(found.groupValues[1]) { !it.done } ?: return none(found.groupValues[1])
            val due = understood(found.groupValues[2]) ?: return Outcome.NeedsClarification("I didn’t understand “${found.groupValues[2]}” as a day. Say, for example, “move the task ${task.words} to Friday”.")
            return if (due(task, due)) Outcome.Succeeded("“${task.words}” is now due ${due.said(today())}.") else gone()
        }
        if (projects.matches(text)) return allProjects()
        if (stuck.matches(text)) return stuckOnes()
        if (birthdays.matches(text)) return birthdays(text)
        goal.find(said)?.let { found -> planned(found)?.let { return it } }
        how.find(text)?.let { found -> project(found.groupValues.first()!!)?.let { return of(it) } }
        return null
    }

    private suspend fun added(words: String, into: String?): Outcome {
        val project = into?.let { project(it) ?: return Outcome.Answered("I couldn’t find a project called “$it”.") }
        val task = add(words.trim(), project?.shelf?.id)
        val ring = task.due?.let { due -> if (due.rings() > now().toLocalDateTime()) " I’ll remind you${if (due.time == null) " at 9 that morning" else ""}." else "" }
        return Outcome.Succeeded("Added to ${if (project == null) "your tasks" else project.shelf.name}: “${task.words}”" + (task.repeat?.let { ", $it" } ?: "") + (task.due?.let { ", due ${it.said(today())}" } ?: "") + "." + ring.orEmpty())
    }

    private suspend fun moved(words: String, state: TaskState, sure: Boolean): Outcome? {
        val task = named(words) { it.state != state } ?: return if (!sure) null else if (named(words) { true } != null) Outcome.Answered("That one is already ${state.words.lowercase()}.") else none(words)
        if (!set(task, state)) return gone()
        val again = if (state == TaskState.DONE && task.repeat != null) notes.map().tasks().firstOrNull { !it.done && it.words == task.words && it.note.id == task.note.id }?.due else null
        return Outcome.Succeeded(
            when (state) {
                TaskState.DONE -> "Done: “${task.words}”." + (again?.let { " It comes again ${it.said(today()).let { day -> if (day[0].isUpperCase() || day[0].isDigit()) "on $day" else day }}." } ?: "")
                TaskState.DOING -> "You’re on “${task.words}” now."
                TaskState.TO_DO -> "“${task.words}” is open again."
            },
        )
    }

    /** The task that shares the most words with what the owner calls it. */
    private suspend fun named(words: String, fits: (Task) -> Boolean): Task? {
        val asked = terms(words).toSet().ifEmpty { return null }
        return notes.map().tasks().filter(fits).map { task -> task to terms(task.words).toSet().let { own -> asked.count { it in own }.toDouble() / asked.size to -own.size } }
            .filter { it.second.first > 0.6 }.maxWithOrNull(compareBy({ it.second.first }, { it.second.second }, { !it.first.done }))?.first
    }

    private fun none(words: String) = Outcome.Answered("I couldn’t find a task about “$words”.")
    private fun gone() = Outcome.Failed("That note has just changed. Please try again.")

    private suspend fun project(name: String): Project? = notes.map().let { map -> map.projects().let { all -> all.map { it.shelf }.called(name)?.let { shelf -> all.find { it.shelf.id == shelf.id } } } }

    private fun told(tasks: List<Task>, most: Int = SHOWN): String = tasks.take(most).joinToString("\n") { task ->
        "- ${task.words}" + (if (task.state == TaskState.DOING) " (doing)" else "") + (task.due?.let { ", ${if (it.day < today()) "was due" else "due"} ${it.said(today())}" } ?: "")
    } + if (tasks.size > most) "\n\nThere are ${tasks.size - most} more under Tasks." else ""

    private suspend fun open(): Outcome {
        val open = notes.map().tasks().filter { !it.done }
        return Outcome.Answered(if (open.isEmpty()) "You have no open tasks. Say, for example, “add a task to call the dentist on Monday”." else "You have ${if (open.size == 1) "one open task" else "${open.size} open tasks"}.\n\n${told(open)}")
    }

    private fun days(whenever: String): ClosedRange<LocalDate>? {
        val today = today()
        val words = whenever.lowercase().removePrefix("on ").removePrefix("by ").removePrefix("for ")
        return when (words) {
            "today", "tonight" -> today..today
            "this week" -> today..next(java.time.DayOfWeek.SUNDAY, today)
            "next week" -> next(java.time.DayOfWeek.SUNDAY, today).let { it.plusDays(1)..it.plusDays(7) }
            "this month" -> today..today.withDayOfMonth(today.lengthOfMonth())
            else -> understood(words)?.day?.let { it..it }
        }
    }

    private suspend fun due(whenever: String): Outcome {
        val days = days(whenever) ?: return open()
        val all = notes.map().tasks()
        val due = all.dueIn(days)
        // What is late has to be done now as well.
        val late = if (today() in days) all.overdue(today()) else emptyList()
        if (due.isEmpty() && late.isEmpty()) return Outcome.Answered("Nothing is due ${if (whenever[0].isUpperCase()) "on $whenever" else whenever}." + all.count { !it.done && it.due == null }.let { if (it == 0) "" else if (it == 1) " One open task has no day." else " $it open tasks have no day." })
        return Outcome.Answered(listOfNotNull(due.takeIf { it.isNotEmpty() }?.let(::told), late.takeIf { it.isNotEmpty() }?.let { "Overdue:\n\n${told(it)}" }).joinToString("\n\n"))
    }

    private fun Project.told(map: NoteMap): String = listOfNotNull(
        progress?.let { "$done of ${tasks.size} tasks done" }, next?.let { "next: $it" }, shelf.dueDay()?.let { "due ${Due(it).said(today())}" }, stuck(map, today())?.let { "stuck, because $it" },
    ).joinToString("; ").ifEmpty { "nothing planned yet" }

    private suspend fun allProjects(): Outcome {
        val map = notes.map()
        val all = map.projects()
        if (all.isEmpty()) return Outcome.Answered("You have no projects yet. Say, for example, “make a project called Garden”.")
        return Outcome.Answered("You have ${if (all.size == 1) "one project" else "${all.size} projects"}.\n\n" + all.joinToString("\n") { "- **${it.shelf.name}**: ${it.told(map)}" })
    }

    private suspend fun stuckOnes(): Outcome {
        val map = notes.map()
        val all = map.projects().mapNotNull { project -> project.stuck(map, today())?.let { project to it } }
        if (all.isEmpty()) return Outcome.Answered(if (map.projects().isEmpty()) "You have no projects yet." else "None of your projects is stuck.")
        return Outcome.Answered(all.joinToString("\n") { (project, why) -> "- **${project.shelf.name}** is stuck, because $why." })
    }

    private suspend fun of(project: Project): Outcome {
        val lines = listOfNotNull(
            project.shelf.goal?.let { "**Goal:** $it" }, project.next?.let { "**Next step:** $it" }, project.shelf.dueDay()?.let { "**Deadline:** ${Due(it).said(today())}" },
            project.progress?.let { "**Progress:** ${project.done} of ${project.tasks.size} tasks done" }, project.stuck(notes.map(), today())?.let { "It is stuck, because $it." },
        )
        if (lines.isEmpty()) return Outcome.Answered("${project.shelf.name} has nothing planned yet. Say, for example, “the next step for ${project.shelf.name} is to ring the builder”.")
        return Outcome.Answered("${project.shelf.name}\n\n${lines.joinToString("\n\n")}" + project.open.let { if (it.isEmpty()) "" else "\n\n${told(it)}" })
    }

    private suspend fun planned(found: MatchResult): Outcome? {
        val what = found.groupValues[1].lowercase()
        val project = project(found.groupValues.subList(2, 5).firstOrNull { it.isNotBlank() } ?: return null) ?: return null
        val words = found.groupValues[5].trim()
        val shelf = project.shelf
        when (what) {
            "goal", "aim" -> notes.plan(shelf.id, written(words), shelf.nextStep, shelf.due)
            "next step" -> notes.plan(shelf.id, shelf.goal, written(words), shelf.due)
            else -> {
                val due = understood(words) ?: return Outcome.NeedsClarification("I didn’t understand “$words” as a day. Say, for example, “the deadline of ${shelf.name} is 1 March”.")
                notes.plan(shelf.id, shelf.goal, shelf.nextStep, due.day.toString())
                return Outcome.Succeeded("${shelf.name} is due ${Due(due.day).said(today())}. I’ll remind you a week before and on the day.")
            }
        }
        return Outcome.Succeeded("The ${if (what == "aim") "goal" else what} of ${shelf.name} is now “${written(words)}”.")
    }

    private suspend fun birthdays(asked: String): Outcome {
        val all = notes.map().birthdays(today())
        if (all.isEmpty()) return Outcome.Answered("I don’t know any birthdays yet. Tell me, for example, “remember that Anna’s birthday is on 3 May”, and I’ll remind you a week before and on the day.")
        val within = when {
            "this week" in asked.lowercase() -> all.filter { it.next(today()) <= next(java.time.DayOfWeek.SUNDAY, today()) }
            "this month" in asked.lowercase() -> all.filter { it.next(today()).let { day -> day.month == today().month && day.year == today().year } }
            "next month" in asked.lowercase() -> all.filter { it.next(today()).let { day -> day.month == today().plusMonths(1).month } }
            else -> all
        }
        if (within.isEmpty()) return Outcome.Answered("None that I know of. The next one: ${all[0].said(today())}.")
        return Outcome.Answered(if (within.size == 1) "${within[0].said(today())}." else within.take(SHOWN).joinToString("\n") { "- ${it.said(today())}" })
    }

    private companion object {
        const val SHOWN = 8
    }
}

/** What the list is called that new tasks go to. */
const val TO_DO = "To do"
