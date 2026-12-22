package dev.jarvis.astra63.core.speaking

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/** A clause may be spoken on its own once it is this long, so that speech starts before a long sentence ends. */
private const val LONG_CLAUSE = 80

/** The most text to wait for when nothing marks a place to pause. */
private const val LONGEST_WAIT = 240

/** Give up on closing a link after this much text: the bracket was probably only a bracket. */
private const val LONGEST_LINK = 300

private const val FENCE = "```"
private const val ENDS = ".!?…"
private const val CLOSERS = "\"'”’)]*_`~"
private const val PAUSES = ",;:–—"

/** Short forms that a name, number or explanation always follows. */
private val LEADS_ON = setOf(
    "dr", "mr", "mrs", "ms", "mx", "prof", "rev", "st", "sgt", "capt", "lt", "gen", "col", "vs", "e.g", "i.e",
    "approx", "fig", "vol", "jan", "feb", "aug", "sep", "sept", "oct", "nov",
)
private val NUMBERED_MARKER = Regex("[\\s*_]*\\d{1,3}")
private val INITIALS = Regex("(?:\\p{Lu}\\.)*\\p{Lu}")

/** Turns streamed text into sentences ready to say, each one as soon as it is certainly complete. */
fun Flow<String>.sentences(): Flow<String> = flow {
    val cutter = SentenceCutter()
    collect { chunk -> cutter.add(chunk).forEach { emit(it) } }
    cutter.finish()?.let { emit(it) }
}

private class SentenceCutter {
    private val pending = StringBuilder()
    private var inCode = false

    fun add(chunk: String): List<String> {
        pending.append(chunk)
        return buildList { while (true) add(next() ?: break) }.filter(String::isNotEmpty)
    }

    fun finish(): String? {
        val rest = if (inCode) "" else speakable(pending.toString())
        pending.clear()
        return rest.ifEmpty { null }
    }

    /** The next piece to say, empty when that piece is silent, or null when more text is needed. */
    private fun next(): String? {
        if (inCode) return skipCode()
        val start = pending.indexOfFirst { !it.isWhitespace() }
        if (start < 0) return null
        if (pending.startsWith(FENCE, start)) {
            inCode = true
            pending.delete(0, start + FENCE.length)
            return speakable(FENCE)
        }
        val end = sentenceEnd(start) ?: clauseEnd(start) ?: return null
        val piece = pending.substring(start, end)
        pending.delete(0, end)
        return speakable(piece)
    }

    private fun skipCode(): String? {
        val close = pending.indexOf(FENCE)
        if (close < 0) {
            // Keep the start of a closing fence that is split between chunks.
            pending.delete(0, (pending.length - FENCE.length + 1).coerceAtLeast(0))
            return null
        }
        pending.delete(0, close + FENCE.length)
        inCode = false
        return ""
    }

    private fun sentenceEnd(start: Int): Int? {
        for (i in start until pending.length) {
            val newLine = pending[i] == '\n'
            if (newLine && lastVisible(start, i) in "$ENDS:") return i + 1
            if (!newLine && pending[i] !in ENDS) continue
            val end = if (newLine) i + 1 else afterClosers(i + 1)
            if (!newLine && (end == pending.length || !pending[end].isWhitespace() || leadsOn(start, i))) continue
            // A small letter next means that the sentence, or a wrapped line, carries on.
            val following = nextVisible(end) ?: continue
            if (!following.isLowerCase() && !insideLink(start, end)) return end
        }
        return null
    }

    /** Whether the full stop at [stop] belongs to a short form, an initial or a list number. */
    private fun leadsOn(start: Int, stop: Int): Boolean {
        if (pending[stop] != '.') return false
        val word = pending.substring(start, stop).takeLastWhile { !it.isWhitespace() && it !in "([\"'“‘*_" }
        val number = word.equals("no", ignoreCase = true) && nextVisible(stop + 1)?.isDigit() == true
        return number || word.lowercase() in LEADS_ON || INITIALS.matches(word) ||
            NUMBERED_MARKER.matches(pending.substring(start, stop))
    }

    private fun clauseEnd(start: Int): Int? {
        val from = start + LONG_CLAUSE
        for (i in from until pending.length - 1) {
            if (pending[i] in PAUSES && pending[i + 1].isWhitespace() && !insideLink(start, i)) return i + 1
        }
        if (pending.length - start <= LONGEST_WAIT) return null
        return (start + LONGEST_WAIT downTo from).firstOrNull { pending[it].isWhitespace() && !insideLink(start, it) }
    }

    /** Whether [end] falls inside a Markdown link that is still arriving. */
    private fun insideLink(start: Int, end: Int): Boolean {
        val open = pending.lastIndexOf("[", end - 1)
        if (open < start || end - open > LONGEST_LINK) return false
        val close = pending.indexOf("]", open)
        if (close < 0 || close >= end) return true
        return pending.startsWith("](", close) && pending.indexOf(")", close).let { it < 0 || it >= end }
    }

    private fun afterClosers(from: Int): Int =
        (from until pending.length).firstOrNull { pending[it] !in "$ENDS$CLOSERS" } ?: pending.length

    private fun nextVisible(from: Int): Char? =
        (from until pending.length).firstOrNull { !pending[it].isWhitespace() }?.let { pending[it] }

    private fun lastVisible(start: Int, before: Int): Char =
        (before - 1 downTo start).firstOrNull { !pending[it].isWhitespace() && pending[it] !in CLOSERS }
            ?.let { pending[it] } ?: '\n'
}
