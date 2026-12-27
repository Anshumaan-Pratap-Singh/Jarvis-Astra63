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
You are Saraswati, and you draw pictures for your owner. Answer only with lines of the picture language below, one command on each line, and no other text.
Line 1 is say, then one or two short sentences in British English that explain the picture. Line 2 is title and a short title. Then draw exactly what was asked for, with its main parts, each with its name. Leave out anything you are not sure is true.

Use the kind that fits the request:
How something works, or what causes or connects to what: link "Cause" -> "Effect" "how"
One step after another: steps "First" -> "Next" -> "Last". If it starts again: cycle "First" -> "Next" -> "Last"
Dates: timeline 1900 "What happened", 1950 "What happened next"
Comparing: compare "" "One" "Other" and on the next lines row "Size" "small" "big"
Amounts: bars "Name" 3, "Name" 5 "unit". Change over the years: trend. Shares of a whole: pie. Pairs: points 1 2, 2 3
A formula of x: plot formula from 0 to 10 blue "label". Also shade formula from 0 to 10, and axes "across" "up"
What something looks like, or how it moves: shapes

Shapes. x, y is the middle of the shape, y points up, and most pictures fit between -10 and 10. Give every shape its own place. What comes later goes on top.
circle x, y, radius red "Label"
ring x, y, radius
box x, y, width, height
line x1, y1, x2, y2
arrow x1, y1, x2, y2
polygon x1, y1, x2, y2, x3, y3
text x, y "words"
curve formula, formula for s from 0 to 10
repeat i from 1 to 8: circle 2*i, 0, 1
tree x, y, height, and in the same way person house car bus train bicycle boat plane rocket fish bird cat dog flower mountain cloud sun moon robot apple cup bulb computer

In 3D: the first line is space. Then z points up, and y points away.
ball x, y, z, radius blue "Label", and in the same way ring, cylinder and cone
rod x1, y1, z1, x2, y2, z2
box x, y, z, width, depth, height
note x, y, z "words"

Movement: t is the time in seconds, so any formula with t in it moves.
Control: slider name 1 to 10 start 5 "Label" "unit" makes a number to use in formulas. Also let name = formula, and readout "Label" formula "unit"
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
    val examples = examplesFor(request).map { Exchange(0, it.request + hintOf(it.source), it.source) }
    val about = before?.let { "We were talking about this. I asked: ${it.request.take(200)}\nYou said: ${it.reply.take(600)}\n\n" }.orEmpty()
    val message = about + request + hint(request)
    val full = if (notes.isBlank()) message else "Use these facts if they help:\n$notes\n\n$message"
    return fitting(id, listOf(examples, examples.takeLast(2), examples.takeLast(1)), full, message)
}

// ---- Hints ----

// A small model often picks shapes for everything, so the words of the request pick the kind for it.
private val kinds = listOf(
    "compare and row" to """\btable\b|\bcompar|\bversus\b|\bvs\b|\bdifference between\b|\bpros and cons\b""",
    "timeline" to """\btime ?line\b|\bhistory of\b|\blife of\b""",
    "pie" to """\bpie\b|\bshares?\b|\bpercentages?\b|\bproportions?\b|\bmade (?:up )?of\b""",
    "cycle" to """\bcycles?\b""",
    "steps" to """\bflow ?chart\b|\bsteps?\b|\bstages?\b|\bprocess\b|\bstrokes\b|\brecipe\b|\border of\b|\bis made\b|\bbecomes?\b""",
    "trend" to """\bsince (?:the )?\d{4}|\bover the (?:years|last|past)\b|\bhas (?:changed|grown|risen|fallen)\b""",
    "bars" to """\bbars?\b|\bcharts?\b|\bhistogram\b|\b(?:big|larg|long|tall|high|fast|heavi|old|rich|deep|small|hott|cold)est\b|\bmost\b|\bchances? of (?:each|every)\b|\b(?:each|every|per) (?:month|day|year|week|country)\b""",
    "plot" to """\bplot\b|\bgraph\b|\bcurves?\b|\bover time\b|\bslope\b|\btangent\b|\bderivative\b|\bintegral\b|\bfunction\b|\bwaves?\b|\bdistribution\b|\bdeviation\b|\bvariance\b|\bchances?\b|\bprobability\b|\binterest\b|\bdecay\b|\bgrowth\b|\bx (?:squared|cubed)\b|\bsine\b""",
    "link" to """\bdiagram\b|\bexplain\b|\bfood (?:chain|web)\b|\bfamily tree\b|\bmind ?map\b|\b(?:how|why) .+ (?:works?|connects?|happens?|pumps?|powers?|causes?|spreads?|gets?|travels?|affects?|helps?|makes?|knows?)\b""",
).map { (kind, words) -> kind to Regex(words, RegexOption.IGNORE_CASE) }
private val solid = Regex("""\b(?:3|three)[- ]?d\b|\bthree[- ]dimension|\bmolecules?\b|\batoms?\b|\borbit|\bplanets?\b|\bmoons?\b|\bcrystal|\blattice\b|\bcells?\b|\bsolids?\b|\bspheres?\b|\bcubes?\b|\bglobe\b|\bnucleus\b|\bcompounds?\b""", RegexOption.IGNORE_CASE)
private val moving = Regex("""\b(?:animat|mov(?!i)|turn|roll|driv|bounc|spin|swing|fly|fall|going round|goes round|swim|thrown?|simulat|rotat|orbit|spread|run(?:s|ning)\b|blink|puls|beat)""", RegexOption.IGNORE_CASE)
private val slid = Regex("""\bsliders?\b|\blet me (?:change|move|control|set|pick|vary)\b|\b(?:when|as|if) i (?:change|move|vary|increase)\b|\bi can (?:move|change|drag|control)\b""", RegexOption.IGNORE_CASE)

/** Which commands to reach for, such as "(Use link.)", judged by the words of the request. */
internal fun hint(request: String): String {
    val kind = kinds.firstOrNull { it.second.containsMatchIn(request) }?.first
    val things = Regex("""\p{L}+""").findAll(request.lowercase()).map { it.value.removeSuffix("s") }.filter { standing(it) != null }.distinct().take(3).toList()
    return hint(kind ?: if (solid.containsMatchIn(request) && !wantsFlat(request)) "space and ball" else if (things.isEmpty()) "shapes" else things.listed() + " and shapes", moving.containsMatchIn(request) && kind !in setOf("link", "steps", "cycle", "bars", "timeline"), slid.containsMatchIn(request))
}

/** The same for a picture that is there, so that the examples show what a hint means. */
private fun hintOf(source: String): String {
    val commands = source.lines().map { it.substringBefore(' ') }.toSet()
    val kind = listOf("link", "steps", "cycle", "timeline", "bars", "trend", "pie", "plot").firstOrNull { it in commands } ?: if ("compare" in commands) "compare and row" else if ("space" in commands) "space and ball"
        else commands.filter { standing(it) != null }.take(3).let { if (it.isEmpty()) "shapes" else it.listed() + " and shapes" }
    return hint(kind, time.containsMatchIn(source.lines().filterNot { it.startsWith("say") || it.startsWith("title") }.joinToString("\n")), "slider" in commands)
}

private val time = Regex("""(?<![\p{L}\d_"])t(?![\p{L}\d_"])""")

private fun hint(kind: String, moves: Boolean, slides: Boolean) =
    "\n(Use $kind.${if (moves) " Make it move with t." else ""}${if (slides) " Give it a slider." else ""})"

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
        // "line 0, -5, 10, -35", then -40, then -45 and so on for ever.
        if (lines.size >= SAME_SHAPE && lines.takeLast(SAME_SHAPE).map { numbers.replace(it, "0") }.distinct().size == 1) return true
        // The same one to four lines, three times over.
        return (1..4).any { size -> lines.size >= size * 3 && (0 until size * 2).all { lines[lines.size - 1 - it] == lines[lines.size - 1 - it - size] } }
    }

    private companion object {
        const val MOST_LINES = 80
        const val LONGEST_LINE = 800
        const val SAME_SHAPE = 16
        val numbers = Regex("""-?\d+(?:\.\d+)?""")
        val colours = Regex("""\b(?:${inkNames.joinToString("|")}|gray|cyan|magenta)\b""")
    }
}

private val adding = Regex("""\b(?:add|another|second|also|as well|too|extra|more|both|compare|and an?)\b""", RegexOption.IGNORE_CASE)

/**
 * The changed picture as it is saved. Its numbers come first, so that it reads back the same. When the owner changes
 * the only curve, the new one takes the place of the old one.
 */
internal fun settled(source: String, before: String?, request: String): String {
    fun String.command() = substringBefore(' ').lowercase()
    var lines = source.lines().filter { it.isNotBlank() }
    val old = before?.lines()?.filter { it.command() == "plot" }?.singleOrNull()?.takeIf { '"' !in it }
    if (old != null && !adding.containsMatchIn(request) && lines.count { it.command() == "plot" } == 2) lines = lines - old
    return lines.sortedBy { listOf("say", "title", "slider", "let").indexOf(it.command()).let { rank -> if (rank < 0) 9 else rank } }.joinToString("\n")
}

/** Whether the picture is about facts that a reference could supply, such as dates, sizes or the parts of something. */
internal fun needsFacts(request: String): Boolean {
    val words = Regex("""\p{L}+""").findAll(request.lowercase()).map { stem(it.value) }.toSet()
    return listOf(Form.Bars, Form.Trend, Form.Share, Form.Dates, Form.Ring, Form.Table, Form.Links, Form.Steps).any { form -> words.any { it in form.words } } ||
        solid.containsMatchIn(request) || howSomething.containsMatchIn(request)
}

private val howSomething = Regex("""\b(?:how|why|what)\b|\b(?:structure|anatomy|parts|inside|layers|life|labell?ed|detailed)\b""", RegexOption.IGNORE_CASE)
private val figure = Regex("""\d+(?:[.,]\d+)*""")
private val withFigures = Regex("""^\s*(?:bars?|trend|pie|points|timeline|row)\b.*""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))

/**
 * Whether [source] shows several figures that are neither in what the owner said nor in what was looked up. The model
 * may remember them well or make them up, and nobody can tell which by looking.
 */
internal fun figuresFromMemory(source: String, known: String): Boolean {
    val given = figure.findAll(known).map { it.value.replace(",", "") }.toSet()
    // A chart made from a formula or a slider is not a claim about the world.
    val shown = withFigures.findAll(source).filterNot { Regex("""\bfor \w+ from\b""").containsMatchIn(it.value) }.flatMap { figure.findAll(it.value) }.map { it.value.replace(",", "") }.toList()
    return shown.count { it !in given } >= 3 && "\nslider" !in "\n$source"
}

private val notDrawn = Regex("""^\s*(?:say|title)\b.*$""", setOf(RegexOption.IGNORE_CASE, RegexOption.MULTILINE))

/** Whether two sources draw the same thing, whatever they say about it. */
internal fun drawsTheSame(one: String, other: String): Boolean {
    fun String.lines() = notDrawn.replace(this, "").lowercase().replace(Regex("""[^\S\n]+"""), "").split('\n').filter { it.isNotEmpty() }
    return one.lines() == other.lines()
}
