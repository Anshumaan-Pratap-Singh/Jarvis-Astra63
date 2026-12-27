package dev.jarvis.astra63.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.notes.DayKept
import dev.jarvis.astra63.core.notes.Due
import dev.jarvis.astra63.core.notes.Project
import dev.jarvis.astra63.core.notes.TO_DO
import dev.jarvis.astra63.core.notes.Task
import dev.jarvis.astra63.core.notes.TaskState
import dev.jarvis.astra63.core.notes.birthdays
import dev.jarvis.astra63.core.notes.dayNote
import dev.jarvis.astra63.core.notes.dayTitle
import dev.jarvis.astra63.core.notes.dueDay
import dev.jarvis.astra63.core.notes.month
import dev.jarvis.astra63.core.notes.projects
import dev.jarvis.astra63.core.notes.said
import dev.jarvis.astra63.core.notes.tasks
import dev.jarvis.astra63.look.Bead
import dev.jarvis.astra63.look.Choice
import dev.jarvis.astra63.look.ChoicePlate
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.ProgressPlate
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.WritingPlate
import dev.jarvis.astra63.look.plate
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** What the owner can do with their tasks and projects. */
internal class TaskCalls(
    /** @param project The id of the project that it belongs to, or null. */
    val add: (words: String, project: String?) -> Unit = { _, _ -> },
    val set: (Task, TaskState) -> Unit = { _, _ -> },
    /** @param due In the owner's words, such as "Friday at 5". Blank takes the day away. */
    val change: (Task, words: String, due: String, repeat: String) -> Unit = { _, _, _, _ -> },
    val remove: (Task) -> Unit = {},
    val plan: (Shelf, goal: String, next: String, due: String) -> Unit = { _, _, _, _ -> },
    /** What Jarvis takes such words for, or null. */
    val understood: (String) -> Due? = { null },
)

internal enum class TaskView(val words: String) { List("List"), Board("Board"), Calendar("Calendar") }

/** What has risen for the tasks, the calendar and the projects. */
internal sealed interface TaskSheet : MemorySheet {
    data class All(val view: TaskView = TaskView.List) : TaskSheet

    /** @property from What it was opened from. */
    data class One(val task: Task, val from: MemorySheet) : TaskSheet
    data class Day(val day: LocalDate) : TaskSheet
    data object Projects : TaskSheet
    data class Planning(val id: String) : TaskSheet
}

internal fun TaskSheet.title() = when (this) {
    is TaskSheet.All -> "Tasks"
    is TaskSheet.One -> "Task"
    is TaskSheet.Day -> dayTitle(day)
    TaskSheet.Projects -> "Projects"
    is TaskSheet.Planning -> "Plan"
}

private const val MOST_SHOWN = 60
private val KEYS = KeyboardOptions(KeyboardCapitalization.Sentences)

/** @param begin Begins the note of a day. */
@Composable
internal fun TaskSheets(sheet: TaskSheet, state: MemoryState, calls: TaskCalls, go: (MemorySheet?) -> Unit, begin: (LocalDate) -> Unit, today: LocalDate = LocalDate.now(), open: (String) -> Unit) {
    val map = state.map ?: return
    val all = remember(map) { map.tasks() }
    when (sheet) {
        is TaskSheet.All -> {
            Choice(TaskView.entries, sheet.view, { it.words }, { go(TaskSheet.All(it)) })
            if (sheet.view != TaskView.Calendar) NewTask(calls, null)
            when (sheet.view) {
                TaskView.List -> TaskList(all, calls, today) { go(TaskSheet.One(it, sheet)) }
                TaskView.Board -> Board(all, calls, today) { go(TaskSheet.One(it, sheet)) }
                TaskView.Calendar -> Calendar(map, today) { go(TaskSheet.Day(it)) }
            }
        }
        // It may have been changed since, and is then found by where it stands.
        is TaskSheet.One -> OneTask(all.find { it.note.id == sheet.task.note.id && it.line == sheet.task.line } ?: sheet.task, sheet.from, calls, today, go, open)
        is TaskSheet.Day -> Day(sheet.day, map, calls, today, go, begin, open)
        TaskSheet.Projects -> Projects(map, today, go)
        is TaskSheet.Planning -> map.projects().find { it.shelf.id == sheet.id }?.let { Planning(it.shelf, calls, today, go) }
    }
}

/** One line to add a task with, as the owner would say it. */
@Composable
internal fun NewTask(calls: TaskCalls, project: String?) {
    var words by remember(project) { mutableStateOf("") }
    WritingPlate(words, { words = it }, "New task", Modifier.fillMaxWidth(), "Call the dentist on Monday at 5", keyboard = KEYS)
    if (words.isNotBlank()) Plate("Add the task", { calls.add(words, project); words = "" }, Modifier.fillMaxWidth(), Stuff.Live)
}

@Composable
private fun TaskList(all: List<Task>, calls: TaskCalls, today: LocalDate, open: (Task) -> Unit) {
    val left = all.filter { !it.done }
    val done = all.filter { it.done }.asReversed()
    var showDone by remember { mutableStateOf(false) }
    if (all.isEmpty()) ReadingPlate { Quiet("Every tick box in your notes appears here. You can also say “add a task to…”.") }
    else if (left.isEmpty()) ReadingPlate { Quiet("Everything is done.") }
    val week = today.plusDays(7)
    Tasks("Overdue", left.filter { it.due != null && it.due!!.day < today }, calls, today, open)
    Tasks("Today", left.filter { it.due?.day == today }, calls, today, open)
    Tasks("In the next seven days", left.filter { it.due != null && it.due!!.day > today && it.due!!.day <= week }, calls, today, open)
    Tasks("Later", left.filter { it.due != null && it.due!!.day > week }, calls, today, open)
    Tasks("Without a day", left.filter { it.due == null }, calls, today, open)
    if (done.isNotEmpty()) {
        if (showDone) Tasks("Done", done, calls, today, open)
        Plate(if (showDone) "Hide what is done" else "Show ${counted(done.size, "that is done", "that are done")}", { showDone = !showDone }, Modifier.fillMaxWidth())
    }
}

@Composable
internal fun Tasks(name: String?, tasks: List<Task>, calls: TaskCalls, today: LocalDate, open: (Task) -> Unit) {
    if (tasks.isEmpty()) return
    var most by remember(name) { mutableStateOf(MOST_SHOWN) }
    ReadingPlate {
        if (name != null) Heading(name, style = MaterialTheme.typography.titleMedium)
        for (task in tasks.take(most)) OneLine(task, calls, today) { open(task) }
    }
    if (tasks.size > most) Plate("Show more", { most += MOST_SHOWN }, Modifier.fillMaxWidth())
}

/** The bead ticks it, and the words open it. */
@Composable
private fun OneLine(task: Task, calls: TaskCalls, today: LocalDate, open: () -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    val full = animateFloatAsState(when (task.state) { TaskState.DONE -> 1f; TaskState.DOING -> 0.5f; else -> 0f }, if (Look.still) snap() else Look.roll(), label = "full")
    Box(
        Modifier.size(48.dp).toggleable(task.done, remember { MutableInteractionSource() }, null, role = Role.Checkbox) { calls.set(task, if (task.done) TaskState.TO_DO else TaskState.DONE) }
            .semantics { contentDescription = task.words },
        Alignment.Center,
    ) { Bead({ full.value }, 26.dp) }
    Column(Modifier.weight(1f).clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Change", role = Role.Button, onClick = open).heightIn(min = 48.dp).padding(vertical = 6.dp), Arrangement.Center) {
        Text(task.words, color = if (task.done) Look.quiet else Look.line, textDecoration = if (task.done) TextDecoration.LineThrough else null, style = MaterialTheme.typography.bodyLarge)
        about(task, today)?.let { Quiet(it, style = MaterialTheme.typography.bodySmall) }
    }
}

private fun about(task: Task, today: LocalDate): String? = listOfNotNull(
    "Doing".takeIf { task.state == TaskState.DOING },
    task.due?.let { "${if (it.day < today && !task.done) "Was due" else "Due"} ${it.said(today)}" }, task.repeat?.toString(),
    task.note.title?.takeIf { it != TO_DO } ?: task.note.shown(30).takeIf { it.isNotBlank() && task.note.title == null && it != task.words },
).joinToString(", ").ifEmpty { null }?.replaceFirstChar(Char::uppercase)

/** The same tasks in three columns. Holding a card lifts it, and it can be put in another column. */
@Composable
private fun Board(all: List<Task>, calls: TaskCalls, today: LocalDate, open: (Task) -> Unit) {
    val places = remember { mutableStateMapOf<TaskState, Rect>() }
    var held by remember { mutableStateOf<String?>(null) }
    var moved by remember { mutableStateOf(Offset.Zero) }
    var over by remember { mutableStateOf<TaskState?>(null) }
    // With large letters three columns are too narrow for words.
    val beside = LocalDensity.current.fontScale <= 1.3f
    val column: @Composable (TaskState, Modifier) -> Unit = { state, place ->
        val here = all.filter { it.state == state }.let { if (state == TaskState.DONE) it.asReversed() else it }
        Column(
            place.zIndex(if (here.any { it.key + it.line == held }) 1f else 0f).onGloballyPositioned { places[state] = it.boundsInRoot() }
                .background(Look.line.copy(alpha = if (over == state && held != null) 0.14f else 0.05f), RoundedCornerShape(Look.round)).heightIn(min = 160.dp).padding(6.dp),
            Arrangement.spacedBy(6.dp),
        ) {
            Text("${state.words} ${here.size}", Modifier.padding(6.dp), Look.quiet, style = MaterialTheme.typography.titleSmall)
            for (task in here.take(MOST_SHOWN)) {
                val id = task.key + task.line
                val lifted = held == id
                Card(task, today, Modifier.zIndex(if (lifted) 1f else 0f).graphicsLayer { if (lifted) { translationX = moved.x; translationY = moved.y; rotationZ = 2f; scaleX = 1.04f; scaleY = 1.04f } }, calls, { open(task) }, { held = id; moved = Offset.Zero; over = state }, { by, at ->
                    moved += by
                    over = places.entries.firstOrNull { at in it.value }?.key ?: over
                }) {
                    held = null
                    over?.let { if (it != state) calls.set(task, it) }
                    over = null
                }
            }
        }
    }
    ReadingPlate { Quiet(if (all.isEmpty()) "Your tasks appear here as cards." else "Hold a card to move it, or tap it to change it.") }
    if (beside) Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) { for (state in TaskState.entries) column(state, Modifier.weight(1f)) }
    else for (state in TaskState.entries) column(state, Modifier.fillMaxWidth())
}

@Composable
private fun Card(task: Task, today: LocalDate, modifier: Modifier, calls: TaskCalls, open: () -> Unit, lift: () -> Unit, drag: (Offset, Offset) -> Unit, drop: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    var place by remember { mutableStateOf(Rect.Zero) }
    val lifted by rememberUpdatedState(lift)
    val dragged by rememberUpdatedState(drag)
    val dropped by rememberUpdatedState(drop)
    Column(
        modifier.fillMaxWidth().onGloballyPositioned { place = it.boundsInRoot() }.plate(Stuff.Soft, touch)
            .pointerInput(Unit) {
                // The card moves with the finger, so where the finger is follows from where it began.
                var at = Offset.Zero
                detectDragGesturesAfterLongPress({ start -> at = place.topLeft + start; lifted() }, { dropped() }, { dropped() }) { change, by ->
                    change.consume()
                    at += by
                    dragged(by, at)
                }
            }
            .clickable(touch, null, onClickLabel = "Change", role = Role.Button, onClick = open)
            .semantics { customActions = TaskState.entries.filter { it != task.state }.map { to -> CustomAccessibilityAction("Move to ${to.words}") { calls.set(task, to); true } } }
            .heightIn(min = 48.dp).padding(10.dp),
        Arrangement.Center,
    ) {
        Text(task.words, color = if (task.done) Look.quiet else Look.line, maxLines = 5, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        task.due?.let { Quiet(it.said(today).replaceFirstChar(Char::uppercase), style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun OneTask(task: Task, from: MemorySheet, calls: TaskCalls, today: LocalDate, go: (MemorySheet?) -> Unit, open: (String) -> Unit) {
    var words by remember(task.key) { mutableStateOf(task.words) }
    val said = remember(task.key) { task.due?.said(today).orEmpty() }
    var due by remember(task.key) { mutableStateOf(said) }
    var repeat by remember(task.key) { mutableStateOf(task.repeat?.toString().orEmpty()) }
    Choice(TaskState.entries, task.state, { it.words }, { if (it != task.state) calls.set(task, it) })
    WritingPlate(words, { words = it }, "Task", Modifier.fillMaxWidth(), keyboard = KEYS)
    WritingPlate(due, { due = it }, "When it is due", Modifier.fillMaxWidth(), "Friday at 5", singleLine = true)
    val understood = if (due.isBlank() || due == said) task.due.takeIf { due.isNotBlank() } else calls.understood(due)
    if (due.isNotBlank() && due != said) Quiet(understood?.let { "That is ${it.said(today)}." } ?: "Saraswati doesn’t understand that as a day yet.", Modifier.padding(horizontal = Look.inset))
    WritingPlate(repeat, { repeat = it }, "How often it repeats", Modifier.fillMaxWidth(), "Every week", singleLine = true)
    if (task.due != null && task.due!!.time == null) ReadingPlate { Quiet("Saraswati reminds you at 9 in the morning. Add a time, such as “Friday at 5”, for another.") }
    Plates {
        Plate("Remove", { calls.remove(task); go(from) }, tall = 64.dp)
        Plate("Open its note", { open(task.note.id) }, tall = 64.dp)
        Plate("Save", { calls.change(task, words, if (due == said) KEEP else due, repeat); go(from) }, stuff = Stuff.Live, enabled = words.isNotBlank() && (due.isBlank() || understood != null), tall = 64.dp)
    }
}

/** Stands for the day that a task already has. */
internal const val KEEP = "\u0000"

private val monthName = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)

/** A month with a dot for what each day holds. */
@Composable
private fun Calendar(map: NoteMap, today: LocalDate, choose: (LocalDate) -> Unit) {
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    val kept = remember(map, month) { map.month(month, ZoneId.systemDefault()) }
    Plates {
        Plate("Before", { month = month.minusMonths(1) }, says = "The month before")
        Plate(month.format(monthName), { month = YearMonth.from(today) }, share = 1.6f, says = "${month.format(monthName)}. Go to this month")
        Plate("Next", { month = month.plusMonths(1) }, says = "The next month")
    }
    Column(Modifier.fillMaxWidth()) {
        Row { for (day in DayOfWeek.entries) Text(day.getDisplayName(TextStyle.NARROW, Locale.UK), Modifier.weight(1f), Look.quiet, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall) }
        val first = month.atDay(1).let { it.minusDays((it.dayOfWeek.value - 1).toLong()) }
        for (week in 0 until 6) {
            val from = first.plusWeeks(week.toLong())
            if (from > month.atEndOfMonth()) break
            Row(Modifier.fillMaxWidth()) {
                for (n in 0L until 7L) {
                    val day = from.plusDays(n)
                    if (YearMonth.from(day) != month) Box(Modifier.weight(1f)) else DayCell(day, kept[day], day == today, Modifier.weight(1f)) { choose(day) }
                }
            }
        }
    }
    ReadingPlate {
        Quiet("Tap a day to see what it holds, or to write its note.")
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Mark(Look.palette.second); Quiet("Note", style = MaterialTheme.typography.bodySmall)
            Mark(Look.palette.main); Quiet("Task", style = MaterialTheme.typography.bodySmall)
            Mark(Look.line); Quiet("Birthday or deadline", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Mark(colour: Color) = Box(Modifier.size(6.dp).background(colour, CircleShape))

@Composable
private fun DayCell(day: LocalDate, kept: DayKept?, isToday: Boolean, modifier: Modifier, choose: () -> Unit) {
    val says = listOfNotNull(
        dayTitle(day), "today".takeIf { isToday }, kept?.let { it.notes.size + if (it.own == null) 0 else 1 }?.takeIf { it > 0 }?.let { counted(it, "note", "notes") },
        kept?.tasks?.size?.takeIf { it > 0 }?.let { counted(it, "task", "tasks") }, kept?.birthdays?.joinToString { "birthday of ${it.who}" }?.ifEmpty { null }, kept?.deadlines?.joinToString { "deadline of ${it.name}" }?.ifEmpty { null },
    ).joinToString(", ")
    Column(
        modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Open", role = Role.Button, onClick = choose).semantics(mergeDescendants = true) { contentDescription = says }.heightIn(min = 52.dp),
        Arrangement.Center, Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(32.dp).then(if (isToday) Modifier.background(Look.line.copy(alpha = 0.16f), CircleShape) else Modifier), Alignment.Center) {
            Text("${day.dayOfMonth}", color = Look.line, fontWeight = if (isToday) FontWeight.SemiBold else null, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
        }
        Row(Modifier.heightIn(min = 8.dp).padding(top = 2.dp), Arrangement.spacedBy(3.dp)) {
            if (kept != null) {
                if (kept.own != null || kept.notes.isNotEmpty()) Mark(Look.palette.second)
                if (kept.tasks.any { !it.done }) Mark(Look.palette.main)
                if (kept.birthdays.isNotEmpty() || kept.deadlines.isNotEmpty()) Mark(Look.line)
            }
        }
    }
}

@Composable
private fun Day(day: LocalDate, map: NoteMap, calls: TaskCalls, today: LocalDate, go: (MemorySheet?) -> Unit, begin: (LocalDate) -> Unit, open: (String) -> Unit) {
    val kept = remember(map, day) { map.month(YearMonth.from(day), ZoneId.systemDefault())[day] ?: DayKept(day) }
    val own = kept.own ?: map.dayNote(day)
    if (own != null) Plate("Open the note of this day", { open(own.id) }, Modifier.fillMaxWidth(), Stuff.Live, tall = 64.dp)
    else Plate("Write the note of this day", { begin(day) }, Modifier.fillMaxWidth(), Stuff.Live, tall = 64.dp)
    for (birthday in kept.birthdays) ChoicePlate("Birthday: ${birthday.who.replaceFirstChar(Char::uppercase)}", false, { open(birthday.note) }, birthday.turns(day)?.let { "Turns $it" })
    for (project in kept.deadlines) ChoicePlate("Deadline: ${project.name}", false, { go(ShelfSheet.Open(project.id)) })
    Tasks("Due", kept.tasks, calls, today) { go(TaskSheet.One(it, TaskSheet.Day(day))) }
    if (kept.notes.isNotEmpty()) ReadingPlate { Quiet("Kept on this day") }
    for (note in kept.notes.take(MOST_SHOWN)) ChoicePlate(note.shown(90), false, { open(note.id) }, note.whose())
    if (kept.empty) ReadingPlate { Quiet("Nothing was kept on this day, and nothing is due.") }
    Plate("Back to the calendar", { go(TaskSheet.All(TaskView.Calendar)) }, Modifier.fillMaxWidth())
}

@Composable
private fun Projects(map: NoteMap, today: LocalDate, go: (MemorySheet?) -> Unit) {
    val all = remember(map) { map.projects() }
    val home = map.shelves.find { it.parent == null && it.kind == ShelfKind.PROJECTS }
    if (all.isEmpty()) ReadingPlate { Quiet("You have no projects yet. Each one gets a page with its goal, the next step, a deadline and its tasks.") }
    for (project in all) ChoicePlate(project.shelf.name, false, { go(ShelfSheet.Open(project.shelf.id)) }, told(project, map, today))
    if (home != null) Plate("New project", { go(ShelfSheet.New(home.id)) }, Modifier.fillMaxWidth(), Stuff.Live)
}

private fun told(project: Project, map: NoteMap, today: LocalDate): String = listOfNotNull(
    project.stuck(map, today)?.let { "Stuck, because $it" }, project.next?.let { "Next: $it" }, project.progress?.let { "${project.done} of ${project.tasks.size} tasks done" }, project.shelf.dueDay()?.let { "due ${Due(it).said(today)}" },
).joinToString(". ").ifEmpty { "Nothing planned yet" }

/** What a project has above its notes. */
@Composable
internal fun ProjectPage(shelf: Shelf, map: NoteMap, calls: TaskCalls, go: (MemorySheet?) -> Unit, today: LocalDate = LocalDate.now()) {
    val project = remember(map, shelf) { map.projects().find { it.shelf.id == shelf.id } } ?: return
    ReadingPlate {
        fun String.or(other: String) = ifBlank { other }
        Quiet("Goal", style = MaterialTheme.typography.bodySmall)
        Text(shelf.goal.orEmpty().or("Not set yet"), color = Look.line, style = MaterialTheme.typography.bodyLarge)
        Quiet("Next step", style = MaterialTheme.typography.bodySmall)
        Text(project.next.orEmpty().or("None yet"), color = Look.line, style = MaterialTheme.typography.bodyLarge)
        shelf.dueDay()?.let { Quiet("Deadline", style = MaterialTheme.typography.bodySmall); Text(Due(it).said(today).replaceFirstChar(Char::uppercase), color = Look.line, style = MaterialTheme.typography.bodyLarge) }
        project.stuck(map, today)?.let { Quiet("It is stuck, because $it.") }
        Plate("Change the plan", { go(TaskSheet.Planning(shelf.id)) }, Modifier.fillMaxWidth())
    }
    project.progress?.let { ProgressPlate("Tasks", "${project.done} of ${project.tasks.size} done", it) }
    Tasks(null, project.open + project.tasks.filter { it.done }, calls, today) { go(TaskSheet.One(it, ShelfSheet.Open(shelf.id))) }
    NewTask(calls, shelf.id)
}

@Composable
private fun Planning(shelf: Shelf, calls: TaskCalls, today: LocalDate, go: (MemorySheet?) -> Unit) {
    var goal by remember(shelf.id) { mutableStateOf(shelf.goal.orEmpty()) }
    var next by remember(shelf.id) { mutableStateOf(shelf.nextStep.orEmpty()) }
    val said = remember(shelf.id) { shelf.dueDay()?.let { dayTitle(it) }.orEmpty() }
    var due by remember(shelf.id) { mutableStateOf(said) }
    val understood = if (due.isBlank()) null else calls.understood(due)
    ReadingPlate { Heading(shelf.name) }
    WritingPlate(goal, { goal = it }, "Goal", Modifier.fillMaxWidth(), "What it is for", keyboard = KEYS)
    WritingPlate(next, { next = it }, "Next step", Modifier.fillMaxWidth(), "Empty means the first open task", keyboard = KEYS)
    WritingPlate(due, { due = it }, "Deadline", Modifier.fillMaxWidth(), "1 March", singleLine = true)
    if (due.isNotBlank() && due != said) Quiet(understood?.let { "That is ${Due(it.day).said(today)}." } ?: "Saraswati doesn’t understand that as a day yet.", Modifier.padding(horizontal = Look.inset))
    Plates {
        Plate("Leave it", { go(ShelfSheet.Open(shelf.id)) }, tall = 64.dp)
        Plate("Save the plan", { calls.plan(shelf, goal, next, if (due == said) KEEP else due); go(ShelfSheet.Open(shelf.id)) }, stuff = Stuff.Live, enabled = due.isBlank() || due == said || understood != null, tall = 64.dp)
    }
}

/** Whose birthday comes when, for the people category. */
@Composable
internal fun Birthdays(map: NoteMap, today: LocalDate = LocalDate.now(), open: (String) -> Unit) {
    val all = remember(map, today) { map.birthdays(today) }
    ReadingPlate {
        Heading("Birthdays", style = MaterialTheme.typography.titleMedium)
        Quiet(if (all.isEmpty()) "Say “remember that Anna’s birthday is on 3 May”, and it appears here." else "Saraswati reminds you a week before and on the day.")
    }
    for (one in all.take(12)) ChoicePlate(one.who.replaceFirstChar(Char::uppercase), false, { open(one.note) }, one.next(today).let { day -> Due(day).said(today).replaceFirstChar(Char::uppercase) + (one.turns(day)?.let { ", turns $it" } ?: "") })
}
