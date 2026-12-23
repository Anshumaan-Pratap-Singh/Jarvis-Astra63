package dev.jarvis.astra63.settings

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.notes.Draft
import dev.jarvis.astra63.core.notes.Format
import dev.jarvis.astra63.core.notes.Run
import dev.jarvis.astra63.core.notes.Shape
import dev.jarvis.astra63.core.notes.TEMPLATES
import dev.jarvis.astra63.core.notes.Template
import dev.jarvis.astra63.core.notes.afterReturn
import dev.jarvis.astra63.core.notes.begun
import dev.jarvis.astra63.core.notes.plain
import dev.jarvis.astra63.core.notes.shapesOf
import dev.jarvis.astra63.core.notes.with
import dev.jarvis.astra63.look.Bead
import dev.jarvis.astra63.look.Heading
import dev.jarvis.astra63.look.Look
import dev.jarvis.astra63.look.Plate
import dev.jarvis.astra63.look.Quiet
import dev.jarvis.astra63.look.ReadingPlate
import dev.jarvis.astra63.look.Stuff
import dev.jarvis.astra63.look.WritingPlate
import dev.jarvis.astra63.look.rememberGlass
import java.time.LocalDate

/** A note with its headings, lists and tables. [tick] gets the line of the box that was pressed. Without it they can't be. */
@Composable
internal fun Shapes(shapes: List<Shape>, tick: ((Int) -> Unit)? = null) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
    val type = MaterialTheme.typography
    for ((index, shape) in shapes.withIndex()) when (shape) {
        is Shape.Heading -> Heading(
            shape.words.plain(), Modifier.padding(top = if (index == 0) 0.dp else 8.dp),
            when (shape.level) { 1 -> type.headlineMedium; 2 -> type.titleLarge; else -> type.titleMedium },
        )
        is Shape.Words -> Lines(shape.words)
        is Shape.Item -> Row(Modifier.padding(start = STEP * shape.depth)) {
            if (shape.mark == null) Box(Modifier.width(18.dp).padding(top = 10.dp)) { Spacer(Modifier.width(6.dp).height(6.dp).background(Look.palette.second, CircleShape)) }
            else Text(shape.mark.orEmpty(), Modifier.width(28.dp), Look.quiet, style = type.bodyLarge)
            Lines(shape.words)
        }
        is Shape.Tick -> Box(shape, tick)
        is Shape.Quote -> Row(Modifier.height(IntrinsicSize.Min).padding(vertical = 2.dp)) {
            Spacer(Modifier.width(3.dp).fillMaxHeight().background(Look.palette.second, CircleShape))
            Lines(shape.words, Modifier.padding(start = 13.dp), Look.quiet)
        }
        is Shape.Code -> Text(shape.text, Modifier.horizontalScroll(rememberScrollState()), Look.line, style = type.bodyMedium.copy(fontFamily = FontFamily.Monospace), softWrap = false)
        is Shape.Table -> Table(shape)
        Shape.Rule -> Spacer(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(Look.quiet.copy(alpha = 0.35f)))
    }
}

private val STEP = 20.dp

/** The whole line can be pressed, because the bead alone is small for a finger. */
@Composable
private fun Box(shape: Shape.Tick, tick: ((Int) -> Unit)?) {
    val full = animateFloatAsState(if (shape.done) 1f else 0f, if (Look.still) snap() else Look.roll(), label = "full")
    Row(
        Modifier.fillMaxWidth().toggleable(shape.done, remember { MutableInteractionSource() }, null, tick != null, Role.Checkbox) { tick?.invoke(shape.line) }.heightIn(min = 48.dp).padding(start = STEP * shape.depth),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Bead({ full.value }, 24.dp)
        Lines(if (shape.done) shape.words.map { it.copy(struck = true) } else shape.words, Modifier.weight(1f), if (shape.done) Look.quiet else Look.line)
    }
}

/** Few columns share the width by how long their words are. More of them can be pushed sideways. */
@Composable
private fun Table(table: Shape.Table) {
    val columns = table.rows.first().size
    val wide = columns > 3
    val shares = List(columns) { column -> table.rows.maxOf { it[column].plain().length }.coerceIn(6, 24).toFloat() }
    val thin = Look.quiet.copy(alpha = 0.3f)
    Column(if (wide) Modifier.horizontalScroll(rememberScrollState()) else Modifier.fillMaxWidth()) {
        for ((index, row) in table.rows.withIndex()) {
            Row(
                (if (wide) Modifier else Modifier.fillMaxWidth()).drawBehind { if (index > 0) drawRect(thin, size = size.copy(height = if (index == 1) 2.dp.toPx() else 1.dp.toPx())) }.padding(vertical = 8.dp),
                Arrangement.spacedBy(14.dp),
            ) {
                for ((column, cell) in row.withIndex()) {
                    val width = if (wide) Modifier.width(36.dp + 6.dp * shares[column].toInt()) else Modifier.weight(shares[column])
                    Lines(cell, width, style = if (index == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

@Composable
private fun Lines(words: List<Run>, modifier: Modifier = Modifier, colour: Color = Look.line, style: TextStyle = MaterialTheme.typography.bodyLarge) = Text(
    buildAnnotatedString {
        for (run in words) withStyle(
            SpanStyle(
                fontWeight = if (run.bold) FontWeight.SemiBold else null, fontStyle = if (run.italic) FontStyle.Italic else null,
                textDecoration = if (run.struck) TextDecoration.LineThrough else null, fontFamily = if (run.code) FontFamily.Monospace else null,
            ),
        ) { append(run.text) }
    },
    modifier, colour, style = style,
)

/** Glass to write a note on, with the marks a tap away. */
@Composable
internal fun NoteField(value: TextFieldValue, hint: String, formats: Boolean = true, change: (TextFieldValue) -> Unit) {
    val glass = rememberGlass()
    val source = remember { MutableInteractionSource() }
    val writes by source.collectIsFocusedAsState()
    val light = animateFloatAsState(if (writes) 0.6f else 0f, tween(260), label = "light")
    val style = MaterialTheme.typography.bodyLarge
    val marks = MarksInColour(Look.palette.second)
    BasicTextField(
        value, { new -> change(if (formats) new.after(value) else new) }, Modifier.fillMaxWidth().semantics { contentDescription = "Words" },
        textStyle = style.copy(color = Look.line), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences), maxLines = 9,
        visualTransformation = if (formats) marks else VisualTransformation.None, cursorBrush = SolidColor(Look.palette.second), interactionSource = source,
        decorationBox = { field ->
            Box(Modifier.fillMaxWidth().drawBehind { glass?.run { sheet(corner = Look.round.toPx(), light = light.value) } }.heightIn(min = 132.dp).padding(horizontal = Look.inset, vertical = 14.dp), Alignment.CenterStart) {
                if (value.text.isEmpty()) Text(hint, Modifier.clearAndSetSemantics {}, Look.quiet, style = style)
                field()
            }
        },
    )
    if (formats) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(Look.gap)) {
        for (format in Format.entries) Plate(format.words, { change(value.draft().with(format).value()) })
    }
}

private fun TextFieldValue.draft() = Draft(text, selection.min, selection.max)
private fun Draft.value() = TextFieldValue(text, TextRange(start, end))

/** Goes on with a list after the return key. A keyboard that is in the middle of a word is left alone. */
private fun TextFieldValue.after(before: TextFieldValue): TextFieldValue {
    val now = draft()
    val next = now.afterReturn(before.text)
    return if (next == now) this else next.value()
}

/** Colours the marks and makes headings heavier, without moving a letter. */
private data class MarksInColour(val colour: Color) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val shown = AnnotatedString.Builder(text)
        for (found in begins.findAll(text)) shown.addStyle(SpanStyle(colour), found.range.first, found.range.last + 1)
        for (found in headings.findAll(text)) shown.addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), found.range.first, found.range.last + 1)
        for (found in bold.findAll(text)) {
            shown.addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), found.range.first, found.range.last + 1)
            shown.addStyle(SpanStyle(colour), found.range.first, found.range.first + 2)
            shown.addStyle(SpanStyle(colour), found.range.last - 1, found.range.last + 1)
        }
        return TransformedText(shown.toAnnotatedString(), OffsetMapping.Identity)
    }

    private companion object {
        val begins = Regex("(?m)^[ \\t]*(?:#{1,6} |> ?|[-*+] \\[[ xX]] ?|[-*+] |\\d{1,3}[.)] )|\\|")
        val headings = Regex("(?m)^#{1,6} .*$")
        val bold = Regex("\\*\\*(?=\\S)[^*\\n]+(?<=\\S)\\*\\*")
    }
}

/** What a new note can begin with. The owner's own come first. */
@Composable
internal fun TemplateRow(own: List<Template>, begin: (TextFieldValue) -> Unit, change: () -> Unit) {
    Quiet("Begin with a template, or just write.")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(Look.gap)) {
        for (template in own + TEMPLATES.filter { standard -> own.none { it.name.equals(standard.name, ignoreCase = true) } }) {
            Plate(template.name, { begun(template, LocalDate.now()).let { begin(TextFieldValue(it, TextRange(it.length))) } })
        }
        if (own.isNotEmpty()) Plate("Change yours", change)
    }
}

@Composable
internal fun NewTemplate(sheet: MemorySheet.NewTemplate, calls: MemoryCalls, done: () -> Unit) {
    var name by remember(sheet) { mutableStateOf(sheet.name) }
    ReadingPlate { Quiet("It appears when you write a new note. Write {date} where the day should go. Boxes that are ticked begin empty.") }
    WritingPlate(name, { name = it }, "Its name", singleLine = true)
    Plate("Keep this template", { done(); calls.keepTemplate(name, sheet.text) }, Modifier.fillMaxWidth(), Stuff.Live, name.isNotBlank(), tall = 64.dp)
}

@Composable
internal fun OwnTemplates(own: List<Template>, calls: MemoryCalls) {
    if (own.isEmpty()) ReadingPlate { Quiet("You have none now. Open a note, press Change, and keep it as a template.") }
    for (template in own) ReadingPlate {
        Heading(template.name)
        Shapes(remember(template) { shapesOf(template.text.take(400)) })
        Plate("Delete this template", { calls.deleteTemplate(template.name) }, Modifier.fillMaxWidth())
    }
}
