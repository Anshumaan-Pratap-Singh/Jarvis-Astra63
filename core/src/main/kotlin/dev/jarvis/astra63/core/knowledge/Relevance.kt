package dev.jarvis.astra63.core.knowledge

/** The words of a question that carry meaning, matched loosely against titles and passages. */
internal class Keywords(topic: String) {
    val words: List<String> = normalise(topic).split(' ').filter { it.isNotEmpty() }.take(MAX_WORDS)

    /** Words said with a possessive ending, such as "France's", mapped to the name itself. */
    private val owners = POSSESSIVE.findAll(topic).associate { normalise(it.value) to normalise(it.groupValues[1]) }
    private val capitals = topic.split(' ', '-').drop(1).filter { it.firstOrNull()?.isUpperCase() == true }
        .flatMap { normalise(it).split(' ') }.toSet()
    val wantsNumber = words.zipWithNext().any { it.first == "how" && it.second in MEASURES } || "when" in words ||
        "year" in words

    fun isContent(index: Int) = words[index] !in FILLER && !(words[index] in MEASURES && words.getOrNull(index - 1) == "how")
    fun weight(index: Int) = if (!isContent(index)) 0.0 else if (words[index] in GENERIC) 0.5 else 1.0

    /** The ways that the words from [start] until [end] could be written as a title, likeliest first. */
    fun names(start: Int, end: Int): List<String> {
        val name = words.subList(start, end).joinToString(" ")
        val last = words[end - 1]
        val owner = owners[last]?.let { name.removeSuffix(last) + it }
        val single = name.takeIf { last.length > 3 && last.endsWith('s') && !last.endsWith("ss") }?.dropLast(1)
        return listOfNotNull(owner, name, single).distinct()
    }

    fun isCapital(index: Int) = words[index] in capitals

    /** Every form of the word at [index] that a passage might use instead. */
    val forms: List<Set<String>> = words.mapIndexed { index, word ->
        val same = if (words.getOrNull(index - 1) == "how") MEASURES[word].orEmpty() else SAME[word].orEmpty()
        (same + word).map(::stem).toSet()
    }

    val measure: Set<String> = words.withIndex()
        .filter { it.index > 0 && words[it.index - 1] == "how" }
        .flatMap { MEASURES[it.value].orEmpty() }.map(::stem).toSet()
}

/** Up to about 150 tokens of consecutive sentences from one paragraph. */
internal class Chunk(val text: String, val order: Int) {
    val stems: Set<String> = normalise(text).split(' ').mapTo(HashSet(), ::stem)
    val hasNumber = text.any { it.isDigit() }
}

/** Splits an article into passages of at most [MAX_PASSAGE] characters, breaking between sentences where it can. */
internal fun chunks(paragraphs: List<String>): List<Chunk> {
    val chunks = mutableListOf<Chunk>()
    for (paragraph in paragraphs) {
        // Leaves room, because making text inert can't lengthen it but the cap must hold for the whole passage.
        val text = inert(paragraph, MAX_PARAGRAPH)
        var start = 0
        while (start < text.length && chunks.size < MAX_CHUNKS) {
            var end = text.length
            if (end - start > MAX_PASSAGE) {
                val limit = start + MAX_PASSAGE
                end = (limit - 1 downTo start + 1).firstOrNull { text.endsSentence(it) }
                    ?: text.lastIndexOf(' ', limit).takeIf { it > start } ?: limit
            }
            chunks += Chunk(text.substring(start, end).trim(), chunks.size)
            start = end
            while (start < text.length && text[start] == ' ') start++
        }
    }
    return chunks
}

/** Drops common endings, so that "invented", "inventor" and "inventions" all become "invent". */
internal fun stem(word: String): String {
    val ending = ENDINGS.firstOrNull { word.length - it.length >= 4 && word.endsWith(it) } ?: return word
    return word.dropLast(ending.length)
}

private const val MAX_WORDS = 40
private const val MAX_PARAGRAPH = 6_000
private const val MAX_CHUNKS = 400

/** Whether a sentence ends just before the space at [end], and not at an initial or a common abbreviation. */
private fun String.endsSentence(end: Int): Boolean {
    if (this[end] != ' ') return false
    var stop = end - 1
    while (stop > 0 && this[stop] in "'\"”’)") stop--
    if (this[stop] != '.') return this[stop] in "!?"
    val word = substring(lastIndexOf(' ', stop - 1) + 1, stop).trimStart('(', '"', '“')
    return !(word.length == 1 && word[0].isUpperCase()) && word !in ABBREVIATIONS
}

private val ABBREVIATIONS = setOf("Mr", "Mrs", "Dr", "St", "Mt", "Jr", "Sr", "Rev", "Gen", "No", "vs", "c", "ca", "approx", "e.g", "i.e")

private val ENDINGS = listOf(
    "ations", "ation", "ments", "ment", "ings", "ing", "ions", "ion", "ors", "or", "ers", "er", "ies", "ed", "es", "ly", "s", "e", "y",
)

private fun wordSet(text: String) = text.trim().split(Regex("""\s+""")).toSet()

private val POSSESSIVE = Regex("""([\p{L}\p{N}.-]+)(?:['’]s|(?<=s)['’])(?=\s|$)""")

private val FILLER = wordSet(
    """
    a an the of in on at to for from by with and or but not no as is are was were be been being am did does do done has have had can could
    will would who whos whose whom what whats when whens where wheres which why how hows that this these those there it its their his her
    he she they them tell me about anything explain define describe give look up name meaning definition mean means called summary overview
    explanation information stand stands facts fact some any more most than then into if whether exactly really actually ever happen happened s also all
    out off over so such per both each one ones currently current latest today now recently work works between during come came get got
    """
)

/** Too vague to be the subject by themselves, though most have their own article. */
private val GENERIC = wordSet(
    """
    year years time times day days date country countries city cities state states town place places continent person people man men woman
    women child children thing things kind type types number name names world first second third fourth fifth last next main major different
    famous important popular many much long old young youngest older big bigger large larger largest biggest small smallest high higher
    highest low lowest tall taller tallest deep deepest longest shortest oldest fastest part reason cause causes caused effect effects
    difference example examples use used uses made make makes start started end ended begin began invented discovered founded built wrote
    written won win wins winner born die died live lived found created set served released directed starred star stars featured appeared
    elected sold selling play played plays player players record movie movies film films book books song songs album albums novel series
    season episode show shows game games band artist actor actress author singer writer director character characters leader king queen
    president minister vice capital population size age area history early late new good bad same other own located known considered still
    only true real common lead head side group team company become wife husband son daughter father mother brother sister parents family
    home office term terms award awards sport sports language original total left right three four five six seven eight nine ten
    """
)

/** What a "how …" question is really after. */
private val MEASURES: Map<String, Set<String>> = mapOf(
    "tall" to setOf("height", "metres", "feet", "tall", "m", "ft"), "high" to setOf("height", "elevation", "metres", "feet", "m", "ft"),
    "deep" to setOf("depth", "deep", "metres", "feet"), "far" to setOf("distance", "kilometres", "miles", "km", "mi"),
    "long" to setOf("length", "long", "duration", "years", "km", "miles"), "old" to setOf("age", "born", "years", "founded", "old"),
    "big" to setOf("area", "size", "diameter", "large", "largest"), "large" to setOf("area", "size", "diameter", "large"),
    "heavy" to setOf("mass", "weight", "kilograms", "kg"), "fast" to setOf("speed", "velocity", "fast", "kmh", "mph"),
    "hot" to setOf("temperature", "hot"), "cold" to setOf("temperature", "cold"), "many" to emptySet(), "much" to emptySet(),
)

private val SAME: Map<String, Set<String>> = listOf(
    setOf("wrote", "write", "written", "author"), setOf("built", "build", "constructed", "construction"),
    setOf("won", "win", "winner", "victory"), setOf("fell", "fall", "fallen", "collapse"), setOf("began", "begin", "begun", "start", "started"),
    setOf("die", "died", "death"), setOf("born", "birth"), setOf("fought", "fight"), setOf("led", "leader", "lead"),
    setOf("cause", "causes", "caused", "reason", "due"), setOf("made", "make", "produced"), setOf("invented", "inventor", "developed"),
    setOf("end", "ended", "finished"), setOf("biggest", "largest"), setOf("movie", "film"), setOf("live", "lives", "found", "habitat"),
    setOf("painted", "painting", "painter"), setOf("sang", "singer", "sung", "vocalist"), setOf("located", "location"),
    setOf("founded", "founder", "established", "created", "formed"),
).flatMap { group -> group.map { it to group } }.toMap()
