package dev.jarvis.astra63.settings

import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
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
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextLinkStyles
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
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import dev.jarvis.astra63.core.NoteMap
import dev.jarvis.astra63.core.notes.Draft
import dev.jarvis.astra63.core.notes.LiveTable
import dev.jarvis.astra63.core.notes.sketchMark
import dev.jarvis.astra63.core.notes.sketchesIn
import dev.jarvis.astra63.core.notes.table
import dev.jarvis.astra63.core.notes.withSketchWords
import dev.jarvis.astra63.core.notes.Format
import dev.jarvis.astra63.core.notes.Move
import dev.jarvis.astra63.core.notes.NoteNames
import dev.jarvis.astra63.core.notes.Run
import dev.jarvis.astra63.core.notes.Shape
import dev.jarvis.astra63.core.notes.TEMPLATES
import dev.jarvis.astra63.core.notes.Template
import dev.jarvis.astra63.core.notes.afterReturn
import dev.jarvis.astra63.core.notes.begun
import dev.jarvis.astra63.core.notes.foldable
import dev.jarvis.astra63.core.notes.inList
import dev.jarvis.astra63.core.notes.linkedTo
import dev.jarvis.astra63.core.notes.linking
import dev.jarvis.astra63.core.notes.moved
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
import dev.jarvis.astra63.look.title
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Where the links inside a note lead. */
private class Ways(val names: NoteNames, val follow: (String) -> Unit)

private val LocalWays = compositionLocalOf<Ways?> { null }

/**
 * A note with its headings, lists and tables.
 *
 * @param names What the links in it can lead to. Without it they are plain words.
 * @param follow Gets the name in a link that was pressed.
 * @param tick Gets the line of the box that was pressed. Without it they can't be.
 */
@Composable
internal fun Shapes(shapes: List<Shape>, names: NoteNames? = null, follow: (String) -> Unit = {}, tick: ((Int) -> Unit)? = null) {
    val now by rememberUpdatedState(follow)
    val ways = remember(names) { names?.let { Ways(it) { name -> now(name) } } }
    CompositionLocalProvider(LocalWays provides ways) { AllShapes(shapes, tick) }
}

@Composable
private fun AllShapes(shapes: List<Shape>, tick: ((Int) -> Unit)?) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp)) {
    val type = MaterialTheme.typography
    val under = remember(shapes) { shapes.foldable() }
    // By their words, so that they stay folded when a box is ticked elsewhere.
    var folded by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val hidden = HashSet<Int>()
    for ((index, many) in under) if (shapes[index].called() in folded) for (line in 1..many) hidden += index + line
    for ((index, shape) in shapes.withIndex()) if (index !in hidden) Folding(shape.called(), under[index], shape.called() in folded, { name -> folded = if (name in folded) folded - name else folded + name }) { when (shape) {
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
        is Shape.Live -> Live(shape.words)
        is Shape.Drawing -> SketchCard(shape.id, shape.words)
        Shape.Rule -> Spacer(Modifier.padding(vertical = 8.dp).fillMaxWidth().height(1.dp).background(Look.quiet.copy(alpha = 0.35f)))
    } }
}

private fun Shape.called() = when (this) {
    is Shape.Heading -> words.plain()
    is Shape.Item -> words.plain()
    is Shape.Tick -> words.plain()
    else -> ""
}

/** Has a button beside it that hides what is [under] it. */
@Composable
private fun Folding(name: String, under: Int?, folded: Boolean, fold: (String) -> Unit, content: @Composable () -> Unit) {
    if (under == null || name.isEmpty()) return content()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) { content() }
        Box(
            Modifier.size(48.dp).clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { fold(name) }.semantics { contentDescription = if (folded) "Show the $under under $name" else "Fold $name" },
            Alignment.Center,
        ) { Text(if (folded) "+$under" else "–", Modifier.clearAndSetSemantics {}, Look.quiet, style = MaterialTheme.typography.titleSmall) }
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

/** Everything that Jarvis keeps, for tables that are made from it. */
internal val LocalKept = compositionLocalOf<NoteMap?> { null }

/** A table that is worked out from the notes as they are now. */
@Composable
private fun Live(words: String) {
    val map = LocalKept.current
    // Reading every note takes a moment, and the rest of the note needn't wait for it.
    val found by produceState<Result<LiveTable?>?>(null, map, words) { value = withContext(Dispatchers.Default) { runCatching { map?.table(words, ZonedDateTime.now(), sure = true) } } }
    val table = found?.getOrNull()
    if (found == null || map == null) return Quiet("Table: $words")
    if (table == null) return Quiet("Saraswati found nothing for “$words”. Try “my books with author and rating”, or “open tasks due this week”.")
    if (table.rows.isEmpty()) Quiet("Nothing fits “$words” now.") else Table(Shape.Table((listOf(table.columns) + table.rows.take(MOST_ROWS)).map { row -> row.map { listOf(Run(it)) } }))
    Quiet(if (table.rows.size > MOST_ROWS) "The first $MOST_ROWS of ${table.rows.size}. It stays up to date by itself." else "It stays up to date by itself.", style = MaterialTheme.typography.bodySmall)
}

private const val MOST_ROWS = 50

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
private fun Lines(words: List<Run>, modifier: Modifier = Modifier, colour: Color = Look.line, style: TextStyle = MaterialTheme.typography.bodyLarge) {
    val ways = LocalWays.current
    val accent = Look.palette.second
    val quiet = Look.quiet
    Text(
        buildAnnotatedString {
            for (run in words) {
                val look = SpanStyle(
                    fontWeight = if (run.bold) FontWeight.SemiBold else null, fontStyle = if (run.italic) FontStyle.Italic else null,
                    textDecoration = if (run.struck) TextDecoration.LineThrough else null, fontFamily = if (run.code) FontFamily.Monospace else null,
                )
                val name = run.link
                if (name == null || ways == null) withStyle(look) { append(run.text) }
                else {
                    // One that leads nowhere yet is paler, and pressing it begins that note.
                    val shown = look.copy(color = if (ways.names.find(name) != null) accent else quiet, textDecoration = if (run.struck) TextDecoration.LineThrough else TextDecoration.Underline)
                    withLink(LinkAnnotation.Clickable(name, TextLinkStyles(shown)) { ways.follow(name) }) { append(run.text) }
                }
            }
        },
        modifier, colour, style = style,
    )
}

/**
 * Glass to write a note on, with the marks a tap away.
 *
 * @param names What to offer after "[[".
 * @param own The note that is being changed, which needn't link to itself.
 */
@Composable
internal fun NoteField(value: TextFieldValue, hint: String, formats: Boolean = true, names: NoteNames? = null, own: String? = null, change: (TextFieldValue) -> Unit) {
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
    if (formats) for (id in remember(value.text) { sketchesIn(value.text) }) SketchCard(id, "") { saved, words -> change(withSketchWords(value.text, saved, words).let { TextFieldValue(it, TextRange(it.length)) }) }
    val typed = if (formats && names != null) value.draft().linking() else null
    val offered = remember(typed, names, own) { if (typed == null) emptyList() else names?.like(typed, except = own).orEmpty() }
    if (typed != null) {
        if (offered.isEmpty()) Quiet(if (typed.isBlank()) "There is nothing to link to yet." else "No note is called that yet. Close it with ]] to link to one that you write later.")
        else Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(Look.gap)) {
            for (name in offered) Plate(title(name, 40), { change(value.draft().linkedTo(name).value()) })
        }
    }
    if (formats) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(Look.gap)) {
        if (value.draft().inList()) for (move in Move.entries) Plate(move.words, { change(value.draft().moved(move).value()) })
        for (format in Format.entries) Plate(format.words, { change(value.draft().with(format).value()) })
        val pads = LocalPads.current
        val latest by rememberUpdatedState(value)
        val put by rememberUpdatedState(change)
        Plate("Sketch", { pads.open(null) { id, words -> put(latest.draft().withBlock(sketchMark(id, words)).value()) } })
        // The owner writes over the example, so it is chosen already.
        Plate("Table from notes", { change(value.draft().let { now -> val head = now.text.take(now.start).trimEnd().let { if (it.isEmpty()) "" else "$it\n\n" } + "```table\n"; Draft("$head$EXAMPLE\n```\n" + now.text.drop(now.end).trimStart(), head.length, head.length + EXAMPLE.length) }.value()) })
    }
}

/** With [block] on lines of its own where the cursor is. */
private fun Draft.withBlock(block: String): Draft {
    val head = text.take(end).trimEnd().let { if (it.isEmpty()) "" else "$it\n\n" } + block + "\n"
    return Draft(head + text.drop(end).trimStart(), head.length, head.length)
}

private const val EXAMPLE = "open tasks sorted by due"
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
        for (found in links.findAll(text)) shown.addStyle(SpanStyle(colour), found.range.first, found.range.last + 1)
        return TransformedText(shown.toAnnotatedString(), OffsetMapping.Identity)
    }

    private companion object {
        val begins = Regex("(?m)^[ \\t]*(?:#{1,6} |> ?|[-*+] \\[[ xX/]] ?|[-*+] |\\d{1,3}[.)] )|\\|")
        val headings = Regex("(?m)^#{1,6} .*$")
        val links = Regex("\\[\\[[^\\[\\]\\n]*(?:]])?")
        val bold = Regex("\\*\\*(?=\\S)[^*\\n]+(?<=\\S)\\*\\*")
    }
}

/** What a new note can begin with. The owner's own come first. */
@Composable
internal fun TemplateRow(own: List<Template>, begin: (Template) -> Unit, change: () -> Unit) {
    Quiet("Begin with a template, or just write.")
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(Look.gap)) {
        for (template in own + TEMPLATES.filter { standard -> own.none { it.name.equals(standard.name, ignoreCase = true) } }) {
            Plate(template.name, { begin(template) })
        }
        if (own.isNotEmpty()) Plate("Change yours", change)
    }
}

@Composable
internal fun NewTemplate(sheet: MemorySheet.NewTemplate, calls: MemoryCalls, done: () -> Unit) {
    var name by remember(sheet) { mutableStateOf(sheet.name) }
    ReadingPlate { Quiet("It appears when you write a new note. {date}, {day} and {time} are filled in by themselves. Write {ask Who was there?} for something that you want to be asked. Boxes that are ticked begin empty.") }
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
