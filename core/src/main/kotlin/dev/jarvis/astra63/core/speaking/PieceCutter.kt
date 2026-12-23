package dev.jarvis.astra63.core.speaking

/** A clause may be spoken on its own once it is this long. */
private const val LONG_CLAUSE = 80

/** The most text to wait for when nothing marks a place to pause. */
private const val LONGEST_WAIT = 240

/** A sentence that is said with the next one, and how long the two may be together. */
private const val SHORT_SENTENCE = 25
private const val LONGEST_JOINED = 120

/** Give up on closing a link after this much text: the bracket was probably only a bracket. */
private const val LONGEST_LINK = 300

private const val FENCE = "```"
private const val ENDS = ".!?…।。！？؟"

/** No space follows these in the languages that use them. */
private const val WIDE_ENDS = "。！？"
private const val CLOSERS = "\"'”’)]*_`~"
private const val PAUSES = ",;:–—،、，"

/** Short forms that a name, number or explanation always follows. */
private val LEADS_ON = setOf(
    "dr", "mr", "mrs", "ms", "mx", "prof", "rev", "st", "sgt", "capt", "lt", "gen", "col", "vs", "e.g", "i.e",
    "approx", "fig", "vol", "jan", "feb", "aug", "sep", "sept", "oct", "nov",
)
private val NUMBERED_MARKER = Regex("[\\s*_]*\\d{1,3}")
private val INITIALS = Regex("(?:\\p{Lu}\\.)*\\p{Lu}")

/** The fewest words worth saying before the rest of the sentence has arrived. */
private const val FEWEST_WORDS = 3

private const val SENTENCE_PAUSE_MS = 240
private const val CLAUSE_PAUSE_MS = 90

/** Words that begin a new phrase, so the voice can break just before one. */
private val JOINING = setOf(
    "and", "but", "or", "so", "because", "although", "while", "which", "who", "where", "when", "if", "that", "with",
    "from", "for", "to", "in", "on", "at", "by", "as", "than", "is", "are", "was", "were",
)

/** Words that belong with the next one, so the voice must not break after one. */
private val HOLDS_ON = JOINING + setOf(
    "the", "a", "an", "of", "be", "been", "has", "have", "had", "will", "can", "could", "would", "should", "do", "does",
    "this", "these", "those", "my", "your", "his", "her", "its", "our", "their", "no", "not", "very", "more", "most",
    "about", "around", "over", "under", "between", "into", "i", "you", "he", "she", "it", "we", "they", "it's", "it’s",
)

/**
 * Part of a reply, ready to say.
 *
 * @param raw The same part as it appears on screen, which starts [from] characters into the reply.
 * @param pauseMs The silence that belongs after it.
 */
class Piece(val text: String, val raw: String, val from: Int, val pauseMs: Int)

/** Cuts a reply into pieces to say while it is still being written. [joins] puts a very short sentence together with the next. */
class PieceCutter(private val joins: Boolean = false) {
    private val pending = StringBuilder()
    private var position = 0
    private var inCode = false

    /** How much text there is that isn't part of a piece yet. */
    val waiting get() = pending.length

    fun add(chunk: String) {
        pending.append(chunk)
    }

    /**
     * The next piece, or null when more text is needed. Usually a whole sentence, because a voice reads those best.
     * In a [hurry], the best phrase so far, because silence would sound worse.
     */
    fun next(hurry: Boolean): Piece? {
        while (true) {
            if (inCode && !skipCode()) return null
            val start = pending.indexOfFirst { !it.isWhitespace() }
            if (start < 0) return null
            val piece = if (pending.startsWith(FENCE, start)) {
                inCode = true
                take(start + FENCE.length, SENTENCE_PAUSE_MS)
            } else {
                val sentence = sentenceEnd(start)
                if (sentence != null) {
                    take(joined(start, sentence), SENTENCE_PAUSE_MS)
                } else {
                    val end = clauseEnd(start) ?: (if (hurry) phraseEnd(start) else null) ?: return null
                    take(end, if (pending[end - 1] in PAUSES) CLAUSE_PAUSE_MS else 0)
                }
            }
            if (piece.text.isNotEmpty()) return piece
        }
    }

    /** Whatever is left once the reply is complete, or null. */
    fun finish(): Piece? = if (inCode) null else take(pending.length, SENTENCE_PAUSE_MS).takeIf { it.text.isNotEmpty() }

    private fun take(end: Int, pauseMs: Int): Piece {
        val raw = pending.substring(0, end)
        val piece = Piece(speakable(raw), raw, position, pauseMs)
        pending.delete(0, end)
        position += end
        return piece
    }

    /** Drops code, which is only shown. False when its end has not arrived. */
    private fun skipCode(): Boolean {
        val close = pending.indexOf(FENCE)
        // Keep the start of a closing fence that is split between chunks.
        val drop = if (close >= 0) close + FENCE.length else (pending.length - FENCE.length + 1).coerceAtLeast(0)
        pending.delete(0, drop)
        position += drop
        if (close >= 0) inCode = false
        return close >= 0
    }

    /** The best place to break an unfinished sentence: after a comma, before a joining word, or between words. */
    private fun phraseEnd(start: Int): Int? {
        var words = 0
        var bestRank = 1
        var best: Int? = null
        for (i in start + 1 until pending.length) {
            if (!pending[i].isWhitespace() || pending[i - 1].isWhitespace()) continue
            words++
            if (words < FEWEST_WORDS || insideLink(start, i)) continue
            val word = pending.substring(start, i).takeLastWhile { !it.isWhitespace() }.lowercase()
            val rank = when {
                word.last() in PAUSES -> 3
                word in HOLDS_ON || word.any(Char::isDigit) || word in LEADS_ON.map { "$it." } -> 0
                wordAt(i) in JOINING -> 2
                else -> 1
            }
            if (rank >= bestRank) {
                bestRank = rank
                best = i
            }
        }
        return best
    }

    /** The word after [space], or null when it may still be growing. */
    private fun wordAt(space: Int): String? {
        val from = (space until pending.length).firstOrNull { !pending[it].isWhitespace() } ?: return null
        val to = (from until pending.length).firstOrNull { pending[it].isWhitespace() } ?: return null
        return pending.substring(from, to).lowercase()
    }

    private fun sentenceEnd(start: Int): Int? {
        for (i in start until pending.length) {
            val newLine = pending[i] == '\n'
            if (newLine && lastVisible(start, i) in "$ENDS:") return i + 1
            if (!newLine && pending[i] !in ENDS) continue
            val end = if (newLine) i + 1 else afterClosers(i + 1)
            if (!newLine && (end == pending.length || !pending[end].isWhitespace() && pending[i] !in WIDE_ENDS || leadsOn(start, i))) continue
            // A small letter next means that the sentence, or a wrapped line, carries on.
            val following = nextVisible(end) ?: continue
            if (!following.isLowerCase() && !insideLink(start, end)) return end
        }
        return null
    }

    /** A short sentence takes a voice nearly as long as a longer one, so it goes together with the next if that is here. */
    private fun joined(start: Int, end: Int): Int {
        if (!joins || end - start > SHORT_SENTENCE || pending[end - 1] == '\n') return end
        val from = (end until pending.length).firstOrNull { !pending[it].isWhitespace() } ?: return end
        if (pending.substring(end, from).contains('\n')) return end
        return sentenceEnd(from)?.takeIf { it - start <= LONGEST_JOINED } ?: end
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
