package dev.jarvis.astra63.core.speaking

import kotlin.math.max

/** Ordinary speech has about this many letters in a second. */
private const val LETTERS_A_SECOND = 14.5f

/** Beginning a piece takes an engine about as long as this many letters more. */
private const val EXTRA_LETTERS = 15

/** A busy phone takes a little longer now and then. */
private const val RESERVE = 1.1f

/**
 * How long an engine takes to make a piece, from what it needed so far.
 *
 * @param pace Seconds of speech that the engine makes in a second when nothing else runs, or 0 when that isn't known.
 */
internal class Pacing(private val pace: Float) {
    private var letters = 0
    private var workMs = 0L

    /** So many [letters] took [ms]. A piece that was made before it was needed took nearly nothing, which says nothing. */
    fun note(letters: Int, ms: Long) {
        if (pace > 0 && ms < alone * (letters + EXTRA_LETTERS) / 3) return
        this.letters += letters + EXTRA_LETTERS
        workMs += ms
    }

    private val alone get() = if (pace > 0) 1000 / (LETTERS_A_SECOND * pace) else 0f
    private val each get() = max(alone, if (letters == 0) 0f else workMs.toFloat() / letters)

    fun workFor(letters: Int): Long = (each * RESERVE * (letters + EXTRA_LETTERS)).toLong()

    /** How many letters can be made in so many [ms]. */
    fun lettersIn(ms: Long): Int = if (each == 0f) Int.MAX_VALUE else (ms / (each * RESERVE)).toInt() - EXTRA_LETTERS
}
