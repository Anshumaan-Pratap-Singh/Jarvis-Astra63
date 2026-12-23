package dev.jarvis.astra63.core.visual

private fun pattern(text: String) = Regex(text, RegexOption.IGNORE_CASE)

/**
 * The changed picture for a request that leaves no doubt, such as "in blue", "from 0 to 10", "add Sunday, 7" or
 * "make it faster". Null when it needs judgement, so the model makes the change.
 */
fun exactChange(request: String, showing: String): String? {
    val whole = request.asked()
    val asked = whole.replace(alongside, "").trim()
    return seenOtherwise(asked, showing) ?: with(Source(showing)) {
        title(asked) ?: kind(asked) ?: colour(asked) ?: range(asked) ?: zoom(asked) ?: speed(asked) ?: slider(asked) ?: entries(asked) ?: size(asked) ?: remove(asked) ?: curves(asked, pattern("""^(?:and|also|plus|add)\b""").containsMatchIn(whole))
    }
}

private val alongside = pattern("""^(?:and|also|then|now|plus)\s+|\s+(?:now|this time)$""")
private val inks = "(?:light |dark |bright |pale )?(" + (inkNames + listOf("gray", "violet", "gold", "navy", "turquoise", "cyan", "magenta")).joinToString("|") + ")"
private val sameInk = mapOf("gray" to "grey", "violet" to "purple", "gold" to "yellow", "navy" to "blue", "turquoise" to "teal", "cyan" to "teal", "magenta" to "pink")
private const val IT = """(?:it|that|this|them|the (?:line|curve|graph|plot|picture|colou?r|whole thing|drawing|animation|chart))"""
private const val A_LOT = """(?:(a (?:bit|little|touch|tad)|slightly|much|a lot|way|far|twice as|three times as|half as)\s+)?"""

private class Source(text: String) {
    private val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
    private fun command(line: String) = line.substringBefore(' ').lowercase()
    private val drawn = lines.filter { command(it) !in setOf("say", "title", "slider", "let", "view", "axes", "readout", "flat", "space") }
    private val plots = drawn.filter { command(it) == "plot" }
    private val chart = drawn.singleOrNull()?.takeIf { command(it) in setOf("bars", "trend", "pie") }

    private fun saying(say: String, change: (String) -> String?): String {
        val changed = lines.mapNotNull { if (command(it) == "say") null else change(it) }
        return (listOf("say $say") + changed).joinToString("\n")
    }

    private fun replacing(say: String, old: String, new: String?) = saying(say) { if (it === old) new else it }

    // ---- What a request points at ----

    private val quotes = Regex("\"[^\"]*\"")
    private fun labels(line: String) = quotes.findAll(line).map { it.value.trim('"') }.toList()

    /** The lines that these words name, by a label, a kind of shape or a function. Null when that is not clear. */
    private fun named(words: String, among: List<String> = drawn): List<String>? {
        val name = words.lowercase().trim().removePrefix("the ").removePrefix("each ").removePrefix("every ").trim()
        if (name.isEmpty()) return null
        fun same(a: String, b: String) = a == b || a.removeSuffix("s") == b.removeSuffix("s")
        val labelled = among.filter { line -> labels(line).any { label -> same(label.lowercase(), name) || Regex("""[\p{L}\d]+""").findAll(label.lowercase()).any { same(it.value, name) } } }
        labelled.singleOrNull { line -> labels(line).any { it.equals(name, ignoreCase = true) } }?.let { return listOf(it) }
        if (labelled.isNotEmpty()) return labelled.takeIf { it.size == 1 }
        val kind = among.filter { same(command(it), name) || name == "dot" && command(it) == "circle" }
        if (kind.isNotEmpty()) return kind.takeIf { it.size == 1 }
        return Maths.read(name)?.let { maths -> plots.filter { it.substringAfter(' ').startsWith(maths.formula() + " ") } }?.takeIf { it.size == 1 }
    }

    private fun target(words: String?, among: List<String> = drawn): List<String>? =
        if (words.isNullOrBlank() || pattern(IT).matches(words.trim())) among.takeIf { it.size == 1 } else named(words, among)

    // ---- Words ----

    private val titled = pattern("""^(?:call|title|name|rename) (?:it|this|that|the (?:graph|chart|picture|diagram))(?: to| as)? (.+)$|^(?:change|set) the (?:title|name|heading) to (.+)$""")

    fun title(asked: String): String? {
        val match = titled.matchEntire(asked) ?: return null
        val new = (match.groupValues[1] + match.groupValues[2]).trim().trim('"', '“', '”', '\'').sentence()
        val rest = saying("It’s called $new now.") { if (command(it) == "title") null else it }.lines()
        return (listOf(rest.first(), "title $new") + rest.drop(1)).joinToString("\n")
    }

    // ---- Colour ----

    private val coloured = pattern("""^(?:(?:make|turn|colou?r|paint|change|set|draw|show|have|put)\s+)?(?:(.+?)\s+)??(?:(?:should be|to be|be|to|into|in|as)\s+)?(?:a\s+)?$inks(?:\s+(?:instead|please))?$""")

    fun colour(asked: String): String? {
        val match = coloured.matchEntire(asked) ?: return null
        val ink = match.groupValues[2].lowercase().let { sameInk[it] ?: it }
        val what = match.groupValues[1].replace(pattern("""\s+(?:should be|to be|be|to|into|in|as)$|^the colou?r (?:of|for)\s+"""), "")
        if (pattern("""\b(?:a|an|another|two|three|some|and|add)\b""").containsMatchIn(what)) return null
        val all = pattern("""^(?:everything|all of (?:it|them)|the lot|all)$""").matches(what)
        val chosen = if (all) drawn else target(what, drawn.filter { command(it) !in setOf("pie", "steps", "cycle", "link", "timeline", "compare", "row") })
        if (chosen.isNullOrEmpty()) return null
        val name = if (chosen.size > 1 || what.isBlank() || pattern(IT).matches(what)) null else what.sentence()
        return saying("${name?.let { "$it is" } ?: "It’s"} $ink now.") { line -> if (chosen.any { it === line }) recoloured(line, ink) else line }
    }

    private fun recoloured(line: String, ink: String): String {
        if (command(line) in setOf("bars", "trend")) return line.replace(Regex("""\s+(?:${inkNames.joinToString("|")})$"""), "") + " $ink"
        val label = quotes.find(line)?.range?.first ?: line.length
        val before = line.substring(0, label).replace(Regex("""\s+(?:light\s+|dark\s+)?(?:${(inkNames + listOf("quiet", "gray", "violet", "gold")).joinToString("|")})\b""", RegexOption.IGNORE_CASE), "").trimEnd()
        return "$before $ink ${line.substring(label)}".trimEnd()
    }

    // ---- Range ----

    private val span = Regex("""\sfrom\s+(.+?)\s+to\s+((?:[^\s"]+(?:\s*[-+*/]\s*[^\s"]+)*))""")
    private val between = pattern("""^(?:(?:show|plot|draw|graph|make|have|run|go|do)\s+)?(?:$IT\s+)?(?:(?:go|run|be|for x|x)\s+)?(?:from|between)\s+(.+?)\s+(?:to|and|until|up to)\s+(.+?)(?:\s+instead)?$""")

    fun range(asked: String): String? {
        val match = between.matchEntire(asked) ?: return null
        val from = Maths.read(match.groupValues[1])?.takeIf { it.letters.isEmpty() } ?: return null
        val to = Maths.read(match.groupValues[2])?.takeIf { it.letters.isEmpty() } ?: return null
        if (from.value(emptyMap()) >= to.value(emptyMap())) return null
        return spanned(from.formula(), to.formula(), "It runs from ${from.said()} to ${to.said()} now.")
    }

    private fun spanned(from: String, to: String, say: String): String? {
        if (plots.isEmpty() || plots.size != drawn.size) return null
        return saying(say) { line ->
            if (command(line) != "plot") line
            else if (span.containsMatchIn(line)) span.replaceFirst(line, " from ${Regex.escapeReplacement(from)} to ${Regex.escapeReplacement(to)}")
            else line.replaceFirst(Regex("""(?=\s+(?:${inkNames.joinToString("|")})\b|\s*"|$)"""), " from $from to $to")
        }
    }

    private val zoomed = pattern("""^zoom\s+(in|out)(?:\s+(?:a (?:bit|little)|more|further|on (?:it|the middle)|a lot))?$""")

    fun zoom(asked: String): String? {
        val closer = zoomed.matchEntire(asked)?.groupValues?.get(1)?.lowercase() == "in"
        if (!zoomed.matches(asked)) return null
        val match = plots.firstOrNull()?.let { span.find(it) } ?: return null
        val from = Maths.read(match.groupValues[1])?.takeIf { it.letters.isEmpty() }?.value(emptyMap()) ?: return null
        val to = Maths.read(match.groupValues[2])?.takeIf { it.letters.isEmpty() }?.value(emptyMap()) ?: return null
        val middle = (from + to) / 2
        val half = (to - from) * if (closer) 0.25 else 1.0
        return spanned(plain(middle - half), plain(middle + half), if (closer) "That’s twice as close." else "That’s twice as far out.")
    }

    // ---- Movement ----

    private val time = Regex("""(?<![\p{L}\d_])t(?![\p{L}\d_])""")
    private val paceOrTime = Regex("""\((\d+(?:\.\d+)?)\*t\)|${time.pattern}""")
    private val faster = pattern("""^(?:(?:make|have|let)\s+)?(?:(.+?)\s+)??(?:(?:go|move|run|spin|turn|be|is|should (?:go|move|be))\s+)?(?:too\s+(slow|fast)|$A_LOT(faster|slower|quicker|fast|slow|quick))$""")
    private val paced = pattern("""^(?:speed|slow)\s+(it|that|this|everything|the .+?)?\s*(up|down)(?:\s+(a (?:bit|little)|a lot))?$|^(double|halve) the speed$|^(?:at )?(half|double|twice) (?:the )?speed$""")

    fun speed(asked: String): String? {
        val way = faster.matchEntire(asked)
        val pace = paced.matchEntire(asked)
        val quicker: Boolean
        val much: String
        var what = ""
        if (way != null) {
            what = way.groupValues[1].replace(pattern("""^it(?:'s| is)?$|\s+is$"""), "").trim()
            val word = (way.groupValues[4] + way.groupValues[2]).lowercase()
            much = way.groupValues[3].lowercase()
            // "Too fast" asks for slower.
            quicker = if (way.groupValues[2].isNotEmpty()) word == "slow" else word.startsWith("fast") || word.startsWith("quick")
            if (word in setOf("fast", "slow", "quick") && way.groupValues[2].isEmpty() && !much.endsWith("as")) return null
        } else if (pace != null) {
            what = pace.groupValues[1]
            much = (pace.groupValues[3] + (pace.groupValues[4] + pace.groupValues[5]).ifEmpty { "" }).lowercase()
            quicker = pace.groupValues[2].equals("up", true) || much == "double" || much == "twice"
        } else return null
        val times = when {
            much.startsWith("a ") && "lot" !in much || much == "slightly" -> 1.25
            much.startsWith("three") || much in setOf("much", "way", "far", "a lot") -> 3.0
            much.startsWith("twice") || much == "double" || much == "halve" || much == "half" -> 2.0
            much.startsWith("half") -> 0.5
            else -> 1.5
        }
        val factor = if (quicker) times else 1 / times
        val moving = lines.filter { command(it) !in setOf("say", "title", "slider") && time.containsMatchIn(quotes.replace(it, "")) }
        if (moving.isEmpty()) return null
        val chosen = if (what.isEmpty() || pattern("$IT|everything").matches(what)) moving else named(what, moving) ?: return null
        val slider = lines.firstOrNull { command(it) == "slider" && it.split(Regex("""\s+""")).getOrNull(1)?.lowercase() == "speed" }
        val say = "${if (chosen === moving || chosen.size > 1) "It’s" else "${what.removePrefix("the ").sentence()} is"} ${if (quicker) "faster" else "slower"} now."
        if (slider != null && chosen === moving) quickened(slider, factor)?.let { return replacing(say, slider, it) }
        return saying(say) { line -> if (chosen.any { it === line }) hurried(line, factor) else line }
    }

    private fun quickened(slider: String, factor: Double): String? {
        val match = Regex("""^(slider\s+\S+\s+)(\S+)\s+to\s+(\S+)\s+start\s+(\S+)(.*)$""", RegexOption.IGNORE_CASE).matchEntire(slider) ?: return null
        val (head, from, to, start, tail) = match.destructured
        val new = (start.toDoubleOrNull() ?: return null) * factor
        if (new == 0.0) return null
        val end = maxOf(to.toDoubleOrNull() ?: return null, new)
        return "$head$from to ${plain(end)} start ${plain(new)}$tail"
    }

    /** Changes a line and leaves the words in quotes alone. */
    private fun outsideQuotes(line: String, change: (String) -> String): String {
        var at = 0
        val pieces = StringBuilder()
        for (quote in quotes.findAll(line)) {
            pieces.append(change(line.substring(at, quote.range.first))).append(quote.value)
            at = quote.range.last + 1
        }
        return pieces.append(change(line.substring(at))).toString()
    }

    private fun hurried(line: String, factor: Double) = outsideQuotes(line) { text ->
        paceOrTime.replace(text) {
            val pace = (it.groupValues[1].toDoubleOrNull() ?: 1.0) * factor
            if (pace == 1.0) "t" else "(${plain(pace)}*t)"
        }
    }

    // ---- Sliders ----

    private val slid = pattern("""^(?:(?:add|give (?:it|me)|put in|make|with|include|have)\s+)?(?:a |another )?(?:slider|control)\s+(?:for|to (?:change|control|set|adjust)|on)\s+(?:the |its |how )?(.+)$|^let me (?:change|control|set|adjust|slide) (?:the |its )?(.+)$""")

    fun slider(asked: String): String? {
        val match = slid.matchEntire(asked) ?: return null
        val name = (match.groupValues[1] + match.groupValues[2]).lowercase().trim()
        if (lines.any { command(it) == "slider" && (it.split(' ').getOrNull(1)?.lowercase() == name) }) return null
        lines.firstOrNull { Regex("""let\s+$name\s*=\s*(-?\d+(?:\.\d+)?)""", RegexOption.IGNORE_CASE).matches(it) }?.let { old ->
            val value = old.substringAfter('=').trim().toDouble()
            val ends = if (value == 0.0) -5.0 to 5.0 else if (value > 0) value / 4 to value * 3 else value * 3 to value / 4
            return replacing("You can slide the $name now.", old, "slider $name ${plain(ends.first)} to ${plain(ends.second)} start ${plain(value)} \"${name.sentence()}\"")
        }
        if (name !in setOf("speed", "the speed", "fast it goes", "fast it is", "fast it moves")) return null
        if (lines.none { command(it) !in setOf("say", "title", "slider") && time.containsMatchIn(quotes.replace(it, "")) }) return null
        val moved = saying("You can slide the speed now.") { line ->
            if (command(line) in setOf("title", "slider")) line
            else outsideQuotes(line) { time.replace(it, "(t*speed)") }
        }.lines()
        val at = moved.indexOfFirst { command(it) !in setOf("say", "title") }
        return (moved.take(at) + "slider speed 0 to 3 start 1 \"Speed\" \"×\"" + moved.drop(at)).joinToString("\n")
    }

    // ---- Charts, dates and steps ----

    private val kinds = pattern("""^(?:(?:make|turn|change|show|draw|do|have|put|try|switch)\s+)?(?:$IT\s+)?(?:(?:into|to|as|be|in)\s+)?(?:a\s+|an\s+)?(pie|bar|line|trend|column|donut)s?(?:\s+(?:chart|graph))?(?:\s+instead)?$""")

    fun kind(asked: String): String? {
        val word = kinds.matchEntire(asked)?.groupValues?.get(1)?.lowercase() ?: return null
        val old = chart ?: return null
        val (command, name) = when (word) { "pie", "donut" -> "pie" to "pie chart"; "bar", "column" -> "bars" to "bar chart"; else -> "trend" to "line graph" }
        if (command(old) == command || command == "pie" && parts(old)?.first?.any { (it.second.toDoubleOrNull() ?: 0.0) < 0 } == true) return null
        return replacing("Here it is as a $name.", old, command + old.substring(command(old).length))
    }

    private val entry = Regex("""\s*"([^"]*)"\s*[:=]?\s*(-?\d+(?:\.\d+)?)\s*(?:,|(?=$|\s+"[^"]*"\s*$))""")

    /** The labels and values of a chart, and what follows them. Null when any value is a formula. */
    private fun parts(line: String): Pair<List<Pair<String, String>>, String>? {
        var rest = line.substring(command(line).length)
        val found = ArrayList<Pair<String, String>>()
        while (true) {
            val match = entry.find(rest)?.takeIf { it.range.first == 0 } ?: break
            found += match.groupValues[1] to match.groupValues[2]
            rest = rest.substring(match.range.last + 1)
        }
        return if (found.isEmpty() || rest.isNotBlank() && !quotes.matches(rest.trim())) null else found to rest.trim()
    }

    private val adding = pattern("""^(?:add|include|put in|insert|put|with)\s+(?:in\s+)?(.+)$""")
    private val setting = pattern("""^(?:change|make|set|update)?\s*(?:the\s+)?(.+?)\s+(?:to be|to|be|is|was|should be|should have been|=)\s+(?:actually\s+|now\s+)?[£$€]?(-?\d+(?:\.\d+)?)%?$""")
    private val taking = pattern("""^(?:remove|delete|take (?:out|away)|get rid of|drop|without|lose)\s+(?:the\s+)?(.+)$""")

    fun entries(asked: String): String? {
        timeline(asked)?.let { return it }
        val line = chart ?: return null
        val (old, unit) = parts(line) ?: return null
        fun written(new: List<Pair<String, String>>) = "${command(line)} " + new.joinToString(", ") { "\"${it.first}\" ${it.second}" } + if (unit.isEmpty()) "" else " $unit"
        fun find(label: String) = old.indexOfFirst { it.first.equals(label.trim(), ignoreCase = true) }.takeIf { it >= 0 } ?: old.indices.filter { old[it].first.startsWith(label.trim(), ignoreCase = true) }.singleOrNull()
        val spoken = digits(asked.split(' ')).joinToString(" ")
        setting.matchEntire(spoken)?.let { match ->
            val at = find(match.groupValues[1]) ?: return@let
            return replacing("${old[at].first} is ${match.groupValues[2]} now.", line, written(old.toMutableList().also { it[at] = old[at].first to match.groupValues[2] }))
        }
        adding.matchEntire(spoken)?.let { match ->
            val new = chartEntries(match.groupValues[1])?.takeIf { all -> all.none { find(it.first) != null } } ?: return@let
            return replacing("I’ve added ${new.map { "${it.first}, at ${it.second}" }.listed()}.", line, written(old + new))
        }
        taking.matchEntire(asked)?.let { match ->
            val at = find(match.groupValues[1])?.takeIf { old.size > 2 } ?: return@let
            return replacing("${old[at].first} has gone.", line, written(old - old[at]))
        }
        return null
    }

    private val dated = Regex("""\s*(\d{1,4})\s*:?\s*"([^"]*)"\s*(?:,|$)""")
    private val newDate = pattern("""^(?:add|include|put in|insert|put)\s+(?:in\s+)?(?:(?:that\s+)?in\s+)?(?:(\d{3,4})\s*[:,–-]?\s+(.*\p{L}.*)|(.+?)\s*,?\s+(?:in\s+)?(\d{3,4}))$""")

    private fun timeline(asked: String): String? {
        val line = drawn.singleOrNull()?.takeIf { command(it) == "timeline" } ?: return null
        val body = line.substringAfter(' ')
        val old = dated.findAll(body).map { it.groupValues[1].toInt() to it.groupValues[2] }.toList()
        if (dated.replace(body, "").isNotBlank()) return null
        val match = newDate.matchEntire(asked) ?: return null
        val (first, what, other, last) = match.destructured
        val year = (first + last).toInt()
        val new = (what + other).trim().sentence()
        val all = (old + (year to new)).sortedBy { it.first }
        return replacing("I’ve added $year.", line, "timeline " + all.joinToString(", ") { "${it.first} \"${it.second}\"" })
    }

    // ---- Shapes ----

    private val sized = pattern("""^make\s+(.+?)\s+(?:$A_LOT(bigger|larger|smaller|big|large|small)|(twice|half|double|three times) (?:the|its) size)$|^(double|halve) the size of (.+)$""")

    fun size(asked: String): String? {
        val match = sized.matchEntire(asked) ?: return null
        val what = match.groupValues[1] + match.groupValues[6]
        val much = (match.groupValues[2] + match.groupValues[4] + match.groupValues[5]).lowercase()
        val word = match.groupValues[3].lowercase()
        if (word in setOf("big", "large", "small") && !much.endsWith("as")) return null
        val times = when {
            much.startsWith("twice") || much == "double" || much == "halve" || much == "half" -> 2.0
            much.startsWith("three") || much in setOf("much", "a lot", "way", "far") -> 3.0
            much == "half as" -> 0.5
            much.isEmpty() -> 1.5
            else -> 1.25
        }
        val smaller = word == "smaller" || word == "small" || much == "halve" || much == "half"
        val factor = if (smaller) 1 / times else times
        val old = target(what, drawn.filter { command(it) in setOf("circle", "ring", "box") })?.single() ?: return null
        val end = Regex("""\s+(?:${(inkNames + "quiet").joinToString("|")})\b|\s*"|$""", RegexOption.IGNORE_CASE).find(old, command(old).length)!!.range.first
        val sizes = old.substring(command(old).length, end).split(Regex(""",(?![^()]*\))""")).map { it.trim() }
        if (sizes.size != if (command(old) == "box") 4 else 3) return null
        val new = sizes.mapIndexed { i, size -> if (i < 2) size else size.toDoubleOrNull()?.let { plain(it * factor) } ?: "${plain(factor)}*($size)" }
        val name = if (pattern(IT).matches(what)) "It" else what.sentence()
        return replacing("$name is ${if (factor > 1) "bigger" else "smaller"} now.", old, command(old) + " " + new.joinToString(", ") + old.substring(end))
    }

    fun remove(asked: String): String? {
        val what = taking.matchEntire(asked)?.groupValues?.get(1)?.lowercase() ?: return null
        when (what) {
            "title", "heading" -> return saying("The title has gone.") { if (command(it) == "title") null else it }
            "axis labels", "axes labels" -> return saying("The axis labels have gone.") { if (command(it) == "axes") null else it }
            "slider", "sliders" -> return saying("The ${if (lines.count { command(it) == "slider" } == 1) "slider has" else "sliders have"} gone.") { line ->
                Regex("""^slider\s+(\S+)\s.*?\bstart\s+(\S+).*$""", RegexOption.IGNORE_CASE).matchEntire(line)?.let { "let ${it.groupValues[1]} = ${it.groupValues[2]}" } ?: line
            }.takeIf { lines.any { command(it) == "slider" } }
        }
        val old = named(what)?.single() ?: return null
        if (drawn.size < 2 || command(old) in setOf("link", "steps", "cycle", "row", "compare")) return null
        return replacing("${what.sentence()} has gone.", old, null)
    }

    // ---- Curves ----

    private val functionNames = Maths.functions.keys
    private val more = pattern("""^(?:(?:add|plot|draw|graph|put|show|include|with)\s+)(?:me\s+)?(.+?)(?:\s+(?:as well|too|also|on (?:it|top|the same (?:graph|axes|chart|plot|picture))|with it|over it|next to it))?$""")
    private val instead = pattern("""^(?:(?:with|use|try|make it|change it to|do|plot|draw|show)\s+)?(.+?)\s+instead(?:\s+of\s+(.+))?$|^(?:with|try|make it|change it to|use)\s+(.+)$|^(?:change|swap|replace|switch)\s+(.+?)\s+(?:to|for|with)\s+(.+)$""")

    fun curves(asked: String, added: Boolean): String? {
        if (plots.isEmpty()) return null
        // "Now x squared" takes the place of what is there, and "and x squared" joins it.
        if (!added && Maths.read(asked) != null) return swapped(asked)
        instead.matchEntire(asked)?.let { match ->
            val new = match.groupValues[1] + match.groupValues[3] + match.groupValues[5]
            swapped(new.trim())?.let { return it }
        }
        val formula = Maths.read(more.matchEntire(asked)?.groupValues?.get(1) ?: asked)?.takeIf { "x" in it.letters } ?: return null
        val known = lines.filter { command(it) == "slider" || command(it) == "let" }.map { it.split(Regex("""[\s=]+"""))[1] }
        if ((formula.letters - "x" - known.toSet()).isNotEmpty() || plots.size > 4 || plots.size != drawn.size) return null
        val range = span.find(plots.last())?.value.orEmpty()
        val used = plots.map { plot -> inkNames.firstOrNull { Regex("""\b$it\b""").containsMatchIn(quotes.replace(plot, "")) } }
        val ink = listOf("blue", "orange", "green", "purple", "red").first { it !in used }
        val named = lines.map { line ->
            // One curve needs no label, but two do.
            val body = span.find(line)?.let { line.substring(5, it.range.first) }
            if (command(line) == "plot" && !quotes.containsMatchIn(line) && body != null) Maths.read(body)?.let { "$line \"${it.printed()}\"" } ?: line else line
        }
        return (listOf("say I’ve added ${formula.said()}.") + named.filter { command(it) != "say" } + "plot ${formula.formula()}$range $ink \"${formula.printed()}\"").joinToString("\n")
    }

    /** "With cos instead", when the picture has one curve with one function in it. */
    private fun swapped(new: String): String? {
        val old = plots.singleOrNull()?.takeIf { drawn.size == 1 } ?: return null
        val range = span.find(old) ?: return null
        val body = old.substring(5, range.range.first)
        val whole = Maths.read(new)?.takeIf { "x" in it.letters }
        val function = Maths.read("$new of x")?.let { (it as? Maths.Call)?.name }
        val formula = when {
            whole != null -> whole.formula()
            function != null -> {
                val used = functionNames.filter { Regex("""\b$it\(""").containsMatchIn(body) }.singleOrNull() ?: return null
                body.replace(Regex("""\b$used\("""), "$function(")
            }
            else -> return null
        }
        val maths = Maths.read(formula)
        val changed = saying(maths?.let { "Now it’s ${it.said()}." } ?: "It uses $new now.") { line ->
            if (line === old) old.replaceRange(5, range.range.first, formula) else if (command(line) == "title" && maths != null) "title y = ${maths.printed()}" else line
        }
        return changed.takeIf { formula != body }
    }
}
