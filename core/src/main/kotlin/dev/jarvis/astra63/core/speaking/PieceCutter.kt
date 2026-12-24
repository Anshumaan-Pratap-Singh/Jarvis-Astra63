package dev.jarvis.astra63.core.speaking

import kotlin.math.min

/** A clause may be spoken on its own once it is this long. */
private const val LONG_CLAUSE = 80

/** The most text to wait for when nothing marks a place to pause. */
private const val LONGEST_WAIT = 240

/** Nobody says the last few letters of a sentence on their own. */
private const val LEAST_LEFT = 16

/** While nobody knows whether the sentence ends right after that, such a place is worth so many letters less. */
private const val MAY_END = 20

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
    "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten", "hundred", "thousand", "million", "billion", "every", "each", "many", "some", "such",
)

/**
 * Part of a reply, ready to say.
 *
 * @param raw The same part as it appears on screen, which starts [from] characters into the reply.
 * @param pauseMs The silence that belongs after it.
 */
class Piece(val text: String, val raw: String, val from: Int, val pauseMs: Int)

/**
 * Where a reply can be broken, from the worst place to the best: between two words, before a joining word, after a comma,
 * or after a sentence. A piece may be [worth] so many letters shorter to end there, because every piece begins anew.
 */
enum class Break(internal val worth: Int) { Word(-25), Phrase(0), Clause(40), Sentence(1_000) }

/**
 * A piece that could be said next.
 *
 * @param end Where it ends in what waits to be said.
 * @param letters How long it is.
 * @param rests Whether nothing is gained by waiting for more.
 */
class Cut(internal val end: Int, val letters: Int, val at: Break, val rests: Boolean) {
    /** How long the first piece of a reply waits for a better place than this, where a comma counts as good, in ms. */
    val patienceMs: Long get() = when (at) {
        Break.Sentence, Break.Clause -> 0
        Break.Phrase -> 900
        Break.Word -> 1_300
    }
}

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
     * The best piece of about [room] letters at most: a whole sentence, because a voice reads those best, or else as much of
     * it as ends in a good place. When nothing is that short, the shortest there is. Null when more text is needed.
     */
    fun best(room: Int = Int.MAX_VALUE): Cut? {
        while (true) {
            if (inCode && !skipCode()) return null
            val start = pending.indexOfFirst { !it.isWhitespace() }
            if (start < 0) return null
            if (!pending.startsWith(FENCE, start)) return best(start, room)
            return Cut(start + FENCE.length, 0, Break.Sentence, rests = true)
        }
    }

    /** What ends at [cut], which comes from the last call of [best]. Its text is empty when there is nothing in it to say. */
    fun take(cut: Cut): Piece = take(cut.end, when (cut.at) {
        Break.Sentence -> SENTENCE_PAUSE_MS
        Break.Clause -> CLAUSE_PAUSE_MS
        else -> 0
    })

    /** Takes the same [piece] that another cutter took from this reply. False when something else comes next. */
    fun take(piece: Piece): Boolean {
        if (inCode && !skipCode() || position != piece.from || !pending.startsWith(piece.raw)) return false
        take(piece.raw.length, piece.pauseMs)
        return true
    }

    /** Whether [piece] may be what comes next, once more has arrived. */
    fun awaits(piece: Piece) =
        if (inCode) position <= piece.from else position == piece.from && piece.raw.length > pending.length && piece.raw.startsWith(pending)

    /** Whatever is left once the reply is complete, or null. */
    fun finish(): Piece? = if (inCode) null else take(pending.length, SENTENCE_PAUSE_MS).takeIf { it.text.isNotEmpty() }

    private fun take(end: Int, pauseMs: Int): Piece {
        val raw = pending.substring(0, end)
        val piece = Piece(speakable(raw), raw, position, pauseMs)
        pending.delete(0, end)
        position += end
        if (raw.trimStart() == FENCE) inCode = true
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

    private fun best(start: Int, room: Int): Cut? {
        val sentence = sentenceEnd(start)
        if (sentence != null) {
            for (end in listOf(joined(start, sentence), sentence)) if (end - start <= room) return Cut(end, end - start, Break.Sentence, rests = true)
        }
        val long = pending.length - start > LONGEST_WAIT
        var best: Cut? = null
        var worth = 0
        var words = 0
        for (i in start + 1 until (sentence?.minus(LEAST_LEFT) ?: pending.length)) {
            if (!pending[i].isWhitespace() || pending[i - 1].isWhitespace()) continue
            val letters = i - start
            if (best != null && letters > min(room, LONGEST_WAIT)) break
            if (++words < FEWEST_WORDS || insideLink(start, i)) continue
            val at = breakAt(start, i) ?: continue
            val its = letters + at.worth - if (sentence == null && at < Break.Clause && pending.length - i < LEAST_LEFT) MAY_END else 0
            if (best != null && its < worth) continue
            best = Cut(i, letters, at, sentence != null || long || at == Break.Clause && letters >= LONG_CLAUSE)
            worth = its
        }
        if (sentence != null) return best?.takeIf { it.letters <= room || it.at > Break.Word } ?: Cut(sentence, sentence - start, Break.Sentence, rests = true)
        if (best != null || !long) return best
        val end = (start + LONGEST_WAIT downTo start + LONG_CLAUSE).firstOrNull { pending[it].isWhitespace() && !insideLink(start, it) } ?: return null
        return Cut(end, end - start, Break.Word, rests = true)
    }

    /** How good a place the space at [i] is to break a sentence, or null when a voice must not stop there. */
    private fun breakAt(start: Int, i: Int): Break? {
        val word = pending.substring(start, i).takeLastWhile { !it.isWhitespace() }.lowercase()
        return when {
            word.last() in PAUSES -> Break.Clause
            word in HOLDS_ON || word.any(Char::isDigit) || word.removeSuffix(".") in LEADS_ON -> null
            wordAt(i) in JOINING -> Break.Phrase
            else -> Break.Word
        }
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
