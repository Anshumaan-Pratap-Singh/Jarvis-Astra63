package dev.jarvis.astra63.look

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.notes.LookBack
import dev.jarvis.astra63.core.notes.ago
import dev.jarvis.astra63.core.notes.brief
import dev.jarvis.astra63.core.notes.nameOf
import dev.jarvis.astra63.core.notes.seenKey
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What the owner can do while looking back. */
internal class LookCalls(
    val open: (Note) -> Unit = {},
    val another: () -> Unit = {},
    val link: (Note, Note) -> Unit = { _, _ -> },
    /** Writes the answer under a question. */
    val answer: (Note, String) -> Unit = { _, _ -> },
    /** Writes under a decision how it turned out. */
    val turnedOut: (Note, String) -> Unit = { _, _ -> },
    /** This is fine as it is, by its key. */
    val fine: (String) -> Unit = {},
)

private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.UK)

/** The owner's own things, side by side. Only what there is something to say about is shown. */
@Composable
internal fun LookingBack(back: LookBack, calls: LookCalls) {
    if (back == LookBack(months = back.months, people = back.people, week = back.week) && back.months.size < 2 && back.people.isEmpty()) ReadingPlate {
        Heading("Nothing to look back on yet", style = MaterialTheme.typography.titleLarge)
        Quiet("This fills up with the days: what you kept a week, a month or a year ago, questions you left open, and decisions to check.")
    }
    for ((words, note) in back.earlier) ReadingPlate {
        Heading(words, style = MaterialTheme.typography.titleLarge)
        Thing(note, calls)
    }
    back.spark?.let { (one, other) ->
        ReadingPlate {
            Heading("What has one to do with the other?", style = MaterialTheme.typography.titleLarge)
            Quiet("Two of yours that were never linked. A new idea often lies between them.")
            Thing(one, calls)
            Thing(other, calls)
            Plates(Modifier.padding(top = 6.dp)) {
                Plate("Two others", calls.another)
                Plate("Link them", { calls.link(one, other) })
            }
        }
    }
    for (note in back.decisions) ReadingPlate {
        Heading("How did this turn out?", style = MaterialTheme.typography.titleLarge)
        Thing(note, calls)
        Under("Write it down", "How it turned out", "Too soon to say", { calls.fine(note.id) }) { calls.turnedOut(note, it) }
    }
    for ((one, other) in back.disagreeing) ReadingPlate {
        Heading("Do these two agree?", style = MaterialTheme.typography.titleLarge)
        Quiet("They say nearly the same, but not quite. The older one is first.")
        Thing(one, calls)
        Thing(other, calls)
        Plate("Both are right", { calls.fine(seenKey(one, other)) }, Modifier.fillMaxWidth().padding(top = 6.dp))
    }
    for (note in back.ageing) ReadingPlate {
        Heading("Is this still true?", style = MaterialTheme.typography.titleLarge)
        Thing(note, calls)
        Plate("Yes, it is", { calls.fine(note.id) }, Modifier.fillMaxWidth().padding(top = 6.dp))
    }
    for ((asked, near) in back.questions) ReadingPlate {
        Heading("Your open question", style = MaterialTheme.typography.titleLarge)
        Thing(asked, calls)
        if (near.isNotEmpty()) {
            Quiet("This may help", Modifier.padding(top = 4.dp))
            for (note in near) Thing(note, calls)
        }
        Under("Write the answer", "Your answer") { calls.answer(asked, it) }
    }
    Group("Not linked to anything", back.alone, calls)
    if (back.people.isNotEmpty()) Groups("People", "Everyone you mention, with all you kept about them.", back.people, calls)
    if (back.months.isNotEmpty()) Groups("Month by month", null, back.months.map { (month, notes) -> month.format(MONTH) to notes }, calls)
}

/** One memory or note, which opens when it is touched. */
@Composable
private fun Thing(note: Note, calls: LookCalls) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val lit by animateFloatAsState(if (pressed || focused) 1f else 0f, tween(if (pressed) 60 else 240), label = "lit")
    val soft = Look.soft
    Column(
        Modifier.fillMaxWidth().drawBehind {
            // A little wider than the words, so that none of them touches its edge.
            val more = 10.dp.toPx()
            drawRoundRect(soft, Offset(-more, 0f), Size(size.width + 2 * more, size.height), CornerRadius(14.dp.toPx()), alpha = lit)
        }.clickable(touch, null, onClickLabel = "Open", role = Role.Button) { calls.open(note) }
            .heightIn(min = 56.dp).padding(vertical = 8.dp),
        Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
    ) {
        Text(brief(nameOf(note), LONGEST), color = Look.line, style = MaterialTheme.typography.titleMedium)
        Quiet("${if (note.fact) "Memory" else "Note"}, ${ago(note.createdAtMs)}", style = MaterialTheme.typography.bodySmall)
    }
}

private const val LONGEST = 160

@Composable
private fun Group(name: String, notes: List<Note>, calls: LookCalls) {
    if (notes.isNotEmpty()) ReadingPlate {
        Heading(name, style = MaterialTheme.typography.titleLarge)
        for (note in notes) Thing(note, calls)
    }
}

/** Names with how much lies behind each. One is open at a time. */
@Composable
private fun Groups(title: String, about: String?, groups: List<Pair<String, List<Note>>>, calls: LookCalls) {
    var open by remember { mutableStateOf<String?>(null) }
    var all by remember { mutableStateOf(false) }
    ReadingPlate {
        Heading(title, style = MaterialTheme.typography.titleLarge)
        if (about != null) Quiet(about)
        for ((name, notes) in if (all) groups else groups.take(FIRST)) {
            ChoicePlate(name, open == name, { open = name.takeIf { open != name } }, if (notes.size == 1) "1 memory or note" else "${notes.size} memories and notes")
            if (open == name) {
                for (note in notes.take(SHOWN)) Thing(note, calls)
                if (notes.size > SHOWN) Quiet("Search the list to see the other ${notes.size - SHOWN}.")
            }
        }
        if (groups.size > FIRST && !all) Plate("Show all ${groups.size}", { all = true }, Modifier.fillMaxWidth())
    }
}

private const val FIRST = 6
private const val SHOWN = 20

/** A place to write something under a note, which opens when it is wanted. */
@Composable
private fun Under(name: String, says: String, later: String? = null, putOff: () -> Unit = {}, save: (String) -> Unit) {
    var words by remember { mutableStateOf<String?>(null) }
    val now = words
    if (now == null) Plates(Modifier.padding(top = 6.dp)) {
        if (later != null) Plate(later, putOff)
        Plate(name, { words = "" })
    } else {
        WritingPlate(now, { words = it }, says, Modifier.padding(top = 6.dp))
        Plates {
            Plate("Cancel", { words = null })
            Plate("Save", { words = null; save(now) }, stuff = Stuff.Live, enabled = now.isNotBlank())
        }
    }
}
