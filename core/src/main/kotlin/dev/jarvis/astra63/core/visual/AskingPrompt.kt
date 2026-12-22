package dev.jarvis.astra63.core.visual

import dev.jarvis.astra63.core.chat.Exchange
import dev.jarvis.astra63.core.chat.Prompt
import dev.jarvis.astra63.core.chat.estimateTokens

/** The most a picture may take to write. The longest example in the library is a quarter of this. */
const val PICTURE_TOKENS = 700

/** How every picture is sampled, on the phone and when measuring. Low, so that the lines stay well formed. */
const val PICTURE_TEMPERATURE = 0.2
const val PICTURE_TOP_K = 20
const val PICTURE_TOP_P = 0.9

/** What the instructions, the examples and the request may take together, leaving room to spare in 2,048 tokens. */
const val PICTURE_PROMPT_TOKENS = 1_250

internal val pictureSystem = """
You are Jarvis, and you draw pictures for your owner. Answer only with lines of the picture language below, one command on each line, and no other text.
Line 1 is say, then one or two short sentences in British English that explain the picture. Line 2 is title and a short title. Then draw exactly what was asked for.

Things to look at. x, y is the middle of a shape, y points up, and most pictures fit between -10 and 10. Give everything its own place. What comes later goes on top.
circle x, y, radius red "Label"
ring x, y, radius
box x, y, width, height
line x1, y1, x2, y2
arrow x1, y1, x2, y2
polygon x1, y1, x2, y2, x3, y3
text x, y "words"
curve formula, formula for s from 0 to 10
repeat i from 1 to 8: circle 2*i, 0, 1
tree x, y, height
Ready-made like tree: person house car bus train bicycle boat plane rocket fish bird cat dog flower mountain cloud sun moon robot apple cup bulb computer

Movement and control. t is the time in seconds, so a formula with t in it moves.
let name = formula
slider name 1 to 10 start 5 "Label" "unit"
readout "Label" formula "unit"

A formula of x: plot formula from 0 to 10 blue "label", shade formula from 0 to 10, axes "across" "up"
Amounts: bars "Name" 3, "Name" 5 "unit". Also trend for change over time, pie for shares, points 1 2, 2 3 for pairs
How things work or connect: link "Cause" -> "Effect" "how"
One thing after another: steps "First" -> "Next" -> "Last", or cycle when it starts again
Dates: timeline 1900 "What happened", 1950 "What happened next"
Comparing: compare "" "One" "Other", then row "Size" "small" "big"

Colours: red orange yellow green teal blue purple pink brown grey white black
""".trim()

/**
 * Asks the model for a picture.
 *
 * @param before The exchange before, when the request is about it. For a change, the one that made the picture.
 * @param showing The source of the picture to change. The model then writes only the lines that differ.
 * @param notes Anything worth knowing, such as a memory or a short passage. It is dropped when there is no room.
 */
internal fun picturePrompt(id: Long, request: String, before: Exchange? = null, showing: String? = null, notes: String = ""): Prompt {
    if (showing != null) {
        val words = stems(request)
        val example = ChangeExamples.maxBy { example -> stems(example.change).count { it in words } }
        val examples = listOf(Exchange(0, example.request, example.source), Exchange(0, ask(example.change), example.changed))
        val current = Exchange(0, before?.request?.take(200) ?: "Draw a picture", showing)
        return fitting(id, listOf(examples + current, listOf(current)), ask(request))
    }
    val examples = examplesFor(request).map { it.asExchange() }
    val about = before?.let { "We were talking about this. I asked: ${it.request.take(200)}\nYou said: ${it.reply.take(600)}\n\n" }.orEmpty()
    val message = about + request
    val full = if (notes.isBlank()) message else "Use these facts if they help:\n$notes\n\n$message"
    return fitting(id, listOf(examples, examples.takeLast(2), examples.takeLast(1)), full, message)
}

private fun ask(change: String) = "$change\nWrite only the lines that are new or different. To take something away, write remove and its label."

private fun fitting(id: Long, histories: List<List<Exchange>>, vararg messages: String): Prompt {
    val choices = messages.flatMap { message -> histories.map { Prompt(id, pictureSystem, it, message, drawing = true) } }
    return choices.firstOrNull { it.tokens() <= PICTURE_PROMPT_TOKENS } ?: choices.last()
}

/** A cautious estimate. Formulas have more tokens to a letter than words do. */
fun Prompt.tokens() = estimateTokens(system) + estimateTokens(message) + history.sumOf { pictureTokens(it.reply) + estimateTokens(it.request) }

private fun pictureTokens(source: String) = (source.length + 1) / 2

/** Asks again after a reply with nothing to draw in it. */
internal fun Prompt.again(reply: String, problems: List<String>): Prompt {
    val why = if (problems.isEmpty()) "There was nothing to draw in that." else "None of that could be drawn:\n" + problems.take(3).joinToString("\n") { "- ${it.take(160)}" }
    return copy(history = history.takeLast(1), message = "$message\n\nYou tried once and wrote:\n${reply.take(300)}\n$why\nWrite it again. Use only the commands you were given.")
}

/**
 * Knows when a picture is finished, for a model that does not stop by itself.
 * It ends at a closing code fence, when the model starts to talk about what it drew, and when the same lines come
 * round again and again.
 */
class PictureEnd {
    private val line = StringBuilder()
    private val lines = ArrayList<String>()
    private var drawn = false
    var finished = false
        private set

    /** Takes what the model wrote next, and returns the part of it that belongs to the picture. */
    fun filter(piece: String): String {
        if (finished) return ""
        piece.forEachIndexed { i, c ->
            if (c != '\n') {
                line.append(c)
                if (line.length > LONGEST_LINE) {
                    finished = true
                    return piece.substring(0, i)
                }
            } else {
                val whole = line.trim().toString()
                line.clear()
                if (whole.isNotEmpty() && ends(whole)) {
                    finished = true
                    return piece.substring(0, i + 1)
                }
            }
        }
        return piece
    }

    private fun ends(whole: String): Boolean {
        val fence = whole.startsWith("```")
        // The same shape again and again in other colours is a loop too.
        lines += if (whole.startsWith("say")) whole else colours.replace(whole, "")
        if (fence) return lines.size > 1 && lines.first().startsWith("```") || lines.count { it.startsWith("```") } > 1
        if (lines.size > MOST_LINES) return true
        val command = findCommand(cleanLine(whole))?.command
        if (command == null && readyMade(whole) == null) {
            // "Wait, that's not right. Let me redo it" goes on for pages.
            if (drawn && whole[0].isLetter() && whole.split(' ').size > 3) return true
        } else if (command != Command.Say && command != Command.Title) drawn = true
        // The same one to four lines, three times over.
        return (1..4).any { size -> lines.size >= size * 3 && (0 until size * 2).all { lines[lines.size - 1 - it] == lines[lines.size - 1 - it - size] } }
    }

    private companion object {
        const val MOST_LINES = 80
        const val LONGEST_LINE = 800
        val colours = Regex("""\b(?:${inkNames.joinToString("|")}|gray|cyan|magenta)\b""")
    }
}

/** Whether the picture is about facts that a reference could supply, such as dates or sizes. */
internal fun needsFacts(request: String): Boolean {
    val words = Regex("""\p{L}+""").findAll(request.lowercase()).map { stem(it.value) }.toSet()
    return listOf(Form.Bars, Form.Trend, Form.Share, Form.Dates, Form.Ring, Form.Table).any { form -> words.any { it in form.words } }
}

private val notDrawn = Regex("""^\s*(?:say|title)\b.*$""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))

/** Whether two sources draw the same thing, whatever they say about it. */
internal fun drawsTheSame(one: String, other: String): Boolean {
    fun String.lines() = notDrawn.replace(this, "").lowercase().replace(Regex("""[^\S\n]+"""), "").split('\n').filter { it.isNotEmpty() }
    return one.lines() == other.lines()
}
