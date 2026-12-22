package dev.jarvis.astra63.core.visual

import java.util.concurrent.ConcurrentHashMap

/** Measures words, and breaks them into lines. It remembers widths, because a screen may be slow to measure them. */
internal class Lettering(val scale: Float, private val measure: (text: String, size: Float, bold: Boolean) -> Float) {
    private data class Key(val text: String, val size: Float, val bold: Boolean)
    private val widths = ConcurrentHashMap<Key, Float>()

    fun width(text: String, size: Float, bold: Boolean = false): Float {
        if (text.isEmpty()) return 0f
        val key = Key(text, size, bold)
        widths[key]?.let { return it }
        if (widths.size > 1_500) widths.clear()
        return measure(text, size, bold).let { if (it.isFinite() && it >= 0) it else 0f }.also { widths[key] = it }
    }

    fun high(size: Float) = size * scale * 1.24f

    /** Breaks [text] into at most [most] lines of about the same length, none wider than [room]. */
    fun wrap(text: String, size: Float, bold: Boolean, room: Float, most: Int = 6): List<String> {
        val words = text.take(600).split(' ', '\n', '\t').filter { it.isNotEmpty() }
        if (words.isEmpty()) return listOf("")
        if (words.size == 1 && width(words[0], size, bold) <= room) return words
        val lines = fill(words, size, bold, room)
        if (lines.size > most) return lines.take(most - 1) + shorten(lines.drop(most - 1).joinToString(" "), size, bold, room)
        if (lines.size < 2 || lines.size > 4) return lines
        // Narrow the lines while their number stays the same, so that no word is left alone at the end.
        var low = room * 0.4f
        var high = room
        repeat(6) {
            val middle = (low + high) / 2
            if (fill(words, size, bold, middle).let { it.size <= lines.size && it.none { line -> line.endsWith("-") } }) high = middle else low = middle
        }
        return fill(words, size, bold, high).takeIf { it.size <= lines.size } ?: lines
    }

    private fun fill(words: List<String>, size: Float, bold: Boolean, room: Float): List<String> {
        val lines = ArrayList<String>()
        var line = ""
        for (word in words) {
            val longer = if (line.isEmpty()) word else "$line $word"
            if (width(longer, size, bold) <= room) { line = longer; continue }
            if (line.isNotEmpty()) lines += line
            line = word
            while (width(line, size, bold) > room && line.length > 2 && lines.size < 12) {
                var cut = line.length - 1
                while (cut > 1 && width(line.take(cut) + "-", size, bold) > room) cut--
                if (line[cut - 1].isHighSurrogate()) cut++
                lines += line.take(cut) + "-"
                line = line.drop(cut)
            }
        }
        if (line.isNotEmpty()) lines += line
        return lines
    }

    /** Whether [line], cut from [text], ends in the middle of a word. */
    fun isBroken(line: String, text: String) = line.endsWith("…") && line !in text || line.endsWith("-") && line !in text

    fun shorten(text: String, size: Float, bold: Boolean, room: Float): String {
        if (width(text, size, bold) <= room) return text
        var low = 0
        var high = minOf(text.length, 200)
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (width(text.take(middle).trimEnd() + "…", size, bold) <= room) low = middle else high = middle - 1
        }
        if (low > 0 && text[low - 1].isHighSurrogate()) low--
        return text.take(low).trimEnd() + "…"
    }

    companion object {
        /** Close to Figtree's own widths, for working out a height before anything is measured. */
        fun rough(text: String, size: Float, bold: Boolean): Float {
            var all = 0
            for (c in text) all += when {
                c.code in 32..126 -> WIDTHS[c.code - 32]
                c.isLowSurrogate() -> 0
                c.isHighSurrogate() || c.code > 0x2e80 -> 100
                else -> 60
            }
            return all * size / 100 * if (bold) 1.03f else 1f
        }

        private val WIDTHS = intArrayOf(
            24, 30, 34, 63, 56, 79, 64, 21, 36, 36, 48, 63, 24, 41, 22, 40, 64, 42, 56, 55, 62, 58, 57, 54, 61, 57, 27, 27, 63, 63, 63, 51,
            99, 69, 61, 72, 69, 59, 55, 76, 75, 28, 52, 62, 52, 85, 77, 78, 59, 78, 63, 61, 56, 71, 70, 97, 63, 62, 64, 33, 40, 33, 56, 44,
            23, 52, 59, 54, 59, 55, 38, 59, 56, 24, 28, 50, 23, 86, 56, 58, 59, 58, 35, 47, 38, 56, 53, 80, 49, 54, 49, 39, 26, 39, 60,
        )
    }
}
