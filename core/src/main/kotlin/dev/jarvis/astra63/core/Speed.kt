package dev.jarvis.astra63.core

import java.util.Locale
import kotlin.math.roundToInt

/**
 * How evenly pictures followed each other.
 *
 * @property perSecond How many there were in a second.
 * @property work How many ms the one in the middle took to make.
 * @property worst The longest wait for one, in ms.
 * @property late The share of them that came later than they should have.
 */
data class Frames(val perSecond: Double, val work: Double, val worst: Double, val late: Double) {
    companion object {
        /** Fewer than this say nothing. */
        private const val ENOUGH = 10

        /**
         * @param gaps How many ms after the one before it each picture came.
         * @param works How many ms each took to make.
         * @param late Which of them came too late.
         */
        fun of(gaps: List<Double>, works: List<Double>, late: List<Boolean>): Frames? {
            if (gaps.size < ENOUGH) return null
            return Frames(gaps.size * 1000 / gaps.sum(), works.middle(), gaps.max(), late.count { it }.toDouble() / gaps.size)
        }

        /**
         * The same for something that isn't always moving. A long gap before a picture that came in time was a pause, in
         * which there was nothing to draw. The longest wait is then for a picture that was being made.
         */
        fun moving(gaps: List<Double>, works: List<Double>, late: List<Boolean>): Frames? {
            val pause = gaps.middle() * 1.5
            val kept = gaps.indices.filter { late[it] || gaps[it] <= pause }
            return of(kept.map(gaps::get), kept.map(works::get), kept.map(late::get))?.copy(worst = works.max())
        }
    }
}

private fun List<Double>.middle() = if (isEmpty()) 0.0 else sorted()[size / 2]

/**
 * What the speed test saw in one place of the app.
 *
 * @property ball The character and the nerves, which have a layer of the screen to themselves.
 * @property onProcessor The processor drew them, and not the graphics chip.
 * @property chipWork How many ms of the graphics chip one picture of them took. Null when it can't tell.
 * @property pageChip How many ms of the graphics chip one picture of [page] took, with waiting for whatever else is on the chip.
 * @property page Everything else: words, plates and lists. Null where nothing of that moved.
 * @property cores How many processor cores were busy with Jarvis.
 * @property chip How busy the graphics chip was, from 0 to 1. Null when the phone doesn't say.
 * @property found What else there is to say about it, such as how long it took.
 * @property words How many words a second the language model wrote meanwhile. Null when it had nothing to do.
 */
data class Stretch(
    val name: String, val ball: Frames?, val onProcessor: Boolean, val chipWork: Double?, val page: Frames?, val cores: Double, val chip: Double?, val words: Double? = null,
    val pageChip: Double? = null, val found: String? = null,
) {
    /** Somebody would see it jerk. An even 30 pictures a second are fine for the character, but not for a page under a finger. */
    val jerks get() = ball != null && (ball.perSecond < 27 || ball.late > LATE) || page != null && (page.perSecond < 45 || page.late > LATE)

    /** What most likely held it up. */
    val because get() = when {
        chip != null && chip > 0.85 -> "the graphics chip seems to have too much to do"
        onProcessor && ball != null && ball.work > 14 -> "the processor needs ${ball.work.roundToInt()} ms to draw me"
        page != null && page.late > LATE -> "the page takes ${page.work.roundToInt()} ms to draw"
        else -> "something else holds it up"
    }

    private companion object {
        const val LATE = 0.12
    }
}

/**
 * Things about the phone that make everything slower, whatever Jarvis does.
 *
 * @property developer This copy of the app is one for looking for faults, which Android runs many times slower.
 * @property saving The battery saver is on.
 * @property hot The phone holds itself back because it is warm.
 */
data class Hindrances(val developer: Boolean = false, val saving: Boolean = false, val hot: Boolean = false)

/** The result in a sentence or a few, the most important one first. [waited] is how many seconds after a question the answer began. */
fun verdict(seen: List<Stretch>, hindrances: Hindrances, waited: Double? = null): String {
    val jerky = seen.filter { it.jerks }
    return listOfNotNull(
        when {
            seen.isEmpty() -> "I couldn’t measure anything."
            jerky.isEmpty() -> "Everything ran smoothly."
            else -> jerky.groupBy { it.because }.entries.joinToString(" ") { (why, those) -> "${those.joinToString(" and ") { it.name }} jerked: $why." }
        },
        waited?.let { "I began to answer ${it.said} s after a question." },
        "This is a developer build, which is many times slower. Install the one from GitHub.".takeIf { hindrances.developer },
        "The battery saver is on and slows the phone down.".takeIf { hindrances.saving },
        "The phone is warm and holds itself back.".takeIf { hindrances.hot },
    ).joinToString(" ")
}

/** The small print of one place: what a picture costs. The graphics chip draws the ball where it doesn't say that the processor does. */
val Stretch.details get() = listOfNotNull(
    found?.takeIf(String::isNotEmpty)?.replaceFirstChar(Char::uppercase),
    ball?.let { if (onProcessor) "ball ${it.work.said} ms on the processor" else "ball ${(chipWork ?: it.work).said} ms" },
    page?.let { "page ${it.work.said} ms${pageChip?.let { chip -> ", ${chip.said} on the chip" }.orEmpty()}" },
    words?.let { "${it.roundToInt()} words/s" },
).joinToString(", ")

private val Double.said get() = String.format(Locale.UK, "%.1f", this)
