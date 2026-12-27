package dev.jarvis.astra63.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.Shelf
import dev.jarvis.astra63.core.ShelfKind
import dev.jarvis.astra63.core.notes.Doubt
import dev.jarvis.astra63.core.notes.LinkedNotes.Against
import dev.jarvis.astra63.core.notes.SHELVES_DEEP
import dev.jarvis.astra63.core.notes.ago
import dev.jarvis.astra63.core.notes.askWhere
import dev.jarvis.astra63.core.notes.categoryOf
import dev.jarvis.astra63.core.notes.depthOf
import dev.jarvis.astra63.core.notes.doubts
import dev.jarvis.astra63.core.notes.inside
import dev.jarvis.astra63.core.notes.lostPlaces
import dev.jarvis.astra63.core.notes.namesOf
import dev.jarvis.astra63.core.notes.on
import dev.jarvis.astra63.core.notes.pathOf
import dev.jarvis.astra63.core.notes.unsorted
import dev.jarvis.astra63.core.notes.withInside
import dev.jarvis.astra63.core.notes.wordFor
import dev.jarvis.astra63.look.ChoicePlate
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.WritingPlate

/** What the owner can do with their categories. */
internal class ShelfCalls(
    val add: (name: String, parent: String?) -> Unit = { _, _ -> },
    val rename: (Shelf, String) -> Unit = { _, _ -> },
    val move: (Shelf, parent: String?) -> Unit = { _, _ -> },
    val remove: (Shelf) -> Unit = {},
    val put: (Note, Shelf, on: Boolean) -> Unit = { _, _, _ -> },
    /** Says where one of the places is that Jarvis wasn't sure about. */
    val locate: (Note, String) -> Unit = { _, _ -> },
    /** Says where a note goes that could go in several places. With no shelves it stays where it is. */
    val decide: (Note, List<Shelf>) -> Unit = { _, _ -> },
)

/** What has risen for the categories. */
internal sealed interface ShelfSheet : MemorySheet {
    /** @property id The one that is open, or null for all categories. */
    data class Open(val id: String? = null) : ShelfSheet
    data object Unsorted : ShelfSheet
    data class New(val parent: String?) : ShelfSheet
    data class Naming(val id: String) : ShelfSheet
    data class Moving(val id: String) : ShelfSheet

    /** Where a note is. */
    data class Placing(val note: String) : ShelfSheet

    /** Which notes are on a shelf. */
    data class Filling(val id: String) : ShelfSheet
}

/** What Jarvis found against a note that is about to be saved. */
internal data class Disputed(val words: String, val against: List<Against>)

internal fun ShelfSheet.title(state: MemoryState): String {
    fun name(id: String) = state.shelves.find { it.id == id }?.name.orEmpty()
    return when (this) {
        is ShelfSheet.Open -> id?.let(::name) ?: "Categories"
        ShelfSheet.Unsorted -> "Not sorted"
        is ShelfSheet.New -> "New"
        is ShelfSheet.Naming -> "New name"
        is ShelfSheet.Moving -> "Move"
        is ShelfSheet.Placing -> "Where it is"
        is ShelfSheet.Filling -> "What is in it"
    }
}

private const val MOST_SHOWN = 40
private const val MOST_ASKED = 5

/** @param go Opens another of these, or closes them with null. */
@Composable
internal fun ShelfSheets(sheet: ShelfSheet, state: MemoryState, calls: MemoryCalls, go: (MemorySheet?) -> Unit, open: (String) -> Unit) {
    val map = state.map ?: return
    val all = map.shelves
    when (sheet) {
        is ShelfSheet.Open -> all.find { it.id == sheet.id }?.let { OneShelf(it, map, calls, go, open) } ?: Categories(map, calls.shelves, go)
        ShelfSheet.Unsorted -> {
            val left = map.unsorted().asReversed()
            Deciding(map, map.doubts().filter { it.note in left }, calls.shelves, go)
            ReadingPlate { Quiet(if (left.isEmpty()) "Everything is sorted." else "Nothing fits these yet. Open one to put it somewhere, or make a category for them.") }
            Notes(left, open)
        }
        is ShelfSheet.New -> {
            val above = all.find { it.id == sheet.parent }
            val word = if (above?.kind == ShelfKind.PROJECTS && above.parent == null) "project" else wordFor(above?.let { all.depthOf(it) + 1 } ?: 0, above?.kind ?: ShelfKind.PLAIN)
            Naming(if (above == null) "New category" else "New $word in ${above.name}", "", "Make it") { calls.shelves.add(it, sheet.parent); go(ShelfSheet.Open(sheet.parent)) }
        }
        is ShelfSheet.Naming -> all.find { it.id == sheet.id }?.let { shelf -> Naming("Rename “${shelf.name}”", shelf.name, "Save") { calls.shelves.rename(shelf, it); go(ShelfSheet.Open(shelf.id)) } }
        is ShelfSheet.Moving -> all.find { it.id == sheet.id }?.let { shelf ->
            ReadingPlate { Heading("Move “${shelf.name}” into") }
            val own = all.withInside(shelf)
            if (shelf.parent != null) ChoicePlate("Nothing: make it a category", false, { calls.shelves.move(shelf, null); go(ShelfSheet.Open(shelf.id)) })
            for (into in all) if (into !in own && all.depthOf(into) < SHELVES_DEEP - 1) {
                ChoicePlate(all.pathOf(into), into.id == shelf.parent, { if (into.id != shelf.parent) calls.shelves.move(shelf, into.id); go(ShelfSheet.Open(shelf.id)) })
            }
        }
        is ShelfSheet.Placing -> map.notes.find { it.id == sheet.note }?.let { note ->
            ReadingPlate {
                Heading("Where “${note.shown(40)}” is")
                Quiet("It can be in several places. What you choose stays as it is, and Saraswati no longer moves it.")
            }
            for (shelf in all) {
                val on = note.id in shelf.members
                ChoicePlate(all.pathOf(shelf), on, { calls.shelves.put(note, shelf, !on) }, if (on && note.id !in shelf.byHand) "Saraswati put it here. Tap to undo." else null)
            }
            Plates {
                Plate("New category", { go(ShelfSheet.New(null)) }, tall = 64.dp)
                Plate("Done", { go(null) }, stuff = Stuff.Live, tall = 64.dp)
            }
        }
        is ShelfSheet.Filling -> all.find { it.id == sheet.id }?.let { Filling(it, map, calls, go) }
    }
}

@Composable
private fun Categories(map: NoteMap, calls: ShelfCalls, go: (MemorySheet?) -> Unit) {
    val all = map.shelves
    ReadingPlate {
        Heading("Categories")
        Quiet("Saraswati sorts new notes into these. You can also put a note somewhere yourself, or ask, such as “put it in Recipes”.")
    }
    Deciding(map, map.doubts(), calls, go)
    for (category in all.inside(null)) {
        val inside = all.inside(category)
        val word = if (category.kind == ShelfKind.PROJECTS) "project" else if (category.kind == ShelfKind.PEOPLE) "person" else wordFor(1, category.kind)
        val some = if (inside.isEmpty()) null else counted(inside.size, word, when (word) { "person" -> "people"; "country" -> "countries"; else -> "${word}s" })
        ChoicePlate(category.name, false, { go(ShelfSheet.Open(category.id)) }, listOfNotNull(some, counted(map.on(category).size, "note", "notes")).joinToString(", "))
    }
    val left = map.unsorted().size
    if (left > 0) ChoicePlate("Not sorted", false, { go(ShelfSheet.Unsorted) }, counted(left, "note", "notes"))
    if (map.topics.isNotEmpty()) ChoicePlate("Groups that Saraswati found", false, { go(MemorySheet.Topics()) }, "From how your notes are linked")
    Plate("New category", { go(ShelfSheet.New(null)) }, Modifier.fillMaxWidth(), Stuff.Live)
}

@Composable
private fun OneShelf(shelf: Shelf, map: NoteMap, calls: MemoryCalls, go: (MemorySheet?) -> Unit, open: (String) -> Unit) {
    val all = map.shelves
    val depth = all.depthOf(shelf)
    val inside = all.inside(shelf)
    var removing by remember(shelf.id) { mutableStateOf(false) }
    ReadingPlate {
        shelf.parent?.let { above -> all.find { it.id == above }?.let { Quiet(all.pathOf(it), style = MaterialTheme.typography.bodySmall) } }
        Heading(shelf.name)
        val count = map.on(shelf).size
        Quiet(if (count == 0) "Nothing is in it yet." else counted(count, "note", "notes"))
    }
    if (shelf.kind == ShelfKind.PROJECTS && depth == 1) ProjectPage(shelf, map, calls.tasks, go)
    if (shelf.kind == ShelfKind.PEOPLE && depth == 0) Birthdays(map, open = open)
    if (shelf.kind == ShelfKind.PLACES && depth == 0 && inside.isEmpty() && shelf.members.isEmpty()) ReadingPlate { Quiet("When you note that you were somewhere, want to go there or liked it, I put that place here, by country and city.") }
    if (depth == 0) Deciding(map, map.doubts().filter { doubt -> doubt.between.all { all.categoryOf(it).id == shelf.id } }, calls.shelves, go)
    val lost = if (shelf.kind == ShelfKind.PLACES) map.lostPlaces().filter { it.id in shelf.members } else emptyList()
    for (place in lost.take(MOST_ASKED)) Locating(place, calls.shelves.locate)
    for (topic in inside.sortedByDescending { map.on(it).size }) ChoicePlate(topic.name, false, { go(ShelfSheet.Open(topic.id)) }, counted(map.on(topic).size, "note", "notes"))
    Notes(map.notes.filter { it.id in shelf.members && it !in lost }.asReversed(), open)
    val project = shelf.kind == ShelfKind.PROJECTS && depth == 0
    Plates {
        Plate("Add notes", { go(ShelfSheet.Filling(shelf.id)) }, stuff = Stuff.Live)
        if (depth < SHELVES_DEEP - 1) Plate(if (project) "New project" else "New ${wordFor(depth + 1, shelf.kind)}", { go(ShelfSheet.New(shelf.id)) })
    }
    if (removing) ReadingPlate {
        Text("Remove “${shelf.name}”${if (inside.isEmpty()) "" else " and what is inside it"}? Its notes all stay.", color = Look.line, style = MaterialTheme.typography.bodyLarge)
        Plates {
            Plate("Keep it", { removing = false })
            Plate("Remove it", { calls.shelves.remove(shelf); go(ShelfSheet.Open(shelf.parent)) }, stuff = Stuff.Solid)
        }
    } else Plates {
        Plate("Rename", { go(ShelfSheet.Naming(shelf.id)) })
        Plate("Move", { go(ShelfSheet.Moving(shelf.id)) })
        Plate("Remove", { removing = true })
    }
    Plate("Back", { go(ShelfSheet.Open(shelf.parent)) }, Modifier.fillMaxWidth())
}

/** Asks where notes go that could go in several places. */
@Composable
private fun Deciding(map: NoteMap, doubts: List<Doubt>, calls: ShelfCalls, go: (MemorySheet?) -> Unit) {
    for ((note, between) in doubts.take(MOST_ASKED)) {
        ReadingPlate {
            Heading("Where should this go?")
            Text("“${note.shown(200)}”", color = Look.line, style = MaterialTheme.typography.bodyLarge)
        }
        for ((shelf, name) in between.zip(map.shelves.namesOf(between))) ChoicePlate(name, false, { calls.decide(note, listOf(shelf)) }, "Put it here")
        Plates {
            Plate(if (between.size == 2) "In both" else "In all", { calls.decide(note, between) })
            Plate("Somewhere else", { go(ShelfSheet.Placing(note.id)) })
            Plate("Leave it", { calls.decide(note, emptyList()) })
        }
    }
    if (doubts.size > MOST_ASKED) ReadingPlate { Quiet("I’ll ask about ${doubts.size - MOST_ASKED} more after these.") }
}

/** Asks where a place is that Jarvis isn't sure about. */
@Composable
private fun Locating(place: Note, locate: (Note, String) -> Unit) {
    var where by remember(place.id) { mutableStateOf("") }
    ReadingPlate { Text(askWhere(place), color = Look.line, style = MaterialTheme.typography.bodyLarge) }
    WritingPlate(where, { where = it }, askWhere(place), singleLine = true, hint = "Such as London, or Cambridge, UK", keyboard = KeyboardOptions(KeyboardCapitalization.Words))
    Plate("That’s where it is", { locate(place, where) }, Modifier.fillMaxWidth(), Stuff.Live, enabled = where.isNotBlank(), says = "${place.title} is there")
}

@Composable
private fun Notes(notes: List<Note>, open: (String) -> Unit) {
    var most by remember(notes.firstOrNull()?.id) { mutableStateOf(MOST_SHOWN) }
    for (note in notes.take(most)) ChoicePlate(note.shown(90), false, { open(note.id) }, note.whose())
    if (notes.size > most) Plate("Show more", { most += MOST_SHOWN }, Modifier.fillMaxWidth())
}

@Composable
private fun Filling(shelf: Shelf, map: NoteMap, calls: MemoryCalls, go: (MemorySheet?) -> Unit) {
    var query by remember(shelf.id) { mutableStateOf("") }
    // The order stays while the owner chooses, so that nothing jumps from under the finger.
    val first = remember(shelf.id) { shelf.members.toSet() }
    val fitting = map.notes.asReversed().filter { it.text.contains(query.trim(), ignoreCase = true) || it.title?.contains(query.trim(), ignoreCase = true) == true }.sortedBy { it.id !in first }
    ReadingPlate { Heading("What is in “${shelf.name}”") }
    if (map.notes.size > 6) WritingPlate(query, { query = it }, "Search", singleLine = true)
    for (note in fitting.take(MOST_SHOWN)) {
        val on = note.id in shelf.members
        ChoicePlate(note.shown(90), on, { calls.shelves.put(note, shelf, !on) }, if (on && note.id !in shelf.byHand) "Saraswati put it here. Tap to undo." else note.whose())
    }
    if (fitting.isEmpty()) ReadingPlate { Quiet("No matches.") }
    if (fitting.size > MOST_SHOWN) ReadingPlate { Quiet("Search to see the other ${fitting.size - MOST_SHOWN}.") }
    Plate("Done", { go(ShelfSheet.Open(shelf.id)) }, Modifier.fillMaxWidth(), Stuff.Live)
}

@Composable
private fun Naming(heading: String, name: String, done: String, save: (String) -> Unit) {
    var now by remember(heading) { mutableStateOf(name) }
    ReadingPlate { Heading(heading) }
    WritingPlate(now, { now = it }, "Name", singleLine = true, keyboard = KeyboardOptions(KeyboardCapitalization.Sentences))
    Plate(done, { save(now) }, Modifier.fillMaxWidth(), Stuff.Live, enabled = now.isNotBlank() && now.trim() != name)
}

/** What a new note disagrees with, before it is saved. */
@Composable
internal fun Disagreement(disputed: Disputed, saveAnyway: () -> Unit, replace: () -> Unit, change: () -> Unit, leave: () -> Unit) {
    ReadingPlate {
        Heading("Before I save that")
        Quiet("You want to keep", style = MaterialTheme.typography.bodySmall)
        Text(disputed.words.take(400), color = Look.line, style = MaterialTheme.typography.bodyLarge)
        Quiet("It doesn’t agree with", style = MaterialTheme.typography.bodySmall)
        for ((note, passage) in disputed.against) {
            Text("“${passage.take(400)}”", color = Look.line, style = MaterialTheme.typography.bodyLarge)
            Quiet(ago(note.createdAtMs), style = MaterialTheme.typography.bodySmall)
        }
    }
    Plates {
        Plate("Save it anyway", saveAnyway, stuff = Stuff.Solid, tall = 64.dp)
        Plate("Replace the old", replace, tall = 64.dp)
    }
    Plates {
        Plate("Change the new", change, tall = 64.dp)
        Plate("Don’t save it", leave, tall = 64.dp)
    }
}
