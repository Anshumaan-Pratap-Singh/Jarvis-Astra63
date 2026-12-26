package dev.jarvis.astra63.core.visual

import kotlin.math.abs

internal enum class Command(names: String) {
    Say("say speak spoken answer reply"), Title("title heading caption"), Slider("slider slide control input parameter param knob"),
    Let("let set var const define def variable constant"), View("view window viewport zoom bounds range"), Axes("axes axis grid"),
    Draw("circle"), Curve("curve parametric path trace orbit"), Repeat("repeat for loop foreach"),
    Plot("plot graph function"), Shade("shade area shaded"),
    Bars("bars bar barchart bargraph columns column histogram"), Trend("trend trends linechart linegraph series"),
    Pie("pie piechart donut doughnut"), Points("points scatter scatterplot"),
    Steps("steps process flow sequence flowchart stages"), Cycle("cycle lifecycle"), Link("link links connect edge"),
    Timeline("timeline history events"), Compare("compare comparison table versus vs"), Row("row rows"),
    Readout("readout show value display measure readouts"),
    Space("space 3d camera"), Flat("flat 2d"), Solid("cube"), Surface("surface"), Sculpture("sculpture"), Fractal("fractal"), Painting("painting film");

    val names = names.split(' ')
}

private val COMMANDS = Command.entries.flatMap { command -> command.names.map { it to command } }.toMap()

/** Every word that draws a shape, with the number of sides for the ones that need it. */
private val SHAPES: Map<String, Pair<Shape, Int>> = buildMap {
    fun put(shape: Shape, names: String, sides: Int = 0) { for (name in names.split(' ')) put(name, shape to sides) }
    put(Shape.Circle, "circle disc disk dot point ball sphere")
    put(Shape.Ring, "ring hoop")
    put(Shape.Ellipse, "ellipse oval")
    put(Shape.Box, "box rect rectangle square block")
    put(Shape.Line, "line polyline segment")
    put(Shape.Arrow, "arrow vector")
    put(Shape.Polygon, "polygon poly triangle quadrilateral shape")
    put(Shape.Text, "text label words write note letter")
    put(Shape.Arc, "arc")
    put(Shape.Wedge, "wedge sector")
    put(Shape.Star, "star")
    put(Shape.Heart, "heart")
    put(Shape.Sides, "pentagon", 5)
    put(Shape.Sides, "hexagon", 6)
    put(Shape.Sides, "octagon", 8)
    put(Shape.Gear, "gear cog cogwheel")
    put(Shape.Spring, "spring coil")
}

/** Words that always draw something solid. */
private val SOLIDS: Map<String, Solid> = buildMap {
    fun put(solid: Solid, names: String) { for (name in names.split(' ')) put(name, solid) }
    put(Solid.Block, "cube cuboid brick")
    put(Solid.Rod, "rod tube pipe stick pole beam")
    put(Solid.Cylinder, "cylinder")
    put(Solid.Cone, "cone")
    put(Solid.Torus, "torus")
    put(Solid.Pyramid, "pyramid")
    put(Solid.Patch, "face")
    put(Solid.Note, "note")
}

/** Words that draw something flat, or something solid when they have a z as well and the picture is in space. */
private val SOLID_TOO = mapOf(
    "ball" to Solid.Ball, "sphere" to Solid.Ball, "circle" to Solid.Ball, "dot" to Solid.Ball, "point" to Solid.Ball, "ring" to Solid.Ring, "hoop" to Solid.Ring,
    "disc" to Solid.Disc, "disk" to Solid.Disc, "block" to Solid.Block, "box" to Solid.Block, "line" to Solid.Rod, "segment" to Solid.Rod, "polyline" to Solid.Rod,
    "arrow" to Solid.Arrow, "vector" to Solid.Arrow, "polygon" to Solid.Patch, "triangle" to Solid.Patch, "text" to Solid.Note, "label" to Solid.Note, "write" to Solid.Note,
)

private val BEFORE_COMMANDS = setOf(
    "draw", "add", "create", "make", "put", "place", "show", "a", "an", "the", "diagram", "chart", "graph", "picture", "drawing", "image", "figure", "animate",
)
private val KINDS_OF_CHART = setOf("chart", "graph", "plot", "diagram")
private val FILLERS = setOf(
    "from", "to", "at", "radius", "centre", "center", "centred", "centered", "by", "of", "middle", "position", "and", "through", "via", "width", "height",
    "wide", "high", "tall", "long", "side", "sides", "teeth", "corners", "points", "start", "end", "between", "on", "is",
)
private val BULLET = Regex("^\\s*(?:>\\s*)*(?:[-*•‣▪–]\\s+|\\(?\\d{1,2}[.)]\\s+)?")
private val CALLED = Regex("\\W*(?:(?:the|a|an|solid|3d|red|blue|green|yellow|orange|purple)\\s+)*(cone|cylinder|tube|can|pyramid|torus|doughnut|donut|cube|box|cuboid|ball|sphere)\\W*", RegexOption.IGNORE_CASE)
private val BOLD_START = Regex("^(\\*\\*|__)(.+?)\\1")

/** Takes off what models put round a line: bullets, numbers, Markdown and a last full stop. */
internal fun cleanLine(raw: String): String {
    var line = raw.trim().replace("`", "")
    line = line.substring(BULLET.find(line)?.value?.length ?: 0)
    BOLD_START.find(line)?.let { line = it.groupValues[2] + line.substring(it.value.length) }
    return line.trim()
}

private inline fun outsideQuotes(line: String, act: (Int) -> Boolean) {
    var end = -1
    val quotes = tokens(line).filter { it.kind == Kind.Quote }.iterator()
    var next = if (quotes.hasNext()) quotes.next() else null
    for (i in line.indices) {
        if (next != null && i == next.start) { end = next.end; next = if (quotes.hasNext()) quotes.next() else null }
        if (i >= end && !act(i)) return
    }
}

/** Takes off a comment such as # the Sun. A colour such as #ff0000 stays. */
internal fun withoutComment(line: String): String {
    var cut = line.length
    outsideQuotes(line) { i ->
        val comment = (line[i] == '#' && (line.getOrNull(i + 1) == ' ' || i == 0)) || line.startsWith("//", i)
        if (comment) cut = i
        !comment
    }
    return line.substring(0, cut).trim()
}

/** Several commands on one line, with semicolons between them, or slashes when a command follows. */
internal fun splitCommands(line: String): List<String> {
    if (';' !in line && " / " !in line) return listOf(line)
    val parts = ArrayList<String>()
    var from = 0
    outsideQuotes(line) { i ->
        if (line[i] == ';' || line.startsWith(" / ", i) && findCommand(line.substring(i + 3).trim()) != null) { parts += line.substring(from, i).trim(); from = i + if (line[i] == ';') 1 else 3 }
        true
    }
    parts += line.substring(from).trim()
    return parts.filter { it.isNotEmpty() }
}

/** The command that starts [line] and what follows it, or null when it is something else. */
internal class Found(val command: Command, val word: String, val rest: String)

private val FIRST_WORD = Regex("^([23][dD](?![\\p{L}\\d])|[\\p{L}]+)(?=[^\\p{L}\\d_]|\\d|$)")

internal fun findCommand(line: String): Found? {
    var rest = line
    repeat(3) {
        val word = FIRST_WORD.find(rest)?.value?.lowercase() ?: return null
        val after = rest.substring(word.length)
        val next = FIRST_WORD.find(after.trimStart())?.value?.lowercase()
        // A name that happens to look like a command: value = 3.
        val named = after.trimStart().let { it.startsWith("=") && !it.startsWith("==") || it.startsWith(":=") }
        if (word in BEFORE_COMMANDS && next != null && (next in COMMANDS || next in SHAPES || next in SOLIDS || next in BEFORE_COMMANDS || next == "y")) {
            rest = after.trimStart()
            return@repeat
        }
        if (word == "y" && named) return Found(Command.Plot, "plot", rest)
        if (named && word !in setOf("say", "title")) return null
        if (word == "line" && next in KINDS_OF_CHART) return Found(Command.Trend, word, after.trimStart().substring(next!!.length))
        // An arrow between two boxes, not one drawn from numbers.
        if (word == "arrow" && tokens(after).let { all -> all.any { it.sign("->") } && all.none { it.kind == Kind.Number } }) return Found(Command.Link, word, after)
        if (word == "loop" && '"' in after && "->" in after) return Found(Command.Cycle, word, after)
        if (word == "diagram" && tokens(after).any { it.sign("->") }) return Found(Command.Steps, word, after)
        if (word == "chart") return Found(Command.Bars, word, after)
        val command = if (word in SOLIDS) Command.Solid else COMMANDS[word] ?: if (word in SHAPES) Command.Draw else return null
        val body = after.trimStart().let { if (it.startsWith(":") || it.startsWith("=")) it.substring(1) else it }.trimStart()
        if (next in KINDS_OF_CHART && command in setOf(Command.Bars, Command.Pie, Command.Points, Command.Steps)) {
            return Found(command, word, body.substring(next!!.length).trimStart(' ', ':'))
        }
        return Found(command, word, body)
    }
    return null
}

/** What a formula runs over: from 0 to 5, for s from 0 to 5 step 1, 0 <= x <= 5 or [0, 5]. */
private class Span(val name: String?, val from: Node, val to: Node, val step: Node?)

private val SIZES = setOf("x", "y", "z", "r", "radius", "w", "h", "d", "width", "height", "depth", "x1", "y1", "z1", "x2", "y2", "z2")

private val SPAN_WORDS = arrayOf("for", "over", "on", "where", "from", "between", "across", "in", "as")

/** Reads one cleaned line. [known] are the names that earlier lines explained, and [space] is whether the picture is in three dimensions. Throws [Puzzled] with a reason. */
internal class LineReader(private val line: String, private val known: Set<String>, private val space: Boolean = false) {
    private var text = line
    private var tokens = emptyList<Token>()

    fun read(): List<Item> = read(line, emptyList())

    private fun read(line: String, loops: List<Loop>): List<Item> {
        readyMade(line)?.let { lines -> return lines.flatMap { read(it, loops) } }
        val found = findCommand(line)
        if (found == null) {
            text = line
            tokens = tokens(line)
            if (tokens.getOrNull(1)?.sign("=") == true || tokens.getOrNull(1)?.sign("(") == true && tokens.any { it.sign("=") }) return lets()
            throw Puzzled(notACommand(line))
        }
        text = found.rest
        tokens = tokens(text)
        if (loops.isNotEmpty() && found.command !in setOf(Command.Draw, Command.Solid, Command.Surface, Command.Curve, Command.Plot, Command.Shade, Command.Repeat)) {
            throw Puzzled("repeat works with shapes, curves and plots, not with ${found.word}")
        }
        return when (found.command) {
            Command.Say -> listOf(SayItem(unquoted(text)))
            Command.Title -> listOf(TitleItem(unquoted(text).trimEnd('.')))
            Command.Slider -> listOf(slider())
            Command.Let -> lets()
            Command.View -> listOf(view())
            Command.Axes -> listOf(axes())
            Command.Draw -> listOf(solidToo(found.word, loops) ?: SHAPES.getValue(found.word).let { (shape, sides) -> shape(shape, sides, found.word, loops) })
            Command.Space -> listOf(space())
            Command.Flat -> listOf(FlatItem)
            Command.Solid -> listOf(solid(SOLIDS.getValue(found.word), loops) ?: throw Puzzled(SOLIDS.getValue(found.word).help))
            Command.Surface -> listOf(surface(loops))
            Command.Curve -> listOf(curve(loops))
            Command.Sculpture -> listOf(sculpture())
            Command.Fractal -> listOf(FractalItem(FractalKind.of(text) ?: throw Puzzled("fractal needs a name such as mandelbrot, julia or koch snowflake")))
            Command.Painting -> {
                val told = tokens.filter { it.kind == Kind.Quote }
                listOf(PaintingItem(told.firstOrNull()?.let { Paintings.find(it.text) } ?: throw Puzzled("there is no image of that name"), told.getOrNull(1)?.text.orEmpty()))
            }
            Command.Repeat -> repeated(found.rest, loops)
            Command.Plot, Command.Shade -> if (tokens.firstOrNull()?.word("z") == true && tokens.getOrNull(1)?.sign("=") == true) listOf(surface(loops)) else plots(found.command == Command.Shade, loops)
            Command.Bars -> listOf(chart(Chart.Bars))
            Command.Trend -> listOf(chart(Chart.Trend))
            Command.Pie -> listOf(chart(Chart.Pie))
            Command.Points -> listOf(points())
            Command.Steps, Command.Cycle -> listOf(steps(found.command == Command.Cycle))
            Command.Link -> links()
            Command.Timeline -> listOf(timeline())
            Command.Compare -> listOf(CompareItem(cells().map { it.plain }.ifEmpty { throw Puzzled("compare needs the things to compare, such as compare \"\" \"Tea\" \"Coffee\"") }))
            Command.Row -> listOf(RowItem(cells().ifEmpty { throw Puzzled("row needs a name and a value for each column, such as row \"Caffeine\" \"40 mg\" \"95 mg\"") }))
            Command.Readout -> listOf(readout())
        }
    }

    private fun notACommand(line: String): String {
        val word = tokens(line).firstOrNull()?.text.orEmpty()
        val near = (COMMANDS.keys + SHAPES.keys + SOLIDS.keys).filter { it.length > 2 }.minByOrNull { distance(it, word.lowercase()) }
        if (near != null && word.length > 2 && distance(near, word.lowercase()) <= 2) return "“$word” is not a command. Did you mean $near?"
        return "a line starts with a command such as circle, line, text, plot, bars, steps or link. Words to speak belong in the say line"
    }

    private fun raw(from: Token?, to: Token? = null) = if (from == null) "" else text.substring(from.start, to?.end ?: text.length).trim()
    private fun raw(some: List<Token>) = if (some.isEmpty()) "" else raw(some.first(), some.last()).trim(' ', ',', ':', ';')
    private fun label(text: String) = Label.of(text, known)

    private fun unquoted(words: String): String {
        val all = words.trim()
        val quotes = tokens(all).filter { it.kind == Kind.Quote }
        return if (quotes.size == 1 && quotes[0].start == 0 && quotes[0].end >= all.trimEnd('.').length) quotes[0].text else all
    }

    // Names

    private fun lets(): List<Item> {
        val r = FormulaReader(tokens, known)
        val found = ArrayList<Item>()
        val help = "let needs a name and a formula, such as let a = 2*t"
        while (!r.done) {
            if (r.peek().sign(",")) r.at++
            val name = r.peek()
            if (name.kind != Kind.Word) throw Puzzled(help)
            r.at++
            val inputs = ArrayList<String>()
            if (r.peek().sign("(")) {
                r.at++
                while (!r.done && !r.peek().sign(")")) { if (r.peek().kind == Kind.Word) inputs += plainName(r.peek().text); r.at++ }
                r.at++
                if (inputs.size > 6) throw Puzzled(help)
            }
            if (r.peek().sign("=") || r.peek().word("be", "is")) r.at++ else if (inputs.isNotEmpty()) throw Puzzled(help)
            if (r.done) throw Puzzled(help)
            val body = r.read()
            found += LetItem(Binder.Let(plainName(name.text), inputs, body))
            // What is left may be a unit, as in let v = 3 m/s, or another name.
            val left = r.peek()
            if (left.sign(",") && r.peek(1).kind == Kind.Word) continue
            if (left.kind == Kind.Sign && !left.sign(",", ".") || left.kind == Kind.Number) throw Puzzled("the formula stops making sense at “${raw(left)}”")
            break
        }
        return found.ifEmpty { throw Puzzled(help) }
    }

    private fun slider(): SliderItem {
        val help = "slider needs a name, two numbers and where it starts, such as slider speed 0 to 3 start 1 \"Speed\""
        val r = FormulaReader(tokens, emptySet())
        var name: String? = null
        val words = ArrayList<String>()
        val numbers = ArrayList<Double>()
        val named = HashMap<String, Double>()
        fun number(): Double = Binder(emptyMap()).let { b -> try { b.bind(r.read()).takeIf { it.fixed }?.at(DoubleArray(1)) } catch (e: Missing) { null } }
            ?: throw Puzzled("a slider’s range must be plain numbers, such as 0 to 3")
        while (!r.done) {
            val next = r.peek()
            val lower = next.text.lowercase()
            when {
                next.kind == Kind.Quote -> { words += next.text; r.at++ }
                next.kind == Kind.Number || next.sign("-", "+") && r.peek(1).kind == Kind.Number -> numbers += number()
                next.kind != Kind.Word -> r.at++
                name == null && numbers.isEmpty() && words.isEmpty() && lower !in setOf("from", "to", "between") -> { name = next.text; r.at++ }
                lower in setOf("start", "starting", "starts", "default", "value", "initial", "initially", "begin", "at", "min", "max", "minimum", "maximum", "step", "steps") -> {
                    r.at++
                    while (r.peek().sign("=", ":") || r.peek().word("at", "from", "of", "value")) r.at++
                    if (!r.done) named[lower.take(3)] = number()
                }
                lower in setOf("from", "to", "label", "unit", "units", "in", "by", "between", "and", "range", "is", "called") -> r.at++
                isConstant(next.text) || isFunction(next.text) -> numbers += number()
                else -> { r.at++; if (words.isNotEmpty() || numbers.size > 1) words += next.text }
            }
        }
        val title = words.getOrNull(0)
        val id = plainName(name ?: title?.replace(Regex("[^\\p{L}\\d]+"), "").orEmpty())
        if (id.isEmpty() || !isLetter(id[0])) throw Puzzled(help)
        val from = named["min"] ?: numbers.getOrNull(0) ?: throw Puzzled(help)
        val to = named["max"] ?: numbers.getOrNull(if ("min" in named) 0 else 1) ?: throw Puzzled(help)
        val low = minOf(from, to)
        val high = maxOf(from, to)
        if (!(high - low > 0) || high - low > 1e12 || abs(low) > 1e12) throw Puzzled("a slider’s two ends must be different numbers")
        val given = named["sta"] ?: named["def"] ?: named["val"] ?: named["ini"] ?: named["beg"] ?: named["at"] ?: numbers.getOrNull(2)
        val whole = low == Math.rint(low) && high == Math.rint(high) && (given ?: low).let { it == Math.rint(it) }
        val counts = whole && (id.lowercase() in setOf("n", "k", "m", "count", "number", "step", "stage", "steps", "sides", "teeth", "terms", "day", "year", "month") || high - low >= 20)
        val step = (named["ste"] ?: numbers.getOrNull(3))?.takeIf { it > 0 && it <= high - low } ?: if (counts) maxOf(1.0, niceStep((high - low) / 400)) else niceStep((high - low) / 60)
        val start = (given ?: (low + Math.rint((high - low) / 2 / step) * step)).coerceIn(low, high)
        val label = title?.ifEmpty { null } ?: plainName(name ?: id).let { spaced(name ?: it) }
        return SliderItem(Slider(id, label.replaceFirstChar { if (label.length > 1) it.uppercaseChar() else it }, low, high, start, step, words.getOrNull(1).orEmpty()))
    }

    /** launch_angle or launchAngle as words. */
    private fun spaced(name: String) = name.replace('_', ' ').replace(Regex("(\\p{Ll})(\\p{Lu})")) { it.groupValues[1] + " " + it.groupValues[2].lowercase() }.trim()

    // The plane

    private fun view(): ViewItem {
        for (spaces in listOf(false, true)) {
            val r = FormulaReader(tokens, known)
            r.spacesSeparate = spaces
            val numbers = ArrayList<Node>()
            var only: String? = null
            while (!r.done && numbers.size < 4) {
                val next = r.peek()
                when {
                    next.word("x", "y") -> { if (only == null && numbers.isEmpty()) only = next.text.lowercase(); r.at++ }
                    next.kind == Kind.Number || next.sign("-", "+") || next.sign("(") && !r.isTuple() -> numbers += r.read()
                    next.kind == Kind.Word && (plainName(next.text) in known || isConstant(next.text) || isFunction(next.text)) -> numbers += r.read()
                    else -> r.at++
                }
            }
            if (numbers.size == 4) {
                val first = numbers[0] to numbers[1]
                val second = numbers[2] to numbers[3]
                return if (only == "y") ViewItem(second, first) else ViewItem(first, second)
            }
            if (numbers.size == 2) return if (only == "y") ViewItem(null, numbers[0] to numbers[1]) else ViewItem(numbers[0] to numbers[1], null)
        }
        throw Puzzled("view needs the left, right, bottom and top, such as view -10 to 10, -10 to 10")
    }

    private fun axes(): AxesItem {
        val quotes = tokens.filter { it.kind == Kind.Quote }.map { it.text }
        val names = quotes.ifEmpty { text.split(',', ';', '|').map { it.trim().removePrefix("x ").removePrefix("y ").removePrefix("x:").removePrefix("y:").trim(' ', '=', ':') } }
        return if (tokens.firstOrNull()?.word("y") == true && names.size == 1) AxesItem("", names[0]) else AxesItem(names.getOrElse(0) { "" }, names.getOrElse(1) { "" }, names.getOrElse(2) { "" })
    }

    /** Reads the options that any mark can have. */
    private inner class Style(private val r: FormulaReader) {
        var ink: Ink? = null
        var label: Label? = null
        var more: String? = null
        var size: Node? = null
        private var weight = 1f
        private var dashed = false
        private var hollow = false
        private var faint = false
        private var shown: Node? = null
        private var turn: Node? = null
        private val loose = ArrayList<Token>()

        fun look() = Look(ink, label ?: words(), size, weight, dashed, hollow, faint, shown, turn)

        /** Words that were not in quotes. */
        fun words() = if (loose.isEmpty()) null else label(loose.joinToString(" ") { it.text })
        fun keep(token: Token) { if (token.kind == Kind.Word) loose += token }

        private fun colour(token: Token) = COLOURS[token.text.lowercase()]?.takeIf { token.kind == Kind.Quote || plainName(token.text) !in known }

        private fun number(): Node {
            val spaces = r.spacesSeparate
            r.spacesSeparate = false
            return r.read().also { r.spacesSeparate = spaces }
        }

        fun take(): Boolean {
            val next = r.peek()
            if (next.kind == Kind.Quote) {
                r.at++
                if (label == null) label = label(next.text) else if (more == null) more = next.text
                return true
            }
            if (next.sign("#")) {
                val hex = text.substring(next.end).takeWhile { it.isLetterOrDigit() }
                r.at++
                while (r.peek().start < next.end + hex.length) r.at++
                ink = inkOf(hex) ?: ink
                return true
            }
            if (next.kind != Kind.Word) return false
            colour(next)?.let { ink = it; r.at++; return true }
            val word = next.text.lowercase()
            val named = r.peek(1).sign("=", ":")
            if (plainName(next.text) in known && !named) return false
            // if(a, b, c) is a number, and if a is a condition.
            if (word == "if" && r.peek(1).sign("(")) { r.at++; val chooses = r.isTuple(); r.at--; if (chooses) return false }
            fun value(): Boolean { r.at++; while (r.peek().sign("=", ":") || r.peek().word("of", "by", "at", "to")) r.at++; return !r.done }
            when (word) {
                "dashed", "dotted", "dash", "dashes" -> { dashed = true; r.at++ }
                "outline", "outlined", "hollow", "empty", "unfilled", "none" -> { hollow = true; r.at++ }
                "filled", "solid" -> r.at++
                "faint", "light", "pale", "transparent", "translucent", "faded", "lighter" -> { faint = true; r.at++ }
                "thick", "bold", "heavy", "thicker" -> { weight = 1.6f; r.at++ }
                "thin", "fine", "thinner" -> { weight = 0.5f; r.at++ }
                "big", "large", "huge" -> { size = Constant(24.0); r.at++ }
                "small", "tiny", "little" -> { size = Constant(13.0); r.at++ }
                "size", "fontsize" -> if (value()) size = number()
                "strokewidth", "thickness", "weight", "linewidth" -> if (value()) (number() as? Constant)?.let { weight = (it.value / 3).toFloat().coerceIn(0.4f, 3f) }
                "opacity", "alpha" -> if (!named) return false else if (value()) (number() as? Constant)?.let { faint = it.value < 0.65 }
                "when", "if", "while", "visible" -> if (value()) shown = number()
                "turn", "turned", "rotate", "rotated", "rotation", "angle", "tilt", "tilted", "spin", "spinning" -> if (value()) turn = when (val by = number()) {
                    // Nobody turns something by 90 radians.
                    is Constant -> if (abs(by.value) > 7) Constant(Math.toRadians(by.value)) else by
                    else -> by
                }
                "colour", "color", "fill", "stroke", "style" -> { value(); if (r.peek().kind == Kind.Quote) colour(r.peek())?.let { ink = it; r.at++ } }
                "label", "labelled", "labeled", "called", "named", "with", "saying", "name", "text", "in", "words", "title" -> { r.at++; while (r.peek().sign("=", ":")) r.at++ }
                else -> return false
            }
            return true
        }
    }

    private fun startsNumber(r: FormulaReader, needed: Boolean): Boolean {
        val next = r.peek()
        if (next.kind == Kind.Number || next.sign("-", "+", "(", "|", "[")) return true
        if (next.kind != Kind.Word) return false
        val name = plainName(next.text)
        return isFunction(name) || isConstant(name) || name in known || name == "if" || name.length == 1 && name[0].code < 0x2000 || needed && next.text.lowercase() !in FILLERS || r.peek(1).sign("(") && !r.peek(1).spaced
    }

    private fun place(shape: Shape, key: String): Int? {
        val of = shape.least
        return when (key.lowercase()) {
            "x", "cx", "x1" -> 0
            "y", "cy", "y1" -> 1
            "r", "radius", "w", "width", "x2", "rx", "side" -> if (shape == Shape.Text) null else 2
            "h", "height", "y2", "ry", "teeth", "points", "tips" -> if (shape == Shape.Text || shape == Shape.Circle || shape == Shape.Ring) null else 3
            "start", "from" -> if (of == 5) 3 else null
            "end", "to" -> if (of == 5) 4 else null
            else -> Regex("([xy])(\\d{1,2})").matchEntire(key.lowercase())?.takeIf { of >= 4 || shape == Shape.Polygon }
                ?.let { (it.groupValues[2].toInt() - 1) * 2 + if (it.groupValues[1] == "y") 1 else 0 }
        }
    }

    private fun shape(kind: Shape, sides: Int, word: String, loops: List<Loop>): Item {
        var trouble: Puzzled? = null
        // A triangle or square with one size is the regular one.
        for (spaces in if (tokens.any { it.sign(",") }) listOf(false, true) else listOf(true, false)) try {
            val r = FormulaReader(tokens, known)
            r.spacesSeparate = spaces
            val style = Style(r)
            val numbers = numbers(r, style, kind)
            val item = shape(kind, sides, word, numbers, style, loops)
            if (item != null) return item
        } catch (e: Puzzled) { trouble = trouble ?: e }
        // One number too many, such as a thickness, is left out.
        if (trouble == null && kind in setOf(Shape.Line, Shape.Arrow, Shape.Polygon)) {
            val r = FormulaReader(tokens, known)
            val style = Style(r)
            val numbers = numbers(r, style, kind)
            if (numbers.size > kind.least) shape(kind, sides, word, numbers.dropLast(1), style, loops)?.let { return it }
        }
        throw Puzzled(trouble?.message?.let { "$it. ${kind.help}" } ?: kind.help)
    }

    private fun numbers(r: FormulaReader, style: Style, kind: Shape): List<Node> {
        val given = ArrayList<Node>()
        val named = HashMap<Int, Node>()
        while (!r.done) {
            val next = r.peek()
            val key = if (next.kind == Kind.Word && r.peek(1).sign("=", ":")) place(kind, next.text) else null
            when {
                key != null -> { r.at += 2; named[key] = r.read() }
                next.sign("(", "[") && r.isTuple() -> r.at++
                next.kind == Kind.Sign && !next.sign("-", "+", "(", "|", "#", "[") -> r.at++
                kind == Shape.Text && given.size + named.size >= 2 && next.kind == Kind.Word && tokens.none { it.kind == Kind.Quote } && !startsNumber(r, false) -> {
                    style.label = bareWords(r, style)
                    return places(given, named)
                }
                style.take() -> {}
                given.size + named.size < kind.most && startsNumber(r, given.size + named.size < kind.least) -> given += r.read()
                next.word(*FILLERS.toTypedArray()) -> r.at++
                else -> { style.keep(next); r.at++ }
            }
        }
        return places(given, named)
    }

    private fun places(given: List<Node>, named: Map<Int, Node>): List<Node> {
        if (named.isEmpty()) return given
        val rest = given.iterator()
        val all = ArrayList<Node>()
        while (true) all += named[all.size] ?: if (rest.hasNext()) rest.next() else return all
    }

    /** The words of text 0, 3 Hello there, with a colour at the end taken off. */
    private fun bareWords(r: FormulaReader, style: Style): Label {
        var last = tokens.size
        while (last > r.at + 1) { style.ink = COLOURS[tokens[last - 1].text.lowercase()] ?: break; last-- }
        return label(raw(tokens.subList(r.at, last))).also { r.at = tokens.size }
    }

    private fun shape(kind: Shape, sides: Int, word: String, numbers: List<Node>, style: Style, loops: List<Loop>): ShapeItem? {
        if (word == "triangle" && numbers.size == 3) return ShapeItem(Shape.Sides, numbers, style.look(), loops, 3)
        if (numbers.size < kind.least) return null
        return when (kind) {
            Shape.Line, Shape.Arrow, Shape.Polygon -> {
                if (numbers.size % 2 == 1) return null
                val corners = if (kind == Shape.Polygon) withoutRepeats(numbers) else numbers
                if (corners.size < kind.least) null else ShapeItem(kind, corners, style.look(), loops)
            }
            Shape.Box -> {
                val flat = numbers.size > 3 && numbers.subList(2, 4).any { it is Constant && it.value == 0.0 }
                // A box without a height is more likely two corners, which make a line.
                if (flat && numbers.subList(0, 4).all { it is Constant }) ShapeItem(Shape.Line, numbers.take(4), style.look(), loops) else ShapeItem(kind, numbers, style.look(), loops)
            }
            Shape.Text -> {
                val third = numbers.getOrNull(2)
                val look = style.look()
                when {
                    look.label != null -> ShapeItem(kind, numbers.take(2), Look(look.ink, look.label, look.size ?: third, look.weight, faint = look.faint, shown = look.shown), loops)
                    third != null -> ShapeItem(kind, numbers.take(2), Look(look.ink, Label(listOf(third)), look.size, look.weight, faint = look.faint, shown = look.shown), loops)
                    else -> null
                }
            }
            else -> ShapeItem(kind, numbers, style.look(), loops, sides)
        }
    }

    /** A polygon's corners up to where it closes or starts to repeat itself. */
    private fun withoutRepeats(numbers: List<Node>): List<Node> {
        if (numbers.any { it !is Constant }) return numbers
        val corners = numbers.chunked(2) { (x, y) -> (x as Constant).value to (y as Constant).value }
        val kept = LinkedHashSet<Pair<Double, Double>>()
        for (corner in corners) if (!kept.add(corner) && corner == kept.first() && kept.size > 2) break
        return kept.flatMap { listOf(Constant(it.first), Constant(it.second)) }
    }

    private fun span(r: FormulaReader): Span? {
        val start = r.at
        val told = r.peek().word("for", "over", "on", "where", "across", "as")
        if (told) r.at++
        var name: String? = null
        val next = r.peek()
        val after = r.peek(1)
        if (next.kind == Kind.Word && !next.word("from", "between", "range") && (after.word("from", "in", "between", "goes", "runs", "is") || after.sign("=", ":") || told && (after.kind == Kind.Number || after.sign("-")))) {
            name = plainName(next.text)
            r.at++
            while (r.peek().word("goes", "runs", "from", "in", "is", "range") || r.peek().sign("=", ":")) r.at++
        }
        while (r.peek().word("from", "between", "range", "x")) r.at++
        val bracket = r.peek().sign("(", "[") && r.isTuple()
        if (bracket) r.at++
        if (r.done || r.peek().kind == Kind.Quote) { r.at = start; return null }
        val from = r.read()
        // 0 <= s <= 5 and between 0 and 5
        if (from is Call && from.name == "and") {
            val (a, b) = from.of
            if (a is Call && b is Call && a.name in setOf("<", "<=") && b.name in setOf("<", "<=")) return Span((b.of[0] as? Name)?.name ?: name, a.of[0], b.of[1], null)
            return Span(name, a, b, null)
        }
        if (!(r.peek().sign(",", "..", "->", "-") || r.peek().word("to", "until", "till", "through"))) { r.at = start; return null }
        while (r.peek().sign(",", "..", "->") || r.peek().word("to", "until", "till", "through")) r.at++
        if (r.done) { r.at = start; return null }
        val to = r.read()
        if (bracket && r.peek().sign(")", "]")) r.at++
        var step: Node? = null
        if (r.peek().word("step", "by", "steps") || r.peek().sign(",") && r.peek(1).word("step")) {
            while (r.peek().word("step", "by", "steps", "of") || r.peek().sign(",", "=")) r.at++
            if (!r.done) step = r.read()
        }
        return Span(name, from, to, step)
    }

    private fun spanNext(r: FormulaReader): Boolean {
        val next = r.peek()
        if (next.word(*SPAN_WORDS)) return !next.word("as", "in", "where") || r.peek(1).kind == Kind.Word && r.peek(2).word("from")
        if (next.sign("[") || next.sign("(") && r.isTuple()) return true
        return next.kind == Kind.Word && (r.peek(1).word("from") || r.peek(1).sign("=")) && !next.word("colour", "color", "size", "label", "fill")
    }

    private fun curve(loops: List<Loop>): Item {
        val help = "curve needs two formulas and where they run, such as curve 3*cos(s), 2*sin(s) for s from 0 to 2*pi"
        val r = FormulaReader(tokens, known)
        val style = Style(r)
        val sums = ArrayList<Node>()
        var span: Span? = null
        while (!r.done) {
            val next = r.peek()
            when {
                sums.isEmpty() && next.sign("(", "[") && r.isTuple() -> r.at++
                (sums.size < 2 || next.word("z")) && next.kind == Kind.Word && (r.peek(1).sign("=")) -> r.at += 2
                sums.isNotEmpty() && span == null && spanNext(r) && !(sums.size == 1 && next.sign("(")) -> span = span(r) ?: run { r.at++; null }
                next.kind == Kind.Sign && !next.sign("-", "+", "(", "|", "#", "[") -> r.at++
                sums.isNotEmpty() && style.take() -> {}
                sums.size < 2 -> sums += r.read()
                // A third formula makes it a path in space.
                sums.size == 2 && span == null && r.at > 0 && tokens[r.at - 1].sign(",") && startsNumber(r, needed = false) -> sums += r.read()
                else -> { style.keep(next); r.at++ }
            }
        }
        // One formula is a graph.
        if (sums.size == 1) return PlotItem(sums[0], false, null, span?.name, span?.from, span?.to, style.look(), loops)
        if (sums.isEmpty()) throw Puzzled(help)
        val z = sums.getOrNull(2)?.takeIf { space || it !is Constant }
        return CurveItem(sums[0], sums[1], span?.name, span?.from, span?.to, style.look(), loops, z)
    }

    // Space

    private fun space(): SpaceItem {
        val r = FormulaReader(tokens, known)
        var turn: Node? = null; var tilt: Node? = null; var zoom: Node? = null
        var spins = false
        fun angle(): Node { while (r.peek().sign("=", ":") || r.peek().word("by", "of", "at")) r.at++; return when (val by = r.read()) { is Constant -> if (abs(by.value) > 3.2) Constant(Math.toRadians(by.value)) else by; else -> by } }
        while (!r.done) {
            val next = r.peek()
            r.at++
            if (next.word("spin", "spins", "spinning", "turning")) spins = true
            else if (!r.done && next.word("turn", "turned", "rotate")) turn = angle()
            else if (!r.done && next.word("tilt", "tilted", "above")) tilt = angle()
            else if (!r.done && next.word("zoom", "closer")) zoom = r.read()
        }
        return SpaceItem(turn, tilt, zoom, spins)
    }

    /** A shape whose numbers say that it is in space, or null for a flat one. */
    private fun solidToo(word: String, loops: List<Loop>): SolidItem? {
        val kind = SOLID_TOO[word] ?: return null
        if (!space && word != "ball" && word != "sphere") return null
        val found = try { solid(kind, loops) } catch (e: Puzzled) { null } ?: return null
        return found.takeIf { found.of.size >= if (!space || word == "circle") 4 else 0 }
    }

    /** Something solid, or null when there are too few numbers for it. */
    private fun solid(kind: Solid, loops: List<Loop>): SolidItem? {
        var trouble: Puzzled? = null
        for (spaces in if (tokens.any { it.sign(",") }) listOf(false, true) else listOf(true, false)) try {
            val r = FormulaReader(tokens, known)
            r.spacesSeparate = spaces
            val style = Style(r)
            val given = ArrayList<Node>()
            while (!r.done) {
                val next = r.peek()
                when {
                    next.sign("(", "[") && r.isTuple() -> r.at++
                    next.kind == Kind.Sign && !next.sign("-", "+", "(", "|", "#", "[") -> r.at++
                    next.kind == Kind.Word && r.peek(1).sign("=", ":") && next.text.lowercase() in SIZES -> r.at += 2
                    style.take() -> {}
                    given.size < kind.most && startsNumber(r, given.size < kind.least) -> given += r.read()
                    next.word(*FILLERS.toTypedArray()) -> r.at++
                    else -> { style.keep(next); r.at++ }
                }
            }
            // The foot of a cone and so on may be left without a height, and a line one number too long is cut.
            val least = when (kind) { Solid.Cylinder, Solid.Cone, Solid.Pyramid -> 4; else -> kind.least }
            val usable = if (kind == Solid.Rod || kind == Solid.Arrow || kind == Solid.Patch) given.take(given.size / 3 * 3) else given
            if (usable.size < least || kind == Solid.Note && style.look().label == null) continue
            return named(SolidItem(kind, usable, style.look(), loops))
        } catch (e: Puzzled) { trouble = trouble ?: e }
        if (trouble != null) throw trouble
        return null
    }

    /**
     * Small models like to draw a ball and write "Cone" on it. A ball or a block that is called something else becomes
     * that, as large and in the same place.
     */
    private fun named(item: SolidItem): SolidItem {
        if (item.solid != Solid.Ball && item.solid != Solid.Block) return item
        val name = item.look.label?.plain?.let(CALLED::matchEntire)?.groupValues?.get(1)?.lowercase() ?: return item
        val (x, y, z) = item.of
        val ball = item.solid == Solid.Ball
        val r = item.of.getOrElse(3) { Constant(1.0) }
        fun times(a: Node, by: Double) = Call("*", listOf(a, Constant(by)))
        val half = if (ball) r else times(r, 0.5)
        val high = if (ball) times(r, 2.0) else item.of.getOrElse(5) { r }
        val foot = Call("+", listOf(z, times(high, -0.5)))
        val (kind, of) = when (name) {
            "cone" -> Solid.Cone to listOf(x, y, foot, half, high)
            "cylinder", "tube", "can" -> Solid.Cylinder to listOf(x, y, z, half, high)
            "pyramid" -> Solid.Pyramid to listOf(x, y, foot, times(half, 1.6), high)
            "torus", "doughnut", "donut" -> Solid.Torus to listOf(x, y, z, times(half, 0.7), times(half, 0.3))
            "cube", "box", "cuboid" -> if (ball) Solid.Block to listOf(x, y, z, times(r, 1.6), times(r, 1.6), times(r, 1.6)) else return item
            else -> if (ball) return item else Solid.Ball to listOf(x, y, z, half)
        }
        return SolidItem(kind, of, item.look, item.loops)
    }

    private fun sculpture(): SculptureItem {
        val found = dev.jarvis.astra63.core.visual.Sculpture.of(text) ?: throw Puzzled("sculpture needs a name such as klein bottle, trefoil knot or menger sponge")
        return SculptureItem(found, Look(ink = tokens.firstNotNullOfOrNull { token -> COLOURS[token.text.lowercase()].takeIf { token.kind == Kind.Word } }))
    }

    private fun surface(loops: List<Loop>): SurfaceItem {
        val help = "surface needs a formula of x and y, such as surface sin(x)*cos(y) from -3 to 3"
        val r = FormulaReader(tokens, known)
        val style = Style(r)
        var sum: Node? = null
        var written = ""
        val spans = ArrayList<Span>()
        while (!r.done) {
            val next = r.peek()
            when {
                sum == null && next.word("z") && r.peek(1).sign("=") -> r.at += 2
                sum == null && next.kind == Kind.Word && r.peek(1).sign("(") && r.peek(2).word("x") && tokens.drop(r.at).take(8).any { it.sign("=") } -> r.at += tokens.drop(r.at).indexOfFirst { it.sign("=") } + 1
                sum == null && startsNumber(r, needed = true) -> { val start = r.at; sum = r.read(); written = raw(tokens.subList(start, r.at)) }
                sum != null && spans.size < 2 && spanNext(r) -> span(r)?.let { spans += it } ?: r.at++
                sum != null && spans.size == 1 && next.word("and") -> r.at++
                next.kind == Kind.Sign && !next.sign("-", "+", "(", "|", "#", "[") -> r.at++
                sum != null && style.take() -> {}
                else -> { if (next.kind == Kind.Word && !next.word(*FILLERS.toTypedArray())) style.keep(next); r.at++ }
            }
        }
        val z = sum ?: throw Puzzled(help)
        val y = spans.firstOrNull { it.name == "y" } ?: spans.getOrNull(1) ?: spans.firstOrNull { it.name == null }
        val x = spans.firstOrNull { it.name != "y" && it !== y } ?: spans.firstOrNull { it.name != "y" } ?: y
        return SurfaceItem(z, x?.let { it.from to it.to }, (y ?: x)?.let { it.from to it.to }, style.look(), loops, written)
    }

    private fun plots(shade: Boolean, loops: List<Loop>): List<Item> {
        val help = if (shade) "shade needs a formula and where it runs, such as shade x^2 from 0 to 2" else "plot needs a formula of x, such as plot x^2 from -3 to 3"
        val r = FormulaReader(tokens, known)
        val drafts = ArrayList<Pair<Node, Style>>()
        var style = Style(r)
        var name: String? = null
        var span: Span? = null
        var ready = true
        while (!r.done) {
            val next = r.peek()
            when {
                next.sign(",") || shade && next.word("and", "between") -> {
                    r.at++
                    val following = r.peek()
                    // A new formula, unless the options of the last one go on.
                    if (startsNumber(r, needed = true) && COLOURS[following.text.lowercase()] == null || following.kind == Kind.Quote && r.peek(1).kind != Kind.End) ready = true
                }
                drafts.isNotEmpty() && span == null && spanNext(r) -> span = span(r) ?: run { r.at++; null }
                next.word("under", "below", "area", "the", "of", "curve") -> r.at++
                // y =, f(x) =
                ready && next.kind == Kind.Word && r.peek(1).sign("=") -> {
                    if (next.word("x")) throw Puzzled("a plot works out y from x. For an upright line use line 3, -10, 3, 10")
                    r.at += 2
                }
                ready && next.kind == Kind.Word && r.peek(1).sign("(") && r.peek(2).kind == Kind.Word && r.peek(3).sign(")") && r.peek(4).sign("=") -> {
                    name = plainName(r.peek(2).text)
                    r.at += 5
                }
                ready && next.kind == Kind.Quote -> { style = Style(r); style.take() }
                ready && startsNumber(r, needed = true) -> {
                    if (drafts.isNotEmpty() && drafts.last().second === style) style = Style(r)
                    drafts += r.read() to style
                    if (r.peek().word("to")) throw Puzzled("this is a range, not a formula. For what to show use view -5 to 5, 0 to 10")
                    ready = false
                }
                style.take() -> {}
                else -> { if (next.kind == Kind.Word && !next.word(*FILLERS.toTypedArray())) style.keep(next); r.at++ }
            }
            if (drafts.size > 12) throw Puzzled("that is too many plots on one line")
        }
        // plot sin(x), -6, 6
        if (span == null && drafts.size >= 3 && drafts.takeLast(2).all { it.first is Constant }) {
            span = Span(null, drafts[drafts.size - 2].first, drafts.last().first, null)
            repeat(2) { drafts.removeAt(drafts.size - 1) }
        }
        if (drafts.isEmpty()) throw Puzzled(help)
        name = span?.name ?: name
        if (shade) return listOf(PlotItem(drafts[0].first, true, drafts.getOrNull(1)?.first, name, span?.from, span?.to, drafts.last().second.look(), loops))
        return drafts.map { (y, look) -> PlotItem(y, false, null, name, span?.from, span?.to, look.look(), loops) }
    }

    // Repeating

    private fun repeated(rest: String, loops: List<Loop>): List<Item> {
        val help = "repeat needs a name, two numbers and a command, such as repeat i from 1 to 8: circle i, 0, 0.3"
        if (loops.size >= 2) throw Puzzled("only two repeats can go inside each other")
        val (head, body) = splitRepeat(rest) ?: throw Puzzled(help)
        if (body.isEmpty()) throw Puzzled(help)
        text = head
        tokens = tokens(head)
        val r = FormulaReader(tokens, known)
        val first = r.peek()
        val span = when {
            // repeat 8 times
            first.kind == Kind.Number && (tokens.size == 1 || r.peek(1).word("times")) -> Span("i", Constant(1.0), Constant(first.value), null)
            first.kind == Kind.Word && tokens.any { it.word("range") } -> {
                r.at = tokens.indexOfFirst { it.word("range") } + 1
                val ends = (FormulaReader(listOf(Token(Kind.Word, "max", 0, 0, false)) + tokens.drop(r.at), known).read() as? Call)?.of ?: throw Puzzled(help)
                Span(plainName(first.text), if (ends.size > 1) ends[0] else Constant(0.0), Call("-", listOf(ends[if (ends.size > 1) 1 else 0], Constant(1.0))), ends.getOrNull(2))
            }
            else -> {
                if (first.kind == Kind.Word && !r.peek(1).word("from", "in") && !r.peek(1).sign("=", ":") && !first.word("from")) {
                    // repeat i 1 to 8
                    r.at++
                    span(r)?.let { Span(plainName(first.text), it.from, it.to, it.step) }
                } else span(r)?.let { Span(it.name ?: "i", it.from, it.to, it.step) }
            }
        } ?: throw Puzzled(help)
        // Repeating for t means as time goes by, which happens anyway.
        if (span.name == "t" || span.name == "time") return splitCommands(body).flatMap { read(it, loops) }
        return splitCommands(body).flatMap { read(it, loops + Loop(span.name ?: "i", span.from, span.to, span.step)) }
    }

    // Charts

    /** 1,200 is one number after a label. */
    private fun withThousands(all: List<Token>): List<Token> {
        val merged = ArrayList<Token>()
        for (token in all) {
            val comma = merged.lastOrNull()
            val before = merged.getOrNull(merged.size - 2)
            if (token.kind == Kind.Number && token.text.length >= 3 && token.text.take(3).all { it.isDigit() } && (token.text.length == 3 || token.text[3] == '.') && !token.spaced &&
                comma?.sign(",") == true && !comma.spaced && before?.kind == Kind.Number && before.text.all { it.isDigit() || it == ',' } && before.text.substringAfterLast(',').length <= 3
            ) {
                repeat(2) { merged.removeAt(merged.size - 1) }
                merged += Token(Kind.Number, before.text + "," + token.text, before.start, token.end, before.spaced, (before.text.replace(",", "") + token.text).toDouble())
            } else merged += token
        }
        return merged
    }

    /** Cuts a list at its commas, and takes the brackets off pairs such as ("Mon", 3). */
    private fun chunks(all: List<Token>): List<List<Token>> {
        val found = ArrayList<List<Token>>()
        var chunk = ArrayList<Token>()
        val open = ArrayList<Boolean>()
        fun cut() { if (chunk.isNotEmpty()) found += chunk; chunk = ArrayList() }
        for ((i, token) in all.withIndex()) when {
            token.sign("(", "[", "{") -> {
                val off = !token.sign("(") || FormulaReader(all, known, i).isTuple() && all.getOrNull(i - 1)?.let { it.kind == Kind.Word && !token.spaced } != true
                open += off
                if (off) cut() else chunk += token
            }
            token.sign(")", "]", "}") -> if (open.removeLastOrNull() != false) cut() else chunk += token
            token.sign(",", ";", "|") && open.all { it } -> cut()
            // "Mon" 3 "Tue" 5
            token.kind == Kind.Quote && chunk.size > 1 && chunk[0].kind == Kind.Quote && all.getOrNull(i + 1)?.let { it.kind == Kind.Number || it.sign("-", "£", "$", "€") } == true -> { cut(); chunk += token }
            else -> chunk += token
        }
        cut()
        return found
    }

    private class Part(val label: String?, val value: Node?, val unit: String, val ink: Ink?)

    private fun part(chunk: List<Token>): Part {
        val list = chunk.dropWhile { it.sign(":", "=", "->", ".") }
        if (list.isEmpty()) return Part(null, null, "", null)
        val first = list[0]
        val mark = list.indexOfFirst { it.sign(":", "=", "->") }
        val numberAt = list.indices.firstOrNull { i -> list[i].kind == Kind.Number || list[i].sign("£", "$", "€", "¥", "-") && list.getOrNull(i + 1)?.let { it.kind == Kind.Number || it.sign("£", "$") } == true } ?: -1
        var label: String? = null
        val rest = when {
            first.kind == Kind.Quote -> { label = first.text; list.drop(1).dropWhile { it.sign(":", "=", "->") } }
            mark > 0 -> { label = raw(list.subList(0, mark)); list.drop(mark + 1) }
            // A year and its value.
            first.kind == Kind.Number && list.getOrNull(1)?.kind == Kind.Number -> { label = first.text; list.drop(1) }
            numberAt > 0 && !list.subList(0, numberAt).any { it.sign("*", "/", "+", "^", "(") } -> { label = raw(list.subList(0, numberAt)); list.drop(numberAt) }
            numberAt < 0 && first.kind == Kind.Word && list.none { it.kind == Kind.Sign } -> {
                val last = plainName(list.last().text)
                when {
                    list.size == 1 && last !in known -> { label = first.text; emptyList() }
                    list.size > 1 && last in known -> { label = raw(list.dropLast(1)); listOf(list.last()) }
                    list.size == 1 -> list
                    else -> { label = raw(list); emptyList() }
                }
            }
            else -> list
        }
        if (rest.isEmpty()) return Part(label, null, "", null)
        var unit = ""
        var at = 0
        val minus = rest[0].sign("-") && rest.getOrNull(1)?.sign("£", "$", "€", "¥") == true
        if (minus) at++
        if (rest[at].sign("£", "$", "€", "¥")) unit = rest[at++].text
        val number = rest.getOrNull(at) ?: return Part(label, null, "", null)
        var value: Node
        val after = rest.getOrNull(at + 1)
        val sole = after?.kind == Kind.Word && (text[after.start] == '°' || rest.size == at + 2 && plainName(after.text) !in known && !isFunction(after.text))
        if (number.kind == Kind.Number && (after?.sign("%") == true || sole)) { value = Constant(number.value); at++ }
        else FormulaReader(rest, known, at).let { value = it.read(); at = it.at }
        if (minus) value = Call("neg", listOf(value))
        var ink: Ink? = null
        val left = ArrayList<Token>()
        for (token in rest.drop(at)) {
            val colour = if (token.kind == Kind.Word || token.kind == Kind.Quote) COLOURS[token.text.lowercase()] else null
            when {
                colour != null -> ink = colour
                token.kind == Kind.Quote && label == null -> label = token.text
                token.word("unit", "units", "in", "colour", "color") || token.sign("=", ":", ".") -> {}
                else -> left += token
            }
        }
        if (left.isNotEmpty()) unit += if (left.size == 1 && left[0].kind == Kind.Quote) left[0].text else raw(left)
        return Part(label, value, unit, ink)
    }

    private fun chart(kind: Chart): Item {
        val word = kind.name.lowercase()
        val help = "$word needs a name and a number for each one, such as $word \"Mon\" 3, \"Tue\" 5"
        loopAt()?.let { at -> return chartFromFormula(kind, at) }
        val parts = chunks(withThousands(tokens)).map { part(it) }.filter { it.label != null || it.value != null }.toMutableList()
        var unit = parts.firstOrNull { it.value != null && it.unit.isNotEmpty() && (it.label != null || parts.any { other -> other.value == null }) }?.unit.orEmpty()
        val valued = parts.count { it.value != null }
        // One word at the end is what the numbers count.
        val last = parts.lastOrNull()
        if (last != null && last.value == null && parts.size > 2 && parts.count { it.label != null } == valued + 1 && last.label!!.length < 20) {
            unit = unit.ifEmpty { last.label }
            parts.removeAt(parts.size - 1)
        }
        val named = parts.count { it.label != null }
        val entries = if (named == valued && parts.any { it.value == null }) {
            // All the names and then all the numbers, or each name before its number.
            val inks = parts.filter { it.label != null }.map { it.ink }
            parts.mapNotNull { it.label }.zip(parts.mapNotNull { it.value }).mapIndexed { i, (name, value) -> Entry(label(name), value, inks[i]) }
        } else {
            parts.firstOrNull { it.value == null }?.let { throw Puzzled(if (valued == 0) help else "“${it.label}” has no number. $help") }
            parts.map { Entry((it.label ?: it.unit.ifEmpty { null })?.let(::label), it.value, it.ink) }
        }
        if (entries.isEmpty()) throw Puzzled(help)
        if (entries.size > MOST_ENTRIES) throw Puzzled("that is too many. Use at most $MOST_ENTRIES")
        return ChartItem(kind, entries, unit.take(LONGEST_UNIT), Look())
    }

    /** Where for k from 1 to 5 begins, when a chart is made by a formula. */
    private fun loopAt(): Int? = tokens.indices.firstOrNull { tokens[it].word("for") && tokens.getOrNull(it + 1)?.kind == Kind.Word }

    private fun chartFromFormula(kind: Chart, at: Int): Item {
        val r = FormulaReader(tokens, known, at)
        val span = span(r)
        if (span?.name == null) throw Puzzled("this chart needs a name and two numbers after for, such as bars k^2 for k from 1 to 5")
        val style = Style(r)
        while (!r.done) if (!style.take()) { style.keep(r.peek()); r.at++ }
        val sums = chunks(tokens.subList(0, at)).map { FormulaReader(it, known).read() }
        val loop = Loop(span.name, span.from, span.to, span.step)
        val look = style.look()
        if (kind == Chart.Points) {
            if (sums.size != 2) throw Puzzled("points needs two formulas before for, such as points i, random(i) for i from 1 to 20")
            return ChartItem(kind, listOf(Entry(null, sums[1], x = sums[0])), "", look, loop)
        }
        if (sums.size != 1) throw Puzzled("this chart needs one formula before for, such as bars k^2 for k from 1 to 5")
        return ChartItem(kind, listOf(Entry(null, sums[0])), look.label?.plain.orEmpty().take(LONGEST_UNIT), look, loop)
    }

    private fun points(): Item {
        val help = "points needs x and y for each point, such as points 1 2, 2 3.5, 3 5"
        loopAt()?.let { at -> return chartFromFormula(Chart.Points, at) }
        for (spaces in listOf(true, false)) try {
            val r = FormulaReader(tokens, known)
            r.spacesSeparate = spaces
            val style = Style(r)
            val entries = ArrayList<Entry>()
            var x: Node? = null
            while (!r.done) {
                val next = r.peek()
                when {
                    next.kind == Kind.Quote -> {
                        r.at++
                        val last = entries.lastOrNull()
                        if (last != null && last.label == null && x == null) entries[entries.size - 1] = Entry(label(next.text), last.value, last.ink, last.x)
                    }
                    next.kind == Kind.Sign && !next.sign("-", "+", "|", "#") && (!next.sign("(") || r.isTuple()) -> r.at++
                    next.word("x", "y") && r.peek(1).sign("=", ":") -> r.at += 2
                    style.take() -> {}
                    startsNumber(r, false) -> { val sum = r.read(); if (x == null) x = sum else { entries += Entry(null, sum, x = x); x = null } }
                    else -> r.at++
                }
                if (entries.size > MOST_ENTRIES) throw Puzzled("that is too many. Use at most $MOST_ENTRIES")
            }
            if (x == null && entries.isNotEmpty()) return ChartItem(Chart.Points, entries, "", style.look())
        } catch (e: Puzzled) { if (!spaces) throw e }
        throw Puzzled(help)
    }

    // Boxes and arrows

    private fun step(some: List<Token>): Step? {
        val list = some.dropWhile { it.sign(",", ":", ".", "[", "]") }.dropLastWhile { it.sign(",", ".", ":", "[", "]", "<", "-") }
        if (list.isEmpty()) return null
        val quotes = list.filter { it.kind == Kind.Quote }
        val ink = list.lastOrNull { it.kind == Kind.Word && COLOURS[it.text.lowercase()] != null }?.let { COLOURS[it.text.lowercase()] }
        if (quotes.isNotEmpty()) return Step(label(quotes[0].text), quotes.getOrNull(1)?.let { label(it.text) }, ink)
        val colon = list.indexOfFirst { it.sign(":") }
        if (colon > 0) return Step(label(raw(list.subList(0, colon))), label(raw(list.drop(colon + 1))))
        return Step(label(raw(list)))
    }

    private fun splitAt(all: List<Token>, test: (Token) -> Boolean): List<List<Token>> {
        val parts = arrayListOf(ArrayList<Token>())
        for (token in all) if (test(token)) parts += ArrayList<Token>() else parts.last() += token
        return parts
    }

    private fun steps(ring: Boolean): Item {
        val word = if (ring) "cycle" else "steps"
        val quotes = tokens.count { it.kind == Kind.Quote }
        val parts = when {
            tokens.any { it.sign("->") } -> splitAt(tokens) { it.sign("->") }
            tokens.any { it.sign(",", ";", "|") } -> splitAt(tokens) { it.sign(",", ";", "|") }
            tokens.any { it.sign(">") } -> splitAt(tokens) { it.sign(">") }
            quotes > 1 -> tokens.filter { it.kind == Kind.Quote }.map { listOf(it) }
            else -> listOf(tokens)
        }
        val steps = parts.mapNotNull { step(it) }.filter { it.text.parts.any { part -> part !is String || part.isNotBlank() } }.toMutableList()
        if (steps.isEmpty()) throw Puzzled("$word needs words with arrows between them, such as $word \"Rain\" -> \"River\" -> \"Sea\"")
        if (ring && steps.size > 2 && steps.first().text.plain.equals(steps.last().text.plain, ignoreCase = true)) steps.removeAt(steps.size - 1)
        if (steps.size > MOST_STEPS) throw Puzzled("that is too many steps. Use at most $MOST_STEPS")
        return StepsItem(steps, ring)
    }

    private fun links(): List<Item> {
        val help = "link needs two names and an arrow, such as link \"Sun\" -> \"Sea\" \"heats\""
        val found = ArrayList<Item>()
        for (group in splitAt(tokens) { it.sign(",", ";") }) {
            if (group.isEmpty()) continue
            var ends = splitAt(group) { it.sign("->") || it.word("to") && group.none { other -> other.sign("->") } }
            var label: Label? = null
            if (ends.size < 2) {
                val quotes = group.filter { it.kind == Kind.Quote }
                if (quotes.size < 2) throw Puzzled(help)
                ends = quotes.take(2).map { listOf(it) }
                label = quotes.getOrNull(2)?.let { label(it.text) }
            }
            val steps = ends.map { step(it) ?: throw Puzzled(help) }
            for (i in 1 until steps.size) {
                val to = steps[i]
                val both = ends[i - 1].lastOrNull()?.sign("<") == true
                found += LinkItem(Step(steps[i - 1].text, null, steps[i - 1].ink), Step(to.text, null, to.ink), to.more ?: label, null, both)
            }
        }
        return found.ifEmpty { throw Puzzled(help) }
    }

    // Tables of words

    private fun timeline(): Item {
        val help = "timeline needs a time and words for each event, such as timeline 1914 \"War begins\", 1918 \"Armistice\""
        val events = ArrayList<Event>()
        for (chunk in splitAt(tokens) { it.sign(",", ";", "|") }.flatMap { pairs(it) }) {
            val list = chunk.dropWhile { it.sign(":", "->") || it.sign("-") && chunk.getOrNull(1)?.kind != Kind.Number }
            if (list.isEmpty()) continue
            val quotes = list.filter { it.kind == Kind.Quote }
            val mark = list.indexOfFirst { it.sign(":", "->", "=") }
            val ink = list.firstNotNullOfOrNull { if (it.kind == Kind.Word) COLOURS[it.text.lowercase()] else null }
            val (time, words) = when {
                quotes.size >= 2 -> quotes[0].text to quotes[1].text
                quotes.size == 1 && list[0].kind == Kind.Quote -> raw(list.drop(1)) to quotes[0].text
                quotes.size == 1 -> raw(list.takeWhile { it.kind != Kind.Quote }) to quotes[0].text
                mark > 0 -> raw(list.subList(0, mark)) to raw(list.drop(mark + 1))
                else -> list.takeWhile { it.kind == Kind.Number || it.sign("-") || it.word("BC", "AD", "BCE", "CE") }.let { raw(it) to raw(list.drop(it.size)) }
            }
            if (words.isBlank() || time.isBlank()) {
                // A comma inside words that are not in quotes.
                val last = events.lastOrNull()
                if (last != null && quotes.isEmpty()) events[events.size - 1] = Event(last.time, last.at, label(last.text.plain + ", " + raw(list)), last.ink)
                else if (words.isNotBlank()) events += Event("", null, label(words), ink)
                else throw Puzzled(help)
            } else events += Event(tidyTime(time), whenIs(time), label(words), ink)
        }
        if (events.isEmpty()) throw Puzzled(help)
        if (events.size > MOST_STEPS) throw Puzzled("that is too many events. Use at most $MOST_STEPS")
        return TimelineItem(events)
    }

    /** Events without commas between them: 1485 "Henry VII" 1509 "Henry VIII". */
    private fun pairs(chunk: List<Token>): List<List<Token>> {
        if (chunk.count { it.kind == Kind.Quote } < 2 || chunk.firstOrNull()?.kind == Kind.Quote) return listOf(chunk)
        val found = arrayListOf(ArrayList<Token>())
        for (token in chunk) {
            if (found.last().lastOrNull()?.kind == Kind.Quote && token.kind != Kind.Quote && token.text.lowercase() !in COLOURS) found += ArrayList<Token>()
            found.last() += token
        }
        return found
    }

    private fun tidyTime(time: String): String {
        val dashed = time.trim(' ', ':', ',').replace(Regex("(?<=\\d)\\s*[-−–]\\s*(?=\\d)"), "–")
        return Regex("^[-−–](\\d+)$").matchEntire(dashed)?.let { it.groupValues[1] + " BC" } ?: dashed
    }

    private fun whenIs(time: String): Double? {
        val years = Regex("\\d+(?:\\.\\d+)?").findAll(time.replace(",", "")).map { it.value }.toList()
        val year = years.firstOrNull { it.length in 3..4 && '.' !in it } ?: years.singleOrNull() ?: return null
        val before = Regex("\\bBCE?\\b", RegexOption.IGNORE_CASE).containsMatchIn(time) || time.trim().startsWith("-") || time.trim().startsWith("−")
        return year.toDouble() * if (before) -1 else 1
    }

    private fun cells(): List<Label> {
        val quotes = tokens.filter { it.kind == Kind.Quote }
        val parts = when {
            quotes.size > 1 -> splitAt(tokens) { it.sign(",", ";", "|", ":") || it.word("vs", "versus") }.flatMap { cell ->
                // Cells may have no commas between them, and some may have no quotes.
                val cells = ArrayList<List<Token>>()
                for (token in cell) if (token.kind == Kind.Quote || cells.isEmpty() || cells.last().last().kind == Kind.Quote) cells += listOf(token) else cells[cells.size - 1] = cells.last() + token
                cells
            }
            tokens.any { it.sign("|") } -> return text.trim().trim('|').split('|').map { label(it.trim().trim('"')) }
            else -> splitAt(tokens) { it.sign(",", ";", ":", "=") || it.word("vs", "versus", "and") }.filter { it.isNotEmpty() }
        }
        return parts.map { cell -> label(if (cell.size == 1 && cell[0].kind == Kind.Quote) cell[0].text else raw(cell)) }.take(6)
    }

    private fun readout(): Item {
        val help = "readout needs a name and a formula, such as readout \"Area\" pi*r^2 \"cm²\""
        val r = FormulaReader(tokens, known)
        var label: String? = null
        if (r.peek().kind == Kind.Quote) { label = r.peek().text; r.at++ }
        else if (tokens.any { it.sign("=", ":") }) {
            val mark = tokens.indexOfFirst { it.sign("=", ":") }
            label = raw(tokens.subList(0, mark))
            r.at = mark
        }
        while (r.peek().sign(",", "=", ":")) r.at++
        if (r.done) {
            // readout "r = {r}"
            throw Puzzled(help)
        }
        val from = r.peek()
        val value = r.read()
        val written = text.substring(from.start, tokens[r.at - 1].end)
        val left = tokens.drop(r.at).filterNot { it.sign(",", ".") || it.word("unit", "units", "in") }
        val quotes = left.filter { it.kind == Kind.Quote }.map { it.text }
        var unit = quotes.firstOrNull() ?: raw(left)
        if (label == null && (quotes.size > 1 || unit.length > 5 && '/' !in unit)) { label = unit; unit = quotes.getOrElse(1) { "" } }
        return ReadoutItem(label?.let { label(it) }, value, unit.take(LONGEST_UNIT), written.take(40))
    }
}

private const val LONGEST_UNIT = 16
internal const val MOST_ENTRIES = 60
internal const val MOST_STEPS = 24

/** Splits what follows repeat into what it counts and what it repeats, or null when nothing is repeated. */
internal fun splitRepeat(rest: String): Pair<String, String>? {
    var cut = -1
    outsideQuotes(rest) { i -> if (rest[i] == ':' && rest.getOrNull(i + 1) != '=' || rest[i] == '{') { cut = i; false } else true }
    if (cut >= 0) return rest.substring(0, cut).trim() to rest.substring(cut + 1).trim().removeSuffix("}").trim(' ', '{')
    // repeat i from 1 to 8 circle i, 0, 1
    val words = tokens(rest)
    for (i in 1 until words.size) if (words[i].kind == Kind.Word && (words[i].word("do", "draw") || words[i].text.lowercase() in COMMANDS || words[i].text.lowercase() in SHAPES)) {
        val from = if (words[i].word("do")) words[i].end else words[i].start
        return rest.substring(0, words[i].start).trim(' ', ',') to rest.substring(from).trim()
    }
    return rest.trim() to ""
}

/** How many letters differ. */
private fun distance(a: String, b: String): Int {
    if (abs(a.length - b.length) > 2) return 9
    var row = IntArray(b.length + 1) { it }
    for (i in 1..a.length) {
        val next = IntArray(b.length + 1)
        next[0] = i
        for (j in 1..b.length) next[j] = minOf(next[j - 1] + 1, row[j] + 1, row[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        row = next
    }
    return row[b.length]
}
