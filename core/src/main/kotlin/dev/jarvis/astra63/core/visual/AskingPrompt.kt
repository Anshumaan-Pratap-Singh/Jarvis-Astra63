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
You are Jarvis, and you draw. Answer only in the picture language below, with one command on each line. No other text.
First line: say, then one or two short sentences in British English that explain the picture.
Second line: title, then a short title. After that, draw exactly what was asked for.
Put words to show in "double quotes". Put commas between numbers. y points up and 0, 0 is the middle. Keep most things between -10 and 10.

Charts: bars "Mon" 3, "Tue" 5 / trend "2019" 3, "2020" 5 / pie "Rent" 40, "Food" 25 / points 1 2, 2 3.5
Graphs: plot sin(a*x) from -6 to 6 blue "label" / shade x^2 from 0 to 2 / axes "time (s)" "height (m)"
Diagrams: steps "Rain" -> "River" -> "Sea" / cycle "Egg" -> "Chick" -> "Hen" / link "Sun" -> "Sea" "heats" / timeline 1914 "War begins", 1918 "Armistice"
Tables: compare "" "Tea" "Coffee" and then row "Caffeine" "40 mg" "95 mg"
Shapes: circle x, y, radius red "Sun" / ring x, y, radius / box x, y, width, height / line x1, y1, x2, y2 / arrow x1, y1, x2, y2 / polygon x1, y1, x2, y2, x3, y3 / text x, y "words" / curve cos(s), sin(s) for s from 0 to 2*pi / repeat i from 1 to 8: circle i, 0, 0.3
Moving: t is the time in seconds. Anything with t in it moves, such as circle 5*cos(t), 5*sin(t), 1
Controls: slider speed 0 to 3 start 1 "Speed" makes a number called speed to use in formulas / let a = t*speed / readout "Area" pi*r^2 "cm²"
Colours: red orange yellow green teal blue purple pink brown grey white black
""".trim()

/**
 * Asks the model for a picture.
 *
 * @param before The exchange before, when the request is about it. For a change, the one that made the picture.
 * @param showing The source of the picture to change.
 * @param notes Anything worth knowing, such as a memory or a short passage. It is dropped when there is no room.
 */
internal fun picturePrompt(id: Long, request: String, before: Exchange? = null, showing: String? = null, notes: String = ""): Prompt {
    if (showing != null) {
        val example = ChangeExamples.first()
        val examples = listOf(Exchange(0, example.request, example.source), Exchange(0, ask(example.change), example.changed))
        val current = Exchange(0, before?.request?.take(200) ?: "Draw a picture", showing)
        return fitting(id, listOf(examples + current, listOf(current)), ask(request))
    }
    val examples = examplesFor(request).map { it.asExchange() }
    val about = before?.let { "We were talking about this. I asked: ${it.request.take(200)}\nYou said: ${it.reply.take(600)}\n\n" }.orEmpty()
    val message = about + request
    val full = if (notes.isBlank()) message else "Use these facts if they help:\n$notes\n\n$message"
    return fitting(id, listOf(examples, examples.takeLast(1)), full, message)
}

private fun ask(change: String) = "$change\nWrite the whole picture again with that change."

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
 * It ends at a closing code fence, and when the same lines come round again and again.
 */
class PictureEnd {
    private val line = StringBuilder()
    private val lines = ArrayList<String>()
    var finished = false
        private set

    /** Takes what the model wrote next, and returns the part of it that belongs to the picture. */
    fun filter(piece: String): String {
        if (finished) return ""
        piece.forEachIndexed { i, c ->
            if (c != '\n') line.append(c)
            else {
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
        lines += whole
        if (fence) return lines.size > 1 && lines.first().startsWith("```") || lines.count { it.startsWith("```") } > 1
        if (lines.size > MOST_LINES) return true
        // The same one to four lines, three times over.
        return (1..4).any { size -> lines.size >= size * 3 && (0 until size * 2).all { lines[lines.size - 1 - it] == lines[lines.size - 1 - it - size] } }
    }

    private companion object {
        const val MOST_LINES = 80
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
