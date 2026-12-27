package dev.jarvis.astra63.settings

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.Note
import dev.jarvis.astra63.core.notes.Section
import dev.jarvis.astra63.core.notes.Template
import dev.jarvis.astra63.core.notes.begun
import dev.jarvis.astra63.core.notes.blanksIn
import dev.jarvis.astra63.core.notes.sectionsOf
import dev.jarvis.astra63.core.notes.withoutMarks
import dev.jarvis.astra63.look.ChoicePlate
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Plates
import dev.jarvis.astra63.look.ProgressPlate
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.WritingPlate
import java.time.LocalDateTime

/** Long notes: what the owner talks about at length, a note that falls into several, and what a template asks. */
internal sealed interface LongSheet : MemorySheet {
    data object Scribe : LongSheet
    data class Splitting(val id: String) : LongSheet
    data class Blanks(val template: Template) : LongSheet
}

internal class ScribeCalls(
    val listen: (Boolean) -> Unit = {},
    val write: (String) -> Unit = {},
    val tidy: () -> Unit = {},
    /** The owner changes the note that came out of it. */
    val change: (String) -> Unit = {},
    val leave: () -> Unit = {},
    val save: (String) -> Unit = {},
)

/** The owner talks, or writes, as it comes. A tidy note is made of it, which they can change before it is saved. */
@Composable
internal fun Scribe(scribe: Scribing, calls: ScribeCalls, done: () -> Unit) {
    val tidy = scribe.tidy
    if (scribe.done != null) {
        ProgressPlate("Tidying it up", "${(scribe.done * 100).toInt()}%", scribe.done)
        return Plate("Stop", calls.leave, Modifier.fillMaxWidth(), tall = 64.dp)
    }
    scribe.problem?.let { ReadingPlate { Quiet(it, style = MaterialTheme.typography.bodyLarge) } }
    if (tidy != null) {
        var shown by remember(scribe.said) { mutableStateOf(TextFieldValue(tidy)) }
        ReadingPlate { Quiet("Check it, and change what isn’t right. Your own words stay under “Back” until you save.") }
        NoteField(shown, "The note") { shown = it; calls.change(it.text) }
        Plates {
            Plate("Back", { calls.write(scribe.said) }, tall = 64.dp)
            Plate("Save note", { done(); calls.save(shown.text) }, stuff = Stuff.Live, enabled = shown.text.isNotBlank(), tall = 64.dp)
        }
        return
    }
    if (scribe.listens) {
        // Nobody touches the screen while they talk.
        val view = LocalView.current
        DisposableEffect(view) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        ReadingPlate {
            Heading("Go on, I’m writing it down")
            Quiet(listOf(scribe.said, scribe.hearing).filter { it.isNotEmpty() }.joinToString(" ").takeLast(SHOWN).ifEmpty { "Take your time. Pauses are fine." }, style = MaterialTheme.typography.bodyLarge)
        }
        return Plate("Stop listening", { calls.listen(false) }, Modifier.fillMaxWidth(), Stuff.Solid, tall = 64.dp)
    }
    ReadingPlate { Quiet("Talk about anything for as long as you like, in any order. It becomes a short note, with what you decided and what you have to do on their own. Only the words are kept, never the sound.") }
    WritingPlate(scribe.said, calls.write, "What you said", Modifier.fillMaxWidth(), "Or write or paste it here", maxLines = 9, tall = 132.dp)
    Plates {
        Plate(if (scribe.said.isBlank()) "Start talking" else "Go on talking", { calls.listen(true) }, stuff = if (scribe.said.isBlank()) Stuff.Live else Stuff.Soft, tall = 64.dp)
        Plate("Tidy it up", calls.tidy, stuff = if (scribe.said.isBlank()) Stuff.Soft else Stuff.Live, enabled = scribe.said.isNotBlank(), tall = 64.dp)
    }
    if (scribe.said.isNotBlank()) Plate("Save it as it is", { done(); calls.save(scribe.said) }, Modifier.fillMaxWidth())
}

private const val SHOWN = 600

/** The owner chooses which parts of a note become notes of their own. */
@Composable
internal fun Splitting(note: Note, split: (List<Section>) -> Unit) {
    val parts = remember(note.text) { sectionsOf(note.text) }
    var chosen by remember(note.text) { mutableStateOf(parts.toSet()) }
    ReadingPlate { Quiet("Each part that you choose becomes a note of its own. A link to it stays where it was, and it goes under the same categories.") }
    for (part in parts) ChoicePlate(part.title, part in chosen, { chosen = if (part in chosen) chosen - part else chosen + part }, withoutMarks(part.text).replace('\n', ' ').take(90))
    Plate(if (chosen.size == 1) "Make one note" else "Make ${chosen.size} notes", { split(parts.filter { it in chosen }) }, Modifier.fillMaxWidth(), Stuff.Live, chosen.isNotEmpty(), tall = 64.dp)
}

/** Asks for what the template leaves open. Anything can stay empty. */
@Composable
internal fun Blanks(template: Template, begin: (TextFieldValue) -> Unit) {
    val asked = remember(template) { blanksIn(template) }
    val answers = remember(template) { mutableStateMapOf<String, String>() }
    ReadingPlate { Quiet("Fill in what you know. What you leave empty stays open in the note.") }
    for (blank in asked) WritingPlate(answers[blank].orEmpty(), { answers[blank] = it }, blank, Modifier.fillMaxWidth(), blank, singleLine = true)
    Plate("Begin the note", { begin(template.begins(answers)) }, Modifier.fillMaxWidth(), Stuff.Live, tall = 64.dp)
}

internal fun Template.begins(answers: Map<String, String> = emptyMap()): TextFieldValue = begun(this, LocalDateTime.now(), answers).let { TextFieldValue(it, TextRange(it.length)) }

/** Whether [note] falls into several parts. */
internal fun splits(note: Note) = !note.fact && note.file == null && note.text.length < LONGEST_SPLIT && sectionsOf(note.text).size > 1
private const val LONGEST_SPLIT = 40_000
