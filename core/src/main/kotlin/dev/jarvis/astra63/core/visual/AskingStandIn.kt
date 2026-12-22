package dev.jarvis.astra63.core.visual

// Stands in for part 1's reader until it is merged.

private val commands = ("say title slider let view circle ring box line arrow polygon text curve repeat plot shade axes bars trend pie points steps cycle link timeline compare row readout").split(' ').toSet()

fun pictureReader(source: String? = null): PictureReader = StandIn().apply { source?.let { add(it); finish() } }

fun readPicture(source: String): Picture? = pictureReader(source).picture

private class StandIn : PictureReader {
    private val line = StringBuilder()
    private val kept = ArrayList<String>()
    private val puzzling = ArrayList<String>()
    override fun add(piece: String): Boolean {
        val before = say
        var changed = false
        for (c in piece) if (c == '\n') changed = end() || changed else line.append(c)
        return changed || say != before
    }
    private fun end(): Boolean {
        val text = line.toString().trim()
        line.clear()
        if (text.isEmpty()) return false
        val known = text.substringBefore(' ').lowercase() in commands
        if (known) kept += text else puzzling += "“$text”: not a command."
        return known
    }
    override fun finish() { end() }
    override val say get() = (kept.filter { it.startsWith("say ") } + listOf(line.toString()).filter { it.startsWith("say ") }).joinToString(" ") { it.removePrefix("say ") }
    override val problems get() = puzzling.toList()
    override val picture: Picture? get() = if (kept.all { it.substringBefore(' ') in setOf("say", "title", "slider", "let", "view", "axes") }) null else object : Picture {
        override val title = kept.firstOrNull { it.startsWith("title ") }?.removePrefix("title ").orEmpty()
        override val source = kept.joinToString("\n")
        override val sliders = emptyList<Slider>()
        override val moves = false
        override fun height(width: Float) = 200f
        override fun frame(moment: Moment) = object : Frame {
            override val marks = emptyList<Mark>()
            override val readout: String? = null
            override fun touch(x: Float, y: Float, down: Boolean) = emptyMap<String, Double>()
        }
        override fun describe(values: Map<String, Double>) = title
    }
}
