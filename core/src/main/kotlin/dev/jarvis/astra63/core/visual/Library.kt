package dev.jarvis.astra63.core.visual

/**
 * Pictures that were drawn and checked beforehand, so that asking for one of these needs no model and invents nothing.
 *
 * Each begins with `# name | another name : more words that make it a good example`, and then its lines.
 */
internal val Library: List<Example> by lazy {
    listOf(READY_PROBABILITY, READY_ANALYSIS, READY_SETS, READY_PHYSICS, READY_LIFE, READY_SPACE, READY_WORLD).flatMap(::pictures)
}

private fun pictures(text: String): List<Example> = text.split("\n# ").drop(1).map { block ->
    val (names, about) = block.substringBefore('\n').split(" : ", limit = 2).let { it[0].split('|').map(String::trim) to it.getOrElse(1) { "" } }
    val source = block.substringAfter('\n').trim()
    Example("Show me ${names.first()}", names, about, formsOf(source), source)
}

private val moves = Regex("""(?<![\p{L}\d_"])t(?![\p{L}\d_"])""")

/** What kind of picture it is, judged by its commands. */
private fun formsOf(source: String): List<Form> {
    val lines = source.lines().filterNot { it.startsWith("say ") || it.startsWith("title ") }
    val commands = lines.map { it.substringBefore(' ') }.toSet()
    val forms = mapOf(
        "plot" to Form.Curve, "bars" to Form.Bars, "trend" to Form.Trend, "pie" to Form.Share, "timeline" to Form.Dates, "steps" to Form.Steps,
        "cycle" to Form.Ring, "link" to Form.Links, "compare" to Form.Table, "slider" to Form.Sliding,
    ).filterKeys { it in commands }.values.toList()
    val moving = if (lines.any { moves.containsMatchIn(it.substringBefore('"')) }) listOf(Form.Moving) else emptyList()
    return (moving + forms).ifEmpty { listOf(Form.Shape) }
}

/** Words that say how a picture should look, or are just polite, and not what it is of. */
private val aboutTheLook = (
    "detailed detail labelled labeled labels label interactive animated moving clear proper full complete accurate realistic basic 3d 2d three two dimensional dimensions flat model " +
        "beautiful cool pretty colourful coloured structure parts part inside main different kinds types works work happens happen looks big large tell teach help understand visual visualisation " +
        "visualization illustration schematic view concept idea theory formula definition meaning mean again new another version"
    ).split(' ').map(::stem).toSet()

/** What is left of [stems] when the words about looks are gone, or all of them if nothing would be left. */
internal fun Set<String>.bare(): Set<String> = (this - aboutTheLook).ifEmpty { this }
