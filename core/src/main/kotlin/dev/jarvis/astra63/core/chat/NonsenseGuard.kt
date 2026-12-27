package dev.jarvis.astra63.core.chat

/**
 * Notices when a model writes the filler words of its vocabulary, which no healthy one ever does. It happens when a graphics
 * card gets the sums wrong.
 */
class NonsenseGuard {
    private val held = StringBuilder()

    /** From then on nothing is let through any more. */
    var found = false
        private set

    /** Returns what may be shown now. A piece that could be the start of a filler word is held back. */
    fun filter(piece: String): String {
        if (found) return ""
        held.append(piece)
        filler.find(held)?.let { word ->
            found = true
            return held.substring(0, word.range.first).also { held.clear() }
        }
        val open = held.lastIndexOfAny(charArrayOf('<', '['))
        val keep = if (open >= 0 && starts.any { held.substring(open).couldBecome(it) }) open else held.length
        return held.substring(0, keep).also { held.delete(0, keep) }
    }

    /** What was still held back when the model had finished. */
    fun rest(): String = held.toString().also { held.clear() }

    private fun String.couldBecome(word: String) = word.startsWith(this) || startsWith(word) && drop(word.length).all(Char::isDigit)

    private companion object {
        val filler = Regex("""<unused\d+>|\[multimodal]|<mask>""")
        val starts = listOf("<unused", "[multimodal]", "<mask>")
    }
}
