package dev.jarvis.astra63.core.visual

private const val MOST_LINES = 200
private const val LONGEST_LINE = 2_000

/**
 * Reads a picture while the model writes it.
 *
 * With a [source], the reader starts from that picture and the model writes only what changes. A line about the same
 * thing (the same slider, let, title, chart or label) takes the place of the old one, `remove "Moon"` takes something
 * away, `new` starts afresh, and anything else is added.
 */
fun pictureReader(source: String? = null): PictureReader = StreamReader().apply { if (source != null) begin(source) }

/** What the picture in [source] says about itself. */
internal fun saidIn(source: String): String = StreamReader().run {
    add(source)
    finish()
    say
}

/** A saved picture, or null when nothing in [source] can be drawn. */
fun readPicture(source: String): Picture? = StreamReader().run {
    add(source)
    finish()
    picture
}

private class StreamReader : PictureReader {
    private val buffer = StringBuilder()
    private var tooLong = false
    private var number = 0
    private var ended = false

    private val lines = ArrayList<PictureLine>()
    private val troubles = ArrayList<Pair<Int, String>>()
    private val old = HashSet<PictureLine>()
    private var parts = 0
    private var fences = 0
    private var drawing: Drawing? = null

    /**
     * A list that the next lines may go on with.
     *
     * @property items How its lines began, when it had nothing after its command: with bullets or not.
     */
    private class Open(val text: String, val line: PictureLine?, val number: Int, val command: Command, val items: Boolean? = null)
    private var open: Open? = null

    /** A repeat whose commands are on the lines below it. */
    private class Block(val indent: Int, val head: String, var used: Boolean = false)
    private val blocks = ArrayList<Block>()
    private var inTable = false

    override val picture: Picture? get() = drawing?.takeIf { it.shows }

    override val say: String
        get() {
            val said = lines.flatMap { line -> line.items.mapNotNull { (it as? SayItem)?.text } }.toMutableList()
            val now = cleanLine(buffer.toString())
            if (!ended) findCommand(now)?.takeIf { it.command == Command.Say }?.let { found ->
                if (old.isNotEmpty()) said.clear()
                said += found.rest.trimStart('"', '“')
            }
            return said.joinToString(" ").replace("**", "").trim()
        }

    override val problems: List<String>
        get() = (troubles + drawing?.troubles.orEmpty().map { (line, why) -> numberOf(line) to tell(line.where, why) } +
            if (ended) drawing?.waiting.orEmpty().map { (line, why) -> numberOf(line) to tell(line.where, why) } else emptyList())
            .sortedBy { it.first }.map { it.second }

    private val numbers = HashMap<Int, Int>()
    private fun numberOf(line: PictureLine) = numbers[line.part] ?: 0

    private fun tell(where: String, why: String) = "“${if (where.length > 60) where.take(59) + "…" else where}”: $why."

    fun begin(source: String) {
        add(source)
        finish()
        val kept = drawing?.kept.orEmpty()
        lines.clear()
        lines += kept
        old += kept
        troubles.clear()
        numbers.clear()
        number = 0
        fences = 0
        ended = false
        redraw()
    }

    override fun add(piece: String): Boolean {
        if (ended) return false
        val before = say
        var changed = false
        for (c in piece) when {
            c == '\n' || c == '\r' || c == '\u2028' -> changed = endLine() || changed
            buffer.length < LONGEST_LINE -> buffer.append(c)
            else -> tooLong = true
        }
        if (changed) redraw()
        return changed || say != before
    }

    override fun finish() {
        if (ended) return
        endLine()
        open?.takeIf { it.line == null }?.let { trouble(it.text, "it has nothing after it", it.number) }
        open = null
        if (blocks.isNotEmpty() && !blocks.last().used) trouble(blocks.last().head, "repeat needs a command after it, such as repeat i from 1 to 8: circle i, 0, 0.3")
        redraw()
        ended = true
    }

    private fun redraw() { drawing = Drawing(lines.toList()) }

    private fun endLine(): Boolean {
        val raw = buffer.toString()
        buffer.setLength(0)
        val cut = tooLong
        tooLong = false
        number++
        return try {
            line(raw).also { if (cut) trouble(raw.take(40), "the line is too long, so its end was left out") }
        } catch (e: Puzzled) {
            trouble(cleanLine(raw), e.message!!)
            false
        }
    }

    private fun trouble(where: String, why: String, at: Int = number) {
        // A model that repeats itself must not fill the phone's memory.
        if (troubles.size < 50) troubles += at to tell(where, why)
    }

    /** Returns whether anything changed. */
    private fun line(raw: String): Boolean {
        val trimmed = raw.trim()
        if (trimmed.startsWith(KEPT)) {
            lines += PictureLine(parts++, trimmed, listOf(KeptItem), trimmed)
            return false
        }
        if (trimmed.isEmpty()) { inTable = false; return false }
        if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) { fences++; blocks.clear(); return false }
        if (trimmed.startsWith("<") && trimmed.endsWith(">")) return false
        if (trimmed.startsWith("|") && trimmed.count { it == '|' } > 1) return tableRow(trimmed)
        inTable = false

        var text = cleanLine(raw)
        if (text.isEmpty()) return false
        val listed = BULLETED.containsMatchIn(raw)
        val words = findCommand(text)?.command.let { it == Command.Say || it == Command.Title }
        if (!words) {
            text = withoutComment(text)
            if (text.endsWith(";") || text.endsWith(".") && !text.endsWith("..")) text = text.dropLast(1).trim()
            if (text.isEmpty()) return false
        }
        if (change(text)) return true

        val indent = raw.takeWhile { it == ' ' || it == '\t' }.length
        if (text == "}" || text.lowercase() in setOf("end", "end repeat", "done")) { blocks.removeLastOrNull(); return false }
        while (blocks.isNotEmpty() && blocks.last().let { indent <= it.indent && it.used }) blocks.removeAt(blocks.size - 1)
        blocks.lastOrNull()?.let {
            it.used = true
            if (text.endsWith("}") && '{' !in text) text = text.dropLast(1).trim()
            text = it.head + " " + text
        }

        val found = findCommand(text)
        if ((found == null || listed && open?.let { it.line == null || it.items == true } == true) && goOn(text, listed)) return true
        if (found == null && isArrow(text)) return accept("link $text")
        if (found == null && prose(text)) return true
        if (found?.command == Command.Repeat && bodyless(text)) {
            blocks += Block(indent, if (text.endsWith(":")) text else "${text.trimEnd('{', ' ')}:")
            open = null
            return false
        }
        if (found != null && found.command in LISTS && found.rest.trim(' ', ':', '[', '{').isEmpty()) {
            open = Open(found.word, null, number, found.command)
            return false
        }
        if (words) return accept(text)
        var changed = false
        val pieces = splitCommands(text)
        // A semicolon inside a repeat belongs to the repeat.
        for (piece in if (found?.command == Command.Repeat) listOf(text) else pieces) try {
            changed = accept(piece) || changed
        } catch (e: Puzzled) { trouble(piece, e.message!!) }
        return changed
    }

    private fun isArrow(text: String) = tokens(text).let { all -> all.any { it.sign("->") } && (all[0].kind == Kind.Word || all[0].kind == Kind.Quote) }

    private fun bodyless(text: String): Boolean {
        var rest = text
        repeat(3) {
            val found = findCommand(rest)
            if (found?.command != Command.Repeat) return false
            rest = splitRepeat(found.rest)?.second ?: return false
            if (rest.isEmpty()) return true
        }
        return false
    }

    /** Reads one whole command and puts it in its place. */
    private fun accept(text: String, instead: PictureLine? = null, command: Command? = findCommand(text)?.command): Boolean {
        val items = LineReader(text, known(), lines.any { line -> line.items.any { it is SpaceItem || it is SolidItem } }).read()
        val key = key(text, items)
        val same = instead ?: lines.firstOrNull { it in old && key(it.text, it.items) == key }
            ?: if (ONCE.any { key.startsWith(it) }) lines.firstOrNull { key(it.text, it.items) == key } else null
        if (instead == null && lines.any { it.text == text && it !in old } && items.none { it is RowItem }) return false
        if (same == null && lines.size >= MOST_LINES) throw Puzzled("a picture can have at most $MOST_LINES lines")
        val line = PictureLine(same?.part ?: parts++, text, items, text)
        numbers[line.part] = number
        if (items[0] is SayItem) lines.removeAll { it in old && it.items[0] is SayItem && it !== same }
        if (same == null) lines += line else { lines[lines.indexOf(same)] = line; old -= same }
        open = if (command in LISTS) Open(text, line, number, command!!) else null
        return true
    }

    private fun known(): Set<String> = lines.flatMapTo(HashSet()) { line ->
        line.items.mapNotNull { when (it) { is SliderItem -> it.slider.name; is LetItem -> it.let.name; else -> null } }
    }

    /** Adds [more] to the list that an earlier line began. */
    private fun goOn(more: String, listed: Boolean): Boolean {
        val open = open ?: return false
        val arrow = more.startsWith("->") || more.startsWith("→") || more.startsWith("-->")
        val bare = open.line == null || open.items == listed || open.text.endsWith(",") || open.text.endsWith("->") || open.text.endsWith("→")
        if (!arrow && !bare && more[0] !in "\"“‘'") return false
        if (open.command == Command.Compare && open.line != null) return accept("row $more", command = Command.Compare).also { this.open = open }
        if (open.command == Command.Link) return accept("link $more", command = Command.Link)
        val text = open.text + when {
            open.line == null || arrow || open.text.endsWith(",") || open.text.endsWith("->") || open.text.endsWith("→") -> " "
            open.command == Command.Steps || open.command == Command.Cycle -> " -> "
            else -> ", "
        } + more.trimEnd()
        return accept(text, instead = open.line, command = open.command).also { this.open = this.open?.let { Open(it.text, it.line, it.number, it.command, if (open.line == null) listed else open.items) } }
    }

    /** Markdown's way of writing a table. */
    private fun tableRow(line: String): Boolean {
        val cells = line.trim('|').split('|').map { it.trim().replace("\"", "").replace("**", "") }
        if (cells.all { cell -> cell.isEmpty() || cell.all { it in "-: " } } && cells.any { it.isNotEmpty() }) return false
        val quoted = cells.joinToString(" ") { "\"$it\"" }
        val start = !inTable && open?.command != Command.Compare
        inTable = true
        return accept(if (start) "compare $quoted" else "row $quoted", command = Command.Compare)
    }

    /** Words outside any command are for the owner while nothing is drawn yet, and are left out after the picture. */
    private fun prose(text: String): Boolean {
        val words = tokens(text)
        if (words.size < 3 || words.count { it.kind == Kind.Word } < words.size * 0.6 || words.any { it.sign("=") }) return false
        if (fences >= 2) return true
        if (lines.any { line -> line.items.any { it !is SayItem && it !is TitleItem && it !is FlatItem } } || "\"" in text) return false
        return accept("say $text", command = Command.Say)
    }

    /** remove and new. */
    private fun change(text: String): Boolean {
        if (text.lowercase().trimEnd('.', ':') in setOf("new", "clear", "reset", "new picture")) {
            if (old.isEmpty()) return false
            lines.removeAll(old)
            old.clear()
            return true
        }
        val what = REMOVE.find(text)?.let { text.substring(it.value.length).trim() } ?: return false
        val quoted = tokens(what).firstOrNull { it.kind == Kind.Quote }?.text
        val gone = lines.filter { line ->
            if (quoted != null) labels(line).any { it.equals(quoted, ignoreCase = true) } else line.text.startsWith(what, ignoreCase = true)
        }
        if (gone.isEmpty()) throw Puzzled("there is nothing like that to remove")
        lines.removeAll(if (quoted != null) gone else listOf(gone.last()))
        old -= gone.toSet()
        open = null
        return true
    }

    private fun labels(line: PictureLine): List<String> = line.items.flatMap { item ->
        when (item) {
            is ShapeItem -> listOf(item.look.label?.plain)
            is CurveItem -> listOf(item.look.label?.plain)
            is PlotItem -> listOf(item.look.label?.plain)
            is SolidItem -> listOf(item.look.label?.plain)
            is SurfaceItem -> listOf(item.look.label?.plain)
            is SliderItem -> listOf(item.slider.name, item.slider.label)
            is LinkItem -> listOf(item.from.text.plain, item.to.text.plain)
            is RowItem -> listOf(item.cells[0].plain)
            is ReadoutItem -> listOf(item.label?.plain)
            else -> emptyList()
        }.filterNotNull()
    }

    /** What a line is about, so that a new line can take its place. */
    private fun key(text: String, items: List<Item>): String {
        val item = items[0]
        val label = labels(PictureLine(0, text, items, text)).firstOrNull()?.lowercase().orEmpty()
        return when (item) {
            is TitleItem -> "title"
            is SayItem -> if (old.isEmpty()) "say $text" else "say"
            is SliderItem -> "name ${item.slider.name}"
            is LetItem -> "name ${item.let.name}"
            is ViewItem -> "view"
            is AxesItem -> "axes"
            is SpaceItem -> "space"
            is FlatItem -> "flat"
            is SculptureItem -> "sculpture"
            is FractalItem -> "fractal"
            is PaintingItem -> "painting"
            is KeptItem -> text
            is ChartItem -> "chart ${item.chart}"
            is StepsItem, is TimelineItem, is CompareItem -> item.javaClass.simpleName
            is LinkItem -> "link $label ${item.to.text.plain.lowercase()}"
            is RowItem -> "row $label"
            is ReadoutItem -> "readout $label"
            is ShapeItem, is CurveItem, is PlotItem, is SolidItem, is SurfaceItem -> if (label.isNotEmpty()) "label $label"
                else "mark " + tokens(text).filter { it.kind != Kind.Quote && it.text.lowercase() !in COLOURS }.joinToString(" ") { it.text }
        }
    }
}

private val BULLETED = Regex("^\\s*(?:[-*•‣]\\s+|\\(?\\d{1,2}[.)]\\s+)")
private val REMOVE = Regex("^(?:remove|delete|erase)\\s+(?:the\\s+)?", RegexOption.IGNORE_CASE)
private val LISTS = setOf(Command.Bars, Command.Trend, Command.Pie, Command.Points, Command.Steps, Command.Cycle, Command.Timeline, Command.Compare, Command.Row, Command.Link)
private val ONCE = listOf("title", "name ", "view", "axes", "space", "flat")
